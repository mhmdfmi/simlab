# SIMLAB TKJ — Backend Push Notifikasi Gratis di Vercel (Firebase Spark)

Backend serverless ini memungkinkan aplikasi Android SIMLAB mengirim push notification **Firebase Cloud Messaging (FCM HTTP v1)** secara instan walau aplikasi penerima ditutup, **100% gratis** menggunakan paket **Firebase Spark** + **Vercel Hobby** tanpa perlu menyewa Firebase Blaze dan tanpa menjalankan CLI Node.js di HP.

## Cara Deploy dari Browser HP Android (Tanpa Komputer / CLI)

1. **Push project ke GitHub** dari menu **Push to GitHub** di Google AI Studio.
2. Buka **https://vercel.com** di browser HP lalu login menggunakan akun GitHub.
3. Pilih **Add New -> Project** dan import repository SIMLAB Anda.
4. Pada pengaturan **Root Directory**, ubah ke **`vercel-push-backend`**.
5. Buka bagian **Environment Variables** dan tambahkan:
   - **Name**: `FIREBASE_SERVICE_ACCOUNT_JSON`
   - **Value**: Seluruh isi file JSON Private Key dari **Firebase Console -> Project Settings -> Service accounts -> Generate new private key**.
6. Tekan **Deploy** dan salin domain hasil deploy (contoh: `https://simlab-push.vercel.app`).
7. Buka aplikasi **SIMLAB TKJ** di Android sebagai akun **Creator Web** -> **Pengaturan -> Pengaturan Sistem -> Server Push Notifikasi (Vercel Gratis)**, tempel URL tersebut, lalu tekan **Simpan URL** dan **Uji Koneksi**.
