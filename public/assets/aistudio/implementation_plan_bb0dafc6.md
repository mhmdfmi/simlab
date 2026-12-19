# Perbaikan CI & Pembaruan Paket Backend Usang (SIMLAB v3.6.3)

Rencana ini memperbaiki kegagalan satu-satunya pada pipeline CI (**Run Firestore Rules & Emulator Integration Tests**) akibat assertion tombol ekspor lama yang belum mengikuti Speed Dial baru, sekaligus memperbarui runtime serta dependensi backend/CI yang sudah usang atau mendekati akhir masa dukungan tanpa mengubah kode produksi Android maupun menaikkan versi aplikasi.

## User Review & Critical Decisions

> [!IMPORTANT]
> Seluruh pilihan utama dari klarifikasi sebelumnya telah dikunci dan menjadi acuan eksekusi:
> - **Cakupan Pembaruan**: Perbaiki tes CI yang gagal serta perbarui paket/runtime usang di sisi backend dan CI saja (dependensi Android tidak diubah).
> - **Paket Cloud Functions**: Tingkatkan runtime dari **Node.js 20 (EOL)** ke **Node.js 24**, **`firebase-admin`** ke **14.7.0**, dan **`firebase-functions`** ke **7.4.0**.
> - **Runtime Emulator & CLI**: Pertahankan **JDK 21** di runner CI, kunci **`firebase-tools` di versi 15.40.0** (rilis 15.x terbaru yang mendukung JDK 21), serta tambahkan **cache emulator Firestore**.

> [!NOTE]
> Peringatan `npm warn deprecated` pada **`node-domexception`**, **`json-ptr`**, **`uuid@9`**, dan **`glob@10`** berasal dari sub-dependensi transitif milik Google/Firebase (`fetch-blob` dan `firebase-tools@15`), bukan dependensi langsung proyek. Rencana ini menghindari `overrides` paksa pada paket transitif tersebut agar tidak memicu bug runtime yang sulit dilacak; `firebase-admin` tetap dinaikkan ke rilis terbaru stabil agar membawa perbaikan keamanan dan kompatibilitas resmi.

## 1. Overview & Core Concept

- **What It Does**:
  1. Menyelaraskan pengujian integrasi antarmuka **Pengajuan (Procurement)** agar memvalidasi **Speed Dial ekspor Excel** (ikon pemicu, ekspansi opsi ke atas, label antrean filter & ringkasan, lalu penutupan kembali), menggantikan pengecekan tombol inline lama yang memang sudah dipindahkan.
  2. Memperbarui runtime dan SDK pada layanan fungsi awan serta backend push relay Vercel ke jalur stabil terbaru yang aman (**Node.js 24**, **`firebase-admin` 14.7.0**, **`firebase-functions` 7.4.0**).
  3. Memperkuat kestabilan dan kecepatan workflow CI dengan mengunci versi CLI emulator yang kompatibel dengan **JDK 21**, menambahkan caching direktori emulator Firestore, dan menyelaraskan versi User-Agent CI.
- **Target Audience / Persona**: Pengelola repositori dan maintainer SIMLAB yang menjalankan pipeline CI/CD GitHub Actions untuk rilis APK/AAB bertanda tangan dan backend Vercel.
- **Key Value**: Pipeline CI kembali hijau 100%, waktu eksekusi emulator menjadi lebih cepat berkat cache, layanan backend bebas dari runtime EOL (**Node.js 20**), dan terlindung dari kegagalan mendadak saat `firebase-tools@16` (wajib Java 25) dipasang otomatis di masa depan.

## 2. User Experience & Visual Design

- **Key User Flows**: Perubahan ini berfokus pada pengujian otomatis, keamanan dependensi backend, dan infrastruktur CI — **tidak ada perubahan tata letak, warna, tipografi, maupun perilaku UI** pada aplikasi Android v3.6.3.
- **Interactive Verification Flow (Test Coverage)**:
  - Saat tab **Antrean Creator** dibuka otomatis dengan pengajuan berstatus *Approved*, pengujian akan memastikan tombol utama **Speed Dial ekspor Excel** tampil, kemudian mengetuknya untuk memastikan opsi **Ekspor Antrian Filter (.xlsx)** dan **Ekspor Ringkasan Daftar (.xlsx)** muncul ke atas dengan benar, lalu menutupnya kembali agar elemen daftar tetap dapat digulir dan diperiksa.
- **Visual Identity & Theme**: Tidak berubah (mengikuti tema Material 3 SIMLAB yang ada).
- **Interactive Feedback & Motion**: Tidak berubah.

## 3. Key Product Decisions & Trade-Offs

- **Decision 1: Perbarui Assertion Tes UI Pengajuan (Bukan Mengembalikan Tombol Lama)**
  - *Chosen Approach*: Memperbarui pengujian render agar memverifikasi Speed Dial ekspor Excel (termasuk interaksi buka/tutup dan keberadaan opsi ekspor) alih-alih tombol inline lama.
  - *Why*: Memindahkan ekspor Excel ke Speed Dial adalah perubahan desain yang memang diminta pengguna; tes harus mencerminkan perilaku produk terbaru dan bahkan meningkatkan cakupan uji interaktif.
  - *Alternatives Considered*: Menghapus assertion ekspor seluruhnya (ditolak karena mengurangi jaminan kualitas).

- **Decision 2: Upgrade Backend ke Node 24 & SDK Terbaru Tanpa Mengubah Logika Bisnis**
  - *Chosen Approach*: Menaikkan `engines.node` ke `24` dan `firebase-admin` ke `^14.7.0` serta `firebase-functions` ke `^7.4.0` pada modul Cloud Functions (karena implementasinya sudah memakai arsitektur 2nd-gen modular), dan menaikkan `firebase-admin` pada backend Vercel dari `^14.5.1` ke `^14.7.0`.
  - *Why*: Node 20 sudah melewati EOL (akhir masa dukungan keamanan), dan `firebase-admin` 14.7.0 adalah rilis stabil terbaru yang menyertakan dukungan penanganan error rate-limit terbaru (`auth/too-many-requests`) dengan `0 vulnerabilities`.
  - *Alternatives Considered*: Membiarkan Node 20 (ditolak karena risiko keamanan dan penghentian dukungan cloud) atau menghapus modul Cloud Functions (ditolak sesuai preferensi pengguna).

- **Decision 3: Kunci `firebase-tools@15.40.0` + JDK 21 + Cache Emulator**
  - *Chosen Approach*: Mengunci versi CLI emulator ke `15.40.0` (rilis stabil 15.x terbaru) agar tetap selaras penuh dengan JDK 21 LTS yang dipakai Gradle/AGP/Robolectric, sekaligus menambahkan cache untuk direktori unduhan emulator Firestore di GitHub Actions (`actions/cache@v6` ter-pin commit SHA).
  - *Why*: Menghindari konflik dua versi JDK di satu runner CI, mencegah break saat `firebase-tools@16` menuntut Java 25, dan memangkas waktu unduh JAR emulator Firestore di setiap run CI.
  - *Alternatives Considered*:
    - **Upgrade ke JDK 24**: Tidak menyelesaikan peringatan `firebase-tools@16` (tetap mewajibkan **Java 25+**), berstatus non-LTS, dan berisiko memunculkan warning akses *restricted method* / gesekan classloader pada **Robolectric 4.16.1**.
    - **Memasang JDK 25 tambahan khusus emulator**: Menambah durasi CI dan kompleksitas pengelolaan dua `JAVA_HOME`, sementara Gradle 9.3.1, Kotlin 2.2.10, dan Robolectric 4.16.1 belum sepenuhnya dioptimalkan untuk JDK 25.

| Komponen | JDK 21 (LTS — Rekomendasi) | JDK 24 (Non-LTS) | JDK 25 (LTS) |
| :--- | :--- | :--- | :--- |
| **Gradle 9.3.1** | Stabil penuh | Didukung (batas atas 9.3) | Didukung penuh mulai 9.4+ |
| **AGP 9.1.1** | Stabil penuh | Kompatibel | Memerlukan verifikasi toolchain |
| **Kotlin 2.2.10** | Stabil penuh | Didukung | Fallback warning ke target JVM 24 |
| **Robolectric 4.16.1** | Stabil penuh | Risiko warning *restricted method* / sandbox | Risiko error classloader/bytecode |
| **`firebase-tools@15.40.0`** | Kompatibel penuh | Kompatibel dengan warning `< 25` | Kompatibel |
| **`firebase-tools@16+`** | Ditolak (`< 25`) | **Tetap ditolak (`< 25`)** | Wajib minimal JDK 25 |
| **Output APK (`Java 11`)** | Tidak berubah | Tidak berubah | Tidak berubah |

- **Decision 4: Tidak Memaksa `overrides` Berisiko pada Sub-Dependensi Transitif Google**
  - *Chosen Approach*: Hanya memperbarui dependensi langsung (`firebase-admin`, `firebase-functions`, `firebase-tools`) serta mempertahankan override `jwks-rsa` yang sudah ada; peringatan transitif `node-domexception` / `json-ptr` / `uuid@9` / `glob@10` dicatat sebagai *harmless upstream warnings*.
  - *Why*: Memaksa versi mayor baru (mis. `glob@11+` atau `uuid@11+`) ke dalam internal CLI `firebase-tools` yang tidak diuji oleh pembuatnya berisiko mematahkan startup emulator atau skrip instalasi.
  - *Alternatives Considered*: Menambahkan npm overrides untuk seluruh sub-paket (ditolak karena berisiko merusak kompatibilitas CommonJS/ESM upstream).

- **Decision 5: Versi Aplikasi Android Tetap di v3.6.3 (`versionCode = 24`)**
  - *Chosen Approach*: Tidak mengubah `versionCode`/`versionName` maupun daftar pustaka Gradle Android pada putaran ini.
  - *Why*: Fokus perbaikan adalah stabilitas CI dan kesehatan dependensi backend/CI sesuai permintaan pengguna; rilis APK baru tidak dibutuhkan hanya untuk perbaikan tes dan backend.

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

```text
┌──────────────────────────────────────────────────────────────────────┐
│                   GitHub Actions CI (JDK 21 + Node 24)               │
├──────────────────────────────────────────────────────────────────────┤
│                                                                      │
│  ┌─────────────────────────┐    ┌─────────────────────────────────┐  │
│  │ Backend & Non-Emulator  │    │ Emulator & Rules Integration    │  │
│  │                         │    │                                 │  │
│  │ • Vercel Push Backend   │    │ • Cache Emulator JAR (v6)       │  │
│  │   firebase-admin 14.7.0 │    │ • firebase-tools@15.40.0        │  │
│  │ • Cloud Functions       │    │ • @firebase/rules-unit-testing  │  │
│  │   Node 24 + admin 14.7  │    │ • 28 Firestore Rules Tests      │  │
│  │   functions 7.4.0       │    │ • 18 Rules & Integrity Tests    │  │
│  │ • 43 Node Unit Tests    │    │ • 38 Compose Render Tests       │  │
│  └────────────┬────────────┘    │   └─ Fixed Procurement SpeedDial│  │
│               │                 └────────────────┬────────────────┘  │
│               ▼                                  ▼                   │
│       [0 Vulnerabilities]              [All Tests Passing]           │
│                                                                      │
└──────────────────────────────────────────────────────────────────────┘
```

- **Diagnosis Root Cause**:
  - Dari 43 tes unit Node backend → **43 lulus**.
  - Dari 28 tes Firestore Rules (`firestore.test.js`) → **28 lulus**.
  - Dari 18 tes integrasi aturan Android (`SimlabRulesAndIntegrityRuleTest`) → **18 lulus**.
  - Dari 38 tes render UI Compose (`ScreensComposeRenderTest`) → **37 lulus, 1 skipped, 1 gagal** pada pengecekan tag lama `btn_export_procurement_xlsx` (sekarang menjadi `fab_export_procurement_speed_dial` dengan opsi `speed_dial_export_creator_filtered` & `speed_dial_export_creator_summary`).
- **Interactive Component & State Mapping (Perbaikan Tes)**:
  - Saat profil beralih ke Creator Web dengan data pengajuan berstatus *Approved*: verifikasi tab default **Antrean Creator** aktif → verifikasi tombol pemicu **Speed Dial ekspor Excel** tampil → ketuk tombol pemicu → verifikasi kedua opsi ekspor tampil ke atas → ketuk lagi untuk menutup → gulir daftar dan verifikasi item pengajuan serta tombol quick screen tetap tampil.
- **Verification & Rollout Plan**:
  1. Memvalidasi seluruh sintaks JavaScript backend & Cloud Functions (`node -c`) dan menjalankan penuh seluruh suite tes Node (`npm test`).
  2. Menjalankan tes render Compose yang sebelumnya gagal secara lokal dengan Robolectric untuk memastikan assertion Speed Dial lulus bersih.
  3. Memastikan integritas konfigurasi YAML workflow CI, versi aksi `actions/cache@v6` ter-pin commit SHA asli, dan kecocokan lockfile npm setelah pembaruan `firebase-admin` 14.7.0 serta `firebase-functions` 7.4.0.
  4. Mengingatkan pengguna bahwa **jika** Cloud Functions atau Vercel backend digunakan di produksi, layanan tersebut perlu di-redeploy setelah perubahan disetujui dan di-push ke GitHub.
