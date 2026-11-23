const { getApps, initializeApp, cert } = require("firebase-admin/app");

const DEFAULT_DATABASE_ID =
  process.env.FIREBASE_DATABASE_ID ||
  "ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1";

function parseServiceAccount() {
  const raw = String(process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "").trim();
  if (!raw) {
    return { configured: false, error: "FIREBASE_SERVICE_ACCOUNT_JSON belum diatur di Vercel Environment Variables." };
  }
  try {
    const parsed = JSON.parse(raw);
    if (!parsed.project_id || !parsed.client_email || !parsed.private_key) {
      return { configured: false, error: "Format JSON Service Account tidak lengkap (project_id/client_email/private_key)." };
    }
    if (getApps().length === 0) {
      initializeApp({ credential: cert(parsed) });
    }
    return { configured: true, projectId: parsed.project_id };
  } catch (err) {
    return { configured: false, error: `JSON Service Account tidak valid: ${err.message}` };
  }
}

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "GET") {
    return res.status(405).json({ ok: false, error: "Method not allowed" });
  }

  const check = parseServiceAccount();
  return res.status(200).json({
    ok: true,
    service: "simlab-vercel-push",
    databaseId: DEFAULT_DATABASE_ID,
    adminConfigured: check.configured,
    projectId: check.projectId || "",
    message: check.configured
      ? "Server push Vercel siap mengirim notifikasi FCM HTTP v1."
      : check.error,
    timestampMs: Date.now(),
  });
};
