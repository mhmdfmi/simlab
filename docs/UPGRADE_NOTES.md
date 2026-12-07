# Catatan Upgrade & Kontinuitas Tanda Tangan APK (SIMLAB TKJ)

Dokumen ini menjelaskan persyaratan teknis agar pembaruan aplikasi SIMLAB TKJ (`com.aistudio.simlabtkj.wzqpfx`) dari satu versi ke versi berikutnya tetap kompatibel tanpa error pemasangan maupun hilangnya data lokal pengguna.

## 1. Aturan Kontinuitas Signing Key

Android mewajibkan setiap pembaruan APK (*in-place upgrade*) ditandatangani dengan **sertifikat penandatanganan (keystore) yang identik** dengan APK yang sudah terpasang di perangkat.

- **Jika signing key tetap sama** dan `versionCode` baru lebih besar dari versi terpasang:
  - Pembaruan berjalan mulus (*update over existing app*).
  - Data lokal aplikasi (preferensi DataStore, PIN lokal, cache offline, sesi login) tetap utuh.
- **Jika signing key berubah (mismatch)**:
  - Android akan **menolak** pemasangan pembaruan (*INSTALL_FAILED_UPDATE_INCOMPATIBLE* / *"Aplikasi tidak terpasang karena paket bertentangan"*).
  - Pengguna **terpaksa melakukan uninstall** aplikasi versi lama terlebih dahulu sebelum memasang versi baru.
  - **Konsekuensi fatal:** proses uninstall menghapus seluruh data lokal aplikasi di perangkat (preferensi tema/bahasa, PIN lokal, cache Firestore offline, dan status sesi perangkat). Data yang sudah tersimpan di cloud Firestore tidak hilang, tetapi pengguna harus login ulang dan mengatur preferensi lokal kembali.

## 2. Penjagaan di Pipeline CI (`ci-release.yml`)

1. Pipeline membaca `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, dan `KEY_PASSWORD` dari GitHub Secrets.
2. SHA-256 sertifikat rilis dicetak pada log CI, ringkasan job (`GITHUB_STEP_SUMMARY`), serta `RELEASE_NOTES.md`.
3. Jika variabel repositori GitHub **`EXPECTED_RELEASE_CERT_SHA256`** diisi, CI akan **menggagalkan build** apabila SHA-256 keystore rilis tidak cocok.
4. CI juga memverifikasi bahwa `versionCode` APK selalu **lebih besar** dari rilis GitHub sebelumnya agar upgrade in-place tidak ditolak oleh Android.

## 3. Cara Membandingkan Sertifikat Dua APK dengan `apksigner`

Sebelum memublikasikan atau memasang APK secara manual, bandingkan fingerprint SHA-256 kedua APK:

```bash
# Periksa sertifikat APK versi lama (misal v3.3)
apksigner verify --print-certs simlab-v3.3-release.apk

# Periksa sertifikat APK versi baru (misal v3.4.1)
apksigner verify --print-certs simlab-v3.4.1-release.apk
```

Pastikan output `Signer #1 certificate SHA-256 digest:` pada kedua APK **identik karakter demi karakter**.

Jika perangkat sudah terlanjur memasang APK dengan sertifikat berbeda atau muncul layar **Integritas Aplikasi Tidak Valid (`Tanda tangan tidak cocok`)**:
1. Catat 12 karakter awal SHA-256 yang tampil di layar diagnostik aplikasi.
2. Pastikan APK resmi diunduh langsung dari halaman GitHub Releases resmi.
3. Jika mengganti dari build lokal/kunci lama ke rilis resmi, lakukan **uninstall** aplikasi lama satu kali, lalu pasang APK rilis resmi yang memiliki SHA-256 sesuai `RELEASE_NOTES.md`.
