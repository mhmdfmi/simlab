// Lazy-loaded inside ensureAdminInitialized() so config parsing works standalone and loads fast on Vercel.

const DATABASE_ID =
  process.env.FIREBASE_DATABASE_ID ||
  "ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1";

const FCM_TOPIC_REGEX = /^[a-zA-Z0-9-_.~%]{1,900}$/;
const STALE_TOKEN_ERROR_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

function stripWrappingQuotes(value) {
  let trimmed = String(value || "").trim();
  if (
    (trimmed.startsWith("'") && trimmed.endsWith("'")) ||
    (trimmed.startsWith('"') && trimmed.endsWith('"'))
  ) {
    const inner = trimmed.slice(1, -1).trim();
    if (inner.startsWith("{")) {
      trimmed = inner;
    }
  }
  return trimmed;
}

function tryDecodeBase64Json(raw) {
  const candidate = String(raw || "").trim();
  if (!candidate || candidate.startsWith("{")) return null;
  if (!/^[A-Za-z0-9+/=\s]+$/.test(candidate)) return null;
  try {
    const decoded = Buffer.from(candidate.replace(/\s+/g, ""), "base64").toString("utf8").trim();
    return decoded.startsWith("{") ? decoded : null;
  } catch {
    return null;
  }
}

/**
 * Fixes raw unescaped newlines inside JSON string literals (common when pasting
 * Firebase service account JSON on a mobile browser clipboard).
 */
function sanitizeControlCharsInsideJsonStrings(jsonText) {
  let out = "";
  let inString = false;
  let escaped = false;
  for (let i = 0; i < jsonText.length; i++) {
    const ch = jsonText[i];
    if (inString) {
      if (escaped) {
        out += ch;
        escaped = false;
        continue;
      }
      if (ch === "\\") {
        out += ch;
        escaped = true;
        continue;
      }
      if (ch === '"') {
        inString = false;
        out += ch;
        continue;
      }
      if (ch === "\n") {
        out += "\\n";
        continue;
      }
      if (ch === "\r") {
        continue;
      }
      if (ch === "\t") {
        out += "\\t";
        continue;
      }
      out += ch;
    } else {
      if (ch === '"') {
        inString = true;
      }
      out += ch;
    }
  }
  return out;
}

function normalizePrivateKey(privateKey) {
  return String(privateKey || "")
    .replace(/\r\n/g, "\n")
    .replace(/\\n/g, "\n")
    .trim();
}

function parseServiceAccountFromEnv(env = process.env) {
  const rawPrimary = stripWrappingQuotes(env.FIREBASE_SERVICE_ACCOUNT_JSON || "");
  if (rawPrimary) {
    const decodedBase64 = tryDecodeBase64Json(rawPrimary);
    const jsonCandidate = decodedBase64 || rawPrimary;
    let parsed;
    try {
      parsed = JSON.parse(jsonCandidate);
    } catch (firstErr) {
      try {
        parsed = JSON.parse(sanitizeControlCharsInsideJsonStrings(jsonCandidate));
      } catch {
        return {
          configured: false,
          error: `Format FIREBASE_SERVICE_ACCOUNT_JSON tidak valid: ${firstErr.message}. Pastikan seluruh isi file JSON Service Account dari Firebase Console disalin utuh.`,
        };
      }
    }

    if (!parsed || typeof parsed !== "object") {
      return { configured: false, error: "Isi FIREBASE_SERVICE_ACCOUNT_JSON harus berupa objek JSON." };
    }
    const projectId = String(parsed.project_id || "").trim();
    const clientEmail = String(parsed.client_email || "").trim();
    const privateKey = normalizePrivateKey(parsed.private_key);
    if (!projectId || !clientEmail || !privateKey) {
      return {
        configured: false,
        error: "JSON Service Account tidak lengkap (wajib ada project_id, client_email, dan private_key).",
      };
    }
    if (!privateKey.includes("PRIVATE KEY")) {
      return {
        configured: false,
        error: "Field private_key pada FIREBASE_SERVICE_ACCOUNT_JSON rusak atau terpotong.",
      };
    }
    return {
      configured: true,
      serviceAccount: {
        ...parsed,
        project_id: projectId,
        client_email: clientEmail,
        private_key: privateKey,
      },
      projectId,
    };
  }

  const splitProjectId = String(env.FIREBASE_PROJECT_ID || "").trim();
  const splitClientEmail = String(env.FIREBASE_CLIENT_EMAIL || "").trim();
  const splitPrivateKey = normalizePrivateKey(env.FIREBASE_PRIVATE_KEY || "");
  if (splitProjectId && splitClientEmail && splitPrivateKey) {
    return {
      configured: true,
      serviceAccount: {
        type: "service_account",
        project_id: splitProjectId,
        client_email: splitClientEmail,
        private_key: splitPrivateKey,
      },
      projectId: splitProjectId,
    };
  }

  return {
    configured: false,
    error: "FIREBASE_SERVICE_ACCOUNT_JSON belum diatur di Vercel Environment Variables.",
  };
}

function ensureAdminInitialized(env = process.env) {
  const parsed = parseServiceAccountFromEnv(env);
  if (!parsed.configured) {
    throw new Error(parsed.error);
  }
  const { getApp, getApps, initializeApp, cert } = require("firebase-admin/app");
  const { getAppCheck } = require("firebase-admin/app-check");
  const { getAuth } = require("firebase-admin/auth");
  const { FieldValue, getFirestore } = require("firebase-admin/firestore");
  const { getMessaging } = require("firebase-admin/messaging");
  const app =
    getApps().length > 0
      ? getApp()
      : initializeApp({
          credential: cert(parsed.serviceAccount),
          projectId: parsed.projectId,
        });
  return {
    app,
    projectId: parsed.projectId,
    databaseId: DATABASE_ID,
    appCheck: getAppCheck(app),
    auth: getAuth(app),
    db: getFirestore(app, DATABASE_ID),
    messaging: getMessaging(app),
    FieldValue,
  };
}

async function probeFirestoreAccess(db) {
  try {
    await db.collection("system_config").doc("push_dispatcher").get();
    return { ok: true, error: "" };
  } catch (err) {
    return {
      ok: false,
      error: err && err.message ? err.message : "Gagal mengakses Firestore",
    };
  }
}

const PERMANENT_CREATOR_EMAILS = new Set([
  "muhamadfahmi3240@gmail.com",
  "who.am.i1636@gmail.com",
]);

function normalizeEmail(value) {
  return String(value || "").trim().toLowerCase();
}

function isPermanentCreatorEmail(email) {
  return PERMANENT_CREATOR_EMAILS.has(normalizeEmail(email));
}

function extractBearerToken(req) {
  const authHeader = String((req && req.headers && req.headers.authorization) || "");
  const match = authHeader.match(/^Bearer\s+(.+)$/i);
  return match && match[1] ? match[1].trim() : "";
}

function getAppCheckMode(env = process.env) {
  const raw = String((env && env.APP_CHECK_MODE) || "monitor").trim().toLowerCase();
  if (raw === "off" || raw === "disabled" || raw === "false") return "off";
  if (raw === "enforce" || raw === "strict" || raw === "true") return "enforce";
  if (raw === "monitor" || raw === "log" || raw === "warn") return "monitor";
  return "monitor";
}

function parseRecaptchaConfigFromEnv(env = process.env) {
  const siteKey = String((env && env.RECAPTCHA_SITE_KEY) || "").trim();
  return {
    configured: Boolean(siteKey),
    siteKey,
  };
}

function extractAppCheckToken(req) {
  const headers = (req && req.headers) || {};
  const direct = headers["x-firebase-appcheck"] || headers["X-Firebase-AppCheck"];
  if (direct) return String(direct).trim();
  for (const [key, value] of Object.entries(headers)) {
    if (String(key).toLowerCase() === "x-firebase-appcheck" && value) {
      return String(value).trim();
    }
  }
  return "";
}

async function verifyAppCheckRequest({ req, admin, mode = getAppCheckMode(), res, routeLabel = "api" }) {
  if (mode === "off") {
    return { ok: true, bypassed: true, mode };
  }

  const token = extractAppCheckToken(req);
  if (!token) {
    if (mode === "monitor") {
      console.warn(`[AppCheck:${routeLabel}] Header X-Firebase-AppCheck tidak ada (mode monitor).`);
      return { ok: true, monitored: true, reason: "missing_token", mode };
    }
    res.status(401).json({
      ok: false,
      code: "APP_CHECK_REQUIRED",
      error: "Token keamanan App Check tidak ditemukan. Perbarui aplikasi atau muat ulang halaman.",
    });
    return { ok: false, reason: "missing_token", mode };
  }

  if (!admin || !admin.appCheck || typeof admin.appCheck.verifyToken !== "function") {
    if (mode === "monitor") {
      console.warn(`[AppCheck:${routeLabel}] Verifier App Check belum tersedia (mode monitor).`);
      return { ok: true, monitored: true, reason: "verifier_unavailable", mode };
    }
    res.status(503).json({
      ok: false,
      code: "APP_CHECK_UNAVAILABLE",
      error: "Layanan verifikasi App Check belum siap.",
    });
    return { ok: false, reason: "verifier_unavailable", mode };
  }

  try {
    const claims = await admin.appCheck.verifyToken(token);
    return { ok: true, claims, mode };
  } catch {
    if (mode === "monitor") {
      console.warn(`[AppCheck:${routeLabel}] Token App Check tidak valid (mode monitor).`);
      return { ok: true, monitored: true, reason: "invalid_token", mode };
    }
    res.status(401).json({
      ok: false,
      code: "APP_CHECK_INVALID",
      error: "Verifikasi keamanan App Check gagal atau token sudah kedaluwarsa.",
    });
    return { ok: false, reason: "invalid_token", mode };
  }
}

function parseJsonBody(rawBody) {
  if (typeof rawBody === "string") {
    return JSON.parse(rawBody || "{}");
  }
  return rawBody || {};
}

async function verifyPermanentCreatorCaller(admin, decodedToken) {
  const email = normalizeEmail(decodedToken && decodedToken.email);
  const emailVerified = Boolean(decodedToken && decodedToken.email_verified);
  if (!email || !emailVerified || !isPermanentCreatorEmail(email)) {
    return { ok: false, reason: "Hanya Creator Web Permanen terverifikasi yang diizinkan." };
  }
  const userSnap = await admin.db.collection("users").doc(String(decodedToken.uid || "")).get().catch(() => null);
  if (userSnap && userSnap.exists && userSnap.get("banned") === true) {
    return { ok: false, reason: "Akun Creator Web sedang dinonaktifkan." };
  }
  return { ok: true, email };
}

function parseWebClientConfigFromEnv(env = process.env, fallbackProjectId = "") {
  let parsedConfig = {};
  const rawConfig = stripWrappingQuotes(env.FIREBASE_WEB_CONFIG || "");
  if (rawConfig) {
    const decodedBase64 = tryDecodeBase64Json(rawConfig);
    const candidate = decodedBase64 || rawConfig;
    try {
      const obj = JSON.parse(candidate);
      if (obj && typeof obj === "object" && !Array.isArray(obj)) {
        parsedConfig = obj;
      }
    } catch {
      parsedConfig = {};
    }
  }

  const projectId = String(
    env.FIREBASE_PROJECT_ID || parsedConfig.projectId || fallbackProjectId || ""
  ).trim();
  const apiKey = String(
    env.FIREBASE_WEB_API_KEY || parsedConfig.apiKey || ""
  ).trim();
  const authDomain = String(
    env.FIREBASE_AUTH_DOMAIN || parsedConfig.authDomain || (projectId ? `${projectId}.firebaseapp.com` : "")
  ).trim();

  return {
    configured: Boolean(apiKey),
    apiKey,
    authDomain,
    projectId,
  };
}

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

function hasActorLabScope(actorData, actorEmail, labId, labData) {
  if (isPermanentCreatorEmail(actorEmail)) return true;
  if (!actorData || actorData.banned === true || actorData.status !== "ACTIVE") {
    return false;
  }
  const role = String(actorData.role || "").trim().toLowerCase();
  if (role === "creator_web") return true;
  const cleanLab = sanitizeTopicSegment(labId);
  if (!cleanLab || cleanLab === "ALL" || cleanLab === "GLOBAL") {
    return false;
  }
  const assignedLabs = Array.isArray(actorData.assignedLabIds)
    ? actorData.assignedLabIds.map((l) => sanitizeTopicSegment(l)).filter(Boolean)
    : [];
  if (assignedLabs.includes(cleanLab)) return true;

  const isShared =
    Boolean(labData && (labData.isSharedRoom || labData.majorId === "ALL_MAJORS"));
  if (isShared && assignedLabs.length > 0) return true;

  const actorMajor = sanitizeTopicSegment(actorData.assignedMajorCode);
  const labMajor = sanitizeTopicSegment(labData && labData.majorCode);
  return Boolean(actorMajor && labMajor && actorMajor === labMajor);
}

async function resolveServerNotificationTargets({ db, actorUid, actorEmail, rawPayload }) {
  const cleanActorId = String(actorUid || "").trim();
  const payload = rawPayload || {};
  const entityType = String(payload.entityType || "DATA").trim().toUpperCase().slice(0, 60);
  const entityId = String(payload.entityId || "").trim().slice(0, 128);
  const cleanLab = sanitizeTopicSegment(payload.labId);
  const isCreatorCaller = isPermanentCreatorEmail(actorEmail);

  const actorSnap = await db.collection("users").doc(cleanActorId).get().catch(() => null);
  const actorData = actorSnap && actorSnap.exists ? actorSnap.data() || {} : null;

  if (!isCreatorCaller) {
    if (!actorData || actorData.banned === true || actorData.status !== "ACTIVE") {
      return { allowed: false, reason: "Akun pengirim tidak aktif atau dinonaktifkan." };
    }
  }

  const authoritativeRole = isCreatorCaller
    ? "creator_web"
    : String((actorData && actorData.role) || "staf_lab").trim().toLowerCase();

  const isPersonalUserMutation =
    entityType === "USER" &&
    entityId.length > 0 &&
    !entityId.includes("@") &&
    !entityId.includes("/");

  if (
    !cleanLab ||
    cleanLab === "ALL" ||
    (cleanLab === "GLOBAL" && (!isPersonalUserMutation || authoritativeRole !== "creator_web"))
  ) {
    return { allowed: false, reason: "Scope labId notifikasi tidak diizinkan." };
  }

  let labData = null;
  if (cleanLab !== "GLOBAL") {
    const labSnap = await db.collection("labs").doc(cleanLab).get().catch(() => null);
    labData = labSnap && labSnap.exists ? labSnap.data() || {} : null;
    if (!hasActorLabScope(actorData, actorEmail, cleanLab, labData)) {
      return { allowed: false, reason: "Pengirim tidak memiliki akses pada laboratorium ini." };
    }
  }

  const targetUserIds = [];
  if (isPersonalUserMutation && authoritativeRole === "creator_web" && entityId !== cleanActorId) {
    const targetSnap = await db.collection("users").doc(entityId).get().catch(() => null);
    if (!targetSnap || !targetSnap.exists || targetSnap.get("banned") !== true) {
      targetUserIds.push(entityId);
    }
  }

  const personalTopics = targetUserIds
    .map((uid) => `USER_${uid}`)
    .filter((t) => FCM_TOPIC_REGEX.test(t));

  let primaryTopic = "SIMLAB_ALL_CREATOR";
  let topics = [];
  if (cleanLab === "GLOBAL" && isPersonalUserMutation) {
    primaryTopic = personalTopics[0] || "SIMLAB_ALL_CREATOR";
    topics = Array.from(new Set([...personalTopics, "SIMLAB_ALL_CREATOR"])).slice(0, 16);
  } else {
    const labDept =
      sanitizeTopicSegment(labData && labData.majorCode) ||
      sanitizeTopicSegment(String((labData && labData.majorId) || "").replace(/^major_/i, ""));
    const actorDept =
      sanitizeTopicSegment(actorData && actorData.assignedMajorCode) ||
      sanitizeTopicSegment(String((actorData && actorData.assignedMajorId) || "").replace(/^major_/i, ""));
    const isSharedLab =
      Boolean(labData && (labData.isSharedRoom || labData.majorId === "ALL_MAJORS")) ||
      labDept === "UMUM";

    const resolvedDept = isSharedLab
      ? "UMUM"
      : labDept && labDept !== "ALL"
      ? labDept
      : actorDept && actorDept !== "UMUM" && actorDept !== "ALL"
      ? actorDept
      : "UMUM";

    primaryTopic = buildFcmTopic(cleanLab, resolvedDept);
    topics = Array.from(new Set([primaryTopic, "SIMLAB_ALL_CREATOR", ...personalTopics]))
      .filter((t) => FCM_TOPIC_REGEX.test(t))
      .slice(0, 16);
  }

  return {
    allowed: true,
    authoritativeRole,
    authoritativeActorName: String(
      (actorData && actorData.name) || payload.actorName || "Pengelola Lab"
    )
      .trim()
      .slice(0, 100),
    authoritativeLabId: cleanLab,
    authoritativeLabName: String(
      cleanLab === "GLOBAL"
        ? "Administrasi Akun"
        : (labData && labData.name) || cleanLab
    )
      .trim()
      .slice(0, 100),
    authoritativeMajorCode: String(
      (labData && labData.majorCode) || (actorData && actorData.assignedMajorCode) || ""
    )
      .trim()
      .slice(0, 20),
    primaryTopic,
    topics,
    targetUserIds: targetUserIds.slice(0, 20),
  };
}

module.exports = {
  DATABASE_ID,
  FCM_TOPIC_REGEX,
  STALE_TOKEN_ERROR_CODES,
  PERMANENT_CREATOR_EMAILS,
  normalizeEmail,
  isPermanentCreatorEmail,
  extractBearerToken,
  getAppCheckMode,
  parseRecaptchaConfigFromEnv,
  extractAppCheckToken,
  verifyAppCheckRequest,
  parseJsonBody,
  verifyPermanentCreatorCaller,
  normalizePrivateKey,
  parseServiceAccountFromEnv,
  parseWebClientConfigFromEnv,
  ensureAdminInitialized,
  probeFirestoreAccess,
  sanitizeControlCharsInsideJsonStrings,
  sanitizeTopicSegment,
  buildFcmTopic,
  hasActorLabScope,
  resolveServerNotificationTargets,
};
