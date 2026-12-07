# Aturan Rollout Firestore Rules & Kompatibilitas Versi (SIMLAB TKJ)

Dokumen ini menjelaskan urutan rilis yang **wajib** dipatuhi saat memperbarui `firestore.rules` dan klien Android SIMLAB TKJ agar pengguna versi lama tidak mengalami *PERMISSION_DENIED*, layar macet, atau gagal sinkronisasi.

## 1. Urutan Rollout Wajib (Non-Negotiable)

Setiap perubahan `firestore.rules` yang bersifat *breaking* terhadap versi aplikasi sebelumnya **HARUS** mengikuti urutan berikut:

1. **Rilis APK Versi Baru Terlebih Dahulu**
   - Bangun dan publikasikan APK rilis baru (`versionCode` dinaikkan secara ketat) melalui workflow CI (`.github/workflows/ci-release.yml`).
   - Pastikan klien baru sudah lulus smoke test emulator rilis di CI.
2. **Tunggu Adopsi Klien & Naikkan `system_config/client_policy`**
   - Melalui menu **Pengaturan Sistem → Kebijakan Versi Minimum Aplikasi** (khusus Permanent Creator Web), atur `minSupportedVersionCode` sesuai versi minimum yang masih kompatibel dengan aturan Firestore target.
   - Klien lama yang mendukung `client_policy` (mulai `v3.4.1`, `versionCode = 16`) akan menampilkan layar **Perbarui aplikasi** sebelum pengguna masuk ke layar yang ditolak server.
   - Pantau hingga seluruh perangkat aktif pengguna sudah memperbarui ke `versionCode >= minSupportedVersionCode`.
3. **Baru Terapkan (`Deploy`) Firestore Rules Baru**
   - Setelah mayoritas/seluruh pengguna berada di versi yang kompatibel, jalankan `firebase deploy --only firestore:rules` (atau melalui mekanisme deploy rules proyek).
   - Verifikasi dengan emulator suite (`node --test firestore.test.js` dan `SimlabRulesAndIntegrityRuleTest`).

## 2. Daftar Perubahan Rules `v3.4` yang Memutus Kompatibilitas `v3.3`

Jika `firestore.rules` versi `v3.4` di-deploy ke production sementara perangkat masih menjalankan `v3.3` (`versionCode = 14`), skenario berikut akan ditolak server:

1. **`system_config/general_info` mewajibkan autentikasi (`isNotBanned()`)**
   - Pada `v3.3`, `AuthScreen` (sebelum login) memanggil listener `observeGeneralInfo()`, yang ditolak dengan `PERMISSION_DENIED` ketika belum login.
   - Mulai `v3.4.1`, `AuthScreen` hanya membaca cache lokal (`getCachedGeneralInfo`) dan dokumen publik `system_config/branding`.
2. **Pembatasan `list` pada koleksi `users`**
   - Hanya Creator Web Permanen yang boleh melakukan query `users` secara kolektif; pengguna biasa hanya boleh membaca dokumen profil miliknya sendiri (`/users/{uid}`).
3. **Validator skema ketat & konsistensi stok di server**
   - Penulisan `assets` wajib menjaga `goodCount + minorDamageCount + heavyDamageCount + lostCount == totalStock`.
   - `equipment_loans`, `lab_bookings`, `damage_reports`, `documents`, dan `chunks` memiliki validator tipe, batas panjang string, serta batasan ruang lab (`hasLabScope`).
   - Penulisan `lab_notifications` mewajibkan `actorRole` dan `targetKeys` sesuai peran & ruang lab aktor.
4. **Kunci Mode Pemeliharaan di Server (`readOnlyForNonCreator`)**
   - Non-Creator ditolak langsung di server saat mode pemeliharaan baca-saja aktif.

## 3. Catatan Khusus `system_config/client_policy`

- Dokumen `system_config/client_policy` dibuka untuk `get` publik (sebelum login) **hanya untuk dokumen tersebut** agar layar **Perbarui aplikasi** dapat bekerja sebelum autentikasi.
- Dokumen `system_config/general_info` dan dokumen `system_config/*` lainnya (selain `branding` dan `client_policy`) **tetap wajib autentikasi (`isNotBanned()`)**.
- Penulisan `client_policy` hanya diizinkan oleh **Permanent Creator Web** dengan validasi:
  - `minSupportedVersionCode` (`int >= 1`)
  - `latestVersionCode` (`int >= minSupportedVersionCode`)
  - `message` (`string <= 300`)
  - `updateUrl` (`string` berawalan `https://`)

## 4. Prosedur Rollback / Revert Rules Jika Terjadi Insiden Produksi

Jika deployment `firestore.rules` memicu kegagalan autentikasi/operasional di produksi:

1. Ambil commit terakhir `firestore.rules` yang stabil dari Git:
   ```bash
   git checkout <commit_sha_rules_stabil> -- firestore.rules
   ```
2. Uji cepat di emulator lokal sebelum deploy ulang:
   ```bash
   firebase emulators:exec --project demo-no-project --only auth,firestore "node --test firestore.test.js"
   ```
3. Deploy ulang rules stabil ke Firebase project produksi:
   ```bash
   firebase deploy --only firestore:rules
   ```
4. Periksa kembali login dan sinkronisasi profil dari aplikasi produksi, lalu naikkan `minSupportedVersionCode` di `system_config/client_policy` jika diperlukan sebelum mencoba rollout rules ulang.
