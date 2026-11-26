const {
  ensureAdminInitialized,
  parseServiceAccountFromEnv,
  parseWebClientConfigFromEnv,
  probeFirestoreAccess,
} = require("../lib/firebase-admin");

function escapeHtml(text) {
  return String(text || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function createHandler(deps = {}) {
  const getEnv = deps.getEnv || (() => process.env);
  const parseAdminEnv = deps.parseServiceAccountFromEnv || parseServiceAccountFromEnv;
  const parseWebEnv = deps.parseWebClientConfigFromEnv || parseWebClientConfigFromEnv;
  const initAdmin = deps.ensureAdminInitialized || ensureAdminInitialized;
  const probeDb = deps.probeFirestoreAccess || probeFirestoreAccess;

  return async function handler(req, res) {
    res.setHeader("Cache-Control", "no-store");
    res.setHeader("X-Content-Type-Options", "nosniff");

    const env = getEnv();
    const adminEnv = parseAdminEnv(env);
    const webConfig = parseWebEnv(env, adminEnv.projectId || "");
    const cronSecretConfigured = Boolean(String(env.CRON_SECRET || "").trim());

    let firestoreOk = false;
    if (adminEnv.configured) {
      try {
        const admin = initAdmin(env);
        const probe = await probeDb(admin.db);
        firestoreOk = Boolean(probe && probe.ok);
        if (!firestoreOk && probe && probe.error) {
          console.warn("[SIMLAB /] Pemeriksaan koneksi layanan database gagal:", probe.error);
        }
      } catch (err) {
        console.warn(
          "[SIMLAB /] Inisialisasi layanan backend gagal:",
          err && err.message ? err.message : String(err)
        );
      }
    } else if (adminEnv.error) {
      console.warn("[SIMLAB /] Konfigurasi kredensial server belum lengkap:", adminEnv.error);
    }

    const envComplete = Boolean(
      adminEnv.configured && webConfig.configured && cronSecretConfigured
    );
    const healthy = Boolean(envComplete && firestoreOk);

    const briefIssues = [];
    if (!envComplete) {
      briefIssues.push("Sebagian konfigurasi environment server belum lengkap.");
    }
    if (adminEnv.configured && !firestoreOk) {
      briefIssues.push("Koneksi ke layanan database sedang mengalami gangguan.");
    }

    const summaryText = healthy
      ? "Backend berjalan dengan normal. Seluruh environment dan layanan utama aktif tanpa kendala."
      : "Terdapat kendala pada layanan backend. Hubungi administrator sistem untuk pemeriksaan.";

    const accept = String((req && req.headers && req.headers.accept) || "");
    if (accept.includes("application/json") && !accept.includes("text/html")) {
      return res.status(200).json({
        ok: healthy,
        status: healthy ? "normal" : "degraded",
        message: summaryText,
        issues: briefIssues,
        timestampMs: Date.now(),
      });
    }

    const issueListHtml =
      briefIssues.length > 0
        ? `<ul class="issues">${briefIssues
            .map((item) => `<li>${escapeHtml(item)}</li>`)
            .join("")}</ul>`
        : "";

    res.setHeader("Content-Type", "text/html; charset=utf-8");
    return res.status(200).send(`<!doctype html>
<html lang="id">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>SIMLAB — Status Layanan Backend</title>
  <style>
    :root {
      color-scheme: dark;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
      background: linear-gradient(180deg, #0F2A2E 0%, #0B1C21 50%, #09151A 100%);
      color: #F1F5F9;
      padding: 24px 16px;
    }
    .card {
      width: 100%;
      max-width: 460px;
      background: #111D22;
      border-radius: 20px;
      padding: 24px;
      border: 1px solid #1E333C;
      box-shadow: 0 18px 40px rgba(0, 0, 0, 0.35);
    }
    .badge {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      padding: 6px 12px;
      border-radius: 999px;
      font-weight: 700;
      font-size: 12px;
      letter-spacing: 0.4px;
      background: ${healthy ? "rgba(16, 185, 129, 0.16)" : "rgba(245, 158, 11, 0.16)"};
      color: ${healthy ? "#34D399" : "#FBBF24"};
      border: 1px solid ${healthy ? "rgba(16, 185, 129, 0.4)" : "rgba(245, 158, 11, 0.4)"};
    }
    .dot {
      width: 8px;
      height: 8px;
      border-radius: 999px;
      background: ${healthy ? "#10B981" : "#F59E0B"};
    }
    h1 {
      font-size: 20px;
      margin: 14px 0 8px;
      font-weight: 800;
      color: #FFFFFF;
    }
    p {
      margin: 0;
      color: #CBD5E1;
      font-size: 14px;
      line-height: 1.55;
    }
    .issues {
      margin: 14px 0 0;
      padding: 12px 14px 12px 28px;
      background: rgba(239, 68, 68, 0.1);
      border: 1px solid rgba(239, 68, 68, 0.3);
      border-radius: 12px;
      color: #FCA5A5;
      font-size: 13px;
      line-height: 1.5;
    }
    .issues li + li {
      margin-top: 4px;
    }
  </style>
</head>
<body>
  <main class="card">
    <span class="badge"><span class="dot"></span>${healthy ? "BERJALAN NORMAL" : "PERLU PERHATIAN"}</span>
    <h1>SIMLAB Backend Service</h1>
    <p>${escapeHtml(summaryText)}</p>
    ${issueListHtml}
  </main>
</body>
</html>`);
  };
}

const defaultHandler = createHandler();
defaultHandler.createHandler = createHandler;

module.exports = defaultHandler;
