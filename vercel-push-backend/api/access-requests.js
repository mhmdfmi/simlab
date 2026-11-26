const crypto = require("node:crypto");
const {
  ensureAdminInitialized,
  extractBearerToken,
  isPermanentCreatorEmail,
  normalizeEmail,
  parseJsonBody,
  verifyPermanentCreatorCaller,
} = require("../lib/firebase-admin");

const VALID_ASSIGNABLE_ROLES = new Set([
  "staf_lab",
  "kepala_lab_tik",
  "kaprog",
  "creator_web",
]);

function cleanText(val, maxLen = 200) {
  return String(val || "").trim().slice(0, maxLen);
}

function getFieldValue(admin, deps) {
  return (
    (admin && admin.FieldValue) ||
    (deps && deps.FieldValue) ||
    require("firebase-admin/firestore").FieldValue
  );
}

function isValidCronAuth(req) {
  const secret = String(process.env.CRON_SECRET || "").trim();
  if (!secret) return false;
  const bearer = extractBearerToken(req);
  if (!bearer) return false;
  const a = Buffer.from(bearer);
  const b = Buffer.from(secret);
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

async function purgeUserRecordAndAuth({ admin, db, uid, email, reason, actorId, actorName, auditAction, fieldValue }) {
  const cleanUid = cleanText(uid, 128);
  const cleanEmail = normalizeEmail(email);
  if (!cleanUid || isPermanentCreatorEmail(cleanEmail)) {
    return { deleted: false, skipped: true };
  }

  let authDeleted = false;
  try {
    await admin.auth.deleteUser(cleanUid);
    authDeleted = true;
  } catch (err) {
    if (err && err.code === "auth/user-not-found") {
      authDeleted = true;
    } else {
      throw err;
    }
  }

  const batch = db.batch();
  batch.delete(db.collection("access_requests").doc(cleanUid));
  batch.delete(db.collection("users").doc(cleanUid));

  const auditId = crypto.randomUUID ? crypto.randomUUID() : `audit_${Date.now()}_${cleanUid.slice(0, 6)}`;
  batch.set(db.collection("audit_logs").doc(auditId), {
    actorId: cleanText(actorId || "SYSTEM_AUTO", 128),
    actorName: cleanText(actorName || "SIMLAB Security Auto-Cleanup", 120),
    actorRole: "creator_web",
    action: auditAction,
    entityType: "ACCESS_REQUEST",
    entityId: cleanUid,
    labId: "GLOBAL",
    majorId: "ALL",
    majorCode: "ALL",
    details: `${reason} (${cleanEmail || cleanUid})`,
    timestamp: fieldValue.serverTimestamp(),
  });

  await batch.commit();
  return { deleted: true, authDeleted };
}

async function handleCleanup({ admin, deps, actorId, actorName, nowMs = Date.now(), res }) {
  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);

  const pendingSnap = await db
    .collection("access_requests")
    .where("status", "==", "PENDING")
    .get();

  let deletedCount = 0;
  let scannedCount = 0;
  const errors = [];

  for (const doc of pendingSnap.docs) {
    scannedCount += 1;
    const data = doc.data() || {};
    const expiresAtMs = Number(data.expiresAtMs || 0);
    if (expiresAtMs <= 0 || nowMs < expiresAtMs) continue;

    try {
      const outcome = await purgeUserRecordAndAuth({
        admin,
        db,
        uid: doc.id,
        email: data.email || "",
        reason: "Permintaan akses otomatis dibatalkan & dihapus setelah 24 jam tanpa persetujuan",
        actorId: actorId || "SYSTEM_CRON",
        actorName: actorName || "SIMLAB Security Auto-Cleanup",
        auditAction: "AUTO_EXPIRED_REJECT",
        fieldValue,
      });
      if (outcome.deleted) {
        deletedCount += 1;
      }
    } catch (err) {
      errors.push({ uid: doc.id, error: err && err.message ? err.message : String(err) });
    }
  }

  return res.status(200).json({
    ok: true,
    action: "cleanup",
    scannedCount,
    deletedCount,
    errorCount: errors.length,
    errors,
  });
}

async function handleApprove({ decodedToken, creatorInfo, body, admin, deps, res }) {
  const targetUid = cleanText(body.targetUid, 128);
  const roleRaw = cleanText(body.role, 32).toLowerCase();
  const role = VALID_ASSIGNABLE_ROLES.has(roleRaw) ? roleRaw : "";
  const majorId = cleanText(body.assignedMajorId, 64);
  const majorCode = cleanText(body.assignedMajorCode, 32).toUpperCase();
  const labIds = Array.isArray(body.assignedLabIds)
    ? Array.from(new Set(body.assignedLabIds.map((l) => cleanText(l, 32).toUpperCase()).filter((l) => l && l !== "ALL")))
    : [];

  if (!targetUid || targetUid.includes("/")) {
    return res.status(400).json({ ok: false, error: "targetUid tidak valid." });
  }
  if (!role) {
    return res.status(400).json({ ok: false, error: "Role yang dipilih tidak valid." });
  }
  if (!majorId || !majorCode) {
    return res.status(400).json({ ok: false, error: "Jurusan utama wajib dipilih." });
  }

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const reqRef = db.collection("access_requests").doc(targetUid);
  const userRef = db.collection("users").doc(targetUid);

  let errorOut = null;
  let approvedEmail = "";

  await db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(reqRef);
    const userSnap = await tx.get(userRef);

    if (!reqSnap.exists && !userSnap.exists) {
      errorOut = { status: 404, message: "Permintaan akses pengguna tidak ditemukan." };
      return;
    }
    const reqData = reqSnap.exists ? reqSnap.data() || {} : {};
    const userData = userSnap.exists ? userSnap.data() || {} : {};
    approvedEmail = normalizeEmail(userData.email || reqData.email);

    if (isPermanentCreatorEmail(approvedEmail)) {
      errorOut = { status: 400, message: "Akun Creator Web Permanen sudah memiliki akses penuh." };
      return;
    }

    const displayName = cleanText(userData.name || reqData.displayName || "Pengelola Lab", 120);
    const userUpdates = {
      email: approvedEmail,
      name: displayName,
      role,
      status: "ACTIVE",
      approvedBy: decodedToken.uid,
      assignedMajorId: majorId,
      assignedMajorCode: majorCode,
      assignedLabIds: labIds,
      banned: false,
      isSystemOwner: role === "creator_web",
      updatedAt: fieldValue.serverTimestamp(),
    };
    if (!userSnap.exists) {
      userUpdates.createdAt = fieldValue.serverTimestamp();
    }

    tx.set(userRef, userUpdates, { merge: true });
    if (reqSnap.exists) {
      tx.update(reqRef, {
        status: "APPROVED",
        decidedByUid: decodedToken.uid,
        decidedByName: cleanText(decodedToken.name || creatorInfo.email, 120),
        updatedAt: fieldValue.serverTimestamp(),
      });
    }
  });

  if (errorOut) {
    return res.status(errorOut.status).json({ ok: false, error: errorOut.message });
  }

  return res.status(200).json({
    ok: true,
    action: "approve",
    targetUid,
    email: approvedEmail,
    status: "ACTIVE",
  });
}

async function handleRejectOrDelete({ action, decodedToken, creatorInfo, body, admin, deps, res }) {
  const targetUid = cleanText(body.targetUid, 128);
  const reason = cleanText(body.reason, 200) || (
    action === "delete_user"
      ? "Akun dihapus permanen oleh Creator Web"
      : "Permintaan akses ditolak oleh Creator Web"
  );
  if (!targetUid || targetUid.includes("/")) {
    return res.status(400).json({ ok: false, error: "targetUid tidak valid." });
  }
  if (targetUid === decodedToken.uid) {
    return res.status(400).json({ ok: false, error: "Anda tidak dapat menghapus akun Anda sendiri." });
  }

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const reqSnap = await db.collection("access_requests").doc(targetUid).get().catch(() => null);
  const userSnap = await db.collection("users").doc(targetUid).get().catch(() => null);
  const targetEmail = normalizeEmail(
    (userSnap && userSnap.exists ? userSnap.get("email") : "") ||
    (reqSnap && reqSnap.exists ? reqSnap.get("email") : "")
  );

  if (isPermanentCreatorEmail(targetEmail)) {
    return res.status(403).json({ ok: false, error: "Akun Creator Web Permanen terlindungi dan tidak dapat dihapus." });
  }

  const result = await purgeUserRecordAndAuth({
    admin,
    db,
    uid: targetUid,
    email: targetEmail,
    reason,
    actorId: decodedToken.uid,
    actorName: cleanText(decodedToken.name || creatorInfo.email, 120),
    auditAction: action === "delete_user" ? "DELETE_USER" : "REJECT_ACCESS_REQUEST",
    fieldValue,
  });

  return res.status(200).json({
    ok: true,
    action,
    targetUid,
    deleted: result.deleted,
    authDeleted: result.authDeleted,
  });
}

async function handleExpireSelf({ decodedToken, admin, deps, nowMs = Date.now(), res }) {
  const uid = cleanText(decodedToken.uid, 128);
  const email = normalizeEmail(decodedToken.email);
  if (!uid) {
    return res.status(401).json({ ok: false, error: "UID tidak valid." });
  }
  if (isPermanentCreatorEmail(email)) {
    return res.status(400).json({ ok: false, error: "Akun Creator Web tidak dapat kedaluwarsa." });
  }

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const reqSnap = await db.collection("access_requests").doc(uid).get().catch(() => null);
  const userSnap = await db.collection("users").doc(uid).get().catch(() => null);

  if (userSnap && userSnap.exists && userSnap.get("status") === "ACTIVE" && userSnap.get("banned") !== true) {
    return res.status(409).json({ ok: false, error: "Akun sudah aktif disetujui." });
  }

  const expiresAtMs = Number(
    (reqSnap && reqSnap.exists ? reqSnap.get("expiresAtMs") : 0) ||
    (userSnap && userSnap.exists ? userSnap.get("expiresAtMs") : 0) ||
    0
  );

  if (expiresAtMs > 0 && nowMs < expiresAtMs) {
    return res.status(403).json({
      ok: false,
      error: "Masa tunggu 24 jam belum berakhir.",
      remainingMs: expiresAtMs - nowMs,
    });
  }

  await purgeUserRecordAndAuth({
    admin,
    db,
    uid,
    email,
    reason: "Permintaan akses melewati batas waktu 24 jam dan otomatis dihapus",
    actorId: uid,
    actorName: email || "Pemohon Akses",
    auditAction: "AUTO_EXPIRED_REJECT",
    fieldValue,
  });

  return res.status(200).json({
    ok: true,
    action: "expire_self",
    expiredDeleted: true,
  });
}

function createHandler(deps = {}) {
  const initAdmin = deps.ensureAdminInitialized || ensureAdminInitialized;
  const getNowMs = deps.nowMs || (() => Date.now());

  return async function handler(req, res) {
    res.setHeader("Cache-Control", "no-store");
    if (req.method !== "GET" && req.method !== "POST") {
      return res.status(405).json({ ok: false, error: "Method not allowed" });
    }

    let admin;
    try {
      admin = initAdmin();
    } catch (err) {
      return res.status(503).json({ ok: false, error: err.message });
    }

    try {
      // Vercel Cron atau trigger terjadwal eksternal menggunakan CRON_SECRET
      if (isValidCronAuth(req)) {
        const bodyAction = req.method === "POST" ? cleanText(parseJsonBody(req.body).action, 32) : "cleanup";
        if (req.method === "GET" || bodyAction === "cleanup") {
          return await handleCleanup({
            admin,
            deps,
            actorId: "VERCEL_CRON",
            actorName: "Vercel Scheduled Security Cleanup",
            nowMs: getNowMs(),
            res,
          });
        }
      }

      if (req.method === "GET") {
        return res.status(401).json({ ok: false, error: "Unauthorized cron request" });
      }

      const token = extractBearerToken(req);
      if (!token) {
        return res.status(401).json({ ok: false, error: "Missing Firebase ID Token" });
      }

      let decodedToken;
      try {
        decodedToken = await admin.auth.verifyIdToken(token);
      } catch {
        return res.status(401).json({ ok: false, error: "Invalid Firebase ID Token" });
      }

      let body;
      try {
        body = parseJsonBody(req.body);
      } catch {
        return res.status(400).json({ ok: false, error: "Invalid JSON body" });
      }

      const action = cleanText(body.action, 32).toLowerCase();
      if (action === "expire_self") {
        return await handleExpireSelf({
          decodedToken,
          admin,
          deps,
          nowMs: getNowMs(),
          res,
        });
      }

      const creatorCheck = await verifyPermanentCreatorCaller(admin, decodedToken);
      if (!creatorCheck.ok) {
        return res.status(403).json({ ok: false, error: creatorCheck.reason });
      }

      if (action === "approve") {
        return await handleApprove({
          decodedToken,
          creatorInfo: creatorCheck,
          body,
          admin,
          deps,
          res,
        });
      }
      if (action === "reject" || action === "delete_user") {
        return await handleRejectOrDelete({
          action,
          decodedToken,
          creatorInfo: creatorCheck,
          body,
          admin,
          deps,
          res,
        });
      }
      if (action === "cleanup") {
        return await handleCleanup({
          admin,
          deps,
          actorId: decodedToken.uid,
          actorName: cleanText(decodedToken.name || creatorCheck.email, 120),
          nowMs: getNowMs(),
          res,
        });
      }

      return res.status(400).json({ ok: false, error: "Aksi tidak dikenali." });
    } catch (err) {
      return res.status(500).json({
        ok: false,
        error: err && err.message ? err.message : "Server error",
      });
    }
  };
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;

module.exports = defaultHandler;
