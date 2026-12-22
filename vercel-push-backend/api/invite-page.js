const {
  getAppCheckMode,
  parseRecaptchaConfigFromEnv,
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

function safeHttpsUrl(raw, fallback) {
  try {
    const parsed = new URL(String(raw || "").trim());
    return parsed.protocol === "https:" ? parsed.toString() : fallback;
  } catch {
    return fallback;
  }
}

module.exports = async function handler(req, res) {
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Type", "text/html; charset=utf-8");
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("X-Frame-Options", "DENY");

  const check = parseServiceAccountFromEnv();
  const webConfig = parseWebClientConfigFromEnv(
    process.env,
    (check && check.projectId) || DEFAULT_PROJECT_ID
  );
  const recaptchaConfig = parseRecaptchaConfigFromEnv(process.env);
  const appCheckMode = getAppCheckMode(process.env);
  const downloadUrl = safeHttpsUrl(process.env.APP_DOWNLOAD_URL, DEFAULT_DOWNLOAD_URL);

  const clientConfig = {
    configured: webConfig.configured,
    firebaseConfig: {
      apiKey: webConfig.apiKey,
      authDomain: webConfig.authDomain,
      projectId: webConfig.projectId,
    },
    appCheckMode,
    recaptchaConfigured: recaptchaConfig.configured,
    recaptchaSiteKey: recaptchaConfig.siteKey,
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
    .step-pill.error {
      border-color: rgba(239, 68, 68, 0.55);
      color: #FCA5A5;
      background: rgba(239, 68, 68, 0.14);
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
    .verifying-header {
      display: flex;
      align-items: center;
      gap: 12px;
      margin-bottom: 10px;
    }
    .spinner {
      width: 24px;
      height: 24px;
      border-radius: 999px;
      border: 3px solid rgba(45, 212, 191, 0.2);
      border-top-color: var(--teal-light);
      animation: simlab-spin 0.85s linear infinite;
      flex-shrink: 0;
    }
    @keyframes simlab-spin {
      to { transform: rotate(360deg); }
    }
    .status-meta {
      font-size: 12px;
      color: var(--teal-light);
      background: rgba(20, 184, 166, 0.1);
      border: 1px solid rgba(20, 184, 166, 0.25);
      border-radius: 10px;
      padding: 10px 12px;
      line-height: 1.45;
    }
    .alert {
      border-radius: 12px;
      padding: 12px 14px;
      font-size: 12.5px;
      line-height: 1.45;
      margin-bottom: 14px;
      border: 1px solid transparent;
      word-break: break-word;
    }
    .alert-error {
      background: rgba(239, 68, 68, 0.14);
      border-color: rgba(239, 68, 68, 0.45);
      color: #FCA5A5;
    }
    .alert-warning {
      background: rgba(245, 158, 11, 0.14);
      border-color: rgba(245, 158, 11, 0.45);
      color: #FDE68A;
    }
    .alert-info {
      background: rgba(16, 185, 129, 0.14);
      border-color: rgba(16, 185, 129, 0.4);
      color: #A7F3D0;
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
    .field input, .field textarea, .field select {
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
    .field input:focus, .field textarea:focus, .field select:focus {
      border-color: var(--teal);
    }
    .field select:disabled, .field input[readonly] {
      color: #94A3B8;
      background: rgba(13, 23, 28, 0.65);
      border-color: #1E333C;
      cursor: not-allowed;
      opacity: 0.9;
    }
    .field-hint {
      margin-top: 4px;
      font-size: 11px;
      color: var(--muted);
    }
    .field textarea {
      min-height: 70px;
      resize: vertical;
    }
    .field-row {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 10px;
    }
    .address-section {
      border: 1px solid var(--border);
      background: rgba(13, 23, 28, 0.45);
      border-radius: 14px;
      padding: 12px;
      margin-bottom: 14px;
    }
    .address-section-title {
      font-size: 12px;
      font-weight: 700;
      color: var(--teal-light);
      text-transform: uppercase;
      letter-spacing: 0.4px;
      margin: 0 0 10px;
    }
    .address-preview {
      margin-top: 8px;
      padding: 10px 12px;
      border-radius: 10px;
      background: var(--card-elevated);
      border: 1px dashed #2A4652;
      font-size: 12px;
      line-height: 1.45;
      color: #CBD5E1;
      word-break: break-word;
    }
    .address-preview-label {
      font-size: 10.5px;
      font-weight: 700;
      color: var(--muted);
      text-transform: uppercase;
      letter-spacing: 0.4px;
      margin-bottom: 4px;
    }
    .region-status {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      padding: 8px 10px;
      border-radius: 10px;
      margin-bottom: 10px;
      font-size: 11.5px;
      background: rgba(239, 68, 68, 0.14);
      border: 1px solid rgba(239, 68, 68, 0.4);
      color: #FCA5A5;
    }
    .btn-link-inline {
      background: transparent;
      border: 1px solid rgba(252, 165, 165, 0.5);
      color: #FEE2E2;
      border-radius: 8px;
      padding: 6px 10px;
      min-height: 36px;
      font-size: 11.5px;
      font-weight: 700;
      cursor: pointer;
      white-space: nowrap;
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
      <div id="error-box" class="alert alert-error hidden" role="alert"></div>
      <div id="warning-box" class="alert alert-warning hidden" role="status"></div>
      <div id="info-box" class="alert alert-info hidden" role="status"></div>

      <div id="view-verifying">
        <div class="verifying-header">
          <div class="spinner" aria-hidden="true"></div>
          <h2 style="margin:0;">Memverifikasi Tautan Undangan</h2>
        </div>
        <p class="lead">Mohon tunggu sebentar sementara sistem memeriksa keaslian tautan Firebase Authentication Anda.</p>
        <div id="verifying-status" class="status-meta">Menyiapkan modul keamanan Firebase... (batas waktu 15 detik)</div>
      </div>

      <div id="view-error" class="hidden">
        <h2 id="error-title">Verifikasi Tautan Gagal</h2>
        <p class="lead" id="error-lead">Sistem tidak dapat menyelesaikan verifikasi tautan undangan Anda. Silakan periksa detail pesan di atas dan coba lagi.</p>
        <button type="button" class="btn btn-primary" id="btn-retry-verify">Coba Lagi</button>
        <button type="button" class="btn btn-secondary hidden" id="btn-manual-email">Masukkan Email Secara Manual</button>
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
        <p class="lead">Peran, jabatan, dan laboratorium tugas Anda telah dikunci oleh Creator Permanen. Lengkapi data diri berikut untuk mengaktifkan akun.</p>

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
            <input id="field-nip" type="text" required minlength="4" maxlength="30" placeholder="mis. 1234 atau 19850110 201101 1 002" />
            <div class="field-hint">Minimal 4 digit angka (hanya angka, spasi, titik, atau strip).</div>
          </div>
          <div class="field">
            <label for="field-phone">Nomor WhatsApp / Kontak *</label>
            <input id="field-phone" type="tel" required minlength="10" maxlength="20" placeholder="mis. 0812xxxxxxxx" />
          </div>
          <div class="field">
            <label for="field-position">Jabatan (Ditetapkan Creator Permanen)</label>
            <select id="field-position" disabled>
              <option value="">Belum ditetapkan</option>
              <option value="Staff Lab">Staff Lab</option>
              <option value="Kepala Laboratorium">Kepala Laboratorium</option>
              <option value="Kepala Program">Kepala Program</option>
            </select>
            <div class="field-hint">Hanya Creator Permanen yang dapat mengubah jabatan.</div>
          </div>

          <div class="address-section">
            <div class="address-section-title">Alamat Lengkap (Wajib • Data Kemendagri)</div>
            <div id="addr-legacy-hint" class="alert alert-warning hidden" style="margin-bottom:10px;font-size:11.5px;"></div>
            <div id="addr-region-error" class="region-status hidden" role="status">
              <span id="addr-region-error-text">Gagal memuat data wilayah.</span>
              <button type="button" class="btn-link-inline" id="btn-retry-regions">Coba Lagi</button>
            </div>
            <div class="field">
              <label for="addr-province">Provinsi *</label>
              <select id="addr-province" required>
                <option value="">Memuat provinsi...</option>
              </select>
            </div>
            <div class="field">
              <label for="addr-regency">Kabupaten / Kota *</label>
              <select id="addr-regency" required disabled>
                <option value="">Pilih provinsi dahulu</option>
              </select>
            </div>
            <div class="field">
              <label for="addr-district">Kecamatan *</label>
              <select id="addr-district" required disabled>
                <option value="">Pilih kabupaten/kota dahulu</option>
              </select>
            </div>
            <div class="field">
              <label for="addr-village">Kelurahan / Desa *</label>
              <select id="addr-village" required disabled>
                <option value="">Pilih kecamatan dahulu</option>
              </select>
            </div>
            <div class="field">
              <label for="addr-postal">Kode Pos *</label>
              <input id="addr-postal" type="text" inputmode="numeric" required maxlength="5" pattern="[0-9]{5}" placeholder="Otomatis dari kelurahan / 5 digit" />
              <div class="field-hint" id="addr-postal-hint">Terisi otomatis bila tersedia di data wilayah, tetap dapat diubah manual (5 digit).</div>
            </div>
            <div class="field">
              <label for="addr-street">Nama Jalan / Perumahan / Kampung *</label>
              <input id="addr-street" type="text" required minlength="2" maxlength="140" placeholder="mis. Jl. Raya Cileungsi - Jonggol" />
            </div>
            <div class="field">
              <label for="addr-house">Nomor Rumah / Blok (Opsional)</label>
              <input id="addr-house" type="text" maxlength="40" placeholder="mis. No. 12 / Blok B4" />
            </div>
            <div class="field-row">
              <div class="field">
                <label for="addr-rt">RT *</label>
                <input id="addr-rt" type="text" inputmode="numeric" required maxlength="3" pattern="[0-9]{1,3}" placeholder="004" />
              </div>
              <div class="field">
                <label for="addr-rw">RW *</label>
                <input id="addr-rw" type="text" inputmode="numeric" required maxlength="3" pattern="[0-9]{1,3}" placeholder="012" />
              </div>
            </div>
            <div class="field" style="margin-bottom:4px;">
              <label for="addr-notes">Catatan / Patokan (Opsional)</label>
              <input id="addr-notes" type="text" maxlength="160" placeholder="mis. Depan gerbang utama / samping mushola" />
            </div>
            <div class="address-preview hidden" id="addr-preview">
              <div class="address-preview-label">Pratinjau Alamat</div>
              <div id="addr-preview-text"></div>
            </div>
          </div>

          <button type="submit" class="btn btn-primary" id="btn-submit-profile">Simpan Profil &amp; Aktifkan Akun</button>
        </form>
      </div>

      <div id="view-success" class="hidden">
        <h2>Akun SIMLAB Anda Aktif</h2>
        <div class="alert alert-info" id="success-summary"></div>
        <p class="lead">Silakan unduh dan pasang aplikasi Android resmi SIMLAB melalui repositori GitHub di bawah ini, lalu masuk menggunakan <strong>Masuk dengan Google</strong> dengan email yang sama.</p>
        <a id="btn-download-apk" href="${downloadUrl}" target="_blank" rel="noopener noreferrer" class="btn btn-download">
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
  <script>
    (function () {
      var VERIFY_TIMEOUT_MS = 15000;
      window.__simlabBootDone = false;
      window.__simlabVerificationFinished = false;

      function getEl(id) {
        return document.getElementById(id);
      }

      window.__simlabShowFatalState = function (title, message, isWarning) {
        if (window.__simlabVerificationFinished) return;
        window.__simlabVerificationFinished = true;
        var verifying = getEl("view-verifying");
        var errView = getEl("view-error");
        var emailView = getEl("view-email-confirm");
        var profileView = getEl("view-profile-form");
        var successView = getEl("view-success");
        var errBox = getEl("error-box");
        var warnBox = getEl("warning-box");
        var infoBox = getEl("info-box");
        var step1 = getEl("step-1");
        if (verifying) verifying.classList.add("hidden");
        if (emailView) emailView.classList.add("hidden");
        if (profileView) profileView.classList.add("hidden");
        if (successView) successView.classList.add("hidden");
        if (infoBox) infoBox.classList.add("hidden");
        if (isWarning) {
          if (errBox) errBox.classList.add("hidden");
          if (warnBox) {
            warnBox.textContent = message;
            warnBox.classList.remove("hidden");
          }
        } else {
          if (warnBox) warnBox.classList.add("hidden");
          if (errBox) {
            errBox.textContent = message;
            errBox.classList.remove("hidden");
          }
        }
        var titleEl = getEl("error-title");
        if (titleEl && title) titleEl.textContent = title;
        if (step1) step1.className = "step-pill error";
        if (errView) errView.classList.remove("hidden");
      };

      var retryBtn = getEl("btn-retry-verify");
      if (retryBtn) {
        retryBtn.addEventListener("click", function () {
          if (typeof window.__simlabRetry === "function") {
            window.__simlabRetry();
          } else {
            window.location.reload();
          }
        });
      }

      window.__simlabWatchdogTimer = window.setTimeout(function () {
        if (!window.__simlabBootDone && !window.__simlabVerificationFinished) {
          window.__simlabShowFatalState(
            "Verifikasi Melewati Batas Waktu",
            "Halaman tidak berhasil memuat layanan verifikasi Firebase dalam 15 detik. Periksa koneksi internet Anda lalu tekan Coba Lagi.",
            true
          );
        }
      }, VERIFY_TIMEOUT_MS);

      window.addEventListener("error", function (event) {
        if (!window.__simlabBootDone && !window.__simlabVerificationFinished) {
          var detail = (event && event.message) ? " (" + event.message + ")" : "";
          window.__simlabShowFatalState(
            "Gagal Memuat Modul Verifikasi",
            "Komponen autentikasi gagal dimuat di browser ini" + detail + ". Buka tautan di Chrome/Safari terbaru atau tekan Coba Lagi.",
            false
          );
        }
      });

      window.addEventListener("unhandledrejection", function (event) {
        if (!window.__simlabBootDone && !window.__simlabVerificationFinished) {
          var reason = event && event.reason ? (event.reason.message || String(event.reason)) : "";
          window.__simlabShowFatalState(
            "Terjadi Kesalahan Verifikasi",
            "Proses verifikasi berhenti secara tidak terduga" + (reason ? ": " + reason : ".") + " Tekan Coba Lagi.",
            false
          );
        }
      });
    })();
  </script>
  <script type="module">
    const VERIFY_TIMEOUT_MS = 15000;
    const FIREBASE_APP_URL = "https://www.gstatic.com/firebasejs/13.5.1/firebase-app.js";
    const FIREBASE_AUTH_URL = "https://www.gstatic.com/firebasejs/13.5.1/firebase-auth.js";
    const FIREBASE_APP_CHECK_URL = "https://www.gstatic.com/firebasejs/13.5.1/firebase-app-check.js";
    const EMSIFA_BASE_URL = "https://www.emsifa.com/api-wilayah-indonesia/v2";

    const cfg = JSON.parse(document.getElementById("simlab-invite-config").textContent);
    const params = new URLSearchParams(window.location.search);
    const inviteId = (params.get("inviteId") || "").trim();
    const emailFromUrl = (params.get("email") || "").trim().toLowerCase();

    const errorBox = document.getElementById("error-box");
    const warningBox = document.getElementById("warning-box");
    const infoBox = document.getElementById("info-box");
    const verifyingStatus = document.getElementById("verifying-status");
    const errorTitle = document.getElementById("error-title");
    const errorLead = document.getElementById("error-lead");
    const btnManualEmail = document.getElementById("btn-manual-email");

    const viewVerifying = document.getElementById("view-verifying");
    const viewError = document.getElementById("view-error");
    const viewEmailConfirm = document.getElementById("view-email-confirm");
    const viewProfileForm = document.getElementById("view-profile-form");
    const viewSuccess = document.getElementById("view-success");
    const step1 = document.getElementById("step-1");
    const step2 = document.getElementById("step-2");
    const step3 = document.getElementById("step-3");

    const addrProvinceEl = document.getElementById("addr-province");
    const addrRegencyEl = document.getElementById("addr-regency");
    const addrDistrictEl = document.getElementById("addr-district");
    const addrVillageEl = document.getElementById("addr-village");
    const addrPostalEl = document.getElementById("addr-postal");
    const addrPostalHintEl = document.getElementById("addr-postal-hint");
    const addrStreetEl = document.getElementById("addr-street");
    const addrHouseEl = document.getElementById("addr-house");
    const addrRtEl = document.getElementById("addr-rt");
    const addrRwEl = document.getElementById("addr-rw");
    const addrNotesEl = document.getElementById("addr-notes");
    const addrLegacyHintEl = document.getElementById("addr-legacy-hint");
    const addrRegionErrorEl = document.getElementById("addr-region-error");
    const addrRegionErrorTextEl = document.getElementById("addr-region-error-text");
    const btnRetryRegions = document.getElementById("btn-retry-regions");
    const addrPreviewEl = document.getElementById("addr-preview");
    const addrPreviewTextEl = document.getElementById("addr-preview-text");

    const regionCache = {
      provinces: null,
      regencies: new Map(),
      districts: new Map(),
      villages: new Map(),
    };
    let lastRegionRetryFn = null;
    let activeVillageItems = [];

    let activeIdToken = "";
    let auth = null;
    let appCheck = null;
    let firebaseAuthMod = null;
    let firebaseAppCheckMod = null;
    let activeTimeoutId = null;

    function safeGetStorage(key) {
      try {
        return window.localStorage.getItem(key) || "";
      } catch {
        return "";
      }
    }

    function safeSetStorage(key, value) {
      try {
        window.localStorage.setItem(key, value);
      } catch {
        // Ignore storage restrictions in private/in-app browsers
      }
    }

    function safeRemoveStorage(key) {
      try {
        window.localStorage.removeItem(key);
      } catch {
        // Ignore storage restrictions in private/in-app browsers
      }
    }

    function safeHttps(raw, fallback) {
      try {
        const parsed = new URL(String(raw || "").trim());
        return parsed.protocol === "https:" ? parsed.toString() : fallback;
      } catch {
        return fallback;
      }
    }

    function clearAlerts() {
      errorBox.textContent = "";
      errorBox.classList.add("hidden");
      warningBox.textContent = "";
      warningBox.classList.add("hidden");
      infoBox.textContent = "";
      infoBox.classList.add("hidden");
    }

    function showError(msg) {
      warningBox.classList.add("hidden");
      infoBox.classList.add("hidden");
      errorBox.textContent = msg;
      errorBox.classList.remove("hidden");
    }

    function showWarning(msg) {
      errorBox.classList.add("hidden");
      infoBox.classList.add("hidden");
      warningBox.textContent = msg;
      warningBox.classList.remove("hidden");
    }

    function showInfo(msg) {
      errorBox.classList.add("hidden");
      warningBox.classList.add("hidden");
      infoBox.textContent = msg;
      infoBox.classList.remove("hidden");
    }

    function clearActiveTimer() {
      if (window.__simlabWatchdogTimer) {
        window.clearTimeout(window.__simlabWatchdogTimer);
        window.__simlabWatchdogTimer = null;
      }
      if (activeTimeoutId) {
        window.clearTimeout(activeTimeoutId);
        activeTimeoutId = null;
      }
    }

    function setStatusText(text) {
      if (verifyingStatus) {
        verifyingStatus.textContent = text;
      }
    }

    function showStage(stage) {
      viewVerifying.classList.toggle("hidden", stage !== "verifying");
      viewError.classList.toggle("hidden", stage !== "error");
      viewEmailConfirm.classList.toggle("hidden", stage !== "confirm_email");
      viewProfileForm.classList.toggle("hidden", stage !== "profile");
      viewSuccess.classList.toggle("hidden", stage !== "success");

      if (stage === "error") {
        step1.className = "step-pill error";
        step2.className = "step-pill";
        step3.className = "step-pill";
      } else {
        step1.className = "step-pill " + (stage === "verifying" || stage === "confirm_email" ? "active" : "done");
        step2.className = "step-pill " + (stage === "profile" ? "active" : (stage === "success" ? "done" : ""));
        step3.className = "step-pill " + (stage === "success" ? "active" : "");
      }
    }

    function showFailurePanel({ title, message, lead, isWarning = false, allowManualEmail = false }) {
      clearActiveTimer();
      window.__simlabVerificationFinished = true;
      errorTitle.textContent = title || "Verifikasi Tautan Gagal";
      errorLead.textContent = lead || "Periksa pesan di atas. Anda dapat menekan Coba Lagi atau meminta Creator Permanen mengirim ulang tautan undangan.";
      btnManualEmail.classList.toggle("hidden", !allowManualEmail);
      if (isWarning) {
        showWarning(message);
      } else {
        showError(message);
      }
      showStage("error");
    }

    function roleDisplay(code) {
      switch ((code || "").toLowerCase()) {
        case "creator_web": return "Creator Web";
        case "kaprog": return "Kepala Program";
        case "kepala_lab_tik": return "Kepala Laboratorium";
        default: return "Staff Lab";
      }
    }

    function normalizeCanonicalPosition(raw) {
      const lower = String(raw || "").trim().toLowerCase();
      if (!lower) return "";
      if (lower === "staff lab" || lower === "staf lab" || lower.includes("staff lab") || lower.includes("staf lab") || lower.includes("pengelola lab") || lower.includes("teknisi lab")) {
        return "Staff Lab";
      }
      if (lower === "kepala laboratorium" || lower.includes("kepala lab") || lower === "kalab") {
        return "Kepala Laboratorium";
      }
      if (lower === "kepala program" || lower.includes("kaprog") || lower.includes("kepala program")) {
        return "Kepala Program";
      }
      return "";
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
      if (inv.positionHint) {
        items.push("Jabatan: " + inv.positionHint);
      }
      for (const text of items) {
        const span = document.createElement("span");
        span.className = "badge";
        span.textContent = text;
        container.appendChild(span);
      }
    }

    function withTimeout(promise, ms, label) {
      return new Promise((resolve, reject) => {
        const timer = window.setTimeout(() => {
          const err = new Error(label || "Verifikasi melewati batas waktu 15 detik.");
          err.code = "SIMLAB_TIMEOUT";
          reject(err);
        }, ms);
        promise.then(
          (val) => {
            window.clearTimeout(timer);
            resolve(val);
          },
          (err) => {
            window.clearTimeout(timer);
            reject(err);
          }
        );
      });
    }

    function mapAuthError(err) {
      const code = String((err && err.code) || "").trim().toLowerCase();
      const rawMsg = String((err && err.message) || "").trim();
      if (code === "simlab_timeout" || err && err.name === "AbortError") {
        return {
          title: "Verifikasi Melewati Batas Waktu",
          message: "Proses verifikasi melewati batas waktu 15 detik. Periksa koneksi internet Anda lalu tekan Coba Lagi.",
          isWarning: true,
          allowManualEmail: false,
        };
      }
      if (code === "auth/invalid-action-code") {
        return {
          title: "Tautan Sudah Tidak Berlaku",
          message: "Tautan masuk tidak valid atau sudah pernah digunakan. Minta Creator Permanen mengirim ulang undangan baru.",
          isWarning: true,
          allowManualEmail: false,
        };
      }
      if (code === "auth/expired-action-code") {
        return {
          title: "Tautan Undangan Kedaluwarsa",
          message: "Tautan undangan telah melewati masa berlaku. Minta Creator Permanen mengirim ulang tautan baru.",
          isWarning: true,
          allowManualEmail: false,
        };
      }
      if (code === "auth/invalid-email") {
        return {
          title: "Email Tidak Sesuai",
          message: "Alamat email tidak valid atau tidak cocok dengan tautan undangan. Masukkan ulang email Google yang menerima undangan.",
          isWarning: false,
          allowManualEmail: true,
        };
      }
      if (code === "auth/user-disabled") {
        return {
          title: "Akun Dinonaktifkan",
          message: "Akun Firebase ini sedang dinonaktifkan oleh administrator.",
          isWarning: false,
          allowManualEmail: false,
        };
      }
      if (code === "auth/user-not-found") {
        return {
          title: "Undangan Tidak Ditemukan",
          message: "Akun undangan belum terdaftar atau telah dicabut oleh Creator Permanen.",
          isWarning: false,
          allowManualEmail: false,
        };
      }
      if (code === "auth/network-request-failed") {
        return {
          title: "Gangguan Koneksi Jaringan",
          message: "Tidak dapat terhubung ke layanan Firebase Authentication. Periksa koneksi internet Anda lalu tekan Coba Lagi.",
          isWarning: true,
          allowManualEmail: false,
        };
      }
      if (code === "auth/too-many-requests") {
        return {
          title: "Terlalu Banyak Percobaan",
          message: "Terlalu banyak percobaan verifikasi dalam waktu singkat. Tunggu beberapa saat lalu tekan Coba Lagi.",
          isWarning: true,
          allowManualEmail: false,
        };
      }
      if (
        code.startsWith("appcheck/") ||
        code === "app_check_required" ||
        code === "app_check_invalid" ||
        code === "app_check_unavailable"
      ) {
        return {
          title: "Verifikasi Keamanan reCAPTCHA Gagal",
          message:
            rawMsg ||
            "Pemeriksaan keamanan reCAPTCHA Enterprise gagal. Pastikan domain diizinkan, nonaktifkan pemblokir skrip/ad-blocker sementara, lalu tekan Coba Lagi.",
          isWarning: true,
          allowManualEmail: false,
        };
      }
      return {
        title: "Verifikasi Tautan Gagal",
        message: rawMsg || "Tautan masuk tidak valid atau telah kedaluwarsa.",
        isWarning: false,
        allowManualEmail: true,
      };
    }

    async function fetchWithTimeout(url, options = {}, ms = VERIFY_TIMEOUT_MS) {
      const controller = new AbortController();
      const timer = window.setTimeout(() => controller.abort(), ms);
      try {
        return await fetch(url, { ...options, signal: controller.signal });
      } finally {
        window.clearTimeout(timer);
      }
    }

    async function getAppCheckHeaders(forceRefresh = false) {
      if (cfg.appCheckMode === "off" || !appCheck || !firebaseAppCheckMod) {
        if (cfg.appCheckMode === "enforce") {
          const err = new Error("Perlindungan reCAPTCHA Enterprise belum siap. Muat ulang halaman atau hubungi administrator.");
          err.code = "APP_CHECK_UNAVAILABLE";
          throw err;
        }
        return {};
      }
      try {
        const result = await withTimeout(
          firebaseAppCheckMod.getToken(appCheck, forceRefresh),
          VERIFY_TIMEOUT_MS,
          "Verifikasi keamanan reCAPTCHA Enterprise melewati batas waktu 15 detik."
        );
        const token = result && result.token ? String(result.token).trim() : "";
        if (!token) {
          if (cfg.appCheckMode === "enforce") {
            const err = new Error("Token keamanan reCAPTCHA Enterprise tidak tersedia. Nonaktifkan pemblokir skrip lalu tekan Coba Lagi.");
            err.code = "APP_CHECK_REQUIRED";
            throw err;
          }
          return {};
        }
        return { "X-Firebase-AppCheck": token };
      } catch (err) {
        if (cfg.appCheckMode === "enforce") {
          throw err;
        }
        return {};
      }
    }

    async function loadInviteMetadata(idToken, forceAppCheckRefresh = false) {
      const appCheckHeaders = await getAppCheckHeaders(forceAppCheckRefresh);
      const resp = await fetchWithTimeout(
        "/api/complete-invite?inviteId=" + encodeURIComponent(inviteId),
        { headers: { Authorization: "Bearer " + idToken, ...appCheckHeaders } },
        VERIFY_TIMEOUT_MS
      );
      const data = await resp.json().catch(() => ({}));
      if (resp.status === 401 && data.code === "APP_CHECK_INVALID" && !forceAppCheckRefresh) {
        return loadInviteMetadata(idToken, true);
      }
      if (!resp.ok || !data.ok) {
        const err = new Error(data.error || ("Gagal memuat detail undangan (HTTP " + resp.status + ")."));
        err.status = resp.status;
        if (data.code) err.code = data.code;
        throw err;
      }
      return data;
    }

    async function completeSignInWithEmail(email) {
      clearAlerts();
      const cleanEmail = String(email || "").trim().toLowerCase();
      if (!cleanEmail || !cleanEmail.includes("@")) {
        showError("Masukkan alamat email Google yang valid.");
        showStage("confirm_email");
        return;
      }

      window.__simlabVerificationFinished = false;
      safeSetStorage("simlabInviteEmail", cleanEmail);
      setStatusText("Memverifikasi tautan masuk untuk " + cleanEmail + "...");
      showStage("verifying");

      try {
        const cred = await withTimeout(
          firebaseAuthMod.signInWithEmailLink(auth, cleanEmail, window.location.href),
          VERIFY_TIMEOUT_MS,
          "Verifikasi tautan Firebase Authentication melewati batas waktu 15 detik."
        );
        setStatusText("Memeriksa keaslian tiket undangan di server SIMLAB...");
        activeIdToken = await withTimeout(
          cred.user.getIdToken(true),
          VERIFY_TIMEOUT_MS,
          "Pengambilan token sesi melewati batas waktu 15 detik."
        );
        const meta = await loadInviteMetadata(activeIdToken);
        const inv = meta.invitation;

        clearActiveTimer();
        window.__simlabVerificationFinished = true;

        document.getElementById("btn-download-apk").href = safeHttps(meta.downloadUrl || cfg.downloadUrl, cfg.downloadUrl);
        document.getElementById("btn-open-repo").href = safeHttps(cfg.repoUrl, cfg.repoUrl);

        if (inv.status === "COMPLETED") {
          const posText = inv.positionHint ? (" • " + inv.positionHint) : "";
          document.getElementById("success-summary").textContent =
            "Akun " + inv.email + " sudah terverifikasi dan aktif (" + roleDisplay(inv.role) + posText + " • " + (inv.assignedMajorCode || "-") + ").";
          showInfo("Tautan undangan berhasil diverifikasi. Akun Anda sudah aktif.");
          showStage("success");
          return;
        }

        renderBadges(document.getElementById("scope-badges"), inv);
        document.getElementById("field-email").value = inv.email;
        const existing = meta.existingProfile || {};
        document.getElementById("field-name").value = existing.name || "";
        document.getElementById("field-nip").value = existing.nipNim || "";
        document.getElementById("field-username").value = existing.username || "Dibuat otomatis saat simpan (SLB-XXXXXX)";

        const lockedPosition = normalizeCanonicalPosition(inv.positionHint || existing.position || "");
        const posSelect = document.getElementById("field-position");
        posSelect.value = lockedPosition;

        document.getElementById("field-phone").value = existing.phone || "";
        await hydrateAddressForm(existing);
        showInfo("Tautan undangan berhasil diverifikasi. Lengkapi profil di bawah untuk mengaktifkan akun.");
        showStage("profile");
      } catch (err) {
        const mapped = mapAuthError(err);
        showFailurePanel(mapped);
      }
    }

    function showRegionError(msg, retryFn) {
      lastRegionRetryFn = typeof retryFn === "function" ? retryFn : null;
      addrRegionErrorTextEl.textContent = msg;
      addrRegionErrorEl.classList.remove("hidden");
    }

    function hideRegionError() {
      lastRegionRetryFn = null;
      addrRegionErrorEl.classList.add("hidden");
    }

    function populateSelectOptions(selectEl, items, placeholder, selectedId = "") {
      selectEl.textContent = "";
      const defaultOpt = document.createElement("option");
      defaultOpt.value = "";
      defaultOpt.textContent = placeholder;
      selectEl.appendChild(defaultOpt);
      for (const item of items) {
        const opt = document.createElement("option");
        opt.value = String(item.id);
        opt.textContent = String(item.name);
        if (item.postal_code) {
          opt.dataset.postalCode = String(item.postal_code);
        }
        if (selectedId && String(item.id) === String(selectedId)) {
          opt.selected = true;
        }
        selectEl.appendChild(opt);
      }
    }

    function resetSelect(selectEl, placeholder, disabled = true) {
      populateSelectOptions(selectEl, [], placeholder, "");
      selectEl.disabled = disabled;
    }

    async function fetchRegionList(path) {
      const resp = await fetchWithTimeout(EMSIFA_BASE_URL + path, { method: "GET" }, 12000);
      if (!resp.ok) {
        throw new Error("HTTP " + resp.status);
      }
      const payload = await resp.json();
      const rawList = Array.isArray(payload) ? payload : (payload && Array.isArray(payload.data) ? payload.data : []);
      return rawList
        .filter((it) => it && it.id && it.name)
        .map((it) => ({
          id: String(it.id).trim(),
          name: String(it.name).trim(),
          postal_code: it.postal_code ? String(it.postal_code).replace(/[^0-9]/g, "").slice(0, 5) : "",
        }));
    }

    async function loadProvinces(selectedId = "") {
      hideRegionError();
      if (regionCache.provinces) {
        populateSelectOptions(addrProvinceEl, regionCache.provinces, "Pilih Provinsi", selectedId);
        addrProvinceEl.disabled = false;
        return regionCache.provinces;
      }
      resetSelect(addrProvinceEl, "Memuat provinsi...", true);
      try {
        const items = await fetchRegionList("/provinces.json");
        regionCache.provinces = items;
        populateSelectOptions(addrProvinceEl, items, "Pilih Provinsi", selectedId);
        addrProvinceEl.disabled = false;
        return items;
      } catch {
        resetSelect(addrProvinceEl, "Gagal memuat provinsi", true);
        showRegionError("Gagal memuat daftar provinsi dari server wilayah.", () => loadProvinces(selectedId));
        return [];
      }
    }

    async function loadRegencies(provinceId, selectedId = "") {
      hideRegionError();
      if (!provinceId) {
        resetSelect(addrRegencyEl, "Pilih provinsi dahulu", true);
        return [];
      }
      if (regionCache.regencies.has(provinceId)) {
        const cached = regionCache.regencies.get(provinceId);
        populateSelectOptions(addrRegencyEl, cached, "Pilih Kabupaten / Kota", selectedId);
        addrRegencyEl.disabled = false;
        return cached;
      }
      resetSelect(addrRegencyEl, "Memuat kabupaten/kota...", true);
      try {
        const items = await fetchRegionList("/regencies/" + encodeURIComponent(provinceId) + ".json");
        regionCache.regencies.set(provinceId, items);
        populateSelectOptions(addrRegencyEl, items, "Pilih Kabupaten / Kota", selectedId);
        addrRegencyEl.disabled = false;
        return items;
      } catch {
        resetSelect(addrRegencyEl, "Gagal memuat kabupaten/kota", true);
        showRegionError("Gagal memuat daftar kabupaten/kota.", () => loadRegencies(provinceId, selectedId));
        return [];
      }
    }

    async function loadDistricts(regencyId, selectedId = "") {
      hideRegionError();
      if (!regencyId) {
        resetSelect(addrDistrictEl, "Pilih kabupaten/kota dahulu", true);
        return [];
      }
      if (regionCache.districts.has(regencyId)) {
        const cached = regionCache.districts.get(regencyId);
        populateSelectOptions(addrDistrictEl, cached, "Pilih Kecamatan", selectedId);
        addrDistrictEl.disabled = false;
        return cached;
      }
      resetSelect(addrDistrictEl, "Memuat kecamatan...", true);
      try {
        const items = await fetchRegionList("/districts/" + encodeURIComponent(regencyId) + ".json");
        regionCache.districts.set(regencyId, items);
        populateSelectOptions(addrDistrictEl, items, "Pilih Kecamatan", selectedId);
        addrDistrictEl.disabled = false;
        return items;
      } catch {
        resetSelect(addrDistrictEl, "Gagal memuat kecamatan", true);
        showRegionError("Gagal memuat daftar kecamatan.", () => loadDistricts(regencyId, selectedId));
        return [];
      }
    }

    async function loadVillages(districtId, selectedId = "") {
      hideRegionError();
      if (!districtId) {
        activeVillageItems = [];
        resetSelect(addrVillageEl, "Pilih kecamatan dahulu", true);
        return [];
      }
      if (regionCache.villages.has(districtId)) {
        const cached = regionCache.villages.get(districtId);
        activeVillageItems = cached;
        populateSelectOptions(addrVillageEl, cached, "Pilih Kelurahan / Desa", selectedId);
        addrVillageEl.disabled = false;
        return cached;
      }
      resetSelect(addrVillageEl, "Memuat kelurahan/desa...", true);
      try {
        const items = await fetchRegionList("/villages/" + encodeURIComponent(districtId) + ".json");
        regionCache.villages.set(districtId, items);
        activeVillageItems = items;
        populateSelectOptions(addrVillageEl, items, "Pilih Kelurahan / Desa", selectedId);
        addrVillageEl.disabled = false;
        return items;
      } catch {
        activeVillageItems = [];
        resetSelect(addrVillageEl, "Gagal memuat kelurahan/desa", true);
        showRegionError("Gagal memuat daftar kelurahan/desa.", () => loadVillages(districtId, selectedId));
        return [];
      }
    }

    function getSelectedOptionLabel(selectEl) {
      if (!selectEl || !selectEl.value) return "";
      const opt = selectEl.options[selectEl.selectedIndex];
      return opt ? String(opt.textContent || "").trim() : "";
    }

    function sanitizeClientText(v, maxLen) {
      return String(v || "").replace(/[<>{};\\u0000-\\u001F\\u007F]/g, "").replace(/\\s+/g, " ").trim().slice(0, maxLen);
    }

    function buildFormattedAddress(detail) {
      const streetPart = detail.houseNumber
        ? detail.street + " No. " + detail.houseNumber
        : detail.street;
      const parts = [
        streetPart,
        detail.rt || detail.rw ? "RT " + (detail.rt || "-") + "/RW " + (detail.rw || "-") : "",
        detail.villageName ? "Kel. " + detail.villageName : "",
        detail.districtName ? "Kec. " + detail.districtName : "",
        detail.regencyName || "",
        (detail.provinceName || detail.postalCode)
          ? [detail.provinceName, detail.postalCode].filter(Boolean).join(" ")
          : "",
      ].filter(Boolean);
      let formatted = parts.join(", ");
      if (detail.notes) {
        formatted += " (Patokan: " + detail.notes + ")";
      }
      return formatted.slice(0, 400);
    }

    function collectAddressDetail() {
      const rawRt = String(addrRtEl.value || "").replace(/[^0-9]/g, "").slice(0, 3);
      const rawRw = String(addrRwEl.value || "").replace(/[^0-9]/g, "").slice(0, 3);
      return {
        provinceId: String(addrProvinceEl.value || "").trim(),
        provinceName: sanitizeClientText(getSelectedOptionLabel(addrProvinceEl), 80),
        regencyId: String(addrRegencyEl.value || "").trim(),
        regencyName: sanitizeClientText(getSelectedOptionLabel(addrRegencyEl), 100),
        districtId: String(addrDistrictEl.value || "").trim(),
        districtName: sanitizeClientText(getSelectedOptionLabel(addrDistrictEl), 100),
        villageId: String(addrVillageEl.value || "").trim(),
        villageName: sanitizeClientText(getSelectedOptionLabel(addrVillageEl), 100),
        postalCode: String(addrPostalEl.value || "").replace(/[^0-9]/g, "").slice(0, 5),
        street: sanitizeClientText(addrStreetEl.value, 140),
        houseNumber: sanitizeClientText(addrHouseEl.value, 40),
        rt: rawRt ? rawRt.padStart(3, "0") : "",
        rw: rawRw ? rawRw.padStart(3, "0") : "",
        notes: sanitizeClientText(addrNotesEl.value, 160),
      };
    }

    function refreshAddressPreview() {
      const detail = collectAddressDetail();
      const hasAny = detail.street || detail.provinceName || detail.regencyName || detail.districtName || detail.villageName || detail.postalCode || detail.rt || detail.rw;
      if (!hasAny) {
        addrPreviewEl.classList.add("hidden");
        addrPreviewTextEl.textContent = "";
        return;
      }
      addrPreviewTextEl.textContent = buildFormattedAddress(detail);
      addrPreviewEl.classList.remove("hidden");
    }

    async function hydrateAddressForm(existing) {
      const detail = existing && existing.addressDetail && typeof existing.addressDetail === "object"
        ? existing.addressDetail
        : null;
      const legacyText = existing && existing.address ? String(existing.address).trim() : "";

      if (legacyText && !detail) {
        addrLegacyHintEl.textContent = "Alamat lama Anda: " + legacyText + " — mohon lengkapi kembali dalam format wilayah Kemendagri di bawah.";
        addrLegacyHintEl.classList.remove("hidden");
      } else {
        addrLegacyHintEl.classList.add("hidden");
      }

      addrStreetEl.value = detail && detail.street ? String(detail.street) : "";
      addrHouseEl.value = detail && detail.houseNumber ? String(detail.houseNumber) : "";
      addrRtEl.value = detail && detail.rt ? String(detail.rt) : "";
      addrRwEl.value = detail && detail.rw ? String(detail.rw) : "";
      addrNotesEl.value = detail && detail.notes ? String(detail.notes) : "";
      addrPostalEl.value = detail && detail.postalCode ? String(detail.postalCode) : "";

      await loadProvinces(detail ? detail.provinceId : "");
      if (detail && detail.provinceId) {
        await loadRegencies(detail.provinceId, detail.regencyId || "");
      } else {
        resetSelect(addrRegencyEl, "Pilih provinsi dahulu", true);
      }
      if (detail && detail.regencyId) {
        await loadDistricts(detail.regencyId, detail.districtId || "");
      } else {
        resetSelect(addrDistrictEl, "Pilih kabupaten/kota dahulu", true);
      }
      if (detail && detail.districtId) {
        await loadVillages(detail.districtId, detail.villageId || "");
      } else {
        activeVillageItems = [];
        resetSelect(addrVillageEl, "Pilih kecamatan dahulu", true);
      }
      refreshAddressPreview();
    }

    btnRetryRegions.addEventListener("click", () => {
      if (typeof lastRegionRetryFn === "function") {
        lastRegionRetryFn();
      } else {
        loadProvinces(addrProvinceEl.value || "");
      }
    });

    addrProvinceEl.addEventListener("change", async () => {
      resetSelect(addrDistrictEl, "Pilih kabupaten/kota dahulu", true);
      activeVillageItems = [];
      resetSelect(addrVillageEl, "Pilih kecamatan dahulu", true);
      addrPostalEl.value = "";
      addrPostalHintEl.textContent = "Terisi otomatis bila tersedia di data wilayah, tetap dapat diubah manual (5 digit).";
      refreshAddressPreview();
      if (addrProvinceEl.value) {
        await loadRegencies(addrProvinceEl.value, "");
      } else {
        resetSelect(addrRegencyEl, "Pilih provinsi dahulu", true);
      }
      refreshAddressPreview();
    });

    addrRegencyEl.addEventListener("change", async () => {
      activeVillageItems = [];
      resetSelect(addrVillageEl, "Pilih kecamatan dahulu", true);
      addrPostalEl.value = "";
      addrPostalHintEl.textContent = "Terisi otomatis bila tersedia di data wilayah, tetap dapat diubah manual (5 digit).";
      refreshAddressPreview();
      if (addrRegencyEl.value) {
        await loadDistricts(addrRegencyEl.value, "");
      } else {
        resetSelect(addrDistrictEl, "Pilih kabupaten/kota dahulu", true);
      }
      refreshAddressPreview();
    });

    addrDistrictEl.addEventListener("change", async () => {
      addrPostalEl.value = "";
      addrPostalHintEl.textContent = "Terisi otomatis bila tersedia di data wilayah, tetap dapat diubah manual (5 digit).";
      refreshAddressPreview();
      if (addrDistrictEl.value) {
        await loadVillages(addrDistrictEl.value, "");
      } else {
        activeVillageItems = [];
        resetSelect(addrVillageEl, "Pilih kecamatan dahulu", true);
      }
      refreshAddressPreview();
    });

    addrVillageEl.addEventListener("change", () => {
      const selectedId = addrVillageEl.value;
      const found = activeVillageItems.find((it) => String(it.id) === String(selectedId));
      if (found && found.postal_code && /^[0-9]{5}$/.test(found.postal_code)) {
        addrPostalEl.value = found.postal_code;
        addrPostalHintEl.textContent = "Kode pos terisi otomatis dari data kelurahan (" + found.postal_code + "), tetap dapat diubah manual.";
      } else {
        addrPostalHintEl.textContent = "Kode pos tidak tersedia di API untuk kelurahan ini — silakan isi manual (5 digit angka).";
      }
      refreshAddressPreview();
    });

    [addrPostalEl, addrRtEl, addrRwEl].forEach((inputEl) => {
      inputEl.addEventListener("input", () => {
        const maxLen = inputEl === addrPostalEl ? 5 : 3;
        const cleaned = String(inputEl.value || "").replace(/[^0-9]/g, "").slice(0, maxLen);
        if (inputEl.value !== cleaned) inputEl.value = cleaned;
        refreshAddressPreview();
      });
    });

    [addrStreetEl, addrHouseEl, addrNotesEl].forEach((inputEl) => {
      inputEl.addEventListener("input", refreshAddressPreview);
    });

    async function boot() {
      window.__simlabVerificationFinished = false;
      clearAlerts();
      showStage("verifying");

      try {
        if (!cfg.configured) {
          showFailurePanel({
            title: "Konfigurasi Server Belum Siap",
            message: "Layanan aktivasi undangan belum siap. Pastikan konfigurasi Firebase Web sudah diatur oleh administrator.",
            isWarning: false,
            allowManualEmail: false,
          });
          return;
        }
        if (!inviteId) {
          showFailurePanel({
            title: "Tautan Undangan Tidak Lengkap",
            message: "Parameter inviteId tidak ditemukan pada URL undangan. Buka tautan langsung dari email undangan resmi Anda.",
            isWarning: false,
            allowManualEmail: false,
          });
          return;
        }

        if (cfg.appCheckMode === "enforce" && !cfg.recaptchaSiteKey) {
          showFailurePanel({
            title: "Konfigurasi reCAPTCHA Belum Siap",
            message: "Perlindungan keamanan App Check wajib aktif, tetapi RECAPTCHA_SITE_KEY belum diatur di server Vercel. Hubungi administrator.",
            isWarning: false,
            allowManualEmail: false,
          });
          return;
        }

        setStatusText("Memuat modul Firebase Authentication...");
        const imports = [import(FIREBASE_APP_URL), import(FIREBASE_AUTH_URL)];
        if (cfg.appCheckMode !== "off" && cfg.recaptchaSiteKey) {
          imports.push(import(FIREBASE_APP_CHECK_URL));
        }
        const [firebaseAppMod, loadedAuthMod, loadedAppCheckMod] = await withTimeout(
          Promise.all(imports),
          VERIFY_TIMEOUT_MS,
          "Modul Firebase Authentication gagal dimuat dalam 15 detik."
        );
        firebaseAuthMod = loadedAuthMod;
        firebaseAppCheckMod = loadedAppCheckMod || null;
        window.__simlabBootDone = true;

        const app = firebaseAppMod.initializeApp(cfg.firebaseConfig);
        if (firebaseAppCheckMod && cfg.recaptchaSiteKey) {
          setStatusText("Menyiapkan perlindungan keamanan reCAPTCHA...");
          appCheck = firebaseAppCheckMod.initializeAppCheck(app, {
            provider: new firebaseAppCheckMod.ReCaptchaEnterpriseProvider(cfg.recaptchaSiteKey),
            isTokenAutoRefreshEnabled: true,
          });
        }
        auth = firebaseAuthMod.getAuth(app);

        if (!firebaseAuthMod.isSignInWithEmailLink(auth, window.location.href)) {
          showFailurePanel({
            title: "Tautan Undangan Tidak Valid",
            message: "Tautan ini bukan tautan masuk Firebase Auth yang sah atau sudah tidak utuh. Buka tautan langsung dari email undangan Anda.",
            isWarning: true,
            allowManualEmail: false,
          });
          return;
        }

        const savedEmail = safeGetStorage("simlabInviteEmail");
        const candidateEmail = emailFromUrl || savedEmail;
        if (candidateEmail) {
          document.getElementById("confirm-email-input").value = candidateEmail;
          await completeSignInWithEmail(candidateEmail);
        } else {
          clearActiveTimer();
          window.__simlabVerificationFinished = true;
          showInfo("Tautan terdeteksi. Konfirmasi email Google Anda untuk melanjutkan verifikasi.");
          showStage("confirm_email");
        }
      } catch (err) {
        const mapped = mapAuthError(err);
        showFailurePanel(mapped);
      }
    }

    window.__simlabRetry = function () {
      const candidate = (document.getElementById("confirm-email-input").value || emailFromUrl || safeGetStorage("simlabInviteEmail")).trim();
      if (auth && firebaseAuthMod && candidate) {
        completeSignInWithEmail(candidate);
      } else {
        boot();
      }
    };

    btnManualEmail.addEventListener("click", () => {
      clearAlerts();
      showStage("confirm_email");
    });

    document.getElementById("email-confirm-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      await completeSignInWithEmail(document.getElementById("confirm-email-input").value);
    });

    document.getElementById("profile-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      clearAlerts();

      const nameVal = sanitizeClientText(document.getElementById("field-name").value, 120);
      const nipVal = sanitizeClientText(document.getElementById("field-nip").value, 30);
      const rawPhone = String(document.getElementById("field-phone").value || "");
      const phoneClean = rawPhone.replace(/[\\s\\-.()]/g, "").trim();
      const phoneDigits = phoneClean.startsWith("+") ? phoneClean.slice(1) : phoneClean;
      const addressDetail = collectAddressDetail();
      const rawRtVal = String(addrRtEl.value || "").trim();
      const rawRwVal = String(addrRwEl.value || "").trim();

      if (nameVal.length < 3) {
        showError("Nama lengkap wajib diisi (minimal 3 karakter).");
        return;
      }
      if (!/^[0-9][0-9\\s.\\-]*$/.test(nipVal) || (nipVal.match(/[0-9]/g) || []).length < 4) {
        showError("NIP / NBM wajib diisi (minimal 4 digit angka).");
        return;
      }
      if (!/^[0-9]{10,15}$/.test(phoneDigits)) {
        showError("Nomor WhatsApp wajib diisi dan valid (10–15 digit).");
        return;
      }
      if (!addressDetail.provinceId || !addressDetail.provinceName) {
        showError("Provinsi wajib dipilih dari daftar wilayah.");
        return;
      }
      if (!addressDetail.regencyId || !addressDetail.regencyName) {
        showError("Kabupaten / Kota wajib dipilih dari daftar wilayah.");
        return;
      }
      if (!addressDetail.districtId || !addressDetail.districtName) {
        showError("Kecamatan wajib dipilih dari daftar wilayah.");
        return;
      }
      if (!addressDetail.villageId || !addressDetail.villageName) {
        showError("Kelurahan / Desa wajib dipilih dari daftar wilayah.");
        return;
      }
      if (!/^[0-9]{5}$/.test(addressDetail.postalCode)) {
        showError("Kode Pos wajib diisi tepat 5 digit angka.");
        return;
      }
      if (addressDetail.street.length < 2) {
        showError("Nama Jalan / Perumahan / Kampung wajib diisi (minimal 2 karakter).");
        return;
      }
      if (!/^[0-9]{1,3}$/.test(rawRtVal)) {
        showError("RT wajib diisi angka (maksimal 3 digit, contoh: 004).");
        return;
      }
      if (!/^[0-9]{1,3}$/.test(rawRwVal)) {
        showError("RW wajib diisi angka (maksimal 3 digit, contoh: 012).");
        return;
      }
      const formattedAddress = buildFormattedAddress(addressDetail);

      const btn = document.getElementById("btn-submit-profile");
      btn.disabled = true;
      btn.textContent = "Menyimpan Profil...";

      try {
        const submitProfile = async (forceAppCheckRefresh = false) => {
          const freshToken = auth && auth.currentUser
            ? await withTimeout(auth.currentUser.getIdToken(), VERIFY_TIMEOUT_MS, "Gagal memperbarui sesi login.")
            : activeIdToken;
          const appCheckHeaders = await getAppCheckHeaders(forceAppCheckRefresh);
          const resp = await fetchWithTimeout(
            "/api/complete-invite",
            {
              method: "POST",
              headers: {
                "Content-Type": "application/json",
                "Authorization": "Bearer " + freshToken,
                ...appCheckHeaders,
              },
              body: JSON.stringify({
                inviteId,
                name: nameVal,
                nipNim: nipVal,
                phone: phoneClean,
                address: formattedAddress,
                addressDetail,
              }),
            },
            VERIFY_TIMEOUT_MS
          );
          const data = await resp.json().catch(() => ({}));
          if (resp.status === 401 && data.code === "APP_CHECK_INVALID" && !forceAppCheckRefresh) {
            return submitProfile(true);
          }
          if (!resp.ok || !data.ok) {
            const err = new Error(data.error || "Gagal menyimpan profil.");
            if (data.code) err.code = data.code;
            throw err;
          }
          return data;
        };
        const data = await submitProfile(false);
        safeRemoveStorage("simlabInviteEmail");
        document.getElementById("btn-download-apk").href = safeHttps(data.downloadUrl || cfg.downloadUrl, cfg.downloadUrl);
        const emailText = document.getElementById("field-email").value;
        const issuedId = data.username || (data.assignment && data.assignment.username) || "-";
        const assignedPos = (data.assignment && data.assignment.position) || document.getElementById("field-position").value || "";
        const posLabel = assignedPos ? (" • " + assignedPos) : "";
        document.getElementById("success-summary").textContent =
          "Profil " + nameVal + " (" + emailText + ") telah aktif dengan ID " + issuedId +
          " • Peran " + roleDisplay(data.assignment && data.assignment.role) + posLabel + " (" +
          ((data.assignment && data.assignment.majorCode) || "-") + ").";
        showInfo("Profil berhasil disimpan dan akun SIMLAB Anda sudah aktif.");
        showStage("success");
      } catch (err) {
        const mapped = mapAuthError(err);
        showError(mapped.message || "Terjadi kesalahan saat menyimpan profil.");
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
