const { getApps, initializeApp, cert } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { FieldValue, getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

const DATABASE_ID =
  process.env.FIREBASE_DATABASE_ID ||
  "ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1";
const FCM_TOPIC_REGEX = /^[a-zA-Z0-9-_.~%]{1,900}$/;
const STALE_TOKEN_ERROR_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);
const CLAIM_LOCK_MS = 15000;

function ensureAdminInitialized() {
  if (getApps().length > 0) return;
  const rawJson = String(process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "").trim();
  if (!rawJson) {
    throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON belum dikonfigurasi di Vercel.");
  }
  const serviceAccount = JSON.parse(rawJson);
  initializeApp({
    credential: cert(serviceAccount),
  });
}

function buildFcmDataPayload(notifId, payload) {
  const action = String(payload.action || "UPDATE").toUpperCase();
  const actionLabel =
    action === "CREATE" ? "Tambah" : action === "DELETE" ? "Hapus" : "Ubah";

  return {
    notifId: String(notifId || ""),
    actorId: String(payload.actorId || ""),
    actorName: String(payload.actorName || "Pengelola Lab"),
    actorRole: String(payload.actorRole || "staf_lab"),
    action,
    actionLabel,
    entityType: String(payload.entityType || "DATA"),
    entityId: String(payload.entityId || ""),
    entityTitle: String(payload.entityTitle || ""),
    summary: String(payload.summary || ""),
    labId: String(payload.labId || ""),
    labName: String(payload.labName || payload.labId || "Lab"),
    majorCode: String(payload.majorCode || ""),
    topicKey: String(payload.topicKey || ""),
    targetUserIds: Array.isArray(payload.targetUserIds)
      ? payload.targetUserIds.map((id) => String(id || "").trim()).filter(Boolean).join(",")
      : "",
    timestampMs: String(Date.now()),
  };
}

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "POST") {
    return res.status(405).json({ ok: false, error: "Method not allowed" });
  }

  try {
    ensureAdminInitialized();
  } catch (err) {
    return res.status(503).json({ ok: false, error: err.message });
  }

  const authHeader = String(req.headers.authorization || "");
  const match = authHeader.match(/^Bearer\s+(.+)$/i);
  if (!match || !match[1]) {
    return res.status(401).json({ ok: false, error: "Missing Firebase ID Token" });
  }

  let decodedToken;
  try {
    decodedToken = await getAuth().verifyIdToken(match[1].trim());
  } catch (err) {
    return res.status(401).json({ ok: false, error: "Invalid Firebase ID Token" });
  }

  const body =
    typeof req.body === "string" ? JSON.parse(req.body || "{}") : req.body || {};
  const notifId = String(body.notifId || "").trim();
  if (!notifId || notifId.includes("/") || notifId.length > 128) {
    return res.status(400).json({ ok: false, error: "Invalid notifId" });
  }

  const db = getFirestore(DATABASE_ID);
  const notifRef = db.collection("lab_notifications").doc(notifId);

  let payload;
  let claimStatus = "claimed";
  try {
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(notifRef);
      if (!snap.exists) {
        claimStatus = "not_found";
        return;
      }
      const docData = snap.data() || {};
      if (String(docData.actorId || "").trim() !== decodedToken.uid) {
        claimStatus = "forbidden";
        return;
      }
      if (docData.fcmDispatchedAt) {
        claimStatus = "already_dispatched";
        return;
      }
      const claimedMs = Number(docData.fcmDispatchClaimedMs || 0);
      if (claimedMs > 0 && Date.now() - claimedMs < CLAIM_LOCK_MS) {
        claimStatus = "in_progress";
        return;
      }
      payload = docData;
      tx.update(notifRef, { fcmDispatchClaimedMs: Date.now() });
    });
  } catch (err) {
    return res.status(500).json({ ok: false, error: `Firestore transaction failed: ${err.message}` });
  }

  if (claimStatus === "not_found") {
    return res.status(404).json({ ok: false, error: "Notification document not found" });
  }
  if (claimStatus === "forbidden") {
    return res.status(403).json({ ok: false, error: "Caller is not notification actor" });
  }
  if (claimStatus === "already_dispatched" || claimStatus === "in_progress") {
    return res.status(200).json({ ok: true, status: claimStatus, notifId });
  }

  const topics = Array.from(
    new Set(
      [
        ...(Array.isArray(payload.targetKeys) ? payload.targetKeys : []),
        payload.topicKey,
      ]
        .map((t) => String(t || "").trim())
        .filter((t) => FCM_TOPIC_REGEX.test(t))
    )
  );

  const targetUserIds = Array.from(
    new Set(
      (Array.isArray(payload.targetUserIds) ? payload.targetUserIds : [])
        .map((u) => String(u || "").trim())
        .filter((u) => u && u !== String(payload.actorId || "").trim())
    )
  );

  if (topics.length === 0 && targetUserIds.length === 0) {
    await notifRef.update({ fcmDispatchedAt: FieldValue.serverTimestamp() }).catch(() => {});
    return res.status(200).json({ ok: true, status: "no_targets", notifId });
  }

  const data = buildFcmDataPayload(notifId, payload);
  const messaging = getMessaging();
  const androidConfig = {
    priority: "high",
    ttl: 86400 * 1000,
  };

  let transientFailure = false;
  let sentCount = 0;

  if (topics.length > 0) {
    const topicResults = await Promise.allSettled(
      topics.map((topic) =>
        messaging.send({
          topic,
          data,
          android: androidConfig,
        })
      )
    );
    topicResults.forEach((result) => {
      if (result.status === "fulfilled") {
        sentCount += 1;
      } else {
        const code = result.reason?.code || "";
        if (code !== "messaging/invalid-argument") {
          transientFailure = true;
        }
      }
    });
  }

  if (targetUserIds.length > 0) {
    const userTokenSnaps = await Promise.all(
      targetUserIds.map((uid) =>
        db.collection("users").doc(uid).collection("fcmTokens").get()
      )
    );

    const docsWithTokens = [];
    userTokenSnaps.forEach((snap) => {
      snap.docs.forEach((d) => {
        const token = String(d.get("token") || "").trim();
        if (token.length >= 20) {
          docsWithTokens.push({ ref: d.ref, token });
        }
      });
    });

    for (let i = 0; i < docsWithTokens.length; i += 500) {
      const batch = docsWithTokens.slice(i, i + 500);
      const batchResponse = await messaging.sendEachForMulticast({
        tokens: batch.map((item) => item.token),
        data,
        android: androidConfig,
      });

      const deletePromises = [];
      batchResponse.responses.forEach((resp, idx) => {
        if (resp.success) {
          sentCount += 1;
        } else {
          const errCode = resp.error?.code || "";
          if (STALE_TOKEN_ERROR_CODES.has(errCode)) {
            deletePromises.push(batch[idx].ref.delete().catch(() => {}));
          } else {
            transientFailure = true;
          }
        }
      });
      if (deletePromises.length > 0) {
        await Promise.all(deletePromises);
      }
    }
  }

  if (transientFailure && sentCount === 0) {
    await notifRef.update({ fcmDispatchClaimedMs: 0 }).catch(() => {});
    return res.status(502).json({ ok: false, error: "FCM delivery temporarily failed; retryable" });
  }

  await notifRef
    .update({
      fcmDispatchedAt: FieldValue.serverTimestamp(),
      fcmDispatchCount: FieldValue.increment(1),
    })
    .catch(() => {});

  return res.status(200).json({
    ok: true,
    status: transientFailure ? "partial_dispatched" : "dispatched",
    notifId,
    sentCount,
  });
};
