const {
  parseServiceAccountFromEnv,
  parseWebClientConfigFromEnv,
} = require("../lib/firebase-admin");

const DEFAULT_PROJECT_ID = "gen-lang-client-0379675393";
const DEFAULT_DOWNLOAD_URL = "https://github.com/mhmdfmi/simlab/releases";
const DEFAULT_REPO_URL = "https://github.com/mhmdfmi/simlab";

function safeJsonForScript(obj) {
  return JSON.stringify(obj)
    .replace(/</g, "\\u003c")
    .replace(/>/g, "\\u003e")
    .replace(/&/g, "\\u0026");
}

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "text/html; charset=utf-8");

  const check = parseServiceAccountFromEnv();
  const webConfig = parseWebClientConfigFromEnv(
    process.env,
    (check && check.projectId) || DEFAULT_PROJECT_ID
  );
  const downloadUrl =
    String(process.env.APP_DOWNLOAD_URL || "").trim() || DEFAULT_DOWNLOAD_URL;

  const clientConfig = {
    configured: webConfig.configured,
    firebaseConfig: {
      apiKey: webConfig.apiKey,
      authDomain: webConfig.authDomain,
      projectId: webConfig.projectId,
    },
    downloadUrl,
    repoUrl: DEFAULT_REPO_URL,
  };

  return res.status(200).send(`<!doctype html>
<html lang="id">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>SIMLAB — Aktivasi Undangan &amp; Profil Pengelola</title>
  <style>
    :root {
      --bg-top: #0F2A2E;
      --bg-bottom: #09151A;
      --card: #111D22;
      --card-elevated: #0D171C;
      --border: #1E333C;
      --teal: #14B8A6;
      --teal-dark: #0F766E;
      --teal-light: #2DD4BF;
      --text: #F1F5F9;
      --muted: #94A3B8;
      --danger: #EF4444;
      --warning: #F59E0B;
      --success: #10B981;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      min-height: 100vh;
      font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
      background: linear-gradient(180deg, var(--bg-top) 0%, #0B1C21 45%, var(--bg-bottom) 100%);
      color: var(--text);
      padding: 20px 16px 40px;
      display: flex;
      justify-content: center;
      align-items: flex-start;
    }
    .shell {
      width: 100%;
      max-width: 500px;
      margin-top: 12px;
    }
    .brand {
      display: flex;
      align-items: center;
      gap: 12px;
      margin-bottom: 18px;
    }
    .logo-badge {
      width: 48px;
      height: 48px;
      border-radius: 14px;
      background: var(--teal-dark);
      border: 1.5px solid rgba(45, 212, 191, 0.35);
      display: flex;
      align-items: center;
      justify-content: center;
      font-weight: 800;
      font-size: 16px;
      color: #fff;
      letter-spacing: 0.5px;
      flex-shrink: 0;
    }
    .brand-title {
      font-size: 20px;
      font-weight: 800;
      letter-spacing: 0.4px;
      margin: 0;
    }
    .brand-sub {
      font-size: 12px;
      color: var(--teal-light);
      font-weight: 600;
      margin: 2px 0 0;
    }
    .steps {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 8px;
      margin-bottom: 16px;
    }
    .step-pill {
      background: rgba(17, 29, 34, 0.85);
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 8px 10px;
      font-size: 11px;
      color: var(--muted);
      text-align: center;
      font-weight: 600;
    }
    .step-pill.active {
      border-color: var(--teal);
      color: var(--teal-light);
      background: rgba(20, 184, 166, 0.14);
    }
    .step-pill.done {
      border-color: rgba(16, 185, 129, 0.55);
      color: var(--success);
      background: rgba(16, 185, 129, 0.12);
    }
    .card {
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 20px;
      padding: 20px;
      box-shadow: 0 18px 40px rgba(0, 0, 0, 0.35);
    }
    h2 {
      margin: 0 0 6px;
      font-size: 18px;
      font-weight: 700;
    }
    p.lead {
      margin: 0 0 16px;
      font-size: 13px;
      color: var(--muted);
      line-height: 1.5;
    }
    .alert {
      border-radius: 12px;
      padding: 12px 14px;
      font-size: 12.5px;
      line-height: 1.45;
      margin-bottom: 14px;
      border: 1px solid transparent;
    }
    .alert-error {
      background: rgba(239, 68, 68, 0.14);
      border-color: rgba(239, 68, 68, 0.4);
      color: #FCA5A5;
    }
    .alert-info {
      background: rgba(20, 184, 166, 0.12);
      border-color: rgba(20, 184, 166, 0.35);
      color: #99F6E4;
    }
    .scope-box {
      background: var(--card-elevated);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 12px 14px;
      margin-bottom: 16px;
    }
    .scope-label {
      font-size: 11px;
      color: var(--muted);
      text-transform: uppercase;
      letter-spacing: 0.5px;
      font-weight: 700;
      margin-bottom: 8px;
    }
    .badge-row {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
    .badge {
      display: inline-flex;
      align-items: center;
      padding: 4px 10px;
      border-radius: 999px;
      font-size: 11.5px;
      font-weight: 700;
      background: rgba(45, 212, 191, 0.14);
      color: var(--teal-light);
      border: 1px solid rgba(45, 212, 191, 0.3);
    }
    .field {
      margin-bottom: 12px;
    }
    .field label {
      display: block;
      font-size: 12px;
      font-weight: 600;
      color: #CBD5E1;
      margin-bottom: 5px;
    }
    .field input, .field textarea {
      width: 100%;
      padding: 11px 12px;
      border-radius: 12px;
      border: 1px solid #263E48;
      background: var(--card-elevated);
      color: var(--text);
      font-size: 14px;
      outline: none;
      font-family: inherit;
    }
    .field input:focus, .field textarea:focus {
      border-color: var(--teal);
    }
    .field textarea {
      min-height: 70px;
      resize: vertical;
    }
    .btn {
      width: 100%;
      min-height: 48px;
      border: none;
      border-radius: 12px;
      padding: 12px 16px;
      font-size: 14px;
      font-weight: 700;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      text-decoration: none;
      transition: opacity 0.15s ease;
    }
    .btn:disabled {
      opacity: 0.6;
      cursor: not-allowed;
    }
    .btn-primary {
      background: var(--teal-dark);
      color: #fff;
    }
    .btn-download {
      background: var(--teal);
      color: #05221E;
      margin-top: 8px;
    }
    .btn-secondary {
      background: transparent;
      border: 1px solid #2C4652;
      color: #CBD5E1;
      margin-top: 10px;
    }
    .hidden { display: none !important; }
    .footer-note {
      margin-top: 14px;
      font-size: 11.5px;
      color: var(--muted);
      text-align: center;
      line-height: 1.45;
    }
  </style>
</head>
<body>
  <div class="shell">
    <div class="brand">
      <div class="logo-badge">SL</div>
      <div>
        <h1 class="brand-title">SIMLAB</h1>
        <p class="brand-sub">SMK Muhammadiyah 2 Cileungsi</p>
      </div>
    </div>

    <div class="steps">
      <div id="step-1" class="step-pill active">1. Verifikasi</div>
      <div id="step-2" class="step-pill">2. Profil</div>
      <div id="step-3" class="step-pill">3. Unduh APK</div>
    </div>

    <div class="card">
      <div id="error-box" class="alert alert-error hidden"></div>

      <div id="view-verifying">
        <h2>Memverifikasi Tautan Undangan</h2>
        <p class="lead">Mohon tunggu sebentar sementara sistem memeriksa keaslian tautan Firebase Authentication Anda...</p>
      </div>

      <div id="view-email-confirm" class="hidden">
        <h2>Konfirmasi Email Undangan</h2>
        <p class="lead">Demi keamanan, masukkan ulang alamat email Google yang menerima tautan undangan ini untuk melanjutkan setup profil.</p>
        <form id="email-confirm-form">
          <div class="field">
            <label for="confirm-email-input">Alamat Email Google</label>
            <input id="confirm-email-input" type="email" required placeholder="mis. nama@gmail.com" />
          </div>
          <button type="submit" class="btn btn-primary" id="btn-confirm-email">Verifikasi Email</button>
        </form>
      </div>

      <div id="view-profile-form" class="hidden">
        <h2>Lengkapi Profil Pengelola</h2>
        <p class="lead">Peran dan laboratorium tugas Anda telah dikunci oleh Creator Web. Lengkapi data diri berikut untuk mengaktifkan akun.</p>

        <div class="scope-box">
          <div class="scope-label">Hak Akses yang Ditetapkan</div>
          <div id="scope-badges" class="badge-row"></div>
        </div>

        <form id="profile-form">
          <div class="field">
            <label for="field-email">Email Terverifikasi</label>
            <input id="field-email" type="email" readonly />
          </div>
          <div class="field">
            <label for="field-username">Username / User ID (Otomatis)</label>
            <input id="field-username" type="text" readonly placeholder="Dibuat otomatis oleh sistem (SLB-XXXXXX)" />
          </div>
          <div class="field">
            <label for="field-name">Nama Lengkap *</label>
            <input id="field-name" type="text" required minlength="3" maxlength="120" placeholder="mis. Budi Santoso, S.Kom" />
          </div>
          <div class="field">
            <label for="field-nip">NIP / NBM *</label>
            <input id="field-nip" type="text" required minlength="5" maxlength="30" placeholder="mis. 19850110 201101 1 002" />
          </div>
          <div class="field">
            <label for="field-phone">Nomor WhatsApp / Kontak *</label>
            <input id="field-phone" type="tel" required minlength="10" maxlength="20" placeholder="mis. 0812xxxxxxxx" />
          </div>
          <div class="field">
            <label for="field-position">Jabatan / Unit Tugas (Opsional)</label>
            <input id="field-position" type="text" maxlength="100" placeholder="mis. Teknisi Lab TKJ (Opsional)" />
          </div>
          <div class="field">
            <label for="field-address">Alamat (Opsional)</label>
            <textarea id="field-address" maxlength="240" placeholder="Opsional"></textarea>
          </div>
          <button type="submit" class="btn btn-primary" id="btn-submit-profile">Simpan Profil &amp; Aktifkan Akun</button>
        </form>
      </div>

      <div id="view-success" class="hidden">
        <h2>Akun SIMLAB Anda Aktif</h2>
        <div class="alert alert-info" id="success-summary"></div>
        <p class="lead">Silakan unduh dan pasang aplikasi Android resmi SIMLAB melalui repositori GitHub di bawah ini, lalu masuk menggunakan <strong>Masuk dengan Google</strong> dengan email yang sama.</p>
        <a id="btn-download-apk" href="${DEFAULT_DOWNLOAD_URL}" target="_blank" rel="noopener noreferrer" class="btn btn-download">
          Unduh APK SIMLAB di GitHub
        </a>
        <a id="btn-open-repo" href="${DEFAULT_REPO_URL}" target="_blank" rel="noopener noreferrer" class="btn btn-secondary">
          Buka Halaman Repositori GitHub
        </a>
      </div>
    </div>

    <p class="footer-note">Halaman aktivasi resmi SIMLAB • Akses terenkripsi dengan Firebase Authentication &amp; Zero-Trust Firestore.</p>
  </div>

  <script id="simlab-invite-config" type="application/json">${safeJsonForScript(clientConfig)}</script>
  <script type="module">
    import { initializeApp } from "https://www.gstatic.com/firebasejs/13.4.0/firebase-app.js";
    import { getAuth, isSignInWithEmailLink, signInWithEmailLink } from "https://www.gstatic.com/firebasejs/13.4.0/firebase-auth.js";

    const cfg = JSON.parse(document.getElementById("simlab-invite-config").textContent);
    const params = new URLSearchParams(window.location.search);
    const inviteId = (params.get("inviteId") || "").trim();
    const emailFromUrl = (params.get("email") || "").trim().toLowerCase();

    const errorBox = document.getElementById("error-box");
    const viewVerifying = document.getElementById("view-verifying");
    const viewEmailConfirm = document.getElementById("view-email-confirm");
    const viewProfileForm = document.getElementById("view-profile-form");
    const viewSuccess = document.getElementById("view-success");
    const step1 = document.getElementById("step-1");
    const step2 = document.getElementById("step-2");
    const step3 = document.getElementById("step-3");

    let activeIdToken = "";
    let auth = null;

    function showError(msg) {
      errorBox.textContent = msg;
      errorBox.classList.remove("hidden");
    }

    function clearError() {
      errorBox.textContent = "";
      errorBox.classList.add("hidden");
    }

    function showStage(stage) {
      viewVerifying.classList.toggle("hidden", stage !== "verifying");
      viewEmailConfirm.classList.toggle("hidden", stage !== "confirm_email");
      viewProfileForm.classList.toggle("hidden", stage !== "profile");
      viewSuccess.classList.toggle("hidden", stage !== "success");
      step1.className = "step-pill " + (stage === "verifying" || stage === "confirm_email" ? "active" : "done");
      step2.className = "step-pill " + (stage === "profile" ? "active" : (stage === "success" ? "done" : ""));
      step3.className = "step-pill " + (stage === "success" ? "active" : "");
    }

    function roleDisplay(code) {
      switch ((code || "").toLowerCase()) {
        case "creator_web": return "Creator Web";
        case "kaprog": return "Kaprog";
        case "kepala_lab_tik": return "Kepala Lab";
        default: return "Staf Lab";
      }
    }

    function renderBadges(container, inv) {
      container.innerHTML = "";
      const items = [
        roleDisplay(inv.role),
        "Jurusan: " + (inv.assignedMajorCode || "-"),
        inv.assignedLabIds && inv.assignedLabIds.length > 0
          ? "Lab: " + inv.assignedLabIds.join(", ")
          : "Lab: Belum ada",
      ];
      for (const text of items) {
        const span = document.createElement("span");
        span.className = "badge";
        span.textContent = text;
        container.appendChild(span);
      }
    }

    async function loadInviteMetadata(idToken) {
      const resp = await fetch("/api/complete-invite?inviteId=" + encodeURIComponent(inviteId), {
        headers: { Authorization: "Bearer " + idToken }
      });
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok || !data.ok) {
        throw new Error(data.error || "Gagal memuat detail undangan.");
      }
      return data;
    }

    async function completeSignInWithEmail(email) {
      clearError();
      const cleanEmail = String(email || "").trim().toLowerCase();
      if (!cleanEmail || !cleanEmail.includes("@")) {
        showError("Masukkan alamat email yang valid.");
        return;
      }
      window.localStorage.setItem("simlabInviteEmail", cleanEmail);
      showStage("verifying");
      try {
        const cred = await signInWithEmailLink(auth, cleanEmail, window.location.href);
        activeIdToken = await cred.user.getIdToken(true);
        const meta = await loadInviteMetadata(activeIdToken);
        const inv = meta.invitation;

        document.getElementById("btn-download-apk").href = meta.downloadUrl || cfg.downloadUrl;
        document.getElementById("btn-open-repo").href = cfg.repoUrl;

        if (inv.status === "COMPLETED") {
          document.getElementById("success-summary").textContent =
            "Akun " + inv.email + " sudah aktif (" + roleDisplay(inv.role) + " • " + inv.assignedMajorCode + ").";
          showStage("success");
          return;
        }

        renderBadges(document.getElementById("scope-badges"), inv);
        document.getElementById("field-email").value = inv.email;
        const existing = meta.existingProfile || {};
        document.getElementById("field-name").value = existing.name || "";
        document.getElementById("field-nip").value = existing.nipNim || "";
        document.getElementById("field-username").value = existing.username || "Dibuat otomatis saat simpan (SLB-XXXXXX)";
        document.getElementById("field-position").value = existing.position || inv.positionHint || "";
        document.getElementById("field-phone").value = existing.phone || "";
        document.getElementById("field-address").value = existing.address || "";
        showStage("profile");
      } catch (err) {
        showError(err && err.message ? err.message : "Tautan masuk tidak valid atau telah kedaluwarsa.");
        showStage("confirm_email");
      }
    }

    async function boot() {
      if (!cfg.configured) {
        showError("Layanan aktivasi undangan belum siap. Silakan hubungi administrator sistem.");
        viewVerifying.classList.add("hidden");
        return;
      }
      if (!inviteId) {
        showError("Parameter inviteId tidak ditemukan pada URL undangan.");
        viewVerifying.classList.add("hidden");
        return;
      }

      const app = initializeApp(cfg.firebaseConfig);
      auth = getAuth(app);

      if (!isSignInWithEmailLink(auth, window.location.href)) {
        showError("Tautan ini bukan tautan masuk Firebase Auth yang sah atau sudah tidak utuh. Buka tautan langsung dari email undangan Anda.");
        viewVerifying.classList.add("hidden");
        return;
      }

      const savedEmail = window.localStorage.getItem("simlabInviteEmail") || "";
      const candidateEmail = emailFromUrl || savedEmail;
      if (candidateEmail) {
        document.getElementById("confirm-email-input").value = candidateEmail;
        await completeSignInWithEmail(candidateEmail);
      } else {
        showStage("confirm_email");
      }
    }

    document.getElementById("email-confirm-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      await completeSignInWithEmail(document.getElementById("confirm-email-input").value);
    });

    document.getElementById("profile-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      clearError();

      const stripUnsafe = (v) => String(v || "").replace(/[<>{};\u0000-\u001F\u007F]/g, "").replace(/\s+/g, " ").trim();
      const rawName = String(document.getElementById("field-name").value || "");
      const rawNip = String(document.getElementById("field-nip").value || "");
      const rawPhone = String(document.getElementById("field-phone").value || "");
      const rawPos = String(document.getElementById("field-position").value || "");
      const rawAddr = String(document.getElementById("field-address").value || "");

      const nameVal = stripUnsafe(rawName).slice(0, 120);
      const nipVal = stripUnsafe(rawNip).slice(0, 30);
      const phoneClean = rawPhone.replace(/[\s\-.()]/g, "").trim();
      const phoneDigits = phoneClean.startsWith("+") ? phoneClean.slice(1) : phoneClean;
      const posVal = stripUnsafe(rawPos).slice(0, 100);
      const addrVal = stripUnsafe(rawAddr).slice(0, 240);

      if (nameVal.length < 3) {
        showError("Nama lengkap wajib diisi (minimal 3 karakter).");
        return;
      }
      if (!/^[0-9][0-9\s.\-]*$/.test(nipVal) || (nipVal.match(/[0-9]/g) || []).length < 5) {
        showError("NIP / NBM wajib diisi (minimal 5 digit angka).");
        return;
      }
      if (!/^[0-9]{10,15}$/.test(phoneDigits)) {
        showError("Nomor WhatsApp wajib diisi dan valid (10–15 digit).");
        return;
      }

      const btn = document.getElementById("btn-submit-profile");
      btn.disabled = true;
      btn.textContent = "Menyimpan Profil...";

      try {
        const freshToken = auth && auth.currentUser ? await auth.currentUser.getIdToken() : activeIdToken;
        const resp = await fetch("/api/complete-invite", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "Authorization": "Bearer " + freshToken,
          },
          body: JSON.stringify({
            inviteId,
            name: nameVal,
            nipNim: nipVal,
            position: posVal,
            phone: phoneClean,
            address: addrVal,
          }),
        });
        const data = await resp.json().catch(() => ({}));
        if (!resp.ok || !data.ok) {
          throw new Error(data.error || "Gagal menyimpan profil.");
        }
        window.localStorage.removeItem("simlabInviteEmail");
        document.getElementById("btn-download-apk").href = data.downloadUrl || cfg.downloadUrl;
        const emailText = document.getElementById("field-email").value;
        const issuedId = data.username || (data.assignment && data.assignment.username) || "-";
        document.getElementById("success-summary").textContent =
          "Profil " + nameVal + " (" + emailText + ") telah aktif dengan ID " + issuedId +
          " • Peran " + roleDisplay(data.assignment && data.assignment.role) + " (" +
          ((data.assignment && data.assignment.majorCode) || "-") + ").";
        showStage("success");
      } catch (err) {
        showError(err && err.message ? err.message : "Terjadi kesalahan saat menyimpan profil.");
      } finally {
        btn.disabled = false;
        btn.textContent = "Simpan Profil & Aktifkan Akun";
      }
    });

    boot();
  </script>
</body>
</html>`);
};
