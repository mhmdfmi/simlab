const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID = "ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1";

/**
 * Mengirim pesan FCM data-only secara real-time saat dokumen baru dibuat di lab_notifications.
 * Topik dikirim sesuai targetKeys (misal LAB_TIK_TKJ dan SIMLAB_ALL_CREATOR),
 * sehingga hanya anggota lab & jurusan tersebut yang menerima notifikasi tanpa polling.
 */
exports.dispatchLabNotificationFcm = onDocumentCreated(
  {
    database: DATABASE_ID,
    document: "lab_notifications/{notifId}",
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const payload = snap.data() || {};
    const topics = Array.from(
      new Set(
        [
          ...(Array.isArray(payload.targetKeys) ? payload.targetKeys : []),
          payload.topicKey,
        ]
          .map((t) => String(t || "").trim())
          .filter(Boolean)
      )
    );

    if (topics.length === 0) return;

    const action = String(payload.action || "UPDATE").toUpperCase();
    const actionLabel =
      action === "CREATE" ? "Tambah" : action === "DELETE" ? "Hapus" : "Ubah";

    const data = {
      notifId: String(event.params.notifId || ""),
      actorId: String(payload.actorId || ""),
      actorName: String(payload.actorName || "Pengelola Lab"),
      actorRole: String(payload.actorRole || "staf_lab"),
      action,
      actionLabel,
      entityType: String(payload.entityType || "DATA"),
      entityId: String(payload.entityId || ""),
      summary: String(payload.summary || ""),
      labId: String(payload.labId || ""),
      labName: String(payload.labName || payload.labId || "Lab"),
      majorCode: String(payload.majorCode || ""),
      topicKey: String(payload.topicKey || ""),
    };

    const messaging = getMessaging();
    await Promise.allSettled(
      topics.map((topic) =>
        messaging.send({
          topic,
          data,
          android: {
            priority: "high",
          },
        })
      )
    );
  }
);
