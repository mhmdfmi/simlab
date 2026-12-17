const crypto = require("node:crypto");
const {
  ensureAdminInitialized,
  extractBearerToken,
  isPermanentCreatorEmail,
  normalizeEmail,
  parseJsonBody,
  parseWebClientConfigFromEnv,
  verifyPermanentCreatorCaller,
} = require("../lib/firebase-admin");
const { runRetentionCleanup } = require("../lib/retention-cleanup");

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

async function resolveAndDeleteAuthUsers(auth, candidateUids, cleanEmail) {
  let authDeleted = false;
  const uidsToDelete = new Set();
  for (const rawUid of candidateUids || []) {
    const cleanUid = cleanText(rawUid, 128);
    if (cleanUid) {
      uidsToDelete.add(cleanUid);
    }
  }
  if (cleanEmail && auth && typeof auth.getUserByEmail === "function") {
    try {
      const byEmail = await auth.getUserByEmail(cleanEmail);
      if (byEmail && byEmail.uid) {
        uidsToDelete.add(String(byEmail.uid).trim());
      }
    } catch (err) {
      if (!err || (err.code !== "auth/user-not-found" && err.code !== "auth/invalid-email")) {
        throw err;
      }
    }
  }

  for (const uid of uidsToDelete) {
    try {
      await auth.deleteUser(uid);
      authDeleted = true;
    } catch (err) {
      if (err && (err.code === "auth/user-not-found" || err.code === "auth/invalid-uid")) {
        authDeleted = true;
      } else {
        throw err;
      }
    }
  }
  return {
    authDeleted,
    resolvedUids: Array.from(uidsToDelete),
  };
}

async function deleteAuthUserIfPresent(auth, cleanUid, cleanEmail) {
  const result = await resolveAndDeleteAuthUsers(auth, cleanUid ? [cleanUid] : [], cleanEmail);
  return result.authDeleted;
}

async function collectMatchingDocRefs(collectionRef, field, value, targetMap) {
  if (!value || typeof collectionRef.where !== "function") return;
  try {
    const snap = await collectionRef.where(field, "==", value).get();
    if (snap && Array.isArray(snap.docs)) {
      for (const d of snap.docs) {
        if (d && d.ref && d.id) {
          targetMap.set(d.id, d.ref);
        }
      }
    }
  } catch {
    // Best-effort cleanup query
  }
}

async function purgeUserRecordAndAuth({ admin, db, uid, email, reason, actorId, actorName, auditAction, fieldValue }) {
  const cleanUid = cleanText(uid, 128);
  const cleanEmail = normalizeEmail(email);
  if (!cleanUid || isPermanentCreatorEmail(cleanEmail)) {
    return { deleted: false, skipped: true };
  }

  const authDeleted = await deleteAuthUserIfPresent(admin.auth, cleanUid, cleanEmail);

  const usersCol = db.collection("users");
  const requestsCol = db.collection("access_requests");
  const invitesCol = db.collection("user_invitations");

  const userRefs = new Map([[cleanUid, usersCol.doc(cleanUid)]]);
  const requestRefs = new Map([[cleanUid, requestsCol.doc(cleanUid)]]);
  const inviteRefs = new Map();

  if (cleanEmail) {
    const preRegId = cleanEmail.replace(/\//g, "_");
    userRefs.set(preRegId, usersCol.doc(preRegId));
    await collectMatchingDocRefs(usersCol, "email", cleanEmail, userRefs);
    await collectMatchingDocRefs(requestsCol, "email", cleanEmail, requestRefs);
    await collectMatchingDocRefs(invitesCol, "email", cleanEmail, inviteRefs);
  }
  await collectMatchingDocRefs(invitesCol, "claimedUid", cleanUid, inviteRefs);

  const batch = db.batch();
  for (const ref of requestRefs.values()) {
    batch.delete(ref);
  }
  for (const ref of userRefs.values()) {
    batch.delete(ref);
  }
  for (const ref of inviteRefs.values()) {
    batch.delete(ref);
  }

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
    createdAt: fieldValue.serverTimestamp(),
    timestamp: fieldValue.serverTimestamp(),
  });

  await batch.commit();
  return { deleted: true, authDeleted, deletedInvitesCount: inviteRefs.size };
}

const PROCUREMENT_AUTO_PASS_MS = 24 * 60 * 60 * 1000;
const SATISFIED_PROCUREMENT_STAGE_STATES = new Set([
  "APPROVED",
  "SKIPPED",
  "AUTO_PASSED_24H",
]);

function extractTimestampMillis(val) {
  if (val == null) return 0;
  if (typeof val === "number") return Number.isFinite(val) ? val : 0;
  if (typeof val.toMillis === "function") return val.toMillis();
  if (val instanceof Date) return Number.isFinite(val.getTime()) ? val.getTime() : 0;
  if (typeof val === "object") {
    if (typeof val._seconds === "number") return val._seconds * 1000;
    if (typeof val.seconds === "number") return val.seconds * 1000;
  }
  if (typeof val === "string") {
    const parsed = Date.parse(val);
    return Number.isFinite(parsed) ? parsed : 0;
  }
  return 0;
}

function resolveProcurementApprovedAtMs(data) {
  const directApproved = extractTimestampMillis(data.approvedAt);
  if (directApproved > 0) return directApproved;
  const approvals = data.approvals || {};
  const kepAt = extractTimestampMillis(approvals.kepalaLab && approvals.kepalaLab.at);
  const kapAt = extractTimestampMillis(approvals.kaprog && approvals.kaprog.at);
  const maxStageAt = Math.max(kepAt, kapAt);
  if (maxStageAt > 0) return maxStageAt;
  return (
    extractTimestampMillis(data.updatedAt) ||
    extractTimestampMillis(data.submittedAt) ||
    extractTimestampMillis(data.createdAt)
  );
}

async function runProcurementAutoPass24h({ db, fieldValue, nowMs, actorId, actorName }) {
  let autoPassedProcurementCount = 0;
  const errors = [];
  try {
    const policySnap = await db.collection("system_config").doc("operational_policy").get();
    const policyData = policySnap && policySnap.exists ? (policySnap.data() || {}) : {};
    if (policyData.autoPassProcurementAfter24h !== true) {
      return { autoPassedProcurementCount: 0, errors: [] };
    }

    const procSnap = await db
      .collection("procurement_requests")
      .where("status", "==", "APPROVED")
      .get();

    const nowDate = new Date(nowMs);
    const effectiveActorId = cleanText(actorId || "SYSTEM_AUTO_24H", 128);
    const effectiveActorName = cleanText(actorName || "Sistem Auto-Pass 24 Jam", 120);

    for (const doc of procSnap.docs || []) {
      const data = doc.data() || {};
      const approvedMs = resolveProcurementApprovedAtMs(data);
      if (approvedMs <= 0 || nowMs - approvedMs < PROCUREMENT_AUTO_PASS_MS) continue;

      const items = Array.isArray(data.items) ? data.items : [];
      const existingDecisions =
        data.itemDecisions && typeof data.itemDecisions === "object" ? data.itemDecisions : {};
      const normalizedDecisions = {};
      for (let i = 0; i < items.length; i += 1) {
        const key = String(i);
        const cur = existingDecisions[key];
        const curDecision =
          cur && String(cur.decision || "").trim().toUpperCase() === "REJECTED"
            ? "REJECTED"
            : "ACCEPTED";
        normalizedDecisions[key] = {
          decision: curDecision,
          note: cleanText(cur && cur.note, 300),
        };
      }

      const prevTimeline = Array.isArray(data.timeline) ? data.timeline : [];
      const updatedTimeline = [
        ...prevTimeline,
        {
          action: "AUTO_PASSED_CREATOR_24H",
          byUid: effectiveActorId,
          byName: effectiveActorName,
          byRole: "system",
          at: nowDate,
          note: "Lolos penyaringan otomatis ke Tersaring setelah 24 jam tanpa respons Creator Web.",
        },
      ].slice(-60);

      const requestNo = cleanText(data.requestNo || doc.id, 60);
      const title = cleanText(data.title || "Pengajuan", 120);
      const auditId = crypto.randomUUID
        ? crypto.randomUUID()
        : `audit_proc_24h_${Date.now()}_${doc.id.slice(0, 6)}`;

      try {
        const batch = db.batch();
        batch.update(doc.ref, {
          status: "SCREENED",
          itemDecisions: normalizedDecisions,
          creatorReview: {
            state: "SCREENED",
            byUid: "SYSTEM_AUTO_24H",
            byName: effectiveActorName,
            byRole: "system",
            at: nowDate,
            note: "Lolos penyaringan otomatis ke Tersaring setelah 24 jam tanpa respons Creator Web.",
            byNip: "",
            byPosition: "",
          },
          timeline: updatedTimeline,
          updatedAt: fieldValue.serverTimestamp(),
        });
        batch.set(db.collection("audit_logs").doc(auditId), {
          actorId: effectiveActorId,
          actorName: effectiveActorName,
          actorRole: "system",
          action: "AUTO_PASS_PROCUREMENT_24H",
          entityType: "PROCUREMENT_REQUEST",
          entityId: doc.id,
          labId: cleanText(data.labId || "ALL", 40) || "ALL",
          majorId: cleanText(data.majorId || "ALL", 40) || "ALL",
          majorCode: cleanText(data.majorCode || "ALL", 30) || "ALL",
          details: `Auto-pass 24 jam (Disetujui -> Tersaring) untuk ${requestNo} (${title}) tanpa respons Creator Web.`,
          createdAt: fieldValue.serverTimestamp(),
          timestamp: fieldValue.serverTimestamp(),
        });
        await batch.commit();
        autoPassedProcurementCount += 1;
      } catch {
        errors.push({ procurementId: doc.id, error: "Procurement auto-pass failed" });
      }
    }
  } catch {
    errors.push({ procurementId: "policy_scan", error: "Procurement auto-pass scan failed" });
  }
  return { autoPassedProcurementCount, errors };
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
    } catch {
      errors.push({ uid: doc.id, error: "Cleanup failed" });
    }
  }

  const retention = await runRetentionCleanup({
    db,
    fieldValue,
    nowMs,
    actorId: actorId || "VERCEL_CRON",
    actorName: actorName || "SIMLAB Retention Auto-Cleanup",
  });

  const procurementAutoPass = await runProcurementAutoPass24h({
    db,
    fieldValue,
    nowMs,
    actorId: actorId || "VERCEL_CRON",
    actorName: actorName || "Sistem Auto-Pass 24 Jam",
  });

  return res.status(200).json({
    ok: true,
    action: "cleanup",
    scannedCount,
    deletedCount,
    autoPassedProcurementCount: procurementAutoPass.autoPassedProcurementCount,
    purgedNotifCount: retention.purgedNotifCount,
    archivedLogCount: retention.archivedLogCount,
    purgedLogCount: retention.purgedLogCount,
    errorCount: errors.length + retention.errors.length + procurementAutoPass.errors.length,
    errors: [...errors, ...retention.errors, ...procurementAutoPass.errors],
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

async function handleRevokeInvite({ decodedToken, creatorInfo, body, admin, deps, res }) {
  const inviteId = cleanText(body && body.inviteId, 128);
  if (!inviteId || inviteId.includes("/")) {
    return res.status(400).json({ ok: false, error: "inviteId tidak valid." });
  }

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const invitesCol = db.collection("user_invitations");
  const requestsCol = db.collection("access_requests");
  const usersCol = db.collection("users");

  const invRef = invitesCol.doc(inviteId);
  const invSnap = await invRef.get();
  const invData = invSnap && invSnap.exists ? (invSnap.data() || {}) : null;
  const invStatus = cleanText(invData && invData.status, 32).toUpperCase();

  if (invData && invStatus === "COMPLETED") {
    return res.status(409).json({
      ok: false,
      error: "Undangan ini sudah selesai diaktifkan. Gunakan Hapus Akun pada tab Pengguna.",
    });
  }

  const cleanEmail = normalizeEmail((invData && invData.email) || (body && body.email));
  const claimedUid = cleanText(invData && invData.claimedUid, 128);

  if ((!invSnap || !invSnap.exists) && !cleanEmail) {
    return res.status(404).json({ ok: false, error: "Tiket undangan tidak ditemukan." });
  }
  if (isPermanentCreatorEmail(cleanEmail)) {
    return res.status(403).json({
      ok: false,
      error: "Akun Creator Web Permanen terlindungi dan tidak dapat dicabut.",
    });
  }

  const authResult = await resolveAndDeleteAuthUsers(
    admin.auth,
    claimedUid ? [claimedUid] : [],
    cleanEmail
  );

  const inviteRefs = new Map([[inviteId, invRef]]);
  const matchedInvites = new Map();
  if (cleanEmail) {
    await collectMatchingDocRefs(invitesCol, "email", cleanEmail, matchedInvites);
  }
  if (claimedUid) {
    await collectMatchingDocRefs(invitesCol, "claimedUid", claimedUid, matchedInvites);
  }
  for (const [docId, docRef] of matchedInvites.entries()) {
    if (docId === inviteId) {
      inviteRefs.set(docId, docRef);
      continue;
    }
    const snap = await docRef.get().catch(() => null);
    const st = cleanText(snap && snap.exists ? snap.get("status") : "", 32).toUpperCase();
    if (st !== "COMPLETED") {
      inviteRefs.set(docId, docRef);
    }
  }

  const requestRefs = new Map();
  for (const uid of authResult.resolvedUids) {
    requestRefs.set(uid, requestsCol.doc(uid));
  }
  if (cleanEmail) {
    await collectMatchingDocRefs(requestsCol, "email", cleanEmail, requestRefs);
  }

  const candidateUserRefs = new Map();
  for (const uid of authResult.resolvedUids) {
    candidateUserRefs.set(uid, usersCol.doc(uid));
  }
  if (cleanEmail) {
    const preRegId = cleanEmail.replace(/\//g, "_");
    candidateUserRefs.set(preRegId, usersCol.doc(preRegId));
    await collectMatchingDocRefs(usersCol, "email", cleanEmail, candidateUserRefs);
  }
  await collectMatchingDocRefs(usersCol, "inviteId", inviteId, candidateUserRefs);

  const userRefsToDelete = new Map();
  for (const [docId, ref] of candidateUserRefs.entries()) {
    const snap = await ref.get().catch(() => null);
    if (!snap || !snap.exists) continue;
    const uData = snap.data() || {};
    const uEmail = normalizeEmail(uData.email);
    const uStatus = cleanText(uData.status, 32).toUpperCase();
    const uRole = cleanText(uData.role, 32).toLowerCase();
    if (!isPermanentCreatorEmail(uEmail) && (uStatus !== "ACTIVE" || uRole === "pending")) {
      userRefsToDelete.set(docId, ref);
    }
  }

  const batch = db.batch();
  for (const ref of inviteRefs.values()) {
    batch.delete(ref);
  }
  for (const ref of requestRefs.values()) {
    batch.delete(ref);
  }
  for (const ref of userRefsToDelete.values()) {
    batch.delete(ref);
  }

  const auditId = crypto.randomUUID
    ? crypto.randomUUID()
    : `audit_revoke_${Date.now()}_${inviteId.slice(0, 6)}`;
  batch.set(db.collection("audit_logs").doc(auditId), {
    actorId: cleanText(decodedToken.uid, 128),
    actorName: cleanText(decodedToken.name || creatorInfo.email, 120),
    actorRole: "creator_web",
    action: "REVOKE_INVITE",
    entityType: "USER_INVITATION",
    entityId: inviteId,
    labId: "GLOBAL",
    majorId: cleanText(invData && invData.assignedMajorId, 64) || "ALL",
    majorCode: cleanText(invData && invData.assignedMajorCode, 32) || "ALL",
    details: `Mencabut undangan & menghapus akun Auth/profil tertunda (${cleanEmail || inviteId})`,
    createdAt: fieldValue.serverTimestamp(),
    timestamp: fieldValue.serverTimestamp(),
  });

  await batch.commit();

  return res.status(200).json({
    ok: true,
    action: "revoke_invite",
    inviteId,
    email: cleanEmail,
    deleted: true,
    authDeleted: authResult.authDeleted,
    deletedInvitesCount: inviteRefs.size,
    deletedRequestsCount: requestRefs.size,
    deletedPendingUsersCount: userRefsToDelete.size,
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

  if (userSnap && userSnap.exists && userSnap.get("banned") === true) {
    return res.status(403).json({ ok: false, error: "Akun Anda dinonaktifkan dan tidak dapat dihapus mandiri." });
  }
  if (userSnap && userSnap.exists && userSnap.get("status") === "ACTIVE") {
    return res.status(409).json({ ok: false, error: "Akun sudah aktif disetujui." });
  }
  if (!reqSnap || !reqSnap.exists || reqSnap.get("status") !== "PENDING") {
    return res.status(403).json({ ok: false, error: "Permintaan akses tertunda tidak ditemukan." });
  }

  const expiresAtMs = Number(
    reqSnap.get("expiresAtMs") ||
    (userSnap && userSnap.exists ? userSnap.get("expiresAtMs") : 0) ||
    0
  );

  if (expiresAtMs <= 0 || nowMs < expiresAtMs) {
    return res.status(403).json({
      ok: false,
      error: "Masa tunggu 24 jam belum berakhir.",
      remainingMs: expiresAtMs > 0 ? Math.max(0, expiresAtMs - nowMs) : 0,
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

function mapIdentityToolkitInviteError(rawMessage, continueHostname) {
  const raw = String(rawMessage || "").trim() || "UNKNOWN_ERROR";
  const upper = raw.toUpperCase();
  if (upper.includes("OPERATION_NOT_ALLOWED")) {
    return (
      "Metode Email Link (passwordless sign-in) belum diaktifkan di Firebase Console: " +
      "buka Authentication -> Sign-in method -> Email/Password -> aktifkan 'Email link (passwordless sign-in)'. " +
      `(${raw})`
    );
  }
  if (upper.includes("UNAUTHORIZED_DOMAIN") || upper.includes("INVALID_CONTINUE_URI") || upper.includes("ALLOWLIST")) {
    return (
      `Domain '${continueHostname || "tautan undangan"}' belum ditambahkan di Firebase Console -> ` +
      `Authentication -> Settings -> Authorized domains. (${raw})`
    );
  }
  if (upper.includes("QUOTA_EXCEEDED") || upper.includes("TOO_MANY_ATTEMPTS")) {
    return `Kuota pengiriman email Firebase Auth terlampaui sementara. Coba lagi nanti. (${raw})`;
  }
  if (upper.includes("API_KEY") || upper.includes("API KEY")) {
    return `Konfigurasi FIREBASE_WEB_API_KEY di Vercel tidak valid atau dibatasi referer/API. (${raw})`;
  }
  return `Firebase Auth menolak pengiriman email undangan: ${raw}`;
}

async function handleSendInviteEmail({ body, admin, deps, res }) {
  const email = normalizeEmail(body && body.email);
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return res.status(400).json({ ok: false, error: "Format email tujuan tidak valid." });
  }
  if (isPermanentCreatorEmail(email)) {
    return res.status(400).json({ ok: false, error: "Email Creator Web Permanen tidak memerlukan undangan." });
  }

  const rawContinueUrl = String((body && body.continueUrl) || "").trim();
  let parsedUrl;
  try {
    parsedUrl = new URL(rawContinueUrl);
  } catch {
    return res.status(400).json({ ok: false, error: "continueUrl undangan tidak valid." });
  }
  if (parsedUrl.protocol !== "https:" || !parsedUrl.pathname.includes("/invite")) {
    return res.status(400).json({
      ok: false,
      error: "continueUrl undangan harus menggunakan HTTPS dan mengarah ke /invite.",
    });
  }

  const webConfig = parseWebClientConfigFromEnv(
    process.env,
    (admin && admin.projectId) || ""
  );
  if (!webConfig.configured || !webConfig.apiKey) {
    return res.status(503).json({
      ok: false,
      error: "FIREBASE_WEB_API_KEY atau FIREBASE_WEB_CONFIG belum diatur di Environment Variables Vercel.",
    });
  }

  const fetchFn = (deps && deps.fetch) || globalThis.fetch;
  if (typeof fetchFn !== "function") {
    return res.status(500).json({ ok: false, error: "Fetch runtime tidak tersedia pada server." });
  }

  const endpoint = `https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=${encodeURIComponent(webConfig.apiKey)}`;
  const upstreamResp = await fetchFn(endpoint, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Referer: `${parsedUrl.origin}/`,
    },
    body: JSON.stringify({
      requestType: "EMAIL_SIGNIN",
      email,
      continueUrl: parsedUrl.toString(),
      canHandleCodeInApp: true,
    }),
  });

  const payload = await upstreamResp.json().catch(() => ({}));
  if (!upstreamResp.ok) {
    const rawMsg =
      (payload && payload.error && payload.error.message) ||
      `HTTP_${upstreamResp.status}`;
    const status = upstreamResp.status >= 400 && upstreamResp.status < 500 ? upstreamResp.status : 502;
    return res.status(status).json({
      ok: false,
      code: String(rawMsg),
      error: mapIdentityToolkitInviteError(rawMsg, parsedUrl.hostname),
    });
  }

  return res.status(200).json({
    ok: true,
    action: "send_invite_email",
    email,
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
      if (action === "revoke_invite") {
        return await handleRevokeInvite({
          decodedToken,
          creatorInfo: creatorCheck,
          body,
          admin,
          deps,
          res,
        });
      }
      if (action === "send_invite_email") {
        return await handleSendInviteEmail({
          body,
          admin,
          deps,
          res,
        });
      }

      return res.status(400).json({ ok: false, error: "Aksi tidak dikenali." });
    } catch {
      return res.status(500).json({
        ok: false,
        error: "Terjadi kesalahan pada server.",
      });
    }
  };
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;

module.exports = defaultHandler;
