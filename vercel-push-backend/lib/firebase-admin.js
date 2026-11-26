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

module.exports = {
  DATABASE_ID,
  FCM_TOPIC_REGEX,
  STALE_TOKEN_ERROR_CODES,
  PERMANENT_CREATOR_EMAILS,
  normalizeEmail,
  isPermanentCreatorEmail,
  extractBearerToken,
  parseJsonBody,
  verifyPermanentCreatorCaller,
  normalizePrivateKey,
  parseServiceAccountFromEnv,
  parseWebClientConfigFromEnv,
  ensureAdminInitialized,
  probeFirestoreAccess,
  sanitizeControlCharsInsideJsonStrings,
};
