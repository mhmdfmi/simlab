<div align="center">

# SIMLAB — Sistem Informasi Manajemen Laboratorium Terpadu

**Aplikasi Android Enterprise Multi-Jurusan untuk Tata Kelola Aset, Peminjaman, Perawatan, Pengajuan & Pelaporan Resmi Laboratorium Sekolah**

[![Android CI & Signed Release](https://github.com/mhmdfmi/simlab/actions/workflows/ci-release.yml/badge.svg)](https://github.com/mhmdfmi/simlab/actions/workflows/ci-release.yml)
[![Deploy Vercel Push Backend](https://github.com/mhmdfmi/simlab/actions/workflows/deploy-vercel-push.yml/badge.svg)](https://github.com/mhmdfmi/simlab/actions/workflows/deploy-vercel-push.yml)
[![GitHub Release](https://img.shields.io/github/v/release/mhmdfmi/simlab?label=Latest%20Release&color=0F766E)](https://github.com/mhmdfmi/simlab/releases)

![Version](https://img.shields.io/badge/Version-3.6.9%20(build%2031)-0F766E?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Android SDK](https://img.shields.io/badge/Android%20SDK-Min%2026%20%7C%20Target%2036-3DDC84?style=flat-square&logo=android&logoColor=white)
![Firebase](https://img.shields.io/badge/Firebase-Firestore%20%7C%20Auth%20%7C%20FCM%20%7C%20App%20Check-DD2C00?style=flat-square&logo=firebase&logoColor=white)
![Node.js](https://img.shields.io/badge/Vercel%20Backend-Node.js%2024.x-000000?style=flat-square&logo=vercel&logoColor=white)

<p>
  <a href="#-daftar-isi">Daftar Isi</a> •
  <a href="#-fitur-utama--matriks-peran">Fitur & Peran</a> •
  <a href="#%EF%B8%8F-arsitektur-sistem">Arsitektur</a> •
  <a href="#-panduan-instalasi--konfigurasi">Instalasi & Setup</a> •
  <a href="#-pengujian--verifikasi">Pengujian</a> •
  <a href="RELEASE_NOTES.md">Catatan Rilis</a>
</p>

</div>

---

> [!IMPORTANT]
> **Rilis Terbaru `v3.6.9` (`versionCode = 31`)** menghadirkan **pasangan Google Fonts modern lokal (`Plus Jakarta Sans` + `Inter`) & token kontras M3 adaptif**, **optimasi transisi layar & performa rendering** (*crossfade* GPU ringan, `SaveableStateHolder` 5 tab utama, Bottom Bar bebas-*relayout*, anotasi `@Immutable` 10 model Firestore, & cache gambar *O(1)*), **desain ulang menu Documents ala file explorer**, serta **sticky search/toolbar dengan lookahead prefetch 5 kartu** di 8 menu operasional. Tidak ada perubahan `firestore.rules` maupun `firestore.indexes.json` dari `v3.6.8` (tetap **23 indeks komposit produksi**). Lihat [Catatan Rilis](RELEASE_NOTES.md) dan [Aturan Rollout](docs/ROLLOUT_RULES.md).

---

## 📑 Daftar Isi

- [✨ Ringkasan & Sorotan `v3.6.9`](#-ringkasan--sorotan-v369)
- [🧩 Fitur Utama & Matriks Peran](#-fitur-utama--matriks-peran)
- [🏛️ Arsitektur Sistem](#%EF%B8%8F-arsitektur-sistem)
  - [Diagram Arsitektur Hybrid](#diagram-arsitektur-hybrid)
  - [Alur Retensi Data Otomatis (24 Jam / 1 Bulan / 3 Bulan)](#alur-retensi-data-otomatis-24-jam--1-bulan--3-bulan)
  - [Struktur Proyek & Clean Architecture Android](#struktur-proyek--clean-architecture-android)
  - [Skema Database Cloud Firestore](#skema-database-cloud-firestore)
  - [Backend Serverless Vercel (`vercel-push-backend`)](#backend-serverless-vercel-vercel-push-backend)
- [🚀 Panduan Instalasi & Konfigurasi](#-panduan-instalasi--konfigurasi)
  - [1. Instalasi Pengguna Akhir (APK Rilis Resmi)](#1-instalasi-pengguna-akhir-apk-rilis-resmi)
  - [2. Setup Pengembangan Lokal Android](#2-setup-pengembangan-lokal-android)
  - [3. Setup Firebase Project, Rules & Indexes](#3-setup-firebase-project-rules--indexes)
  - [4. Setup & Deploy Backend Vercel (Push FCM, Undangan & Cron)](#4-setup--deploy-backend-vercel-push-fcm-undangan--cron)
  - [5. Konfigurasi CI/CD GitHub Actions & Signing Continuity](#5-konfigurasi-cicd-github-actions--signing-continuity)
- [🧪 Pengujian & Verifikasi](#-pengujian--verifikasi)
- [📚 Dokumentasi Pendukung](#-dokumentasi-pendukung)

---

## ✨ Ringkasan & Sorotan `v3.6.9`

**SIMLAB** (`com.aistudio.simlabtkj.wzqpfx`) dirancang untuk operasional laboratorium lintas kompetensi keahlian (*Multi-Jurusan* serta *Ruang Bersama / UMUM*) di lingkungan sekolah kejuruan (SMK Muhammadiyah 2 Cileungsi) dengan arsitektur **Offline-First Cloud Sync** dan pertahanan keamanan berlapis (*Zero-Trust Firestore Rules*, *Google Sign-In Credential Manager*, *Firebase App Check*, *PBKDF2 PIN & Biometric Strong*, *HTTPS Ketat*, *FLAG_SECURE Opsional*, serta *R8 Release Hardening*).

| Area | Kemampuan Utama di `v3.6.2` – `v3.6.9` |
| :--- | :--- |
| **UI/UX, Tipografi Lokal & Performa (`v3.6.9`)** | Pasangan font lokal `Plus Jakarta Sans` + `Inter` (`res/font/`), token kontras M3 (`surfaceContainer*`, `outlineVariant`, `error*`), transisi *crossfade* GPU ringan + `SaveableStateHolder` 5 tab utama, Bottom Bar `graphicsLayer` bebas-*relayout*, `HorizontalDivider` bersih di TopBar/BottomBar, memo `SimlabAppViewModelFactory`, anotasi `@Immutable` pada 10 model Firestore inti, dan cache kunci gambar Base64 *O(1)*. |
| **Documents Explorer & Sticky Scroll (`v3.6.9`)** | Desain ulang **Documents** bergaya file explorer (navigasi *breadcrumb*, *speed dial*, sheet Filter sementara, sheet aksi berkas ringkas), serta header/statistik/tab yang ikut tergulung hingga pencarian & toolbar menempel (*sticky*) dengan *lookahead prefetch* 5 kartu berikutnya pada 8 menu operasional. |
| **Efisiensi Firestore Fase 1 (`v3.6.8`)** | `LabReminderWorker` hanya memindai dokumen **berstatus aktif** (batas disjunction `<= 30`), meneruskan `kbmExclusions` agar pengingat tidak muncul pada hari **Tanpa KBM**, memperpanjang interval periodik ke **3 jam (`UPDATE`)**, menghapus `warmOperationalOfflineCaches` dari jalur FCM, membatasi `lab_notifications` non-Creator hingga **25 terbaru**, dan membatasi trigger `runImmediateCheck` hanya untuk tipe `LAB_BOOKING`, `EQUIPMENT_LOAN`, `MAINTENANCE_TASK`, & `KBM_EXCLUSION`. |
| **Filter Multi-Lab & Sinkronisasi KBM (`v3.6.8`)** | Chip filter **Semua Lab + kode lab** pada **8 menu operasional** (termasuk Mode Fokus; otomatis tersembunyi bila hanya 1 lab), pemilih tanggal KBM di **Peminjaman Lab** yang mengikuti aturan *Tanpa KBM*/libur di Schedule, serta gestur/tombol kembali sekali tekan yang langsung membuka dialog konfirmasi keluar di **Document Viewer/Editor** & **Cetak Laporan Resmi**. |
| **Document Viewer WPS & Spreadsheets (`v3.6.7`)** | Antarmuka terpadu bergaya **WPS Office** (PDF/DOCX) dan **Spreadsheets** (Excel/CSV) dengan **focal-point pinch zoom**, *double-tap* `1.0×`/`2.0×`, pan 1 jari saat zoom, isolasi gestur saat menggambar/mengedit, **`PdfRenderer` + `LruCache` + `PdfBox-Android`** (vektor pena/stabilo/catatan/penghapus), **`Apache POI` (`poi-ooxml`)** dengan kertas A4 & editor *inline* (B/I/U/warna/ukuran/rata/bullet/Undo-Redo), **header baris & kolom sticky** ala Spreadsheets + toolbar format & tab *sheet* di bawah, `ModalBottomSheet` tampilan halaman (Scroll vs Pager, Normal/Sepia/Gelap, preset zoom), serta indikator `Hal X / Y` *auto-fade* 2 detik. |
| **Sinkronisasi API Libur & Kunci Tahun Lalu (`v3.6.6`)** | Endpoint serverless `/api/holidays` di `vercel-push-backend` memakai **API Indonesia** (`use.apiindonesia.id/api/v1/libur?tahun=YYYY`, secret server `API_KEY_KALENDER_INDONESIA`) dengan fallback otomatis **GlianaAI**, *Cache-First* 7 hari pada **`holidays_cache/{YEAR}`** (**1 read / 1 write per tahun** hemat kuota Spark), dan perlindungan *Stale-If-Error*. Seluruh pemilih tanggal & kalender Android tersinkronisasi penuh dan dikunci pada **`currentYear` – `currentYear + 1`**. |
| **Viewer & Editor Dokumen Universal (`v3.6.5`)** | Satu viewer/editor terpadu untuk **dokumen cloud**, **ekspor internal SIMLAB** (XLSX/DOCX/PDF), **tombol Buka File dari Perangkat** (SAF tanpa izin penyimpanan luas), dan **menu Buka dengan SIMLAB (`ACTION_VIEW`)**. Dilengkapi **zoom 2 jari saja** (tanpa tombol +/-), **mesin rumus Excel menengah** (`SUM`, `AVERAGE`, `COUNT`, `COUNTA`, `MIN`, `MAX`, `IF`, `SUMIF`, `ROUND`, referensi antar-sheet & deteksi `#CYCLE!`), **editor blok Word `.docx`**, **editor teks UTF-8 dengan pencarian**, **anotasi PDF** (pena, stabilo, catatan teks + *flatten* ekspor), serta **Save As / timpa lokal / unggah ke Dokumen Lab**. |
| **Kalender Indonesia & Muhammadiyah (`v3.6.4`)** | Sinkronisasi *offline-first* SKB 3 Menteri (2026–2027), hari besar nasional (default *Tetap Masuk*, termasuk Hari Lahir Pancasila & Hari Guru), serta kalender Muhammadiyah/KHGT (1447–1449 H & Milad Muhammadiyah 18 Nov) dengan **override manual 3 mode** (*Libur Penuh*, *Tetap Masuk*, *Masuk Tanpa KBM*). Seluruh **input tanggal** & kalender bulanan menampilkan **angka merah khusus Minggu & Libur Penuh**, **titik warna** pembeda (hijau Muhammadiyah/Islam, biru peringatan, amber tanpa KBM), serta **panel alasan libur & badge sumber** (`Resmi SKB`, `Maklumat / KHGT`, `Perkiraan`, `Diatur Manual`). |
| **Filter & Sortir per Lab (`v3.6.4`)** | Kontrol filter ruang lab lokal & pengurutan per nama lab (`LAB_ASC` / `LAB_DESC`) pada layar **Peminjaman Lab** yang otomatis tersembunyi bila cakupan pengguna hanya 1 lab. |
| **Arsitektur Modular Berbasis Fitur** | Seluruh lapisan kode (`domain`, `data/model`, `data/repository`, `report`, `ui/components`, `ui/screens`) dipisahkan rapi per modul fitur (dengan utilitas lintas modul di `shared/`), termasuk pemecahan 11 layar/modul besar (>1.000 baris) agar mudah dirawat tanpa mengubah tampilan UI. |
| **Performa, Dependensi & Type-Safety** | Dependensi aktif tak terpakai (`retrofit`, `converter-moshi`, `logging-interceptor`, `navigation-compose`) dinonaktifkan agar APK lebih ringan (`okhttp` & `moshi-kotlin` tetap aktif). Fallback kueri Firestore aman `CancellationException`, *typed Flow combiners* (`combine6/7/9/10`) tanpa `UNCHECKED_CAST`, isolasi `StateFlow`, serta **23 indeks komposit produksi**. |
| **Keamanan & Privasi Berlapis** | `network_security_config.xml` memblokir trafik HTTP cleartext (CA sistem saja), aturan R8 bertahap tanpa `-keep class com.example.**` serta stripping `Log.v/d` rilis, redaksi log hash sertifikat SHA-256 (12 karakter prefiks), dan proteksi tangkapan layar `FLAG_SECURE` opsional mencakup layar `SYSTEM_REPORT_SIGNATORY`. |
| **Operasional & Validasi Akun** | **Speed Dial ke atas** untuk ekspor Excel pada **Pengajuan**, **DatePicker** native pada **Shift Logbook**, periode fleksibel **Stock Opname** (rentang tanggal atau ikut semester sistem), sinkronisasi otomatis semester **SMK Muhammadiyah 2 Cileungsi** (*Ganjil 15 Jul–31 Des*, *Genap 1 Jan–30 Jun*, mode `AUTO`/`MANUAL`), **User ID otomatis `SLB-XXXXXX`** read-only saat registrasi, validasi & sanitasi ketat profil (Nama Lengkap, WhatsApp, & NIP/NBM wajib; Jabatan & Alamat opsional), serta **notifikasi pengajuan berbasis peran** (`procurement_event`). |
| **UX Ergonomis & Aksesibilitas** | Target sentuh minimum `48.dp` pada tabel/kartu jadwal, pemesanan lab, & manajemen dokumen, umpan balik haptik sadar-preferensi pada pemindai QR & sakelar keamanan, serta **Mode Fokus Tabel Penuh** (`Search`, `Filter`, `Sort`, `Tabel/Kartu`) pada 7 tabel utama. |
| **Pelaporan Resmi & Retensi Hybrid** | Generator **PDF** 2-pass & **Word `.docx`** (OpenXML murni) lengkap dengan logo sekolah + jurusan, TTD digital *opt-in*, QR verifikasi (`report_verifications`), serta **Vercel Cron + WorkManager** untuk retensi otomatis (24 jam / 30 hari / 90 hari). |

---

## 🧩 Fitur Utama & Matriks Peran

Klik setiap peran di bawah ini untuk melihat batasan hak akses dan kapabilitasnya:

<details>
<summary><strong>👑 Permanent Creator Web & Creator Web (<code>creator_web</code>) — Tata Kelola Global & Sistem</strong></summary>

- Akses penuh lintas seluruh jurusan dan ruang laboratorium (termasuk *Ruang Bersama / UMUM*).
- Manajemen pengguna, persetujuan antrean akses 24 jam (`access_requests`), pembuatan tautan undangan onboarding (`user_invitations` + `/invite`), pemblokiran akun, dan penetapan penandatangan laporan & TTD digital opsional (`report_signatures`).
- Pengaturan sistem eksklusif: **Informasi Umum & Logo Sekolah**, **Logo per Jurusan**, **Kebijakan Peminjaman & Hari Libur**, **Format Kode Aset & Label QR**, **Mode Pemeliharaan Baca-Saja**, **Kebijakan Versi Minimum Klien**, **Backup/Restore JSON**, **Pemeriksa Data Health**, **Import Massal CSV/XLSX**, **Pengumuman Global**, serta **Radar Keamanan & Audit**.
- Penyaringan tahap akhir **Pengajuan Alat & Bahan** (`SCREENED`) serta ekspor workbook `.xlsx` multi-sheet.

</details>

<details>
<summary><strong>🎓 Kepala Program Keahlian (<code>kaprog</code>) — Monitoring Jurusan & Persetujuan</strong></summary>

- Memantau seluruh ruang lab pada jurusan & daftar lab yang ditugaskan (`assignedMajorId`, `assignedLabIds`).
- Akses **Analitik** terbatas pada jurusan dan lab tugasnya.
- Persetujuan tahap **Kaprog** pada modul **Pengajuan Alat & Bahan** (otomatis menyetujui tahap sendiri jika ia pemohon), persetujuan peminjaman & laporan kerusakan sesuai scope.
- Mencetak **Laporan Inventaris** & **Formulir Pengajuan** (PDF/Word) dalam scope serta mengelola TTD digital *opt-in* di **Profil**.

</details>

<details>
<summary><strong>🔬 Kepala Lab (<code>kepala_lab_tik</code>) — Pengelola Teknis Ruang Lab</strong></summary>

- Mengelola aset, unit workstation, BHP, opname stok, perawatan berkala, dan cetak label QR aset pada ruang lab yang ditugaskan.
- Menyetujui/menolak peminjaman alat & ruang lab serta memverifikasi laporan kerusakan.
- Persetujuan tahap **Kepala Lab** pada **Pengajuan Alat & Bahan**, akses **Analitik** sesuai scope, serta pencetakan laporan resmi & verifikasi dokumen.
- Otomatis masuk mode baca-saja apabila Creator Web mengaktifkan **Mode Pemeliharaan**.

</details>

<details>
<summary><strong>🛠️ Staf Lab (<code>staf_lab</code>) — Operasional Harian 9 Modul Lab</strong></summary>

- **CRUD penuh sesuai scope lab** pada 9 modul operasional: *Inventaris & Workstation*, *Bahan Habis Pakai*, *Peminjaman Lab*, *Peminjaman Alat*, *Jadwal Lab & KBM*, *Buku Log & Shift*, *Laporan Kerusakan*, *Opname Stok*, dan *Perawatan*.
- Akses **Analitik** terbatas pada lab & jurusan yang ditugaskan, pembuatan **Pengajuan Alat & Bahan**, pencetakan **Laporan Resmi (PDF/Word)** sesuai scope lab, serta pengelolaan TTD digital *opt-in* di **Profil**.
- Dilengkapi penjaga keamanan bisnis (mis. pinjaman hanya dapat dihapus setelah berstatus *Kembali*; sesi opname *Final* bersifat *immutable*; setiap mutasi non-pemilik tercatat di `audit_logs`).

</details>

---

## 🏛️ Arsitektur Sistem

### Diagram Arsitektur Hybrid

SIMLAB memadukan klien Android **Offline-First** (Jetpack Compose + Firestore Persistent SQLite Cache), layanan keamanan & database **Google Firebase** (Spark-tier friendly), serta backend serverless **Node.js 24 di Vercel** untuk pengiriman push FCM HTTP v1, halaman klaim undangan (`/invite`), dan cron retensi data harian.

```mermaid
flowchart TB
    subgraph Android["📱 Android App (Kotlin + Jetpack Compose M3)"]
        UI["UI Layer (45 Screens + Focus Mode + Internal PDF/DOCX Viewer)"]
        Gate["Startup Gate Chain\n(CrashReport → AppIntegrity → ClientPolicy → Auth → SyncDiagnostics)"]
        Domain["Domain Layer\n(15 Pure Policy & Workflow Engines)"]
        Repo["Data / Repository Layer\n(45 Repositories + FirestoreProvider + CloudSyncMonitor)"]
        Report["Report Engine\n(PdfReportRenderer + DocxReportWriter + QR Verifier)"]
        Worker["Background Workers\n(WorkManager + SimlabFCM + NetworkConnectivityMonitor)"]

        UI --> Gate --> Domain --> Repo
        UI --> Report
        Worker --> Repo
    end

    subgraph Firebase["🔥 Google Firebase Platform"]
        Auth["Firebase Auth\n(Google Sign-In Credential Manager)"]
        AppCheck["Firebase App Check\n(Play Integrity / Debug Provider)"]
        FS["Cloud Firestore\nDB: ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1\n+ Zero-Trust firestore.rules"]
        FCM["Firebase Cloud Messaging\n(FCM HTTP v1 Topic & Token Fan-out)"]
    end

    subgraph Vercel["▲ Vercel Serverless Backend (vercel-push-backend · Node.js 24)"]
        Health["GET /api/health"]
        Push["POST /api/dispatch-notification"]
        Invite["GET /invite & POST /api/complete-invite"]
        Cron["GET|POST /api/access-requests\n(Daily Cron 0 17 * * * UTC)"]
        Cleanup["lib/retention-cleanup.js"]

        Cron --> Cleanup
    end

    subgraph GitHub["🐙 GitHub Platform & CI/CD"]
        Actions["GitHub Actions\n(ci-release.yml & deploy-vercel-push.yml)"]
        Releases["GitHub Releases\n(Signed APK/AAB + SHA256SUMS.txt)"]
    end

    Repo <-->|"Offline SQLite Cache + Snapshot Listeners"| FS
    Gate -->|"ID Token + Email Verified"| Auth
    Android -->|"Attestation"| AppCheck
    Repo -->|"Firebase ID Token (Bearer)"| Push
    Repo -->|"Check Update + Verify SHA-256"| Releases
    FCM -->|"Push Alerts (Quiet Hours aware)"| Worker
    Vercel -->|"Firebase Admin SDK"| Auth
    Vercel -->|"Firebase Admin SDK"| FS
    Push -->|"HTTP v1"| FCM
    Actions --> Releases
    Actions --> Vercel
```

---

### Alur Retensi Data Otomatis (24 Jam / 1 Bulan / 3 Bulan)

Untuk menjaga performa query dan hemat kuota baca/simpan di Firebase Spark, retensi berjalan secara **hybrid** antara cron backend Vercel dan worker lokal perangkat:

```mermaid
flowchart LR
    CronTrigger["⏰ Vercel Cron\n0 17 * * * UTC (00:00 WIB)\nGET /api/access-requests\n(Auth: Bearer CRON_SECRET)"] --> Runner["retention-cleanup.js"]
    LocalWorker["📱 LabReminderWorker\n(Pembersihan Cache & Notifikasi Lokal)"] --> LocalCleanup["Hapus notifikasi lokal terbaca > 24 jam"]

    Runner --> Stage1["1️⃣ lab_notifications\nfirstReadAtMs <= now - 24 jam\n→ Hapus Dokumen"]
    Runner --> Stage2["2️⃣ audit_logs\ncreatedAt <= now - 30 hari\n→ Pindah ke audit_logs_archive"]
    Runner --> Stage3["3️⃣ audit_logs & audit_logs_archive\ncreatedAt <= now - 90 hari\n→ Hapus Permanen"]
    Stage1 & Stage2 & Stage3 --> Audit["Catat SYSTEM_RETENTION_CLEANUP di audit_logs"]
```

---

### Struktur Proyek & Clean Architecture Android

Arsitektur aplikasi mengikuti pola **Clean Architecture + MVVM / Unidirectional StateFlow** (`collectAsStateWithLifecycle`) tanpa dependensi *DI framework* berat (menggunakan *Constructor Injection* dan `SimlabRepositories` factory).

<details>
<summary><strong>📂 Peta Direktori Lengkap (Terverifikasi di Repository)</strong></summary>

```text
simlab/
├── .github/workflows/
│   ├── ci-release.yml                 # Pipeline uji unit/Robolectric/Firestore Emulator, R8 signed APK/AAB & GitHub Release
│   └── deploy-vercel-push.yml         # Pipeline uji Node.js, sinkron env Vercel, deploy & health check /api/health
├── app/src/main/java/com/example/
│   ├── MainActivity.kt                # Entry point Compose + gerbang keamanan berlapis (Crash/Tamper/Policy/Auth/Lock)
│   ├── SimlabApplication.kt           # Inisialisasi LocalCrashRecorder, Firebase, NetworkMonitor, CloudSyncMonitor & Channel Notifikasi
│   ├── application/                   # Koordinator lintas repository (SimlabAppViewModel, TypedFlowCombiners, MultiMajorMigrationService, ReminderSyncCoordinator)
│   ├── domain/                        # Sub-paket fitur pure business policy (JVM testable):
│   │   ├── shared/                    # AccessPolicy, MultiMajorScopePolicy, HierarchyReferenceResolver, HistoryDeduplicator
│   │   ├── inventory/                 # AssetStockPolicy, AssetDamageSyncPolicy, BulkImportParser
│   │   ├── booking/                   # BookingConflictValidator, LabReminderEvaluator, QuietHoursPolicy
│   │   ├── procurement/               # ProcurementWorkflow (state machine paralel Kepala Lab + Kaprog + Creator Screening)
│   │   ├── governance/                # BackupSerializer, DataHealthAnalyzer, AuditRetentionPolicy
│   │   ├── analytics/                 # AnalyticsCalculator
│   │   └── reporting/                 # ReportSignatoryLinker
│   ├── data/
│   │   ├── model/                     # Sub-paket fitur model immutable + DTO Moshi ({shared,access,inventory,booking,procurement,documents,governance})
│   │   └── repository/                # Sub-paket fitur repository ({shared,access,academic,inventory,booking,procurement,documents,notification,governance,reporting}) + FirestoreQueryUtils
│   ├── report/                        # Engine pelaporan resmi tanpa library berbayar:
│   │   ├── shared/                    # ReportModels, ReportType, SignerResolver, IndonesianNumber, ReportFileHelper
│   │   ├── builders/                  # InventoryReportBuilder, ProcurementReportBuilder
│   │   └── renderers/                 # PdfReportRenderer, PdfReportSignatureAndLayout, DocxReportWriter, DocxXmlExtractor
│   ├── ui/
│   │   ├── navigation/                # SimlabNavigation, SimlabAppShell, SimlabNavRouter (FLAG_SECURE guard), SimlabShellChrome
│   │   ├── screens/                   # Sub-paket fitur Compose M3 screens ({shared,access,academic,inventory,booking,procurement,documents,notification,governance,analytics,reporting})
│   │   ├── components/                # Sub-paket fitur komponen reusable, Focus Mode tabel penuh, dialog & pembaca dokumen internal
│   │   └── theme/                     # Material 3 ColorScheme, Typography, Shapes, lokalisasi ID/EN, haptik & Reduce Motion
│   ├── util/                          # AppIntegrityGuard (redaksi prefiks hash), AppUpdater (SHA-256), BiometricLockHelper (PBKDF2), QrCodeUtils, ExcelExportHelper
│   └── worker/                        # SimlabFirebaseMessagingService, FcmTopicSyncManager, LabReminderWorker, CloudSyncWorker
├── app/src/main/res/xml/
│   └── network_security_config.xml    # Konfigurasi HTTPS ketat (cleartextTrafficPermitted="false", CA sistem saja)
├── docs/
│   ├── ROLLOUT_RULES.md               # Urutan wajib deploy Firestore Rules sebelum distribusi APK
│   ├── SMOKE_TEST_MANUAL.md           # Panduan uji startup R8 & verifikasi manual perangkat
│   └── UPGRADE_NOTES.md               # Aturan kontinuitas signing key APK & verifikasi apksigner
├── scripts/
│   ├── ci-smoke-release.sh            # Skrip smoke test 25 detik APK rilis via adb
│   └── set-sysadmin-claim.js          # Utilitas CLI pengelolaan klaim admin
├── firebase-functions/                # Cloud Functions 2nd-gen opsional (Node.js 24, firebase-admin 14.7.0, firebase-functions 7.4.0)
├── vercel-push-backend/
│   ├── api/                           # 6 Serverless endpoint (index, health, dispatch-notification, access-requests, invite-page, complete-invite)
│   ├── lib/                           # firebase-admin.js, retention-cleanup.js, procurement-notifications.js & profile-validation.js
│   ├── tests/                         # Suite node --test (43 test)
│   └── vercel.json                    # Konfigurasi rewrite & daily cron /api/access-requests (0 17 * * *)
├── firebase.json                      # Konfigurasi named database & port emulator (Firestore 8085, Auth 9099)
├── firestore.rules                    # Aturan keamanan Firestore aktif (Zero-Trust)
├── firestore.indexes.json             # 23 indeks komposit produksi
├── firestore.test.js                  # Suite uji rules menggunakan @firebase/rules-unit-testing
└── RELEASE_NOTES.md                   # Riwayat rilis resmi (dibaca otomatis oleh CI saat publish GitHub Release)
```

</details>

---

### Skema Database Cloud Firestore

SIMLAB menggunakan **Named Firestore Database**:
`ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1` (didefinisikan di `firebase.json` dan `app/src/main/res/values/firebase_applet_config.xml`).

<details>
<summary><strong>🗄️ Daftar Koleksi Utama & Kontrol Akses (<code>firebase-blueprint.json</code> & <code>firestore.rules</code>)</strong></summary>

| Koleksi | Fungsi | Kontrol Keamanan Utama |
| :--- | :--- | :--- |
| `users` (+ `fcmTokens`, `sessions`, `login_history`) | Profil, peran, scope jurusan/lab, status aktif/ban, & token perangkat | `list` terbatas Permanent Creator; user hanya baca profil sendiri; perlindungan anti-eskalasi role. |
| `user_invitations` & `access_requests` | Onboarding undangan email-link & antrean persetujuan 24 jam | Hanya Permanent Creator yang mengelola undangan & persetujuan akses. |
| `system_config` | `branding` & `client_policy` (publik pra-login), `general_info`, `maintenance_mode`, `operational_policy`, `numbering_qr`, `report_signatory` | Penulisan eksklusif Permanent Creator; `maintenance_mode` mengunci tulis non-Creator di level server. |
| `labs`, `asset_categories`, `school_majors`, `school_classes`, `school_subjects`, `school_personnel` | Master data laboratorium, kategori, jurusan (termasuk logo jurusan), kelas, mapel & guru/staf | Terisolasi baca untuk pengguna aktif; mutasi oleh admin berwenang/Creator. |
| `assets` & `asset_workstations` | Inventaris aset & unit PC individual ter-sync stok | Validasi invarian server: `good + minor + heavy + lost == totalStock` + `hasLabScope`. |
| `lab_bookings`, `equipment_loans`, `damage_reports`, `consumables`, `consumable_logs`, `maintenance_tasks`, `lab_shift_logs`, `stock_opname_sessions` | Operasional harian 9 modul laboratorium | Validasi tipe/rentang, `hasLabScope(labId)`, serta kunci *Maintenance Mode*. |
| `procurement_requests` | Pengajuan alat & bahan paralel (Kepala Lab + Kaprog + Creator Screening) | 3 indeks komposit (`labId+createdAt`, `status+updatedAt`, `createdBy+createdAt`), larangan self-tampering tahap lain. |
| `documents` (+ `chunks`) & `document_folders` | Repositori dokumen & SOP multi-jurusan berbasis `accessKeys` | Kontrol akses per folder/peran/user & chunking aman batas ukuran dokumen Firestore. |
| `report_signatures` & `report_verifications` | TTD digital *opt-in* per UID & registry QR verifikasi dokumen resmi | `report_signatures` tanpa `allow list`; `report_verifications` immutable setelah terbit (`allow update: if false`). |
| `lab_notifications`, `audit_logs`, `audit_logs_archive`, `global_announcements` | Notifikasi scoped, jejak audit permanen, arsip log (> 30 hari), & pengumuman global | `lab_notifications` validasi `firstReadAtMs`/`readBy`; `audit_logs` append-only; `audit_logs_archive` read-only admin/Creator. |

</details>

---

### Backend Serverless Vercel (`vercel-push-backend`)

Berjalan di **Node.js `24.x`** dengan **`firebase-admin 14.7.0`** tanpa memerlukan upgrade Firebase Blaze Plan untuk Cloud Functions. (Direktori opsional `firebase-functions/` juga telah selaras ke **Node.js `24`**, **`firebase-admin 14.7.0`**, dan **`firebase-functions 7.4.0`**.)

| Endpoint | Metode | Autentikasi | Fungsi |
| :--- | :--- | :--- | :--- |
| `/` (rewrite → `/api/index`) | `GET` | Publik | Halaman status informasi layanan backend SIMLAB. |
| `/api/health` | `GET` | Publik | Cek kesiapan Firebase Admin SDK, koneksi Firestore, dan status `ok` + `firestoreOk`. |
| `/api/dispatch-notification` | `POST` | Firebase ID Token (`Bearer`) | Memvalidasi pengirim di Firestore, menghitung target topik/token aman di server (anti-spoofing, termasuk notifikasi pengajuan berbasis peran via `lib/procurement-notifications.js`), serta mengirim push FCM HTTP v1 dengan *rate limiting*. |
| `/invite` (rewrite → `/api/invite-page`) | `GET` | Publik (Token Undangan) | Halaman web onboarding penerima undangan Creator Web (validasi Firebase Email Link + set password/klaim akun, menampilkan auto-generated User ID `SLB-XXXXXX` & validasi profil ketat via `lib/profile-validation.js`). |
| `/api/complete-invite` | `POST` | Firebase ID Token (`email_verified`) | Mengklaim undangan `INVITED` secara transaksional, men-generate username unik **`SLB-XXXXXX`**, memvalidasi/mensanitasi input wajib (Nama Lengkap, WhatsApp, NIP/NBM) via `lib/profile-validation.js`, & mengaktifkan profil (menolak klaim `creator_web` mandiri). |
| `/api/access-requests` | `GET` / `POST` | `Authorization: Bearer <CRON_SECRET>` atau Permanent Creator ID Token | **Cron Harian (`0 17 * * *` UTC)** untuk membersihkan `access_requests` kedaluwarsa **serta** menjalankan `runRetentionCleanup()` (notifikasi terbaca > 24 jam, arsip log > 30 hari, hapus permanen > 90 hari). |

---

## 🚀 Panduan Instalasi & Konfigurasi

Pilih bagian yang sesuai dengan kebutuhan Anda untuk membuka langkah demi langkah:

<details open>
<summary><strong>1. Instalasi Pengguna Akhir (APK Rilis Resmi)</strong></summary>

1. Buka halaman [**GitHub Releases**](https://github.com/mhmdfmi/simlab/releases) resmi repositori ini.
2. Unduh berkas `simlab-v3.6.9-release.apk` dan `SHA256SUMS.txt` dari rilis terbaru.
3. *(Disarankan)* Verifikasi integritas berkas APK sebelum memasang di perangkat:
   ```bash
   sha256sum -c SHA256SUMS.txt --ignore-missing
   ```
4. Pasang APK di perangkat Android (minimal **Android 8.0 Oreo / API 26**, direkomendasikan **Android 10+**).
5. Untuk pembaruan selanjutnya, gunakan menu **Pengaturan → Tentang, Changelog & Panduan → Periksa Pembaruan Aplikasi** langsung di dalam SIMLAB; aplikasi akan otomatis memverifikasi hash SHA-256 sebelum menjalankan installer.

> [!WARNING]
> **Kontinuitas Tanda Tangan APK:** Selalu unduh pembaruan dari rilis resmi agar sertifikat penandatanganan cocok (*in-place upgrade*). Jika sebelumnya pernah memasang build debug lokal, lakukan *uninstall* satu kali sebelum memasang APK rilis resmi (lihat [`docs/UPGRADE_NOTES.md`](docs/UPGRADE_NOTES.md)).

</details>

<details>
<summary><strong>2. Setup Pengembangan Lokal Android</strong></summary>

#### Prasyarat
- **JDK 21** (Temurin / JetBrains Runtime / Oracle OpenJDK 21)
- **Android Studio** terbaru dengan **Android SDK 36** (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`)
- **Gradle 9.3.1** (sudah dikonfigurasi via `./gradlew`)
- **Node.js 24.x** (untuk menguji backend Vercel dan aturan Firestore Emulator)

#### Langkah Setup
1. **Clone repositori:**
   ```bash
   git clone https://github.com/mhmdfmi/simlab.git
   cd simlab
   ```
2. **Pasang konfigurasi Firebase Android:**
   Letakkan berkas `google-services.json` proyek Firebase Anda ke:
   ```text
   app/google-services.json
   ```
   Pastikan berkas tersebut memuat client untuk package `com.aistudio.simlabtkj.wzqpfx` beserta **SHA-1** debug (`debug.keystore`) dan release keystore Anda agar Google Sign-In melalui Jetpack Credential Manager bekerja.
3. **Siapkan berkas `.env` lokal (opsional, jangan di-commit):**
   Salin `.env.example` menjadi `.env` di root proyek dan isi konfigurasi yang diperlukan:
   ```bash
   cp .env.example .env
   ```
   ```env
   VERCEL_BACKEND_URL=https://domain-backend-vercel-anda.vercel.app
   GITHUB_OWNER=mhmdfmi
   GITHUB_REPO=simlab
   GITHUB_REPO_URL=https://github.com/mhmdfmi/simlab
   ```
4. **Kompilasi & Jalankan Build Debug:**
   ```bash
   ./gradlew :app:assembleDebug
   ```
5. **Debug Firebase App Check di Emulator/Perangkat Uji:**
   Logcat saat aplikasi debug berjalan akan mencetak token debug App Check (`DebugAppCheckProvider`). Daftarkan token tersebut di **Firebase Console → App Check → Manage debug tokens** selama masa pengembangan.

</details>

<details>
<summary><strong>3. Setup Firebase Project, Rules & Indexes</strong></summary>

1. **Aktifkan Layanan di Firebase Console:**
   - **Authentication:** Aktifkan metode masuk **Google** dan **Email Link (passwordless sign-in)** (untuk alur undangan `/invite`).
   - **Firestore Database:** Pastikan database bernama `ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1` sudah tersedia (sesuai `firebase.json` dan `app/src/main/res/values/firebase_applet_config.xml`). Jika memakai database lain, sesuaikan kedua berkas tersebut secara konsisten.
   - **App Check:** Daftarkan aplikasi Android (`com.aistudio.simlabtkj.wzqpfx`) dengan provider **Play Integrity** (sertakan SHA-256 sertifikat rilis).
   - **Cloud Messaging (FCM):** Aktifkan Cloud Messaging API v1 di Google Cloud project terkait.
2. **Instal Firebase CLI & uji `firestore.rules` secara lokal sebelum deploy:**
   ```bash
   npm install -g firebase-tools
   firebase emulators:exec --project demo-no-project --only auth,firestore "node --test firestore.test.js"
   ```
3. **Deploy Firestore Rules & Composite Indexes ke Production:**
   ```bash
   firebase login
   firebase use <FIREBASE_PROJECT_ID>
   firebase deploy --only firestore:rules,firestore:indexes
   ```

> [!NOTE]
> **Status Produksi Rules & Indexes (`v3.6.4` – `v3.6.9`):** `firestore.rules` `v3.6.4` sudah di-deploy ke produksi; **`v3.6.6`** menambahkan aturan baca-saja `holidays_cache/{yearId}` (wajib deploy sebelum sinkronisasi live); **`v3.6.8`** menambahkan **3 composite index baru** (`lab_bookings`: `labId+status` & `scopeType+status`, serta `maintenance_tasks`: `labId+status`) — total **23 indeks komposit produksi**; **`v3.6.9`** tidak membawa perubahan rules maupun composite index baru.

> [!CAUTION]
> **Aturan Rollout Wajib:**
> - **Selalu deploy `firestore.rules` & `firestore.indexes.json` terlebih dahulu** dan pastikan seluruh **23 indeks komposit produksi** berstatus `Enabled`/`READY` sebelum mendistribusikan APK baru (`docs/ROLLOUT_RULES.md`).
> - **Jangan pernah** men-deploy berkas `firestore.rules.next`; berkas tersebut hanyalah draf cadangan dan tidak boleh dipublikasikan langsung ke produksi.

</details>

<details>
<summary><strong>4. Setup & Deploy Backend Vercel (Push FCM, Undangan & Cron)</strong></summary>

1. **Siapkan Service Account Firebase:**
   Buka **Firebase Console → Project Settings → Service Accounts → Generate new private key**, lalu simpan isi JSON-nya secara aman.
2. **Pasang & uji dependensi secara lokal:**
   ```bash
   cd vercel-push-backend
   npm ci
   node -c api/*.js lib/*.js
   npm test
   ```
3. **Konfigurasi Environment Variables di Vercel Project Settings:**
   Atur variabel berikut di environment **Production** (dan **Preview** bila diperlukan):
   - `FIREBASE_SERVICE_ACCOUNT_JSON` — JSON utuh Service Account Firebase (atau base64 valid).
   - `FIREBASE_WEB_API_KEY` — Web API Key proyek Firebase (untuk endpoint klaim undangan `/invite`).
   - `CRON_SECRET` — string acak rahasia panjang (dipakai otomatis oleh Vercel Cron saat memanggil `/api/access-requests`).
   - `API_KEY_KALENDER_INDONESIA` — API key server-side untuk endpoint `/api/holidays` (API Indonesia primary; otomatis fallback ke GlianaAI bila kosong/habis kuota).
   - `FIREBASE_WEB_CONFIG` *(opsional)* — JSON konfigurasi web Firebase kustom untuk `/invite`.
4. **Pastikan Root Directory & Deployment Protection:**
   - Jika menghubungkan langsung via dashboard Vercel, atur **Root Directory** ke `vercel-push-backend` (workflow GitHub Actions otomatis mendeteksi apakah Root Directory sudah `vercel-push-backend` atau masih root repo).
   - **Matikan Vercel Deployment Protection / Authentication** pada deployment produksi agar aplikasi Android dan Vercel Cron dapat mengakses `/api/*` tanpa HTTP `401/403`.
5. **Verifikasi Setelah Deploy:**
   ```bash
   curl -s https://domain-vercel-anda.vercel.app/api/health
   ```
   Pastikan respons JSON mengembalikan `"ok": true` dan `"firestoreOk": true`.

</details>

<details>
<summary><strong>5. Konfigurasi CI/CD GitHub Actions & Signing Continuity</strong></summary>

Repositori ini memiliki dua workflow otomatis di `.github/workflows/`:

1. **`ci-release.yml` (*Android CI & Signed Release*)**
   - Berjalan pada push ke `main`/`master` (mengabaikan perubahan khusus `vercel-push-backend/**` dan `**.md`), tag `v*`, atau manual `workflow_dispatch`.
   - Menguji backend Node.js (**50 unit tests**), unit/Robolectric tests Android (termasuk `LabReminderEvaluatorTest`, `NotificationPrivacyAndWorkerTest`, `LocalLabFilterHelperTest`, `LabBookingDaySyncHelperTest`, `DocumentViewerWpsEnginesTest`, `ExcelFormulaEngineTest`, `DocumentCodecsRoundTripTest`, & `UniversalDocumentViewerTest`), `firestore.test.js` di Firebase Emulator (**JDK 21 LTS**, **`firebase-tools@15.40.0`**, cache `/home/runner/.cache/firebase/emulators` via `actions/cache@v6.1.0`, serta memverifikasi batas maksimal 1000 ekspresi rules), membangun Release APK & AAB bertanda tangan dengan R8 (`isMinifyEnabled = true`), memverifikasi `versionCode` monoton lebih tinggi & kecocokan `tag_name` terhadap `v<versionName>`, menjalankan smoke test emulator jika `/dev/kvm` tersedia, mengunggah R8 `mapping.txt` sebagai artefak privat, dan menerbitkan **GitHub Release** berisi `simlab-<tag>-release.apk`, `simlab-<tag>-release.aab`, dan `SHA256SUMS.txt`.

2. **`deploy-vercel-push.yml` (*Deploy Vercel Push Backend*)**
   - Berjalan otomatis pada perubahan di `vercel-push-backend/**` atau manual `workflow_dispatch`.
   - Menjalankan `npm test`, menyinkronkan env secrets ke Vercel, men-deploy ke Vercel, dan memverifikasi `/api/health`.

#### Daftar GitHub Repository Secrets & Variables

| Nama | Jenis | Dipakai Oleh Workflow | Keterangan |
| :--- | :--- | :--- | :--- |
| `RELEASE_KEYSTORE_BASE64` | Secret | `ci-release.yml` | Keystore `.jks` rilis yang di-encode Base64 (wajib, tanpa fallback debug). |
| `STORE_PASSWORD` | Secret | `ci-release.yml` | Password keystore rilis. |
| `KEY_PASSWORD` | Secret | `ci-release.yml` | Password key alias di dalam keystore rilis. |
| `RELEASE_KEY_ALIAS` | Secret | `ci-release.yml` | Alias key sumber (otomatis dinormalisasi ke `upload` saat build). |
| `GOOGLE_SERVICES_JSON` / `_BASE64` | Secret | `ci-release.yml` & `deploy-vercel-push.yml` | Isi `app/google-services.json` (JSON mentah atau Base64). |
| `EXPECTED_RELEASE_CERT_SHA256` | **Variable** | `ci-release.yml` | Fingerprint SHA-256 sertifikat rilis resmi untuk mencegah rilis beda kunci (kontinuitas upgrade APK). |
| `VERCEL_BACKEND_URL` | Secret | Kedua workflow | URL produksi Vercel (diinjeksikan ke `BuildConfig.DEFAULT_VERCEL_BACKEND_URL` & dicek `/api/health`). |
| `VERCEL_TOKEN` | Secret | `deploy-vercel-push.yml` | Personal/Team Access Token Vercel (scope *Full Account* disarankan). |
| `VERCEL_PROJECT_ID` | Secret | `deploy-vercel-push.yml` | ID atau slug proyek Vercel (`prj_...`). |
| `VERCEL_ORG_ID` / `VERCEL_USER_ID` | Secret | `deploy-vercel-push.yml` | Team ID (`team_...`) atau User ID Vercel (opsional bila token berlingkup personal/team tunggal). |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | Secret | `deploy-vercel-push.yml` | JSON Service Account Firebase untuk disinkronkan ke Vercel Env. |
| `FIREBASE_WEB_API_KEY` | Secret | `deploy-vercel-push.yml` | Web API Key Firebase (fallback otomatis diekstrak dari `google-services.json` bila kosong). |
| `CRON_SECRET` | Secret | `deploy-vercel-push.yml` | Rahasia Bearer token untuk jadwal cron harian `/api/access-requests`. |

</details>

---

## 🧪 Pengujian & Verifikasi

Gunakan perintah berikut untuk menjalankan seluruh lapisan pengujian sebelum melakukan rilis:

<details>
<summary><strong>⚡ Daftar Perintah Pengujian Lengkap (Backend, Unit Android, Firestore Emulator & Smoke Test)</strong></summary>

```bash
# 1. Uji Sintaks & Unit Test Backend Vercel (Node.js 24)
npm ci --prefix vercel-push-backend
node -c vercel-push-backend/api/*.js vercel-push-backend/lib/*.js firebase-functions/index.js
npm test --prefix vercel-push-backend

# 2. Uji Unit Test Android (JVM + Robolectric)
./gradlew :app:testDebugUnitTest

# 3. Uji Aturan Keamanan Firestore & Integrasi Emulator
firebase emulators:exec --project demo-no-project --only auth,firestore \
  "node --test firestore.test.js && ./gradlew :app:testDebugUnitTest --tests 'com.example.ui.screens.ScreensComposeRenderTest' --tests 'com.example.data.repository.SimlabRulesAndIntegrityRuleTest'"

# 4. Build Release APK & AAB Bertanda Tangan (butuh env KEYSTORE_PATH / STORE_PASSWORD / KEY_PASSWORD)
./gradlew :app:assembleRelease :app:bundleRelease

# 5. Smoke Test APK Rilis pada Perangkat / Emulator Lokal via ADB (25 detik)
bash scripts/ci-smoke-release.sh app/build/outputs/apk/release/app-release.apk hasil-smoke
```

</details>

---

## 📚 Dokumentasi Pendukung

- **[Catatan Rilis (`RELEASE_NOTES.md`)](RELEASE_NOTES.md)** — Riwayat perubahan lengkap dari `v3.3` hingga `v3.6.9`.
- **[Aturan Rollout & Kompatibilitas (`docs/ROLLOUT_RULES.md`)](docs/ROLLOUT_RULES.md)** — Prosedur wajib urutan deploy Firestore Rules, indeks, dan rollback insiden produksi.
- **[Catatan Upgrade & Kontinuitas Signing (`docs/UPGRADE_NOTES.md`)](docs/UPGRADE_NOTES.md)** — Panduan menjaga kesesuaian sertifikat APK (`apksigner`) untuk *in-place update*.
- **[Panduan Smoke Test Manual (`docs/SMOKE_TEST_MANUAL.md`)](docs/SMOKE_TEST_MANUAL.md)** — Skenario uji manual startup APK R8, cetak PDF/Word, TTD digital, dan verifikasi perangkat.
