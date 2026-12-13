const crypto = require("node:crypto");

const NOTIF_READ_RETENTION_MS = 24 * 60 * 60 * 1000;
const LOG_ARCHIVE_AFTER_MS = 30 * 24 * 60 * 60 * 1000;
const LOG_PURGE_AFTER_MS = 90 * 24 * 60 * 60 * 1000;

const DEFAULT_NOTIF_BATCH_LIMIT = 150;
const DEFAULT_ARCHIVE_BATCH_LIMIT = 120;
const DEFAULT_PURGE_BATCH_LIMIT = 150;

function toEpochMs(value) {
  if (value === null || value === undefined) return 0;
  if (typeof value === "number" && Number.isFinite(value)) return value;
  if (value instanceof Date) return value.getTime();
  if (typeof value === "object") {
    if (typeof value.toMillis === "function") return Number(value.toMillis()) || 0;
    if (typeof value.toDate === "function") {
      const d = value.toDate();
      return d instanceof Date ? d.getTime() : 0;
    }
    if (typeof value.seconds === "number") return value.seconds * 1000;
    if (typeof value._seconds === "number") return value._seconds * 1000;
  }
  if (typeof value === "string") {
    const parsed = Date.parse(value);
    return Number.isFinite(parsed) ? parsed : 0;
  }
  return 0;
}

function resolveEarliestReadAtMs(data) {
  if (!data || typeof data !== "object") return 0;
  const direct = Number(data.firstReadAtMs || 0);
  let earliest = direct > 0 ? direct : 0;
  const readBy = data.readBy;
  if (readBy && typeof readBy === "object" && !Array.isArray(readBy)) {
    for (const ts of Object.values(readBy)) {
      const ms = toEpochMs(ts);
      if (ms > 0 && (earliest === 0 || ms < earliest)) {
        earliest = ms;
      }
    }
  }
  return earliest;
}

async function cleanupReadNotifications({
  db,
  nowMs = Date.now(),
  limit = DEFAULT_NOTIF_BATCH_LIMIT,
}) {
  const cutoffMs = nowMs - NOTIF_READ_RETENTION_MS;
  const col = db.collection("lab_notifications");
  let docs = [];

  if (typeof col.where === "function") {
    try {
      const snap = await col
        .where("firstReadAtMs", ">", 0)
        .where("firstReadAtMs", "<=", cutoffMs)
        .limit(limit)
        .get();
      if (snap && Array.isArray(snap.docs)) {
        docs = snap.docs;
      }
    } catch {
      const snap = await col.where("firstReadAtMs", "<=", cutoffMs).limit(limit).get();
      if (snap && Array.isArray(snap.docs)) {
        docs = snap.docs;
      }
    }
  } else if (typeof col.get === "function") {
    const snap = await col.limit(limit).get();
    if (snap && Array.isArray(snap.docs)) {
      docs = snap.docs;
    }
  }

  const toDelete = [];
  for (const doc of docs) {
    const data = doc.data ? doc.data() || {} : {};
    const firstReadMs = resolveEarliestReadAtMs(data);
    if (firstReadMs > 0 && firstReadMs <= cutoffMs) {
      toDelete.push(doc);
    }
    if (toDelete.length >= limit) break;
  }

  if (toDelete.length === 0) {
    return { scannedCount: docs.length, purgedNotifCount: 0 };
  }

  const batch = db.batch();
  for (const doc of toDelete) {
    batch.delete(doc.ref);
  }
  await batch.commit();
  return { scannedCount: docs.length, purgedNotifCount: toDelete.length };
}

async function archiveAndPurgeAuditLogs({
  db,
  fieldValue,
  nowMs = Date.now(),
  limit = DEFAULT_ARCHIVE_BATCH_LIMIT,
}) {
  const archiveCutoffMs = nowMs - LOG_ARCHIVE_AFTER_MS;
  const purgeCutoffMs = nowMs - LOG_PURGE_AFTER_MS;
  const archiveCutoffDate = new Date(archiveCutoffMs);
  const col = db.collection("audit_logs");
  const archiveCol = db.collection("audit_logs_archive");

  let docs = [];
  if (typeof col.where === "function") {
    try {
      const snap = await col.where("createdAt", "<=", archiveCutoffDate).limit(limit).get();
      if (snap && Array.isArray(snap.docs)) {
        docs = snap.docs;
      }
    } catch {
      const snap = await col.where("createdAtMs", "<=", archiveCutoffMs).limit(limit).get();
      if (snap && Array.isArray(snap.docs)) {
        docs = snap.docs;
      }
    }
  }

  const candidateMap = new Map();
  for (const doc of docs) {
    if (doc && doc.id) candidateMap.set(doc.id, doc);
  }

  // Fallback for documents using numeric createdAtMs instead of Firestore Timestamp
  if (candidateMap.size < limit && typeof col.where === "function") {
    try {
      const snapMs = await col
        .where("createdAtMs", ">", 0)
        .where("createdAtMs", "<=", archiveCutoffMs)
        .limit(limit - candidateMap.size)
        .get();
      if (snapMs && Array.isArray(snapMs.docs)) {
        for (const doc of snapMs.docs) {
          if (doc && doc.id && !candidateMap.has(doc.id)) {
            candidateMap.set(doc.id, doc);
          }
        }
      }
    } catch {
      // Optional secondary pass
    }
  }

  let archivedLogCount = 0;
  let purgedActiveLogCount = 0;
  const actions = [];

  for (const doc of candidateMap.values()) {
    const data = doc.data ? doc.data() || {} : {};
    const createdMs = toEpochMs(data.createdAt) || toEpochMs(data.timestamp) || Number(data.createdAtMs || 0);
    if (createdMs <= 0 || createdMs > archiveCutoffMs) continue;

    if (createdMs <= purgeCutoffMs) {
      actions.push({ type: "purge", doc });
      purgedActiveLogCount += 1;
    } else {
      actions.push({ type: "archive", doc, data, createdMs });
      archivedLogCount += 1;
    }
  }

  if (actions.length > 0) {
    const batch = db.batch();
    for (const item of actions) {
      if (item.type === "archive") {
        batch.set(archiveCol.doc(item.doc.id), {
          ...item.data,
          originalLogId: item.doc.id,
          createdAtMs: item.createdMs,
          archivedAt: fieldValue.serverTimestamp(),
          archivedAtMs: nowMs,
        });
      }
      batch.delete(item.doc.ref);
    }
    await batch.commit();
  }

  return {
    scannedCount: candidateMap.size,
    archivedLogCount,
    purgedActiveLogCount,
  };
}

async function purgeExpiredArchivedLogs({
  db,
  nowMs = Date.now(),
  limit = DEFAULT_PURGE_BATCH_LIMIT,
}) {
  const purgeCutoffMs = nowMs - LOG_PURGE_AFTER_MS;
  const purgeCutoffDate = new Date(purgeCutoffMs);
  const archiveCol = db.collection("audit_logs_archive");
  const candidateMap = new Map();

  if (typeof archiveCol.where === "function") {
    try {
      const snap = await archiveCol.where("createdAt", "<=", purgeCutoffDate).limit(limit).get();
      if (snap && Array.isArray(snap.docs)) {
        for (const d of snap.docs) {
          if (d && d.id) candidateMap.set(d.id, d);
        }
      }
    } catch {
      // Fallback below
    }

    if (candidateMap.size < limit) {
      try {
        const snapMs = await archiveCol
          .where("createdAtMs", ">", 0)
          .where("createdAtMs", "<=", purgeCutoffMs)
          .limit(limit - candidateMap.size)
          .get();
        if (snapMs && Array.isArray(snapMs.docs)) {
          for (const d of snapMs.docs) {
            if (d && d.id && !candidateMap.has(d.id)) {
              candidateMap.set(d.id, d);
            }
          }
        }
      } catch {
        // Optional secondary pass
      }
    }
  }

  const toDelete = [];
  for (const doc of candidateMap.values()) {
    const data = doc.data ? doc.data() || {} : {};
    const createdMs = toEpochMs(data.createdAt) || toEpochMs(data.timestamp) || Number(data.createdAtMs || 0);
    if (createdMs > 0 && createdMs <= purgeCutoffMs) {
      toDelete.push(doc);
    }
    if (toDelete.length >= limit) break;
  }

  if (toDelete.length > 0) {
    const batch = db.batch();
    for (const doc of toDelete) {
      batch.delete(doc.ref);
    }
    await batch.commit();
  }

  return {
    scannedCount: candidateMap.size,
    purgedArchiveCount: toDelete.length,
  };
}

async function runRetentionCleanup({
  db,
  fieldValue,
  nowMs = Date.now(),
  actorId = "VERCEL_CRON",
  actorName = "SIMLAB Retention Auto-Cleanup",
}) {
  const errors = [];
  let purgedNotifCount = 0;
  let archivedLogCount = 0;
  let purgedActiveLogCount = 0;
  let purgedArchiveCount = 0;

  try {
    const notifRes = await cleanupReadNotifications({ db, nowMs });
    purgedNotifCount = notifRes.purgedNotifCount;
  } catch (err) {
    errors.push({ stage: "notifications_24h", error: err && err.message ? err.message : "Failed" });
  }

  try {
    const archiveRes = await archiveAndPurgeAuditLogs({ db, fieldValue, nowMs });
    archivedLogCount = archiveRes.archivedLogCount;
    purgedActiveLogCount = archiveRes.purgedActiveLogCount;
  } catch (err) {
    errors.push({ stage: "audit_archive_30d", error: err && err.message ? err.message : "Failed" });
  }

  try {
    const purgeRes = await purgeExpiredArchivedLogs({ db, nowMs });
    purgedArchiveCount = purgeRes.purgedArchiveCount;
  } catch (err) {
    errors.push({ stage: "audit_purge_90d", error: err && err.message ? err.message : "Failed" });
  }

  const purgedLogCount = purgedActiveLogCount + purgedArchiveCount;

  if (purgedNotifCount > 0 || archivedLogCount > 0 || purgedLogCount > 0) {
    try {
      const auditId = crypto.randomUUID
        ? crypto.randomUUID()
        : `retention_${nowMs}_${Math.random().toString(36).slice(2, 8)}`;
      await db.collection("audit_logs").doc(auditId).set({
        actorId: String(actorId || "VERCEL_CRON").trim().slice(0, 128),
        actorName: String(actorName || "SIMLAB Retention Auto-Cleanup").trim().slice(0, 120),
        actorRole: "creator_web",
        action: "SYSTEM_RETENTION_CLEANUP",
        entityType: "SYSTEM_RETENTION",
        entityId: "retention_cron",
        labId: "GLOBAL",
        majorId: "ALL",
        majorCode: "ALL",
        details: `Pembersihan otomatis: ${purgedNotifCount} notifikasi terbaca >24j dihapus, ${archivedLogCount} log >1 bln diarsipkan, ${purgedLogCount} log >3 bln dihapus permanen.`,
        createdAt: fieldValue.serverTimestamp(),
        createdAtMs: nowMs,
      });
    } catch {
      // Non-fatal audit log failure
    }
  }

  return {
    purgedNotifCount,
    archivedLogCount,
    purgedLogCount,
    errors,
  };
}

module.exports = {
  NOTIF_READ_RETENTION_MS,
  LOG_ARCHIVE_AFTER_MS,
  LOG_PURGE_AFTER_MS,
  toEpochMs,
  resolveEarliestReadAtMs,
  cleanupReadNotifications,
  archiveAndPurgeAuditLogs,
  purgeExpiredArchivedLogs,
  runRetentionCleanup,
};
