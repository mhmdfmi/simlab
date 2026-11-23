# SIMLAB - Release APK v3.3
**Sistem Informasi Manajemen Laboratorium Terpadu Multi-Jurusan — SMK Muhammadiyah 2 Cileungsi**

Folder ini berisi file APK rilis resmi siap instal di perangkat Android:

### Informasi Berkas
- **File:** `simlab-v3.3-release.apk` (atau `app-release.apk`)
- **Versi:** 3.3 (`versionCode = 14`, Release Build — non-debuggable)
- **Ukuran File:** 21.003.078 bytes (~20,03 MB)
- **Package Name:** `com.aistudio.simlabtkj.wzqpfx`
- **Minimum SDK:** Android 7.0 (API 24)
- **Target SDK:** Android 16 (API 36)
- **SHA-256 Checksum:** `ae202e22d0611014cbe2af629eb3db6dbacb9f1e447a3bf8dd775ca3d4155845`
- **Certificate SHA-1 (Terdaftar Google Sign-In / Firebase):** `52:72:DF:89:95:C9:9C:F6:54:0A:98:0F:42:C8:2D:57:A2:4A:EA:35`

> **Catatan Pembaruan dari v3.2:** APK `v3.3` ditandatangani dengan sertifikat yang sama seperti `v3.2` (`52:72:DF:89:...`), sehingga dapat langsung dipasang menimpa versi sebelumnya tanpa perlu uninstall.

### Pembaruan Utama (v3.3)
1. **Perbaikan Total `PERMISSION_DENIED` & Freeze Scroll pada Dokumen / Folder (Semua Akun Non-Permanen):**
   - Menyederhanakan aturan `allow list` di `firestore.rules` (`canListDocAsCaller`) agar hanya mengevaluasi single-field `accessKeys` tanpa panggilan `get()`/`exists()` yang memicu `Missing or insufficient permissions` pada query daftar dokumen & subfolder.
   - Memastikan query penghitungan anak folder (`fetchLinkedDocsCount`) dan sinkronisasi folder (`syncUpdatedFolderChildren`) pada akun non-permanen selalu melalui jalur single-field `whereArrayContainsAny("accessKeys", ...)`.
   - Aturan `firestore.rules` telah di-deploy ke server Firebase produksi. *(Catatan: bila terdapat dokumen/folder lama sebelum migrasi v3, buka aplikasi v3.3 satu kali menggunakan akun Creator Web Permanen untuk menjalankan backfill `accessKeys` otomatis).*
2. **Notifikasi Real-Time Tim Lab & Jurusan Berbasis Firebase Cloud Messaging (FCM) + `NotificationManager` (Tanpa Polling):**
   - Mengimplementasikan `SimlabFirebaseMessagingService` (`FirebaseMessagingService`) untuk menerima pesan `data` FCM secara real-time, memfilter pelaku sendiri (`actorId != currentUid`), serta menampilkan notifikasi melalui `NotificationManager` Android.
   - Mengimplementasikan `FcmTopicSyncManager` yang berlangganan (*subscribe*/*unsubscribe*) topik deterministik per **Lab & Jurusan** (contoh: `LAB_TIK_TKJ`, `LAB_TKJ1_TKJ`, atau `LAB_TIK_UMUM` untuk ruang bersama) — anggota satu jurusan yang tidak memiliki akses ke lab tersebut **tidak** akan menerima notifikasinya.
   - Setiap aksi **Create, Update, Delete** pada Inventaris, Jadwal Lab, Peminjaman Alat, Laporan Kerusakan, Dokumen, dan Folder otomatis mencatat event ringkas ke koleksi `lab_notifications` serta memancarkan stream push foreground secara langsung (tanpa polling).
   - Menyertakan skrip Cloud Function pendamping di `firebase-functions/index.js` (`onDocumentCreated` pada `lab_notifications/{notifId}`) untuk mengaktifkan push FCM saat aplikasi benar-benar tertutup setelah di-deploy ke project Firebase Anda.
3. **Pusat Notifikasi (Ikon Lonceng + Badge) & Kustomisasi Suara/Getar di Pengaturan:**
   - Menambahkan ikon lonceng dengan lencana (*badge*) jumlah notifikasi belum dibaca pada `SimlabTopBar` yang membuka layar **Pusat Notifikasi** (`NotificationCenterScreen`) lengkap dengan filter (`Semua`, `Aktivitas Tim`, `Pengingat Lab`) dan tombol `"Tandai Semua Dibaca"`.
   - Menambahkan pengaturan notifikasi lengkap di menu **Pengaturan**: sakelar notifikasi perubahan tim, sakelar suara, sakelar getar, pemilih nada dering sistem (`RingtoneManager.ACTION_RINGTONE_PICKER`), reset ke default sistem, serta tombol `"Uji Suara & Notifikasi Tim"` dengan *versioned* `NotificationChannel` (Android O+).
4. **Optimasi Build & Perbaikan Crash KSP Headless:**
   - Menambahkan `-Djava.awt.headless=true` pada `gradle.properties` serta menonaktifkan dependensi KSP/Room yang tidak digunakan di `app/build.gradle.kts` untuk mencegah crash `ApplicationManager.getApplication() is null` pada `AWT-EventQueue-0` saat kompilasi.

### Konfigurasi GitHub Repository Secrets (CI Pipeline `.github/workflows/ci-release.yml`)
1. **Wajib (cukup 1 secret saja untuk mode otomatis):**
   - `GOOGLE_SERVICES_JSON`: Isi file `app/google-services.json` (format JSON mentah atau Base64).
2. **Opsional (untuk menandatangani dengan `keystore/my-upload-keystore.jks` berpassword kustom atau keystore lain):**
   - `STORE_PASSWORD`: Password store kustom untuk `keystore/my-upload-keystore.jks`.
   - `KEY_PASSWORD`: Password key alias `upload`.
   - `RELEASE_KEYSTORE_BASE64` *(opsional)*: Jika ingin mengganti keystore dengan file `.jks` lain dalam format Base64.

### Riwayat Rilis Sebelumnya
- **v3.2 (`versionCode = 13`):** Perbaikan awal visibilitas folder non-permanen (`accessKeys`), penegakan ketat `assignedLabIds`, perbaikan awal WorkManager & ikon notifikasi monokrom, serta penambahan keystore rilis kustom & GitHub CI (`ci-release.yml`).
- **v3.1 (`versionCode = 12`):** Reuse kode inventaris `AST-<LAB>-NNN`, perbaikan UI kartu statistik Management Guru & Staff, dan workflow CI rilis awal.
- **v3.0 (`versionCode = 11`):** Isolasi Multi-Jurusan & Ruang Bersama (`UMUM`), grafik analitik utilisasi lab, serta pengingat otomatis jatuh tempo pinjam alat & jadwal KBM.
