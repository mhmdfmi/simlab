# Catatan Rilis SIMLAB Android

## v3.6.9
- **Versi:** 3.6.9 (`versionCode = 31`)
- **Tanggal:** 2026-12-25

### Fitur Baru, UI/UX & Optimasi Performa
- **Tipografi Modern Lokal & Kontras Adaptif M3:** Memasang pasangan Google Fonts lokal `Plus Jakarta Sans` (judul/label) dan `Inter` (isi/meta) di `res/font/` tanpa ketergantungan jaringan, memperluas token permukaan M3 (`surfaceContainerLow`/`High`, `outlineVariant`), serta menggunakan token `error`/`onError`/`errorContainer`/`onErrorContainer` yang aman kontras pada seluruh mode terang/gelap dan 6 palet warna.
- **Transisi Layar & Navigasi Lebih Mulus:** Mengganti transisi ganda *slide + fade* di `SimlabNavRouter` dengan *crossfade* GPU ringan (`150 ms / 90 ms`, instan saat `reduceMotion`), mempertahankan posisi *scroll* dan *state* 5 tab utama lewat `SaveableStateHolder` (dengan pembersihan otomatis untuk layar non-tab), mememoisasi `SimlabAppViewModelFactory`, mengganti border 4 sisi TopBar/BottomBar dengan garis pemisah tipis `HorizontalDivider`, mengganti animasi lebar `animateDpAsState` pada Bottom Bar menjadi `graphicsLayer` bebas-*relayout*, serta menghapus animasi warna per baris di *Navigation Drawer*.
- **Stabilitas Rekomposisi & Cache Gambar O(1):** Menandai 10 model data Firestore inti (`UserProfile`, `Asset`, `AssetCategory`, `LabBooking`, `EquipmentLoan`, `LoanItem`, `DamageReport`, `WorkstationUnit`, `ConsumableItem`, `ConsumableTransaction`, `LabShiftLog`, `MaintenanceTask`, `LabDocument`, `DocumentFolder`, `LabNotification`, dan `Lab`) dengan `@Immutable`, serta mengubah sidik kunci `Base64ImageMemoryCache.keyFor` dari *full-string hashCode* menjadi *O(1) sampled fingerprint*.
- **Desain Ulang Menu Documents ala File Explorer:** Folder dan berkas langsung terlihat di root, navigasi *breadcrumb* bertingkat, *speed dial* aksi di ibu jari, satu baris filter ringkas dengan *bottom sheet* Filter sementara (`Tampilkan`), serta sheet aksi berkas (Pratinjau, Unduh, Detail, Edit, Hapus).
- **Sticky Search & Toolbar + Lookahead Prefetch 5 Kartu:** Header, statistik, tab, dan banner info ikut tergulung pada 8 menu operasional hingga baris pencarian dan toolbar menempel rapi di atas (*solid background* + garis bawah halus), dengan *lookahead prefetch* 5 kartu berikutnya agar guliran tetap ringan.

### Catatan Rollout Rilis v3.6.9
- **Tidak ada perubahan `firestore.rules` maupun `firestore.indexes.json` dibandingkan `v3.6.8`.** Tetap menggunakan **23 indeks komposit produksi**.
- Lihat [Aturan Rollout](docs/ROLLOUT_RULES.md) untuk verifikasi sebelum publikasi APK `v3.6.9` (`versionCode = 31`).

---

## v3.6.8
- **Versi:** 3.6.8 (`versionCode = 30`)
- **Tanggal:** 2026-12-24

### Fitur Baru, Efisiensi & Perbaikan Utama
- **Efisiensi Firestore Fase 1 (Worker Pengingat & Jalur FCM):**
  - Query `LabReminderWorker` kini hanya membaca dokumen **berstatus aktif** (`BORROWED`/`OVERDUE`/`PARTIALLY_RETURNED`, `PENDING`/`APPROVED`, `SCHEDULED`/`OVERDUE`) dengan batas chunk aman disjunction Firestore (`<= 30`).
  - Memperbaiki bug pengingat pada hari **Tanpa KBM** dengan mengirim `kbmExclusions` ke `LabReminderEvaluator.evaluate()` dan `nextTriggerDelayMillis()`.
  - Memperpanjang interval periodik `LabReminderWorker` dari **15 menit menjadi 3 jam** menggunakan kebijakan `ExistingPeriodicWorkPolicy.UPDATE` agar perangkat lama ikut beralih.
  - Menghapus `warmOperationalOfflineCaches` dari jalur FCM serta membatasi query `lab_notifications` non-Creator hingga **25 terbaru** (`orderBy("createdAt", DESCENDING).limit(25)`).
  - Membatasi `SimlabFirebaseMessagingService` agar hanya memicu `runImmediateCheck` untuk tipe notifikasi relevan pengingat (`LAB_BOOKING`, `EQUIPMENT_LOAN`, `MAINTENANCE_TASK`, `KBM_EXCLUSION`).
- **Filter Multi-Lab Lokal & Focus Mode di 8 Menu Operasional:** Menambahkan chip filter **Semua Lab + kode lab** (sejajar filter status) pada *Inventaris*, *Bahan Habis Pakai*, *Peminjaman Alat*, *Buku Log & Shift*, *Laporan Kerusakan*, *Alat & Bahan (Equipment & Supplies)*, *Opname Stok*, dan *Perawatan* — termasuk pada tampilan **Mode Fokus**. Kontrol otomatis tersembunyi bila pengguna hanya bertanggung jawab atas 1 ruang lab.
- **Sinkronisasi Tanggal KBM di Peminjaman Lab:** Menambahkan pemilih tanggal (default hari ini) pada menu **Peminjaman Lab** yang mengikuti jadwal efektif (*Schedule*). Pada tanggal yang terkena aturan **Tanpa KBM**, hari libur, atau bukan hari kerja, sesi KBM otomatis disembunyikan sambil tetap menampilkan booking reguler.
- **Navigasi Kembali Document Viewer & Popup Laporan:** Menekan tombol/gestur kembali sekali di **Document Viewer/Editor** (`UniversalDocumentViewerDialog`) dan pop-up **Cetak Laporan Resmi** (`PrintReportDialog`) kini langsung memunculkan pop-up konfirmasi keluar layaknya tombol `X`.
- **Pengerasan Build R8 & Stabilitas CI:** Menyempitkan aturan `-keep` Aalto dan Apache POI (`XWPF`/`XSSF`/`OOXML`), mengecualikan `META-INF/services/org.apache.poi.sl.*` yang tidak terpakai untuk menuntaskan peringatan R8 (`DOMWrappingReader.getErrorLocation()` dan `SVGUserAgent.getViewbox()`), serta menyelaraskan tanggal sampel `ScreensComposeRenderTest` menggunakan `ScheduleTimeUtils.todayIsoDate()`.

### Catatan Rollout Rilis v3.6.8
- **Tidak ada perubahan `firestore.rules` dibandingkan `v3.6.6`.**
- **Wajib deploy 3 composite index baru** di `firestore.indexes.json` (total menjadi **23 indeks komposit produksi**) sebelum atau bersamaan dengan rilis APK `v3.6.8` (`versionCode = 30`):
  - `lab_bookings`: `labId` (`ASCENDING`) + `status` (`ASCENDING`)
  - `lab_bookings`: `scopeType` (`ASCENDING`) + `status` (`ASCENDING`)
  - `maintenance_tasks`: `labId` (`ASCENDING`) + `status` (`ASCENDING`)
- Lihat [Aturan Rollout](docs/ROLLOUT_RULES.md) untuk daftar lengkap dan panduan verifikasi di Firebase Console.

---

## v3.6.7
- **Versi:** 3.6.7 (`versionCode = 29`)
- **Tanggal:** 2026-12-21

### Fitur Baru & Pembaruan Utama
- **Antarmuka Document Viewer & Editor Bergaya WPS Office (PDF & DOCX):** Dilengkapi `TopAppBar` ringkas (nama file, simpan/ekspor, toggle Mode Baca ↔ Edit/Anotasi, tombol Pengaturan Tampilan Halaman), **`ModalBottomSheet` Tampilan Halaman** (*Gulir Vertikal Berkelanjutan* vs *Geser Per Halaman*, preset zoom *Fit Width / Fit Page / 200%*, serta filter **Normal / Sepia / Mode Gelap**), **indikator halaman mengambang (`Hal X / Y`)** yang memudar otomatis setelah 2 detik diam, serta **toolbar bawah kontekstual** saat Mode Edit/Anotasi aktif.
- **Mesin Gestur Presisi (`ZoomableDocumentContainer`):** Cubit 2 jari berpusat di titik jari (`calculateCentroid()`), *double-tap* `1.0×` ↔ `2.0×`, pan 1 jari horizontal/vertikal terbatas saat diperbesar (diteruskan ke *scroll* saat `1.0×`), dan **isolasi gestur otomatis** saat menggambar tinta PDF atau menyunting teks DOCX.
- **PDF Engine (`LruCache` + `PdfBox-Android`):** Rendering halaman aman memori dengan `LruCache` pada `PdfRenderer`, alat anotasi **Pena, Stabilo, Catatan Teks, Penghapus**, warna tinta, ketebalan garis, Undo/Redo, hapus per halaman, serta penyimpanan anotasi vektor langsung ke file PDF baru menggunakan **`PdfBox-Android` (`2.0.27.0`)** dengan fallback native aman.
- **DOCX Engine (`Apache POI` `poi-ooxml` `5.2.5`) & Kertas Virtual A4:** Parsing & penulisan `.docx` memakai `XWPFDocument` (+ `aalto-xml` StAX & `coreLibraryDesugaring`), ditampilkan di kertas A4 virtual dengan penyuntingan teks *inline* (`BasicTextField`), **Bold/Italic/Underline**, warna teks, ukuran font, perataan, *bullet list*, tabel, *page break*, dan **Undo/Redo**.
- **Editor Excel Bergaya Spreadsheets:** Header kolom (atas) & header baris (kiri) menempel (*sticky*), sorotan sel aktif dengan titik sudut, penyuntingan *inline* terhubung *formula bar*, tombol **Bold/Italic/Align/Warna Teks/Warna Latar/Format Angka (`Gen`, `123`, `Rp`, `%`)**, tambah/hapus baris & kolom, **Undo/Redo**, serta bilah **tab sheet di bagian bawah**.

### Catatan Rollout Rilis v3.6.7
- **Tidak ada perubahan `firestore.rules` maupun indeks baru dibandingkan `v3.6.6`.** `versionCode` dinaikkan ke **`29`** karena rilis GitHub `v3.6.6` terpublikasi dengan `versionCode = 28`. Penambahan `poi-ooxml` (`5.4.1`) dan `pdfbox-android` (`2.0.27.0`) memakai `minSdk = 26` (Android 8.0+), `multiDexEnabled = true`, dan aturan R8 yang diperbarui (menghapus peringatan `stax2` dan `poi.xslf`), serta memperbarui dependensi patch stabil (`okhttp:4.12.0`, `desugar_jdk_libs:2.1.5`, `aalto-xml:1.4.0`).

---

## v3.6.6
- **Versi:** 3.6.6 (`versionCode = 27`)
- **Tanggal:** 2026-12-20

### Fitur Baru & Pembaruan Utama
- **Sinkronisasi API Hari Libur Indonesia Server-Side (`vercel-push-backend`):** Menambahkan layanan `holidayService` dan endpoint `/api/holidays` berbasis pola **Cache-First (TTL 7 hari)** pada koleksi Firestore **`holidays_cache/{YEAR}`** (1 dokumen per tahun = **1 Read / 1 Write** hemat kuota Firebase Spark). Endpoint utama menggunakan **`https://use.apiindonesia.id/api/v1/libur?tahun={YEAR}`** dengan kunci **`API_KEY_KALENDER_INDONESIA`** khusus di server Vercel (tidak pernah masuk APK Android), fallback otomatis ke **GlianaAI (`api.glianalabs.com`)** dengan normalisasi JSON defensif, serta perlindungan **Stale-If-Error**.
- **Penguncian Tahun Sebelum Tahun Sekarang di Seluruh Kalender:** Fokus sinkronisasi dan akses seluruh kalender (server `/api/holidays`, Kebijakan Operasional Sistem, `HolidayAwareCalendarDatePickerModal`, dan kalender bulanan Jadwal Lab) dikunci ketat hanya pada **tahun berjalan dan tahun depan (`currentYear` – `currentYear + 1`)**. Tahun lalu tidak dapat dinavigasi, dipilih, maupun diinput manual.
- **Integrasi Langsung ke Seluruh Pemilih Tanggal & Pengaturan Sistem:** Aplikasi Android memantau 2 dokumen cache (`currentYear` & `currentYear + 1`), menggabungkannya dengan Kalender Muhammadiyah/KHGT, peringatan nasional, dan override manual sekolah (`specialDayOverrides` tetap menang), serta menyediakan indikator status cache dan tombol **Sinkronkan API SKB** khusus Creator Web.

### Catatan Rollout Rilis v3.6.6
- **`firestore.rules` mengalami penambahan koleksi baca-saja `holidays_cache/{yearId}`** (baca khusus pengguna aktif terverifikasi untuk ID 4 digit; seluruh tulis klien ditolak — hanya server Admin SDK). Deploy ulang `firestore.rules`, set env `API_KEY_KALENDER_INDONESIA` di Vercel, lalu rilis APK `v3.6.6` (`versionCode = 27`).

---

## v3.6.5
- **Versi:** 3.6.5 (`versionCode = 26`)
- **Tanggal:** 2026-12-20

### Fitur Baru & Pembaruan Utama
- **Viewer & Editor Dokumen Universal Terpadu:** Menggabungkan pratinjau dokumen cloud dan viewer laporan ke satu layar penuh yang mendukung pembukaan berkas dari **perangkat (SAF `OpenDocument`, tanpa izin penyimpanan luas)**, menu sistem **Buka dengan SIMLAB (`ACTION_VIEW`)**, serta pembukaan otomatis **seluruh hasil ekspor SIMLAB** (`.xlsx`, `.docx`, dan `.pdf`).
- **Mesin Rumus Excel Menengah & Editor Spreadsheet (`.xlsx` / `.csv`):** Dilengkapi *formula bar*, multi-sheet (tambah & ubah nama sheet), tambah/hapus baris & kolom, serta kalkulasi langsung untuk operator aritmatika/perbandingan, referensi sel/rentang & antar-sheet, deteksi siklus (`#CYCLE!`, `#DIV/0!`, `#NAME?`, `#REF!`), dan fungsi **`SUM`, `AVERAGE`, `COUNT`, `COUNTA`, `MIN`, `MAX`, `IF`, `SUMIF`, `ROUND`**. Perubahan disimpan balik ke format `.xlsx` yang kompatibel beserta nilai cache hasil hitung.
- **Editor Blok Word (`.docx`) & Teks UTF-8:** Memungkinkan pengeditan langsung judul, paragraf (tebal/miring/rata), tabel (edit sel, tambah/hapus baris), dan pemisah halaman `.docx`, serta penyuntingan teks/JSON/XML/CSV penuh dengan kolom pencarian.
- **Anotasi PDF (Pena, Stabilo & Catatan Teks):** Menambahkan mode anotasi per halaman dengan pilihan warna, ketebalan, Undo/Redo, hapus coretan halaman, serta ekspor PDF baru teranotasi (*flattened*) menggunakan `PdfRenderer` dan `PdfDocument` bawaan Android.
- **Interaksi Zoom 2 Jari Saja:** Seluruh kanvas dokumen (PDF, gambar, pratinjau DOCX, teks, dan grid spreadsheet) menggunakan gestur cubit 2 jari untuk zoom in/out dan pan tanpa tombol `+`/`-`, disertai indikator persentase yang memudar otomatis.
- **Simpan Salinan Baru (Save As), Timpa Lokal & Unggah ke Dokumen Lab:** Mendukung penyimpanan melalui `CreateDocument`, penimpaan berkas lokal/URI tulis yang diizinkan, serta pengunggahan langsung ke folder Dokumen Lab sesuai kebijakan ekstensi & batas 8 MB. Folder dengan pembatasan ekspor tetap terlindungi `SecureScreenEffect` tanpa akses simpan/bagikan keluar.

### Catatan Rollout Rilis v3.6.5
- Tidak ada perubahan pada `firestore.rules` maupun indeks komposit dibandingkan `v3.6.4` (`firestore.rules` `v3.6.4` telah di-deploy manual ke produksi). Publikasikan APK `v3.6.5` (`versionCode = 26`) setelah memastikan tanda tangan sertifikat sesuai.

---

## v3.6.4
- **Versi:** 3.6.4 (`versionCode = 25`)
- **Tanggal:** 2026-12-19

### Fitur Baru & Pembaruan Utama
- **Filter & Urutkan per Lab (Peminjaman Lab):** Menambahkan filter chip ruang lab lokal dan opsi pengurutan `Lab (A–Z)` / `Lab (Z–A)` pada layar utama serta Mode Fokus Peminjaman Lab. Kontrol ini **otomatis disembunyikan** apabila pengguna hanya ditugaskan pada 1 ruang lab atau sedang mengunci 1 ruang lab di filter global.
- **Sinkronisasi Kalender Indonesia & Muhammadiyah:** Menyatukan kalender operasional sekolah (Jadwal Harian/Mingguan/Bulanan, Validasi Peminjaman Ruang & Alat, Riwayat & Laporan Semester, Pengingat KBM, dan Jam Tenang notifikasi) dengan katalog *offline-first* **SKB 3 Menteri (2026–2027)**, **Hari Besar Nasional** (default *Tetap Masuk*, termasuk Hari Lahir Pancasila & Hari Guru), serta **Kalender Muhammadiyah / KHGT (1447–1449 H + Milad Muhammadiyah 18 Nov)**.
- **Override Manual 3 Mode per Tanggal:** Permanent Creator Web dapat mengatur setiap tanggal menjadi **Libur Penuh** (*memblokir booking & mengaktifkan Jam Tenang*), **Tetap Masuk (Peringatan)** (*operasional normal dengan spanduk informasi*), atau **Masuk Tanpa KBM** (*KBM reguler disembunyikan namun peminjaman & kegiatan tetap diperbolehkan*) melalui kartu **Sinkronisasi Kalender & Hari Libur** pada Kebijakan Operasional Sistem.
- **Kualitas Build & Peringatan Kotlin:** Melanjutkan seluruh optimasi `v3.6.3` (dependensi ramping, *typed Flow combiners*, 0 peringatan kompilasi Kotlin, Node.js 24, `firebase-tools@15.40.0` pada JDK 21 LTS, dan cache emulator CI).

### Catatan Rollout Rilis v3.6.4
- **`firestore.rules` mengalami penambahan validasi opsional (`additive`)** untuk field `calendarSyncConfig` (map maks 10 entri) dan `specialDayOverrides` (list maks 120 entri) pada `system_config/operational_policy` (tetap khusus **Permanent Creator Web**). Tidak ada indeks komposit baru. Deploy `firestore.rules` terlebih dahulu sebelum mendistribusikan APK `v3.6.4` (`versionCode = 25`).

---

## v3.6.3
- **Versi:** 3.6.3 (`versionCode = 24`)
- **Tanggal:** 2026-12-18

### Optimasi Dependensi, Type-Safety & Modularisasi Inti
- **Pembersihan Dependensi Tidak Terpakai:** Menonaktifkan library aktif yang tidak digunakan (`retrofit`, `converter-moshi`, `logging-interceptor`, `navigation-compose`) beserta aturan ProGuard Retrofit yang redundan untuk meringankan ukuran APK dan waktu build. `okhttp` dan `moshi-kotlin` tetap dipertahankan aktif.
- **Error Handling Firestore Aman Coroutine:** Menambahkan helper terpusat `getQueryServerOrFallback` dan `getQueryServerOrNull` di `FirestoreQueryUtils` yang selalu melempar ulang `CancellationException` dan mencatat peringatan terstruktur saat fallback, serta menerapkannya pada `InventoryRepository`, `LoanRepository`, `DamageReportRepository`, `AuditRepository`, dan `CategoryRepository`.
- **Penghapusan `UNCHECKED_CAST` pada Flow & Worker:** Menambahkan combiner bertipe kuat (`combine6`, `combine7`, `combine9`, `combine10`) di `TypedFlowCombiners.kt` untuk menggantikan `Array<Any?>` di `SimlabAppViewModel`, serta menyederhanakan destructuring `ReminderFetchQuad` di `LabReminderWorker` tanpa boxing array atau cast tak terperiksa.
- **Modularisasi 3 Layar Besar Tersisa (Tanpa Perubahan UI):** Memecah `SystemReportSignatoryScreen.kt` (menjadi `*Cards.kt` & `*Dialogs.kt`), `ProcurementScreen.kt` (menjadi `*Sections.kt` & `*Dialogs.kt`), dan `UserManagementScreen.kt` (menjadi `*Tabs.kt` & `*Dialogs.kt`) di dalam sub-paket fitur masing-masing dengan tata letak dan `testTag` identik.
- **Sinkronisasi Dokumentasi:** Memperbarui `README.md` agar selaras dengan versi `v3.6.3 (build 24)`, struktur sub-paket berbasis fitur, 20 indeks komposit produksi, dan pengerasan keamanan/UX terbaru.

### Catatan Rollout Rilis v3.6.3
- Tidak ada perubahan aturan keamanan (`firestore.rules`) maupun skema database baru dibandingkan v3.6.2. Pastikan **20 indeks komposit produksi** di Firebase Console tetap berstatus `Enabled`.

---

## v3.6.2
- **Versi:** 3.6.2 (`versionCode = 23`)
- **Tanggal:** 2026-12-18

### Peningkatan Arsitektur, Optimasi & Pemeliharaan
- **Restrukturisasi Sub-Paket Berbasis Fitur:** Seluruh lapisan kode (`domain`, `data/model`, `data/repository`, `report`, `ui/components`, `ui/screens`) kini dikelompokkan rapi ke dalam sub-paket modul fitur (dengan utilitas lintas modul terpusat di `shared/`) untuk mempermudah navigasi, pemeliharaan, dan skalabilitas proyek.
- **Modularisasi File Besar & Pembersihan Peringatan:** Delapan file besar (>1.000 baris) pada pemindai QR, pratinjau dokumen laporan, pengaturan notifikasi, dialog manajemen pengguna, pengaturan keamanan PIN, ekspor Excel, repository pengajuan, dan renderer PDF telah dipecah menjadi modul-modul terfokus tanpa mengubah perilaku fitur. Peringatan kompilasi redundan juga telah dibersihkan.
- **Optimasi Kueri Firestore, Memori ViewModel & Hierarki Data:** Menerapkan fallback aman indeks komposit, penghitungan kebijakan dokumen sisi server (`count()`), isolasi aliran state `Flow` di ViewModel, resolver hierarki lintas modul (`categoryId` opsional & kompatibel mundur), serta perluasan cakupan audit *Data Health* dan migrasi v5.

### Pengerasan Keamanan & UX (v3.6.2)
- **HTTPS Ketat & R8 Bertahap:** Menambahkan `network_security_config.xml` (`cleartextTrafficPermitted="false"`, CA sistem saja), menghapus aturan keep global `com.example.**` di `proguard-rules.pro` (mempertahankan batas refleksi eksplisit model/repository/Moshi), serta memangkas log `Log.v`/`Log.d` pada build rilis.
- **Privasi Layar & Redaksi Log Sertifikat:** Memperluas proteksi `FLAG_SECURE` opsional (`switch_screen_capture_protection`) agar turut melindungi layar `SYSTEM_REPORT_SIGNATORY`, serta membatasi log hash sertifikat SHA-256 di `AppIntegrityGuard` hanya 12 karakter prefiks.
- **Aksesibilitas 48dp & Umpan Balik Haptik:** Memastikan target sentuh minimum `48.dp` pada tabel/kartu jadwal, pemesanan lab, dan manajemen dokumen, serta menambahkan umpan balik haptik sadar-preferensi pada hasil pindai QR dan sakelar pengaturan keamanan.

### Catatan Rollout Rilis v3.6.2
- **`firestore.rules` telah di-deploy** dan **4 indeks komposit baru** (`damage_reports`, `lab_bookings`, `equipment_loans`, `maintenance_tasks`) telah ditambahkan di Firebase Console (total 20 indeks komposit produksi). Tidak ada perubahan skema yang merusak data versi sebelumnya.

---

## v3.6.0
- **Versi:** 3.6.0 (`versionCode = 21`)
- **Tanggal:** 2026-12-13

### Fitur Baru & Peningkatan Utama
- **Verifikasi Dokumen Resmi & Logo Jurusan:** Setiap dokumen laporan inventaris maupun formulir pengajuan (PDF & Word `.docx`) kini menyertakan nomor/kode dokumen unik dan QR Code verifikasi (`report_verifications/{code}`) yang dapat diverifikasi langsung lewat pemindai atau input kode di aplikasi. Admin juga dapat mengunggah logo khusus per jurusan yang tampil di sudut kanan atas kop dokumen sejajar dengan logo sekolah.
- **Mode Fokus Tabel Lengkap (`Search`, `Filter`, `Sort`, `Tabel/Kartu`):** Seluruh 7 layar tabel operasional (*Inventaris*, *Peminjaman Alat*, *Peminjaman Lab*, *Perawatan*, *Laporan Kerusakan*, *Opname Stok*, dan *Riwayat Aktivitas*) kini membawa seluruh kontrol pencarian, penyaringan, pengurutan, dan pengalih tampilan Tabel/Kartu langsung ke dalam Mode Fokus layar penuh.
- **UI Ergonomis & Bahasa Lebih Ringkas:** Penataan ulang bilah alat ringkas di atas, tombol aksi utama *Floating Action Button* (FAB) di kanan bawah yang mudah dijangkau ibu jari, serta perapihan teks antarmuka bahasa Indonesia agar lebih singkat, konsisten, dan rapi.
- **Auto-Generate Unit Workstation Inventaris:** Penambahan dan pembaruan jumlah stok aset di form Inventaris otomatis menyinkronkan/membuat daftar unit workstation (mis. `PC-01` s.d. `PC-30`) agar langsung siap dipilih pada modul Perawatan dan Laporan Kerusakan (disertai opsi matikan sinkronisasi otomatis bila diperlukan).
- **Analitik Terbuka Sesuai Scope & Relokasi Branding:** Analitik kini dapat diakses oleh seluruh akun aktif (*Staf Lab*, *Kepala Lab*, *Kaprog*, *Creator Web*) sesuai batas jurusan dan ruang lab tugasnya (kecuali Permanent Creator Web). Pengaturan Logo & Identitas Sekolah dipindahkan ke menu **Informasi Umum**, dan daftar *Changelog Rilis* di menu **Tentang** dibatasi ke 5 rilis GitHub terbaru.
- **Retensi Data Otomatis Hybrid (Backend Cron + Lokal):** Pembersihan otomatis notifikasi yang telah dibaca lebih dari 24 jam, pengarsipan log aktivitas berusia > 1 bulan ke koleksi `audit_logs_archive`, dan penghapusan permanen riwayat log berusia > 3 bulan dijalankan oleh cron harian Vercel (`/api/access-requests`) dan worker lokal perangkat.

### Catatan Rollout Rilis v3.6.0
- **Deploy `firestore.rules` dan `vercel-push-backend` terlebih dahulu** (dukungan `report_verifications/{code}`, stempel waktu baca `lab_notifications`, akses baca `audit_logs_archive`, serta variabel `CRON_SECRET` di Vercel) sebelum mendistribusikan APK `v3.6.0` (`versionCode = 21`). Tetap biarkan `firestore.rules.next` tidak di-deploy.

---

## v3.5.0
- **Versi:** 3.5.0 (`versionCode = 20`)
- **Tanggal:** 2026-12-12

### Fitur Baru: Cetak Laporan Resmi (PDF & Word `.docx`)
- **Menu Cetak Laporan (`OFFICIAL_REPORTS`) & Titik Masuk Kontekstual:** Seluruh peran operator (Staf Lab sesuai scope lab, Kepala Lab, Kaprog, dan Creator Web) kini dapat mencetak **Laporan Inventaris Laboratorium** (A4 Lanskap) dan **Formulir Pengajuan Alat dan Bahan** (A4 Potret) melalui menu *Cetak Laporan*, tombol *Cetak Laporan* di layar Inventaris, serta tombol *Cetak Formulir* pada dialog detail Pengajuan.
- **Format PDF & Word (`.docx`) Tanpa Dependensi Tambahan:** Renderer PDF dua lintasan (`PdfDocument` + penomoran *"Halaman X dari Y"*, pengulangan header tabel, pencegahan baris terpotong, blok pengesahan utuh) dan penulis Word OpenXML murni menghasilkan dokumen resmi berstandar tata naskah Indonesia lengkap dengan rekap kondisi aset, daftar BHP, lampiran unit workstation, rincian item pengajuan, dan terbilang Rupiah.
- **Kontrol Penandatangan Fleksibel (Mati / Manual / Digital):** Switch independen untuk **Pengelola Lab → Kepala Lab → Kaprog** (aturan penempatan otomatis bila 0/1/2/3 aktif), preferensi tersimpan per pengguna & jenis laporan, penautan akun ketat per peran (*Pengelola Lab* → `STAF_LAB` lab terkait, *Kepala Lab* → `KEPALA_LAB_TIK`, *Kaprog* → `KAPROG` sesuai jurusan), serta fallback aman *Digital → Manual* disertai peringatan jelas jika izin/data tanda tangan belum memenuhi syarat.
- **Tanda Tangan Digital (`report_signatures/{uid}`) & Unggah PNG/Foto:** Operator dapat menggambar atau mengunggah gambar PNG/foto tanda tangan dari menu **Profil**, sedangkan Creator Web dapat memilih/menautkan otomatis pejabat penandatangan per peran serta opsional mengunggah, menggambar, atau mengelola tanda tangan digital seluruh operator di menu **Penandatangan & TTD Digital**.
- **Pembaca Dokumen Internal & Deteksi Aplikasi Eksternal:** Tombol **Buka** pada hasil cetak PDF maupun Word (`.docx`) langsung menampilkan dokumen di pembaca internal aplikasi (dukungan zoom, bagikan, serta deteksi aplikasi pembaca eksternal terpasang).
- **Jejak Audit Pencetakan:** Setiap pencetakan laporan dicatat otomatis di `audit_logs` (`PRINT_REPORT` / `PRINT_REPORT_DIGITAL_SIGNATURE`).

### Catatan Rollout Rilis v3.5.0
- **Deploy `firestore.rules` terlebih dahulu** (penambahan aturan `report_signatures/{uid}` beserta hak unggah opsional Creator Web bersifat menambah dan aman bagi APK versi sebelumnya) sebelum mempublikasikan APK `v3.5.0` (`versionCode = 20`). Tetap biarkan `firestore.rules.next` tidak di-deploy.

---

## v3.4.4
- **Versi:** 3.4.4 (`versionCode = 19`)
- **Tanggal:** 2026-12-10

Pembaruan **v3.4.4** mengisolasi penolakan akses (`PERMISSION_DENIED`) pada listener modul Pengajuan (`procurement_requests`) agar tidak lagi menjatuhkan status sinkronisasi cloud seluruh aplikasi (`CloudSyncMonitor`) menjadi *Gangguan Server* ketika koleksi atau modul lain berjalan normal. Saat server menolak akses Pengajuan, aplikasi menampilkan kartu peringatan yang jelas beserta tombol *Coba lagi* langsung di layar Pengajuan (menggantikan keadaan kosong yang menyesatkan). Perlu dicatat bahwa perubahan ini bersifat peredaman dampak di sisi klien saja dan **bukan pengganti** kewajiban mempublikasikan `firestore.rules` serta `firestore.indexes.json` dari v3.4.3 ke Firebase produksi.

---

## v3.4.3
- **Versi:** 3.4.3 (`versionCode = 18`)
- **Tanggal:** 2026-12-09

### Pemulihan Hak Operasional Staf Lab (CRUD Penuh)
- **9 Modul Operasional Lab:** Memulihkan akses tambah, ubah, hapus, dan aksi turunan bagi **Staf Lab** pada lab yang di-assign untuk Inventaris & Workstation, Peminjaman Lab, Jadwal Lab, Peminjaman Alat, Laporan Kerusakan, Bahan Habis Pakai, Buku Log & Shift, Opname Stok, dan Perawatan (UI + `firestore.rules`).
- **Jejak Audit Non-Pemilik:** Mutasi oleh Staf Lab pada rekaman milik petugas lain secara otomatis mencatat atribusi aktor pada ringkasan `audit_logs`.
- **Pembatasan Terjaga:** Hak Analitik, Audit Global/Lab, Penghapusan Dokumen, Manajemen Kategori/Pengguna/Sistem tetap terbatasi sesuai matriks peran.

### Modul Baru: Pengajuan Alat & Bahan (`procurement_requests`)
- **Alur Pengajuan & Persetujuan Paralel:** Staf Lab, Kepala Lab, Kaprog, dan Creator Web dapat membuat pengajuan berisi 1–30 item (alat atau bahan) beserta prioritas, estimasi harga Rupiah, dan tanggal dibutuhkan.
- **Auto-Approve Tahap Sendiri:** Jika Kepala Lab atau Kaprog membuat pengajuan, tahap perannya langsung berstatus *Disetujui*, sedangkan tahap pasangan tetap menunggu persetujuan. **Creator Web** tidak pernah menyetujui tahap Kepala Lab atau Kaprog.
- **Penyaringan Akhir Creator Web & Ekspor XLSX:** Tab khusus *Antrean Creator* dilengkapi filter Lab, Jurusan, Prioritas, Jenis Item, Rentang Tanggal, pencarian, pilihan massal *Terima semua item*, serta ekspor workbook `.xlsx` multi-sheet.
- **Integritas Tata Kelola:** Koleksi `procurement_requests` terintegrasi ke Backup/Restore JSON, Pemeriksa Data Health, Log Audit, dan notifikasi tim FCM.

### Catatan Rollout Rilis v3.4.3
- **Wajib deploy `firestore.rules` dan `firestore.indexes.json` terlebih dahulu** dan tunggu seluruh indeks komposit berstatus `READY` sebelum merilis APK v3.4.3 (`versionCode = 18`). Tetap biarkan `firestore.rules.next` tidak di-deploy.

---

## v3.4.1
- **Versi:** 3.4.1 (`versionCode = 16`)
- **Tanggal:** 2026-12-06

### Ringkasan Hotfix
Rilis **v3.4.1** adalah perbaikan darurat produksi untuk mengatasi *force close* pada APK rilis `v3.4`, menambahkan smoke test emulator pada APK rilis di CI, memulihkan diagnostik startup dan sinkronisasi akun, serta menyediakan mekanisme kebijakan versi klien dan panduan rollout rules yang aman.

### Perbaikan Stabilitas Rilis & R8
- **Pengaman R8 & DTO Backup/Restore:** Menambahkan penjaga sementara `-keep class com.example.**` beserta anggota kelas dan atribut refleksi penuh (`*Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,SourceFile,LineNumberTable`) agar kelas `Backup*Dto` (`Moshi` + `KotlinJsonAdapterFactory`), model Firestore, dan rute Compose tidak terpotong oleh R8.
- **Artefak R8 (`mapping.txt` & `configuration.txt`):** Pipeline rilis CI kini menyertakan `mapping.txt` dan `configuration.txt` untuk investigasi crash rilis.
- **Smoke Test Emulator APK Rilis di CI:** Menambahkan eksekusi APK rilis bertanda tangan di emulator Android API 34 (`x86_64`, `google_apis`) selama 25 detik dan menggagalkan rilis jika proses mati atau terdapat `FATAL EXCEPTION`, sekaligus mengunggah `logcat.txt` dan `crash.txt` saat gagal.

### Diagnostik Crash Lokal, Startup & Sinkronisasi Profil
- **Perekam Crash Lokal Tanpa Ketergantungan Jaringan:** Menambahkan `LocalCrashRecorder` + buffer 50 *startup breadcrumbs* (`StartupBreadcrumbs`) yang menyimpan stack trace penuh ke penyimpanan lokal perangkat dan menampilkan layar **Aplikasi berhenti tiba-tiba** (Salin laporan, Bagikan, Lanjutkan) pada peluncuran berikutnya.
- **Menghilangkan Layar Muat Macet & False-Rejected:** Memperbarui `AuthRepository.syncUserProfileWithResult()` dengan batas waktu 12 detik tanpa membungkus I/O jaringan di `NonCancellable`, serta menampilkan layar **AuthSyncDiagnosticsScreen** (UID, email, status verifikasi, database ID, status jaringan, kode error terakhir, Coba lagi, Salin diagnostik, Keluar akun).
- **Detail Integritas Tanda Tangan:** `AppIntegrityGuard` dan `TamperedAppScreen` kini membedakan penyebab **Sertifikat rilis tidak dikonfigurasi saat build** vs **Tanda tangan tidak cocok** dan menampilkan 12 karakter awal SHA-256 diharapkan serta terpasang.

### Kebijakan Versi Klien, Kompatibilitas Rules & Kontinuitas Signing
- **Kebijakan Versi Minimum (`system_config/client_policy`):** Penambahan dokumen konfigurasi versi minimum klien yang dapat dibaca sebelum login (timeout 5 detik + cache lokal, tidak memblokir startup saat offline) dengan layar **Perbarui aplikasi** serta menu editor khusus Permanent Creator Web di Pengaturan Sistem.
- **Pencegahan Error Pra-Login:** `AuthScreen` kini tidak lagi membuka listener ke `system_config/general_info` sebelum login dan hanya memakai cache lokal + dokumen publik `system_config/branding`.
- **Penjaga Kontinuitas Signing & VersionCode CI:** CI memeriksa `EXPECTED_RELEASE_CERT_SHA256` (jika dikonfigurasi), memastikan `versionCode` selalu lebih besar dari rilis sebelumnya, serta menambahkan dokumentasi `/docs/ROLLOUT_RULES.md` dan `/docs/UPGRADE_NOTES.md`.

---

## v3.4
- **Versi:** 3.4 (`versionCode = 15`)
- **Tanggal:** 2026-12-05

### Ringkasan Pembaruan
Rilis **v3.4** berfokus pada penguatan integritas data stok & peminjaman, keamanan menyeluruh di aplikasi Android maupun backend/Firestore, pemulihan keandalan notifikasi FCM saat aplikasi di latar belakang, serta pengerasan pipeline build rilis R8 dan GitHub CI/CD.

### Perbaikan Integritas Data & Logika Bisnis
- **Perbaikan Pemulihan Stok Rusak Ringan:** Memperbaiki `AssetDamageSyncPolicy.restoreDamage` agar pemulihan/penolakan laporan kondisi *Rusak Ringan* tidak menambah `totalStock` secara keliru dan selalu menjaga invarian `goodCount + minorDamageCount + heavyDamageCount + lostCount == totalStock`.
- **Pembaruan Aset Transaksional:** Mengubah `InventoryRepository.updateAsset` menjadi transaksi Firestore penuh dengan pemeriksaan `updatedAt` optimistik agar perubahan metadata tidak menimpa counter stok terbaru.
- **Kode Aset Permanen:** Menghapus kompaksi otomatis nomor urut kode aset (`AST-<LAB>-NNN`) saat aset dihapus atau dipindah agar stiker QR cetak tetap valid, sekaligus menyinkronkan perubahan nama aset ke pinjaman aktif, laporan kerusakan, tugas perawatan, dan workstation.
- **Relasi Pinjaman, Kerusakan & Workstation:** Pembacaan ulang pinjaman dan kondisi aset di dalam transaksi `DamageReportRepository` dan `LoanRepository`, mewajibkan `assetId` valid pada peminjaman, mendukung pemilihan label unit workstation yang rusak/hilang saat pengembalian pinjaman, dan menormalkan deduplikasi log audit.

### Keamanan Aplikasi, Firestore & Backend
- **Keamanan Kunci PIN & Biometrik:** Meningkatkan hashing PIN ke `PBKDF2WithHmacSHA256` (100.000 iterasi + salt) dengan migrasi otomatis dari hash lama, lockout eksponensial persisten DataStore, `FLAG_SECURE` saat layar kunci tampil, dan pembatasan autentikasi biometrik ke kelas `BIOMETRIC_STRONG`.
- **Aturan & Indeks Firestore (`firestore.rules` & `firestore.indexes.json`):**
  - Menambahkan validator skema dan konsistensi stok di level server untuk `assets`, `equipment_loans`, `lab_bookings`, `damage_reports`, `documents`, dan `chunks`.
  - Menegakkan kunci tulis *Mode Pemeliharaan* langsung di `firestore.rules` untuk non-Creator.
  - Membatasi daftar `users`, ukuran `avatarBase64`, serta mewajibkan autentikasi untuk membaca `system_config/general_info`.
  - Mengizinkan Staf/Admin Lab membaca `audit_logs` milik ruang labnya (serta Creator Web secara global), dan membatasi kueri listener agar hemat kuota baca.
- **Integritas Auto-Updater & Aplikasi:** `AppUpdater` kini mewajibkan `SHA256SUMS.txt` dari HTTPS GitHub resmi, memeriksa kesesuaian ukuran `Content-Length` serta hash SHA-256 sebelum instalasi, menambahkan batas waktu baca/tulis/total, dan menerapkan perilaku fail-closed pada `AppIntegrityGuard` di build rilis.
- **Keamanan Push Backend & Undangan (`vercel-push-backend` & `firebase-functions`):** Komputasi target topik/UID notifikasi dan peran aktor langsung di server (`dispatch-notification`), pembatasan laju permintaan (*rate limiting*), validasi `email_verified` serta penghapusan `creator_web` dari klaim undangan mandiri (`complete-invite`), transaksi klaim undangan, validasi ketat `expire_self`, serta penguncian host URL backend pada klien Android.
- **Keamanan Parser Impor & Privasi Log:** Perlindungan zip bomb dan penolakan DOCTYPE/XXE serta batas 2.000 baris pada `BulkImportParser`, serta penghapusan alamat email dari log sistem `UserRepository`.

### Keandalan Real-Time, Notifikasi & UI/UX
- **Listener Firestore Tahan Gangguan:** Membungkus seluruh listener koleksi (`safeObserve` / `safeFirestoreList`) agar kegagalan satu listener tidak menjatuhkan aplikasi dan menampilkan status sinkronisasi cloud dengan akurat.
- **Pemulihan Topik FCM Otomatis:** Menyimpan `lastSubscribedToken` agar rotasi token FCM langsung memicu langganan ulang seluruh topik, mengecualikan DataStore sensitif dari Android Auto Backup, dan mencatat status penahanan jam tenang pada log diagnostik.
- **Siklus Hidup UI & Form Aman Rotasi:** Menyeragamkan seluruh observer Flow UI ke `collectAsStateWithLifecycle` dan mengganti state isian utama pada dialog tambah aset, pinjaman, booking, dan laporan kerusakan ke `rememberSaveable`.

### Build Rilis & CI/CD
- Mengaktifkan R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) dengan aturan ProGuard/R8 untuk Firestore, Retrofit/OkHttp, Moshi, CameraX, ML Kit, Credential Manager, dan Biometrik, serta memindahkan `firebase-appcheck-debug` ke `debugImplementation`.
- Memperketat GitHub Actions release workflow: wajib keystore rilis produksi (tanpa fallback debug), pinning aksi ke commit SHA, pencegahan injeksi ekspresi shell, eksekusi penuh tes unit/Robolectric/Firestore Emulator, penerbitan GitHub Release khusus pada tag/dispatch, dan integrasi otomatis catatan rilis Markdown.

---

## v3.3
- **Versi:** 3.3 (`versionCode = 14`)

### Pembaruan Utama
- Penambahan sub-menu Pengaturan lanjutan: Kebijakan Operasional & Hari Libur, Format Kode & Ukuran Label QR, Mode Pemeliharaan Sistem, Identitas Kepala Lab & Stempel PDF, Penyimpanan & Sinkronisasi Offline, Jam Tenang Notifikasi, Timeout Kunci PIN/Biometrik, serta Tentang, Changelog & Panduan Peran.
- Pemantauan status koneksi server cloud Firebase secara dinamis pada Dashboard.
- Penambahan riwayat pembaruan GitHub Release changelog langsung di menu Tentang Aplikasi.
