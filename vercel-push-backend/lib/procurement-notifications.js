const {
  FCM_TOPIC_REGEX,
  isPermanentCreatorEmail,
  sanitizeTopicSegment,
} = require("./firebase-admin");

const CREATOR_GLOBAL_TOPIC = "SIMLAB_ALL_CREATOR";

const PROCUREMENT_EVENTS = new Set([
  "SUBMIT",
  "REVISE",
  "APPROVE",
  "REQUEST_REVISION",
  "REJECT",
  "SCREEN_DONE",
  "BYPASS_SCREEN",
]);

const AUDIENCE_ROLES = {
  APPROVAL: "APPROVAL",
  APPROVAL_OPTIONAL: "APPROVAL_OPTIONAL",
  INFO: "INFO",
  FILTER: "FILTER",
};

const MAX_PERSONAL_KEYS_PER_DOC = 15;

function normalizeRole(rawRole) {
  return String(rawRole || "").trim().toLowerCase();
}

function normalizeMajorCode(rawCode, rawId) {
  const fromCode = sanitizeTopicSegment(rawCode);
  if (fromCode && fromCode !== "ALL") return fromCode;
  const fromId = sanitizeTopicSegment(String(rawId || "").replace(/^major_/i, ""));
  return fromId && fromId !== "ALL" ? fromId : "";
}

function isLabShared(labData, requestData) {
  const labMajorId = String((labData && labData.majorId) || (requestData && requestData.majorId) || "").trim().toUpperCase();
  const labMajorCode = normalizeMajorCode(
    (labData && labData.majorCode) || (requestData && requestData.majorCode),
    labMajorId
  );
  return Boolean(labData && labData.isSharedRoom === true) || labMajorId === "ALL_MAJORS" || labMajorCode === "UMUM";
}

function isUserInProcurementScope(userData, labId, labData, requestData) {
  if (!userData || userData.banned === true || userData.status !== "ACTIVE") {
    return false;
  }
  const role = normalizeRole(userData.role);
  if (role === "creator_web" || isPermanentCreatorEmail(userData.email)) {
    return false;
  }

  const cleanLabId = sanitizeTopicSegment(labId);
  const assignedLabs = Array.isArray(userData.assignedLabIds)
    ? userData.assignedLabIds.map((id) => sanitizeTopicSegment(id)).filter(Boolean)
    : [];

  if (cleanLabId && assignedLabs.includes(cleanLabId)) {
    return true;
  }

  if (isLabShared(labData, requestData)) {
    return false;
  }

  const labMajor = normalizeMajorCode(
    (labData && labData.majorCode) || (requestData && requestData.majorCode),
    (labData && labData.majorId) || (requestData && requestData.majorId)
  );
  const userMajor = normalizeMajorCode(userData.assignedMajorCode, userData.assignedMajorId);
  return Boolean(labMajor && labMajor !== "UMUM" && userMajor && userMajor === labMajor);
}

function roleDisplayLabel(role) {
  switch (normalizeRole(role)) {
    case "kepala_lab":
      return "Kepala Lab";
    case "kaprog":
      return "Kaprog";
    case "creator_web":
      return "Creator Web";
    default:
      return "Staf Lab";
  }
}

function chunkList(list, size) {
  const chunks = [];
  for (let i = 0; i < list.length; i += size) {
    chunks.push(list.slice(i, i + size));
  }
  return chunks;
}

function cleanText(raw, maxLen) {
  return String(raw || "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLen);
}

function sanitizeDocIdSegment(raw, maxLen = 48) {
  return String(raw || "")
    .trim()
    .replace(/[^a-zA-Z0-9_-]+/g, "_")
    .replace(/^_+|_+$/g, "")
    .slice(0, maxLen);
}

function computeScreeningSummary(requestData) {
  const items = Array.isArray(requestData && requestData.items) ? requestData.items : [];
  const decisions = (requestData && requestData.itemDecisions) || {};
  let accepted = 0;
  for (let i = 0; i < items.length; i += 1) {
    const entry = decisions[String(i)];
    if (entry && String(entry.decision || "").trim().toUpperCase() === "ACCEPTED") {
      accepted += 1;
    }
  }
  return { accepted, total: items.length };
}

function buildRoleBuckets({
  event,
  requestId,
  eventKey,
  requestData,
  labData,
  actorUid,
  actorName,
  actorRole,
  note = "",
  activeUsers = [],
}) {
  const cleanEvent = String(event || "").trim().toUpperCase();
  if (!PROCUREMENT_EVENTS.has(cleanEvent)) {
    return [];
  }

  const cleanActorId = String(actorUid || "").trim();
  const cleanActorRole = normalizeRole(actorRole);
  const cleanActorName = cleanText(actorName || roleDisplayLabel(cleanActorRole), 80);
  const cleanLabId = sanitizeTopicSegment((requestData && requestData.labId) || (labData && labData.code) || "");
  const cleanLabName = cleanText((labData && labData.name) || (requestData && requestData.labName) || cleanLabId || "Lab", 80);
  const reqNo = cleanText((requestData && requestData.requestNo) || requestId, 48);
  const reqTitle = cleanText((requestData && requestData.title) || "Pengajuan Alat & Bahan", 90);
  const reqStatus = String((requestData && requestData.status) || "").trim().toUpperCase();
  const itemCount = Array.isArray(requestData && requestData.items) ? requestData.items.length : 0;
  const requesterId = String((requestData && requestData.createdBy) || "").trim();
  const cleanNote = cleanText(note, 110);
  const noteSuffix = cleanNote ? ` • Catatan: ${cleanNote}` : "";

  const kepalaLabIds = new Set();
  const kaprogIds = new Set();
  const stafLabIds = new Set();

  for (const user of activeUsers) {
    const uid = String((user && (user.id || user.uid)) || "").trim();
    if (!uid || uid === cleanActorId) continue;
    if (!isUserInProcurementScope(user, cleanLabId, labData, requestData)) continue;
    const role = normalizeRole(user.role);
    if (role === "kepala_lab") kepalaLabIds.add(uid);
    else if (role === "kaprog") kaprogIds.add(uid);
    else if (role === "staf_lab") stafLabIds.add(uid);
  }

  const addRequesterIfOther = (targetSet) => {
    if (!requesterId || requesterId === cleanActorId) return;
    const requesterRecord = activeUsers.find((u) => String((u && (u.id || u.uid)) || "").trim() === requesterId);
    if (requesterRecord && (requesterRecord.banned === true || requesterRecord.status !== "ACTIVE")) return;
    if (requesterRecord && (normalizeRole(requesterRecord.role) === "creator_web" || isPermanentCreatorEmail(requesterRecord.email))) return;
    targetSet.add(requesterId);
  };

  const buckets = [];
  const pushUserBucket = (audienceRole, uidIterable, summary, action = "UPDATE") => {
    const uniqueIds = Array.from(new Set(uidIterable))
      .map((id) => String(id || "").trim())
      .filter((id) => id && id !== cleanActorId && !id.includes("/") && !id.includes("@"));
    if (uniqueIds.length === 0) return;

    const chunks = chunkList(uniqueIds, MAX_PERSONAL_KEYS_PER_DOC);
    chunks.forEach((chunkIds, chunkIdx) => {
      const targetKeys = chunkIds
        .map((uid) => `USER_${uid}`)
        .filter((topic) => FCM_TOPIC_REGEX.test(topic));
      if (targetKeys.length === 0) return;

      const suffix = chunks.length > 1 ? `_${chunkIdx + 1}` : "";
      buckets.push({
        docId: `proc_${sanitizeDocIdSegment(eventKey, 42)}_${audienceRole.toLowerCase()}${suffix}`,
        audienceRole,
        action,
        entityTitle: cleanText(`${reqNo} • ${reqTitle}`, 140),
        summary: cleanText(summary, 280),
        primaryTopic: targetKeys[0],
        targetKeys,
        topics: targetKeys,
        targetUserIds: chunkIds,
        sendToCreatorTopic: false,
      });
    });
  };

  const pushCreatorBucket = (summary, action = "UPDATE") => {
    buckets.push({
      docId: `proc_${sanitizeDocIdSegment(eventKey, 42)}_filter`,
      audienceRole: AUDIENCE_ROLES.FILTER,
      action,
      entityTitle: cleanText(`${reqNo} • ${reqTitle}`, 140),
      summary: cleanText(summary, 280),
      primaryTopic: CREATOR_GLOBAL_TOPIC,
      targetKeys: [CREATOR_GLOBAL_TOPIC],
      topics: [CREATOR_GLOBAL_TOPIC],
      targetUserIds: [],
      sendToCreatorTopic: true,
    });
  };

  const eventVerb = cleanEvent === "REVISE" ? "merevisi & mengajukan ulang" : "mengajukan";
  const actionCode = cleanEvent === "SUBMIT" ? "CREATE" : "UPDATE";
  const itemPart = itemCount > 0 ? ` (${itemCount} item)` : "";

  if (cleanEvent === "SUBMIT" || cleanEvent === "REVISE") {
    if (cleanActorRole === "staf_lab") {
      const approvers = new Set([...kepalaLabIds, ...kaprogIds]);
      pushUserBucket(
        AUDIENCE_ROLES.APPROVAL,
        approvers,
        `Mohon approval untuk ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName}. ${cleanActorName} telah ${eventVerb} pengajuan.`,
        actionCode
      );
      const filterText =
        reqStatus === "SCREENED"
          ? `Info pengajuan ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName} oleh ${cleanActorName} (langsung selesai sesuai kebijakan).`
          : `Pengajuan ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName} dari ${cleanActorName} siap dipantau & difilter.`;
      pushCreatorBucket(filterText, actionCode);
    } else if (cleanActorRole === "kepala_lab" || cleanActorRole === "kaprog") {
      const counterpartIds = cleanActorRole === "kepala_lab" ? kaprogIds : kepalaLabIds;
      const actorTitle = roleDisplayLabel(cleanActorRole);
      pushUserBucket(
        AUDIENCE_ROLES.APPROVAL_OPTIONAL,
        counterpartIds,
        `Pemberitahuan & approval opsional (jabatan setara) untuk ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName}. ${cleanActorName} (${actorTitle}) telah ${eventVerb}.`,
        actionCode
      );
      pushUserBucket(
        AUDIENCE_ROLES.INFO,
        stafLabIds,
        `Info: ${cleanActorName} (${actorTitle}) ${eventVerb} ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName}. Tidak memerlukan approval staf.`,
        actionCode
      );
      const filterText =
        reqStatus === "SCREENED"
          ? `Info pengajuan ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName} oleh ${cleanActorName} (${actorTitle}) — langsung selesai sesuai kebijakan.`
          : `Pengajuan ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName} dari ${cleanActorName} (${actorTitle}) siap dipantau & difilter.`;
      pushCreatorBucket(filterText, actionCode);
    } else if (cleanActorRole === "creator_web") {
      const allLabUsers = new Set([...kepalaLabIds, ...kaprogIds, ...stafLabIds]);
      pushUserBucket(
        AUDIENCE_ROLES.INFO,
        allLabUsers,
        `Info: Creator Web ${eventVerb} ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName}.`,
        actionCode
      );
    }
    return buckets;
  }

  if (cleanEvent === "APPROVE") {
    const infoUsers = new Set([...stafLabIds, ...kepalaLabIds, ...kaprogIds]);
    addRequesterIfOther(infoUsers);
    const statusText = reqStatus === "APPROVED" ? "telah disetujui penuh dan menunggu penyaringan Creator Web" : "telah mendapat persetujuan tahap";
    pushUserBucket(
      AUDIENCE_ROLES.INFO,
      infoUsers,
      `Pengajuan ${reqNo} (${reqTitle}) di ${cleanLabName} ${statusText} oleh ${cleanActorName} (${roleDisplayLabel(cleanActorRole)})${noteSuffix}`,
      "UPDATE"
    );
    if (reqStatus === "APPROVED") {
      pushCreatorBucket(
        `Siap difilter: ${reqNo} (${reqTitle})${itemPart} di ${cleanLabName} telah disetujui dan menunggu penyaringan Creator Web${noteSuffix}`,
        "UPDATE"
      );
    }
    return buckets;
  }

  if (cleanEvent === "REQUEST_REVISION") {
    const infoUsers = new Set([...stafLabIds, ...kepalaLabIds, ...kaprogIds]);
    addRequesterIfOther(infoUsers);
    pushUserBucket(
      AUDIENCE_ROLES.INFO,
      infoUsers,
      `Revisi diminta untuk ${reqNo} (${reqTitle}) di ${cleanLabName} oleh ${cleanActorName} (${roleDisplayLabel(cleanActorRole)})${noteSuffix}`,
      "UPDATE"
    );
    pushCreatorBucket(
      `Info filter: ${reqNo} (${reqTitle}) di ${cleanLabName} dikembalikan untuk revisi oleh ${cleanActorName}${noteSuffix}`,
      "UPDATE"
    );
    return buckets;
  }

  if (cleanEvent === "REJECT") {
    const infoUsers = new Set([...stafLabIds, ...kepalaLabIds, ...kaprogIds]);
    addRequesterIfOther(infoUsers);
    pushUserBucket(
      AUDIENCE_ROLES.INFO,
      infoUsers,
      `Pengajuan ${reqNo} (${reqTitle}) di ${cleanLabName} ditolak oleh ${cleanActorName} (${roleDisplayLabel(cleanActorRole)})${noteSuffix}`,
      "UPDATE"
    );
    pushCreatorBucket(
      `Info filter: ${reqNo} (${reqTitle}) di ${cleanLabName} ditolak oleh ${cleanActorName}${noteSuffix}`,
      "UPDATE"
    );
    return buckets;
  }

  if (cleanEvent === "SCREEN_DONE" || cleanEvent === "BYPASS_SCREEN") {
    const { accepted, total } = computeScreeningSummary(requestData);
    const infoUsers = new Set([...kepalaLabIds, ...kaprogIds, ...stafLabIds]);
    addRequesterIfOther(infoUsers);
    const modeLabel = cleanEvent === "BYPASS_SCREEN" ? "disaring langsung (bypass)" : "selesai disaring";
    const countPart = total > 0 ? ` (${accepted}/${total} item diterima)` : "";
    pushUserBucket(
      AUDIENCE_ROLES.INFO,
      infoUsers,
      `Pengajuan ${reqNo} (${reqTitle}) di ${cleanLabName} ${modeLabel} oleh Creator Web${countPart}${noteSuffix}`,
      "UPDATE"
    );
    return buckets;
  }

  return buckets;
}

module.exports = {
  CREATOR_GLOBAL_TOPIC,
  PROCUREMENT_EVENTS,
  AUDIENCE_ROLES,
  isUserInProcurementScope,
  buildRoleBuckets,
  sanitizeDocIdSegment,
};
