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

---

## 5. Urutan Wajib Rollout `v3.4.3` (`versionCode = 18` — Staf CRUD & `procurement_requests`)

Berbeda dari perubahan breaking pada `v3.4`, pembaruan **`v3.4.3`** bersifat memperluas hak operasional Staf Lab di 9 modul serta menambahkan koleksi baru `procurement_requests` beserta 3 indeks kompositnya (`firestore.indexes.json`). Agar APK `v3.4.3` tidak mengalami `PERMISSION_DENIED` atau error indeks pada query berbatas waktu:

1. **Deploy `firestore.rules` dan `firestore.indexes.json` Terlebih Dahulu:**
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes
   ```
   - Pastikan seluruh 3 indeks komposit pada `procurement_requests` (`labId+createdAt`, `status+updatedAt`, `createdBy+createdAt`) telah berstatus **`READY`** di Firebase Console sebelum distribusi APK.
   - **Jangan** men-deploy `firestore.rules.next`; file tersebut disiapkan khusus sebagai draft pembaruan rules berikutnya dan harus tetap tersinkron dengan `firestore.rules` tanpa di-deploy langsung.
2. **Publikasikan APK `v3.4.3` (`versionCode = 18`) Melalui CI Rilis:**
   - Pastikan seluruh suite Gradle unit/Robolectric test, `firestore.test.js`, dan smoke test emulator rilis lulus.
3. **Catatan Rollback `v3.4.3`:**
   - Karena rules koleksi lama hanya melonggarkan izin Staf pada lab scope-nya dan menambah koleksi terpisah `procurement_requests`, deployment rules ini tetap kompatibel mundur dengan klien `v3.4.1` dan `v3.4.2`. Jika terjadi insiden pada `procurement_requests`, kembalikan `firestore.rules` ke tag rilis sebelumnya sesuai langkah Section 4.

---

## 6. Pemecahan masalah: `PERMISSION_DENIED` pada `ProcurementRepo_*`

- **Gejala:**
  - Aplikasi (atau layar **Pengajuan Alat & Bahan** pada v3.4.4+) melaporkan penolakan akses dari server pada salah satu tag listener `ProcurementRepo_*` (`ProcurementRepo`, `ProcurementRepo_AwaitingScreen`, `ProcurementRepo_Screened`, `ProcurementRepo_CreatorRecent`, `ProcurementRepo_ByOwner`, atau `ProcurementRepo_CreatorLab`) dengan pesan `PERMISSION_DENIED: Missing or insufficient permissions.`
  - Pada v3.4.3 (build 18), error ini ikut menandai status global `CloudSyncMonitor` sebagai `SERVER_ERROR`. Mulai **v3.4.4 (`versionCode = 19`)**, error diisolasi sebagai kartu peringatan pada layar **Pengajuan** agar status sinkronisasi modul lain tetap akurat, namun data Pengajuan tetap tidak bisa dibaca sampai sisi server diperbarui.
- **Penyebab Paling Mungkin:**
  - `firestore.rules` dan/atau `firestore.indexes.json` versi `v3.4.3` belum dipublikasikan ke proyek Firebase produksi yang digunakan APK (`ci-release.yml` dan `deploy-vercel-push.yml` tidak men-deploy rules/indexes Firestore secara otomatis).
- **Cara Memeriksa di Firebase Console:**
  1. Buka **Firebase Console → Firestore Database → tab Rules** pada database proyek (`ai-studio-android-simlabtk-13ff2da3-0298-4a32-999a-c12ddfa9c3a1`), cari blok `match /procurement_requests/{reqId}`, lalu periksa tanggal **Published** untuk memastikan versi `v3.4.3` sudah aktif.
  2. Buka tab **Indexes** dan pastikan ketiga indeks komposit untuk koleksi `procurement_requests` (`labId` + `createdAt`, `status` + `updatedAt`, dan `createdBy` + `createdAt`) sudah ada dan seluruhnya berstatus **`Enabled`** (`READY`).
- **Perintah Deploy Rules & Indexes:**
  ```bash
  firebase deploy --only firestore:rules,firestore:indexes
  ```

---

## 7. Urutan Wajib Rollout `v3.5.0` (`versionCode = 20` — Cetak Laporan Resmi & `report_signatures`)

Pembaruan **`v3.5.0`** menambahkan fitur cetak laporan resmi PDF & Word (`.docx`), identitas penandatangan laporan, serta koleksi terisolasi **`report_signatures/{uid}`** untuk tanda tangan digital *opt-in* per operator.

1. **Sifat Perubahan Rules (`Additive` / Tidak Memutus Klien Lama):**
   - `firestore.rules` hanya **menambahkan** blok `match /report_signatures/{uid}` beserta validator `isValidReportSignature(d, uid)`, termasuk izin opsional bagi **Permanent Creator Web** untuk mengunggah/mengelola `report_signatures/{uid}` milik operator penandatangan.
   - Tidak ada perubahan aturan pada `procurement_requests`, `labs`, `system_config`, maupun koleksi operasional lainnya sehingga tetap 100% kompatibel mundur dengan APK `v3.4.x`.
   - Tidak ada indeks komposit baru yang ditambahkan (`list` pada `report_signatures` dinonaktifkan dengan `allow list: if false`).
2. **Deploy Rules Tetap Manual & Dilakukan Sebelum Rilis APK:**
   - Karena workflow CI tidak men-deploy rules secara otomatis, jalankan uji emulator terlebih dahulu lalu deploy `firestore.rules` secara manual **sebelum** mendistribusikan APK `v3.5.0` (`versionCode = 20`):
     ```bash
     firebase emulators:exec --project demo-no-project --only auth,firestore "node --test firestore.test.js"
     firebase deploy --only firestore:rules
     ```
   - Tetap **jangan** men-deploy `firestore.rules.next`.
3. **Publikasikan APK `v3.5.0` (`versionCode = 20`) Melalui CI Rilis:**
   - Apabila deploy `firestore.rules` tertunda setelah pengguna memasang APK `v3.5.0`, fitur cetak PDF/Word tetap berjalan menggunakan mode **Manual** / **Mati**, sedangkan fitur **Tanda Tangan Saya** di Profil maupun manajemen TTD digital operator (`report_signatures`) akan menerima penolakan server sampai rules terbaru dipublikasikan.

---

## 8. Urutan Wajib Rollout `v3.6.0` (`versionCode = 21` — Verifikasi Dokumen, Retensi Hybrid & Analitik Scope)

Pembaruan **`v3.6.0`** menambahkan verifikasi dokumen cetak resmi (`report_verifications/{code}`), pembersihan retensi otomatis hybrid (*notifikasi terbaca > 24 jam*, *arsip log > 30 hari* ke `audit_logs_archive`, *hapus log > 90 hari*), serta perluasan akses Analitik berbasis scope untuk seluruh peran aktif.

1. **Perubahan Rules & Backend (`Additive` / Aman Bagi Versi Sebelumnya):**
   - `firestore.rules` menambahkan `match /report_verifications/{code}` (create oleh operator aktif, get/list oleh pengguna terautentikasi dengan batas query), aturan `audit_logs_archive/{logId}` (`read` sesuai scope admin/Creator), serta validasi stempel waktu `firstReadAtMs` / `readBy` pada `lab_notifications/{notifId}`.
   - `vercel-push-backend` menjalankan tahap retensi melalui cron harian `GET /api/access-requests` (`0 17 * * *` UTC) yang dilindungi secret **`CRON_SECRET`**.
2. **Deploy Rules & Backend Sebelum Distribusi APK:**
   ```bash
   firebase emulators:exec --project demo-no-project --only auth,firestore "node --test firestore.test.js"
   firebase deploy --only firestore:rules
   ```
   - Pastikan workflow **`Deploy Vercel Push Backend (SIMLAB)`** sudah berjalan sukses dan secret `CRON_SECRET` telah diset di GitHub Secrets / Vercel Environment Variables.
   - Tetap **jangan** men-deploy `firestore.rules.next`.
3. **Publikasikan APK `v3.6.0` (`versionCode = 21`) Melalui CI Rilis:**
   - Pastikan `versionCode = 21` lebih besar dari `v3.5.0` (`versionCode = 20`) dan sertifikat penandatanganan konsisten dengan `EXPECTED_RELEASE_CERT_SHA256`.

---

## 9. Urutan Wajib Rollout `v3.6.4` (`versionCode = 25` — Sinkronisasi Kalender Indonesia & Muhammadiyah)

Pembaruan **`v3.6.4`** menambahkan filter/sortir per lab pada layar Peminjaman Lab serta sinkronisasi kalender Indonesia & Muhammadiyah dengan override manual 3 mode per tanggal yang disimpan pada dokumen `system_config/operational_policy`.

1. **Sifat Perubahan Rules (`Additive` / Kompatibel Mundur):**
   - `firestore.rules` hanya menambahkan validasi opsional untuk field `calendarSyncConfig` (map, ukuran maks `10`) dan `specialDayOverrides` (list, ukuran maks `120`) pada blok `operational_policy`.
   - Hak tulis `operational_policy` **tetap eksklusif untuk Permanent Creator Web** (`isPermanentCreatorEmail()`). Tidak ada perubahan akses Pengaturan Sistem untuk peran lain dan tidak ada indeks komposit baru.
2. **Deploy Rules Sebelum Distribusi APK `v3.6.4`:**
   ```bash
   firebase emulators:exec --project demo-no-project --only auth,firestore "node --test firestore.test.js"
   firebase deploy --only firestore:rules
   ```
   - Apabila deploy rules tertunda, fitur sinkronisasi kalender *offline-first* tetap aktif menggunakan katalog bawaan di perangkat, namun penyimpanan perubahan `calendarSyncConfig` / `specialDayOverrides` dari aplikasi akan ditolak server hingga rules terbaru aktif.
3. **Publikasikan APK `v3.6.4` (`versionCode = 25`) Melalui CI Rilis:**
   - Pastikan `versionCode = 25` lebih besar dari `v3.6.3` (`versionCode = 24`) dan sertifikat penandatanganan cocok dengan `EXPECTED_RELEASE_CERT_SHA256`.

## 10. Urutan Wajib Rollout `v3.6.5` (`versionCode = 26` — Viewer & Editor Dokumen Universal)

Pembaruan **`v3.6.5`** menghadirkan Viewer & Editor Dokumen Universal (mesin rumus Excel menengah, edit blok DOCX, edit teks, anotasi PDF, zoom cubit 2 jari, tombol Buka File dari Perangkat berbasis SAF, dan intent-filter `ACTION_VIEW` untuk menu "Buka dengan SIMLAB").

1. **Aturan & Indeks Firestore:**
   - Tidak ada perubahan `firestore.rules` maupun indeks komposit baru dibandingkan `v3.6.4`. Pastikan `firestore.rules` `v3.6.4` tetap aktif di produksi dan 20 indeks komposit tetap `Enabled`.
2. **Publikasikan APK `v3.6.5` (`versionCode = 26`) Melalui CI Rilis:**
   - Pastikan `versionCode = 26` lebih besar dari `v3.6.4` (`versionCode = 25`) dan sertifikat penandatanganan cocok dengan `EXPECTED_RELEASE_CERT_SHA256`.
   - Tidak ada izin penyimpanan baru yang diminta (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*` tetap tidak digunakan).

## 11. Urutan Wajib Rollout `v3.6.6` (`versionCode = 27` — Sinkronisasi API Hari Libur & Kunci Tahun Lalu)

Pembaruan **`v3.6.6`** menambahkan sinkronisasi API hari libur nasional Indonesia (`vercel-push-backend` endpoint `/api/holidays` dengan API Indonesia + fallback GlianaAI, *Cache-First* 7 hari pada `holidays_cache/{YEAR}`, *Stale-If-Error*) dan penguncian seluruh kalender agar hanya mengakses tahun berjalan & tahun depan.

1. **Deploy `firestore.rules` Terlebih Dahulu:**
   - Terdapat aturan baru untuk koleksi **`holidays_cache/{yearId}`** (baca khusus pengguna aktif terverifikasi untuk ID 4 digit; seluruh operasi tulis/hapus klien ditolak — hanya server Admin SDK).
   ```bash
   firebase deploy --only firestore:rules
   ```
2. **Konfigurasi Environment Server (`vercel-push-backend`):**
   - Tambahkan secret **`API_KEY_KALENDER_INDONESIA`** pada **Vercel → Project Settings → Environment Variables** (jangan pernah menaruhnya di APK Android), lalu redeploy `vercel-push-backend`.
   - Bila kunci belum diisi atau kuota habis, server otomatis beralih ke fallback gratis **GlianaAI** (`api.glianalabs.com`).
3. **Publikasikan APK `v3.6.6` (`versionCode = 27`) Melalui CI Rilis:**
   - Pastikan `versionCode = 27` lebih besar dari `v3.6.5` (`versionCode = 26`) dan sertifikat penandatanganan cocok dengan `EXPECTED_RELEASE_CERT_SHA256`.

## 12. Urutan Wajib Rollout `v3.6.7` (`versionCode = 29` — Document Viewer WPS Office & Spreadsheets)

Pembaruan **`v3.6.7`** merombak Document Viewer & Editor ke tampilan WPS Office (PDF/DOCX) dan Spreadsheets (Excel/CSV), menambahkan `Apache POI` (`poi-ooxml:5.4.1`) dan `PdfBox-Android` (`2.0.27.0`), serta meningkatkan mesin gestur (`ZoomableDocumentContainer`).

1. **Verifikasi Backend & Rules (`v3.6.6` tetap berlaku):**
   - Tidak ada perubahan `firestore.rules` maupun endpoint server dibandingkan `v3.6.6`. Pastikan rules `holidays_cache` dan env `API_KEY_KALENDER_INDONESIA` dari `v3.6.6` tetap aktif.
2. **Publikasikan APK `v3.6.7` (`versionCode = 29`) Melalui CI Rilis:**
   - Pastikan `versionCode = 29` lebih besar dari rilis GitHub `v3.6.6` (`versionCode = 28`) dan sertifikat penandatanganan cocok dengan `EXPECTED_RELEASE_CERT_SHA256`.
   - `minSdk` dinaikkan ke **26 (Android 8.0+)** untuk kompatibilitas bytecode `MethodHandle.invoke` pada `Apache POI` dan `log4j-api`.
   - Tidak ada izin penyimpanan baru yang diminta (tetap memakai SAF `OpenDocument`/`CreateDocument`).

## 13. Urutan Wajib Rollout `v3.6.8` (`versionCode = 30` — Efisiensi Firestore Fase 1, Filter Multi-Lab & Sinkronisasi KBM)

Pembaruan **`v3.6.8`** menerapkan Efisiensi Firestore Fase 1 pada `LabReminderWorker` dan `SimlabFirebaseMessagingService`, menambahkan chip filter multi-lab lokal & Mode Fokus di 8 menu operasional, menyinkronkan tampilan KBM Peminjaman Lab dengan tanggal efektif Schedule, memperbaiki perilaku tombol/gestur kembali di Document Viewer/Editor & Cetak Laporan, serta membersihkan peringatan R8.

1. **Deploy `firestore.indexes.json` Terlebih Dahulu (Wajib):**
   - Tidak ada perubahan `firestore.rules` dibandingkan `v3.6.6`.
   - Terdapat **3 composite index baru** (total menjadi **23 indeks komposit produksi**, seluruhnya **Query scope: Collection**) yang **wajib** berstatus **`Enabled` / `READY`** di Firebase Console (pada database bernama aplikasi, bukan `(default)`) sebelum/bersamaan dengan distribusi APK `v3.6.8`:
     1. `lab_bookings`: `labId` (`ASCENDING`) + `status` (`ASCENDING`)
     2. `lab_bookings`: `scopeType` (`ASCENDING`) + `status` (`ASCENDING`)
     3. `maintenance_tasks`: `labId` (`ASCENDING`) + `status` (`ASCENDING`)
   ```bash
   firebase deploy --only firestore:indexes
   ```
   - Pastikan 2 indeks lama yang dipakai ulang juga tetap `Enabled`: `equipment_loans` (`labId` ASC, `status` ASC) dan `lab_notifications` (`targetKeys` CONTAINS, `createdAt` DESC).
2. **Publikasikan APK `v3.6.8` (`versionCode = 30`) Melalui CI Rilis:**
   - Pastikan `versionCode = 30` lebih besar dari `v3.6.7` (`versionCode = 29`) dan sertifikat penandatanganan cocok dengan `EXPECTED_RELEASE_CERT_SHA256`.
   - Setelah rilis, pantau penggunaan read/write/delete di Firebase Console selama 3 hari sekolah sebelum melanjutkan ke Fase 2.

## 14. Urutan Wajib Rollout `v3.6.9` (`versionCode = 31` — Tipografi Lokal, Optimasi Transisi & Documents Explorer)

Pembaruan **`v3.6.9`** menghadirkan pasangan Google Fonts lokal (`Plus Jakarta Sans` + `Inter`), token kontras M3 adaptif, optimasi transisi layar dan navigasi (*crossfade* GPU ringan, `SaveableStateHolder`, Bottom Bar bebas-*relayout*, anotasi `@Immutable` 10 model Firestore, cache kunci gambar Base64 *O(1)*), desain ulang menu Documents bergaya file explorer, serta header *sticky* dengan *lookahead prefetch* 5 kartu pada 8 menu operasional.

1. **Verifikasi Rules & Indeks (`v3.6.8` tetap berlaku):**
   - Tidak ada perubahan `firestore.rules` maupun `firestore.indexes.json` dibandingkan `v3.6.8`. Pastikan seluruh **23 indeks komposit produksi** dari `v3.6.8` tetap berstatus **`Enabled` / `READY`**.
   - Tidak ada migrasi skema data maupun izin Android baru (font dibundel lokal di `res/font/`).
2. **Publikasikan APK `v3.6.9` (`versionCode = 31`) Melalui CI Rilis:**
   - Pastikan `versionCode = 31` lebih besar dari `v3.6.8` (`versionCode = 30`) dan sertifikat penandatanganan cocok dengan `EXPECTED_RELEASE_CERT_SHA256`.
   - Lakukan *smoke test* singkat pada perpindahan antar-tab utama, tema terang/gelap di 6 palet, menu Documents, serta guliran daftar operasional panjang.

