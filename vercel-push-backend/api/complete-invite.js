const crypto = require("node:crypto");
const {
  ensureAdminInitialized,
  extractBearerToken,
  isPermanentCreatorEmail,
  normalizeEmail,
  parseJsonBody,
  verifyAppCheckRequest,
} = require("../lib/firebase-admin");
const {
  generateUniqueUsername,
  isValidAutoUsername,
  normalizeCanonicalPosition,
  sanitizePlainText,
  validateAndSanitizeProfileInput,
} = require("../lib/profile-validation");

const VALID_ASSIGNABLE_ROLES = new Set([
  "staf_lab",
  "kepala_lab_tik",
  "kaprog",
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
  if (!callerEmail || !decodedToken.email_verified) {
    return res.status(403).json({ ok: false, error: "Email akun harus terverifikasi untuk membuka undangan." });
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
      error: "Email akun Anda tidak cocok dengan tiket undangan ini.",
    });
  }

  if (inv.status === "REVOKED") {
    return res.status(410).json({ ok: false, error: "Undangan ini telah dicabut oleh Creator Web." });
  }
  const boundUid = cleanText(inv.claimedUid, 128);
  if (boundUid && boundUid !== cleanText(decodedToken.uid, 128)) {
    return res.status(403).json({
      ok: false,
      error: "Identitas akun Firebase tidak cocok dengan tiket undangan ini.",
    });
  }
  const expiresAtMs = Number(inv.expiresAtMs || 0);
  if (inv.status === "EXPIRED" || (inv.status === "INVITED" && expiresAtMs > 0 && Date.now() > expiresAtMs)) {
    return res.status(410).json({ ok: false, error: "Tautan undangan telah kedaluwarsa. Minta Creator mengirim ulang." });
  }

  const existingUserSnap = await admin.db.collection("users").doc(decodedToken.uid).get().catch(() => null);
  const existingProfile = existingUserSnap && existingUserSnap.exists ? existingUserSnap.data() : null;
  const lockedPosition = normalizeCanonicalPosition(inv.positionHint);

  return res.status(200).json({
    ok: true,
    invitation: {
      id: snap.id,
      email: invEmail,
      role: String(inv.role || "staf_lab"),
      assignedMajorId: String(inv.assignedMajorId || ""),
      assignedMajorCode: String(inv.assignedMajorCode || ""),
      assignedLabIds: Array.isArray(inv.assignedLabIds) ? inv.assignedLabIds : [],
      positionHint: lockedPosition,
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
          addressDetail:
            existingProfile.addressDetail && typeof existingProfile.addressDetail === "object"
              ? existingProfile.addressDetail
              : null,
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

  let candidateInviteRef = null;
  let candidateUserRef = null;

  if (!completedInvites.empty) {
    const invDoc = completedInvites.docs[0];
    candidateInviteRef = invDoc.ref;
    const inv = invDoc.data() || {};
    const prevUid = cleanText(inv.claimedUid, 128);
    if (prevUid && prevUid !== callerUid) {
      candidateUserRef = db.collection("users").doc(prevUid);
    }
  } else {
    const activeByEmailSnap = await db
      .collection("users")
      .where("email", "==", callerEmail)
      .where("status", "==", "ACTIVE")
      .limit(1)
      .get();
    if (!activeByEmailSnap.empty && activeByEmailSnap.docs[0].id !== callerUid) {
      candidateUserRef = activeByEmailSnap.docs[0].ref;
    } else if (!activeByEmailSnap.empty && activeByEmailSnap.docs[0].id === callerUid) {
      candidateUserRef = targetUserRef;
    }
  }

  let claimedResult = false;
  await db.runTransaction(async (tx) => {
    const targetSnap = await tx.get(targetUserRef);
    const targetData = targetSnap.exists ? targetSnap.data() || {} : null;
    if (targetData && targetData.banned === true) {
      return;
    }

    const invSnap = candidateInviteRef ? await tx.get(candidateInviteRef) : null;
    const invData = invSnap && invSnap.exists ? invSnap.data() || {} : null;
    const srcSnap =
      candidateUserRef && candidateUserRef.id !== callerUid
        ? await tx.get(candidateUserRef)
        : targetSnap;
    const srcData = srcSnap && srcSnap.exists ? srcSnap.data() || {} : null;

    let sourceProfile = null;
    if (invData && normalizeEmail(invData.email) === callerEmail && invData.status === "COMPLETED") {
      if (srcData && srcData.banned !== true) {
        sourceProfile = srcData;
      } else if (!srcData) {
        sourceProfile = {
          email: callerEmail,
          name: cleanText(decodedToken.name || "Pengelola Lab", 120),
          role: String(invData.role || "staf_lab"),
          status: "ACTIVE",
          inviteId: invSnap.id,
          approvedBy: String(invData.invitedByUid || ""),
          assignedMajorId: String(invData.assignedMajorId || ""),
          assignedMajorCode: String(invData.assignedMajorCode || ""),
          assignedLabIds: Array.isArray(invData.assignedLabIds) ? invData.assignedLabIds : [],
          position: String(invData.positionHint || ""),
          banned: false,
          isSystemOwner: false,
        };
      }
    } else if (srcData && srcData.status === "ACTIVE" && srcData.banned !== true) {
      sourceProfile = srcData;
    }

    if (!sourceProfile || sourceProfile.banned === true) {
      return;
    }

    const rawRole = String(sourceProfile.role || "staf_lab").toLowerCase();
    const safeRole = VALID_ASSIGNABLE_ROLES.has(rawRole) ? rawRole : "staf_lab";

    const existingUsername = sanitizePlainText(sourceProfile.username || "", 64);
    const resolvedUsername = existingUsername || "";
    const nowPayload = {
      email: callerEmail,
      name: sanitizePlainText(sourceProfile.name || decodedToken.name || "Pengelola Lab", 120),
      role: safeRole,
      status: "ACTIVE",
      inviteId: cleanText(sourceProfile.inviteId || (invSnap ? invSnap.id : ""), 128),
      approvedBy: cleanText(sourceProfile.approvedBy || "", 128),
      assignedMajorId: cleanText(sourceProfile.assignedMajorId || "", 64),
      assignedMajorCode: cleanText(sourceProfile.assignedMajorCode || "", 32).toUpperCase(),
      assignedLabIds: Array.isArray(sourceProfile.assignedLabIds) ? sourceProfile.assignedLabIds : [],
      phone: sanitizePlainText(sourceProfile.phone || "", 32),
      position: sanitizePlainText(sourceProfile.position || "", 100),
      nipNim: sanitizePlainText(sourceProfile.nipNim || "", 30),
      username: resolvedUsername,
      address: sanitizePlainText(sourceProfile.address || "", 400),
      ...(sourceProfile.addressDetail && typeof sourceProfile.addressDetail === "object"
        ? { addressDetail: sourceProfile.addressDetail }
        : {}),
      avatarBase64: String(sourceProfile.avatarBase64 || ""),
      banned: false,
      isSystemOwner: false,
      updatedAt: fieldValue.serverTimestamp(),
    };
    if (!sourceProfile.createdAt) {
      nowPayload.createdAt = fieldValue.serverTimestamp();
    }

    tx.set(targetUserRef, nowPayload, { merge: true });
    if (invSnap && invSnap.exists) {
      tx.delete(invSnap.ref);
    }
    if (candidateUserRef && candidateUserRef.id !== callerUid && srcSnap && srcSnap.exists) {
      tx.delete(candidateUserRef);
    }
    tx.delete(db.collection("access_requests").doc(callerUid));
    claimedResult = true;
  });

  return res.status(200).json({ ok: true, claimed: claimedResult, status: claimedResult ? "ACTIVE" : undefined });
}

async function handleCompleteInvite({ decodedToken, body, admin, deps, res }) {
  const callerUid = cleanText(decodedToken.uid, 128);
  const callerEmail = normalizeEmail(decodedToken.email);
  if (!callerUid || !callerEmail || !decodedToken.email_verified) {
    return res.status(403).json({ ok: false, error: "Identitas dan email terverifikasi wajib tersedia." });
  }
  if (isPermanentCreatorEmail(callerEmail)) {
    return res.status(400).json({
      ok: false,
      error: "Email Creator Web Permanen sudah memiliki akses sistem penuh.",
    });
  }

  const inviteId = cleanText(body.inviteId, 128);
  if (!inviteId || inviteId.includes("/")) {
    return res.status(400).json({ ok: false, error: "ID undangan tidak valid." });
  }

  const validation = validateAndSanitizeProfileInput({
    name: body.name,
    phone: body.phone,
    nipNim: body.nipNim,
    position: "",
    address: body.address,
    addressDetail: body.addressDetail,
  });
  if (!validation.ok) {
    return res.status(400).json({ ok: false, field: validation.field, error: validation.error });
  }
  const { name, phone, nipNim, address, addressDetail } = validation.profile;

  const db = admin.db;
  const fieldValue = getFieldValue(admin, deps);
  const inviteRef = db.collection("user_invitations").doc(inviteId);
  const userRef = db.collection("users").doc(callerUid);
  const requestRef = db.collection("access_requests").doc(callerUid);
  const preGeneratedUsername = await generateUniqueUsername(db);

  let outcomeError = null;
  let assignedSummary = null;
  let finalUsername = preGeneratedUsername;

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
        message: "Email akun Anda tidak cocok dengan tiket undangan ini.",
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
    const boundUid = cleanText(inv.claimedUid, 128);
    if (boundUid && boundUid !== callerUid) {
      outcomeError = {
        status: 403,
        message: "Identitas akun Firebase tidak cocok dengan tiket undangan ini.",
      };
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

    const existingUsername = sanitizePlainText(existingData.username || "", 64);
    finalUsername = isValidAutoUsername(existingUsername)
      ? existingUsername.toUpperCase()
      : existingUsername || preGeneratedUsername;

    const finalPosition = normalizeCanonicalPosition(inv.positionHint);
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
      username: finalUsername,
      address,
      addressDetail,
      avatarBase64: String(existingData.avatarBase64 || ""),
      banned: false,
      isSystemOwner: false,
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

    assignedSummary = { role, majorId, majorCode, labIds, username: finalUsername, position: finalPosition };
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
      details: `${name} (${callerEmail}) menyelesaikan setup profil undangan via web Vercel (ID: ${finalUsername} • ${assignedSummary.role} • ${assignedSummary.majorCode})`,
      createdAt: fieldValue.serverTimestamp(),
      timestamp: fieldValue.serverTimestamp(),
    })
    .catch(() => {});

  return res.status(200).json({
    ok: true,
    status: "ACTIVE",
    uid: callerUid,
    username: finalUsername,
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

    const appCheckResult = await verifyAppCheckRequest({
      req,
      admin,
      mode: deps.appCheckMode,
      res,
      routeLabel: "complete-invite",
    });
    if (!appCheckResult.ok) {
      return;
    }

    const token = extractBearerToken(req);
    if (!token) {
      return res.status(401).json({ ok: false, error: "Missing Firebase ID Token" });
    }

    let decodedToken;
    try {
      decodedToken = await admin.auth.verifyIdToken(token, true);
    } catch {
      return res.status(401).json({ ok: false, error: "Token autentikasi Firebase tidak valid, dicabut, atau kedaluwarsa." });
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
    } catch {
      return res.status(500).json({
        ok: false,
        error: "Terjadi kesalahan server.",
      });
    }
  };
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;
defaultHandler.VALID_ASSIGNABLE_ROLES = VALID_ASSIGNABLE_ROLES;

module.exports = defaultHandler;
