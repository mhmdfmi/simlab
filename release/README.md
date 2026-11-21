# SIMLAB - Release APK v3.2
**Sistem Informasi Manajemen Laboratorium Terpadu Multi-Jurusan — SMK Muhammadiyah 2 Cileungsi**

Folder ini berisi file APK rilis resmi siap instal di perangkat Android:

### Informasi Berkas
- **File:** `simlab-v3.2-release.apk` (atau `app-release.apk`)
- **Versi:** 3.2 (`versionCode = 13`, Release Build — non-debuggable)
- **Ukuran File:** 20.823.764 bytes (~19,86 MB)
- **Package Name:** `com.aistudio.simlabtkj.wzqpfx`
- **Minimum SDK:** Android 7.0 (API 24)
- **Target SDK:** Android 16 (API 36)
- **SHA-256 Checksum:** `66bb76849dc5c71dac710f6dbbd29bc7f66a0b443c898766802bd8df70a3f013`
- **Certificate SHA-1 (Terdaftar Google Sign-In / Firebase):** `52:72:DF:89:95:C9:9C:F6:54:0A:98:0F:42:C8:2D:57:A2:4A:EA:35`

> **Catatan Pembaruan dari v3.1:** APK `v3.2` ditandatangani dengan sertifikat yang sama seperti `v3.1` (`52:72:DF:89:...`), sehingga dapat langsung dipasang menimpa versi sebelumnya tanpa perlu uninstall.

### Pembaruan Utama (v3.2)
1. **Perbaikan Visibilitas & Isolasi Folder Dokumen Non-Permanen:**
   - Mengenkode scope jurusan/lab ke dalam `accessKeys` (`ROLE:<role>:<lab>`, `MAJOR:<majorId>:<role>`, `USER:<uid>:<scope>`) serta menambahkan `labScopeKey` pada `documents` agar seluruh peran non-permanen (*Creator Web* non-permanen, *Kaprog*, *Kepala Lab*, dan *Staf Lab*) dapat melihat dan masuk ke folder yang diizinkan tanpa error izin maupun kegagalan composite index Firestore.
   - Optimasi evaluasi `firestore.rules` (pengikatan snapshot `let`) agar nested subfolder update/create tidak melampaui batas 1000 ekspresi Firestore.
   - Backfill otomatis migrasi v2 untuk data folder, dokumen, dan user lama serta menampilkan pesan kesalahan spesifik bila query gagal.
2. **Penegakan Ketat Tanggung Jawab Lab (`assignedLabIds`) di Semua Peran Non-Permanen:**
   - Semua peran selain *Creator Web Permanen* (termasuk *Kaprog*, *Kepala Lab*, *Staf Lab*, dan *Creator Web* non-permanen) kini sepenuhnya mengikuti daftar `assignedLabIds` yang ditetapkan oleh *Creator Web Permanen*.
   - Aturan default lama *Kaprog* (seluruh lab jurusan + ruang bersama) tetap tersedia sebagai nilai awal otomatis (*pre-fill* UI, tombol `"Gunakan Default Jurusan"`, dan backfill v2) yang dapat disesuaikan kapan saja oleh *Creator Web Permanen*.
3. **Perbaikan Menyeluruh Sistem Notifikasi Pengingat Lab:**
   - Menambahkan ikon status bar monokrom khusus `ic_notification.xml` (menggantikan adaptive mipmap icon), meningkatkan kanal notifikasi ke `IMPORTANCE_HIGH` (`simlab_loan_due_v2` & `simlab_kbm_upcoming_v2`), serta memperbaiki query latar belakang `LabReminderWorker` agar sesuai scope aturan keamanan Firestore (tidak lagi terkena `PERMISSION_DENIED` pada akun non-permanen).
   - Penjadwalan ulang tepat waktu menggunakan `AlarmManager.setAndAllowWhileIdle` + `OneTimeWorkRequest` & WorkManager periodik 15 menit tanpa kendala jaringan ketat, pengingat langsung di foreground, serta badge status izin notifikasi + tombol `"Uji & Cek Pengingat Sekarang"` di menu Pengaturan.
4. **Keystore Rilis Terenkripsi Kustom & GitHub CI (`ci-release.yml`):**
   - Menyimpan salinan keystore rilis terdaftar Firebase di `keystore/my-upload-keystore.jks` (dikecualikan dari `.gitignore`) dengan alias `upload` serta `STORE_PASSWORD` & `KEY_PASSWORD` kustom hasil pembangkitan kriptografis.
   - Memperbarui `.github/workflows/ci-release.yml` menggunakan Android SDK bawaan `ubuntu-latest` + JDK 21 + Gradle 9.3.1, mendukung mode **single-secret** (cukup mengisi `GOOGLE_SERVICES_JSON` / `GOOGLE_SERVICES_JSON_BASE64`) maupun mode **custom crypto password** (`STORE_PASSWORD` & `KEY_PASSWORD`), memvalidasi tanda tangan & SHA-1 Firebase, dan menerbitkan **GitHub Release** (APK + AAB + `SHA256SUMS.txt`).

### Konfigurasi GitHub Repository Secrets (CI Pipeline `.github/workflows/ci-release.yml`)
1. **Wajib (cukup 1 secret saja untuk mode otomatis):**
   - `GOOGLE_SERVICES_JSON`: Isi file `app/google-services.json` (format JSON mentah atau Base64).
2. **Opsional (untuk menandatangani dengan `keystore/my-upload-keystore.jks` berpassword kustom atau keystore lain):**
   - `STORE_PASSWORD`: Password store kustom untuk `keystore/my-upload-keystore.jks`.
   - `KEY_PASSWORD`: Password key alias `upload`.
   - `RELEASE_KEYSTORE_BASE64` *(opsional)*: Jika ingin mengganti keystore dengan file `.jks` lain dalam format Base64.

### Riwayat Rilis Sebelumnya
- **v3.1 (`versionCode = 12`):** Reuse kode inventaris `AST-<LAB>-NNN` saat penghapusan/pemindahan, perbaikan UI kartu statistik Management Guru & Staff, perbaikan glitch navigasi folder dokumen, dan workflow CI rilis awal.
- **v3.0 (`versionCode = 11`):** Isolasi Multi-Jurusan & Ruang Bersama (`UMUM`), grafik analitik utilisasi lab & kondisi aset per jurusan, pengingat otomatis jatuh tempo pinjam alat & jadwal KBM berbasis WorkManager, serta standarisasi UI responsif & deduplikasi riwayat.
- **v2.9 (`versionCode = 10`):** Export Excel per kategori di seluruh 6 menu ekspor, relasi kategori & lab pada folder dokumen, pembatasan manajemen user khusus Creator Web Permanen, Kode Mapel 2 input, kartu responsif Daftar Mapel & Subfolder Dokumen, ekspor jadwal penuh Bulanan/Mingguan/Harian, perbaikan serialisasi `isRecurringKBM`, perbaikan hitungan Rusak vs Dipinjam, sortir `Terbaru` ↔ `Terlama`, dan perbaikan crash menu Dokumen & Manajemen Mapel.
- **v2.8 (`versionCode = 9`):** Management Kode Mapel, relasi cakupan kelas pada Mata Pelajaran (Umum Romawi vs Kelas Tertentu), penyaringan otomatis dropdown mapel di Jadwal KBM Tetap, serta Management Letter kelas (`A, B, C, D, ...`).
- **v2.7 (`versionCode = 8`):** Menu Master Akademik (Guru & Staff, Kelas & Jurusan, Mata Pelajaran) serta dropdown relasional + fallback `"Lainnya"` pada form Jadwal KBM, Kegiatan, Peminjaman Lab, dan Peminjaman Alat.
- **v2.6 (`versionCode = 7`):** CRUD dokumen & subfolder terbatas sesuai scope lab dan hak akses folder, serta proteksi Update/Delete khusus pemilik (owner-only).
- **v2.5 (`versionCode = 6`):** Penyatuan menu KBM Tetap ke dalam Jadwal Lab (Harian, Mingguan, Bulanan), penghapusan tombol Pengaturan & Profil di bawah sidebar, serta pembersihan teks PRD di menu Pengaturan.
- **v2.4 (`versionCode = 5`):** Restrukturisasi menu Profil & Pengaturan Sistem, popup konfirmasi sebelum log out & aksi krusial lainnya, serta fitur ubah logo sekolah oleh Creator Web.
- **v2.3 (`versionCode = 4`):** Menu manajemen folder & file dokumen, hak akses (ACL) per folder, dan pengaturan ekstensi serta kapasitas maksimal upload (maks 8 MB) khusus Creator Web.
- **v2.2 (`versionCode = 3`):** Auto-increment kode aset per lab (`AST-<LAB>-001`), dropdown kategori aset tersinkron ke `/asset_categories`, dan menu CRUD Kategori Aset khusus Creator Web.
- **v2.1 (`versionCode = 2`):** Perbaikan force close upload & buka dokumen (penyimpanan bertahap per-chunk ~240 KB), perbaikan tata letak kartu dashboard KBM & jam operasional, upload foto bukti & date-time picker peminjaman, serta proteksi penugasan lab Super Admin.
