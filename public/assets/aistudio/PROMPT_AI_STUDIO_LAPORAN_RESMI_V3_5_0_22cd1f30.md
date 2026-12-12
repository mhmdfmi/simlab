# PROMPT AI STUDIO — v3.5.0: Laporan resmi siap cetak (Inventaris & Pengajuan) dengan tanda tangan yang bisa dihidupkan/dimatikan

> Basis kode: zip v11 (versionCode 19 / versionName 3.4.4, 11 Des 2026).
> Nomor baris diambil dari v11. Jika bergeser, cari dengan nama simbolnya.
> Belum dikompilasi atau dijalankan oleh penulis prompt ini. Semua perubahan harus diuji di CI.
> Lampirkan bersama prompt ini: `Contoh_Laporan_Inventaris_v2.pdf`, `Contoh_Laporan_Pengajuan_v2.pdf`, `Contoh_Varian_TTD_Switch.pdf`, `Mockup_Dialog_Cetak_Laporan.png`. Itu acuan visual. Jika lampiran tidak terbaca, spesifikasi di bagian 4 sudah cukup untuk membangun tampilannya.

## 1. Tujuan

Tambahkan menu **Cetak Laporan** yang menghasilkan dua dokumen resmi dari data yang sudah ada di aplikasi, dalam **PDF** dan **Word (.docx)**, bisa diunduh dan dibagikan:

1. **Laporan Inventaris Laboratorium** (satu lab): daftar aset, rekap kondisi, daftar bahan habis pakai (BHP), lampiran unit workstation (opsional).
2. **Formulir Pengajuan Alat & Bahan** (satu pengajuan `procurement_requests`).

Setiap dokumen punya blok tanda tangan untuk tiga penandatangan: **Pengelola Lab (Staf Lab)**, **Kepala Lab**, **Kaprog**. Masing-masing punya **switch** sendiri. Switch mati = penandatangan itu tidak dicetak. Switch hidup = pilih mode **Manual** (ruang kosong untuk tanda tangan basah) atau **Digital** (gambar tanda tangan tersimpan).

### Keputusan desain yang sudah diambil (jangan diubah tanpa alasan)

- **Pengelola Lab** = akun pengguna yang ditautkan Creator ke lab lewat `Lab.picUserId` (field sudah ada di `Lab.kt:23`, belum dipakai form). `Lab.picName` tetap ada sebagai cadangan teks.
- **Tanda tangan digital** digambar sendiri oleh pemiliknya di layar (menu Profil), disimpan di koleksi baru `report_signatures/{uid}`. Pemilik harus menyalakan izin "boleh dicetak pada laporan". Creator tidak mengunggah tanda tangan orang lain.
- **Nama dan NIP** penandatangan diambil dari snapshot teks yang disimpan di konfigurasi/dokumen (bukan dari profil pengguna lain). Alasannya: koleksi `users` hanya bisa dibaca pemilik dan Creator (`firestore.rules:254-264`), jadi Staf/Kepala Lab/Kaprog tidak bisa membaca NIP orang lain.

## 2. Larangan

1. JANGAN menambah library baru. PDF memakai `android.graphics.pdf.PdfDocument`, Word memakai penulis DOCX buatan sendiri berbasis `ZipOutputStream` (pola yang sama dengan `XlsxExportWriter`, `util/XlsxExportWriter.kt:14`).
2. JANGAN ubah `app/proguard-rules.pro` baris 18-23, `scripts/ci-smoke-release.sh`, langkah KVM/rules-test di `ci-release.yml`, dan JANGAN sentuh `firestore.rules.next`.
3. JANGAN longgarkan rules koleksi lain. Perubahan rules hanya: koleksi baru `report_signatures`, dan tidak ada yang lain (lihat bagian 6).
4. JANGAN simpan gambar tanda tangan di dokumen `users`, `procurement_requests`, `labs`, atau `system_config`. Hanya di `report_signatures`.
5. JANGAN menampilkan placeholder seperti "Nama Kepala Lab" pada dokumen asli. Data kosong dicetak sebagai titik-titik (lihat 5.4).
6. JANGAN menulis nama atau NIP palsu sebagai contoh di kode produksi. Data contoh hanya di test.
7. Teks UI lewat `SimlabStrings.pick(lang, id, en)`. **Isi dokumen laporan selalu Bahasa Indonesia**, apa pun bahasa aplikasi.
8. Hormati `LocalReduceMotion`. Semua switch dan kontrol punya semantics (role Switch, label).
9. Naikkan versi ke `versionCode = 20`, `versionName = "3.5.0"` di `app/build.gradle.kts:20-21`.

## 3. Struktur kerja (kerjakan berurutan, tiap fase harus compile)

- **Fase 1** Data: model, repository, rules, tanda tangan di Profil, konfigurasi Creator, snapshot NIP pada pengajuan.
- **Fase 2** Mesin laporan: model dokumen, dua builder, aturan isi, unit test.
- **Fase 3** Renderer: PDF dan DOCX dari model dokumen yang sama, unit test DOCX.
- **Fase 4** UI: menu Cetak Laporan, dialog dengan switch, titik masuk dari layar Inventaris dan detail Pengajuan, audit.
- **Fase 5** Versi, changelog, rules test, dokumen rollout.

## 4. Spesifikasi tampilan (acuan: file lampiran)

### 4.1 Umum

- Kertas A4. Inventaris **landscape** (lebar isi 25,7 cm). Pengajuan **portrait** (lebar isi 17,0 cm). Margin kiri/kanan 2,0 cm, atas 2,0 cm, bawah 1,8–2,0 cm.
- Font: Times New Roman di DOCX; di PDF pakai `Typeface.SERIF`. Ukuran: nama sekolah 15 pt tebal, baris unit 11 pt tebal, kontak 9 pt abu-abu `#555555`, judul 13 pt tebal, isi tabel 9,5 pt, info 10–10,5 pt, footer 7,5 pt abu-abu `#666666`.
- Warna: header tabel `#DCE3EE` (tebal, rata tengah); banner kategori `#8496B0` teks putih tebal; baris induk berisi rincian `#F3F6FA`; baris pengajuan ditolak `#F3F3F3` teks `#666666`; garis tabel hitam 0,5 pt.
- Baris header tabel diulang di setiap halaman. Baris tidak boleh terpotong antar halaman. Banner kategori selalu ikut baris pertama di bawahnya.
- Footer tiap halaman: kiri `Dicetak oleh {nama pengguna} melalui SIMLAB • {tgl jam WIB} • No. {nomor dokumen}`, kanan `Halaman X dari Y`, dengan garis tipis di atas `#9AA5B4`.
- Jangan cetak teks "CONTOH FORMAT" atau header ilustrasi. Itu hanya ada di file lampiran.

### 4.2 Kop surat (kedua dokumen)

Tabel 2 kolom tanpa garis: logo 2,1 cm di kiri (tinggi 2,1 cm), teks rata tengah di kanan:
1. `schoolName` (huruf kapital, 15 pt tebal)
2. `PROGRAM KEAHLIAN {SchoolMajor.name dalam huruf kapital}` (11 pt tebal)
3. `NPSN {npsn} • {schoolAddress} • Telp. {schoolPhone} • {schoolEmail}` (9 pt). Bagian yang kosong dibuang beserta pemisahnya.

Di bawahnya garis ganda hitam penuh lebar. Sumber: `system_config/general_info` (`SystemGeneralInfo`) dan logo `schoolLogoBase64` (sumber yang sama dengan `LabelPrintHelper.decodeBase64Bitmap`, `LabelPrintHelper.kt:63`). Bila logo kosong, kolom logo tidak dicetak dan teks tetap di tengah.

### 4.3 Laporan Inventaris (landscape)

Judul tengah tebal: `LAPORAN INVENTARIS LABORATORIUM` lalu baris kedua `{lab.name dalam huruf kapital}`.

Info 4 kolom tanpa garis (lebar cm: 4,4 / 8,0 / 3,6 / 9,7), label tebal, nilai didahului `: `:
- Nomor Dokumen | `INV/{labCode}/{yyyyMMdd}-{HHmm}` ; Laboratorium | `{lab.name} ({lab.code})`
- Tahun Ajaran / Semester | `{academicYear} – {semester}` ; Program Keahlian | `{majorName} ({majorCode})`
- Posisi Data | tanggal cetak, format `12 Desember 2026` ; Lokasi | `{lab.location}`
- Pengelola Lab | nama pengelola ; Ringkasan Aset | `{total} unit ({jenis} jenis) – Baik {n}, R. Ringan {n}, R. Berat {n}, Hilang {n}`

**A. DAFTAR ASET LABORATORIUM** (judul bagian 11 pt tebal). Kolom (cm): No 1,0 | Kode Aset 3,3 | Nama Barang / Merek-Model 7,2 | Jumlah 1,7 | Kondisi: Baik 1,5, Rusak Ringan 1,9, Rusak Berat 1,9, Hilang 1,5 | Keterangan 5,7. Header dua tingkat ("Kondisi" menggabung 4 kolom). Nilai 0 dicetak `-`.

Susunan baris:
1. Banner kategori (`Asset.categoryName` huruf kapital) menggabung semua kolom.
2. Kelompokkan aset berkategori sama menurut `name`. Bila satu `name` punya lebih dari satu aset, atau asetnya punya `brand`: cetak **baris induk** (bernomor urut per kategori, nama tebal, kolom Kode kosong, Jumlah dan kondisi = jumlah dari rincian, fill `#F3F6FA`), lalu **baris rincian** per aset (No kosong, Kode = `Asset.code`, nama `brand model` menjorok 0,45 cm). Bila hanya satu aset tanpa brand: satu baris biasa bernomor, kode terisi.
3. Keterangan: bila semua rincian satu induk punya `notes` yang sama, tampil sekali di baris induk dan dikosongkan di rincian. Selain itu tiap rincian menampilkan `notes`-nya sendiri.
4. Urutan: kategori, nama, brand, semuanya A–Z tanpa membedakan huruf besar/kecil.

Setelah tabel, satu baris catatan miring 8,5 pt: `Catatan: jumlah dan kondisi pada baris induk dihitung otomatis dari rincian merek/model. Aset berstatus Dihapus/Afkir tidak ikut dihitung.`

**REKAPITULASI KONDISI ASET**: kolom (cm) Kategori 6,9 | Jenis Barang 2,6 | Total Unit 2,6 | Baik 2,4 | Rusak Ringan 2,6 | Rusak Berat 2,6 | Hilang 2,4 | Dapat Dipakai (Baik + R. Ringan) 3,6. Satu baris per kategori, ditutup baris `TOTAL` (tebal, fill `#DCE3EE`). Kolom terakhir `{angka} ({persen 1 desimal, koma})`.

**B. DAFTAR BAHAN HABIS PAKAI (BHP)** (bagian ini ikut bila dicentang di dialog): kolom (cm) No 1,0 | Kode 3,4 | Nama Bahan 6,0 | Kategori 3,5 | Satuan 2,0 | Stok 2,0 | Stok Minimum 2,2 | Status 2,5 | Keterangan 3,1. Status: `Habis` bila `currentStock <= 0` (merah `#9B1C1C`), `Menipis` bila `currentStock <= minStock` (cokelat `#92400E`), selain itu `Aman` (hijau `#1B5E20`). Gunakan `ConsumableItem.isOutOfStock/isLowStock` (`LabOperationsModels.kt:80-84`). Catatan miring di bawahnya: `Status: Aman = stok di atas minimum; Menipis = stok sama dengan atau di bawah minimum; Habis = stok 0.`

**Blok tanda tangan** (lihat 4.5) setelah bagian B.

**LAMPIRAN A. DAFTAR UNIT WORKSTATION** (ikut bila dicentang): kolom (cm) No 1,0 | Label Unit 2,6 | Kode Aset 3,3 | Nama Aset 4,6 | No. Seri 3,2 | Spesifikasi 6,0 | Kondisi 2,5 | Perawatan Terakhir 2,5. Sumber `asset_workstations` (`WorkstationUnit`, `LabOperationsModels.kt:12-32`) milik lab itu. Urut `assetName` lalu `unitLabel` (urutan natural: PC-2 sebelum PC-10). Perawatan Terakhir dari `lastMaintenanceAtMs` (`-` bila 0). Lampiran dimulai tepat di bawah blok tanda tangan bila muat, bila tidak di halaman baru.

### 4.4 Formulir Pengajuan (portrait)

Judul tengah tebal: `FORMULIR PENGAJUAN ALAT DAN BAHAN LABORATORIUM`. Bila `status` bukan `APPROVED` atau `SCREENED`, tambah satu baris miring di bawah judul: `Dokumen ini belum final (status: {label status}).`

Info 4 kolom tanpa garis (cm: 3,5 / 6,1 / 3,7 / 3,7), 10 pt:
- Nomor Pengajuan | `requestNo` ; Tanggal Pengajuan | `submittedAt` (`08 Des 2026`; bila kosong `-`)
- Laboratorium | `{labName} ({labId})` ; Dibutuhkan Sebelum | `neededBy` (`08 Januari 2027`, atau `-`)
- Program Keahlian | `{majorName} ({majorCode})` ; Prioritas | label (Rendah/Normal/Tinggi/Mendesak)
- Pemohon | `{createdByName} ({label peran})` ; Status | label status
- Perihal | `title` (menggabung 3 kolom)
- Alasan | `reason` (menggabung 3 kolom; `-` bila kosong)

Label status, prioritas, jenis, keputusan, tahap: pakai fungsi `labelFor` yang sudah ada di `SimlabStrings.kt:~702-735` dengan bahasa Indonesia dipaksa (`AppLanguage.INDONESIAN`), bukan bahasa pengguna.

Tabel barang. Bila `status == SCREENED`, 7 kolom (cm): No 0,8 | Nama Barang 4,0 | Spesifikasi 3,2 | Jumlah 1,7 | Est. Harga Satuan (Rp) 2,2 | Subtotal (Rp) 2,4 | Keputusan 2,7. Bila bukan SCREENED, 6 kolom tanpa Keputusan: 0,8 | 4,9 | 3,9 | 1,9 | 2,7 | 2,8.
- Sel Nama: baris 1 `name`, baris 2 kecil abu-abu `{Alat|Bahan} • {category}`.
- Jumlah: `{quantity} {unit}`. Harga dan subtotal format ribuan titik (`1.350.000`), rata kanan. Subtotal = `quantity × estUnitPrice`.
- Keputusan (hanya SCREENED): `Diterima` hijau tebal atau `Ditolak` merah tebal, dan bila ada `note` di bawahnya miring kecil. Baris ditolak memakai fill dan warna teks abu-abu (4.1). Kunci `itemDecisions` adalah indeks item; item tanpa entri dianggap Diterima.
- Baris total: `Total estimasi diajukan` (semua item). Bila SCREENED, tambah baris tebal berfill `#DCE3EE`: `Total estimasi disetujui ({n} dari {m} item diterima)`.
- Di bawah tabel: `Terbilang (disetujui): {terbilang} rupiah` bila SCREENED, selain itu `Terbilang: ...` dari total diajukan. Kalimat diawali huruf kapital, isi miring.

**RIWAYAT PERSETUJUAN** (judul 10 pt tebal): kolom (cm) Tahap 3,6 | Pejabat 4,4 | Keputusan 2,4 | Waktu 3,6 | Catatan 3,0. Baris `ACC Kepala Lab`, `ACC Kaprog` (dari `approvals`), dan `Penyaringan Creator` hanya bila SCREENED (dari `creatorReview`, Catatan `{n} item diterima, {m} ditolak`). Tahap yang masih `PENDING` tampil `Menunggu` dengan Pejabat dan Waktu `-`. Pejabat = `{byName} ({label peran})`.

Judul riwayat, tabel riwayat, dan blok tanda tangan harus **tetap satu halaman** (kalau tidak muat di halaman itu, ketiganya pindah bersama ke halaman berikutnya).

### 4.5 Blok tanda tangan (kedua dokumen)

Urutan tetap kiri ke kanan: **Pengelola Lab → Kepala Lab → Kaprog**. Hanya penandatangan yang switch-nya hidup yang dicetak. Jumlah kolom = jumlah penandatangan aktif, kecuali bila hanya satu: ia menempati sepertiga kanan. Bila tidak ada yang aktif, blok tidak dicetak sama sekali.

Isi setiap kolom (rata tengah), dari atas:
1. Baris tanggal `{kota}, {tanggal panjang}` hanya di atas kolom paling kanan. `kota` = bagian sebelum koma pada `report_signatory.signLocationCity`.
2. Kata pengantar (kecil) lalu jabatan, rata bawah supaya jabatan sejajar:

| | Kata pengantar Inventaris | Kata pengantar Pengajuan | Jabatan |
|---|---|---|---|
| Pengelola | `Dibuat oleh,` | `Pemohon,` | `Pengelola Laboratorium,` |
| Kepala Lab | `Diperiksa oleh,` | `Menyetujui,` | `Kepala Laboratorium,` |
| Kaprog | `Mengetahui,` | `Menyetujui,` | `Kepala Program Jurusan {majorCode},` |

3. Ruang tanda tangan tinggi minimal 2,6 cm. Mode **Manual**: kosong. Mode **Digital**: gambar tanda tangan di tengah (lebar 3,4 cm, tinggi 1,7 cm, jaga rasio), dan di bawahnya teks 7 pt miring abu-abu `TTD elektronik • {waktu}` (waktu hanya pada Pengajuan, yaitu waktu keputusan tahap itu; pada Inventaris cukup `TTD elektronik`).
4. Nama tebal bergaris bawah, lalu `NIP/NBM. {nip}`.

Blok tidak boleh terpotong antar halaman.

## 5. Aturan isi dan data

### 5.1 Data inventaris (satu kali ambil, tanpa listener)

Tambahkan fungsi suspend baru yang memakai `.get().await()` (pola `InventoryRepository.kt:88`):
- `InventoryRepository.getAssetsForReport(labId): List<Asset>` → `whereEqualTo("labId", labId)`.
- `ConsumableRepository.getConsumablesForReport(labId): List<ConsumableItem>`.
- `WorkstationRepository.getUnitsForReport(labId): List<WorkstationUnit>`.

Filter di klien: buang `status == "DISPOSED"` (`AssetStatus.DISPOSED`, `Asset.kt:25`) dan `isDummyData == true`. Gunakan **hitungan efektif**: `effectiveGoodCount()`, `effectiveMinorDamageCount()`, `effectiveHeavyDamageCount()`, `effectiveLostCount()` (`Asset.kt:78-103`), supaya aset lama tanpa rincian kondisi tetap benar. Dapat Dipakai = `usableUnits()`. Jumlah = `totalStock`.

### 5.2 Penandatangan Inventaris

| Penandatangan | Nama | NIP | Jabatan tertulis | Akun untuk gambar TTD |
|---|---|---|---|---|
| Pengelola | `Lab.picName` | `Lab.picNip` (field baru) | `Lab.picPosition` (baru) atau default | `Lab.picUserId` |
| Kepala Lab | `report_signatory.headOfLabName` | `headOfLabNip` | `headOfLabTitle` | `headOfLabUid` (baru) |
| Kaprog | `report_signatory.kaprogSignatories[lab.majorId].name` | `.nip` | `.position` | `.uid` |

### 5.3 Penandatangan Pengajuan

| Penandatangan | Nama | NIP | Akun untuk gambar TTD | Syarat mode Digital |
|---|---|---|---|---|
| Pemohon (Pengelola) | `createdByName` | `createdByNip` (baru) | `createdBy` | `status != DRAFT` |
| Kepala Lab | tahap APPROVED: `approvals.kepalaLab.byName`; selain itu `headOfLabName` | `byNip` (baru) atau `headOfLabNip` | `approvals.kepalaLab.byUid` | `approvals.kepalaLab.state == APPROVED` |
| Kaprog | tahap APPROVED: `approvals.kaprog.byName`; selain itu `kaprogSignatories[majorId].name` | `byNip` atau `.nip` | `approvals.kaprog.byUid` | `approvals.kaprog.state == APPROVED` |

Jika pemohon sendiri adalah Kepala Lab atau Kaprog (tahapnya disetujui otomatis, aturan yang sudah ada), tanda tangannya tetap hanya muncul di kolom tahap perannya. Pada kolom Pemohon, bila `createdByRole` sama dengan peran kolom lain yang aktif, **jangan** cetak dua kali: nonaktifkan otomatis switch Pengelola dan beri keterangan di dialog ("Pemohon adalah Kepala Lab; tanda tangan tercetak di kolom Kepala Lab").

### 5.4 Fallback dan data kosong

- Mode Digital berubah menjadi Manual (dan dialog menampilkan peringatan per penandatangan) bila: akun tidak tertaut (uid kosong), dokumen `report_signatures/{uid}` tidak ada, `allowReportUse == false`, syarat mode Digital di 5.3 tidak terpenuhi, atau pembacaan gagal.
- Nama kosong dicetak `(................................)`. NIP kosong dicetak `NIP/NBM. ....................`.
- Tanda tangan digital adalah **gambar**, bukan tanda tangan elektronik tersertifikasi. Tulis satu kalimat itu di teks bantuan dialog.

### 5.5 Penomoran

- Inventaris: `INV/{labCode}/{yyyyMMdd}-{HHmm}` (zona WIB). Tanpa penghitung di Firestore pada versi ini.
- Pengajuan: `requestNo` yang ada.
- Nama file: `Laporan_Inventaris_{labCode}_{yyyyMMdd}.pdf|docx` dan `Formulir_Pengajuan_{requestNo}.pdf|docx`.

## 6. Data, model, dan rules (Fase 1)

### 6.1 Model baru dan perubahan model

`data/model/ReportSignature.kt` (anotasi sama seperti model lain: `@Keep`, `@IgnoreExtraProperties`):

```kotlin
data class ReportSignature(
    @DocumentId val id: String = "",
    val uid: String = "",
    val name: String = "",
    val nip: String = "",
    val role: String = "",
    val signatureBase64: String = "",   // PNG, maks 60 KB sebelum base64
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val allowReportUse: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
```

Perubahan lain:
- `Lab.kt:22-23`: tambah `picNip: String = ""`, `picPosition: String = ""`. Perbarui peta simpan di `LabRepository.kt` (sekitar baris 54-120, fungsi create dan update) agar menulis `picUserId`, `picName`, `picNip`, `picPosition`.
- `SystemReportSignatory` (`SystemPolicyModels.kt:79-87`): tambah `headOfLabUid: String = ""` dan `kaprogSignatories: Map<String, ReportSignatoryPerson> = emptyMap()` (kunci = `majorId`), dengan `data class ReportSignatoryPerson(val uid: String = "", val name: String = "", val nip: String = "", val position: String = "")`. Perbarui `SystemConfigRepository.observeReportSignatory` (baris 264-281), cache lokalnya, dan fungsi simpannya. Semua default harus menjaga perilaku label QR yang sudah berjalan.
- `ProcurementRequest.kt`: tambah `createdByNip: String = ""` dan `createdByPosition: String = ""` (blok field baris 109-138). Isi dari `actor.nipNim` dan `actor.position` di `ProcurementRepository.saveDraft` (baris 380) dan `submit/resubmit` (baris 564-568), termasuk peta simpan.
- `ProcurementStage` (`ProcurementRequest.kt:86-92`): tambah `byNip: String = ""` dan `byPosition: String = ""`. Perbarui `stageToMap` (`ProcurementRepository.kt:936-943`) dan pembentukan `decidedStage` di `decide()` (sekitar baris 620-630) dengan `actor.nipNim` dan `actor.position`. Tahap yang disetujui otomatis (peran sendiri) juga mengisi dua field ini. Dokumen lama tanpa field ini harus tetap terbaca (default kosong).

### 6.2 `ReportSignatureRepository` (baru, daftarkan di `SimlabRepositories.kt:37`)

- `suspend fun get(uid): ReportSignature?`
- `suspend fun save(uid, name, nip, role, pngBytes, widthPx, heightPx, allowReportUse): Result<Unit>` (tolak PNG > 60 KB, lebar > 600 px, tinggi > 300 px)
- `suspend fun setAllowReportUse(uid, allow): Result<Unit>`
- `suspend fun delete(uid): Result<Unit>`

### 6.3 `firestore.rules`

Tambahkan di dekat `labs` (sekitar baris 627), dengan helper bergaya sama seperti koleksi tetangga. **Verifikasi dulu** bahwa helper berikut ada dengan nama persis itu: `isSignedIn`, `isNotBanned`, `userExists`, `callerUserData`, `isUserRecordActiveApproved`, `isUserOperator`, `isNonPermMaintenanceReadOnly`, `isPermanentCreatorEmail`. Jika nama berbeda, pakai padanan yang sudah ada.

```
function isValidReportSignature(d, uid) {
  return d.keys().hasAll(['uid', 'signatureBase64', 'allowReportUse', 'updatedAt']) &&
    d.keys().hasOnly(['uid', 'name', 'nip', 'role', 'signatureBase64', 'allowReportUse', 'widthPx', 'heightPx', 'updatedAt']) &&
    d.uid == uid &&
    d.signatureBase64 is string && d.signatureBase64.size() >= 100 && d.signatureBase64.size() <= 90000 &&
    d.allowReportUse is bool &&
    (!('name' in d) || (d.name is string && d.name.size() <= 120)) &&
    (!('nip' in d) || (d.nip is string && d.nip.size() <= 50)) &&
    (!('role' in d) || (d.role is string && d.role.size() <= 40)) &&
    (!('widthPx' in d) || (d.widthPx is int && d.widthPx > 0 && d.widthPx <= 600)) &&
    (!('heightPx' in d) || (d.heightPx is int && d.heightPx > 0 && d.heightPx <= 300));
}

match /report_signatures/{uid} {
  allow get: if isSignedIn() && (
    request.auth.uid == uid || isPermanentCreatorEmail() || (
      isNotBanned() && userExists() &&
      isUserRecordActiveApproved(callerUserData()) &&
      isUserOperator(callerUserData())
    )
  );
  allow list: if false;
  allow create, update: if isSignedIn() && request.auth.uid == uid &&
    !isNonPermMaintenanceReadOnly() &&
    (isPermanentCreatorEmail() || (userExists() && isUserOperator(callerUserData()))) &&
    isValidReportSignature(request.resource.data, uid);
  allow delete: if isSignedIn() && (request.auth.uid == uid || isPermanentCreatorEmail());
}
```

Tidak ada perubahan rules untuk `procurement_requests`, `labs`, `system_config`: sudah diperiksa, `isValidProcurement` dan `procValidStageDecision` tidak membatasi kunci di dalam tahap atau kunci tingkat atas tambahan, dan `isValidLab` tidak memakai `hasOnly`. Jangan ubah itu.

Tambahkan test di `firestore.test.js`: pemilik boleh membuat dan mengubah dokumennya; pengguna lain tidak boleh membuat atas uid orang; operator lain boleh `get`; pengguna non-operator dan pengguna terblokir ditolak; `list` ditolak; payload > 90.000 karakter ditolak; kunci tambahan ditolak; `uid` tidak sama dengan id ditolak. Catat di `docs/ROLLOUT_RULES.md`: rules baru bersifat menambah, aman dideploy sebelum APK, dan deploy tetap manual.

### 6.4 Tanda tangan saya (Profil)

Di `ProfileScreen.kt` (tampilan detail baris 375-376, form edit baris 548-550) tambah kartu **Tanda Tangan Saya**, hanya untuk peran operator (`AccessPolicy` `OPERATOR_ROLES`):
- Pratinjau gambar tersimpan (latar kotak-kotak tipis), tombol `Gambar / Ganti` dan `Hapus`.
- `SignaturePadDialog` (Compose `Canvas`, sentuhan): garis 4 dp, warna tinta `#16235F`, latar transparan, tombol Hapus Coretan dan Simpan. Saat simpan: potong ruang kosong dengan margin 8 px, skala ke maksimum 400×200 px dengan rasio tetap, ekspor PNG ber-alfa. Tolak bila coretan terlalu sedikit (kurang dari 30 titik atau kotak batas lebih kecil dari 40×20 px) atau hasil lebih dari 60 KB.
- Switch `Izinkan tanda tangan saya dicetak otomatis pada laporan SIMLAB`, **default mati**.
- Teks bantuan: tanda tangan digital hanya gambar; siapa pun operator lab yang mencetak laporan bisa memakainya bila izin ini hidup; matikan izin atau hapus kapan saja.
- Nama, NIP, dan peran ikut tersimpan sebagai snapshot dari profil saat menyimpan (`UserProfile.name`, `nipNim`, `role`).

### 6.5 Konfigurasi oleh Creator

- `SystemReportSignatoryScreen.kt` (rute `SimlabNavRouter.kt:650`): tambah tombol `Pilih dari pengguna` untuk Kepala Lab (mengisi `headOfLabUid`, nama, NIP, jabatan dari `UserProfile`, tetap bisa diedit manual) dan bagian baru **Kaprog per Jurusan**: satu baris per `SchoolMajor` dengan pemilih pengguna (filter peran `kaprog` dan `assignedMajorId == major.id`; boleh tampilkan semua peran bila kosong). Daftar pengguna lewat `UserRepository.observeAllUsers()` (`UserRepository.kt:36`), yang memang diizinkan untuk Creator.
- `RoomFormDialogs.kt` (form lab, Creator): ganti isian bebas Pengelola dengan pemilih pengguna (filter `staf_lab` yang `assignedLabIds` memuat kode lab), mengisi `picUserId`, `picName`, `picNip`, `picPosition`. Isian teks `picName` tetap ada sebagai cadangan bila tidak memilih pengguna. Lab lama tidak boleh rusak.
- Layar hanya bisa diubah Creator (rules sudah demikian: `labs` dan `system_config` hanya `isPermanentCreatorEmail`).

## 7. Mesin laporan (Fase 2 dan 3)

Paket baru `com.example.report`. Seluruh logika isi **tanpa dependensi Android** supaya bisa diuji JVM.

### 7.1 Model dokumen netral

```kotlin
enum class ReportType { INVENTORY, PROCUREMENT }
enum class ReportFormat { PDF, DOCX }
enum class SignerKey { PENGELOLA, KEPALA_LAB, KAPROG }       // urutan = urutan cetak
enum class SignerMode { MANUAL, DIGITAL }
data class SignerOption(val enabled: Boolean, val mode: SignerMode)
typealias SignerOptions = Map<SignerKey, SignerOption>

sealed interface ReportBlock
// KopBlock, TitleBlock, NoticeBlock, InfoGridBlock, SectionTitleBlock, TableBlock, NoteBlock,
// SignatureBlock, SpacerBlock, PageBreakBlock
data class ReportDocument(
    val orientation: Orientation,
    val marginsCm: Margins,
    val blocks: List<ReportBlock>,
    val footerLeft: String,
    val images: Map<String, ByteArray>      // kunci -> PNG/JPEG (logo, tanda tangan)
)
```

`TableBlock` memuat: lebar kolom (cm), baris header (dengan `colSpan`/`rowSpan`), baris data dengan gaya (`NORMAL`, `BANNER`, `PARENT`, `MUTED`, `TOTAL`), sel berisi satu atau beberapa paragraf (teks, tebal, miring, warna, rata, menjorok), serta penanda `keepWithNext`, `repeatHeader`, `cantSplit`. Buat sekecil mungkin tetapi cukup untuk 4.3 sampai 4.5.

### 7.2 Builder

- `InventoryReportBuilder.build(input: InventoryReportInput): ReportDocument`, dengan `InventoryReportInput` berisi: info sekolah, `Lab`, nama jurusan, daftar `Asset`, `ConsumableItem`, `WorkstationUnit`, opsi isi (BHP, lampiran), `SignerOptions`, `resolvedSigners`, waktu cetak, nama pencetak.
- `ProcurementReportBuilder.build(input: ProcurementReportInput): ReportDocument`.
- `SignerResolver.resolve(...)` menerapkan tabel 5.2/5.3 dan fallback 5.4, dan mengembalikan daftar `ResolvedSigner(key, pre, title, name, nip, mode, signaturePng, signedAtText, warning)` untuk blok dan untuk peringatan di dialog. Urutan mengikuti `SignerKey`.
- `IndonesianNumber.terbilang(n: Long)`, `formatRupiah`, `formatTanggalPanjang`, `romawi` sebagai fungsi murni. `terbilang`: `seratus`, `seribu`, `sebelas`, `dua belas`, `... belas`, sampai miliar.

### 7.3 Renderer PDF (`PdfReportRenderer`)

Pakai `PdfDocument` (pola `LabelPrintHelper.kt:321-337`). Satuan pt: 1 cm = 28,3465 pt; A4 portrait 595×842, landscape 842×595. Ukur teks dengan `StaticLayout` + `TextPaint(Typeface.SERIF)`. Paginasi dua lintasan (hitung total halaman dulu agar footer bisa menulis "Halaman X dari Y"). Ulangi header tabel di tiap halaman, jangan potong baris, jaga banner dan blok tanda tangan sesuai 4.1/4.4/4.5. Jalankan di `Dispatchers.Default`. Tutup dokumen dan recycle bitmap di `finally`.

### 7.4 Penulis DOCX (`DocxReportWriter`)

`ZipOutputStream`, tanpa library. Bagian wajib: `[Content_Types].xml`, `_rels/.rels`, `word/document.xml`, `word/styles.xml`, `word/_rels/document.xml.rels`, `word/footer1.xml`, `word/media/*`. Ketentuan:
- `w:pgSz` dengan `w:orient="landscape"` untuk Inventaris (lebar 16838, tinggi 11906 twips), margin sesuai 4.1.
- Tabel: `w:tblLayout w:type="fixed"`, `w:tblGrid`, `w:tcW` (dxa), `w:gridSpan`, `w:vMerge`, `w:shd w:val="clear"` + `w:fill`, `w:cantSplit`, `w:tblHeader` pada baris header.
- `w:keepNext` pada paragraf yang harus ikut baris berikutnya (banner, blok tanda tangan).
- Footer berisi field `PAGE` dan `NUMPAGES`.
- Gambar inline (`w:drawing` / `wp:inline` / `a:blip`) dengan ukuran EMU (1 cm = 360000 EMU).
- Font Times New Roman. Escape karakter XML dan buang karakter kontrol.
- Lebar kolom jumlahnya harus persis sama dengan lebar isi halaman.

### 7.5 File dan berbagi (`ReportFileHelper`)

Tulis ke `cacheDir/reports/` (sudah terdaftar di `res/xml/file_paths.xml`, provider di `AndroidManifest.xml:71-79`). Bagikan lewat `ACTION_SEND` + `FileProvider` (`"${packageName}.fileprovider"`), MIME `application/pdf` atau `application/vnd.openxmlformats-officedocument.wordprocessingml.document` (pola `ExcelExportFormatters.kt:193`, tetapi MIME-nya bukan XLSX). Sediakan juga `ACTION_VIEW` untuk membuka PDF. Hapus file di `cache/reports` yang lebih tua dari 24 jam setiap kali membuat laporan baru.

## 8. UI (Fase 4)

### 8.1 Menu

Tambah destinasi `OFFICIAL_REPORTS("official_reports", "Cetak Laporan", "Print Reports", "Cetak", "Print", Icons.Default.Print, false, false, true)` di `SimlabNavigation.kt` (enum mulai baris 93; contoh `PROCUREMENT`/`STOCK_OPNAME` baris 114-115). Daftarkan di tempat yang sama dengan `STOCK_OPNAME`: `SimlabNavRouter.kt:342` (rute), `SimlabAppShell.kt:308` (urutan laci). Nama "Laporan" sudah dipakai menu Laporan Kerusakan (`REPORTS`), jadi jangan pakai kata itu saja.

Akses: `AccessPolicy.canSee` sudah menampilkan destinasi ke semua operator, jadi tidak perlu diubah. Pilihan lab di dialog hanya lab yang lolos `AccessPolicy.canOperateLab(userProfile, lab)`; Creator melihat semua lab.

### 8.2 Layar `OfficialReportsScreen`

Dua kartu besar: **Laporan Inventaris** dan **Formulir Pengajuan**. Kartu pertama membuka dialog di bawah. Kartu kedua menampilkan daftar pengajuan yang boleh dibaca pengguna (pakai aliran yang sudah ada di `ProcurementRepository`, jangan buat listener baru), terurut terbaru; mengetuk satu pengajuan membuka dialog yang sama.

### 8.3 Dialog `PrintReportDialog` (lihat mockup)

Bagian: Jenis laporan (sudah terpilih bila dibuka dari kartu), Laboratorium (hanya Inventaris), Isi laporan (checkbox: Daftar aset + rekap [selalu hidup], BHP, Lampiran unit workstation), Format file (PDF / Word), dan **Tanda tangan**: tiga kartu. Setiap kartu berisi nama + jabatan penandatangan hasil `SignerResolver`, **switch** hidup/mati, dan kontrol segmen Manual | Digital (nonaktif dan pudar saat switch mati). Bila fallback digital→manual terjadi, tampilkan peringatan kecil di kartu itu (teks dari `warning`). Tombol `Batal` dan `Buat Laporan`. Selama proses tampilkan indikator progres dan kunci tombol. Hasil: lembar dengan `Bagikan` dan `Buka`.

Ingat pilihan terakhir (switch dan mode per jenis laporan) per pengguna di penyimpanan preferensi yang sudah dipakai aplikasi (ikuti pola `AppPreferencesRepository`). Nilai awal bila belum pernah memilih: ketiganya hidup, mode Manual.

### 8.4 Titik masuk lain

- Toolbar layar Inventaris: tombol `Cetak Laporan` membuka dialog dengan jenis Inventaris dan lab yang sedang dipilih.
- `ProcurementDetailDialog.kt`: tombol `Cetak Formulir` membuka dialog dengan jenis Pengajuan untuk pengajuan itu.

### 8.5 Audit

Setelah file berhasil dibuat, panggil `AuditRepository.logActivity(...)` (`AuditRepository.kt:92-103`) dengan `action = "PRINT_REPORT"`, `entityType = "REPORT"`, `entityId` = nomor dokumen, `labId` = kode lab, `details` = `"{Inventaris|Pengajuan} • {PDF|Word} • TTD: Pengelola={mati|manual|digital}, Kepala Lab=..., Kaprog=..."`. Bila ada penandatangan Digital, pakai `action = "PRINT_REPORT_DIGITAL_SIGNATURE"`. Rules audit tidak membatasi `entityType` (`firestore.rules:1709-1740`), jadi tidak perlu perubahan rules. Tambahkan label tampilan untuk `REPORT` di pemetaan entitas pada `SimlabStrings.kt` (sekitar baris 675-680) bila layar Riwayat memakainya.

## 9. Pengujian (wajib, jalan di CI)

Unit test JVM (`app/src/test/java/com/example/report/`):
1. `InventoryReportBuilderTest`: total induk dihitung dari rincian (contoh: PC = 7+26+9+1 = 43, Monitor = 25+11+3+12+13+4+3+1 = 72, Power Supply = 56); aset `DISPOSED` dan `isDummyData` tidak dihitung; aset tanpa rincian kondisi memakai fallback `effective*Count()`; catatan seragam dipindah ke baris induk; rekap dan persen benar; urutan kategori/nama/brand A–Z; status BHP (stok sama dengan minimum = Menipis, 0 = Habis).
2. `ProcurementReportBuilderTest`: subtotal dan total (contoh: 8 item, total diajukan 9.795.000, disetujui 8.145.000 bila satu item 1.650.000 ditolak); kolom Keputusan hanya ada bila `SCREENED`; baris Penyaringan Creator hanya bila `SCREENED`; catatan "belum final" untuk status lain; riwayat memuat tahap `PENDING` sebagai Menunggu.
3. `SignerResolverTest`: urutan Pengelola→Kepala Lab→Kaprog; semua mati = tanpa blok; satu penandatangan menempati kolom kanan; Digital berubah menjadi Manual bila `allowReportUse=false`, gambar tidak ada, uid kosong, atau tahap belum APPROVED; pemohon yang juga Kepala Lab tidak dicetak ganda; data kosong menjadi titik-titik.
4. `IndonesianNumberTest`: `terbilang` untuk 0, 11, 12, 15, 100, 101, 111, 1000, 1500, 2.500.000, 12.340.000, 8.145.000 (`delapan juta seratus empat puluh lima ribu`), 1.000.000.000.
5. `DocxReportWriterTest`: hasil adalah ZIP valid; semua bagian wajib ada; `document.xml` dan bagian lain well-formed (parser XML JVM); jumlah `w:gridCol` sama dengan lebar isi halaman; ada `w:orient="landscape"` hanya untuk Inventaris; karakter `& < >` ter-escape.
6. PDF: bila Robolectric mendukung `PdfDocument`, tes bahwa render menghasilkan file tidak kosong dengan jumlah halaman ≥ 1 untuk portrait dan landscape. Bila tidak didukung, jangan dipaksakan; cukup 1-5 dan uji manual.

Rules test (`firestore.test.js`) sesuai 6.3.

Uji manual (tambahkan ke `docs/SMOKE_TEST_MANUAL.md`): cetak Inventaris Lab TKJ 2 dengan 0, 1, 2, dan 3 penandatangan aktif; mode Digital dengan dan tanpa izin; buka PDF dan DOCX di aplikasi lain (WPS/Word/LibreOffice); cetak Pengajuan berstatus SUBMITTED, APPROVED, dan SCREENED; pengajuan oleh Kepala Lab; offline (cache) dan online.

## 10. Di luar cakupan (jangan dikerjakan sekarang)

Stempel sekolah pada tanda tangan, nomor urut dokumen di Firestore, menyimpan laporan ke menu Dokumen, kolom Keterangan per barang dan tautan marketplace pada pengajuan (field belum ada), tahun/harga/sumber dana/nomor seri aset, status pengajuan setelah `SCREENED` (dipesan/diterima), laporan lain (Berita Acara Opname/Kerusakan).

## 11. Kriteria selesai

1. `./gradlew testDebugUnitTest` hijau, termasuk test baru; CI smoke emulator (`scripts/ci-smoke-release.sh`) tidak berubah dan tetap lolos.
2. Menu "Cetak Laporan" muncul untuk Staf Lab, Kepala Lab, Kaprog, dan Creator; Staf hanya melihat lab dalam scope-nya.
3. PDF dan DOCX Inventaris (landscape) serta Pengajuan (portrait) mengikuti lampiran visual; header tabel berulang; tidak ada baris terpotong; blok tanda tangan utuh.
4. Setiap kombinasi switch menghasilkan blok sesuai `Contoh_Varian_TTD_Switch.pdf`; semua mati = tanpa blok.
5. Mode Digital hanya memasang gambar bila semua syarat 5.4 terpenuhi; selain itu jatuh ke Manual dengan peringatan.
6. Dokumen lama (pengajuan, lab, `report_signatory`) tanpa field baru tetap terbaca dan laporan tetap bisa dibuat (data kosong menjadi titik-titik).
7. Rules `report_signatures` lolos semua test di 6.3; tidak ada rules lain yang berubah.
8. `versionCode = 20`, `versionName = "3.5.0"`; `RELEASE_NOTES.md` dan changelog dalam aplikasi diperbarui mengikuti pola rilis sebelumnya; `docs/ROLLOUT_RULES.md` mencatat urutan: deploy rules dulu, lalu APK.
