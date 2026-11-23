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
- `VERCEL_BACKEND_URL` *(direkomendasikan)* — URL produksi `https://...vercel.app` untuk verifikasi `/api/health` dan fallback default build Android
