# Plan perbaikan SIMLAB TKJ v3.6

Dec 15, 2026 @Cloteh ID

Plan ini mencakup 9 butir permintaan Bapak dan disusun dari pembacaan statis kode v15 (versionCode 21, versionName 3.6.0 tidak diubah) serta 4 putaran jawaban konfirmasi. Hal yang belum terjawab dikumpulkan di bagian "Perlu konfirmasi" dan tidak diisi dengan asumsi.

## Ketentuan dan batas analisis

- Versi aplikasi tetap 21 / "3.6.0"; tidak ada berkas proyek yang diubah selama analisis.
- Sumber: zip `4af4ae69-simlab-tkj-dec-14-2026-6-04-47-pm.zip`. Semua temuan berasal dari pembacaan kode, bukan hasil kompilasi atau uji; tidak ada yang dijalankan di lingkungan ini.
- Jawaban Bapak dipakai apa adanya. Yang tidak bisa dipastikan dari kode atau belum dijawab ditandai **Belum diputuskan**.

## Keputusan Bapak

| Butir | Keputusan |
| --- | --- |
| 1. Scan QR lab dari Dashboard | Pilihan aksi: Booking lab, Jadwal & KBM lab, Inventaris lab |
| 1. Bagian "Aksi Cepat" Dashboard | Dihapus seluruhnya; tersisa FAB scan QR dan drop-down; kartu Analitik dan KBM tetap |
| 2. Kode BHP kembar di lab yang sama | Akhiran angka otomatis, contoh BHP-RJ45-2 |
| 2. Master kategori | Terpisah untuk Inventaris (Aset), Bahan Habis Pakai, dan Pengajuan (kategori item); dikelola Creator Web permanen |
| 3. Rentang laporan Booking Lab | Pilih semester (Ganjil/Genap) atau atur tanggal sendiri, maksimal 6 bulan |
| 3. Penanda "tanpa KBM" per rentang tanggal | Berlaku untuk seluruh sekolah, per jurusan, dan per lab |
| 5. Kartu Perlu Perbaikan (3 vs 2) | Dianggap sudah benar; tidak dikerjakan sebagai bug |
| 6. Persetujuan Pengajuan | Diatur per jurusan: wajib Kepala Lab dan Kaprog, salah satu, atau tanpa persetujuan |
| 6. Mode tanpa persetujuan | Langsung final, tanpa penyaringan Creator Web |
| 6. Auto-lolos 24 jam | Creator Web tidak menyaring pengajuan berstatus Disetujui lebih dari 24 jam, lalu otomatis Tersaring |
| 6. Backend yang aktif | Vercel push backend aktif; Firebase Functions sudah di-deploy |
| 7. Isi laporan bulanan Maintenance | Tugas selesai di bulan itu, tugas terjadwal/lewat jadwal, catatan teknisi per tugas, ringkasan jumlah per status dan jenis |
| 8. Daftar Cetak Laporan | Inventaris, Pengajuan, Maintenance, Booking Lab, Peminjaman Alat, Laporan Kerusakan, Bahan Habis Pakai, Stock Opname, Logbook Shift; dokumen gabungan keluar dalam PDF dan DOCX |
| 9. Yang belum sesuai di Maintenance dan Stock Opname | Tombol Ekspor di toolbar, speed-dial/FAB, chip filter dan kartu statistik |
| 9. Drop-down speed-dial | Hanya untuk menu yang punya aksi tambahan (laporan, QR, dll.); menu tanpa aksi tambahan tanpa drop-down |

## Urutan pengerjaan

Urutan mengikuti ketergantungan antar butir; tiap fase bisa dikerjakan dan diuji terpisah.

1. **Fondasi bersama.** Kerangka layout daftar yang reusable dan speed-dial generik (butir 9), serta master kategori berjenis (butir 2). Layar lain bergantung pada fase ini.
2. **Penyeragaman layar.** Bahan Habis Pakai, Logbook Shift, Maintenance, Stock Opname; speed-dial di Peminjaman Alat; pengecekan ulang Lab Booking dan Laporan Kerusakan (butir 2, 4, 9).
3. **Dashboard dan scan QR global** (butir 1).
4. **Riwayat Booking dan penanda tanpa KBM** (butir 3).
5. **Persetujuan Pengajuan per jurusan dan auto-lolos 24 jam** (butir 6). Menyentuh aturan Firestore dan backend.
6. **Laporan resmi baru dan Cetak Laporan gabungan** (butir 7, 8). Bergantung pada fase 2 dan 4.
7. **Audit kartu statistik semua menu** (butir 5). Bisa berjalan paralel dengan fase mana pun.

## Rencana per butir

### 1. Dashboard dan scan QR global

**Kondisi saat ini (terbaca di kode)**

- Dashboard punya bagian "Aksi Cepat" berisi tombol Booking Lab, Pinjam Alat, Jadwal, Scan QR, Opname dan Maintenance (sesuai hak akses), Bahan Habis Pakai, dan Logbook Shift. Scan QR memanggil `onOpenQrScanner`.
- `QrCodeUtils.kt` mengenali 3 jenis payload: aset (`SIMLAB:AST`), lab (`SIMLAB:LAB`), dokumen (`SIMLAB:DOC` atau kode `SLV-`).
- Scan global (`QrScannerSheet.kt`, dipasang dari `SimlabAppShell.kt`) hanya mengenali aset (lembar aksi: pinjam, lapor kerusakan, jadwalkan maintenance, detail, timeline) dan dokumen (verifikasi). QR lab baru dikenali di dalam Lab Booking lewat `LabRoomQrScannerDialog`.
- `SimlabSpeedDialFab.kt` sudah reusable, tetapi baru dipakai `InventoryScreen` dan `LabBookingScreen`.

**Perubahan**

- Scan QR menjadi FAB bulat di pojok kanan bawah, di atas navigasi, seperti tombol tambah Inventaris. Aksi lain pindah ke drop-down ke atas dengan komponen speed-dial yang sama dan tetap mengikuti hak akses seperti tombol sekarang.
- Bagian "Aksi Cepat" dihapus; kartu Analitik dan KBM tetap.
- Scan global mengenali QR lab dan menampilkan pilihan Booking lab, Jadwal & KBM lab, Inventaris lab; tiap pilihan membuka menu tujuan dengan lab terpilih.

**Belum diverifikasi:** apakah menu Booking, Jadwal, dan Inventaris sudah bisa menerima lab awal dari luar layar. Dicek saat implementasi.

**Berkas terdampak:** `DashboardScreen.kt`, `QrScannerSheet.kt`, `QrCodeUtils.kt`, `SimlabAppShell.kt`, `SimlabNavRouter.kt`, `SimlabSpeedDialFab.kt`.

### 2. Bahan Habis Pakai dan master kategori

**Kondisi saat ini**

- `ConsumableItem` menyimpan kode, nama, kategori (teks bebas, bawaan "Kabel & Konektor"), satuan, stok, dan stok minimum. Dialog tambah/ubah (`ConsumableDialogs.kt`) meminta kode manual (otomatis huruf besar) dan kategori teks bebas.
- `ConsumableRepository.saveConsumable` menolak kode yang sama dan nama yang sama dalam 1 lab. Daftar dimuat dengan batas 300 dokumen.
- Kategori disimpan di satu koleksi `asset_categories` tanpa penanda jenis dan dikelola lewat `CategoriesManagementScreen.kt`. Kategori item Pengajuan juga teks bebas.
- `ConsumablesScreen` belum memakai header toolbar, mode fokus, maupun toggle tabel/kartu; ia punya tombol XLSX sendiri.

**Perubahan**

- Kode terisi otomatis dari nama dengan awalan BHP- dan huruf besar (rj45 menjadi BHP-RJ45), tetap bisa diubah manual. Jika kode sudah ada di lab yang sama, ditambah akhiran angka otomatis (BHP-RJ45-2).
- Kategori menjadi dropdown dari master data. Master punya jenis Inventaris (Aset), Bahan Habis Pakai, dan Pengajuan (kategori item); menu Manajemen Kategori memisahkan ketiganya dan hanya Creator Web permanen yang mengelola.
- Layar BHP mengikuti layout Inventaris (butir 9): Ekspor Excel di toolbar bersama sort/filter, mode fokus, tabel/kartu.

**Belum diputuskan:** pertanyaan 1 dan 2 di bagian "Perlu konfirmasi".

**Berkas terdampak:** `ConsumableDialogs.kt`, `ConsumableRepository.kt`, `LabOperationsModels.kt`, `ConsumablesScreen.kt`, `CategoriesManagementScreen.kt`, `CategoryRepository.kt`, form Pengajuan, `firestore.rules`.

### 3. Lab Booking: riwayat dan penanda tanpa KBM

**Kondisi saat ini**

- Status booking: Menunggu, Disetujui, Ditolak, Selesai, Dibatalkan; `archivedAt` terisi saat selesai atau ditolak. Pencarian kata retensi/cleanup/purge di aplikasi, Vercel backend, dan Firebase Functions tidak menemukan penghapusan data booking, jadi data tetap tersimpan.
- Aplikasi membaca booking urut `createdAt` terbaru dengan batas 500 dokumen per lab (`BookingRepository.scopedBookingsFlow`). Laporan 6 bulan bisa terpotong jika jumlah booking melewati batas itu.
- KBM tetap disimpan sebagai template mingguan (`bookingType = KBM_TETAP` atau `isRecurringKBM`, `dayOfWeek`, `lessonHour`), bukan per tanggal.
- `ScheduleTimeUtils.resolveEffectiveDaySchedule` menghitung KBM per tanggal dengan memperhitungkan hari kerja, jam operasional, dan kegiatan sehari penuh. Hari Libur Lab (`operationalPolicy.holidays`) tidak dipakai di sana.
- `AnalyticsCalculator` menghitung template KBM satu kali, tanpa tanggal.

**Perubahan**

- Laporan riwayat memuat semua penggunaan lab dalam rentang terpilih: booking kegiatan dan KBM tetap yang diuraikan per tanggal. Rentang dipilih per semester (Ganjil/Genap) atau tanggal bebas, maksimal 6 bulan.
- Penanda "tanpa KBM" untuk rentang tanggal (raport atau event) dengan cakupan seluruh sekolah, per jurusan, atau per lab. Penanda disimpan terpisah dari jadwal sehingga data KBM tidak dihapus; KBM pada tanggal bertanda tidak masuk laporan.
- Pembacaan data untuk laporan memakai rentang tanggal, bukan batas 500 terbaru.

**Belum diputuskan:** pertanyaan 3 dan 4 di bagian "Perlu konfirmasi".

**Berkas terdampak:** `BookingRepository.kt`, `LabBooking.kt`, `ScheduleTimeUtils.kt`, `AnalyticsCalculator.kt`, `SystemPolicyModels.kt`, `ExcelExportHelper.kt`, `firestore.rules`, indeks Firestore.

### 4. Peminjaman Alat: drop-down dan scan QR aset

**Kondisi saat ini:** `EquipmentLoanScreen` sudah memakai header toolbar, mode fokus, toggle tabel/kartu, sort, dan chip Ekspor; belum punya speed-dial.

**Perubahan**

- Tambah drop-down speed-dial ke atas seperti Inventaris dengan menu Scan QR aset. Scan global sudah punya aksi "pinjam" untuk QR aset.
- Aksi tambahan lain mengikuti aturan Bapak (lihat butir 9).

**Belum diverifikasi:** apakah dialog peminjaman (`EquipmentLoanCreateDialog.kt`) bisa dibuka dengan aset terisi dari hasil scan.

**Berkas terdampak:** `EquipmentLoanScreen.kt`, `SimlabSpeedDialFab.kt`, `QrScannerSheet.kt`, `EquipmentLoanCreateDialog.kt`.

### 5. Sinkron kartu statistik di semua menu

Kasus Perlu Perbaikan 3 vs 2 di Inventaris dianggap sudah benar dan tidak dikerjakan. Yang tetap dikerjakan: audit kartu di menu lain. Kartu statistik (`SimlabMiniStatItem`) ada di 16 layar; temuan di bawah baru dari 7 layar ditambah Dashboard dan Inventaris, dibaca statis dan belum diuji.

| Kartu / area | Rumus atau perilaku saat ini | Catatan audit |
| --- | --- | --- |
| Peminjaman Alat: Dipinjam | Hanya status BORROWED | Inventaris dan Dashboard menghitung BORROWED, OVERDUE, dan PARTIALLY\_RETURNED sebagai pinjaman aktif. PARTIALLY\_RETURNED tidak masuk kartu mana pun di layar Peminjaman. |
| Laporan Kerusakan: Menunggu, Dalam Perbaikan, Selesai | PENDING; IN\_REPAIR + VERIFIED; RESOLVED | Status REJECTED tidak punya kartu. Data dimuat dengan batas 500 laporan. |
| Peminjaman Alat dan Lab Booking | Dihitung dari aliran data berbatas 500 dokumen | Kartu hanya sesuai selama jumlah data di bawah batas. |
| Bahan Habis Pakai | Total, stok rendah, habis, log | Data dimuat dengan batas 300 item. |
| Dashboard: total aset dan barang dipinjam | Jumlah unit (`totalStock`) dan jumlah kuantitas pinjaman aktif | Satuannya unit, sedangkan kartu Inventaris menampilkan jumlah aset dan unit terpisah. |
| Registry Workstation ke aset | `upsertWorkstation` membuang hasil `syncWorkstationsToParentAsset` (`WorkstationRepository.kt`, sekitar baris 135) | Kegagalan sinkron tidak terlihat. Dicatat sebagai temuan audit. |

**Perubahan:** tiap kartu dibandingkan dengan sumber kebenarannya (untuk aset: `AssetStockPolicy`) dan hasilnya dilaporkan per kartu. Temuan yang butuh perubahan definisi menunggu keputusan Bapak (pertanyaan 5).

### 6. Pengajuan: persetujuan per jurusan dan auto-lolos 24 jam

**Kondisi saat ini**

- `ProcurementWorkflow`: dua tahap persetujuan (Kepala Lab, Kaprog). Setelah keduanya setuju, status menjadi Disetujui. Creator Web permanen tidak bisa menyetujui; ia hanya menyaring pengajuan Disetujui menjadi Tersaring.
- Aturan Firestore `procurement_requests` (`procCanUpdate`) mengatur perubahan status.
- Pengaturan sistem tersimpan di dokumen `system_config` (`operational_policy`, `numbering_qr_policy`, `maintenance_mode`, `report_signatory`). Belum ada pengaturan persetujuan.
- Vercel push backend punya satu cron, `0 17 * * *` (sekali sehari, 17:00 UTC), pada `/api/access-requests`. Firebase Functions saat ini hanya berisi `dispatchLabNotificationFcm`, yang berjalan saat dokumen notifikasi dibuat.

**Perubahan**

- Di System Settings, pengaturan per jurusan dengan 3 mode: wajib Kepala Lab dan Kaprog, salah satu, atau tanpa persetujuan. Mode tanpa persetujuan langsung final tanpa penyaringan Creator Web.
- Switch auto-lolos: pengajuan berstatus Disetujui yang tidak disaring Creator Web lebih dari 24 jam otomatis menjadi Tersaring.
- Alur di layar, `ProcurementWorkflow`, dan aturan Firestore mengikuti mode jurusan pengaju.
- Auto-lolos harus berjalan di server karena aplikasi tidak bisa bertindak saat perangkat mati. Mekanismenya belum diputuskan; fakta pembandingnya: cron Vercel yang ada hanya sekali sehari sehingga batas 24 jam diperiksa sehari sekali, dan Firebase Functions yang ada belum punya fungsi terjadwal.

**Belum diputuskan:** pertanyaan 6, 7, dan 8.

**Berkas terdampak:** `ProcurementWorkflow.kt`, `ProcurementScreen.kt`, `ProcurementDetailDialog.kt`, `SystemSettingsScreen.kt`, `SystemPoliciesRepository.kt`, `SystemPolicyModels.kt`, `firestore.rules`, `vercel-push-backend` atau `firebase-functions`.

### 7. Maintenance: laporan bulanan dan layout

**Kondisi saat ini**

- `MaintenanceTask` menyimpan judul, jenis (rutin, kalibrasi, pembersihan, cek ulang kerusakan), interval, jadwal, tanggal selesai, status (Terjadwal, Lewat Jadwal, Selesai, Dibatalkan), catatan teknisi, unit tertentu, dan opsi menerapkan kondisi ke aset.
- `MaintenanceScreen` sudah memakai header toolbar, mode fokus, toggle tabel/kartu, dan sort; belum ada chip Ekspor di toolbar maupun speed-dial.
- Data Maintenance hanya muncul di Excel sebagai satu sheet di `exportGlobalWorkbook`. Laporan resmi PDF/DOCX baru ada untuk Inventaris dan Pengajuan.

**Perubahan**

- Laporan resmi bulanan Maintenance dengan pilihan bulan dan tahun. Isinya: tugas selesai di bulan itu, tugas terjadwal atau lewat jadwal, catatan teknisi per tugas, dan ringkasan jumlah per status dan jenis. Pola dokumennya mengikuti laporan Inventaris (kop, penandatangan, kode verifikasi).
- Ekspor Excel Maintenance tersendiri lewat chip Ekspor di toolbar.
- Layout mengikuti Inventaris: chip Ekspor, speed-dial, chip filter, dan kartu statistik (butir 9).

**Belum diputuskan:** pertanyaan 9.

**Berkas terdampak:** `MaintenanceScreen.kt`, `MaintenanceRepository.kt`, `MaintenanceModels.kt`, `ExcelExportHelper.kt`, builder laporan baru di paket `report`, `PrintReportDialog.kt`.

### 8. Cetak Laporan: pilih laporan atau cetak semua

**Kondisi saat ini**

- `ReportType` hanya berisi INVENTORY dan PROCUREMENT; format PDF atau DOCX; satu laporan per cetak (`OfficialReportsScreen.kt`, `PrintReportDialog.kt`). Pembuat dokumen yang ada: `InventoryReportBuilder` dan `ProcurementReportBuilder`.
- Aturan `report_verifications` hanya menerima `reportType` INVENTORY dan PROCUREMENT.
- Stock Opname punya ekspor Excel "Berita Acara" sendiri (`exportStockOpnameReport`), bukan lewat mesin laporan PDF/DOCX.

**Perubahan**

- Daftar 9 laporan: Inventaris, Pengajuan, Maintenance, Booking Lab, Peminjaman Alat, Laporan Kerusakan, Bahan Habis Pakai, Stock Opname, Logbook Shift. Tujuh laporan baru memakai mesin laporan yang sama dengan builder baru.
- Bapak bisa memilih satu atau beberapa laporan, atau semuanya dalam 1 dokumen. Dokumen gabungan tersedia dalam PDF dan DOCX.
- Aturan verifikasi dokumen diperluas ke jenis laporan baru, lalu dipublikasikan ulang.

**Belum diputuskan:** pertanyaan 9 dan 10.

**Berkas terdampak:** `ReportModels.kt`, builder laporan baru, `PdfReportRenderer.kt`, `DocxReportWriter.kt`, `PrintReportDialog.kt`, `OfficialReportsScreen.kt`, `firestore.rules`.

### 9. Layout reusable untuk semua tabel dan kartu

Hasil cek kode terhadap penilaian Bapak. Kartu statistik (`SimlabUniformStatGrid` / `SimlabMiniStatItem`) dan bar pencarian bersama sudah dipakai di kedelapan layar; yang berbeda ada di toolbar dan speed-dial.

| Menu | Header toolbar | Mode fokus | Tabel/Kartu | Sort | Chip Ekspor | Speed-dial | Penilaian Bapak |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Inventaris (acuan) | ada | ada | ada | ada | ada | ada | acuan |
| Lab Booking | ada | ada | ada | ada | ada | ada | sudah sesuai |
| Peminjaman Alat | ada | ada | ada | ada | ada | tidak ada | sudah sesuai |
| Laporan Kerusakan | ada | ada | ada | ada | ada | tidak ada | sudah sesuai |
| Stock Opname | ada | ada | ada | ada | tidak ada (tombol "Ekspor Berita Acara" sendiri) | tidak ada | belum sesuai |
| Maintenance | ada | ada | ada | ada | tidak ada | tidak ada | belum sesuai |
| Bahan Habis Pakai | tidak ada | tidak ada | tidak ada | tidak ada | tidak ada (tombol XLSX sendiri) | tidak ada | belum sesuai |
| Logbook Shift | tidak ada | tidak ada | tidak ada | tidak ada | tidak ada | tidak ada | belum sesuai |

Penilaian Bapak untuk Lab Booking, Peminjaman Alat, dan Laporan Kerusakan benar pada layout inti; yang kurang di dua menu terakhir adalah speed-dial. Penilaian untuk Stock Opname, Maintenance, Bahan Habis Pakai, dan Logbook Shift juga cocok dengan hasil cek.

**Perubahan**

- Satu kerangka layar daftar yang reusable dan bisa dikustomisasi per layar lewat parameter atau slot: header halaman, kartu statistik, pencarian dan filter, toolbar (sort, Ekspor, fokus, toggle tabel/kartu), konten tabel atau kartu, dialog fokus, speed-dial, dan dialog ekspor. Kerangka dibangun dari komponen yang sudah ada di `SimlabTableComponents.kt` dan `SimlabSpeedDialFab.kt`.
- Diterapkan ke 7 menu; tiga menu "sudah sesuai" ikut dipasang agar benar-benar memakai kerangka yang sama.
- Speed-dial hanya dipasang pada menu yang punya aksi tambahan (laporan, QR, dll.). Penerapan aturan Bapak per menu:

| Menu | Aksi di drop-down |
| --- | --- |
| Dashboard | FAB utama Scan QR; drop-down: Booking Lab, Pinjam Alat, Jadwal, Opname dan Maintenance (sesuai hak akses), Bahan Habis Pakai, Logbook Shift |
| Inventaris | Scan QR, Label QR, Laporan, Kategori (sudah ada) |
| Lab Booking | QR Lab (sudah ada); Laporan jika dihitung sebagai aksi tambahan |
| Peminjaman Alat | Scan QR aset; Laporan jika dihitung |
| Laporan Kerusakan, Stock Opname, Maintenance, Bahan Habis Pakai, Logbook Shift | Laporan jika dihitung; jika tidak, tanpa drop-down |

- Tes Compose yang sudah ada (`ScreensComposeRenderTest`, `SimlabFocusTableDialogTest`) dan test tag seperti `btn_sort_inventory` tetap harus lulus di CI.

**Belum diputuskan:** pertanyaan 11.

**Berkas terdampak:** `SimlabTableComponents.kt`, `SimlabSpeedDialFab.kt`, kerangka layar baru, dan 8 layar di tabel di atas.

## Perlu konfirmasi

Butir berikut belum dijawab dan tidak diisi dengan asumsi. Tiap jawaban menentukan bentuk akhir fase yang terkait.

| No | Butir | Pertanyaan | Fakta di kode |
| --- | --- | --- | --- |
| 1 | 2 | Bagaimana aturan kode otomatis untuk nama beberapa kata, misalnya "Kabel UTP Cat6" atau nama dengan angka dan simbol? | Kode sekarang diketik manual tanpa aturan; contoh yang ada hanya BHP-RJ45. |
| 2 | 2 | Kategori BHP lama (teks bebas) dan dokumen kategori yang sudah ada tanpa jenis dipetakan ke jenis apa? | `asset_categories` belum punya penanda jenis; BHP dan Pengajuan menyimpan kategori sebagai teks. |
| 3 | 3 | Di mana tombol penanda "tanpa KBM" ditaruh (Kebijakan Pinjam & Libur Lab, Jadwal, atau Lab Booking), siapa yang boleh mengaturnya, dan apakah tanggal bertanda juga menyembunyikan KBM di tampilan Jadwal atau hanya dari laporan? | Hari Libur Lab sudah ada di Kebijakan, tetapi tidak memengaruhi tampilan KBM. |
| 4 | 3 | Berapa perkiraan jumlah booking non-KBM per lab dalam satu semester? | Pembacaan sekarang dibatasi 500 dokumen terbaru per lab. |
| 5 | 5 | Kartu "Dipinjam" di Peminjaman Alat: apakah Sebagian Dikembalikan dan Terlambat ikut dihitung? Dan temuan audit lain: diubah atau dibiarkan? | Kartu memakai BORROWED saja; Inventaris dan Dashboard memakai definisi pinjaman aktif yang lebih luas. |
| 6 | 6 | Pada mode "salah satu": jika satu pihak menyetujui dan satu menolak, hasilnya apa? Dan bagaimana nasib pengajuan yang sedang berjalan saat mode jurusan diubah? | Alur sekarang tetap dua tahap; belum ada konsep mode. |
| 7 | 6 | Mekanisme server untuk auto-lolos 24 jam: cron Vercel yang ada, atau fungsi terjadwal baru di Firebase Functions? | Cron Vercel berjalan sekali sehari; Firebase Functions belum punya fungsi terjadwal. |
| 8 | 6 | Apakah auto-lolos dicatat di Audit Trail sebagai tindakan sistem? | Layar Audit Trail sudah ada. |
| 9 | 7, 8 | Siapa penandatangan tiap laporan baru: Pengelola, Kepala Lab, dan Kaprog seperti Inventaris, atau berbeda per laporan? | Penandatangan Inventaris dan Pengajuan diatur lewat pengaturan tanda tangan laporan. |
| 10 | 8 | Dokumen gabungan: satu kode verifikasi untuk seluruh dokumen atau satu per laporan, dan apakah periode serta lab berlaku sama untuk semua bagian atau dipilih per laporan? | Tiap laporan punya periode berbeda (bulanan, semester, per tanggal); kode verifikasi sekarang satu per dokumen. |
| 11 | 9 | Apakah aksi "Laporan" dihitung sebagai aksi tambahan speed-dial? Jika ya, semua menu punya drop-down karena 9 laporan masuk Cetak Laporan. | Aturan Bapak: drop-down hanya bila ada aksi tambahan seperti laporan atau QR. |

## Dampak ke aturan dan indeks Firestore

| Area | Perubahan | Catatan |
| --- | --- | --- |
| `asset_categories` | Tambah penanda jenis dan validasi di aturan | Dokumen lama perlu nilai jenis (pertanyaan 2). |
| Pengaturan persetujuan per jurusan | Dokumen baru di `system_config` | Aturan `procurement_requests` perlu membaca pengaturan ini. |
| Penanda tanpa KBM | Data baru di Firestore | Aturan tulis mengikuti cakupan sekolah, jurusan, atau lab. |
| `lab_bookings` | Kueri berdasarkan rentang tanggal | Kebutuhan indeks komposit dicek saat implementasi. |
| `report_verifications` | `reportType` diperluas ke 7 jenis baru | Sekarang hanya INVENTORY dan PROCUREMENT. |
| Publikasi | Aturan dan indeks baru harus dipublikasikan ulang di Firebase Console sebelum dicoba | Seperti kasus PERMISSION\_DENIED saat rules v3.5.0 belum dipublikasikan. |
