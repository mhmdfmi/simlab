const crypto = require("node:crypto");
const {
  ensureAdminInitialized,
  extractBearerToken,
  isPermanentCreatorEmail,
  normalizeEmail,
  parseJsonBody,
} = require("../lib/firebase-admin");

const VALID_ASSIGNABLE_ROLES = new Set([
  "staf_lab",
  "kepala_lab_tik",
  "kaprog",
  "creator_web",
]);

const DEFAULT_DOWNLOAD_URL = "https://github.com/mhmdfmi/simlab/releases";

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

async function handleGetInvite({ decodedToken, req, admin, res }) {
  const inviteId = cleanText((req.query && req.query.inviteId) || "", 128);
  if (!inviteId || inviteId.includes("/")) {
    return res.status(400).json({ ok: false, error: "inviteId tidak valid." });
  }

  const callerEmail = normalizeEmail(decodedToken.email);
  if (!callerEmail) {
    return res.status(403).json({ ok: false, error: "Email pengguna tidak tersedia pada token." });
  }

  const snap = await admin.db.collection("user_invitations").doc(inviteId).get();
  if (!snap.exists) {
    return res.status(404).json({ ok: false, error: "Tiket undangan tidak ditemukan." });
  }

  const inv = snap.data() || {};
  const invEmail = normalizeEmail(inv.email);
  if (invEmail !== callerEmail) {
    return res.status(403).json({
      ok: false,
      error: `Email Anda (${callerEmail}) tidak cocok dengan undangan (${invEmail}).`,
    });
  }

  if (inv.status === "REVOKED") {
    return res.status(410).json({ ok: false, error: "Undangan ini telah dicabut oleh Creator Web." });
  }
  const expiresAtMs = Number(inv.expiresAtMs || 0);
  if (inv.status === "EXPIRED" || (inv.status === "INVITED" && expiresAtMs > 0 && Date.now() > expiresAtMs)) {
    return res.status(410).json({ ok: false, error: "Tautan undangan telah kedaluwarsa. Minta Creator mengirim ulang." });
  }

  const existingUserSnap = await admin.db.collection("users").doc(decodedToken.uid).get().catch(() => null);
  const existingProfile = existingUserSnap && existingUserSnap.exists ? existingUserSnap.data() : null;

  return res.status(200).json({
    ok: true,
    invitation: {
      id: snap.id,
      email: invEmail,
      role: String(inv.role || "staf_lab"),
      assignedMajorId: String(inv.assignedMajorId || ""),
      assignedMajorCode: String(inv.assignedMajorCode || ""),
      assignedLabIds: Array.isArray(inv.assignedLabIds) ? inv.assignedLabIds : [],
      positionHint: String(inv.positionHint || ""),
      status: String(inv.status || "INVITED"),
      invitedByName: String(inv.invitedByName || "Creator Web"),
      expiresAtMs,
    },
    existingProfile: existingProfile
      ? {
          name: String(existingProfile.name || ""),
          nipNim: String(existingProfile.nipNim || ""),
          username: String(existingProfile.username || ""),
          phone: String(existingProfile.phone || ""),
          position: String(existingProfile.position || ""),
          address: String(existingProfile.address || ""),
          status: String(existingProfile.status || ""),
        }
      : null,
    downloadUrl: process.env.APP_DOWNLOAD_URL || DEFAULT_DOWNLOAD_URL,
  });
}

async function handleClaimByEmail({ decodedToken, admin, deps, res }) {
  const callerUid = cleanText(decodedToken.uid, 128);
  const callerEmail = normalizeEmail(decodedToken.email);
  const emailVerified = Boolean(decodedToken.email_verified);
  if (!callerUid || !callerEmail || !emailVerified) {
    return res.status(403).json({
      ok: false,
      error: "Email akun Google harus terverifikasi untuk klaim profil undangan.",
    });
  }

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const targetUserRef = db.collection("users").doc(callerUid);

  const completedInvites = await db
    .collection("user_invitations")
    .where("email", "==", callerEmail)
    .where("status", "==", "COMPLETED")
    .limit(1)
    .get();

  let sourceProfile = null;
  let sourceDocRefToDelete = null;
  let completedInviteDoc = completedInvites.empty ? null : completedInvites.docs[0];

  if (completedInviteDoc) {
    const inv = completedInviteDoc.data() || {};
    const prevUid = cleanText(inv.claimedUid, 128);
    if (prevUid && prevUid !== callerUid) {
      const prevUserSnap = await db.collection("users").doc(prevUid).get().catch(() => null);
      if (prevUserSnap && prevUserSnap.exists) {
        sourceProfile = prevUserSnap.data();
        sourceDocRefToDelete = prevUserSnap.ref;
      }
    }
    if (!sourceProfile) {
      sourceProfile = {
        email: callerEmail,
        name: cleanText(decodedToken.name || "Pengelola Lab", 120),
        role: String(inv.role || "staf_lab"),
        status: "ACTIVE",
        inviteId: completedInviteDoc.id,
        approvedBy: String(inv.invitedByUid || ""),
        assignedMajorId: String(inv.assignedMajorId || ""),
        assignedMajorCode: String(inv.assignedMajorCode || ""),
        assignedLabIds: Array.isArray(inv.assignedLabIds) ? inv.assignedLabIds : [],
        position: String(inv.positionHint || ""),
        banned: false,
        isSystemOwner: String(inv.role || "") === "creator_web",
      };
    }
  } else {
    const activeByEmailSnap = await db
      .collection("users")
      .where("email", "==", callerEmail)
      .where("status", "==", "ACTIVE")
      .limit(1)
      .get();
    if (!activeByEmailSnap.empty) {
      const candidateDoc = activeByEmailSnap.docs[0];
      const data = candidateDoc.data() || {};
      if (data.banned !== true) {
        sourceProfile = data;
        if (candidateDoc.id !== callerUid) {
          sourceDocRefToDelete = candidateDoc.ref;
        }
      }
    }
  }

  if (!sourceProfile || sourceProfile.banned === true) {
    return res.status(200).json({ ok: true, claimed: false });
  }

  const nowPayload = {
    email: callerEmail,
    name: cleanText(sourceProfile.name || decodedToken.name || "Pengelola Lab", 120),
    role: String(sourceProfile.role || "staf_lab"),
    status: "ACTIVE",
    inviteId: cleanText(sourceProfile.inviteId || (completedInviteDoc ? completedInviteDoc.id : ""), 128),
    approvedBy: cleanText(sourceProfile.approvedBy || "", 128),
    assignedMajorId: cleanText(sourceProfile.assignedMajorId || "", 64),
    assignedMajorCode: cleanText(sourceProfile.assignedMajorCode || "", 32).toUpperCase(),
    assignedLabIds: Array.isArray(sourceProfile.assignedLabIds) ? sourceProfile.assignedLabIds : [],
    phone: cleanText(sourceProfile.phone || "", 32),
    position: cleanText(sourceProfile.position || "", 100),
    nipNim: cleanText(sourceProfile.nipNim || "", 64),
    username: cleanText(sourceProfile.username || "", 64),
    address: cleanText(sourceProfile.address || "", 240),
    avatarBase64: String(sourceProfile.avatarBase64 || ""),
    banned: false,
    isSystemOwner: Boolean(sourceProfile.isSystemOwner || sourceProfile.role === "creator_web"),
    updatedAt: fieldValue.serverTimestamp(),
  };
  if (!sourceProfile.createdAt) {
    nowPayload.createdAt = fieldValue.serverTimestamp();
  }

  await targetUserRef.set(nowPayload, { merge: true });
  if (completedInviteDoc) {
    await completedInviteDoc.ref.update({
      claimedUid: callerUid,
      updatedAt: fieldValue.serverTimestamp(),
    }).catch(() => {});
  }
  if (sourceDocRefToDelete) {
    await sourceDocRefToDelete.delete().catch(() => {});
  }
  await db.collection("access_requests").doc(callerUid).delete().catch(() => {});

  return res.status(200).json({ ok: true, claimed: true, status: "ACTIVE" });
}

async function handleCompleteInvite({ decodedToken, body, admin, deps, res }) {
  const callerUid = cleanText(decodedToken.uid, 128);
  const callerEmail = normalizeEmail(decodedToken.email);
  if (!callerUid || !callerEmail) {
    return res.status(401).json({ ok: false, error: "Identitas pengguna tidak lengkap." });
  }
  if (isPermanentCreatorEmail(callerEmail)) {
    return res.status(400).json({
      ok: false,
      error: "Email Creator Web Permanen sudah memiliki akses sistem penuh.",
    });
  }

  const inviteId = cleanText(body.inviteId, 128);
  const name = cleanText(body.name, 120);
  const nipNim = cleanText(body.nipNim, 64);
  const username = cleanText(body.username, 64);
  const phone = cleanText(body.phone, 32);
  const position = cleanText(body.position, 100);
  const address = cleanText(body.address, 240);

  if (!inviteId || inviteId.includes("/")) {
    return res.status(400).json({ ok: false, error: "ID undangan tidak valid." });
  }
  if (name.length < 2) {
    return res.status(400).json({ ok: false, error: "Nama lengkap wajib diisi (minimal 2 karakter)." });
  }

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const inviteRef = db.collection("user_invitations").doc(inviteId);
  const userRef = db.collection("users").doc(callerUid);
  const requestRef = db.collection("access_requests").doc(callerUid);

  let outcomeError = null;
  let assignedSummary = null;

  await db.runTransaction(async (tx) => {
    const invSnap = await tx.get(inviteRef);
    if (!invSnap.exists) {
      outcomeError = { status: 404, message: "Tiket undangan tidak ditemukan." };
      return;
    }
    const inv = invSnap.data() || {};
    const invEmail = normalizeEmail(inv.email);
    if (invEmail !== callerEmail) {
      outcomeError = {
        status: 403,
        message: `Email akun (${callerEmail}) tidak cocok dengan undangan (${invEmail}).`,
      };
      return;
    }
    if (inv.status === "REVOKED") {
      outcomeError = { status: 410, message: "Undangan telah dicabut oleh Creator Web." };
      return;
    }
    const expiresAtMs = Number(inv.expiresAtMs || 0);
    if (inv.status === "EXPIRED" || (inv.status === "INVITED" && expiresAtMs > 0 && Date.now() > expiresAtMs)) {
      outcomeError = { status: 410, message: "Undangan telah kedaluwarsa." };
      return;
    }
    if (inv.status === "COMPLETED" && inv.claimedUid && inv.claimedUid !== callerUid) {
      outcomeError = { status: 409, message: "Undangan ini sudah digunakan oleh akun lain." };
      return;
    }

    const role = VALID_ASSIGNABLE_ROLES.has(String(inv.role || "").toLowerCase())
      ? String(inv.role).toLowerCase()
      : "staf_lab";
    const majorId = cleanText(inv.assignedMajorId, 64);
    const majorCode = cleanText(inv.assignedMajorCode, 32).toUpperCase();
    const labIds = Array.isArray(inv.assignedLabIds)
      ? inv.assignedLabIds.map((id) => cleanText(id, 32).toUpperCase()).filter(Boolean)
      : [];

    if (!majorId || !majorCode) {
      outcomeError = { status: 400, message: "Metadata jurusan pada tiket undangan tidak lengkap." };
      return;
    }

    const existingUserSnap = await tx.get(userRef);
    const existingData = existingUserSnap.exists ? existingUserSnap.data() || {} : {};
    if (existingData.banned === true) {
      outcomeError = { status: 403, message: "Akun Anda dinonaktifkan oleh administrator." };
      return;
    }

    const finalPosition = position || cleanText(inv.positionHint, 100);
    const userPayload = {
      email: callerEmail,
      name,
      role,
      status: "ACTIVE",
      inviteId,
      approvedBy: cleanText(inv.invitedByUid, 128),
      assignedMajorId: majorId,
      assignedMajorCode: majorCode,
      assignedLabIds: labIds,
      phone,
      position: finalPosition,
      nipNim,
      username,
      address,
      avatarBase64: String(existingData.avatarBase64 || ""),
      banned: false,
      isSystemOwner: role === "creator_web",
      updatedAt: fieldValue.serverTimestamp(),
    };
    if (!existingUserSnap.exists) {
      userPayload.createdAt = fieldValue.serverTimestamp();
    }

    tx.set(userRef, userPayload, { merge: true });
    tx.update(inviteRef, {
      status: "COMPLETED",
      claimedUid: callerUid,
      completedAtMs: Date.now(),
      updatedAt: fieldValue.serverTimestamp(),
    });
    tx.delete(requestRef);

    assignedSummary = { role, majorId, majorCode, labIds };
  });

  if (outcomeError) {
    return res.status(outcomeError.status).json({ ok: false, error: outcomeError.message });
  }

  const auditId = crypto.randomUUID ? crypto.randomUUID() : `inv_${Date.now()}`;
  await db
    .collection("audit_logs")
    .doc(auditId)
    .set({
      actorId: callerUid,
      actorName: name,
      actorRole: assignedSummary.role,
      action: "INVITE_COMPLETED",
      entityType: "USER",
      entityId: callerUid,
      labId: "GLOBAL",
      majorId: assignedSummary.majorId,
      majorCode: assignedSummary.majorCode,
      details: `${name} (${callerEmail}) menyelesaikan setup profil undangan via web Vercel (${assignedSummary.role} • ${assignedSummary.majorCode})`,
      timestamp: fieldValue.serverTimestamp(),
    })
    .catch(() => {});

  return res.status(200).json({
    ok: true,
    status: "ACTIVE",
    uid: callerUid,
    assignment: assignedSummary,
    downloadUrl: process.env.APP_DOWNLOAD_URL || DEFAULT_DOWNLOAD_URL,
  });
}

function createHandler(deps = {}) {
  const initAdmin = deps.ensureAdminInitialized || ensureAdminInitialized;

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

    const token = extractBearerToken(req);
    if (!token) {
      return res.status(401).json({ ok: false, error: "Missing Firebase ID Token" });
    }

    let decodedToken;
    try {
      decodedToken = await admin.auth.verifyIdToken(token);
    } catch {
      return res.status(401).json({ ok: false, error: "Token autentikasi Firebase tidak valid atau kedaluwarsa." });
    }

    try {
      if (req.method === "GET") {
        return await handleGetInvite({ decodedToken, req, admin, res });
      }

      let body;
      try {
        body = parseJsonBody(req.body);
      } catch {
        return res.status(400).json({ ok: false, error: "Body JSON tidak valid." });
      }

      if (cleanText(body.mode, 32) === "claim_by_email") {
        return await handleClaimByEmail({ decodedToken, admin, deps, res });
      }
      return await handleCompleteInvite({ decodedToken, body, admin, deps, res });
    } catch (err) {
      return res.status(500).json({
        ok: false,
        error: err && err.message ? err.message : "Terjadi kesalahan server.",
      });
    }
  };
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;
defaultHandler.VALID_ASSIGNABLE_ROLES = VALID_ASSIGNABLE_ROLES;

module.exports = defaultHandler;
