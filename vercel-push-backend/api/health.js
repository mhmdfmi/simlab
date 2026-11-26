const {
  DATABASE_ID,
  ensureAdminInitialized,
  parseServiceAccountFromEnv,
  probeFirestoreAccess,
} = require("../lib/firebase-admin");

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  if (req.method !== "GET") {
    return res.status(405).json({ ok: false, error: "Method not allowed" });
  }

  const check = parseServiceAccountFromEnv();
  if (!check.configured) {
    return res.status(200).json({
      ok: true,
      service: "simlab-vercel-push",
      databaseId: DATABASE_ID,
      adminConfigured: false,
      firestoreOk: false,
      projectId: "",
      message: check.error,
      timestampMs: Date.now(),
    });
  }

  let firestoreOk = false;
  let firestoreError = "";
  try {
    const admin = ensureAdminInitialized();
    const probe = await probeFirestoreAccess(admin.db);
    firestoreOk = probe.ok;
    firestoreError = probe.error;
  } catch (err) {
    firestoreError = err && err.message ? err.message : String(err);
  }

  const webConfigConfigured = Boolean(String(process.env.FIREBASE_WEB_API_KEY || "").trim());
  const cronSecretConfigured = Boolean(String(process.env.CRON_SECRET || "").trim());

  return res.status(200).json({
    ok: true,
    service: "simlab-vercel-push",
    databaseId: DATABASE_ID,
    adminConfigured: true,
    webConfigConfigured,
    cronSecretConfigured,
    firestoreOk,
    firestoreError,
    projectId: check.projectId || "",
    message: firestoreOk
      ? "Server push & keamanan SIMLAB Vercel siap digunakan."
      : `Service account terbaca (project: ${check.projectId}), namun koneksi Firestore gagal: ${firestoreError}`,
    timestampMs: Date.now(),
  });
};
