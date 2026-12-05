const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID = "ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1";
const FCM_TOPIC_REGEX = /^[a-zA-Z0-9-_.~%]{1,900}$/;
const STALE_TOKEN_ERROR_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

const PERMANENT_CREATOR_EMAILS = new Set([
  "muhamadfahmi3240@gmail.com",
  "who.am.i1636@gmail.com",
]);

function sanitizeTopicSegment(raw) {
  return String(raw || "")
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "");
}

function buildFcmTopic(labCode, departmentCode) {
  const cleanLab = sanitizeTopicSegment(labCode) || "UMUM";
  const cleanDept = sanitizeTopicSegment(departmentCode) || "UMUM";
  return `LAB_${cleanLab}_${cleanDept}`;
}

function hasActorLabScope(actorData, labId, labData) {
  if (!actorData || actorData.banned === true || actorData.status !== "ACTIVE") return false;
  const email = String(actorData.email || "").trim().toLowerCase();
  const role = String(actorData.role || "").trim().toLowerCase();
  if (PERMANENT_CREATOR_EMAILS.has(email) || role === "creator_web") return true;
  const cleanLab = sanitizeTopicSegment(labId);
  if (!cleanLab || cleanLab === "ALL" || cleanLab === "GLOBAL") return false;
  const assignedLabs = Array.isArray(actorData.assignedLabIds)
    ? actorData.assignedLabIds.map((l) => sanitizeTopicSegment(l)).filter(Boolean)
    : [];
  if (assignedLabs.includes(cleanLab)) return true;
  const isShared = Boolean(labData && (labData.isSharedRoom || labData.majorId === "ALL_MAJORS"));
  if (isShared && assignedLabs.length > 0) return true;
  const actorMajor = sanitizeTopicSegment(actorData.assignedMajorCode);
  const labMajor = sanitizeTopicSegment(labData && labData.majorCode);
  return Boolean(actorMajor && labMajor && actorMajor === labMajor);
}

function buildFcmDataPayload(notifId, payload, serverMeta = {}) {
  const action = String(payload.action || "UPDATE").toUpperCase().slice(0, 24);
  const actionLabel =
    action === "CREATE" ? "Tambah" : action === "DELETE" ? "Hapus" : "Ubah";

  return {
    notifId: String(notifId || "").slice(0, 128),
    actorId: String(payload.actorId || "").slice(0, 128),
    actorName: String(serverMeta.actorName || payload.actorName || "Pengelola Lab").slice(0, 100),
    actorRole: String(serverMeta.actorRole || "staf_lab").slice(0, 32),
    action,
    actionLabel,
    entityType: String(payload.entityType || "DATA").slice(0, 60),
    entityId: String(payload.entityId || "").slice(0, 128),
    entityTitle: String(payload.entityTitle || "").slice(0, 100),
    summary: String(payload.summary || "").slice(0, 240),
    labId: String(serverMeta.labId || payload.labId || "").slice(0, 64),
    labName: String(serverMeta.labName || payload.labName || payload.labId || "Lab").slice(0, 100),
    majorCode: String(serverMeta.majorCode || payload.majorCode || "").slice(0, 20),
    topicKey: String(serverMeta.primaryTopic || "").slice(0, 128),
    targetUserIds: Array.isArray(serverMeta.targetUserIds)
      ? serverMeta.targetUserIds.map((id) => String(id || "").trim()).filter(Boolean).join(",")
      : "",
    timestampMs: String(Date.now()),
  };
}

exports.dispatchLabNotificationFcm = onDocumentCreated(
  {
    database: DATABASE_ID,
    document: "lab_notifications/{notifId}",
    region: "asia-southeast1",
    retry: true,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const notifId = String(event.params.notifId || "");
    const payload = snap.data() || {};
    const db = getFirestore(DATABASE_ID);
    const cleanActorId = String(payload.actorId || "").trim();
    const entityType = String(payload.entityType || "DATA").trim().toUpperCase().slice(0, 60);
    const entityId = String(payload.entityId || "").trim().slice(0, 128);
    const cleanLab = sanitizeTopicSegment(payload.labId);

    const actorSnap = cleanActorId
      ? await db.collection("users").doc(cleanActorId).get().catch(() => null)
      : null;
    const actorData = actorSnap && actorSnap.exists ? actorSnap.data() || {} : null;
    if (!actorData || actorData.banned === true || actorData.status !== "ACTIVE") {
      logger.warn("Lewati dispatch FCM: pengirim tidak aktif", { notifId, cleanActorId });
      return;
    }

    const actorEmail = String(actorData.email || "").trim().toLowerCase();
    const isCreator = PERMANENT_CREATOR_EMAILS.has(actorEmail) || String(actorData.role || "") === "creator_web";
    const authoritativeRole = isCreator ? "creator_web" : String(actorData.role || "staf_lab").toLowerCase();
    const isPersonalUserMutation =
      entityType === "USER" && entityId.length > 0 && !entityId.includes("@") && !entityId.includes("/");

    if (!cleanLab || cleanLab === "ALL" || (cleanLab === "GLOBAL" && (!isPersonalUserMutation || !isCreator))) {
      logger.warn("Lewati dispatch FCM: labId tidak diizinkan", { notifId, cleanLab });
      return;
    }

    let labData = null;
    if (cleanLab !== "GLOBAL") {
      const labSnap = await db.collection("labs").doc(cleanLab).get().catch(() => null);
      labData = labSnap && labSnap.exists ? labSnap.data() || {} : null;
      if (!hasActorLabScope(actorData, cleanLab, labData)) {
        logger.warn("Lewati dispatch FCM: pelanggaran scope lab", { notifId, cleanActorId, cleanLab });
        return;
      }
    }

    const targetUserIds = [];
    if (isPersonalUserMutation && isCreator && entityId !== cleanActorId) {
      const targetSnap = await db.collection("users").doc(entityId).get().catch(() => null);
      if (!targetSnap || !targetSnap.exists || targetSnap.get("banned") !== true) {
        targetUserIds.push(entityId);
      }
    }
    const personalTopics = targetUserIds.map((uid) => `USER_${uid}`).filter((t) => FCM_TOPIC_REGEX.test(t));

    let primaryTopic = "SIMLAB_ALL_CREATOR";
    let topics = [];
    if (cleanLab === "GLOBAL" && isPersonalUserMutation) {
      primaryTopic = personalTopics[0] || "SIMLAB_ALL_CREATOR";
      topics = Array.from(new Set([...personalTopics, "SIMLAB_ALL_CREATOR"])).slice(0, 16);
    } else {
      const labDept = sanitizeTopicSegment(labData && labData.majorCode);
      const actorDept = sanitizeTopicSegment(actorData.assignedMajorCode);
      const isShared = Boolean(labData && (labData.isSharedRoom || labData.majorId === "ALL_MAJORS")) || labDept === "UMUM";
      const resolvedDept = isShared ? "UMUM" : labDept || actorDept || "UMUM";
      primaryTopic = buildFcmTopic(cleanLab, resolvedDept);
      topics = Array.from(new Set([primaryTopic, "SIMLAB_ALL_CREATOR", ...personalTopics]))
        .filter((t) => FCM_TOPIC_REGEX.test(t))
        .slice(0, 16);
    }

    if (topics.length === 0 && targetUserIds.length === 0) {
      logger.debug("Lewati dispatch FCM: tidak ada topik atau targetUserIds valid", { notifId });
      return;
    }

    const data = buildFcmDataPayload(notifId, payload, {
      actorName: actorData.name || payload.actorName,
      actorRole: authoritativeRole,
      labId: cleanLab,
      labName: cleanLab === "GLOBAL" ? "Administrasi Akun" : (labData && labData.name) || cleanLab,
      majorCode: (labData && labData.majorCode) || actorData.assignedMajorCode || "",
      primaryTopic,
      targetUserIds: targetUserIds.slice(0, 20),
    });
    const messaging = getMessaging();
    const androidConfig = {
      priority: "high",
      ttl: 86400 * 1000,
    };

    let transientFailure = false;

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
      topicResults.forEach((res, idx) => {
        if (res.status === "rejected") {
          const code = res.reason?.code || "unknown";
          logger.warn("Gagal kirim FCM ke topik", {
            notifId,
            topic: topics[idx],
            code,
            message: res.reason?.message,
          });
          if (code !== "messaging/invalid-argument") {
            transientFailure = true;
          }
        }
      });
    }

    if (targetUserIds.length > 0) {
      const db = getFirestore(DATABASE_ID);
      for (const uid of targetUserIds) {
        const tokensSnap = await db
          .collection("users")
          .doc(uid)
          .collection("fcmTokens")
          .get();

        if (tokensSnap.empty) continue;

        const docsWithTokens = tokensSnap.docs
          .map((d) => ({ ref: d.ref, token: String(d.get("token") || "").trim() }))
          .filter((item) => item.token.length >= 20);

        if (docsWithTokens.length === 0) continue;

        const batchResponse = await messaging.sendEachForMulticast({
          tokens: docsWithTokens.map((item) => item.token),
          data,
          android: androidConfig,
        });

        const deletePromises = [];
        batchResponse.responses.forEach((resp, idx) => {
          if (!resp.success) {
            const errCode = resp.error?.code || "";
            if (STALE_TOKEN_ERROR_CODES.has(errCode)) {
              deletePromises.push(docsWithTokens[idx].ref.delete().catch(() => {}));
            } else {
              logger.warn("Gagal kirim FCM multicast ke token pengguna", {
                notifId,
                uid,
                code: errCode,
                message: resp.error?.message,
              });
              transientFailure = true;
            }
          }
        });
        if (deletePromises.length > 0) {
          await Promise.all(deletePromises);
        }
      }
    }

    if (transientFailure) {
      throw new Error(`Sebagian pengiriman FCM untuk ${notifId} gagal sementara; memicu retry.`);
    }
  }
);
