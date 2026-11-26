const {
  DATABASE_ID,
  ensureAdminInitialized,
  parseServiceAccountFromEnv,
  probeFirestoreAccess,
} = require("../lib/firebase-admin");

function escapeHtml(text) {
  return String(text || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");

  const check = parseServiceAccountFromEnv();
  let firestoreOk = false;
  let firestoreError = "";
  if (check.configured) {
    try {
      const admin = ensureAdminInitialized();
      const probe = await probeFirestoreAccess(admin.db);
      firestoreOk = probe.ok;
      firestoreError = probe.error;
    } catch (err) {
      firestoreError = err && err.message ? err.message : String(err);
    }
  }

  const webConfigConfigured = Boolean(String(process.env.FIREBASE_WEB_API_KEY || "").trim());
  const cronSecretConfigured = Boolean(String(process.env.CRON_SECRET || "").trim());
  const ready = Boolean(check.configured && firestoreOk);
  const statusMessage = !check.configured
    ? check.error
    : firestoreOk
    ? "Server push & keamanan SIMLAB Vercel aktif dan terhubung ke Firestore & FCM HTTP v1."
    : `Firebase Admin terhubung ke '${check.projectId}', tetapi akses Firestore gagal: ${firestoreError}`;

  const accept = String(req.headers.accept || "");
  if (accept.includes("application/json") && !accept.includes("text/html")) {
    return res.status(200).json({
      ok: true,
      service: "simlab-vercel-push",
      runtime: "vercel-serverless-nodejs",
      databaseId: DATABASE_ID,
      adminConfigured: check.configured,
      webConfigConfigured,
      cronSecretConfigured,
      firestoreOk,
      firestoreError,
      ready,
      projectId: check.projectId || "",
      message: statusMessage,
      timestampMs: Date.now(),
    });
  }

  res.setHeader("Content-Type", "text/html; charset=utf-8");
  return res.status(200).send(`<!doctype html>
<html lang="id">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>SIMLAB TKJ — Push Relay Server</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; background: #0f172a; color: #f8fafc; margin: 0; padding: 24px; }
    .card { max-width: 600px; margin: 0 auto; background: #1e293b; border-radius: 16px; padding: 20px; border: 1px solid #334155; }
    .badge { display: inline-block; padding: 6px 12px; border-radius: 999px; font-weight: 700; font-size: 13px; background: ${ready ? "#065f46" : "#92400e"}; color: #fff; }
    h1 { font-size: 20px; margin: 12px 0 8px; }
    p, li { color: #cbd5e1; font-size: 14px; line-height: 1.5; }
    code { background: #0f172a; padding: 2px 6px; border-radius: 6px; color: #5eead4; word-break: break-all; }
    .kv { margin-top: 16px; background: #0f172a; border-radius: 12px; padding: 14px; font-size: 13px; }
    .kv div { margin-bottom: 6px; }
  </style>
</head>
<body>
  <div class="card">
    <span class="badge">${ready ? "SIAP MENGIRIM FCM" : "PERLU KONFIGURASI ENV"}</span>
    <h1>SIMLAB TKJ — Server Push &amp; Undangan (Vercel Serverless)</h1>
    <p>${escapeHtml(statusMessage)}</p>
    <p>Backend ini berjalan otomatis sebagai <strong>Vercel Serverless Functions</strong> tanpa perlu menjalankan perintah <code>node script.ts</code> secara manual.</p>
    <div class="kv">
      <div><strong>Firebase Project ID:</strong> <code>${escapeHtml(check.projectId || "(belum diatur)")}</code></div>
      <div><strong>Firestore Database ID:</strong> <code>${escapeHtml(DATABASE_ID)}</code></div>
      <div><strong>Admin SDK:</strong> ${check.configured ? "Valid" : "Belum valid"}</div>
      <div><strong>Firebase Web API Key (/invite):</strong> ${webConfigConfigured ? "Tersedia" : "Belum diatur"}</div>
      <div><strong>Cron Secret (Auto-Cleanup 24j):</strong> ${cronSecretConfigured ? "Tersedia" : "Belum diatur"}</div>
      <div><strong>Koneksi Firestore:</strong> ${firestoreOk ? "Terhubung" : escapeHtml(firestoreError || "Belum diuji")}</div>
      <div><strong>Endpoint Health JSON:</strong> <a href="/api/health" style="color:#5eead4">/api/health</a></div>
    </div>
    <p style="margin-top:16px">Salin URL domain utama di address bar (tanpa <code>/api/...</code>) ke menu <strong>Pengaturan &rarr; Pengaturan Sistem &rarr; Server Push Notifikasi (Vercel Gratis)</strong> di aplikasi Android SIMLAB TKJ.</p>
  </div>
</body>
</html>`);
};
