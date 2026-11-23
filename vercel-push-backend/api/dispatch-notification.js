const {
  FCM_TOPIC_REGEX,
  STALE_TOKEN_ERROR_CODES,
  ensureAdminInitialized,
} = require("../lib/firebase-admin");

const CLAIM_LOCK_MS = 15000;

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

function parseJsonBody(rawBody) {
  if (typeof rawBody === "string") {
    return JSON.parse(rawBody || "{}");
  }
  return rawBody || {};
}

async function handleTestSelfPush({ decodedToken, body, db, messaging, res }) {
  const uid = String(decodedToken.uid || "").trim();
  const submittedToken = String(body.testToken || "").trim();
  const personalTopic = `USER_${uid}`;

  const testData = {
    notifId: `test_${Date.now()}`,
    actorId: uid,
    actorName: String(decodedToken.name || decodedToken.email || "Admin SIMLAB"),
    actorRole: "creator_web",
    action: "TEST_PUSH",
    actionLabel: "Uji FCM",
    entityType: "SYSTEM_TEST",
    entityId: uid,
    entityTitle: "Uji Push Vercel -> FCM",
    summary: "Koneksi server Vercel dan wake-up FCM HTTP v1 berhasil berjalan.",
    labId: "GLOBAL",
    labName: "SIMLAB TKJ",
    majorCode: "TKJ",
    topicKey: personalTopic,
    targetUserIds: uid,
    isTest: "true",
    timestampMs: String(Date.now()),
  };

  const androidConfig = {
    priority: "high",
    ttl: 300 * 1000,
  };

  const tokenCandidates = new Set();
  if (submittedToken.length >= 20) {
    tokenCandidates.add(submittedToken);
  }
  const tokenSnap = await db.collection("users").doc(uid).collection("fcmTokens").get().catch(() => null);
  if (tokenSnap && !tokenSnap.empty) {
    tokenSnap.docs.forEach((doc) => {
      const tok = String(doc.get("token") || "").trim();
      if (tok.length >= 20) tokenCandidates.add(tok);
    });
  }

  let sentCount = 0;
  let tokenSent = false;
  let topicSent = false;
  const failures = [];

  if (tokenCandidates.size > 0) {
    const tokens = Array.from(tokenCandidates).slice(0, 20);
    const batchResp = await messaging.sendEachForMulticast({
      tokens,
      data: testData,
      android: androidConfig,
    });
    batchResp.responses.forEach((resp) => {
      if (resp.success) {
        sentCount += 1;
        tokenSent = true;
      } else {
        failures.push({
          target: "device_token",
          code: resp.error?.code || "unknown",
          message: resp.error?.message || "Gagal kirim token perangkat",
        });
      }
    });
  }

  if (FCM_TOPIC_REGEX.test(personalTopic)) {
    try {
      await messaging.send({
        topic: personalTopic,
        data: testData,
        android: androidConfig,
      });
      sentCount += 1;
      topicSent = true;
    } catch (err) {
      failures.push({
        target: personalTopic,
        code: err?.code || "unknown",
        message: err?.message || "Gagal kirim topik personal",
      });
    }
  }

  if (sentCount === 0) {
    return res.status(502).json({
      ok: false,
      status: "test_failed",
      error: failures[0]?.message || "Tidak ada token atau topik FCM yang berhasil dikirim.",
      failures,
    });
  }

  return res.status(200).json({
    ok: true,
    status: "test_dispatched",
    uid,
    sentCount,
    tokenSent,
    topicSent,
    failures,
  });
}

function createHandler(deps = {}) {
  const initAdmin = deps.ensureAdminInitialized || ensureAdminInitialized;

  return async function handler(req, res) {
    res.setHeader("Cache-Control", "no-store");
    if (req.method !== "POST") {
      return res.status(405).json({ ok: false, error: "Method not allowed" });
    }

    let admin;
    try {
      admin = initAdmin();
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
      decodedToken = await admin.auth.verifyIdToken(match[1].trim());
    } catch (err) {
      return res.status(401).json({ ok: false, error: "Invalid Firebase ID Token" });
    }

    let body;
    try {
      body = parseJsonBody(req.body);
    } catch {
      return res.status(400).json({ ok: false, error: "Invalid JSON body" });
    }

    if (String(body.mode || "").trim() === "test_self") {
      return handleTestSelfPush({
        decodedToken,
        body,
        db: admin.db,
        messaging: admin.messaging,
        res,
      });
    }

    const notifId = String(body.notifId || "").trim();
    if (!notifId || notifId.includes("/") || notifId.length > 128) {
      return res.status(400).json({ ok: false, error: "Invalid notifId" });
    }

    const db = admin.db;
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

    const fieldValue =
      admin.FieldValue ||
      deps.FieldValue ||
      require("firebase-admin/firestore").FieldValue;

    if (topics.length === 0 && targetUserIds.length === 0) {
      await notifRef.update({ fcmDispatchedAt: fieldValue.serverTimestamp() }).catch(() => {});
      return res.status(200).json({ ok: true, status: "no_targets", notifId });
    }

    const data = buildFcmDataPayload(notifId, payload);
    const messaging = admin.messaging;
    const androidConfig = {
      priority: "high",
      ttl: 86400 * 1000,
    };

    let transientFailure = false;
    let sentCount = 0;
    const errorCodes = [];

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
          const code = result.reason?.code || "unknown";
          errorCodes.push(code);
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
            const errCode = resp.error?.code || "unknown";
            if (STALE_TOKEN_ERROR_CODES.has(errCode)) {
              deletePromises.push(batch[idx].ref.delete().catch(() => {}));
            } else {
              errorCodes.push(errCode);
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
      const uniqueCodes = Array.from(new Set(errorCodes)).join(", ");
      return res.status(502).json({
        ok: false,
        error: `FCM delivery temporarily failed (${uniqueCodes || "unknown"})`,
      });
    }

    await notifRef
      .update({
        fcmDispatchedAt: fieldValue.serverTimestamp(),
        fcmDispatchCount: fieldValue.increment(1),
      })
      .catch(() => {});

    return res.status(200).json({
      ok: true,
      status: transientFailure ? "partial_dispatched" : "dispatched",
      notifId,
      sentCount,
      topicCount: topics.length,
    });
  };
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;
defaultHandler.buildFcmDataPayload = buildFcmDataPayload;

module.exports = defaultHandler;
