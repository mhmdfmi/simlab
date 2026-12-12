# Peta data laporan SIMLAB (Inventaris & Pengajuan)

Dasar: source v11 (3.4.4), dibaca statis. Belum ada yang di-compile atau dijalankan.

## 1. Sumber data tiap bagian laporan

| Bagian laporan | Field / koleksi di aplikasi | Catatan |
|---|---|---|
| Kop: nama sekolah, NPSN, alamat, telp, email, logo | `system_config/general_info` (`schoolName`, `npsn`, `schoolAddress`, `schoolPhone`, `schoolEmail`), logo di `system_config/branding` (`schoolLogoBase64`) | Bisa dibaca semua pengguna yang tidak diblokir |
| Tahun ajaran / semester | `general_info.academicYear`, `semester` | |
| Kota di baris tanggal | `system_config/report_signatory.signLocationCity` | Sekarang "Cileungsi, Kab. Bogor"; untuk surat pakai bagian sebelum koma |
| Lab: nama, kode, lokasi | `labs/{kode}`: `name`, `code`, `location`, `majorId`, `majorCode` | ID lab = kode (mis. `TKJ2`) |
| Program keahlian | `school_majors.name` lewat `Lab.majorId` | |
| Pengelola Lab | `Lab.picName` (teks bebas) | `Lab.picUserId` ada di model tapi belum dipakai di form |
| Nomor dokumen | dibuat sistem: `NNN/INV/{kodeLab}/{bulan romawi}/{tahun}` | Perlu penghitung per lab per bulan |
| Tabel aset | `assets` (filter `labId`): `categoryName`, `name`, `brand`, `model`, `code`, `totalStock`, hitungan efektif `effectiveGoodCount()`, `effectiveMinorDamageCount()`, `effectiveHeavyDamageCount()`, `effectiveLostCount()` (bukan field mentah, supaya aset lama tetap benar), `notes` | Satu dokumen aset = satu merek/model |
| Kondisi | Baik / Rusak Ringan / Rusak Berat / Hilang | Dokumen referensi hanya Baik/Rusak (di contoh, "Rusak" ditaruh di Rusak Berat) |
| Dapat dipakai | `Asset.usableUnits()` = Baik + Rusak Ringan | |
| Bahan habis pakai | `consumables`: `code`, `name`, `category`, `unit`, `currentStock`, `minStock`, `notes` | Menipis = `currentStock <= minStock`; Habis = `currentStock <= 0` |
| Lampiran unit | `asset_workstations`: `unitLabel`, `assetCode`, `assetName`, `serialNumber`, `specsSummary`, `condition`, `lastMaintenanceAtMs` | Relasi lewat `assetId` |
| Pengajuan: isi | `procurement_requests`: `requestNo`, `labName`, `majorCode`, `title`, `reason`, `priority`, `neededBy`, `status`, `submittedAt`, `revisionCount`, `createdByName`, `createdByRole` | Label Indonesia mengikuti `SimlabStrings` (Rendah/Normal/Tinggi/Mendesak; "Disaring Creator", dst.) |
| Pengajuan: barang | `items[]`: `name`, `itemType` (Alat/Bahan), `category`, `quantity`, `unit`, `estUnitPrice`, `specification` | Subtotal = `quantity` x `estUnitPrice` |
| Pengajuan: keputusan per barang | `itemDecisions[indeks]` = `ACCEPTED` / `REJECTED` + `note` | Total disetujui hanya menghitung yang `ACCEPTED` |
| Pengajuan: riwayat | `approvals.kepalaLab`, `approvals.kaprog`, `creatorReview` (`state`, `byName`, `byRole`, `at`, `note`) | |

## 2. Penandatangan: sumber nama, NIP, tanda tangan

| Penandatangan | Nama | NIP/NBM | Gambar TTD |
|---|---|---|---|
| Pengelola Lab | Inventaris: `Lab.picName`. Pengajuan: `createdByName` | cari di `school_personnel` (`name`, `nip`) | **belum ada** |
| Kepala Lab | Inventaris: `report_signatory.headOfLabName`. Pengajuan: `approvals.kepalaLab.byName` | `report_signatory.headOfLabNip` | **belum ada** |
| Kaprog | Pengajuan: `approvals.kaprog.byName`. Inventaris: **belum ada sumbernya** | cari di `school_personnel` | **belum ada** |

Kendala akses yang menentukan desain:
- `users` hanya bisa dibaca pemiliknya dan Creator (`firestore.rules:254-264`). Staf, Kepala Lab, dan Kaprog tidak bisa membaca NIP orang lain dari profil.
- `school_personnel` bisa dibaca semua pengguna aktif, tetapi hanya Creator yang boleh mengisi (`firestore.rules:787-790`). Ini jalur paling masuk akal untuk NIP.
- `report_signatory` hanya memuat satu orang (Kepala Lab) dan hanya Creator yang boleh mengubahnya (`firestore.rules:485-488`).

Yang perlu ditambahkan:
1. Penandatangan Kaprog per jurusan (mis. `report_signatory.kaprogByMajor` atau tautan jurusan ke `school_personnel`).
2. Tautan penandatangan ke `school_personnel` (simpan `personnelId`, bukan hanya nama) agar NIP tidak salah cari.
3. Gambar tanda tangan per penandatangan, di dokumen terpisah dengan aturan baca ketat (hanya peran yang boleh mencetak laporan). Ukuran dibatasi, mirip batas logo 750 KB tetapi jauh lebih kecil.
4. Pada pengajuan, catat NIP dan jabatan ke tahap persetujuan saat ACC (snapshot), supaya laporan lama tidak berubah bila pejabat berganti.

## 3. Aturan laporan (usulan)
- Total baris induk dihitung dari rincian merek/model, bukan diketik.
- Aset berstatus `DISPOSED` dan data `isDummyData` tidak dihitung.
- Catatan yang sama di semua rincian tampil sekali di baris induk.
- Tiap penandatangan punya switch sendiri. Bila aktif, pilih Manual atau Digital. Urutan tetap: Pengelola Lab, Kepala Lab, Kaprog. Bila semua mati, blok tanda tangan tidak dicetak.
- Digital tanpa gambar tersimpan: dicetak sebagai Manual, disertai peringatan di dialog.
- Pengajuan: bila pemohon sendiri Kepala Lab atau Kaprog, tahap perannya sudah otomatis disetujui (aturan yang sudah ada). Tanda tangannya tidak boleh dobel.
- Laporan pengajuan boleh dicetak di status mana pun, tetapi kolom Keputusan hanya terisi setelah status "Disaring Creator".

## 4. Ada di dokumen referensi, tidak ada di aplikasi
- Pengajuan: kolom Keterangan per barang dan tautan marketplace (model hanya punya `specification`). Karena itu keduanya tidak ada di contoh v2.
- Aset: tahun perolehan, harga, sumber dana, nomor seri, garansi.
- Pengajuan tidak punya status setelah `SCREENED` (dipesan / diterima).
