const COLLECTION_NAME = "holidays_cache";
const CACHE_TTL_MS = 7 * 24 * 60 * 60 * 1000; // 7 hari
const WIB_TIME_ZONE = "Asia/Jakarta";
const PRIMARY_BASE_URL = "https://use.apiindonesia.id/api/v1/libur";
const FALLBACK_BASE_URL = "https://api.glianalabs.com/v1/tools/hari-libur";
const DEFAULT_TIMEOUT_MS = 4000;

const ISO_DATE_REGEX = /^(\d{4})-(\d{2})-(\d{2})$/;
const JOINT_LEAVE_TEXT_REGEX = /cuti\s*bersama|joint[\s_-]*leave/i;

function getCurrentYearWib(nowMs = Date.now()) {
  const formatter = new Intl.DateTimeFormat("en-US", {
    timeZone: WIB_TIME_ZONE,
    year: "numeric",
  });
  const parsed = Number.parseInt(formatter.format(new Date(nowMs)), 10);
  return Number.isFinite(parsed) ? parsed : new Date(nowMs).getUTCFullYear();
}

function getAllowedYearRange(nowMs = Date.now()) {
  const minYear = getCurrentYearWib(nowMs);
  const maxYear = minYear + 1;
  return { minYear, maxYear, years: [minYear, maxYear] };
}

function validateAllowedYear(rawYear, nowMs = Date.now()) {
  const { minYear, maxYear, years } = getAllowedYearRange(nowMs);
  const trimmed = String(rawYear ?? "").trim();
  if (!/^\d{4}$/.test(trimmed)) {
    return {
      ok: false,
      status: 400,
      error: `Parameter tahun tidak valid. Gunakan format 4 digit (${minYear} atau ${maxYear}).`,
      allowedYears: years,
    };
  }
  const year = Number.parseInt(trimmed, 10);
  if (year < minYear) {
    return {
      ok: false,
      status: 403,
      error: `Akses kalender tahun ${year} dikunci. Hanya tahun ${minYear} dan ${maxYear} yang dapat diakses.`,
      allowedYears: years,
    };
  }
  if (year > maxYear) {
    return {
      ok: false,
      status: 400,
      error: `Kalender tahun ${year} belum tersedia. Fokus sinkronisasi hanya untuk tahun ${minYear} dan ${maxYear}.`,
      allowedYears: years,
    };
  }
  return { ok: true, year, allowedYears: years };
}

function isRealCalendarDate(year, month, day) {
  if (month < 1 || month > 12 || day < 1 || day > 31) return false;
  const d = new Date(Date.UTC(year, month - 1, day));
  return (
    d.getUTCFullYear() === year &&
    d.getUTCMonth() === month - 1 &&
    d.getUTCDate() === day
  );
}

function normalizeDateIso(rawValue, expectedYear) {
  const raw = String(rawValue ?? "").trim();
  if (!raw) return null;

  let y;
  let m;
  let d;

  const isoPrefix = raw.match(/^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:[T\s].*)?$/);
  if (isoPrefix) {
    y = Number.parseInt(isoPrefix[1], 10);
    m = Number.parseInt(isoPrefix[2], 10);
    d = Number.parseInt(isoPrefix[3], 10);
  } else {
    const dmy = raw.match(/^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$/);
    if (!dmy) return null;
    d = Number.parseInt(dmy[1], 10);
    m = Number.parseInt(dmy[2], 10);
    y = Number.parseInt(dmy[3], 10);
  }

  if (!isRealCalendarDate(y, m, d)) return null;
  if (expectedYear && y !== expectedYear) return null;

  return `${String(y).padStart(4, "0")}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
}

function normalizeBooleanFlag(value) {
  if (typeof value === "boolean") return value;
  if (typeof value === "number") return value === 1;
  if (typeof value === "string") {
    const lower = value.trim().toLowerCase();
    return lower === "1" || lower === "true" || lower === "yes" || lower === "ya";
  }
  return false;
}

function inferJointLeave(item, normalizedName) {
  if (!item || typeof item !== "object") {
    return JOINT_LEAVE_TEXT_REGEX.test(normalizedName);
  }
  const flagCandidates = [
    item.is_joint_leave,
    item.isJointLeave,
    item.is_cuti,
    item.isCuti,
    item.is_cuti_bersama,
    item.cuti_bersama,
    item.joint_leave,
  ];
  for (const flag of flagCandidates) {
    if (flag !== undefined && flag !== null && flag !== "") {
      return normalizeBooleanFlag(flag);
    }
  }
  const typeText = String(item.type || item.jenis || item.category || item.kategori || "");
  if (JOINT_LEAVE_TEXT_REGEX.test(typeText)) return true;
  return JOINT_LEAVE_TEXT_REGEX.test(normalizedName);
}

function dedupeAndSortHolidays(entries) {
  const seen = new Set();
  const result = [];
  for (const entry of entries) {
    if (!entry || !ISO_DATE_REGEX.test(entry.date)) continue;
    const cleanName = String(entry.name || "").replace(/\s+/g, " ").trim().slice(0, 140);
    if (!cleanName) continue;
    const key = `${entry.date}::${cleanName.toLowerCase()}`;
    if (seen.has(key)) continue;
    seen.add(key);
    result.push({
      date: entry.date,
      name: cleanName,
      isJointLeave: Boolean(entry.isJointLeave),
    });
  }
  result.sort((a, b) => a.date.localeCompare(b.date) || a.name.localeCompare(b.name));
  return result;
}

function normalizeApiIndonesiaResponse(payload, expectedYear) {
  const rows = Array.isArray(payload)
    ? payload
    : Array.isArray(payload && payload.data)
    ? payload.data
    : [];
  const entries = rows
    .map((item) => {
      if (!item || typeof item !== "object") return null;
      const date = normalizeDateIso(item.date || item.tanggal || item.tgl, expectedYear);
      const name = String(item.name || item.nama || item.holiday_name || item.keterangan || "").trim();
      if (!date || !name) return null;
      return {
        date,
        name,
        isJointLeave: inferJointLeave(item, name),
      };
    })
    .filter(Boolean);
  return dedupeAndSortHolidays(entries);
}

function extractGlianaRawItems(payload) {
  if (Array.isArray(payload)) return payload;
  if (!payload || typeof payload !== "object") return [];

  const directArrays = [
    payload.holidays,
    payload.hari_libur,
    payload.libur,
    payload.results,
    payload.items,
    payload.data && Array.isArray(payload.data) ? payload.data : null,
    payload.data && payload.data.holidays,
    payload.data && payload.data.hari_libur,
    payload.data && payload.data.libur,
    payload.data && payload.data.items,
    payload.data && payload.data.results,
  ];
  for (const candidate of directArrays) {
    if (Array.isArray(candidate)) return candidate;
  }

  // Fallback jika GlianaAI mengembalikan list terpisah (national + joint_leave)
  const dataObj = payload.data && typeof payload.data === "object" ? payload.data : payload;
  const splitCombined = [];
  if (Array.isArray(dataObj.national_holidays)) {
    dataObj.national_holidays.forEach((x) => splitCombined.push({ ...x, isJointLeave: false }));
  }
  if (Array.isArray(dataObj.joint_leaves)) {
    dataObj.joint_leaves.forEach((x) => splitCombined.push({ ...x, isJointLeave: true }));
  }
  if (Array.isArray(dataObj.cuti_bersama)) {
    dataObj.cuti_bersama.forEach((x) => splitCombined.push({ ...x, isJointLeave: true }));
  }
  if (splitCombined.length > 0) return splitCombined;

  // Fallback jika respons berbentuk single-date object { date, is_holiday, name, ... }
  if (dataObj.date || dataObj.tanggal) {
    if (dataObj.is_holiday === false && dataObj.is_joint_leave !== true && !dataObj.name && !dataObj.nama) {
      return [];
    }
    return [dataObj];
  }

  // Fallback jika berbentuk dictionary { "2026-01-01": "Tahun Baru" | { name, ... } }
  const mapEntries = [];
  for (const [k, v] of Object.entries(dataObj)) {
    if (!ISO_DATE_REGEX.test(k)) continue;
    if (typeof v === "string") {
      mapEntries.push({ date: k, name: v });
    } else if (v && typeof v === "object") {
      mapEntries.push({ date: k, ...v });
    }
  }
  return mapEntries;
}

function normalizeGlianaResponse(payload, expectedYear) {
  const rows = extractGlianaRawItems(payload);
  const entries = rows
    .map((item) => {
      if (!item || typeof item !== "object") return null;
      const date = normalizeDateIso(
        item.date || item.tanggal || item.holiday_date || item.tgl || item.day,
        expectedYear
      );
      const name = String(
        item.name ||
          item.nama ||
          item.holiday_name ||
          item.keterangan ||
          item.description ||
          item.summary ||
          item.title ||
          item.event ||
          ""
      ).trim();
      if (!date || !name) return null;
      return {
        date,
        name,
        isJointLeave: inferJointLeave(item, name),
      };
    })
    .filter(Boolean);
  return dedupeAndSortHolidays(entries);
}

async function fetchJsonWithTimeout(url, headers, fetchImpl, timeoutMs) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetchImpl(url, {
      method: "GET",
      headers,
      signal: controller.signal,
    });
    if (!response || !response.ok) {
      const status = response ? response.status : "NO_RESPONSE";
      throw new Error(`HTTP ${status}`);
    }
    return await response.json();
  } finally {
    clearTimeout(timer);
  }
}

async function fetchPrimaryApiIndonesia({ year, apiKey, fetchImpl, timeoutMs }) {
  const cleanKey = String(apiKey || "").trim();
  if (!cleanKey) {
    throw new Error("API_KEY_KALENDER_INDONESIA belum dikonfigurasi di server.");
  }
  const url = `${PRIMARY_BASE_URL}?tahun=${encodeURIComponent(String(year))}`;
  const payload = await fetchJsonWithTimeout(
    url,
    {
      Accept: "application/json",
      "x-api-key": cleanKey,
    },
    fetchImpl,
    timeoutMs
  );
  const holidays = normalizeApiIndonesiaResponse(payload, year);
  if (holidays.length === 0) {
    throw new Error("Respons API Indonesia kosong atau tidak mengandung hari libur valid.");
  }
  return { provider: "apiindonesia", holidays };
}

async function fetchFallbackGlianaAi({ year, fetchImpl, timeoutMs }) {
  const url = `${FALLBACK_BASE_URL}?year=${encodeURIComponent(String(year))}`;
  const payload = await fetchJsonWithTimeout(
    url,
    { Accept: "application/json" },
    fetchImpl,
    timeoutMs
  );
  const holidays = normalizeGlianaResponse(payload, year);
  if (holidays.length === 0) {
    throw new Error("Respons fallback GlianaAI kosong atau struktur tidak dikenali.");
  }
  return { provider: "glianalabs", holidays };
}

function parseUpdatedAtMs(updatedAt) {
  if (!updatedAt) return NaN;
  if (typeof updatedAt === "string" || typeof updatedAt === "number") {
    return Date.parse(String(updatedAt));
  }
  if (typeof updatedAt.toMillis === "function") {
    return updatedAt.toMillis();
  }
  if (typeof updatedAt.seconds === "number") {
    return updatedAt.seconds * 1000;
  }
  return NaN;
}

function normalizeCachedDocument(docData, fallbackYear) {
  if (!docData || typeof docData !== "object") return null;
  const year = Number.isInteger(docData.year) ? docData.year : fallbackYear;
  const provider =
    docData.provider === "apiindonesia" || docData.provider === "glianalabs"
      ? docData.provider
      : "apiindonesia";
  const updatedMs = parseUpdatedAtMs(docData.updatedAt);
  const updatedAt = Number.isFinite(updatedMs)
    ? new Date(updatedMs).toISOString()
    : "";
  const rawHolidays = Array.isArray(docData.holidays) ? docData.holidays : [];
  const holidays = dedupeAndSortHolidays(
    rawHolidays
      .map((item) => {
        if (!item || typeof item !== "object") return null;
        const date = normalizeDateIso(item.date, year);
        const name = String(item.name || "").trim();
        if (!date || !name) return null;
        return { date, name, isJointLeave: Boolean(item.isJointLeave) };
      })
      .filter(Boolean)
  );
  if (holidays.length === 0) return null;
  return { year, provider, updatedAt, holidays };
}

function isCacheFresh(cachedDoc, nowMs = Date.now(), ttlMs = CACHE_TTL_MS) {
  if (!cachedDoc || !Array.isArray(cachedDoc.holidays) || cachedDoc.holidays.length === 0) {
    return false;
  }
  const updatedMs = parseUpdatedAtMs(cachedDoc.updatedAt);
  if (!Number.isFinite(updatedMs)) return false;
  const ageMs = nowMs - updatedMs;
  return ageMs >= 0 && ageMs < ttlMs;
}

/**
 * Mengambil hari libur nasional & cuti bersama Indonesia untuk 1 tahun
 * menggunakan pola Cache-First (1 Firestore Read/Write per tahun, TTL 7 hari),
 * fallback otomatis ke GlianaAI, dan perlindungan Stale-If-Error.
 */
async function getHolidaysForYear({
  db,
  year,
  forceRefresh = false,
  env = process.env,
  fetchImpl = globalThis.fetch,
  nowMs = Date.now(),
  ttlMs = CACHE_TTL_MS,
  timeoutMs = DEFAULT_TIMEOUT_MS,
}) {
  const yearCheck = validateAllowedYear(year, nowMs);
  if (!yearCheck.ok) {
    const err = new Error(yearCheck.error);
    err.statusCode = yearCheck.status;
    err.allowedYears = yearCheck.allowedYears;
    throw err;
  }
  const targetYear = yearCheck.year;
  const docRef = db.collection(COLLECTION_NAME).doc(String(targetYear));

  // 1) Cache-First: selalu baca 1 dokumen per tahun dari Firestore terlebih dahulu
  let cachedDoc = null;
  try {
    const snap = await docRef.get();
    if (snap && snap.exists) {
      cachedDoc = normalizeCachedDocument(snap.data(), targetYear);
    }
  } catch (readErr) {
    console.warn(`[holidayService] Gagal membaca cache Firestore tahun ${targetYear}:`, readErr.message);
  }

  if (!forceRefresh && cachedDoc && isCacheFresh(cachedDoc, nowMs, ttlMs)) {
    return {
      ...cachedDoc,
      cacheStatus: "fresh",
      warning: null,
    };
  }

  // 2) Cache miss / kadaluarsa (> 7 hari) / refresh paksa -> Primary API Indonesia
  let primaryError = null;
  let freshResult = null;
  try {
    freshResult = await fetchPrimaryApiIndonesia({
      year: targetYear,
      apiKey: env.API_KEY_KALENDER_INDONESIA,
      fetchImpl,
      timeoutMs,
    });
  } catch (err) {
    primaryError = err;
    console.warn(`[holidayService] Primary API Indonesia gagal (${targetYear}):`, err.message);
  }

  // 3) Fallback otomatis -> GlianaAI (gratis tanpa API key)
  let fallbackError = null;
  if (!freshResult) {
    try {
      freshResult = await fetchFallbackGlianaAi({
        year: targetYear,
        fetchImpl,
        timeoutMs,
      });
    } catch (err) {
      fallbackError = err;
      console.warn(`[holidayService] Fallback GlianaAI gagal (${targetYear}):`, err.message);
    }
  }

  // 4) Jika berhasil -> normalisasi & simpan 1 dokumen ke Firestore
  if (freshResult) {
    const normalizedDoc = {
      year: targetYear,
      provider: freshResult.provider,
      updatedAt: new Date(nowMs).toISOString(),
      holidays: freshResult.holidays,
    };
    try {
      await docRef.set(normalizedDoc);
    } catch (writeErr) {
      console.warn(`[holidayService] Gagal menyimpan cache Firestore tahun ${targetYear}:`, writeErr.message);
    }
    return {
      ...normalizedDoc,
      cacheStatus: "updated",
      warning: primaryError ? `Primary API gagal (${primaryError.message}); menggunakan fallback GlianaAI.` : null,
    };
  }

  // 5) Stale-If-Error: jika kedua API gagal tetapi cache lama tersedia, kembalikan cache lama
  if (cachedDoc) {
    return {
      ...cachedDoc,
      cacheStatus: "stale_fallback",
      warning: `Kedua API eksternal gagal; menampilkan cache lama (${cachedDoc.updatedAt}). Primary: ${primaryError?.message || "-"} | Fallback: ${fallbackError?.message || "-"}`,
    };
  }

  const err = new Error(
    `Gagal memuat kalender libur tahun ${targetYear} dari API Indonesia (${primaryError?.message || "-"}) maupun GlianaAI (${fallbackError?.message || "-"}), dan tidak ada cache tersimpan.`
  );
  err.statusCode = 502;
  throw err;
}

/**
 * Helper cepat untuk kalender bulanan (hemat kuota: tetap hanya 1 Firestore read/tahun).
 */
async function getMonthlyHolidays({ month, ...options }) {
  const m = Number.parseInt(String(month ?? ""), 10);
  if (!Number.isFinite(m) || m < 1 || m > 12) {
    const err = new Error("Parameter bulan harus bernilai 1 sampai 12.");
    err.statusCode = 400;
    throw err;
  }
  const yearData = await getHolidaysForYear(options);
  const prefix = `${yearData.year}-${String(m).padStart(2, "0")}-`;
  return {
    ...yearData,
    month: m,
    holidays: yearData.holidays.filter((h) => h.date.startsWith(prefix)),
  };
}

/**
 * Helper cepat untuk mengecek apakah suatu tanggal (YYYY-MM-DD) adalah
 * tanggal merah, cuti bersama, akhir pekan, atau hari kerja.
 */
async function checkDateHolidayStatus({ dateIso, ...options }) {
  const match = String(dateIso ?? "").trim().match(ISO_DATE_REGEX);
  if (!match) {
    const err = new Error("Format tanggal harus YYYY-MM-DD.");
    err.statusCode = 400;
    throw err;
  }
  const year = Number.parseInt(match[1], 10);
  const month = Number.parseInt(match[2], 10);
  const day = Number.parseInt(match[3], 10);
  if (!isRealCalendarDate(year, month, day)) {
    const err = new Error(`Tanggal ${dateIso} tidak valid.`);
    err.statusCode = 400;
    throw err;
  }

  const yearData = await getHolidaysForYear({ ...options, year });
  const matched = yearData.holidays.filter((h) => h.date === dateIso);
  const isJointLeave = matched.some((h) => h.isJointLeave);
  const isNationalHoliday = matched.some((h) => !h.isJointLeave);
  const dow = new Date(Date.UTC(year, month - 1, day)).getUTCDay();
  const isWeekend = dow === 0 || dow === 6;

  return {
    date: dateIso,
    year,
    provider: yearData.provider,
    updatedAt: yearData.updatedAt,
    cacheStatus: yearData.cacheStatus,
    warning: yearData.warning,
    isHoliday: matched.length > 0,
    isNationalHoliday,
    isJointLeave,
    isWeekend,
    isWorkingDay: !isWeekend && !isNationalHoliday && !isJointLeave,
    holidays: matched,
  };
}

module.exports = {
  COLLECTION_NAME,
  CACHE_TTL_MS,
  WIB_TIME_ZONE,
  PRIMARY_BASE_URL,
  FALLBACK_BASE_URL,
  getCurrentYearWib,
  getAllowedYearRange,
  validateAllowedYear,
  normalizeDateIso,
  normalizeApiIndonesiaResponse,
  normalizeGlianaResponse,
  isCacheFresh,
  getHolidaysForYear,
  getMonthlyHolidays,
  checkDateHolidayStatus,
};
