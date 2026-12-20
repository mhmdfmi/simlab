# SIMLAB TKJ — Backend Push Notifikasi Gratis di Vercel (Firebase Spark)

Backend serverless ini memungkinkan aplikasi Android SIMLAB mengirim push notification **Firebase Cloud Messaging (FCM HTTP v1)** secara instan walau aplikasi penerima ditutup (**0 biaya Firebase Blaze**, **tanpa** perintah `node script.ts` / server selalu hidup).

> **Penting:** Di Vercel **jangan mengisi Build Command / Start Command dengan `node script.ts`**. Vercel secara otomatis mendeteksi semua file di folder `api/*.js` sebagai Serverless Functions dan menjalankannya saat ada request HTTPS.

## Cara Deploy & Verifikasi dari Browser HP Android (Tanpa PC)

1. **Push project ke GitHub** dari menu **Push to GitHub** di Google AI Studio.
2. Buka **https://vercel.com** di browser HP lalu login dengan GitHub.
3. Pilih **Add New -> Project** dan import repository SIMLAB Anda.
4. **Wajib:** Pada bagian **Root Directory**, klik **Edit** lalu ubah menjadi **`vercel-push-backend`** (biarkan Framework Preset = `Other`, Build Command & Output Directory kosong/default).
5. Buka bagian **Environment Variables** dan tambahkan:
   - **Name**: `FIREBASE_SERVICE_ACCOUNT_JSON`
   - **Value**: Seluruh isi file JSON Private Key dari **Firebase Console -> Project Settings -> Service accounts -> Generate new private key** *(pastikan milik project Firebase yang sama dengan aplikasi Android: `gen-lang-client-0379675393`)*.
   *(Alternatif jika sulit menempel JSON utuh di HP: boleh pecah menjadi 3 variabel `FIREBASE_PROJECT_ID`, `FIREBASE_CLIENT_EMAIL`, dan `FIREBASE_PRIVATE_KEY`.)*
6. Klik **Deploy**. Setelah selesai, buka URL hasil deploy (`https://nama-project.vercel.app`) di browser HP:
   - Jika konfigurasi benar, halaman utama langsung menampilkan status **SIAP MENGIRIM FCM** (bukan `404`).
7. Buka aplikasi **SIMLAB TKJ** di Android dengan akun **Creator Web** -> **Pengaturan -> Pengaturan Sistem -> Server Push Notifikasi (Vercel Gratis)**:
   - Tempel URL domain utama Vercel (contoh: `https://simlab-push.vercel.app`).
   - Klik **Simpan URL**, lalu klik **Uji Koneksi**, lalu klik **Uji Push FCM ke HP Ini** untuk memastikan pesan FCM benar-benar membangunkan aplikasi.

> **Catatan Pengujian:** Demi mencegah spam ke diri sendiri, aktivitas biasa dari Akun A tidak mengirim notifikasi balik ke Akun A. Untuk menguji notifikasi operasional antar pengguna, gunakan 2 akun berbeda (atau gunakan tombol **Uji Push FCM ke HP Ini** di Pengaturan Sistem).

## Otomatisasi Deploy / Redeploy via GitHub Actions

Workflow `.github/workflows/deploy-vercel-push.yml` otomatis mengetes, menyinkronkan `FIREBASE_SERVICE_ACCOUNT_JSON`, mendeploy ke Vercel, dan memverifikasi `/api/health` saat ada perubahan di `vercel-push-backend/` atau saat dijalankan manual lewat **Actions → Deploy Vercel Push Backend (SIMLAB) → Run workflow**.

Secret GitHub Repository (`Settings → Secrets and variables → Actions`) yang digunakan:
- `VERCEL_TOKEN` *(wajib)* — dibuat dari **Vercel → Account Settings → Tokens**
- `VERCEL_PROJECT_ID` *(wajib)* — ID proyek Vercel
- `VERCEL_USER_ID` (atau `VERCEL_ORG_ID`) *(wajib)* — User/Team ID pemilik proyek di Vercel
- `FIREBASE_SERVICE_ACCOUNT_JSON` *(wajib)* — JSON Service Account Firebase Admin SDK
- `API_KEY_KALENDER_INDONESIA` *(direkomendasikan)* — Kunci API primary dari **apiindonesia.id** (`GET https://use.apiindonesia.id/api/v1/libur?tahun=YYYY`). Jika kosong, timeout, atau kuota habis, server otomatis beralih ke fallback gratis **GlianaAI** (`https://api.glianalabs.com/v1/tools/hari-libur?year=YYYY`).
- `VERCEL_BACKEND_URL` *(direkomendasikan)* — URL produksi `https://...vercel.app` untuk verifikasi `/api/health` dan fallback default build Android

## Sinkronisasi Kalender Hari Libur Indonesia (`/api/holidays`)

Endpoint serverless gratis untuk mengisi koleksi Firestore `holidays_cache/{YEAR}` (**1 dokumen per tahun**, TTL **7 hari**, *Cache-First*, dan perlindungan *Stale-If-Error*). Fokus sinkronisasi dikunci hanya untuk **tahun berjalan dan tahun depan** (tahun lalu mengembalikan HTTP `403`).

Contoh pemakaian:
- **Tahunan (1 Read Firestore):** `GET https://nama-project.vercel.app/api/holidays?year=2026`
- **Bulanan (tetap 1 Read Firestore):** `GET https://nama-project.vercel.app/api/holidays?year=2026&month=5`
- **Cek cepat tanggal merah / cuti bersama:** `GET https://nama-project.vercel.app/api/holidays?date=2026-12-25`
- **Paksa segarkan dari API (khusus Creator Web terautentikasi):** `POST https://nama-project.vercel.app/api/holidays` dengan header `Authorization: Bearer <FIREBASE_ID_TOKEN>` dan body `{"year": 2026, "refresh": true}`.

Contoh impor langsung di sisi server (`lib/holiday-service.js`):
```js
const { ensureAdminInitialized } = require("./lib/firebase-admin");
const { getMonthlyHolidays, checkDateHolidayStatus } = require("./lib/holiday-service");

const { db } = ensureAdminInitialized();
const mei = await getMonthlyHolidays({ db, year: 2026, month: 5 });
const natal = await checkDateHolidayStatus({ db, dateIso: "2026-12-25" });
```

