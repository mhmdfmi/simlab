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

/**
 * Mengirim pesan FCM data-only berprioritas tinggi secara real-time saat dokumen
 * baru dibuat di koleksi lab_notifications.
 * Mendukung fan-out ke topik lab/jurusan/shared-room dan token perangkat langsung
 * (untuk notifikasi spesifik akun seperti perubahan hak akses/penugasan),
 * serta membersihkan token usang secara otomatis.
 */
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
      logger.debug("Lewati dispatch FCM: tidak ada topik atau targetUserIds valid", { notifId });
      return;
    }

    const data = buildFcmDataPayload(notifId, payload);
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
