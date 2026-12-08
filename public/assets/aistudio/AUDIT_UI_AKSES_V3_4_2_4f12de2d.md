# Audit UI, Akses per Role, Keamanan & Performa — SIMLAB TKJ (zip 7 Des 2026 18:05, v3.4.1 / versionCode 16)

> **Batasan:** ini tinjauan statis kode (Kotlin, `firestore.rules`, manifest, workflow). Saya **tidak** menjalankan aplikasi, tidak mengompilasi, dan tidak mengukur frame rate. Semua klaim performa adalah risiko dari pola kode, bukan hasil pengukuran. Angka baris mengacu ke zip tersebut.

## 0. Ringkasan

| Area | Kesimpulan |
|---|---|
| Crash rilis v3.4.x | **Sudah terbukti penyebabnya** (lihat §1) dan perbaikannya sudah masuk di zip ini. |
| Akses per role | Menu & layar **hampir sama untuk semua role non-pemilik**. Perbedaan hak ada di tombol aksi, bukan di menu. Rules Firestore **lebih longgar** daripada UI. |
| Keamanan | Tidak ada kebocoran rahasia berupa password/kunci di kode. Risiko utama: admin permanen di-hardcode, cache/dokumen di perangkat tidak dibersihkan, backup Android, layar bisa di-screenshot, audit log terlihat semua anggota lab. |
| Menu Dokumen | Fungsi dasar lengkap (folder, ACL, unggah, kebijakan ekstensi). Kurang: pratinjau, urut/filter tipe, jejak unduh, masa berlaku, status memuat. |
| Performa | Pola dasar **baik** (lifecycle-aware, `remember`, `key`, reduce-motion). Masalah ada di key baris berbasis indeks, listener tanpa batas, dan `copy()` di item. |

## 1. Status rilis (verifikasi dari log yang Anda kirim)

1. **Penyebab force close v3.4.x terbukti.** `crash.txt` dari emulator CI: `NoSuchMethodException: androidx.work.impl.WorkDatabase_Impl.<init> []` saat `androidx.startup.InitializationProvider` memulai WorkManager. R8 mode penuh menghapus konstruktor kelas yang dibuat Room lewat refleksi. Ini terjadi sebelum layar apa pun tampil, jadi 100% crash di APK yang di-R8.
   - Zip ini sudah memuat perbaikan di `app/proguard-rules.pro:18-23` (`-keep class * extends androidx.room.RoomDatabase { <init>(); }` dan keep `WorkDatabase_Impl`). Itu sama dengan yang akan saya sarankan.
   - **Belum terbukti** bahwa setelah perbaikan ini APK berjalan sampai layar utama: hanya CI yang bisa memastikan. Setelah crash pertama hilang, crash kedua (jika ada) baru akan terlihat.
2. **Koreksi dari saya:** sebelumnya saya menyimpulkan runner CI tidak punya `/dev/kvm`. Itu **salah**. Run Anda yang terbaru menunjukkan emulator booting 39 detik dengan akselerasi. Penyebab kegagalan sebelumnya hampir pasti izin `/dev/kvm` yang belum diatur (langkah udev rule sekarang ada di workflow Anda). Jadi smoke test emulator **berfungsi** dan sudah menangkap bug nyata.
3. **Regresi baru di workflow zip ini:** `.github/workflows/ci-release.yml` memeriksa keberadaan `mapping.txt` (baris 316-331) tetapi tidak lagi mengunggahnya ke mana pun. Tanpa file itu, stack trace R8 (`ym.y(r8-map-id-…)`) tidak bisa dibaca. Saran: unggah `mapping.txt` sebagai artifact workflow privat (retensi 90 hari), **jangan** di Release publik.

## 2. Matriks akses: kondisi sekarang

Sumber: `SimlabNavigation.kt:101-143` (enum menu), `SimlabShellChrome.kt:318` (filter drawer), `SimlabNavRouter.kt` (penjaga layar), `User.kt:52-148` (izin).

- **Hanya** menu bertanda `requiresCreatorWeb` yang disembunyikan, dan hanya untuk `isPermanentCreatorWeb` (2 email hardcode). Semua izin kelola (`canManageUsers`, `canManageRooms`, `canManageSystemSettings`, …) = `isPermanentCreatorWeb`.
- Akibatnya: **Kaprog, Kepala Lab, dan Staf Lab melihat drawer yang sama persis**: Dashboard, Analitik, Inventaris, BHP, Pinjam Lab, Pinjam Alat, Jadwal, Log Shift, Dokumen, Laporan, Opname Stok, Perawatan, Riwayat Aktivitas, Pengaturan.
- Role `creator_web` yang bukan 2 email itu **tidak punya hak kelola apa pun** (hanya `isProgramAdmin`). Itu membingungkan: label "Super Admin" tapi tanpa hak.
- Pembatasan per tindakan ada di fungsi terpisah per layar (`canUserActOnLoan`, `canUserAdminBooking`, `canAdminLab`, dll.) dan dari 12 layar utama yang saya periksa, `DamageReportScreen`, `EquipmentLoanScreen`, `LabBookingScreen` tidak punya pengecekan role di layar itu sendiri (mengandalkan komponen tabel).

**Usulan matriks (butuh persetujuan Anda; sesuaikan bila kebijakan sekolah berbeda):**

| Menu | Staf Lab | Kepala Lab | Kaprog | Pemilik (creator permanen) |
|---|---|---|---|---|
| Dashboard | ringkas, tugas saya | + ringkasan lab | + lintas lab jurusan | semua |
| Inventaris | lihat + pindai QR | + ubah/hapus | + ubah/hapus | semua |
| BHP, Jadwal, Pinjam Lab/Alat, Laporan Kerusakan | buat & lihat, ubah milik sendiri | + setujui | + setujui | semua |
| Log Shift | milik sendiri | semua lab-nya | jurusan | semua |
| Opname Stok, Perawatan | **disembunyikan** (atau hanya lihat) | kelola | kelola | semua |
| Analitik | **disembunyikan** | lab-nya | jurusan | semua |
| Riwayat Aktivitas | **"Aktivitas Saya"** (milik sendiri) | lab-nya | jurusan | semua |
| Dokumen | lihat sesuai ACL folder | + unggah | + unggah | + kelola |
| Pengguna, Pengaturan Sistem, Backup, dst. | tidak ada | tidak ada | tidak ada | ada |

## 3. Temuan keamanan

Tingkat: **T** tinggi, **S** sedang, **R** rendah. "Bukti" = lokasi di zip.

| ID | Tk | Temuan | Bukti | Perbaikan |
|---|---|---|---|---|
| S-01 | T | **Dua email admin permanen di-hardcode** di klien, rules, dan APK. Siapa pun yang membongkar APK melihat email itu; kompromi akun Google tersebut = kendali penuh; mengganti admin butuh rilis aplikasi + deploy rules. | `User.kt:52-54`, `firestore.rules:25-27` | Pindah ke **custom claim** (`request.auth.token.sysadmin == true`) yang diset lewat Admin SDK/Cloud Function (folder `firebase-functions` sudah ada). Pola expand/contract: klien & rules menerima claim **atau** email dulu, setelah claim terpasang baru email dihapus. **Jangan hapus email sebelum claim aktif**, atau Anda terkunci. |
| S-02 | T | **Rules lebih longgar dari UI.** Pengguna mana pun yang punya scope lab boleh mengubah **field apa pun** pada aset, peminjaman alat, dan laporan kerusakan di lab itu. UI menyembunyikan tombol, tetapi klien yang dimodifikasi tidak terhalang. | `firestore.rules:816-828` (assets), `978-994` (equipment_loans), `1025-1041` (damage_reports) | Rules per field dengan `request.resource.data.diff(resource.data).affectedKeys().hasOnly([...])` dan pemisahan Staf vs Admin. Mulai dari: status pinjam, kondisi/stok aset, status laporan. **Hati-hati:** `DamageReportRepository` (baris 105-184, 276-333) memperbarui `assets` lewat transaksi dari klien pelapor, termasuk Staf; field itu harus tetap boleh, atau laporan kerusakan Staf akan gagal. |
| S-03 | S | **Kebijakan ekstensi file hanya di klien.** Rules membatasi ukuran dan jumlah chunk, bukan nama/ekstensi file. | `Document.kt` (`DocumentUploadPolicy`), `DocumentUriTransferHelper.kt:67-75`, `firestore.rules:1486-1505` | Di rules: `data.fileName.matches('(?i).*\\.(pdf|docx?|xlsx?|pptx?|txt|csv|jpe?g|png|webp|zip|rar|json|xml|pkt)$')`. Himpunan ini harus ⊇ daftar yang bisa diatur admin. |
| S-04 | S | **`accessKeys` dihitung klien dan tidak divalidasi.** Aturan `list` dokumen hanya mengecek `accessKeys`. Pengunggah berniat jahat bisa memalsukan kunci sehingga **metadata** (judul, deskripsi, nama pengunggah, nama file) muncul bagi role/lab lain. Isi file tetap terlindungi (`get`/chunk memeriksa scope penuh). | `firestore.rules:1517-1521`, `Document.kt:85` | Rules tidak bisa memvalidasi tiap elemen list. Opsi: Cloud Function `onWrite` yang menghitung ulang `accessKeys` dari `labId`/folder; atau terima risiko (hanya metadata). |
| S-05 | S | **Unduh/bagikan dokumen tidak diaudit.** Aksi yang tercatat hanya buat/ubah/hapus. | `DocumentsDialogHost.kt:108-298`, `DocumentsScreen.kt:400-408` | Catat `DOWNLOAD_DOCUMENT` / `SHARE_DOCUMENT` lewat `auditRepository.logActivity`. |
| S-06 | S | **Dokumen dibagikan ke aplikasi apa pun** lewat `ACTION_SEND`, tanpa pratinjau dalam aplikasi dan tanpa cara menandai folder "tidak boleh diekspor". Salinan tidak terenkripsi disimpan di `cache/documents/<namaFile>` dan **hanya dibersihkan manual**. Dua dokumen bernama sama saling menimpa file. | `DocumentUriTransferHelper.kt:145-180`, `CacheStorageManager.kt:119` | Nama file cache unik (`<docId>_<nama>`); hapus setelah dibagikan dan saat sign-out/kunci; flag folder `allowExport` (default `true` agar tidak mengubah perilaku lama); pratinjau dalam aplikasi untuk folder yang melarang ekspor. |
| S-07 | S | **Sign-out tidak menghapus data lokal.** Tidak ada pembersihan `cache/documents`, `reports`, `camera`, antrean unggah, maupun cache Firestore. Di perangkat bersama, data akun sebelumnya tertinggal. | `AuthRepository.kt:623-661`; `FirestoreProvider.kt:97-101` sudah punya `terminate` + `clearPersistence` tapi hanya dipakai untuk pemulihan | Saat sign-out: bersihkan folder cache di atas; panggil `clearPersistence` **hanya bila tidak ada tulis tertunda** (`CloudSyncMonitor` sudah melacak `hasPendingWrites`); jika ada, tampilkan peringatan sebelum keluar. |
| S-08 | S | **Auto Backup Android aktif** (`allowBackup="true"`). Aturan backup hanya mengecualikan `datastore` dan `sharedpref`. Cache offline Firestore (SQLite) dan berkas `files/` ikut berisiko tercadangkan/ditransfer. *(Lokasi persis cache Firestore menurut pengetahuan saya; belum saya verifikasi di perangkat.)* | `AndroidManifest.xml:19`, `res/xml/backup_rules.xml`, `data_extraction_rules.xml` | Paling aman: `allowBackup="false"`. Alternatif: kecualikan domain `database` dan `file` di kedua berkas aturan. |
| S-09 | S | **`FLAG_SECURE` hanya di layar PIN.** Layar dokumen, profil, pengguna, audit, backup bisa di-screenshot dan tampil di Recents. | `AppPinLockScreen.kt:95-104` | `FLAG_SECURE` untuk layar sensitif (atau pengaturan "Lindungi layar" di Keamanan Akun) + `setRecentsScreenshotEnabled(false)` di API 33+. |
| S-10 | S | **Riwayat Aktivitas terlihat oleh semua anggota lab** (rules) dan **bisa diekspor ke Excel oleh semua role** (UI). Kolom `details` berisi nama dan data operasional. | `firestore.rules:1751-1760`, `AuditTrailScreen.kt:119-135`, `:170` | Staf: hanya `actorId == uid`; Kepala Lab/Kaprog: lingkup lab/jurusan; ekspor hanya admin. UI "Aktivitas Saya" untuk Staf. |
| S-11 | R | **Log audit bisa dipalsukan/dibanjiri.** Pengguna aktif mana pun boleh menulis log ber-`labId` `ALL`/`GLOBAL` dengan `action`, `entityType`, `details` bebas (`actorId` terikat ke uid sendiri). | `firestore.rules:1727-1736` | Batasi `labId` non-admin ke lab miliknya; whitelist `action`; idealnya tulis log dari Cloud Function. |
| S-12 | R | **Rules dan klien tidak sinkron soal `creator_web`.** Rules mengizinkan *role* `creator_web` mana pun membaca/list **semua profil** (telepon, NIP/NIM, alamat); UI hanya untuk 2 email. | `firestore.rules:238-247` | Samakan: ikat ke claim `sysadmin` (S-01) atau hapus cabang role. |
| S-13 | R | **Pengumuman bertarget** (`MAJOR`/`LAB`) tidak dibatasi di rules saat dibaca; klien yang dimodifikasi bisa membaca semuanya. | `firestore.rules:2094-2102` | Klien menyaring di `LabOperationsModels.kt:260`, tetapi rules tidak. Bila ingin ketat, tambahkan cek scope di rules. |
| S-14 | R | **`mapping.txt` hilang** (lihat §1.3). | `ci-release.yml:316-331` | Unggah artifact privat. |

**Yang saya periksa dan tampak baik:** profil pengguna hanya bisa mengubah field aman (`canSelfUpdateUserProfile`, `firestore.rules:221-235`); `email_verified` wajib untuk hak admin (`callerEmail`, `:16-23`); log audit tidak bisa diubah (`allow update: if false`); semua koleksi yang dipakai kode punya blok rules; pencarian sederhana (`grep`) tidak menemukan `Log.*` yang mencetak token/PIN/email; `FileProvider` tidak diekspor dan hanya memberi URI per berkas; `MainActivity` satu-satunya activity ter-ekspor (launcher).

## 4. Menu Dokumen

**Sudah ada:** folder bertingkat + breadcrumb, ACL per role/user/lab/jurusan, unggah dengan kebijakan ekstensi & ukuran (maks 8 MB, disimpan sebagai chunk Firestore), cari, filter kategori & lab, ubah/pindah/hapus, audit buat/ubah/hapus, mode baca-saja saat pemeliharaan, kolom adaptif 1-2.

**Kurang (diverifikasi dengan grep di folder dokumen):**

| ID | Kekurangan | Catatan |
|---|---|---|
| D-01 | **Tidak ada pratinjau dalam aplikasi** (tidak ada `PdfRenderer`/`ACTION_VIEW`); satu-satunya jalan adalah chooser "Unduh/Bagikan". | Gambar & PDF bisa dipratinjau tanpa keluar aplikasi dan tanpa menyalin ke aplikasi lain. |
| D-02 | **Tidak ada pengurutan** (nama, terbaru, ukuran) dan **tidak ada filter tipe file**. | Layar lain sudah punya `OperationalSortOption`; Dokumen belum memakainya. |
| D-03 | **Tidak ada jejak unduh/bagikan** (S-05). | |
| D-04 | **Tidak ada masa berlaku/tanggal tinjau** untuk SOP/Tata Tertib. | Field opsional `reviewDueAtMs` + lencana "Perlu ditinjau". |
| D-05 | **Status memuat tidak ada.** `DocumentListState` tidak punya `hasLoaded` (`DocumentRepository.kt:31-34`), sehingga layar menampilkan "Belum Ada Dokumen" sebelum data pertama tiba (`DocumentsScreen.kt:305-306`). | Tambahkan `hasLoaded` + skeleton. |
| D-06 | **"Berita Acara" hanya label kategori**; tidak ada pembuat dokumen otomatis dari data yang sudah ada (pengembalian pinjam, penanganan kerusakan, opname). Hanya label QR yang menghasilkan PDF (`LabelPrintHelper.kt`); pengaturan "Stempel PDF" belum dipakai untuk laporan. | Fitur besar: jadikan fase terpisah. |
| D-07 | Tidak ada daftar **Terbaru/Favorit**, multi-pilih (pindah/hapus massal), progres unggah per berkas (hanya spinner, `DocumentFormDialogs.kt:192`). | Prioritas rendah. |
| D-08 | Folder tidak punya opsi **larang ekspor** (S-06). | |

## 5. Menu lain

- **Riwayat Aktivitas:** semua role, semua anggota lab, ekspor Excel terbuka (S-10).
- **Analitik:** hanya satu pengecekan role (`AnalyticsScreen.kt:72`); tampil untuk semua role. Usulan: Kepala Lab ke atas.
- **Inventaris:** `canEdit` = punya scope lab (`InventoryScreen.kt:693`), jadi Staf bisa mengubah data aset. Putuskan kebijakannya; rules saat ini mengizinkan (S-02).
- **Opname Stok & Perawatan:** terlihat oleh Staf; tombol aksi dibatasi, tetapi menunya tampil dan mengunduh seluruh sesi (listener tanpa batas, P-03).
- **Pengaturan:** "Pengaturan Sistem" disembunyikan dengan benar; layar lain tidak menampilkan data rahasia role lain.
- **Dashboard:** `isServerAdmin = isProgramAdmin` (`DashboardScreen.kt:271`); pastikan kartu lintas-lab hanya muncul untuk admin.

## 6. UI & Performa

| ID | Tk | Temuan | Bukti | Perbaikan |
|---|---|---|---|---|
| P-01 | S | **Key baris memuat indeks baris dan id yang digabung.** Menyisipkan/menghapus satu item mengubah key banyak baris, jadi daftar dikomposisi ulang dan animasi `animateItem()` tampak "berkedip". Helper ini dipakai **13 layar**. | `SimlabAdaptiveComponents.kt:57-80`, `DocumentsScreen.kt:338,387` | Opsi A (kecil): key = id item pertama. Opsi B (benar): `LazyVerticalGrid` dengan `items(key = id)` dan `span` penuh untuk header. |
| P-02 | S | `doc.copy(folderName = …)` di dalam item membuat objek baru tiap rekomposisi sehingga `DocumentItemCard` tidak pernah di-skip (`LabDocument` tidak stabil: `List`, `Timestamp`). | `DocumentsScreen.kt:395` | Hitung peta label folder sekali dengan `remember`, kirim `folderLabel: String` sebagai parameter terpisah. |
| P-03 | S | **Listener tanpa `limit`**: `DocumentRepository` (2 listener, 0 limit), `DocumentPolicyRepository` (3, 0), `StockOpnameRepository` (2, 0), `MaintenanceRepository` (1, 0). Setiap perubahan mengirim ulang semua dokumen; biaya baca dan memori naik seiring data. | hitungan `grep` di `data/repository` | `orderBy(updatedAt desc).limit(100)` + tombol "Muat lebih banyak" (`startAfter`). |
| P-04 | R | Jika masih ada dokumen lama dengan `fileContentBase64` terisi, base64 penuh ikut terunduh di daftar. *(Bersyarat: saya tidak tahu apakah data produksi Anda masih punya dokumen lama.)* | `Document.kt:38` | Skrip migrasi satu kali ke chunk lalu kosongkan field. |
| P-05 | R | `StockOpnameScreen` menghitung 4 kali `count{}` tiap rekomposisi. | `StockOpnameScreen.kt:369-374` | Satu `remember(sessionItems)` satu lintasan. |
| P-06 | R | Pencarian Dokumen memfilter tiap ketukan tanpa debounce. | `DocumentsScreen.kt:192-206` | `debounce(250 ms)`. |
| P-07 | S | **Tidak ada Baseline Profile / benchmark.** Untuk APK R8, ini penyebab terbesar rasa "lemot" di pembukaan pertama dan scroll pertama pada perangkat kelas bawah. | tidak ditemukan `baselineprofile`/`benchmark` di Gradle | Fase lanjutan: modul baseline profile + macrobenchmark. Menambah kompleksitas CI, jadi jangan dicampur dengan perbaikan keamanan. |

**Yang sudah baik (jangan diubah):** 88× `collectAsStateWithLifecycle`, 0× `collectAsState()`; filter besar dibungkus `remember(...)` (Inventaris, Booking, Audit, Opname, Perawatan); `LocalReduceMotion` menghormati pengaturan aksesibilitas; transisi 130-230 ms; `NavigationRail` untuk layar lebar; `enableEdgeToEdge`.

**Responsif:** kolom adaptif dibatasi 2 (`DocumentsScreen.kt:245`), `NavigationRail` sudah ada. Belum ada `WindowSizeClass`; tablet/lipat besar tidak memakai lebih dari 2 kolom.

## 7. Urutan pengerjaan yang disarankan

1. **Fase A — klien saja, aman untuk rules lama:** S-05, S-06 (sebagian), S-07, S-08, S-09, §2 navigasi per role, D-01…D-05, P-01…P-06, mapping.txt.
2. **Fase B — server, butuh pola expand/contract:** S-01 (claim), S-02, S-03, S-10, S-11, S-12. **Peringatan dari insiden sebelumnya:** rules yang di-deploy langsung berlaku untuk klien lama. Rules ketat harus diuji terhadap payload klien v3.4.x dan baru di-deploy setelah versi minimum diwajibkan lewat `system_config/client_policy`.
3. **Fase C:** D-06 (Berita Acara PDF), P-07 (baseline profile), `WindowSizeClass`.

## 8. Yang belum saya verifikasi

- Perilaku sebenarnya di perangkat (kecepatan, jank, tampilan di tablet).
- Apakah APK hasil perbaikan R8 lolos sampai layar utama dan crash kedua tidak muncul.
- Isi data produksi (dokumen lama berbasis base64, versi rules yang sedang live, status App Check di konsol Firebase).
- Lokasi persis cache Firestore untuk keperluan S-08.
- Kebijakan sekolah tentang siapa boleh apa (§2 hanyalah usulan).
