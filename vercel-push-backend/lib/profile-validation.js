const crypto = require("node:crypto");

const SAFE_USERNAME_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
const AUTO_USERNAME_REGEX = /^SLB-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$/;
const DANGEROUS_CHARS_REGEX = /[<>{};\u0000-\u001F\u007F]/g;
const VALID_NAME_REGEX = /^[\p{L}][\p{L}\s.'\-,]*$/u;
const VALID_NIP_REGEX = /^[0-9][0-9\s.\-]*$/;
const PHONE_STRIP_REGEX = /[\s\-.()]/g;
const REGION_ID_REGEX = /^[0-9.]{1,20}$/;
const POSTAL_CODE_REGEX = /^[0-9]{5}$/;
const RT_RW_REGEX = /^[0-9]{1,3}$/;

const MIN_NAME_LENGTH = 3;
const MAX_NAME_LENGTH = 120;
const MIN_PHONE_DIGITS = 10;
const MAX_PHONE_DIGITS = 15;
const MIN_NIP_DIGITS = 4;
const MAX_NIP_LENGTH = 30;
const MAX_POSITION_LENGTH = 100;
const MAX_ADDRESS_LENGTH = 400;
const MAX_STREET_LENGTH = 140;
const MAX_HOUSE_NUMBER_LENGTH = 40;
const MAX_ADDRESS_NOTES_LENGTH = 160;
const CANONICAL_POSITIONS = [
  "Staff Lab",
  "Kepala Laboratorium",
  "Kepala Program",
];

function normalizeCanonicalPosition(raw) {
  const clean = sanitizePlainText(raw, MAX_POSITION_LENGTH);
  if (!clean) return "";
  const lower = clean.toLowerCase();
  if (
    lower === "staff lab" ||
    lower === "staf lab" ||
    lower.includes("staff lab") ||
    lower.includes("staf lab") ||
    lower.includes("pengelola lab") ||
    lower.includes("teknisi lab")
  ) {
    return "Staff Lab";
  }
  if (
    lower === "kepala laboratorium" ||
    lower.includes("kepala lab") ||
    lower === "kalab"
  ) {
    return "Kepala Laboratorium";
  }
  if (
    lower === "kepala program" ||
    lower.includes("kaprog") ||
    lower.includes("kepala program")
  ) {
    return "Kepala Program";
  }
  return "";
}

function hasDangerousChars(raw) {
  DANGEROUS_CHARS_REGEX.lastIndex = 0;
  return DANGEROUS_CHARS_REGEX.test(String(raw || ""));
}

function sanitizePlainText(raw, maxLen = 200) {
  return String(raw || "")
    .replace(DANGEROUS_CHARS_REGEX, "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLen);
}

function isValidAutoUsername(raw) {
  return AUTO_USERNAME_REGEX.test(String(raw || "").trim().toUpperCase());
}

function generateAutoUsernameCandidate(randomBytesFn = crypto.randomBytes) {
  const bytes = randomBytesFn(6);
  let code = "";
  for (let i = 0; i < 6; i += 1) {
    code += SAFE_USERNAME_ALPHABET[bytes[i] % SAFE_USERNAME_ALPHABET.length];
  }
  return `SLB-${code}`;
}

async function generateUniqueUsername(db, { maxAttempts = 8, randomBytesFn = crypto.randomBytes } = {}) {
  for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
    const candidate = generateAutoUsernameCandidate(randomBytesFn);
    if (!db || typeof db.collection !== "function") {
      return candidate;
    }
    const existing = await db
      .collection("users")
      .where("username", "==", candidate)
      .limit(1)
      .get()
      .catch(() => null);
    if (!existing || existing.empty) {
      return candidate;
    }
  }
  throw new Error("Gagal menghasilkan username unik. Silakan coba lagi.");
}

function formatStructuredAddress(detail) {
  if (!detail) return "";
  const streetPart = detail.houseNumber
    ? `${detail.street} No. ${detail.houseNumber}`
    : detail.street;
  const parts = [
    streetPart,
    `RT ${detail.rt}/RW ${detail.rw}`,
    `Kel. ${detail.villageName}`,
    `Kec. ${detail.districtName}`,
    detail.regencyName,
    `${detail.provinceName} ${detail.postalCode}`,
  ].filter(Boolean);
  let formatted = parts.join(", ");
  if (detail.notes) {
    formatted += ` (Patokan: ${detail.notes})`;
  }
  return formatted.slice(0, MAX_ADDRESS_LENGTH);
}

function validateAndSanitizeAddressDetail(raw) {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    return {
      ok: false,
      field: "addressDetail",
      error: "Alamat lengkap (Provinsi hingga RT/RW) wajib diisi.",
    };
  }

  const checkText = (value, label, minLen, maxLen, required = true) => {
    const rawStr = String(value || "");
    if (hasDangerousChars(rawStr)) {
      return { ok: false, error: `${label} mengandung karakter yang tidak diizinkan.` };
    }
    const clean = sanitizePlainText(rawStr, maxLen);
    if (required && clean.length < minLen) {
      return {
        ok: false,
        error: minLen > 1
          ? `${label} wajib diisi (minimal ${minLen} karakter).`
          : `${label} wajib dipilih/diisi.`,
      };
    }
    return { ok: true, value: clean };
  };

  const checkId = (value, label) => {
    const clean = String(value || "").trim();
    if (!clean || !REGION_ID_REGEX.test(clean)) {
      return { ok: false, error: `${label} wajib dipilih dari daftar wilayah Kemendagri.` };
    }
    return { ok: true, value: clean };
  };

  const provinceId = checkId(raw.provinceId, "Provinsi");
  if (!provinceId.ok) return { ok: false, field: "addressDetail.provinceId", error: provinceId.error };
  const provinceName = checkText(raw.provinceName, "Provinsi", 1, 80);
  if (!provinceName.ok) return { ok: false, field: "addressDetail.provinceName", error: provinceName.error };

  const regencyId = checkId(raw.regencyId, "Kabupaten / Kota");
  if (!regencyId.ok) return { ok: false, field: "addressDetail.regencyId", error: regencyId.error };
  const regencyName = checkText(raw.regencyName, "Kabupaten / Kota", 1, 100);
  if (!regencyName.ok) return { ok: false, field: "addressDetail.regencyName", error: regencyName.error };

  const districtId = checkId(raw.districtId, "Kecamatan");
  if (!districtId.ok) return { ok: false, field: "addressDetail.districtId", error: districtId.error };
  const districtName = checkText(raw.districtName, "Kecamatan", 1, 100);
  if (!districtName.ok) return { ok: false, field: "addressDetail.districtName", error: districtName.error };

  const villageId = checkId(raw.villageId, "Kelurahan / Desa");
  if (!villageId.ok) return { ok: false, field: "addressDetail.villageId", error: villageId.error };
  const villageName = checkText(raw.villageName, "Kelurahan / Desa", 1, 100);
  if (!villageName.ok) return { ok: false, field: "addressDetail.villageName", error: villageName.error };

  const rawPostal = String(raw.postalCode || "").trim();
  if (!POSTAL_CODE_REGEX.test(rawPostal)) {
    return {
      ok: false,
      field: "addressDetail.postalCode",
      error: "Kode Pos wajib diisi tepat 5 digit angka.",
    };
  }

  const street = checkText(raw.street, "Nama Jalan / Perumahan / Kampung", 2, MAX_STREET_LENGTH);
  if (!street.ok) return { ok: false, field: "addressDetail.street", error: street.error };

  const houseNumber = checkText(raw.houseNumber, "Nomor Rumah / Blok", 0, MAX_HOUSE_NUMBER_LENGTH, false);
  if (!houseNumber.ok) return { ok: false, field: "addressDetail.houseNumber", error: houseNumber.error };

  const rawRt = String(raw.rt || "").trim();
  if (!RT_RW_REGEX.test(rawRt)) {
    return {
      ok: false,
      field: "addressDetail.rt",
      error: "RT wajib diisi angka (maksimal 3 digit, contoh: 004).",
    };
  }
  const rt = rawRt.padStart(3, "0");

  const rawRw = String(raw.rw || "").trim();
  if (!RT_RW_REGEX.test(rawRw)) {
    return {
      ok: false,
      field: "addressDetail.rw",
      error: "RW wajib diisi angka (maksimal 3 digit, contoh: 012).",
    };
  }
  const rw = rawRw.padStart(3, "0");

  const notes = checkText(raw.notes, "Catatan / Patokan", 0, MAX_ADDRESS_NOTES_LENGTH, false);
  if (!notes.ok) return { ok: false, field: "addressDetail.notes", error: notes.error };

  const addressDetail = {
    provinceId: provinceId.value,
    provinceName: provinceName.value,
    regencyId: regencyId.value,
    regencyName: regencyName.value,
    districtId: districtId.value,
    districtName: districtName.value,
    villageId: villageId.value,
    villageName: villageName.value,
    postalCode: rawPostal,
    street: street.value,
    houseNumber: houseNumber.value,
    rt,
    rw,
    notes: notes.value,
  };

  return {
    ok: true,
    addressDetail,
    formattedAddress: formatStructuredAddress(addressDetail),
  };
}

function validateAndSanitizeProfileInput(input = {}) {
  const rawName = String(input.name || "");
  if (hasDangerousChars(rawName)) {
    return { ok: false, field: "name", error: "Nama lengkap mengandung karakter yang tidak diizinkan." };
  }
  const name = sanitizePlainText(rawName, MAX_NAME_LENGTH);
  if (name.length < MIN_NAME_LENGTH) {
    return { ok: false, field: "name", error: `Nama lengkap wajib diisi (minimal ${MIN_NAME_LENGTH} karakter).` };
  }
  if (!VALID_NAME_REGEX.test(name)) {
    return {
      ok: false,
      field: "name",
      error: "Nama lengkap hanya boleh berisi huruf, spasi, dan tanda baca wajar (. ' - ,).",
    };
  }

  const rawPhone = String(input.phone || "").trim();
  if (!rawPhone) {
    return { ok: false, field: "phone", error: "Nomor WhatsApp wajib diisi." };
  }
  if (hasDangerousChars(rawPhone)) {
    return { ok: false, field: "phone", error: "Nomor WhatsApp mengandung karakter yang tidak diizinkan." };
  }
  const strippedPhone = rawPhone.replace(PHONE_STRIP_REGEX, "");
  const hasPlus = strippedPhone.startsWith("+");
  const phoneDigits = hasPlus ? strippedPhone.slice(1) : strippedPhone;
  if (!/^[0-9]+$/.test(phoneDigits) || phoneDigits.length < MIN_PHONE_DIGITS || phoneDigits.length > MAX_PHONE_DIGITS) {
    return {
      ok: false,
      field: "phone",
      error: `Masukkan nomor WhatsApp yang valid (${MIN_PHONE_DIGITS}–${MAX_PHONE_DIGITS} digit).`,
    };
  }
  const phone = hasPlus
    ? `+${phoneDigits}`
    : phoneDigits.startsWith("62")
    ? `+${phoneDigits}`
    : phoneDigits;

  const rawNip = String(input.nipNim || "").trim();
  if (!rawNip) {
    return { ok: false, field: "nipNim", error: "NIP / NBM wajib diisi." };
  }
  if (hasDangerousChars(rawNip)) {
    return { ok: false, field: "nipNim", error: "NIP / NBM mengandung karakter yang tidak diizinkan." };
  }
  const nipNim = sanitizePlainText(rawNip, MAX_NIP_LENGTH);
  const nipDigitsCount = (nipNim.match(/[0-9]/g) || []).length;
  if (!VALID_NIP_REGEX.test(nipNim) || nipDigitsCount < MIN_NIP_DIGITS) {
    return {
      ok: false,
      field: "nipNim",
      error: `NIP / NBM minimal ${MIN_NIP_DIGITS} digit (hanya angka, spasi, titik, atau strip).`,
    };
  }

  const rawPosition = String(input.position || "");
  if (hasDangerousChars(rawPosition)) {
    return { ok: false, field: "position", error: "Jabatan mengandung karakter yang tidak diizinkan." };
  }
  const position = sanitizePlainText(rawPosition, MAX_POSITION_LENGTH);

  const addressResult = validateAndSanitizeAddressDetail(input.addressDetail);
  if (!addressResult.ok) {
    return { ok: false, field: addressResult.field, error: addressResult.error };
  }

  return {
    ok: true,
    profile: {
      name,
      phone,
      nipNim,
      position,
      address: addressResult.formattedAddress,
      addressDetail: addressResult.addressDetail,
    },
  };
}

module.exports = {
  AUTO_USERNAME_REGEX,
  CANONICAL_POSITIONS,
  MIN_NIP_DIGITS,
  MAX_ADDRESS_LENGTH,
  normalizeCanonicalPosition,
  isValidAutoUsername,
  sanitizePlainText,
  generateAutoUsernameCandidate,
  generateUniqueUsername,
  formatStructuredAddress,
  validateAndSanitizeAddressDetail,
  validateAndSanitizeProfileInput,
};
