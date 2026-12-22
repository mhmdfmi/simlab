const {
  FCM_TOPIC_REGEX,
  STALE_TOKEN_ERROR_CODES,
  ensureAdminInitialized,
  hasActorLabScope,
  isPermanentCreatorEmail,
  resolveServerNotificationTargets,
  sanitizeTopicSegment,
  verifyAppCheckRequest,
} = require("../lib/firebase-admin");
const {
  PROCUREMENT_EVENTS,
  buildRoleBuckets,
  sanitizeDocIdSegment,
} = require("../lib/procurement-notifications");

const CLAIM_LOCK_MS = 15000;
const TEST_SELF_LIMIT_PER_MIN = 6;
const DISPATCH_LIMIT_PER_MIN = 40;
const MAX_TARGET_USER_IDS = 20;

const inMemoryRateWindows = new Map();

function checkRateLimitInMemory(key, maxPerMinute) {
  const now = Date.now();
  const windowStart = now - 60000;
  const current = (inMemoryRateWindows.get(key) || []).filter((ts) => ts >= windowStart);
  if (current.length >= maxPerMinute) {
    inMemoryRateWindows.set(key, current);
    return false;
  }
  current.push(now);
  inMemoryRateWindows.set(key, current);
  if (inMemoryRateWindows.size > 500) {
    for (const [k, list] of inMemoryRateWindows.entries()) {
      if (list.every((ts) => ts < windowStart)) {
        inMemoryRateWindows.delete(k);
      }
    }
  }
  return true;
}

function buildFcmDataPayload(notifId, payload, serverMeta = {}) {
  const action = String(payload.action || "UPDATE").toUpperCase().slice(0, 24);
  const actionLabel =
    action === "CREATE" ? "Tambah" : action === "DELETE" ? "Hapus" : "Ubah";

  const targetUserIds = Array.isArray(serverMeta.targetUserIds)
    ? serverMeta.targetUserIds
    : [];

  return {
    notifId: String(notifId || "").slice(0, 128),
    actorId: String(payload.actorId || "").slice(0, 128),
    actorName: String(serverMeta.authoritativeActorName || payload.actorName || "Pengelola Lab").slice(0, 100),
    actorRole: String(serverMeta.authoritativeRole || "staf_lab").slice(0, 32),
    action,
    actionLabel,
    entityType: String(payload.entityType || "DATA").slice(0, 60),
    entityId: String(payload.entityId || "").slice(0, 128),
    entityTitle: String(payload.entityTitle || "").slice(0, 100),
    summary: String(payload.summary || "").slice(0, 240),
    labId: String(serverMeta.authoritativeLabId || payload.labId || "").slice(0, 64),
    labName: String(serverMeta.authoritativeLabName || payload.labName || payload.labId || "Lab").slice(0, 100),
    majorCode: String(serverMeta.authoritativeMajorCode || payload.majorCode || "").slice(0, 20),
    topicKey: String(serverMeta.primaryTopic || "").slice(0, 128),
    audienceRole: String(payload.audienceRole || serverMeta.audienceRole || "").slice(0, 32),
    procurementEvent: String(payload.procurementEvent || serverMeta.procurementEvent || "").slice(0, 32),
    procurementEventKey: String(payload.procurementEventKey || serverMeta.procurementEventKey || "").slice(0, 96),
    targetUserIds: targetUserIds.map((id) => String(id || "").trim()).filter(Boolean).join(","),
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
  if (!checkRateLimitInMemory(`test_self:${uid}`, TEST_SELF_LIMIT_PER_MIN)) {
    return res.status(429).json({
      ok: false,
      error: "Terlalu banyak permintaan uji notifikasi. Coba lagi dalam 1 menit.",
    });
  }

  const submittedToken = String(body.testToken || "").trim();
  const personalTopic = `USER_${uid}`;

  const testData = {
    notifId: `test_${Date.now()}`,
    actorId: uid,
    actorName: String(decodedToken.name || decodedToken.email || "Admin SIMLAB").slice(0, 100),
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
    } catch {
      return res.status(503).json({ ok: false, error: "Push service unavailable" });
    }

    const appCheckResult = await verifyAppCheckRequest({
      req,
      admin,
      mode: deps.appCheckMode,
      res,
      routeLabel: "dispatch-notification",
    });
    if (!appCheckResult.ok) {
      return;
    }

    const authHeader = String(req.headers.authorization || "");
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match || !match[1]) {
      return res.status(401).json({ ok: false, error: "Missing Firebase ID Token" });
    }

    let decodedToken;
    try {
      decodedToken = await admin.auth.verifyIdToken(match[1].trim());
    } catch {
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

    if (!checkRateLimitInMemory(`dispatch:${decodedToken.uid}`, DISPATCH_LIMIT_PER_MIN)) {
      return res.status(429).json({ ok: false, error: "Rate limit exceeded" });
    }

    if (String(body.mode || "").trim() === "procurement_event") {
      return handleProcurementEventDispatch({
        decodedToken,
        body,
        admin,
        deps,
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
    } catch {
      return res.status(500).json({ ok: false, error: "Failed to claim notification dispatch" });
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

    // Recompute authoritative notification targets and role server-side (T-02)
    const targetResolution = await resolveServerNotificationTargets({
      db,
      actorUid: decodedToken.uid,
      actorEmail: decodedToken.email || "",
      rawPayload: payload,
    });

    if (!targetResolution.allowed) {
      await notifRef.update({ fcmDispatchClaimedMs: 0 }).catch(() => {});
      return res.status(403).json({
        ok: false,
        error: targetResolution.reason || "Notification target scope forbidden",
      });
    }

    const topics = targetResolution.topics;
    const targetUserIds = targetResolution.targetUserIds.slice(0, MAX_TARGET_USER_IDS);

    const fieldValue =
      admin.FieldValue ||
      deps.FieldValue ||
      require("firebase-admin/firestore").FieldValue;

    if (topics.length === 0 && targetUserIds.length === 0) {
      await notifRef.update({ fcmDispatchedAt: fieldValue.serverTimestamp() }).catch(() => {});
      return res.status(200).json({ ok: true, status: "no_targets", notifId });
    }

    const data = buildFcmDataPayload(notifId, payload, targetResolution);
    const messaging = admin.messaging;
    const androidConfig = {
      priority: "high",
      ttl: 86400 * 1000,
    };

    let transientFailure = false;
    let sentCount = 0;
    const errorCodes = [];
    const retryTopics = [];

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
      topicResults.forEach((result, idx) => {
        if (result.status === "fulfilled") {
          sentCount += 1;
        } else {
          const code = result.reason?.code || "unknown";
          if (code !== "messaging/invalid-argument") {
            retryTopics.push(topics[idx]);
          } else {
            errorCodes.push(code);
          }
        }
      });

      if (retryTopics.length > 0) {
        const retryResults = await Promise.allSettled(
          retryTopics.map((topic) =>
            messaging.send({
              topic,
              data,
              android: androidConfig,
            })
          )
        );
        retryResults.forEach((result) => {
          if (result.status === "fulfilled") {
            sentCount += 1;
          } else {
            errorCodes.push(result.reason?.code || "unknown");
            transientFailure = true;
          }
        });
      }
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
        const retryBatch = [];
        batchResponse.responses.forEach((resp, idx) => {
          if (resp.success) {
            sentCount += 1;
          } else {
            const errCode = resp.error?.code || "unknown";
            if (STALE_TOKEN_ERROR_CODES.has(errCode)) {
              deletePromises.push(batch[idx].ref.delete().catch(() => {}));
            } else {
              retryBatch.push(batch[idx]);
            }
          }
        });
        if (deletePromises.length > 0) {
          await Promise.all(deletePromises);
        }
        if (retryBatch.length > 0) {
          const retryResp = await messaging.sendEachForMulticast({
            tokens: retryBatch.map((item) => item.token),
            data,
            android: androidConfig,
          });
          retryResp.responses.forEach((resp, idx) => {
            if (resp.success) {
              sentCount += 1;
            } else {
              const errCode = resp.error?.code || "unknown";
              if (STALE_TOKEN_ERROR_CODES.has(errCode)) {
                retryBatch[idx].ref.delete().catch(() => {});
              } else {
                errorCodes.push(errCode);
                transientFailure = true;
              }
            }
          });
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

async function handleProcurementEventDispatch({ decodedToken, body, admin, deps, res }) {
  const db = admin.db;
  const messaging = admin.messaging;
  const fieldValue =
    admin.FieldValue ||
    deps.FieldValue ||
    require("firebase-admin/firestore").FieldValue;

  const actorUid = String(decodedToken.uid || "").trim();
  const actorEmail = String(decodedToken.email || "").trim();
  const requestId = String(body.requestId || "").trim();
  const event = String(body.event || "").trim().toUpperCase();
  const rawEventKey = String(body.eventKey || "").trim();
  const note = String(body.note || "").trim().slice(0, 300);

  if (!requestId || requestId.includes("/") || requestId.length > 128) {
    return res.status(400).json({ ok: false, error: "Invalid requestId" });
  }
  if (!PROCUREMENT_EVENTS.has(event)) {
    return res.status(400).json({ ok: false, error: "Invalid procurement event" });
  }

  const reqSnap = await db.collection("procurement_requests").doc(requestId).get().catch(() => null);
  if (!reqSnap || !reqSnap.exists) {
    return res.status(404).json({ ok: false, error: "Procurement request not found" });
  }
  const requestData = reqSnap.data() || {};

  const isCreatorCaller = isPermanentCreatorEmail(actorEmail);
  const actorSnap = await db.collection("users").doc(actorUid).get().catch(() => null);
  const actorData = actorSnap && actorSnap.exists ? actorSnap.data() || {} : null;

  if (!isCreatorCaller && (!actorData || actorData.banned === true || actorData.status !== "ACTIVE")) {
    return res.status(403).json({ ok: false, error: "Akun pengirim tidak aktif atau dinonaktifkan." });
  }

  const authoritativeRole = isCreatorCaller
    ? "creator_web"
    : String((actorData && actorData.role) || "").trim().toLowerCase();
  const authoritativeActorName = String(
    (actorData && actorData.name) || decodedToken.name || actorEmail || "Pengelola Lab"
  )
    .trim()
    .slice(0, 100);

  const cleanLabId = sanitizeTopicSegment(requestData.labId || "");
  if (!cleanLabId || cleanLabId === "ALL" || cleanLabId === "GLOBAL") {
    return res.status(400).json({ ok: false, error: "Invalid procurement labId" });
  }

  const labSnap = await db.collection("labs").doc(cleanLabId).get().catch(() => null);
  const labData = labSnap && labSnap.exists ? labSnap.data() || {} : null;

  if (!isCreatorCaller && !hasActorLabScope(actorData, actorEmail, cleanLabId, labData)) {
    return res.status(403).json({ ok: false, error: "Pengirim tidak memiliki akses pada laboratorium ini." });
  }

  if (event === "SUBMIT" || event === "REVISE") {
    if (!isCreatorCaller && String(requestData.createdBy || "").trim() !== actorUid) {
      return res.status(403).json({ ok: false, error: "Hanya pengaju yang dapat mengirim notifikasi submit/revisi." });
    }
  } else if (event === "APPROVE" || event === "REQUEST_REVISION" || event === "REJECT") {
    if (authoritativeRole !== "kepala_lab" && authoritativeRole !== "kaprog") {
      return res.status(403).json({ ok: false, error: "Hanya Kepala Lab atau Kaprog yang dapat mengirim hasil approval." });
    }
  } else if (event === "SCREEN_DONE" || event === "BYPASS_SCREEN") {
    if (!isCreatorCaller) {
      return res.status(403).json({ ok: false, error: "Hanya Creator Web Permanen yang dapat mengirim hasil penyaringan." });
    }
  }

  const usersSnap = await db.collection("users").where("status", "==", "ACTIVE").get().catch(() => null);
  const activeUsers = usersSnap && !usersSnap.empty
    ? usersSnap.docs.map((doc) => ({ id: doc.id, ...(doc.data() || {}) }))
    : [];

  const eventKey = sanitizeDocIdSegment(
    rawEventKey || `${requestId}_${event}_${requestData.revisionCount || 0}_${requestData.status || ""}`,
    48
  );

  const buckets = buildRoleBuckets({
    event,
    requestId,
    eventKey,
    requestData,
    labData,
    actorUid,
    actorName: authoritativeActorName,
    actorRole: authoritativeRole,
    note,
    activeUsers,
  });

  if (buckets.length === 0) {
    return res.status(200).json({
      ok: true,
      status: "no_targets",
      requestId,
      event,
      eventKey,
      dispatchedBuckets: 0,
      sentCount: 0,
    });
  }

  const labName = String((labData && labData.name) || requestData.labName || cleanLabId).trim().slice(0, 100);
  const majorId = String((labData && labData.majorId) || requestData.majorId || "").trim().slice(0, 64);
  const majorCode = String((labData && labData.majorCode) || requestData.majorCode || "").trim().slice(0, 20);
  const androidConfig = {
    priority: "high",
    ttl: 86400 * 1000,
  };

  let sentCount = 0;
  let dispatchedBuckets = 0;
  let transientFailure = false;
  const errorCodes = [];

  for (const bucket of buckets) {
    const notifRef = db.collection("lab_notifications").doc(bucket.docId);
    const notifDoc = {
      actorId: actorUid,
      actorName: authoritativeActorName,
      actorRole: authoritativeRole,
      action: bucket.action,
      entityType: "PROCUREMENT_REQUEST",
      entityId: requestId,
      entityTitle: bucket.entityTitle,
      summary: bucket.summary,
      labId: cleanLabId,
      labName,
      majorId,
      majorCode,
      topicKey: bucket.primaryTopic,
      targetKeys: bucket.targetKeys,
      targetUserIds: bucket.targetUserIds,
      audienceRole: bucket.audienceRole,
      procurementEvent: event,
      procurementEventKey: eventKey,
    };

    let shouldDispatch = false;
    try {
      await db.runTransaction(async (tx) => {
        const snap = await tx.get(notifRef);
        if (!snap.exists) {
          tx.set(notifRef, {
            ...notifDoc,
            createdAt: fieldValue.serverTimestamp(),
            fcmDispatchClaimedMs: Date.now(),
          });
          shouldDispatch = true;
          return;
        }
        const existing = snap.data() || {};
        if (existing.fcmDispatchedAt) {
          return;
        }
        const claimedMs = Number(existing.fcmDispatchClaimedMs || 0);
        if (claimedMs > 0 && Date.now() - claimedMs < CLAIM_LOCK_MS) {
          return;
        }
        tx.update(notifRef, { fcmDispatchClaimedMs: Date.now() });
        shouldDispatch = true;
      });
    } catch {
      transientFailure = true;
      errorCodes.push("firestore_claim_failed");
      continue;
    }

    if (!shouldDispatch) {
      continue;
    }

    const fcmData = buildFcmDataPayload(bucket.docId, notifDoc, {
      authoritativeActorName,
      authoritativeRole,
      authoritativeLabId: cleanLabId,
      authoritativeLabName: labName,
      authoritativeMajorCode: majorCode,
      primaryTopic: bucket.primaryTopic,
      targetUserIds: bucket.targetUserIds,
      audienceRole: bucket.audienceRole,
      procurementEvent: event,
      procurementEventKey: eventKey,
    });

    let bucketSent = 0;
    let bucketFailed = false;

    const topicResults = await Promise.allSettled(
      bucket.topics.map((topic) =>
        messaging.send({
          topic,
          data: fcmData,
          android: androidConfig,
        })
      )
    );
    topicResults.forEach((result) => {
      if (result.status === "fulfilled") {
        bucketSent += 1;
      } else {
        errorCodes.push(result.reason?.code || "unknown");
        bucketFailed = true;
      }
    });

    if (bucket.targetUserIds.length > 0) {
      const tokenSnaps = await Promise.all(
        bucket.targetUserIds.map((uid) =>
          db.collection("users").doc(uid).collection("fcmTokens").get().catch(() => null)
        )
      );
      const docsWithTokens = [];
      tokenSnaps.forEach((snap) => {
        if (!snap || snap.empty) return;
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
          data: fcmData,
          android: androidConfig,
        });
        const deletePromises = [];
        batchResponse.responses.forEach((resp, idx) => {
          if (resp.success) {
            bucketSent += 1;
          } else {
            const errCode = resp.error?.code || "unknown";
            if (STALE_TOKEN_ERROR_CODES.has(errCode)) {
              deletePromises.push(batch[idx].ref.delete().catch(() => {}));
            } else {
              errorCodes.push(errCode);
              bucketFailed = true;
            }
          }
        });
        if (deletePromises.length > 0) {
          await Promise.all(deletePromises);
        }
      }
    }

    if (bucketSent > 0 || !bucketFailed) {
      await notifRef
        .update({
          fcmDispatchedAt: fieldValue.serverTimestamp(),
          fcmDispatchCount: fieldValue.increment(1),
        })
        .catch(() => {});
      dispatchedBuckets += 1;
      sentCount += bucketSent;
    } else {
      transientFailure = true;
      await notifRef.update({ fcmDispatchClaimedMs: 0 }).catch(() => {});
    }
  }

  if (transientFailure && dispatchedBuckets === 0) {
    const uniqueCodes = Array.from(new Set(errorCodes)).join(", ");
    return res.status(502).json({
      ok: false,
      error: `Procurement FCM delivery failed (${uniqueCodes || "unknown"})`,
    });
  }

  return res.status(200).json({
    ok: true,
    status: transientFailure ? "partial_dispatched" : "dispatched",
    requestId,
    event,
    eventKey,
    dispatchedBuckets,
    sentCount,
  });
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;
defaultHandler.buildFcmDataPayload = buildFcmDataPayload;

module.exports = defaultHandler;
