# SIMLAB - Release APK v3.1
**Sistem Informasi Manajemen Laboratorium Terpadu Multi-Jurusan — SMK Muhammadiyah 2 Cileungsi**

Folder ini berisi file APK rilis resmi siap instal di perangkat Android:

### Informasi Berkas
- **File:** `simlab-v3.1-release.apk` (atau `app-release.apk`)
- **Versi:** 3.1 (`versionCode = 12`, Release Build — non-debuggable)
- **Ukuran File:** 20.823.080 bytes (~19,86 MB)
- **Package Name:** `com.aistudio.simlabtkj.wzqpfx`
- **Minimum SDK:** Android 7.0 (API 24)
- **Target SDK:** Android 16 (API 36)
- **SHA-256 Checksum:** `936a71226fa6389cbe966452975dbfac7535efb9dc85d692b800175ec7d4a236`
- **Certificate SHA-1 (Terdaftar Google Sign-In / Firebase):** `52:72:DF:89:95:C9:9C:F6:54:0A:98:0F:42:C8:2D:57:A2:4A:EA:35`

> **Catatan Pembaruan dari v3.0:** APK `v3.1` ditandatangani dengan sertifikat yang sama seperti `v3.0` (`52:72:DF:89:...`), sehingga dapat langsung dipasang menimpa `v3.0` tanpa perlu uninstall.

### Pembaruan Utama (v3.1)
1. **Reuse & Perapihan Otomatis Kode Inventaris (`AST-<LAB>-NNN`):**
   - Menghapus atau memindahkan aset berpola `AST-<LAB>-NNN` (misalnya menghapus `AST-TIK-001`) kini otomatis merapatkan urutan kode aset yang tersisa di lab terkait (`AST-TIK-002` → `AST-TIK-001`, `AST-TIK-003` → `AST-TIK-002`).
   - Pembuatan aset baru otomatis mengisi celah nomor terkecil yang tersedia (`InventoryCodeHelper` & `InventoryCreateDialog`), sementara kode kustom non-standar tetap dipertahankan apa adanya.
2. **Perbaikan UI Kartu Statistik Management Guru & Staff:**
   - Kartu statistik `TOTAL` (*Personil*), `GURU` (*Pengajar*), dan `STAFF` (*Non-Guru*) pada menu *Management Guru & Staff* kini memakai `SimlabEqualHeightRow` + `SimlabStatMiniCard` yang responsif sehingga tingginya selalu sama rata dan teks `"Non-Guru"` tidak terpotong di layar sempit maupun tablet.
3. **Perbaikan Glitch Masuk Folder Dokumen Non-Permanen:**
   - Memperbaiki glitch pada pengguna selain *Creator Web Permanen* (termasuk *Creator Web* non-permanen, *Kaprog*, *Kepala Lab*, dan *Staf Lab*) yang sebelumnya langsung terpental kembali ke root saat mengetuk folder karena *Flow* yang dibuat ulang pada setiap recomposition serta penyederhanaan query dokumen per-lab agar kompatibel dengan Cloud Firestore produksi tanpa composite index wajib.
   - Menambahkan dukungan tombol kembali sistem (`BackHandler`) untuk naik ke folder induk secara natural.
4. **GitHub Actions CI Pipeline Otomatis Build Signed Release & GitHub Release:**
   - Menambahkan workflow `.github/workflows/release.yml` (pemicu tag `v*` atau `workflow_dispatch`) untuk membangun APK rilis non-debuggable yang ditandatangani keystore valid terdaftar Firebase, memverifikasi tanda tangan via `apksigner` dan `aapt2`, serta mempublikasikan **GitHub Release** beserta `SHA256SUMS.txt`.

### Konfigurasi GitHub Repository Secrets (CI Pipeline)
Untuk menjalankan workflow rilis otomatis di **GitHub → Settings → Secrets and variables → Actions**, tambahkan secret berikut:
- `GOOGLE_SERVICES_JSON`: Isi file `google-services.json` (format JSON mentah atau Base64).
- `RELEASE_KEYSTORE_BASE64`: File keystore release/upload (`.jks` / `.keystore`) yang sudah di-encode Base64 tanpa baris baru (`base64 -w 0 my-keystore.jks`). Fingerprint SHA-1-nya harus terdaftar di Firebase (`app/google-services.json`).
- `STORE_PASSWORD`: Password keystore.
- `KEY_PASSWORD`: Password key alias (jika dikosongkan, otomatis memakai `STORE_PASSWORD`).
- `RELEASE_KEY_ALIAS` *(opsional)*: Nama alias di keystore jika bukan `"upload"` (otomatis dinormalisasi ke `"upload"` saat build CI).

### Riwayat Rilis Sebelumnya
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
