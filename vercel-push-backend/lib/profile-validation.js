const crypto = require("node:crypto");

const SAFE_USERNAME_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
const AUTO_USERNAME_REGEX = /^SLB-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$/;
const DANGEROUS_CHARS_REGEX = /[<>{};\u0000-\u001F\u007F]/g;
const VALID_NAME_REGEX = /^[\p{L}][\p{L}\s.'\-,]*$/u;
const VALID_NIP_REGEX = /^[0-9][0-9\s.\-]*$/;
const PHONE_STRIP_REGEX = /[\s\-.()]/g;

const MIN_NAME_LENGTH = 3;
const MAX_NAME_LENGTH = 120;
const MIN_PHONE_DIGITS = 10;
const MAX_PHONE_DIGITS = 15;
const MIN_NIP_DIGITS = 5;
const MAX_NIP_LENGTH = 30;
const MAX_POSITION_LENGTH = 100;
const MAX_ADDRESS_LENGTH = 240;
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

  const rawAddress = String(input.address || "");
  if (hasDangerousChars(rawAddress)) {
    return { ok: false, field: "address", error: "Alamat mengandung karakter yang tidak diizinkan." };
  }
  const address = sanitizePlainText(rawAddress, MAX_ADDRESS_LENGTH);

  return {
    ok: true,
    profile: { name, phone, nipNim, position, address },
  };
}

module.exports = {
  AUTO_USERNAME_REGEX,
  CANONICAL_POSITIONS,
  normalizeCanonicalPosition,
  isValidAutoUsername,
  sanitizePlainText,
  generateAutoUsernameCandidate,
  generateUniqueUsername,
  validateAndSanitizeProfileInput,
};
