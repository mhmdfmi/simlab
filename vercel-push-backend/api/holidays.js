const {
  ensureAdminInitialized,
  extractBearerToken,
  parseJsonBody,
  verifyAppCheckRequest,
  verifyPermanentCreatorCaller,
} = require("../lib/firebase-admin");
const {
  checkDateHolidayStatus,
  getAllowedYearRange,
  getHolidaysForYear,
  getMonthlyHolidays,
  validateAllowedYear,
} = require("../lib/holiday-service");

const REFRESH_LIMIT_PER_MIN = 6;
const refreshRateWindows = new Map();

function checkRefreshRateLimit(key) {
  const now = Date.now();
  const windowStart = now - 60000;
  const recent = (refreshRateWindows.get(key) || []).filter((ts) => ts >= windowStart);
  if (recent.length >= REFRESH_LIMIT_PER_MIN) {
    refreshRateWindows.set(key, recent);
    return false;
  }
  recent.push(now);
  refreshRateWindows.set(key, recent);
  return true;
}

/**
 * Endpoint serverless sinkronisasi kalender hari libur Indonesia (SKB 3 Menteri).
 *
 * GET  /api/holidays                 -> Mengambil tahun berjalan & tahun depan sekaligus
 * GET  /api/holidays?year=2026       -> Mengambil 1 tahun (fokus tahun ini & tahun depan)
 * GET  /api/holidays?year=2026&month=5 -> Filter bulanan (tetap 1 read Firestore)
 * GET  /api/holidays?date=2026-12-25 -> Pengecekan cepat tanggal merah / cuti bersama
 * POST /api/holidays { year, refresh: true } -> Paksa sinkronisasi ulang (khusus Creator Web)
 */
module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");

  if (req.method !== "GET" && req.method !== "POST") {
    return res.status(405).json({ ok: false, error: "Method not allowed" });
  }

  let body = {};
  if (req.method === "POST") {
    try {
      body = parseJsonBody(req.body);
    } catch {
      return res.status(400).json({ ok: false, error: "Body JSON tidak valid." });
    }
  }

  const query = req.query || {};
  const requestedRefresh =
    req.method === "POST" ||
    String(query.refresh || body.refresh || "").toLowerCase() === "true" ||
    String(query.refresh || "") === "1";

  let admin;
  try {
    admin = ensureAdminInitialized();
  } catch (err) {
    return res.status(503).json({
      ok: false,
      error: err && err.message ? err.message : "Konfigurasi Firebase Admin belum lengkap.",
    });
  }

  const appCheckResult = await verifyAppCheckRequest({
    req,
    admin,
    res,
    routeLabel: "holidays",
  });
  if (!appCheckResult.ok) {
    return;
  }

  // Untuk force refresh, wajibkan token Firebase ID Creator Web Permanen agar kuota API terlindungi
  if (requestedRefresh) {
    const idToken = extractBearerToken(req);
    if (!idToken) {
      return res.status(401).json({
        ok: false,
        error: "Token autentikasi wajib disertakan untuk menyegarkan kalender dari API.",
      });
    }
    let decoded;
    try {
      decoded = await admin.auth.verifyIdToken(idToken);
    } catch {
      return res.status(401).json({
        ok: false,
        error: "Token autentikasi tidak valid atau sudah kedaluwarsa.",
      });
    }
    const creatorCheck = await verifyPermanentCreatorCaller(admin, decoded);
    if (!creatorCheck.ok) {
      return res.status(403).json({ ok: false, error: creatorCheck.reason });
    }
    if (!checkRefreshRateLimit(decoded.uid || creatorCheck.email)) {
      return res.status(429).json({
        ok: false,
        error: "Terlalu banyak permintaan sinkronisasi ulang. Coba lagi dalam 1 menit.",
      });
    }
  }

  const dateParam = String(query.date || body.date || "").trim();
  const yearParam = query.year !== undefined ? query.year : body.year;
  const monthParam = query.month !== undefined ? query.month : body.month;
  const allowedRange = getAllowedYearRange();

  try {
    // 1) Mode pengecekan cepat per tanggal
    if (dateParam) {
      const status = await checkDateHolidayStatus({
        db: admin.db,
        dateIso: dateParam,
        forceRefresh: requestedRefresh,
      });
      return res.status(200).json({ ok: true, allowedYears: allowedRange.years, ...status });
    }

    // 2) Mode kalender bulanan (hemat kuota: tetap 1 read Firestore per tahun)
    if (yearParam !== undefined && monthParam !== undefined && String(monthParam).trim() !== "") {
      const check = validateAllowedYear(yearParam);
      if (!check.ok) {
        return res.status(check.status).json({
          ok: false,
          error: check.error,
          allowedYears: check.allowedYears,
        });
      }
      const monthly = await getMonthlyHolidays({
        db: admin.db,
        year: check.year,
        month: monthParam,
        forceRefresh: requestedRefresh,
      });
      return res.status(200).json({ ok: true, allowedYears: allowedRange.years, ...monthly });
    }

    // 3) Mode 1 tahun spesifik
    if (yearParam !== undefined && String(yearParam).trim() !== "") {
      const check = validateAllowedYear(yearParam);
      if (!check.ok) {
        return res.status(check.status).json({
          ok: false,
          error: check.error,
          allowedYears: check.allowedYears,
        });
      }
      const yearly = await getHolidaysForYear({
        db: admin.db,
        year: check.year,
        forceRefresh: requestedRefresh,
      });
      return res.status(200).json({ ok: true, allowedYears: allowedRange.years, ...yearly });
    }

    // 4) Default: tahun berjalan + tahun depan sekaligus (maks 2 reads Firestore)
    const results = await Promise.all(
      allowedRange.years.map((yr) =>
        getHolidaysForYear({
          db: admin.db,
          year: yr,
          forceRefresh: requestedRefresh,
        })
      )
    );
    return res.status(200).json({
      ok: true,
      allowedYears: allowedRange.years,
      years: results,
    });
  } catch (err) {
    const statusCode = Number.isInteger(err && err.statusCode) ? err.statusCode : 500;
    return res.status(statusCode).json({
      ok: false,
      error: err && err.message ? err.message : "Terjadi kesalahan saat memproses kalender libur.",
      allowedYears: allowedRange.years,
    });
  }
};
