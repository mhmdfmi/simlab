# PRD — Product Requirements Document

## SIMLAB TKJ: Panel Administrator Manajemen Laboratorium TKJ

| Atribut | Nilai |
| --- | --- |
| Nama produk | SIMLAB TKJ (Sistem Informasi Manajemen Laboratorium TKJ) |
| Organisasi | SMK Muhammadiyah 2 Cileungsi |
| Versi dokumen | 1.7 (nomor versi paket, sama di semua dokumen; v1.7: format respons standar, penamaan seragam, dan paginasi halaman pada persyaratan non-fungsional (tidak ada perubahan fitur atau peran); v1.6: persyaratan non-fungsional kinerja, cache, timeout, standar API, dan konkurensi (tidak ada perubahan fitur atau peran); v1.5: keputusan pemilik produk 29 Okt 2026 (tanpa akun guru, Kepala Lab setingkat Kaprog); v1.4: keputusan pemilik produk 25 Okt 2026 dan penyelarasan istilah; v1.3: keputusan 22 Okt 2026; v1.2: tidak ada perubahan isi PRD; v1.1: diselaraskan dengan Better Auth, lihat `04_AUDIT.md`) |
| Tanggal | 5 November 2026 |
| Penulis / Pemilik produk | Creator Web |
| Dokumen terkait | `02_ERD.md` (struktur data), `03_SDD.md` (desain teknis), `04_AUDIT.md` (alasan perubahan v1.1 sampai v1.7), `05_ROADMAP.md`, `06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`, `08_CONCURRENCY.md`, `09_openapi.json` |
| Perubahan v1.3 (keputusan pemilik produk, 22 Okt 2026) | (1) Storage: **SeaweedFS** (Docker) menggantikan MinIO; kuota total lewat `.env` (development 1 GB). (2) Jam operasional **07.00–17.00 WIB** dikonfirmasi. (3) **2FA wajib hanya untuk Creator Web**; Kaprog dan peran lain opsional (Pengaturan akun); metode: aplikasi authenticator + backup code + password. (4) **Menu Pengguna hanya Creator Web**; Kaprog tidak punya akses. (5) **Approval peminjaman tercatat** (siapa yang menyetujui); pengelola dapat mencatat peminjaman atas nama guru/murid, mengedit, dan menandai selesai; peminjaman selesai **diarsipkan** otomatis dan tidak tampil di tabel utama. (6) **Soft delete user + pemulihan** oleh Creator Web lewat magic link; tidak ada hard delete. Rincian: BR-35 s.d. BR-41, R14 s.d. R16 |
| Perubahan v1.4 (keputusan pemilik produk, 25 Okt 2026) | (1) **Hanya Staf (Staf Lab dan Kepala Lab TIK), Kaprog, dan Creator Web** yang dapat menyetujui pengajuan, termasuk pengajuannya sendiri; Peminjam tidak; Staf hanya di lab yang di-assign dan bertanggung jawab atas lab itu; alur utama: murid melapor ke staf, staf mencatat atas nama murid dan menyetujuinya sendiri; tetap tercatat (BR-35, BR-36). (1b) Detail pemulihan user dikonfirmasi; pengguna tanpa assignment lab tidak melihat data lab apa pun (BR-04, AC-F09-13). (2) **Pengelolaan ruangan (F07) hanya Creator Web**; Kaprog tidak memiliki akses (BR-42). (3) **Prosedur darurat (CLI) hanya untuk Creator Web**, tanpa menu di UI. (4) Risiko R15 (Kaprog tanpa 2FA wajib) **diterima**. (5) Dikonfirmasi: arsip mencakup status Ditolak/Dibatalkan; form publik peminjaman oleh murid **ditunda**. Rincian: BR-35, BR-36, BR-42, AC-F03-10, AC-F05-09 |
| Perubahan v1.5 (keputusan pemilik produk, 29 Okt 2026) | (1) **Tidak ada akun guru**: role Peminjam dihapus sehingga hanya ada empat role (CW, KP, KL, SL). Guru dan murid tidak memiliki akun; semua peminjaman lab dan alat dicatat oleh pengelola atas nama mereka, dan pengelola itulah yang menyetujui serta bertanggung jawab (US-F03-01, 02, 05, 06, 07; US-F05-01, 07; FR-F03-01, 03, 05, 07; FR-F05-01; BR-35, BR-36; AC-F03-01, 02, 03, 06, 10; AC-F05-01, 02, 05, 09). (2) **Kepala Lab TIK setingkat Kaprog, bukan "Staf"**: hak yang sama dengan Kaprog tetapi hanya pada lab yang di-assign (menambah riwayat aktivitas per lab: FR-F08-03, AC-F08-03); data dan pengaturan global (resource server, pemakaian storage, kategori aset, pengaturan operasional) tetap CW/KP [ASUMSI]. (3) Persetujuan sendiri berlaku bagi semua pengelola dalam lab scope-nya. (4) Email keputusan dan pengingat dikirim ke pencatat dan penanggung jawab lab, bukan ke peminjam (EM-04 s.d. EM-09). Rincian: BR-35, BR-36, Lampiran B |
| Perubahan v1.6 (permintaan pemilik produk, 31 Okt 2026) | **Hanya persyaratan non-fungsional dan satu penyesuaian FR**; fitur F01 sampai F12, peran, dan aturan bisnis tidak berubah. (1) Cache berbasis ETag/`304` dan cache browser untuk data berat yang jarang berubah (NFR-PERF-04 sampai 06). (2) Timeout untuk semua aksi (NFR-PERF-07). (3) Standar request/respons dan dokumentasi OpenAPI (NFR-API-01, 02). (4) Hindari N+1 dan kode yang memblokir proses (NFR-PERF-08, NFR-CON-01). (5) FR-F06-04 menyesuaikan jalur pratinjau/unduh; FR-F08-05 dan FR-F02-08 mendapat catatan ekspor besar asinkron. Rancangan: `06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`, `08_CONCURRENCY.md`; teknis di `03_SDD.md` (ADR-25 sampai ADR-28) |
| Perubahan v1.7 (permintaan pemilik produk, 4 Nov 2026) | **Hanya persyaratan non-fungsional dan satu penyesuaian FR**; fitur F01 sampai F12, peran, dan aturan bisnis tidak berubah. (1) NFR-API-01 diperbarui: semua respons JSON memakai amplop sukses (`status`, `code`, `message`, `request_id`, `timestamp`, `data`, `pagination`) atau amplop error (`status`, `code`, `message`, `error_code`, `request_id`, `timestamp`, `errors`). (2) NFR-API-03 baru: penamaan dan pesan seragam (`snake_case`, pesan Bahasa Indonesia tetap, tanpa detail debug di staging/produksi). (3) NFR-PERF-03 menyesuaikan paginasi halaman (`page`, `per_page`, dengan total). (4) FR-F08-02 [USULAN]: daftar riwayat aktivitas berawal pada rentang 30 hari terakhir agar paginasi tetap cepat. Rancangan: `07_API_STANDARD.md` dan `09_openapi.json`; teknis di `03_SDD.md` (ADR-29 dan ADR-30) |
| Sumber | Permintaan pemilik produk + draf PRD awal "LabManager" (diperluas dan disesuaikan) |

**Konvensi label di dokumen ini**

- **[ASUMSI]**: keputusan yang saya ambil karena belum disebut pemilik produk; mohon dikonfirmasi.
- **[USULAN]**: angka target atau parameter aturan yang perlu disesuaikan dengan kondisi sekolah.
- **[OPEN]**: pertanyaan terbuka yang butuh jawaban (lihat Lampiran D).
- Prioritas memakai **MoSCoW**: Must, Should, Could, Won't.
- Kode peran: **CW** = Creator Web, **KP** = Kaprog, **KL** = Kepala Lab TIK, **SL** = Staf Lab (Staf 1 dan Staf 2), **MR** = Murid pelapor (tanpa akun). Guru dan murid yang meminjam **tidak memiliki akun**: "peminjam" adalah data identitas pada peminjaman, bukan peran, dan semua peminjaman dicatat oleh CW, KP, KL, atau SL.

## Daftar Isi

1. Product Overview
2. Problem Statement
3. Goals & Objectives
4. Target Users / Personas
5. Scope
6. User Stories
7. Functional Requirements
8. Non-Functional Requirements
9. User Flow
10. UI/UX Design
11. Business Rules
12. Acceptance Criteria
13. Success Metrics / KPIs
14. Dependencies & Risks
15. Release Plan
- Lampiran A–F: Traceability, Matriks hak akses, Glosarium, Asumsi & pertanyaan terbuka, Daftar notifikasi email, Checklist PRD

---

## 1. Product Overview

### 1.1 Nama dan deskripsi

**SIMLAB TKJ** adalah website panel administrator internal untuk mengelola seluruh laboratorium di jurusan TKJ SMK Muhammadiyah 2 Cileungsi. Satu platform dipakai untuk memantau kondisi server dan inventaris, mengelola aset, peminjaman lab dan alat, jadwal pemakaian lab, dokumen, laporan kerusakan/kehilangan, serta pengguna dan jejak aktivitasnya.

Setiap lab diurus oleh orang yang berbeda. Akses data dibatasi menurut **peran** dan **lab yang menjadi tanggung jawab** masing-masing pengguna, sedangkan peran global (Creator Web dan Kaprog) dapat melihat dan mengelola semua lab.

### 1.2 Gambaran umum modul

| ID | Modul | Ringkasan |
| --- | --- | --- |
| F01 | Dashboard Monitor | Resource server, status layanan, dan ringkasan sederhana inventaris/operasional |
| F02 | Inventaris Lab | CRUD aset per lab, kondisi, foto, QR code, riwayat, impor/ekspor |
| F03 | Peminjaman Lab | Pencatatan peminjaman atas nama guru/murid oleh pengelola, persetujuan tercatat, penandaan selesai, dan arsip peminjaman ruangan lab dengan deteksi bentrok |
| F04 | Jadwal Lab | Kalender pemakaian lab (rutin dan non-rutin), terhubung dengan peminjaman |
| F05 | Peminjaman Alat Lab | Peminjaman dan pengembalian alat dengan pencatatan kondisi, stok otomatis, persetujuan tercatat, dan arsip |
| F06 | Storage & Documents | Penyimpanan dokumen/foto per lab dengan hak akses (SeaweedFS, kuota total lewat `.env`) |
| F07 | Add/Delete Ruangan | Tambah, ubah, arsip/hapus ruangan, penetapan penanggung jawab |
| F08 | Riwayat Aktivitas | Audit log; CW dan KP melihat semua, KL melihat aktivitas di lab yang di-assign, SL hanya miliknya |
| F09 | Manajemen User | Khusus Creator Web: tambah/ubah/nonaktifkan, hapus (soft delete) dan pulihkan user, undangan dan pemulihan magic link via email (Gmail App Password + Handlebars) |
| F10 | Authentication | Email + password, 2FA authenticator + backup code (wajib Creator Web, opsional lainnya), lupa password |
| F11 | Settings & Profile | Profil, ganti password, 2FA, preferensi, pengaturan sistem |
| F12 | Laporan Kerusakan & Kehilangan | Form publik untuk murid dan alur tindak lanjut oleh staf |

### 1.3 Lab yang dikelola dan penanggung jawab awal

| Kode | Lab | Penanggung jawab awal |
| --- | --- | --- |
| TKJ1 | Lab TKJ 1 | Staf 1 |
| TKJ2 | Lab TKJ 2 | Kepala Lab TIK |
| TKJ3 | Lab TKJ 3 | Staf 2 |
| TIK | Lab TIK Umum | Kepala Lab TIK |
| SRV | Lab Server/Kaprog | Kaprog |

Creator Web dan Kaprog mengelola data semua lab. Daftar lab dan penanggung jawab **tidak di-hardcode**: **hanya Creator Web** yang dapat menambah, mengubah, mengarsipkan, dan menghapus ruangan (F07; Kaprog tidak memiliki akses), dan penetapan penanggung jawab (assignment lab) juga hanya dilakukan Creator Web lewat Manajemen User (F09).

### 1.4 Stakeholder

| Stakeholder | Kepentingan |
| --- | --- |
| Creator Web | Pemilik produk, pengembang, dan super admin permanen |
| Kaprog (Kepala Program) | Pengawas seluruh lab; menyetujui peminjaman dan memantau; tidak mengelola user maupun ruangan |
| Kepala Lab TIK | Setingkat Kaprog tetapi hanya untuk lab yang ditugaskan (Lab TIK dan Lab TKJ 2); menyetujui peminjaman dan bertanggung jawab atas lab itu |
| Staf 1, Staf 2 | Operasional harian lab yang ditugaskan (Staf 1: TKJ 1, Staf 2: TKJ 3) |
| Guru dan murid (peminjam, tanpa akun) | Meminjam lab dan alat dengan melapor ke pengelola; tidak memakai sistem secara langsung |
| Murid | Melaporkan kerusakan/kehilangan |
| Pimpinan sekolah | Menerima laporan kondisi aset dan pemanfaatan lab [ASUMSI] |

---

## 2. Problem Statement

Pengelola lab kesulitan mengelola inventaris, peminjaman, jadwal, dan laporan kerusakan secara terpusat karena data tersebar dan tidak ada satu sistem yang menjadi sumber kebenaran.

Setiap lab diurus orang yang berbeda sehingga tanggung jawab tumpang tindih, status aset sulit dilacak, dan tidak ada jejak siapa melakukan apa.

### 2.1 Masalah dan dampaknya

> Catatan: kondisi eksisting di bawah ini [ASUMSI] berdasarkan masalah umum pengelolaan lab sekolah dan draf PRD awal; mohon dikoreksi bila berbeda.

| No. | Masalah | Dampak |
| --- | --- | --- |
| 1 | Data inventaris tidak terpusat (catatan terpisah per lab) | Jumlah dan kondisi aset tidak akurat; sulit audit |
| 2 | Peminjaman lab dan jadwal dikelola terpisah | Jadwal bentrok, lab terpakai ganda |
| 3 | Peminjaman alat tidak terdokumentasi | Alat hilang atau rusak tanpa penanggung jawab jelas |
| 4 | Laporan kerusakan/kehilangan dari murid tidak punya alur | Laporan terlambat ditangani atau terlewat |
| 5 | Dokumen lab (SOP, berita acara, daftar aset) tersebar | Sulit dicari dan tidak terkontrol akses |
| 6 | Tidak ada jejak aktivitas | Tidak ada akuntabilitas atas perubahan data |
| 7 | Kondisi server lab tidak dipantau | Masalah diketahui setelah layanan terganggu |
| 8 | Hak akses tidak terpisah per lab dan per peran | Risiko perubahan data oleh orang yang tidak berwenang |

### 2.2 Mengapa dibutuhkan sekarang

Jumlah lab, aset, dan pengguna terus bertambah, sedangkan pengelolaan masih bergantung pada orang. Platform terpusat dengan kontrol akses per lab dan audit trail diperlukan untuk transparansi, keamanan, dan keberlanjutan pengelolaan.

---

## 3. Goals & Objectives

### 3.1 Goals

| ID | Goal | Penjelasan |
| --- | --- | --- |
| G1 | Manajemen terpusat | Satu platform untuk semua aktivitas pengelolaan lab |
| G2 | Pelacakan sumber daya akurat | Inventaris, kondisi, dan stok alat selalu mutakhir |
| G3 | Peminjaman dan penjadwalan mulus | Lab dan alat dapat dipinjam tanpa bentrok |
| G4 | Keamanan dan kontrol akses | Autentikasi kuat (2FA wajib untuk Creator Web, opsional untuk lainnya) dan akses menurut peran + lab |
| G5 | Akuntabilitas | Setiap aksi penting tercatat dan dapat diaudit |
| G6 | Mudah dipakai dan dirawat | Antarmuka intuitif; arsitektur modular untuk skala startup-menengah |

### 3.2 Objectives terukur

| ID | Objective | Terkait | Ukuran [USULAN] |
| --- | --- | --- | --- |
| O1 | Seluruh aset lab terdata di sistem dalam 2 bulan setelah rilis | G2 | ≥ 95% aset fisik terdata (KPI-05) |
| O2 | Semua peminjaman lab/alat tercatat digital | G3 | ≥ 90% (KPI-07) |
| O3 | Tidak ada jadwal lab bentrok | G3 | 0 bentrok setelah rilis (KPI-06) |
| O4 | Akun Creator Web memakai 2FA; adopsi 2FA opsional oleh pengguna lain dipantau | G4 | 100% Creator Web (KPI-11) |
| O5 | Laporan kerusakan/kehilangan ditindaklanjuti cepat | G5 | Median verifikasi ≤ 2 hari kerja (KPI-08) |
| O6 | Pengelola aktif memakai platform | G1, G6 | 90% dalam 3 bulan (KPI-01) |

### 3.3 Non-goals

- Bukan sistem akademik (nilai, absensi, kurikulum).
- Bukan aplikasi mobile native (web responsif sudah cukup).
- Tidak mengelola keuangan (anggaran, denda uang, penyusutan).

---

## 4. Target Users / Personas

### 4.1 Persona

| Persona | Peran | Tujuan | Pain point | Frekuensi | Perangkat utama |
| --- | --- | --- | --- | --- | --- |
| **Creator Web** (CW) | Pembuat sistem, super admin permanen; **satu-satunya pengelola user** | Seluruh sistem berjalan aman dan terawat; mengatur user, role, dan lab assignment | Harus menangani banyak permintaan manual | Harian | Laptop |
| **Kaprog** (KP) | Admin, pengawas semua lab | Melihat kondisi semua lab, menyetujui peminjaman, memantau aset dan laporan | Tidak ada gambaran terpusat | Harian | Laptop, HP |
| **Kepala Lab TIK** (KL) | Penanggung jawab Lab TIK dan Lab TKJ 2; setingkat Kaprog (bukan Staf), hanya untuk lab yang ditugaskan | Mengelola aset, jadwal, dan peminjaman dua lab | Bentrok jadwal, aset tidak jelas | Harian | Laptop |
| **Staf Lab** (SL: Staf 1 / Staf 2) | Penanggung jawab Lab TKJ 1 (Staf 1) atau Lab TKJ 3 (Staf 2) | Operasional harian lab, serah terima alat | Pencatatan manual yang memakan waktu | Harian | Laptop, HP |
| **Murid pelapor** (MR) | Pelapor tanpa akun | Melaporkan kerusakan/kehilangan dengan mudah | Tidak tahu harus lapor ke siapa | Sesekali | HP |

Guru dan murid yang meminjam lab atau alat **bukan pengguna sistem** dan tidak memiliki akun (dikonfirmasi 29 Okt 2026): mereka melapor kepada CW, KP, KL, atau SL, yang mencatat peminjaman atas nama mereka, menyetujuinya, dan bertanggung jawab atasnya.

### 4.2 Matriks peran dan cakupan lab

| Peran | Cakupan | Keterangan |
| --- | --- | --- |
| Creator Web | Semua lab (global) | Permanen; tidak dapat diubah, dinonaktifkan, atau dihapus siapa pun |
| Kaprog | Semua lab (global) | Mengelola data semua lab dan menyetujui peminjaman; **tidak memiliki akses Manajemen User maupun pengelolaan ruangan**; tidak dapat menyentuh akun Creator Web |
| Kepala Lab TIK | Lab TIK, Lab TKJ 2 (assignment) | Setingkat Kaprog (bukan Staf): hak yang sama dengan Kaprog tetapi hanya pada lab yang di-assign; menyetujui peminjaman di lab itu dan bertanggung jawab atasnya; data dan pengaturan global (resource server, pemakaian storage, kategori aset, pengaturan operasional) tetap CW/KP [ASUMSI] |
| Staf Lab | Staf 1: TKJ 1; Staf 2: TKJ 3 (assignment) | Satu role, cakupan lab berbeda per assignment; mencatat peminjaman atas nama guru dan murid, menyetujuinya, dan bertanggung jawab atas lab yang ditugaskan |
| Guru | Tanpa akun | Tidak memakai sistem; peminjaman lab dan alat oleh guru dicatat oleh pengelola (atas nama) |
| Murid | Tanpa akun | Hanya form laporan publik; peminjaman oleh murid dicatat oleh pengelola (atas nama) |

Cakupan lab bersifat **dinamis** (tabel assignment), bukan melekat pada nama role.

---

## 5. Scope

### 5.1 In-scope

| Fitur | Termasuk dalam pengembangan |
| --- | --- |
| F01 Dashboard Monitor | Resource server, status layanan, ringkasan inventaris dan operasional, filter lab, peringatan ambang |
| F02 Inventaris Lab | CRUD aset, kategori, kondisi/status, foto, QR code, pindah lab, riwayat, impor/ekspor, laporan inventaris |
| F03 Peminjaman Lab | Pencatatan atas nama guru/murid oleh pengelola, approval tercatat, edit, tandai selesai, arsip otomatis, pembatalan, kalender, notifikasi email ke pengelola, kedaluwarsa otomatis |
| F04 Jadwal Lab | Jadwal tunggal dan berulang, kalender, deteksi bentrok, ekspor/cetak |
| F05 Peminjaman Alat Lab | Pencatatan atas nama guru/murid oleh pengelola, approval tercatat, edit, serah terima, pengembalian (selesai), arsip otomatis, kondisi, pengingat ke pengelola, laporan |
| F06 Storage & Documents | Folder, upload, preview, unduh, kategori, hak akses, trash, kuota total penyimpanan (SeaweedFS) |
| F07 Add/Delete Ruangan | Tambah/ubah, penanggung jawab, arsip, hapus aman |
| F08 Riwayat Aktivitas | Audit log, filter, ekspor |
| F09 Manajemen User (hanya Creator Web) | Tambah/ubah/nonaktifkan user, hapus (soft delete) dan pulihkan user, undangan dan pemulihan lewat magic link, assign lab dan role, reset 2FA |
| F10 Authentication | Login, 2FA TOTP + backup code (wajib Creator Web, opsional lainnya), prosedur darurat Creator Web, lupa/reset password, sesi |
| F11 Settings & Profile | Profil, ganti password, kelola 2FA, preferensi, pengaturan sistem |
| F12 Laporan Kerusakan & Kehilangan | Form publik, tiket, alur status, tautan ke aset |

### 5.2 Out-of-scope

- Aplikasi mobile native, aplikasi desktop.
- Integrasi SIAKAD/LMS dan sistem sekolah lain.
- Pembayaran, denda keuangan, penyusutan aset.
- Perangkat keras scanner khusus (QR dibaca lewat kamera biasa).
- Multi-sekolah (multi-tenant antar sekolah).
- Login sosial/SSO, impersonasi akun, ganti email oleh pengguna sendiri, penghapusan akun mandiri, dan editor role/permission di antarmuka (empat role bersifat tetap; perubahan lewat rilis).
- Pemeliharaan preventif terjadwal otomatis (ditunda; lihat Release Plan pasca-rilis).
- Form publik peminjaman oleh murid tanpa login (ditunda [OPEN]); murid dicatat oleh pengelola.
- Hapus permanen (hard delete) user dan fitur mengembalikan peminjaman dari arsip pada rilis 1.0.
- Multi-bahasa (antarmuka hanya Bahasa Indonesia, string disiapkan agar dapat diterjemahkan kelak).

### 5.3 Pembagian fase

MVP berisi fondasi (auth, user, role, lab), inventaris, dan audit. Fitur lain dirilis bertahap sesuai Bagian 15.

---

## 6. User Stories

Contoh user story utama:

> Sebagai Staf Lab, saya ingin mencatat peminjaman alat beserta kondisinya saat keluar dan kembali agar penanggung jawab setiap alat selalu jelas.

Format tabel: **Sebagai** [persona], saya ingin [aksi] agar [manfaat].

### F01 — Dashboard Monitor

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F01-01 | Sebagai CW/KP, saya ingin melihat CPU, RAM, disk, dan uptime server agar bisa mendeteksi masalah sebelum sistem terganggu | Must |
| US-F01-02 | Sebagai CW/KP, saya ingin melihat status PostgreSQL, Redis, SeaweedFS (storage), antrean, dan email agar tahu layanan mana yang bermasalah | Must |
| US-F01-03 | Sebagai Kaprog, saya ingin ringkasan inventaris semua lab agar tahu kondisi lab sekilas | Must |
| US-F01-04 | Sebagai KL/SL, saya ingin dashboard hanya berisi data lab saya agar fokus pada tanggung jawab saya | Must |
| US-F01-05 | Sebagai CW, saya ingin peringatan saat metrik melewati ambang agar bisa bertindak cepat | Should |

### F02 — Inventaris Lab

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F02-01 | Sebagai SL, saya ingin menambah dan mengubah data aset agar inventaris lab selalu mutakhir | Must |
| US-F02-02 | Sebagai KP/CW, saya ingin melihat dan mengelola aset semua lab agar pengawasan terpusat | Must |
| US-F02-03 | Sebagai KL, saya ingin mencari dan memfilter aset menurut lab, kategori, kondisi, dan status agar cepat menemukan data | Must |
| US-F02-04 | Sebagai SL, saya ingin mengunggah foto dan mencetak QR code aset agar aset mudah dikenali | Should |
| US-F02-05 | Sebagai KP, saya ingin memindahkan aset antar lab dengan riwayat agar perpindahan tercatat | Should |
| US-F02-06 | Sebagai SL, saya ingin mengimpor data aset dari CSV/Excel agar pendataan awal cepat | Should |
| US-F02-07 | Sebagai KP, saya ingin laporan jumlah aset per kondisi dan kategori agar bisa dilaporkan ke pimpinan | Should |

### F03 — Peminjaman Lab

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F03-01 | Sebagai CW/KP/KL/SL, saya ingin mencatat peminjaman lab atas nama guru atau murid yang melapor kepada saya (lab, waktu, tujuan, peserta, identitas peminjam) agar pemakaian lab tercatat dan tidak bentrok | Must |
| US-F03-02 | Sebagai CW/KP/KL/SL, saya ingin melihat ketersediaan lab di kalender saat mencatat agar tidak memasukkan waktu yang bentrok | Must |
| US-F03-03 | Sebagai CW/KP/KL/SL, saya ingin menyetujui atau menolak pengajuan dengan alasan agar peminjam mendapat kepastian dan siapa yang memberi izin tercatat di log | Must |
| US-F03-04 | Sebagai KP/CW, saya ingin melihat dan mengelola peminjaman semua lab agar bisa mengawasi pemanfaatan | Must |
| US-F03-05 | Sebagai CW/KP/KL/SL, saya ingin membatalkan peminjaman (dengan alasan) dan melihat riwayat peminjaman per peminjam dan per lab agar rencana dapat diatur ulang | Must |
| US-F03-06 | Sebagai CW/KP/KL/SL, saya ingin pencatat dan penanggung jawab lab menerima email saat peminjaman diputuskan atau dibatalkan oleh pengelola lain agar tidak perlu menanyakan manual | Should |
| US-F03-07 | Sebagai CW/KP/KL/SL, saya ingin mengedit peminjaman lab dan langsung menyetujuinya sendiri bila lab itu termasuk lab yang saya kelola (saya tercatat sebagai pemberi izin dan bertanggung jawab atasnya) agar permintaan langsung tetap tercatat | Must |
| US-F03-08 | Sebagai CW/KP/KL/SL, saya ingin menandai peminjaman lab sebagai selesai dan peminjaman selesai otomatis diarsipkan agar tabel utama hanya berisi peminjaman yang masih berjalan | Must |

### F04 — Jadwal Lab

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F04-01 | Sebagai SL, saya ingin membuat jadwal KBM berulang tiap minggu agar tidak menginput satu per satu | Must |
| US-F04-02 | Sebagai KL, saya ingin melihat jadwal lab dalam tampilan kalender agar mudah dibaca | Must |
| US-F04-03 | Sebagai KP/CW, saya ingin melihat jadwal gabungan semua lab agar bisa mengatur penggunaan antar lab | Must |
| US-F04-04 | Sebagai SL, saya ingin mengubah atau membatalkan satu sesi atau seluruh seri agar jadwal tetap akurat | Should |
| US-F04-05 | Sebagai KL, saya ingin mencetak/mengekspor jadwal agar bisa ditempel di lab | Should |

### F05 — Peminjaman Alat Lab

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F05-01 | Sebagai CW/KP/KL/SL, saya ingin mencatat peminjaman alat atas nama guru atau murid yang melapor kepada saya (alat, jumlah, tanggal pinjam, rencana kembali, tujuan) agar pemakaian alat dan penanggung jawabnya jelas | Must |
| US-F05-02 | Sebagai CW/KP/KL/SL, saya ingin menyetujui pengajuan (tercatat sebagai pemberi izin) dan mencatat kondisi alat saat keluar agar tanggung jawab jelas | Must |
| US-F05-03 | Sebagai SL, saya ingin mencatat pengembalian beserta kondisi alat agar stok dan status aset otomatis benar | Must |
| US-F05-04 | Sebagai KP/CW, saya ingin melihat semua peminjaman alat semua lab agar bisa mengawasi | Must |
| US-F05-05 | Sebagai SL, saya ingin pengingat otomatis untuk alat yang mendekati/melewati jatuh tempo agar alat segera kembali | Should |
| US-F05-06 | Sebagai KL, saya ingin laporan penggunaan alat agar tahu alat yang paling sering dipakai | Should |
| US-F05-07 | Sebagai CW/KP/KL/SL, saya ingin mengedit peminjaman alat dan langsung menyetujuinya sendiri bila di lab yang saya kelola (tercatat sebagai pemberi izin dan penanggung jawab) agar peminjaman langsung tetap tercatat | Must |
| US-F05-08 | Sebagai CW/KP/KL/SL, saya ingin peminjaman alat yang sudah dikembalikan otomatis diarsipkan dan tidak tampil di tabel utama agar daftar tetap ringkas | Must |

### F06 — Storage & Documents

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F06-01 | Sebagai SL, saya ingin mengunggah dokumen lab ke folder yang tepat agar mudah dicari | Must |
| US-F06-02 | Sebagai KL, saya ingin mengatur siapa yang boleh melihat dokumen agar dokumen internal aman | Must |
| US-F06-03 | Sebagai KP/CW, saya ingin melihat dan mengelola dokumen semua lab agar terpusat | Must |
| US-F06-04 | Sebagai pengguna, saya ingin pratinjau dan unduh dokumen yang boleh saya akses agar tidak perlu meminta lewat chat | Must |
| US-F06-05 | Sebagai SL, saya ingin dokumen yang terhapus masuk trash agar bisa dipulihkan jika salah hapus | Should |
| US-F06-06 | Sebagai CW, saya ingin melihat pemakaian penyimpanan terhadap kuota agar kapasitas terkontrol | Should |
| US-F06-07 | Sebagai CW, saya ingin batas kuota penyimpanan diatur lewat berkas `.env` (development 1 GB) agar kapasitas tiap lingkungan dapat disesuaikan tanpa mengubah kode | Must |

### F07 — Add/Delete Ruangan

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F07-01 | Sebagai CW, saya ingin menambah ruangan baru agar lab baru dapat dikelola tanpa mengubah kode | Must |
| US-F07-02 | Sebagai CW, saya ingin menetapkan penanggung jawab ruangan agar tanggung jawab jelas | Must |
| US-F07-03 | Sebagai CW, saya ingin mengarsipkan ruangan yang tidak dipakai agar data historis tetap aman | Must |
| US-F07-04 | Sebagai CW, saya ingin menghapus permanen ruangan yang salah dibuat dan belum punya data agar daftar bersih | Should |

### F08 — Riwayat Aktivitas

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F08-01 | Sebagai CW/KP (semua lab) atau KL (lab yang di-assign), saya ingin melihat aktivitas semua user agar bisa mengaudit perubahan | Must |
| US-F08-02 | Sebagai SL (dan setiap pengelola untuk aktivitas sendiri), saya ingin melihat riwayat aktivitas saya sendiri agar bisa memeriksa apa yang pernah saya lakukan | Must |
| US-F08-03 | Sebagai CW/KP/KL, saya ingin memfilter log menurut user, lab, aksi, dan tanggal agar cepat menemukan kejadian | Must |
| US-F08-04 | Sebagai CW/KP/KL, saya ingin mengekspor log agar dapat dilampirkan pada laporan | Should |

### F09 — Manajemen User

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F09-01 | Sebagai CW, saya ingin menambah user dengan mengirim magic link ke email agar user mengaktifkan akun sendiri | Must |
| US-F09-02 | Sebagai CW, saya ingin mengatur role semua user (kecuali diri saya) agar hak akses sesuai tanggung jawab | Must |
| US-F09-03 | Sebagai CW, saya ingin menetapkan lab yang menjadi tanggung jawab user agar cakupan akses sesuai | Must |
| US-F09-04 | Sebagai CW, saya ingin mengubah, menonaktifkan, dan menghapus (soft delete) user agar data pengguna rapi tanpa merusak log aktivitas | Must |
| US-F09-05 | Sebagai user baru, saya ingin menerima email undangan dan menyelesaikan pendaftaran (password, profil, 2FA) agar bisa langsung memakai sistem | Must |
| US-F09-06 | Sebagai CW, saya ingin mengirim ulang magic link atau menghapus akun yang belum diaktifkan agar undangan salah/kedaluwarsa dapat ditangani | Should |
| US-F09-07 | Sebagai CW, saya ingin mereset 2FA user yang kehilangan perangkat agar user bisa masuk kembali dengan aman | Should |
| US-F09-08 | Sebagai CW, saya ingin memulihkan user yang sudah dihapus dan mengirim magic link pemulihan agar user dengan email yang sama dapat kembali tanpa undangan baru | Must |

### F10 — Authentication

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F10-01 | Sebagai pengguna, saya ingin login dengan email dan password agar dapat mengakses panel | Must |
| US-F10-02 | Sebagai pengguna, saya ingin mengaktifkan 2FA (aplikasi authenticator dan backup code) di menu Pengaturan akun saya agar akun lebih aman | Must |
| US-F10-03 | Sebagai pengguna, saya ingin mereset password lewat email jika lupa agar tidak perlu meminta admin | Must |
| US-F10-04 | Sebagai CW, saya ingin 2FA diwajibkan untuk akun Creator Web (dan opsional bagi Kaprog serta peran lain) agar akun super admin terlindungi tanpa membebani pengguna lain | Must |
| US-F10-05 | Sebagai pengguna, saya ingin melihat dan mengakhiri sesi di perangkat lain agar bisa mengamankan akun | Should |
| US-F10-06 | Sebagai pengguna yang kehilangan perangkat authenticator, saya ingin memakai backup code agar tetap bisa masuk | Must |
| US-F10-07 | Sebagai CW, saya ingin prosedur darurat (break-glass) bila kehilangan perangkat authenticator dan semua backup code agar tidak terkunci dari sistem | Should |

### F11 — Settings & Profile

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F11-01 | Sebagai pengguna, saya ingin mengubah nama, kontak, jabatan, dan foto profil agar data saya benar | Must |
| US-F11-02 | Sebagai pengguna, saya ingin mengganti password agar bisa memperbarui kredensial | Must |
| US-F11-03 | Sebagai pengguna, saya ingin mengaktifkan atau menonaktifkan 2FA (sesuai kebijakan peran) dan membuat ulang backup code agar autentikasi tetap terkendali | Must |
| US-F11-04 | Sebagai pengguna, saya ingin memilih tema dan preferensi notifikasi agar nyaman memakai sistem | Should |
| US-F11-05 | Sebagai CW, saya ingin mengatur parameter sistem (jam operasional, ambang monitoring, batas peminjaman) agar aturan dapat disesuaikan tanpa mengubah kode | Should |

### F12 — Laporan Kerusakan & Kehilangan

| ID | Cerita | Prioritas |
| --- | --- | --- |
| US-F12-01 | Sebagai murid, saya ingin melaporkan kerusakan/kehilangan lewat form tanpa login agar cepat dan mudah | Must |
| US-F12-02 | Sebagai murid, saya ingin memindai QR code di lab agar form langsung terisi lab (dan aset) yang benar | Should |
| US-F12-03 | Sebagai murid, saya ingin nomor tiket dan halaman cek status agar tahu laporan saya ditangani | Should |
| US-F12-04 | Sebagai SL/KL, saya ingin daftar laporan lab saya agar bisa memverifikasi dan menindaklanjuti | Must |
| US-F12-05 | Sebagai SL, saya ingin mengubah status laporan dan menambah catatan agar progres terdokumentasi | Must |
| US-F12-06 | Sebagai KP/CW, saya ingin melihat laporan semua lab agar bisa memantau kejadian berulang | Must |
| US-F12-07 | Sebagai SL, saya ingin laporan terverifikasi memperbarui kondisi aset terkait agar inventaris tetap akurat | Must |

---

## 7. Functional Requirements

Kolom **Role** menunjukkan peran yang boleh melakukan fungsi tersebut (selalu dalam batas lab scope untuk KL/SL).

### F01 — Dashboard Monitor

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F01-01 | Sistem menampilkan CPU (%), RAM terpakai/total, disk terpakai/total, load average, dan uptime server | Must | CW, KP | US-F01-01 |
| FR-F01-02 | Sistem menampilkan status layanan (PostgreSQL, Redis, SeaweedFS, antrean/worker, SMTP) beserta waktu pengecekan terakhir dan pemakaian kuota penyimpanan | Must | CW, KP | US-F01-02 |
| FR-F01-03 | Sistem menampilkan grafik riwayat CPU/RAM/disk (24 jam dan 7 hari) | Should | CW, KP | US-F01-01 |
| FR-F01-04 | Sistem menampilkan ringkasan inventaris: total aset, per kondisi, stok menipis, per lab | Must | Semua pengelola | US-F01-03, US-F01-04 |
| FR-F01-05 | Sistem menampilkan ringkasan operasional: peminjaman menunggu approval, alat sedang dipinjam/terlambat, laporan terbuka, jadwal hari ini | Must | Semua pengelola | US-F01-04 |
| FR-F01-06 | Sistem menyediakan filter lab; peran lab-scoped otomatis dibatasi ke lab miliknya | Must | Semua pengelola | US-F01-04 |
| FR-F01-07 | Sistem menandai metrik yang melewati ambang dengan peringatan visual | Should | CW, KP | US-F01-05 |

### F02 — Inventaris Lab

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F02-01 | Sistem mendukung tambah, lihat, ubah, dan hapus (soft delete) aset dengan field wajib: kode, nama, kategori, lab, kondisi, status | Must | CW, KP, KL, SL | US-F02-01, US-F02-02 |
| FR-F02-02 | Kode aset unik secara global dan dapat dibuat otomatis dengan format yang dikonfigurasi | Must | CW, KP, KL, SL | US-F02-01 |
| FR-F02-03 | Sistem menyediakan pencarian, filter (lab, kategori, kondisi, status), sortir, dan pagination | Must | CW, KP, KL, SL | US-F02-03 |
| FR-F02-04 | Sistem mendukung unggah foto aset | Should | CW, KP, KL, SL | US-F02-04 |
| FR-F02-05 | Sistem membuat QR code per aset yang dapat dicetak sebagai label | Should | CW, KP, KL, SL | US-F02-04 |
| FR-F02-06 | Sistem memindahkan aset antar lab dan mencatat riwayat perpindahan | Should | CW, KP | US-F02-05 |
| FR-F02-07 | Sistem menyimpan riwayat perubahan aset (timeline) | Must | CW, KP, KL, SL | US-F02-01 |
| FR-F02-08 | Sistem mendukung impor massal (CSV/XLSX) dengan pratinjau dan validasi (parsing berkas di browser agar server tetap responsif), serta ekspor (ekspor besar diproses di latar) | Should | CW, KP, KL, SL | US-F02-06 |
| FR-F02-09 | Sistem membuat laporan tingkat inventaris (jumlah per kondisi, kategori, lab) yang dapat diekspor | Should | CW, KP, KL, SL | US-F02-07 |

### F03 — Peminjaman Lab

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F03-01 | Sistem menyediakan form pencatatan peminjaman lab atas nama peminjam: lab, tanggal, jam mulai/selesai, tujuan, jumlah peserta, dan identitas peminjam (jenis, nama, kelas untuk murid, kontak opsional) | Must | CW, KP, KL, SL | US-F03-01 |
| FR-F03-02 | Sistem memeriksa ketersediaan dan menolak waktu yang bentrok dengan jadwal yang ada | Must | CW, KP, KL, SL | US-F03-02 |
| FR-F03-03 | Sistem menampilkan daftar peminjaman (filter status/lab/tanggal/peminjam), riwayat per peminjam dan per lab, dan kalender | Must | CW, KP, KL, SL | US-F03-02, US-F03-05 |
| FR-F03-04 | Sistem mendukung setujui, tolak (wajib alasan), dan ubah pengajuan; hanya CW, KP, KL, dan SL yang dapat menyetujui (guru dan murid tidak memiliki akun), termasuk peminjaman yang dicatatnya sendiri; KL dan SL hanya pada lab yang di-assign; persetujuan sendiri tetap tercatat (dikonfirmasi 25 dan 29 Okt 2026) | Must | CW, KP, KL, SL | US-F03-03, US-F03-04 |
| FR-F03-05 | Sistem mendukung pembatalan oleh pengelola (dengan alasan) sebelum peminjaman mulai | Must | CW, KP, KL, SL | US-F03-05 |
| FR-F03-06 | Peminjaman yang disetujui otomatis menjadi blok pada jadwal lab | Must | Sistem | US-F03-02 |
| FR-F03-07 | Sistem mengirim email ke penanggung jawab lab saat peminjaman dicatat tanpa langsung disetujui, dan ke pencatat saat peminjaman disetujui, ditolak, atau dibatalkan oleh pengelola lain; peminjam tidak menerima email karena tidak memiliki akun | Should | Sistem | US-F03-06 |
| FR-F03-08 | Sistem membatalkan otomatis peminjaman berstatus diajukan yang waktu mulainya telah lewat | Should | Sistem | US-F03-03 |
| FR-F03-09 | Pengelola dapat mengedit peminjaman lab yang belum selesai, termasuk identitas peminjam (guru, murid, atau lainnya; nama wajib, kelas wajib untuk murid, kontak opsional), serta memilih "langsung disetujui" saat mencatat | Must | CW, KP, KL, SL | US-F03-07 |
| FR-F03-10 | Setiap keputusan setuju/tolak mencatat pelaku dan waktu (`decided_by`, `decided_at`) dan masuk audit log (`booking.approve`/`booking.reject`); detail menampilkan "Disetujui oleh ... pada ..." | Must | Sistem | US-F03-03 |
| FR-F03-11 | Pengelola dapat menandai peminjaman lab selesai (dari Disetujui/Berlangsung); pelaku dan waktu tercatat | Must | CW, KP, KL, SL | US-F03-08 |
| FR-F03-12 | Peminjaman berstatus akhir (Selesai, Ditolak, Dibatalkan) otomatis diarsipkan: tidak tampil di tabel utama dan hanya tersedia di tab Arsip (read-only) serta laporan | Must | Sistem | US-F03-08 |

### F04 — Jadwal Lab

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F04-01 | Sistem mendukung pembuatan jadwal tunggal (judul, tipe, lab, waktu) | Must | CW, KP, KL, SL | US-F04-01 |
| FR-F04-02 | Sistem mendukung jadwal berulang (mingguan, sampai tanggal tertentu) | Must | CW, KP, KL, SL | US-F04-01 |
| FR-F04-03 | Sistem menampilkan kalender hari/minggu/bulan per lab dan gabungan semua lab (peran global) | Must | Semua | US-F04-02, US-F04-03 |
| FR-F04-04 | Sistem mendukung ubah/batalkan satu sesi atau seluruh seri | Should | CW, KP, KL, SL | US-F04-04 |
| FR-F04-05 | Sistem menolak jadwal yang bentrok dalam lab yang sama | Must | Sistem | US-F04-01 |
| FR-F04-06 | Sistem memberi warna/label menurut tipe (KBM, ujian, kegiatan, maintenance, peminjaman) | Should | Semua | US-F04-02 |
| FR-F04-07 | Sistem mengirim notifikasi perubahan jadwal ke pihak terkait dan mendukung ekspor/cetak | Should | CW, KP, KL, SL | US-F04-05 |

### F05 — Peminjaman Alat Lab

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F05-01 | Sistem menyediakan form pencatatan peminjaman alat atas nama peminjam: alat (dari inventaris), jumlah, tanggal pinjam, rencana kembali, tujuan, dan identitas peminjam | Must | CW, KP, KL, SL | US-F05-01 |
| FR-F05-02 | Sistem memvalidasi stok tersedia dan kondisi alat yang boleh dipinjam | Must | Sistem | US-F05-01 |
| FR-F05-03 | Sistem mendukung setujui, tolak (wajib alasan), dan ubah pengajuan; pemberi izin tercatat; pengelola dapat menyetujui peminjaman yang dicatatnya sendiri dalam lab scope-nya | Must | CW, KP, KL, SL | US-F05-02 |
| FR-F05-04 | Saat serah terima, sistem mencatat kondisi keluar, pengelola yang menyerahkan, dan foto opsional | Must | CW, KP, KL, SL | US-F05-02 |
| FR-F05-05 | Saat pengembalian, sistem mencatat kondisi masuk, catatan, foto opsional, dan memperbarui stok/status aset | Must | CW, KP, KL, SL | US-F05-03 |
| FR-F05-06 | Sistem mengelola status: diajukan, disetujui, dipinjam, dikembalikan, ditolak, dibatalkan, serta indikator terlambat | Must | Sistem | US-F05-04 |
| FR-F05-07 | Sistem mengirim pengingat jatuh tempo dan keterlambatan lewat email ke pencatat dan penanggung jawab lab (peminjam tidak memiliki akun) | Should | Sistem | US-F05-05 |
| FR-F05-08 | Sistem membuat laporan penggunaan dan ketersediaan alat yang dapat diekspor | Should | CW, KP, KL, SL | US-F05-06 |
| FR-F05-09 | Pengelola dapat mengedit peminjaman alat yang belum dikembalikan, termasuk identitas peminjam (guru, murid, atau lainnya), serta memilih "langsung disetujui" saat mencatat | Must | CW, KP, KL, SL | US-F05-07 |
| FR-F05-10 | Setiap keputusan setuju/tolak peminjaman alat mencatat pelaku dan waktu (`approved_by`, `approved_at`) dan masuk audit log (`loan.approve`/`loan.reject`) | Must | Sistem | US-F05-02 |
| FR-F05-11 | Peminjaman alat berstatus akhir (Dikembalikan, Ditolak, Dibatalkan) otomatis diarsipkan: tidak tampil di tabel utama dan hanya tersedia di tab Arsip (read-only) serta laporan | Must | Sistem | US-F05-08 |

### F06 — Storage & Documents

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F06-01 | Sistem menyediakan folder per lab dan folder umum dengan struktur bersarang | Must | CW, KP, KL, SL | US-F06-01 |
| FR-F06-02 | Sistem mendukung unggah multi-file (drag-and-drop) dengan indikator progres | Must | CW, KP, KL, SL | US-F06-01 |
| FR-F06-03 | Sistem memvalidasi tipe dan ukuran file | Must | Sistem | US-F06-01 |
| FR-F06-04 | Sistem menyediakan pratinjau (PDF/gambar) melalui rute berkas yang memeriksa otorisasi pada setiap permintaan dan dapat di-cache browser (ETag; gambar tidak diunduh ulang), serta unduh melalui URL bertanda tangan berumur pendek | Must | Menurut visibilitas | US-F06-04 |
| FR-F06-05 | Sistem menyimpan metadata dokumen: judul, deskripsi, kategori | Should | CW, KP, KL, SL | US-F06-01 |
| FR-F06-06 | Sistem menerapkan visibilitas dokumen (lab, khusus admin, semua pengguna) dan lab scope | Must | Sistem | US-F06-02, US-F06-03 |
| FR-F06-07 | Sistem mendukung ubah nama, pindah, hapus ke trash, dan pulihkan | Should | CW, KP, KL, SL | US-F06-05 |
| FR-F06-08 | Sistem menyediakan pencarian dokumen dan indikator pemakaian penyimpanan terhadap kuota | Should | CW, KP, KL, SL | US-F06-06 |
| FR-F06-09 | Sistem membatasi total penyimpanan sesuai `STORAGE_QUOTA_MB` di `.env` (development 1024 MB): unggahan ditolak dengan pesan jelas bila kuota terlampaui, dan peringatan ditampilkan saat pemakaian mencapai 80% | Must | Sistem | US-F06-07 |

### F07 — Add/Delete Ruangan

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F07-01 | Sistem mendukung tambah ruangan: kode unik, nama, deskripsi, lokasi, kapasitas; hanya Creator Web | Must | CW | US-F07-01 |
| FR-F07-02 | Sistem mendukung ubah data ruangan | Must | CW | US-F07-01 |
| FR-F07-03 | Sistem mendukung penetapan dan pencabutan penanggung jawab ruangan (assignment lab, lewat Manajemen User) | Must | CW | US-F07-02 |
| FR-F07-04 | Sistem mengarsipkan ruangan setelah memvalidasi tidak ada aset aktif, jadwal mendatang, atau peminjaman aktif | Must | CW | US-F07-03 |
| FR-F07-05 | Sistem menghapus permanen hanya ruangan tanpa relasi apa pun, dengan konfirmasi berlapis | Should | CW | US-F07-04 |
| FR-F07-06 | Sistem memulihkan ruangan yang diarsipkan | Could | CW | US-F07-03 |

### F08 — Riwayat Aktivitas

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F08-01 | Sistem mencatat otomatis aksi penting (siapa, aksi, entitas, waktu, lab, IP, perangkat) | Must | Sistem | US-F08-01 |
| FR-F08-02 | Sistem menampilkan daftar log dengan filter (user, lab, aksi, tanggal), pencarian, dan paginasi (rentang tanggal bawaan 30 hari terakhir, dapat diperlebar lewat filter tanggal) [USULAN] | Must | CW, KP, KL | US-F08-03 |
| FR-F08-03 | CW dan KP melihat semua log; KL melihat log pada lab yang di-assign (berdasarkan `lab_id` log) ditambah log miliknya; SL hanya log miliknya (ditegakkan di server) | Must | CW, KP, KL, SL | US-F08-01, US-F08-02 |
| FR-F08-04 | Sistem menampilkan detail log termasuk ringkasan data sebelum/sesudah | Should | CW, KP, KL | US-F08-01 |
| FR-F08-05 | Sistem mengekspor log terfilter ke CSV; ekspor besar (lebih dari 5.000 baris) diproses di latar dan tautan unduh tersedia sementara (24 jam) [USULAN] | Should | CW, KP, KL | US-F08-04 |
| FR-F08-06 | Log tidak dapat diubah atau dihapus melalui antarmuka maupun API | Must | Sistem | US-F08-01 |

### F09 — Manajemen User

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F09-01 | Sistem menampilkan daftar user dengan filter role, lab, status, dan pencarian; user yang dihapus disembunyikan dari daftar utama dan tampil di tab Dihapus | Must | CW | US-F09-04 |
| FR-F09-02 | Sistem menambah user lewat fitur Undang user: nama, email, role, dan lab yang di-assign; akun dibuat tanpa password dan berstatus Menunggu aktivasi sampai magic link dipakai | Must | CW | US-F09-01 |
| FR-F09-03 | Sistem mengirim email undangan berisi magic link sekali pakai (berlaku 48 jam [USULAN]) melalui Nodemailer (Gmail App Password) dengan template Handlebars | Must | Sistem | US-F09-01 |
| FR-F09-04 | Penerima magic link masuk lalu menyelesaikan aktivasi: mengatur password, melengkapi profil, dan setup 2FA (wajib hanya untuk Creator Web; peran lain dapat mengaktifkannya kelak di Pengaturan) | Must | User baru | US-F09-05 |
| FR-F09-05 | Sistem mendukung ubah data user serta aktif/nonaktif | Must | CW | US-F09-04 |
| FR-F09-06 | Penghapusan user selalu **soft delete**: user ditandai dihapus dan dinonaktifkan, sesi dicabut, data historis dan log tetap terhubung; tidak ada hard delete (juga diblokir di basis data) | Must | CW | US-F09-04 |
| FR-F09-07 | Hanya Creator Web yang dapat mengubah role user lain; tidak dapat mengubah role diri sendiri | Must | CW | US-F09-02 |
| FR-F09-08 | Sistem mendukung assign dan pencabutan lab per user | Must | CW | US-F09-03 |
| FR-F09-09 | Sistem mendukung kirim ulang magic link, penghapusan akun yang belum diaktifkan, dan reset 2FA user (tercatat di audit) | Should | CW | US-F09-06, US-F09-07 |
| FR-F09-10 | Tab Dihapus menampilkan user yang dihapus dan aksi **Pulihkan**: akun kembali berstatus Menunggu aktivasi, password lama tidak berlaku, assignment lab tidak otomatis kembali | Must | CW | US-F09-08 |
| FR-F09-11 | Pemulihan mengirim **magic link pemulihan** sekali pakai (48 jam [USULAN]) lewat template email Handlebars; **hanya Creator Web** yang dapat mengirimnya; dapat dikirim ulang (maksimal 5 per hari) | Must | CW | US-F09-08 |
| FR-F09-12 | Email milik akun yang dihapus tetap terpakai: mengundang email yang sama ditolak dengan petunjuk memulihkan akun dari tab Dihapus | Must | Sistem | US-F09-08 |

### F10 — Authentication

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F10-01 | Sistem mendukung login email + password dengan pesan error generik | Must | Semua | US-F10-01 |
| FR-F10-02 | Sistem mendukung 2FA TOTP (aplikasi authenticator) dan backup code sekali pakai sebagai faktor tambahan setelah password | Must | Semua | US-F10-02, US-F10-06 |
| FR-F10-03 | Sistem mendukung lupa password: tautan reset sekali pakai berbatas waktu lewat email | Must | Semua | US-F10-03 |
| FR-F10-04 | Sistem membatasi percobaan login, permintaan reset password, dan verifikasi 2FA (rate limit per IP dan pembatasan verifikasi 2FA) | Must | Sistem | US-F10-01 |
| FR-F10-05 | Sistem menyediakan manajemen sesi: daftar sesi, logout, logout semua perangkat | Should | Semua | US-F10-05 |
| FR-F10-06 | Sistem menerapkan kebijakan password (panjang minimum dan penolakan password yang pernah bocor, bila layanan pemeriksaan dapat dijangkau [OPEN]) | Must | Sistem | US-F10-01 |
| FR-F10-07 | Sistem mewajibkan 2FA hanya untuk Creator Web (belum aktif: diarahkan ke setup 2FA sebelum panel dapat dipakai); peran lain opsional dan dapat mengaktifkannya di Pengaturan; semua halaman panel dilindungi dari akses tanpa sesi | Must | Sistem | US-F10-04 |
| FR-F10-08 | Sistem meminta password saat ini untuk ubah password dan nonaktifkan 2FA, serta konfirmasi eksplisit untuk hapus user | Should | Semua | US-F10-02 |
| FR-F10-09 | Sistem menyediakan prosedur darurat Creator Web (reset 2FA lewat skrip CLI server-only, teraudit, bukan endpoint HTTP, tanpa menu di UI) bila perangkat authenticator dan semua backup code hilang; hanya Creator Web yang dapat menjalankannya, peran lain termasuk Kaprog tidak memiliki akses (dikonfirmasi 25 Okt 2026) | Should | CW (akses server) | US-F10-07 |

> **Catatan implementasi F09–F11.** Seluruh fungsi identitas (login, sesi, 2FA, reset password, role, pembuatan dan penonaktifan user, magic link) dibangun di atas **Better Auth** dan pluginnya, bukan auth buatan sendiri (SDD Bagian 10; alasan di `04_AUDIT.md`). Aturan khusus produk (cakupan lab, perlindungan Creator Web, kewajiban 2FA khusus Creator Web, soft delete user) dipasang pada titik ekstensi Better Auth.

### F11 — Settings & Profile

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F11-01 | Pengguna dapat mengubah nama, telepon, jabatan, dan foto profil | Must | Semua | US-F11-01 |
| FR-F11-02 | Pengguna dapat mengganti password dengan memasukkan password lama dan baru | Must | Semua | US-F11-02 |
| FR-F11-03 | Pengguna dapat mengaktifkan/menonaktifkan 2FA (Creator Web tidak dapat menonaktifkannya) dan membuat ulang backup code; Kaprog dan peran lain mengaktifkannya sendiri di Pengaturan → Keamanan | Must | Semua | US-F11-03 |
| FR-F11-04 | Pengguna dapat melihat sesi aktif dan mengakhiri sesi lain | Should | Semua | US-F10-05 |
| FR-F11-05 | Pengguna dapat memilih tema (terang/gelap/sistem) dan preferensi notifikasi email | Should | Semua | US-F11-04 |
| FR-F11-06 | Pengelola global dapat mengatur parameter sistem (nama sekolah, logo, jam operasional [default 07.00–17.00 WIB], ambang monitoring, batas peminjaman); kuota storage diatur di `.env`, bukan di antarmuka | Should | CW (KP: sebagian [OPEN]) | US-F11-05 |

### F12 — Laporan Kerusakan & Kehilangan

| ID | Requirement | Prioritas | Role | Story |
| --- | --- | --- | --- | --- |
| FR-F12-01 | Sistem menyediakan form publik tanpa login: lab, jenis (rusak/hilang), aset (opsional), deskripsi, foto, nama dan kelas pelapor | Must | MR | US-F12-01 |
| FR-F12-02 | Sistem menyediakan QR code per lab/aset yang membuka form dengan lab/aset terisi | Should | CW, KP, KL, SL | US-F12-02 |
| FR-F12-03 | Sistem melindungi form dengan captcha, rate limit per IP, honeypot, dan validasi input | Must | Sistem | US-F12-01 |
| FR-F12-04 | Sistem membuat nomor tiket dan menyediakan halaman cek status terbatas | Should | MR | US-F12-03 |
| FR-F12-05 | Sistem menampilkan daftar laporan dengan filter status/lab/jenis menurut lab scope | Must | CW, KP, KL, SL | US-F12-04, US-F12-06 |
| FR-F12-06 | Sistem mengelola status: baru, diverifikasi, ditangani, selesai, ditolak, dengan catatan wajib saat ditolak/selesai | Must | CW, KP, KL, SL | US-F12-05 |
| FR-F12-07 | Sistem mendukung penugasan ke staf dan komentar internal | Should | CW, KP, KL, SL | US-F12-05 |
| FR-F12-08 | Saat laporan terhadap aset diverifikasi, sistem menawarkan pembaruan kondisi/status aset | Must | CW, KP, KL, SL | US-F12-07 |
| FR-F12-09 | Sistem mengirim email ke penanggung jawab lab saat ada laporan baru dan ke pelapor (jika mengisi email) saat status berubah | Should | Sistem | US-F12-04 |

---

## 8. Non-Functional Requirements

> Catatan: angka performa dan aturan keamanan di bawah merupakan **target awal [USULAN]** yang perlu disesuaikan dengan kebutuhan dan kondisi server sekolah.

| ID | Kategori | Requirement | Cara verifikasi |
| --- | --- | --- | --- |
| NFR-PERF-01 | Performa | Halaman utama panel dan aksi umum memberi respons ≤ 2 detik (p95) pada kondisi normal | Lighthouse, log, uji beban ringan |
| NFR-PERF-02 | Performa | Mendukung sampai 50 pengguna bersamaan tanpa penurunan performa berarti | Uji beban (k6) |
| NFR-PERF-03 | Performa | Daftar bertabel (aset, log) memakai paginasi halaman (`page`, `per_page`; bawaan 10, maksimum 100) dengan total item dan total halaman; halaman 50 baris ≤ 1 detik di sisi server | Uji query dan profiling |
| NFR-PERF-04 | Performa | **Cache bersyarat**: respons baca memuat ETag; permintaan berikutnya yang tidak berubah dijawab `304 Not Modified` tanpa isi dan klien memakai salinan lokal; data berubah → respons baru menggantikan salinan lama. Target: p95 respons 304 ≤ 80 ms, 200 dari cache server ≤ 150 ms, 200 tanpa cache ≤ 300 ms, rasio 304 ≥ 60% pada permintaan bersyarat [USULAN] | Uji integrasi T-40..T-47, metrik server |
| NFR-PERF-05 | Performa | **Cache browser**: data berat yang jarang berubah (gambar, berkas, data referensi) disimpan di browser dan tidak diunduh ulang selama belum berubah; cache dibersihkan saat logout atau pergantian pengguna sehingga tidak ada data yang terbaca pengguna lain | T-48, T-51 |
| NFR-PERF-06 | Performa | **Konsistensi cache**: setelah data diubah, tampilan pengguna yang mengubahnya langsung mutakhir dan pengguna lain mendapat data baru paling lambat pada pengambilan berikutnya; kegagalan cache tidak boleh menampilkan data salah (turun ke tanpa-cache) | T-41, T-45, T-46, T-50 |
| NFR-PERF-07 | Performa | **Timeout semua aksi**: setiap operasi (baca, mutasi, autentikasi, unggah, ekspor, layanan luar) memiliki batas waktu; operasi yang melewatinya berhenti dengan pesan jelas dan dapat dicoba ulang, bukan menggantung. Angka per kelas operasi di `07_API_STANDARD.md` Bagian 8 [USULAN] | Uji integrasi dan beban |
| NFR-PERF-08 | Performa | **Tanpa N+1**: jumlah query database per endpoint tidak bertambah seiring jumlah baris dan berada dalam anggaran yang ditetapkan | T-49 |
| NFR-CON-01 | Konkurensi | **Server tetap responsif**: pekerjaan berat (ekspor besar, pemrosesan gambar massal, hash) tidak boleh memblokir proses utama; dijalankan di worker atau browser; keterlambatan event loop p99 ≤ 100 ms [USULAN] | T-52..T-58, pemantauan |
| NFR-API-01 | Antarmuka | **Request dan respons standar**: semua respons JSON memakai amplop sukses (`status`, `code`, `message`, `request_id`, `timestamp`, `data`, `pagination`) atau amplop error (`status`, `code`, `message`, `error_code`, `request_id`, `timestamp`, `errors`); kode status HTTP (2xx, 3xx, 4xx, 5xx) bermakna dan sama dengan `code`; kode error aplikasi (`ERR_…`) stabil; header, paginasi halaman, dan format waktu seragam di semua endpoint | Lint kontrak, uji integrasi (T-60, T-62) |
| NFR-API-02 | Antarmuka | **Dokumentasi OpenAPI (JSON)** untuk seluruh endpoint HTTP (parameter path/query/header/cookie, body, respons, status), selalu sinkron dengan kode | Lint OpenAPI di CI, tes drift |
| NFR-API-03 | Antarmuka | **Penamaan dan pesan seragam**: semua kunci JSON, parameter query, dan parameter path memakai `snake_case`; pesan sukses dan error berbahasa Indonesia, tetap per operasi atau kode, dan tidak memuat detail internal; informasi debug tidak pernah dikirim di staging dan produksi | Lint OpenAPI, tes kontrak (T-59, T-60) |
| NFR-SEC-01 | Keamanan | Password disimpan dengan hashing Argon2id; token magic link/reset dan secret 2FA dilindungi mekanisme bawaan Better Auth (tidak ada skema hash/enkripsi buatan sendiri) | Review kode, uji integrasi |
| NFR-SEC-02 | Keamanan | Seluruh akses melalui HTTPS; cookie sesi httpOnly, secure, sameSite | Pemeriksaan header |
| NFR-SEC-03 | Keamanan | Otorisasi (peran + lab scope) ditegakkan di sisi server pada setiap data, termasuk saat endpoint autentikasi/admin dipanggil langsung (tanpa melalui antarmuka) | Uji otorisasi otomatis, uji keamanan endpoint langsung |
| NFR-SEC-04 | Keamanan | 2FA wajib untuk Creator Web (opsional untuk peran lain); rate limit pada login, reset password, aktivasi magic link, verifikasi 2FA, dan form publik | Uji fungsional |
| NFR-SEC-05 | Keamanan | Input divalidasi (Zod) dan disanitasi; proteksi XSS, CSRF, SQL injection, dan IDOR | Uji keamanan, audit dependensi |
| NFR-SEC-06 | Keamanan | Data sensitif (secret 2FA) terenkripsi; secret aplikasi tidak disimpan di repository | Review konfigurasi |
| NFR-SEC-07 | Keamanan | Upload file divalidasi tipe/ukuran; bucket SeaweedFS privat; akses lewat URL bertanda tangan | Uji upload |
| NFR-CAP-01 | Kapasitas | Total penyimpanan dibatasi `STORAGE_QUOTA_MB` dari `.env` (development 1024 MB; production diatur Creator Web); unggahan ditolak saat kuota penuh, peringatan pada 80% | Uji upload dan konkurensi |
| NFR-SCL-01 | Skalabilitas | Arsitektur modular; menambah lab, user, atau aset tidak memerlukan perubahan kode | Tinjauan arsitektur |
| NFR-SCL-02 | Skalabilitas | Aplikasi stateless sehingga dapat dijalankan lebih dari satu instance | Tinjauan arsitektur |
| NFR-AVL-01 | Ketersediaan | Ketersediaan ≥ 99% pada jam sekolah (07.00–17.00 WIB) | Pemantauan uptime |
| NFR-AVL-02 | Ketersediaan | Backup database harian dan backup berkala objek storage; RPO ≤ 24 jam, RTO ≤ 4 jam | Uji restore berkala |
| NFR-ACC-01 | Aksesibilitas | Mengikuti WCAG 2.1 level AA untuk komponen utama (kontras, fokus keyboard, label form) | Audit aksesibilitas |
| NFR-USB-01 | Usability | Antarmuka responsif (HP, tablet, laptop); aksi utama dapat dilakukan ≤ 3 klik dari dashboard | UAT |
| NFR-USB-02 | Usability | Setiap halaman memiliki state loading, kosong, dan error yang jelas | UAT |
| NFR-MNT-01 | Maintainability | Kode modular per fitur, TypeScript strict, lint/format otomatis | CI |
| NFR-MNT-02 | Maintainability | CI/CD otomatis (lint, typecheck, test, build, deploy); cakupan test unit service ≥ 70% [USULAN] | CI |
| NFR-OBS-01 | Observabilitas | Error dilacak (Sentry), log terstruktur, health check layanan | Pemeriksaan operasional |
| NFR-CMP-01 | Kepatuhan | Data pribadi dikumpulkan seminimal mungkin; akses dan retensi diatur (selaras prinsip UU PDP) | Tinjauan kebijakan |
| NFR-CMT-01 | Kompatibilitas | Mendukung versi terbaru Chrome, Edge, Firefox, Safari, dan Chrome Android | Uji manual lintas browser |
| NFR-LOC-01 | Lokalisasi | Antarmuka Bahasa Indonesia; zona waktu Asia/Jakarta; format tanggal lokal | UAT |

---

## 9. User Flow

### UF-01 Login dengan 2FA

```mermaid
flowchart TD
  A["Buka halaman login"] --> B["Isi email dan password"]
  B --> C{"Kredensial valid?"}
  C -- "Tidak" --> D["Pesan generik, hitung percobaan"]
  D --> E{"Batas percobaan terlewati?"}
  E -- "Ya" --> F["Blokir sementara dari IP itu (429), catat audit"]
  E -- "Tidak" --> B
  C -- "Ya" --> G{"2FA aktif?"}
  G -- "Tidak" --> H{"Akun Creator Web? (2FA wajib)"}
  H -- "Ya" --> I["Arahkan ke setup 2FA"]
  I --> J["Buat sesi, catat audit"]
  H -- "Tidak" --> J
  G -- "Ya" --> K["Input kode TOTP atau backup code"]
  K --> L{"Kode valid?"}
  L -- "Tidak" --> K
  L -- "Ya" --> J
  J --> M["Masuk dashboard sesuai peran"]
```

Alur alternatif: akun nonaktif atau dihapus ditolak dengan pesan generik; backup code yang dipakai langsung dihanguskan. Faktor 2FA adalah aplikasi authenticator (TOTP) atau backup code, ditambah password. Hanya Creator Web yang wajib 2FA; Kaprog dan peran lain tanpa 2FA langsung masuk dan dapat mengaktifkannya sendiri di Pengaturan → Keamanan.

### UF-02 Lupa password

```mermaid
flowchart TD
  A["Klik Lupa password"] --> B["Masukkan email"]
  B --> C["Tampilkan pesan netral bahwa email dikirim jika terdaftar"]
  C --> D["Sistem mengantre email tautan reset"]
  D --> E["Pengguna membuka tautan"]
  E --> F{"Token valid dan belum kedaluwarsa?"}
  F -- "Tidak" --> G["Tampilkan tautan tidak valid, minta ulang"]
  F -- "Ya" --> H["Isi password baru sesuai kebijakan"]
  H --> I["Simpan, cabut semua sesi lama, catat audit"]
  I --> J["Arahkan ke login"]
```

### UF-03 Menambah user lewat undangan (magic link)

```mermaid
flowchart TD
  A["Creator Web buka Manajemen User"] --> B["Klik Undang user"]
  B --> C["Isi nama, email, role, dan lab"]
  C --> D{"Email sudah terdaftar?"}
  D -- "Ya, akun aktif atau nonaktif" --> X["Tolak: email sudah terdaftar"]
  D -- "Ya, akun dihapus" --> Y["Tolak: arahkan ke tab Dihapus untuk memulihkan"]
  D -- "Tidak" --> E["Sistem membuat akun tanpa password (Menunggu aktivasi)"]
  E --> F["Antre email Handlebars via Gmail berisi magic link"]
  F --> G["Penerima membuka magic link"]
  G --> H{"Link valid dan belum kedaluwarsa?"}
  H -- "Tidak" --> I["Minta Creator Web kirim ulang"]
  H -- "Ya" --> J["Masuk otomatis, atur password, lengkapi profil"]
  J --> K["Tawarkan aktivasi 2FA (opsional, bisa di Pengaturan)"]
  K --> L["Akun aktif, catat audit"]
```

Alur alternatif: Creator Web dapat mengirim ulang magic link (maksimal 5 kali per hari [USULAN]) atau menghapus akun yang belum diaktifkan. Hanya Creator Web yang dapat membuka alur ini; Kaprog dan peran lain tidak memiliki menu maupun endpoint Manajemen User.

### UF-04 Peminjaman lab

```mermaid
flowchart TD
  A["Guru atau murid melapor ke pengelola (CW, KP, KL, SL)"] --> B["Pengelola buka Peminjaman Lab, pilih lab, tanggal, jam"]
  B --> C{"Waktu tersedia?"}
  C -- "Tidak" --> D["Tampilkan bentrok, pilih waktu lain"]
  D --> B
  C -- "Ya" --> E["Isi identitas peminjam (jenis, nama, kelas untuk murid), tujuan, jumlah peserta"]
  E --> Q{"Langsung disetujui?"}
  Q -- "Tidak" --> F["Status DIAJUKAN, notifikasi ke penanggung jawab lab lain"]
  F --> G{"Keputusan CW, KP, KL, atau SL dalam lab scope (boleh oleh pencatat sendiri)"}
  G -- "Tolak" --> H["Isi alasan, status DITOLAK, otomatis diarsipkan"]
  G -- "Setujui" --> I["Cek bentrok final dan buat blok jadwal"]
  Q -- "Ya" --> I
  I --> J{"Masih bebas?"}
  J -- "Tidak" --> K["Gagal, informasikan bentrok"]
  J -- "Ya" --> L["Status DISETUJUI, pemberi izin (penanggung jawab) dan waktu tercatat di log"]
  L --> M["Saat waktu mulai: BERLANGSUNG"]
  M --> N["Pengelola menandai SELESAI atau sistem otomatis setelah waktu selesai"]
  N --> O["Otomatis diarsipkan: hilang dari tabel utama, tampil di tab Arsip"]
```

Alur alternatif: pengelola membatalkan sebelum mulai (dengan alasan; blok jadwal dilepas, status DIBATALKAN, diarsipkan); peminjaman berstatus Diajukan yang lewat waktu otomatis dibatalkan; pengelola dapat mengedit peminjaman yang belum selesai. Guru dan murid tidak memiliki akun, sehingga seluruh peminjaman dicatat oleh pengelola dan peminjam tidak menerima email; pengelola yang menyetujui bertanggung jawab atas peminjaman itu.

### UF-05 Peminjaman dan pengembalian alat

```mermaid
flowchart TD
  A["Guru atau murid melapor, pengelola (CW, KP, KL, SL) mencatat atas nama peminjam: pilih alat dan jumlah"] --> B{"Stok dan kondisi memenuhi?"}
  B -- "Tidak" --> C["Tolak otomatis dengan alasan"]
  B -- "Ya" --> D["Peminjaman DIAJUKAN (atau langsung DISETUJUI bila pencatat memilih langsung disetujui)"]
  D --> E{"Keputusan CW, KP, KL, atau SL dalam lab scope"}
  E -- "Tolak" --> F["DITOLAK + alasan, otomatis diarsipkan"]
  E -- "Setujui" --> G["DISETUJUI, pemberi izin dan waktu tercatat di log"]
  G --> H["Serah terima: catat kondisi keluar, status DIPINJAM, stok berkurang"]
  H --> I["Pengingat jatuh tempo via email ke pencatat dan penanggung jawab lab"]
  I --> J["Pengembalian: catat kondisi masuk"]
  J --> K{"Kondisi memburuk atau hilang?"}
  K -- "Ya" --> L["Perbarui kondisi aset dan buat laporan internal"]
  K -- "Tidak" --> M["Stok kembali, status DIKEMBALIKAN"]
  L --> M
  M --> N["Otomatis diarsipkan: hilang dari tabel utama, tampil di tab Arsip"]
```

### UF-06 Laporan kerusakan/kehilangan oleh murid

```mermaid
flowchart TD
  A["Murid pindai QR di lab atau buka tautan"] --> B["Form publik terisi lab/aset"]
  B --> C["Isi jenis, deskripsi, foto, nama, kelas"]
  C --> D["Lolos captcha dan rate limit?"]
  D -- "Tidak" --> E["Tolak, minta ulang"]
  D -- "Ya" --> F["Buat laporan BARU dan nomor tiket"]
  F --> G["Email ke penanggung jawab lab"]
  G --> H["Staf verifikasi"]
  H --> I{"Valid?"}
  I -- "Tidak" --> J["DITOLAK + catatan"]
  I -- "Ya" --> K["DIVERIFIKASI, tawarkan update kondisi aset"]
  K --> L["DITANGANI, lalu SELESAI + catatan penyelesaian"]
```

### UF-07 Upload dokumen

```mermaid
flowchart TD
  A["Pilih folder lab"] --> B["Drag-and-drop file"]
  B --> C{"Tipe dan ukuran valid?"}
  C -- "Tidak" --> D["Tampilkan error per file"]
  C -- "Ya" --> E["Minta izin upload ke server"]
  E --> F["Upload langsung ke storage"]
  F --> G["Konfirmasi dan simpan metadata"]
  G --> H["Atur kategori dan visibilitas"]
  H --> I["Dokumen muncul di daftar, catat audit"]
```

### UF-08 Tambah dan arsip ruangan

```mermaid
flowchart TD
  A["Creator Web buka Ruangan"] --> B{"Aksi"}
  B -- "Tambah" --> C["Isi kode, nama, lokasi, kapasitas, penanggung jawab"]
  C --> D["Simpan, ruangan aktif, catat audit"]
  B -- "Arsip" --> E["Sistem cek aset aktif, jadwal mendatang, peminjaman aktif"]
  E --> F{"Ada dependensi?"}
  F -- "Ya" --> G["Tampilkan daftar yang harus dipindahkan atau diselesaikan"]
  F -- "Tidak" --> H["Konfirmasi dengan mengetik kode ruangan"]
  H --> I["Ruangan DIARSIPKAN, data historis tetap"]
```

### UF-09 Hapus (soft delete) dan pulihkan user

```mermaid
flowchart TD
  A["Creator Web buka Manajemen User"] --> B{"Aksi"}
  B -- "Hapus" --> C["Konfirmasi dengan mengetik email user"]
  C --> D["Soft delete: tandai dihapus, nonaktif, cabut semua sesi, catat audit"]
  D --> E["User pindah ke tab Dihapus; riwayat dan log tetap utuh"]
  B -- "Pulihkan" --> F["Buka tab Dihapus, pilih user, klik Pulihkan"]
  F --> G["Akun kembali Menunggu aktivasi, password lama tidak berlaku"]
  G --> H["Antre email pemulihan Handlebars berisi magic link sekali pakai"]
  H --> I["User membuka magic link"]
  I --> J{"Link valid dan belum kedaluwarsa?"}
  J -- "Tidak" --> K["Creator Web kirim ulang (maksimal 5 kali per hari)"]
  J -- "Ya" --> L["User mengatur password baru, akun aktif, catat audit"]
  L --> M["Role tetap; Kaprog langsung melihat semua lab; Staf atau Kepala Lab tanpa data lab sampai Creator Web menugaskan ulang lab"]
```

Catatan: tidak ada hard delete (juga diblokir di basis data) sehingga log aktivitas dan data historis tidak terganggu. Email akun yang dihapus tidak dapat diundang ulang; satu-satunya jalan adalah pemulihan. Assignment lab tidak otomatis kembali dan perlu ditetapkan ulang oleh Creator Web (Kaprog berperan global sehingga tidak memerlukan assignment). Role dipertahankan. Bila user sudah mengaktifkan 2FA sebelumnya, 2FA tetap berlaku; bila perangkat authenticator hilang, Creator Web mereset 2FA dari detail user. Riwayat dan persetujuan yang pernah dibuat user tetap terhubung ke akunnya. Hanya Creator Web yang dapat menghapus, memulihkan, dan mengirim magic link pemulihan.

---

## 10. UI/UX Design

### 10.1 Prinsip desain

- **Bersih dan operasional**: tabel data dan filter sebagai pusat; minim dekorasi.
- **Konsisten** memakai komponen shadcn/ui + Tailwind; tema terang/gelap.
- **Kontekstual terhadap peran**: menu dan tombol hanya tampil jika pengguna berhak (penegakan tetap di server).
- **Aman dari kesalahan**: konfirmasi untuk aksi destruktif (ketik kode untuk arsip/hapus ruangan).
- **Umpan balik jelas**: toast (sonner), skeleton loading, empty state dengan ajakan aksi.
- **Responsif**: prioritas HP untuk form laporan murid, dashboard, dan serah terima alat.

### 10.2 Sitemap

```text
Publik
  /laporan/[labCode]        Form laporan kerusakan/kehilangan
  /laporan/status           Cek status tiket
Autentikasi
  /login  /two-factor  /forgot-password  /reset-password  /onboarding
  /setup-2fa                Setup paksa 2FA (Creator Web yang belum mengaktifkan)
Panel (login)
  /dashboard
  /inventaris               daftar, tambah/ubah, detail aset, impor/ekspor
  /peminjaman-lab           daftar aktif + tab Arsip, kalender, catat peminjaman (atas nama), setujui, selesai
  /jadwal                   kalender, jadwal berulang
  /peminjaman-alat          daftar aktif + tab Arsip, catat peminjaman (atas nama), setujui, serah terima, pengembalian
  /dokumen                  folder, upload, trash
  /laporan                  daftar laporan, detail tiket
  /ruangan                  daftar, tambah/ubah, arsip   (hanya CW)
  /aktivitas                riwayat aktivitas
  /pengguna                 tab Aktif dan Dihapus, undang, pulihkan, role dan lab (hanya CW)
  /pengaturan               profil, keamanan, sesi, preferensi, sistem
```

### 10.3 Navigasi per peran

| Menu | CW | KP | KL | SL |
| --- | --- | --- | --- | --- |
| Dashboard | Ya | Ya | Ya | Ya |
| Inventaris | Ya | Ya | Ya | Ya |
| Peminjaman Lab | Ya | Ya | Ya | Ya |
| Jadwal Lab | Ya | Ya | Ya | Ya |
| Peminjaman Alat | Ya | Ya | Ya | Ya |
| Dokumen | Ya | Ya | Ya | Ya |
| Laporan Kerusakan | Ya | Ya | Ya | Ya |
| Ruangan | Ya | Tidak | Tidak | Tidak |
| Riwayat Aktivitas | Semua | Semua | Lab yang di-assign dan milik sendiri | Milik sendiri |
| Pengguna | Ya | Tidak | Tidak | Tidak |
| Pengaturan | Ya | Ya | Ya | Ya |

Tab **Arsip** pada Peminjaman Lab dan Peminjaman Alat tampil untuk CW, KP, KL, dan SL (hanya baca). Tab **Dihapus** pada Pengguna hanya untuk CW.

### 10.4 Wireframe low-fidelity

**Dashboard (peran global)**

```text
+--------------------------------------------------------------+
| SIMLAB TKJ     [Filter lab: Semua v]          [Avatar v]     |
+----------+---------------------------------------------------+
| Dashboard| CPU 23%   RAM 61%   Disk 48%   Uptime 12h         |
| Inventar.| Layanan: DB OK | Redis OK | Storage OK| Email OK  |
| Pinjam   +---------------------------------------------------+
| Jadwal   | Aset total 412 | Baik 380 | Rusak 28 | Hilang 4   |
| Alat     | Menunggu approval 3 | Alat terlambat 2 | Laporan 5|
| Dokumen  +---------------------------------------------------+
| Laporan  | [Grafik CPU/RAM 24 jam]   [Jadwal hari ini]       |
| ...      |                                                   |
+----------+---------------------------------------------------+
```

**Daftar inventaris**

```text
Inventaris                                   [Impor] [Ekspor] [+ Tambah aset]
[Cari...] [Lab v] [Kategori v] [Kondisi v] [Status v]
+--------+---------------+------+----------+--------+-----------+-----+
| Kode   | Nama          | Lab  | Kategori | Kondisi| Status    | Aksi|
+--------+---------------+------+----------+--------+-----------+-----+
|TKJ1-PC-| PC Dell 3050  | TKJ1 | Komputer | Baik   | Tersedia  | ... |
|0001    |               |      |          |        |           |     |
+--------+---------------+------+----------+--------+-----------+-----+
                                     < 1 2 3 ... >  50 per halaman
```

**Peminjaman lab (kalender + panel menunggu keputusan)**

```text
Peminjaman Lab   [Lab: TKJ 1 v]  [Minggu v]   [+ Catat peminjaman]
[Aktif] [Arsip]
+--------------------------------------+-------------------------+
| Sen   Sel   Rab   Kam   Jum          | Menunggu keputusan (3)  |
| [KBM ][     ][KBM ][     ][     ]    | #BK-0012 TKJ1 Kam 09-11 |
| [Pinj][     ][     ][Ujian][    ]    |   [Setujui] [Tolak]     |
+--------------------------------------+-------------------------+
Detail: Disetujui oleh Staf 1 pada 22 Okt 2026 09.12
```

**Manajemen user + dialog undang**

```text
Pengguna   [Aktif] [Dihapus (2)]                  [+ Undang user]
[Cari...] [Role v] [Lab v] [Status v]
+---------------+-----------------+--------------+--------+------+
| Nama          | Email           | Role         | Lab    | Aksi |
+---------------+-----------------+--------------+--------+------+
| Staf 1        | staf1@...       | Staf Lab     | TKJ1   | ...  |
+---------------+-----------------+--------------+--------+------+

Dialog Undang user
  Email   [____________________]
  Role    [Staf Lab v]
  Lab     [x] TKJ1  [ ] TKJ2  [ ] TKJ3  [ ] TIK  [ ] SRV
          [Batal]                     [Kirim undangan]

Tab Dihapus
+---------------+-----------------+-------------+---------+-----------+
| Nama          | Email           | Role        | Dihapus | Aksi      |
+---------------+-----------------+-------------+---------+-----------+
| Staf Lama     | lama@...        | Staf Lab    | 20 Okt  | [Pulihkan]|
+---------------+-----------------+-------------+---------+-----------+
Pulihkan -> konfirmasi -> email magic link pemulihan terkirim

Dialog Catat peminjaman (atas nama peminjam)
  Peminjam  (o) Guru  ( ) Murid  ( ) Lainnya
  Nama      [____________________]   Kelas [______] (wajib untuk murid)
  Kontak    [____________________] (opsional)
  [x] Langsung disetujui
          [Batal]                     [Simpan]
```

**Form laporan publik (HP)**

```text
Laporkan Kerusakan / Kehilangan
Lab      [Lab TKJ 1 (terisi dari QR)]
Jenis    (o) Rusak  ( ) Hilang
Barang   [Pilih dari daftar / ketik nama]
Deskripsi[________________________]
Foto     [+ Tambah foto (maks 3)]
Nama     [______]   Kelas [______]
[ Captcha ]
[ Kirim laporan ]
```

### 10.5 Komponen UI yang dipakai ulang

Data table (sortir, filter, pagination), form field (React Hook Form + Zod), dialog konfirmasi destruktif, kalender, badge status, uploader file, toast, skeleton, empty state, kartu metrik, grafik garis/batang, sidebar dinamis, breadcrumb.

### 10.6 Referensi desain

Gaya mengikuti shadcn/ui (Tailwind v4) dengan tema yang dapat diubah lewat token warna; ikon Lucide; animasi halus seperlunya (Framer Motion) dan menghormati preferensi reduced motion.

---

## 11. Business Rules

| ID | Aturan |
| --- | --- |
| BR-01 | Creator Web adalah satu-satunya super admin permanen: tidak dapat dihapus, dinonaktifkan, atau diubah rolenya oleh siapa pun; akun hanya dibuat lewat seed, tidak lewat UI |
| BR-02 | Hanya Creator Web yang dapat mengubah role user lain; tidak ada yang dapat mengubah role dirinya sendiri |
| BR-03 | Manajemen user (undang, ubah, nonaktifkan, hapus, pulihkan, assign lab, reset 2FA) hanya dapat dilakukan Creator Web; Kaprog dan peran lain tidak memiliki akses menu maupun endpoint Manajemen User; tidak ada yang dapat menyentuh akun Creator Web |
| BR-04 | Peran lab-scoped hanya mengakses data lab pada assignment aktif; tanpa assignment aktif berarti tidak ada akses data lab (bukan semua lab); peran global mengakses semua lab; berlaku di semua fitur dan ditegakkan di server |
| BR-05 | Penanggung jawab lab (assignment lab) ditetapkan hanya oleh Creator Web lewat Manajemen User; satu lab dapat memiliki beberapa penanggung jawab dan satu user dapat memegang beberapa lab |
| BR-06 | Undangan berupa magic link sekali pakai yang berlaku 48 jam [USULAN]; kirim ulang maksimal 5 kali per hari [USULAN]; email yang sudah terdaftar, termasuk email akun yang sudah dihapus (soft delete), tidak dapat diundang lagi (akun terhapus dipulihkan lewat BR-39); akun baru berstatus Menunggu aktivasi sampai magic link dipakai |
| BR-07 | Password minimal 12 karakter [USULAN] dan tidak termasuk password yang pernah bocor (diperiksa lewat layanan eksternal bila dapat dijangkau server [OPEN]) |
| BR-08 | 2FA memakai aplikasi authenticator (TOTP) dan backup code sekali pakai, ditambah password; **wajib hanya bagi Creator Web**; bagi Kaprog dan peran lain opsional dan dapat diaktifkan sendiri di Pengaturan → Keamanan |
| BR-09 | Percobaan login dibatasi per alamat IP: 5 kali gagal dalam 15 menit memblokir percobaan berikutnya dari IP itu sampai jendela berakhir [USULAN]; verifikasi kode 2FA memiliki pembatasan sendiri; pesan error tidak membedakan email salah atau password salah |
| BR-10 | Sesi berlaku 7 hari dengan perpanjangan saat aktif [USULAN]; reset password, perubahan role, dan penonaktifan mencabut sesi user terkait |
| BR-11 | Kode aset unik secara global, tidak dipakai ulang walaupun aset dihapus; format yang disarankan `<KODELAB>-<KATEGORI>-<NNNN>` [USULAN] |
| BR-12 | Kondisi aset: Baik, Rusak Ringan, Rusak Berat, Hilang. Status aset: Tersedia, Dipinjam, Maintenance, Nonaktif. Aset berkondisi Rusak Berat/Hilang atau berstatus Maintenance/Nonaktif tidak dapat dipinjam |
| BR-13 | Aset dipindah antar lab hanya oleh peran global atau penanggung jawab kedua lab; perpindahan tercatat di riwayat |
| BR-14 | Penghapusan aset berupa soft delete dan ditolak jika aset memiliki peminjaman aktif |
| BR-15 | Peminjaman lab harus berada di dalam jam operasional **07.00–17.00 WIB** (ditetapkan pemilik produk); maksimal 30 hari ke depan, dan durasi 30 menit–8 jam [USULAN]; lead time minimal bernilai 0 secara bawaan karena semua peminjaman dicatat langsung oleh pengelola atas nama peminjam (BR-36) dan nilainya dapat diatur di Pengaturan sistem [USULAN] |
| BR-16 | Persetujuan peminjaman lab dan alat dapat dilakukan CW, KP, KL, atau SL dalam lab scope-nya; penolakan wajib beralasan; persetujuan menjadi blok jadwal; pemberi izin dicatat (BR-35) |
| BR-17 | Pengajuan peminjaman berstatus Diajukan yang waktu mulainya sudah lewat otomatis dibatalkan dengan alasan kedaluwarsa |
| BR-18 [USULAN] | Prioritas jadwal bila terjadi konflik administratif: KBM rutin > ujian > peminjaman > kegiatan lain; peminjaman tidak dapat menimpa KBM; pembatalan sesi oleh pengelola wajib beralasan dan memicu notifikasi |
| BR-19 | Dua jadwal aktif pada lab yang sama tidak boleh beririsan waktu |
| BR-20 [USULAN] | Peminjaman alat: hanya aset berstatus Tersedia dengan kondisi Baik/Rusak Ringan; jumlah ≤ stok tersedia; durasi maksimal 7 hari; kondisi keluar dan masuk wajib dicatat |
| BR-21 | Pengingat peminjaman alat dikirim H-1 dan setiap hari setelah jatuh tempo (maksimal 3 kali) [USULAN]; penandaan Hilang dilakukan manual oleh pengelola |
| BR-22 | Jika kondisi masuk lebih buruk dari kondisi keluar, kondisi aset diperbarui dan sistem menawarkan pembuatan laporan kerusakan internal |
| BR-23 [USULAN] | Dokumen: tipe diizinkan PDF, DOCX, XLSX, PPTX, JPG, PNG, WEBP, ZIP; maksimal 25 MB per file; foto aset dikompresi; video MP4 maksimal 100 MB pada fase lanjutan |
| BR-24 | Visibilitas dokumen: Lab (anggota lab terkait), Admin (peran global saja), Semua pengguna login; dokumen terhapus disimpan di trash 30 hari [USULAN] |
| BR-25 | Kode ruangan unik; ruangan dengan relasi hanya dapat diarsipkan; arsip ditolak jika masih ada aset aktif, jadwal mendatang, atau peminjaman aktif; hapus permanen hanya untuk ruangan tanpa relasi apa pun |
| BR-26 [USULAN] | Laporan publik: tanpa login, wajib captcha, maksimal 5 laporan/jam per IP, maksimal 3 foto @ 5 MB, data pelapor minimal (nama dan kelas); nomor tiket format `RPT-YYYYMM-NNNN` |
| BR-27 [USULAN] | Laporan baru diverifikasi dalam 2 hari kerja; laporan ditolak atau selesai wajib memiliki catatan |
| BR-28 | Pembaruan kondisi aset karena laporan hanya dilakukan setelah staf memverifikasi laporan |
| BR-29 | Aksi yang wajib masuk audit log: login/logout/gagal login, perubahan user/role/lab-assignment, CRUD inventaris dan ruangan, keputusan peminjaman (siapa yang menyetujui/menolak), pencatatan atas nama dan penandaan selesai, serah terima/pengembalian alat, hapus/pulihkan user, pemulihan darurat 2FA, upload/hapus dokumen, perubahan laporan, perubahan pengaturan, ekspor data |
| BR-30 | Audit log append-only; retensi 2 tahun [USULAN]; data sensitif (password, token, secret) tidak pernah dicatat |
| BR-31 | Pengguna biasa (selain peran global) hanya dapat melihat log aktivitasnya sendiri |
| BR-32 | User tidak pernah dihapus fisik. **Nonaktif** bersifat sementara (dapat diaktifkan kembali); **dihapus** adalah soft delete (BR-38) dan dapat dipulihkan hanya oleh Creator Web (BR-39). Sesi dicabut dan data historis tetap terhubung |
| BR-33 [USULAN] | Peringatan monitoring: CPU > 85% selama 5 menit, RAM > 90%, disk > 85% |
| BR-34 | Semua waktu ditampilkan dalam zona Asia/Jakarta dan disimpan dalam UTC |
| BR-35 | Setiap persetujuan atau penolakan peminjaman lab dan alat mencatat pelaku dan waktu (`decided_by`/`approved_by`, `decided_at`/`approved_at`) serta audit log (`booking.approve`/`booking.reject`, `loan.approve`/`loan.reject`); hanya Staf Lab, Kepala Lab TIK (setingkat Kaprog, bukan Staf), Kaprog, dan Creator Web yang dapat menyetujui, termasuk peminjaman yang dicatatnya sendiri; guru dan murid tidak memiliki akun sehingga tidak pernah menyetujui apa pun (dikonfirmasi 25 dan 29 Okt 2026); Kepala Lab TIK dan Staf Lab hanya pada lab yang di-assign, sehingga ia hanya dapat mencatat, menyetujui, dan mengelola peminjaman lab itu dan **bertanggung jawab atas semua yang terjadi pada peminjaman yang ia setujui di lab tersebut** (mis. Staf TKJ 1 hanya untuk Lab TKJ 1); persetujuan sendiri tetap tercatat (`decided_by`/`approved_by` = pengaju, audit dengan penanda `selfApproved`) |
| BR-36 | CW, KP, KL, dan SL (dalam lab scope) dapat mencatat, mengedit, dan menandai selesai peminjaman atas nama guru, murid, atau lainnya: nama peminjam wajib, kelas wajib untuk murid, kontak opsional; pencatat tercatat sebagai `created_by`; opsi "langsung disetujui" menjadikan pencatat sebagai pemberi izin dan penanggung jawab (alur utama: guru atau murid melapor ke pengelola, pengelola mencatat atas nama peminjam dan menyetujuinya sendiri, hanya untuk lab yang dikelolanya); pencatatan atas nama tetap menaati jam operasional, durasi, dan pengecekan bentrok; guru dan murid tidak memiliki akun sehingga tidak menerima email |
| BR-37 | Peminjaman berstatus akhir diarsipkan otomatis (`archived_at`): lab = Selesai, Ditolak, Dibatalkan; alat = Dikembalikan, Ditolak, Dibatalkan. Peminjaman terarsip tidak tampil di tabel utama, hanya di tab Arsip (baca saja) dan laporan; status akhir yang diarsipkan dikonfirmasi pemilik produk (25 Okt 2026); arsip tidak dapat dikembalikan ke aktif pada rilis 1.0 [OPEN] |
| BR-38 | Hapus user selalu soft delete (`deleted_at`, nonaktif, sesi dicabut); hard delete diblokir di aplikasi dan basis data; data historis, audit log, dan referensi pelaku tetap utuh |
| BR-39 | Pemulihan user yang dihapus, termasuk pengiriman magic link pemulihan, hanya dapat dilakukan Creator Web; akun kembali Menunggu aktivasi, password lama tidak berlaku, assignment lab tidak otomatis kembali, role tetap |
| BR-40 | Total penyimpanan dibatasi `STORAGE_QUOTA_MB` pada `.env` (development 1024 MB; production diatur Creator Web); unggahan yang melampaui kuota ditolak; peringatan pada 80% pemakaian [USULAN] |
| BR-41 | Menu dan seluruh fungsi Manajemen User (termasuk assignment lab, sesi dan keamanan user lain) hanya untuk Creator Web; Kaprog tidak memiliki akses |
| BR-42 | Tambah, ubah, arsip, pulihkan, dan hapus ruangan hanya untuk Creator Web; Kaprog dan peran lain tidak memiliki menu maupun endpoint pengelolaan ruangan (peran lain hanya melihat lab sesuai cakupannya di pilihan fitur lain); prosedur darurat 2FA (CLI) juga hanya untuk Creator Web (dikonfirmasi 25 Okt 2026) |

---

## 12. Acceptance Criteria

Format: **Given** (kondisi awal), **When** (aksi), **Then** (hasil yang diharapkan).

### F01 — Dashboard Monitor

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F01-01 | Pengguna adalah CW/KP yang login | Membuka dashboard | Kartu CPU, RAM, disk, uptime, dan status layanan tampil dengan data terbaru |
| AC-F01-02 | Pengguna adalah KL/SL | Membuka dashboard | Hanya data lab miliknya yang tampil dan kartu resource server tidak tampil |
| AC-F01-03 | Salah satu layanan (misal Redis) tidak merespons | Dashboard dimuat | Layanan itu ditandai bermasalah dengan waktu pengecekan terakhir |
| AC-F01-04 | Disk melewati ambang | Dashboard dimuat | Kartu disk menampilkan peringatan visual |
| AC-F01-05 | CW memilih filter lab TKJ 2 | Filter diterapkan | Seluruh ringkasan inventaris dan operasional hanya untuk TKJ 2 |

### F02 — Inventaris Lab

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F02-01 | SL login dan di-assign ke TKJ 1 | Menambah aset di TKJ 1 dengan data valid | Aset tersimpan dan muncul di daftar serta riwayat aset |
| AC-F02-02 | SL TKJ 1 | Mencoba membuka atau mengubah aset TKJ 3 lewat URL/API langsung | Ditolak (403/tidak ditemukan) dan percobaan tercatat |
| AC-F02-03 | Kode aset sudah dipakai | Menyimpan aset dengan kode yang sama | Ditolak dengan pesan kode sudah digunakan |
| AC-F02-04 | KP login | Membuka inventaris | Aset semua lab tampil dan dapat difilter per lab |
| AC-F02-05 | Aset memiliki peminjaman aktif | Menghapus aset | Ditolak dengan alasan peminjaman aktif |
| AC-F02-06 | File impor berisi baris tidak valid | Mengunggah file impor | Pratinjau menandai baris bermasalah dan tidak ada data tersimpan sebelum konfirmasi |

### F03 — Peminjaman Lab

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F03-01 | Pengelola (CW, KP, KL, atau SL dalam lab scope) mencatat peminjaman atas nama guru/murid tanpa opsi "langsung disetujui"; lab kosong pada waktu dipilih | Menyimpan | Status Diajukan dan penanggung jawab lab selain pencatat menerima notifikasi |
| AC-F03-02 | Slot sudah terisi jadwal/peminjaman disetujui | Mencatat peminjaman pada slot itu | Ditolak dengan informasi bentrok |
| AC-F03-03 | CW, KP, KL, atau SL (lab scope) menyetujui pengajuan | Menyimpan keputusan | Status Disetujui, blok jadwal terbentuk, pemberi izin dan waktu tercatat (detail dan audit log), email keputusan terkirim ke pencatat bila pencatat bukan pemberi izin |
| AC-F03-04 | Dua pengelola menyetujui dua pengajuan bentrok bersamaan | Kedua menyimpan | Hanya satu berhasil; yang lain mendapat pesan bentrok |
| AC-F03-05 | Penolakan tanpa alasan | Menyimpan penolakan | Ditolak validasi: alasan wajib |
| AC-F03-06 | Pengelola membatalkan peminjaman disetujui sebelum mulai (dengan alasan) | Menyimpan pembatalan | Status Dibatalkan dan blok jadwal dilepas |
| AC-F03-07 | SL (lab scope) mencatat peminjaman atas nama guru dengan opsi "langsung disetujui" | Menyimpan | Status Disetujui, blok jadwal terbentuk, pencatat tercatat sebagai pembuat sekaligus pemberi izin; untuk murid, nama dan kelas wajib diisi |
| AC-F03-08 | Pengelola menyetujui atau menolak pengajuan | Membuka riwayat aktivitas | Entri `booking.approve` atau `booking.reject` menampilkan pelaku, waktu, dan alasan penolakan |
| AC-F03-09 | Peminjaman berstatus Disetujui atau Berlangsung | Pengelola menandai selesai (atau waktu selesai terlewati dan pekerjaan terjadwal berjalan) | Status Selesai dan pelaku tercatat; peminjaman otomatis diarsipkan, hilang dari tabel utama, tampil di tab Arsip (baca saja) |
| AC-F03-10 | CW, KP, KL, atau SL mencatat peminjaman lab (KL dan SL di lab yang di-assign) | Menyetujui peminjaman itu sendiri | Berhasil dan pemberi izin (pencatat sendiri) tercatat dengan penanda `selfApproved`; untuk lab di luar assignment ditolak; user tanpa assignment lab tidak dapat mencatat maupun menyetujui apa pun |

### F04 — Jadwal Lab

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F04-01 | SL membuat jadwal mingguan sampai akhir semester | Menyimpan | Seluruh sesi terbentuk dan tampil di kalender |
| AC-F04-02 | Sesi baru beririsan dengan sesi lain di lab sama | Menyimpan | Ditolak dengan daftar sesi yang bentrok |
| AC-F04-03 | SL membatalkan satu sesi dalam seri | Menyimpan | Hanya sesi itu dibatalkan; sesi lain tidak berubah |
| AC-F04-04 | CW membuka kalender gabungan | Memilih tampilan minggu | Jadwal semua lab tampil dengan warna sesuai tipe |
| AC-F04-05 | SL TKJ 1 | Membuat jadwal di lab TKJ 3 | Ditolak karena di luar lab scope |

### F05 — Peminjaman Alat Lab

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F05-01 | Alat tersedia dengan stok mencukupi | Pengelola mencatat peminjaman alat atas nama guru/murid tanpa "langsung disetujui" | Peminjaman berstatus Diajukan tersimpan |
| AC-F05-02 | Jumlah diminta melebihi stok | Mencatat peminjaman | Ditolak dengan informasi stok tersedia |
| AC-F05-03 | Pengajuan disetujui | Staf melakukan serah terima dengan kondisi keluar | Status Dipinjam dan stok tersedia berkurang |
| AC-F05-04 | Alat dikembalikan dalam kondisi lebih buruk | Staf mencatat pengembalian | Status Dikembalikan, kondisi aset diperbarui, sistem menawarkan laporan kerusakan |
| AC-F05-05 | Jatuh tempo terlewat | Pekerjaan pengingat berjalan | Pencatat dan penanggung jawab lab menerima email dan peminjaman ditandai terlambat |
| AC-F05-06 | Dua staf menyerahkan stok terakhir bersamaan | Keduanya menyimpan | Hanya satu berhasil; stok tidak pernah negatif |
| AC-F05-07 | SL (lab scope) mencatat peminjaman alat atas nama murid dengan nama dan kelas | Menyimpan dengan opsi langsung disetujui | Status Disetujui, pencatat tercatat sebagai pembuat dan pemberi izin; tanpa nama atau kelas ditolak validasi |
| AC-F05-08 | Alat dikembalikan atau pengajuan ditolak/dibatalkan | Status akhir tersimpan | Peminjaman otomatis diarsipkan, tidak tampil di tabel utama, tampil di tab Arsip (baca saja) |
| AC-F05-09 | CW, KP, KL, atau SL mencatat peminjaman alat (KL dan SL di lab yang di-assign) | Menyetujui peminjaman itu sendiri | Berhasil dan pemberi izin (pencatat sendiri) tercatat dengan penanda `selfApproved`; untuk lab di luar assignment ditolak; user tanpa assignment lab tidak dapat mencatat maupun menyetujui apa pun |

### F06 — Storage & Documents

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F06-01 | SL login | Mengunggah PDF 5 MB ke folder TKJ 1 | File tersimpan, tampil di daftar, dapat dipratinjau |
| AC-F06-02 | File berformat tidak diizinkan atau melebihi 25 MB | Mengunggah | Ditolak dengan pesan jelas dan tidak ada file tersimpan |
| AC-F06-03 | Dokumen berstatus visibilitas Admin | SL membuka tautannya | Akses ditolak |
| AC-F06-04 | SL menghapus dokumen | Konfirmasi hapus | Dokumen masuk trash dan dapat dipulihkan dalam 30 hari |
| AC-F06-05 | Pengguna meminta unduhan | Klik unduh | URL bertanda tangan berumur pendek dibuat; tautan lama tidak berlaku setelah kedaluwarsa |
| AC-F06-06 | Total penyimpanan terpakai ditambah ukuran file baru melebihi `STORAGE_QUOTA_MB` (development 1024 MB) | Mengunggah | Ditolak dengan pesan kuota penuh; tidak ada file tersimpan dan tidak ada baris metadata tertinggal |
| AC-F06-07 | Pemakaian penyimpanan mencapai 80% kuota | Pekerjaan pemeriksaan kuota berjalan atau CW membuka dashboard | Peringatan tampil dan email peringatan terkirim ke CW |

### F07 — Add/Delete Ruangan

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F07-01 | CW login | Menambah ruangan dengan kode unik | Ruangan aktif dan muncul di pilihan lab seluruh fitur |
| AC-F07-02 | Kode ruangan sudah ada | Menyimpan | Ditolak dengan pesan kode sudah digunakan |
| AC-F07-03 | Ruangan masih punya aset aktif | Mengarsipkan | Ditolak dengan daftar aset yang harus dipindahkan |
| AC-F07-04 | Ruangan tanpa dependensi | Mengarsipkan dengan mengetik kode ruangan | Ruangan berstatus Diarsipkan; data historis tetap |
| AC-F07-05 | KP, KL, atau SL login | Membuka halaman ruangan atau memanggil aksi tambah/ubah/arsip/hapus ruangan | Menu Ruangan tidak tampil dan akses langsung ditolak karena tidak memiliki izin |

### F08 — Riwayat Aktivitas

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F08-01 | SL mengubah data aset | Aksi selesai | Entri log muncul dengan pelaku, aksi, entitas, waktu, dan IP |
| AC-F08-02 | CW membuka riwayat aktivitas | Memfilter per user dan tanggal | Hanya log yang sesuai tampil |
| AC-F08-03 | SL atau KL membuka riwayat aktivitas | Memanipulasi parameter untuk melihat user atau lab lain | Server hanya mengembalikan log milik SL; untuk KL hanya log pada lab yang di-assign dan log miliknya |
| AC-F08-04 | Siapa pun mencoba mengubah/menghapus log lewat UI/API | Aksi dikirim | Tidak ada fitur/endpoint; operasi ditolak |

### F09 — Manajemen User

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F09-01 | CW mengundang email baru dengan role Staf Lab dan lab TKJ 1 | Mengirim undangan | Email berisi magic link terkirim, akun berstatus Menunggu aktivasi, dan aksi tercatat di audit |
| AC-F09-02 | Penerima membuka link valid | Mengisi password sesuai kebijakan dan menyelesaikan | Akun aktif dengan role dan lab sesuai undangan |
| AC-F09-03 | Link sudah dipakai atau lewat 48 jam | Dibuka | Ditolak dan menampilkan petunjuk meminta undangan baru |
| AC-F09-04 | CW mencoba mengubah role dirinya sendiri | Menyimpan | Ditolak |
| AC-F09-05 | KP login | Membuka menu atau URL Manajemen User | Menu tidak tampil; membuka URL halaman langsung menghasilkan 404 (tidak ditemukan), pemanggilan aksi atau API ditolak 403, dan keduanya tercatat di audit |
| AC-F09-06 | CW menghapus user (dengan atau tanpa riwayat) | Konfirmasi | User ditandai dihapus (soft delete): tidak dapat login, sesi dicabut, pindah ke tab Dihapus; log dan data historis tetap menampilkan user itu |
| AC-F09-07 | KP mencoba mengundang user (mis. role Kaprog) lewat Server Action atau API | Mengirim | Ditolak karena Kaprog tidak memiliki wewenang manajemen user |
| AC-F09-08 | KP memanggil endpoint admin autentikasi secara langsung (tanpa antarmuka) untuk mengubah, menonaktifkan, atau menghapus akun apa pun, termasuk Creator Web | Mengirim permintaan | Ditolak dan tercatat di audit; data tidak berubah |
| AC-F09-09 | CW membuka tab Dihapus | Memilih user dan klik Pulihkan lalu konfirmasi | Akun berstatus Menunggu aktivasi, email magic link pemulihan terkirim, role tetap, assignment lab kosong, aksi tercatat di audit |
| AC-F09-10 | Penerima membuka magic link pemulihan yang valid | Mengatur password baru | Akun aktif; password lama tidak dapat dipakai; link tidak dapat dipakai lagi |
| AC-F09-11 | CW mengundang email milik akun yang dihapus | Mengirim undangan | Ditolak dengan petunjuk memulihkan lewat tab Dihapus |
| AC-F09-12 | Siapa pun, termasuk CW, mencoba hard delete user lewat UI, API, atau SQL dari akun aplikasi | Menjalankan | Ditolak; baris user tetap ada dan percobaan tercatat |
| AC-F09-13 | Staf atau Kepala Lab yang baru dipulihkan (atau diundang tanpa lab) sudah aktif dan login; atau Kaprog yang baru dipulihkan | Membuka panel | Staf/Kepala Lab: panel terbuka tetapi tanpa data lab apa pun dan menampilkan pesan "Belum ada lab yang ditugaskan, hubungi Creator Web" sampai Creator Web menugaskan lab; Kaprog: langsung melihat semua lab; role tetap sama seperti sebelum dihapus |

### F10 — Authentication

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F10-01 | Kredensial benar tanpa 2FA aktif (peran selain Creator Web) | Login | Sesi dibuat dan diarahkan ke dashboard |
| AC-F10-02 | Kredensial salah | Login | Pesan generik tampil dan percobaan dihitung |
| AC-F10-03 | 5 kali gagal dari satu IP dalam 15 menit | Login lagi dari IP itu | Diblokir sementara (HTTP 429) dan kejadian tercatat |
| AC-F10-04 | 2FA aktif, kredensial benar | Memasukkan kode TOTP valid | Sesi dibuat |
| AC-F10-05 | Backup code dipakai sekali | Dipakai lagi | Ditolak |
| AC-F10-06 | Pengguna meminta reset password | Mengirim email | Pesan netral tampil; email tautan reset sekali pakai terkirim jika akun ada |
| AC-F10-07 | Creator Web belum mengaktifkan 2FA | Login | Diarahkan ke setup 2FA (authenticator dan backup code) sebelum bisa memakai panel |
| AC-F10-08 | Kaprog login dan membuka Pengaturan → Keamanan | Mengaktifkan 2FA dengan memindai QR dan memasukkan kode valid | 2FA aktif, backup code tampil sekali, login berikutnya meminta kode; Kaprog dapat menonaktifkannya dengan password, sedangkan Creator Web tidak dapat |
| AC-F10-09 | Creator Web kehilangan perangkat authenticator dan semua backup code | Creator Web (pemegang akses server) menjalankan skrip darurat | 2FA direset, sesi dicabut, audit `breakglass.2fa_reset` tercatat, email pemberitahuan terkirim, dan Creator Web diarahkan setup 2FA baru saat login; tidak ada endpoint HTTP untuk aksi ini |

### F11 — Settings & Profile

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F11-01 | Pengguna login | Mengubah nama dan jabatan | Perubahan tersimpan dan tercatat |
| AC-F11-02 | Pengguna memasukkan password lama salah | Mengganti password | Ditolak |
| AC-F11-03 | Password baru valid dan password lama benar | Mengganti | Password diperbarui, sesi lain dicabut, notifikasi email dikirim |
| AC-F11-04 | Pengguna membuat ulang backup code | Konfirmasi | Kode lama tidak berlaku, kode baru ditampilkan sekali |

### F12 — Laporan Kerusakan & Kehilangan

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-F12-01 | Murid membuka form publik | Mengisi data valid dan lolos captcha | Laporan Baru tersimpan dan nomor tiket ditampilkan |
| AC-F12-02 | Lebih dari 5 laporan dalam satu jam dari IP sama | Mengirim lagi | Ditolak (429) dengan pesan coba lagi nanti |
| AC-F12-03 | Foto melebihi 5 MB atau tipe tidak valid | Mengirim | Ditolak dengan pesan jelas |
| AC-F12-04 | SL TKJ 1 membuka daftar laporan | Memuat | Hanya laporan lab TKJ 1 tampil |
| AC-F12-05 | SL memverifikasi laporan terhadap aset | Menyimpan | Status Diverifikasi dan sistem menawarkan pembaruan kondisi aset |
| AC-F12-06 | Laporan ditolak tanpa catatan | Menyimpan | Ditolak validasi: catatan wajib |
| AC-F12-07 | Laporan selesai | Status diubah | Riwayat status dan catatan penyelesaian tercatat; pelapor yang mengisi email diberi notifikasi |

---

## 13. Success Metrics / KPIs

| ID | KPI | Definisi dan cara ukur | Baseline [ASUMSI] | Target [USULAN] | Periode |
| --- | --- | --- | --- | --- | --- |
| KPI-01 | Adopsi pengelola | Persentase pengelola lab yang login dan melakukan minimal satu aksi per minggu | 0% | 90% dalam 3 bulan | Bulanan |
| KPI-02 | Tingkat kesalahan data | Persentase transaksi yang dikoreksi karena salah input (dari audit log) | Tidak ada data | < 1% | Bulanan |
| KPI-03 | Kepuasan pengguna | Skor survei triwulanan (1–5) | Belum ada | ≥ 4,5 / 5 | Triwulan |
| KPI-04 | Kecepatan | Waktu respons halaman utama p95 | Belum ada | ≤ 2 detik | Mingguan |
| KPI-05 | Kelengkapan inventaris | Aset terdata dibanding hasil pencacahan fisik | Belum ada | ≥ 95% dalam 2 bulan | Sekali + semesteran |
| KPI-06 | Bentrok jadwal | Jumlah lab terpakai ganda yang dilaporkan | Belum terukur | 0 setelah rilis | Bulanan |
| KPI-07 | Peminjaman tercatat digital | Peminjaman lab/alat tercatat sistem dibanding total | Belum ada | ≥ 90% | Bulanan |
| KPI-08 | Kecepatan penanganan laporan | Median waktu dari laporan masuk sampai diverifikasi | Belum ada | ≤ 2 hari kerja | Bulanan |
| KPI-09 | Ketersediaan | Uptime pada jam sekolah | Belum ada | ≥ 99% | Bulanan |
| KPI-10 | Keamanan akses | Insiden akses lintas lab yang berhasil | Belum ada | 0 | Bulanan |
| KPI-11 | Kepatuhan 2FA | Persentase akun Creator Web dengan 2FA aktif; adopsi 2FA opsional oleh Kaprog dan pengguna lain dipantau sebagai informasi | 0% | 100% (Creator Web) | Bulanan |
| KPI-12 | Ketepatan pengembalian | Alat dikembalikan sebelum jatuh tempo | Belum ada | ≥ 90% | Bulanan |
| KPI-13 | Keterlacakan persetujuan | Persentase keputusan peminjaman (lab dan alat) yang memiliki pemberi izin tercatat | Belum ada | 100% | Bulanan |

---

## 14. Dependencies & Risks

### 14.1 Dependencies

| No. | Dependensi | Keterangan | Dampak jika tidak tersedia |
| --- | --- | --- | --- |
| 1 | Akun Google dengan 2-Step Verification dan App Password | Pengirim email undangan, reset password, notifikasi | Fitur undangan dan notifikasi tidak berjalan |
| 2 | Server/VM dengan Docker | Menjalankan aplikasi, PostgreSQL, Redis, SeaweedFS (storage S3-kompatibel) | Tidak dapat rilis |
| 3 | Domain/akses jaringan dan sertifikat TLS | Akses aman ke panel | Risiko keamanan |
| 4 | Data awal (inventaris, user, jadwal semester) | Bahan impor dan UAT | Dashboard kosong, adopsi lambat |
| 5 | Layanan Sentry | Pelacakan error | Observabilitas berkurang |
| 6 | Penyedia captcha (mis. Cloudflare Turnstile) | Proteksi form publik | Form publik rawan spam |
| 7 | Penanggung jawab lab bersedia UAT dan pelatihan | Validasi alur nyata | Risiko tidak sesuai kebutuhan |
| 8 | Keputusan kebijakan sekolah (batas peminjaman; jam operasional sudah ditetapkan 07.00–17.00 WIB) | Parameter aturan bisnis | Memakai nilai [USULAN] |
| 9 | Better Auth beserta plugin admin, twoFactor, dan magicLink | Fondasi login, sesi, 2FA, role, dan manajemen user | Autentikasi harus dibangun sendiri (tidak direkomendasikan) |
| 10 | Akses keluar server ke layanan pemeriksaan password bocor (Have I Been Pwned) [OPEN] | Menolak password yang pernah bocor | Pemeriksaan dinonaktifkan; kebijakan password hanya berdasarkan panjang |
| 11 | Kapasitas disk server untuk volume SeaweedFS dan nilai `STORAGE_QUOTA_MB` production | Kuota total penyimpanan diatur lewat `.env` (development 1024 MB) | Unggahan ditolak saat kuota penuh |

### 14.2 Risiko

| ID | Risiko | Kemungkinan | Dampak | Mitigasi |
| --- | --- | --- | --- | --- |
| R1 | Data inventaris awal tidak lengkap/berantakan | Tinggi | Sedang | Template impor CSV, pendataan terjadwal per lab, validasi di impor |
| R2 | Resistensi pengguna / kurang literasi | Sedang | Tinggi | UI sederhana, pelatihan singkat, panduan, pendampingan awal |
| R3 | Kehilangan data | Rendah | Tinggi | Backup harian terotomatisasi + uji restore berkala |
| R4 | Penyalahgunaan form publik (spam) | Sedang | Sedang | Captcha, rate limit, honeypot, moderasi |
| R5 | Single point of failure (satu server) | Sedang | Tinggi | Healthcheck, restart policy, backup offsite, dokumentasi pemulihan |
| R6 | Batas pengiriman email Gmail | Sedang | Sedang | Antrean + rate limit, email ringkas, provider SMTP alternatif disiapkan |
| R7 | Pengembang tunggal (bus factor) | Sedang | Tinggi | Dokumentasi, arsitektur modular, CI, ADR |
| R8 | Perubahan versi stack (breaking change) | Sedang | Sedang | Pin versi, test otomatis, jadwal upgrade |
| R9 | Kebocoran akses lintas lab | Rendah | Tinggi | Guard terpusat di server + test otorisasi wajib |
| R10 | Perilaku storage SeaweedFS berbeda dari yang diasumsikan (mis. penegakan batas ukuran unggahan dan kuota bucket) atau perubahan rilis | Sedang | Sedang | Abstraksi storage S3-kompatibel; kuota total ditegakkan aplikasi sebagai lapisan utama; pin tag image; uji unggah dan kuota sebelum rilis |
| R11 | Listrik/jaringan sekolah terputus | Sedang | Sedang | UPS bila memungkinkan, restart policy, dokumentasi prosedur |
| R12 | Kebocoran App Password/secret | Rendah | Tinggi | Penyimpanan secret di env/secret manager, rotasi, tidak di repo |
| R13 | Tebakan password terdistribusi (banyak IP) pada satu akun, karena pembatasan login bersifat per IP | Rendah | Tinggi | 2FA wajib untuk Creator Web (dianjurkan untuk Kaprog), penolakan password bocor, pembatasan verifikasi 2FA, peringatan audit untuk banyak login gagal pada satu email |
| R14 | Kuota penyimpanan penuh (development hanya 1 GB) sehingga unggahan ditolak | Sedang | Sedang | Kuota ditegakkan aplikasi dengan pesan jelas, peringatan 80% lewat email, trash 30 hari, Creator Web menaikkan `STORAGE_QUOTA_MB` di `.env` |
| R15 | Akun Kaprog (berhak istimewa) tidak wajib 2FA sehingga lebih rentan jika password bocor | Sedang | Tinggi | Anjuran 2FA di Pengaturan, password kuat dan cek password bocor, rate limit, audit login; Kaprog tidak punya akses Manajemen User sehingga dampak terbatas; tinjau kebijakan bila terjadi insiden; **risiko diterima pemilik produk (25 Okt 2026)** |
| R16 | Creator Web terkunci (kehilangan authenticator dan backup code) atau email akun terhapus terkunci | Rendah | Tinggi | Prosedur darurat CLI server-only yang teraudit dan hanya untuk Creator Web (pemilik produk memegang akses server dan tidak membagikannya); pemulihan user lewat tab Dihapus dan magic link; backup code disimpan aman |

Matriks ringkas: **prioritas penanganan tertinggi** pada R2, R3, R5, R7, R9, R13, R15, R16 (dampak tinggi), lalu R1 dan R4 (kemungkinan tinggi/sedang).

---

## 15. Release Plan

Estimasi kasar [USULAN] untuk satu pengembang dengan sprint 2 minggu; disesuaikan setelah kapasitas tim jelas.

| Fase | Isi | Fitur | Estimasi |
| --- | --- | --- | --- |
| 0. Fondasi | Repo, CI/CD, Docker, database, auth dasar, RBAC + lab scope, audit log inti, layout panel | F10 (dasar), F08 (inti), fondasi F09 | 2 sprint |
| 1. MVP | Ruangan, user + undangan, inventaris, dashboard dasar | F07, F09, F02, F01 (inventaris), F11 | 3 sprint |
| 2. Operasional | Peminjaman lab, jadwal, peminjaman alat | F03, F04, F05 | 3 sprint |
| 3. Dokumen dan laporan | Storage, laporan kerusakan, monitoring server | F06, F12, F01 (resource server) | 2 sprint |
| 4. Hardening dan rilis 1.0 | 2FA wajib Creator Web, prosedur darurat, rate limit, uji keamanan, UAT, pelatihan, migrasi data, perbaikan | Semua | 2 sprint |
| Pasca-rilis | Notifikasi in-app, PDF laporan, jadwal pemeliharaan preventif, peningkatan dashboard | Could | Sesuai kebutuhan |

### 15.1 Prioritas MoSCoW ringkas

- **Must**: autentikasi + 2FA (wajib Creator Web), RBAC + lab scope, user + undangan + soft delete/pemulihan, approval tercatat + peminjaman atas nama + arsip, kuota storage, inventaris, ruangan, peminjaman lab, jadwal, peminjaman alat, riwayat aktivitas, laporan kerusakan, dashboard dasar.
- **Should**: impor/ekspor, QR code, grafik historis monitoring, trash dokumen, pengingat email, laporan ekspor.
- **Could**: pemulihan ruangan arsip, notifikasi in-app.
- **Won't (rilis ini)**: aplikasi mobile native, integrasi SIAKAD/LMS, multi-bahasa.

### 15.2 Migrasi data awal

Impor aset dari lembar kerja yang ada memakai template CSV/XLSX; validasi dan pratinjau sebelum simpan; pencacahan fisik untuk rekonsiliasi (KPI-05); impor user lewat undangan, bukan impor password.

### 15.3 UAT, pelatihan, dan rollout

UAT bersama Kaprog, Kepala Lab TIK, Staf 1, dan Staf 2 memakai skenario Bagian 12; pelatihan singkat per peran; masa paralel (pencatatan lama + sistem) selama 2–4 minggu [USULAN]; rilis bertahap per lab (mulai dari satu lab pilot [USULAN: Lab TKJ 1]); rencana rollback melalui backup dan versi sebelumnya.

### 15.4 Definition of Done

Fitur dianggap selesai jika: seluruh acceptance criteria lolos, otorisasi server-side teruji (termasuk lintas lab), audit log terpasang, test otomatis lolos di CI, tidak ada error kritis di Sentry pada staging, dokumentasi diperbarui, dan disetujui pemilik produk.

---

## Lampiran A — Traceability

| Fitur | User Story | Functional Requirement | Acceptance Criteria | Business Rule terkait |
| --- | --- | --- | --- | --- |
| F01 | US-F01-01 s.d. 05 | FR-F01-01 s.d. 07 | AC-F01-01 s.d. 05 | BR-04, BR-33 |
| F02 | US-F02-01 s.d. 07 | FR-F02-01 s.d. 09 | AC-F02-01 s.d. 06 | BR-04, BR-11 s.d. BR-14 |
| F03 | US-F03-01 s.d. 08 | FR-F03-01 s.d. 12 | AC-F03-01 s.d. 10 | BR-15 s.d. BR-19, BR-35 s.d. BR-37 |
| F04 | US-F04-01 s.d. 05 | FR-F04-01 s.d. 07 | AC-F04-01 s.d. 05 | BR-18, BR-19 |
| F05 | US-F05-01 s.d. 08 | FR-F05-01 s.d. 11 | AC-F05-01 s.d. 09 | BR-12, BR-20 s.d. BR-22, BR-35 s.d. BR-37 |
| F06 | US-F06-01 s.d. 07 | FR-F06-01 s.d. 09 | AC-F06-01 s.d. 07 | BR-23, BR-24, BR-40 |
| F07 | US-F07-01 s.d. 04 | FR-F07-01 s.d. 06 | AC-F07-01 s.d. 05 | BR-05, BR-25, BR-42 |
| F08 | US-F08-01 s.d. 04 | FR-F08-01 s.d. 06 | AC-F08-01 s.d. 04 | BR-29 s.d. BR-31 |
| F09 | US-F09-01 s.d. 08 | FR-F09-01 s.d. 12 | AC-F09-01 s.d. 13 | BR-01 s.d. BR-06, BR-32, BR-38, BR-39, BR-41 |
| F10 | US-F10-01 s.d. 07 | FR-F10-01 s.d. 09 | AC-F10-01 s.d. 09 | BR-07 s.d. BR-10 |
| F11 | US-F11-01 s.d. 05 | FR-F11-01 s.d. 06 | AC-F11-01 s.d. 04 | BR-07, BR-08 |
| F12 | US-F12-01 s.d. 07 | FR-F12-01 s.d. 09 | AC-F12-01 s.d. 07 | BR-26 s.d. BR-28 |

## Lampiran B — Matriks hak akses (peran × fitur × aksi)

Aksi: **R** lihat, **C** buat, **C\*** catat atas nama peminjam (guru/murid, tanpa akun) dan tandai selesai, **U** ubah, **D** hapus/arsip, **A** setujui (tercatat sebagai pemberi izin), **X** ekspor. Tanda `(L)` = hanya lab yang di-assign; `(own)` = hanya milik sendiri. Hanya ada empat role; guru dan murid tidak memiliki akun.

| Fitur | CW | KP | KL | SL |
| --- | --- | --- | --- | --- |
| F01 Dashboard (resource server) | R | R | Tidak | Tidak |
| F01 Dashboard (ringkasan) | R semua | R semua | R (L) | R (L) |
| F02 Inventaris | R C U D X semua | R C U D X semua | R C U D X (L) | R C U D X (L) |
| F03 Peminjaman Lab | R C* U A semua | R C* U A semua | R C* U A (L) | R C* U A (L) |
| F04 Jadwal Lab | R C U D semua | R C U D semua | R C U D (L) | R C U D (L) |
| F05 Peminjaman Alat | R C* U A semua | R C* U A semua | R C* U A (L) | R C* U A (L) |
| F06 Storage & Documents | R C U D semua | R C U D semua | R C U D (L) | R C U D (L) |
| F07 Ruangan | R C U D (arsip, pulihkan, hapus permanen) | Tidak | Tidak | Tidak |
| F08 Riwayat Aktivitas | R X semua | R X semua | R X (L) + milik sendiri | R (own) |
| F09 Manajemen User | R C U D (soft delete) + pulihkan + ubah role + assign lab + reset 2FA | Tidak | Tidak | Tidak |
| F10 Authentication | Semua fungsi (2FA wajib) | Semua (2FA opsional) | Semua (2FA opsional) | Semua (2FA opsional) |
| F11 Settings & Profile | Sendiri + sistem | Sendiri (+ sistem terbatas [OPEN]) | Sendiri | Sendiri |
| F12 Laporan Kerusakan | R U A semua | R U A semua | R U A (L) | R U A (L) |

Kepala Lab TIK setingkat Kaprog: seluruh hak Kaprog berlaku bagi KL tetapi hanya pada lab yang di-assign (L); data dan pengaturan global (resource server, pemakaian storage, kategori aset, pengaturan operasional) tetap hanya CW/KP [ASUMSI].

Persetujuan sendiri (A pada peminjaman yang dicatat sendiri) diizinkan bagi semua role yang ada (CW, KP, KL (L), SL (L)); guru dan murid tidak memiliki akun sehingga tidak memiliki A (dikonfirmasi 29 Okt 2026). Peminjaman terarsip (F03/F05) hanya dapat dibaca di tab Arsip. Murid (tanpa akun) hanya dapat membuat laporan dan mengecek status tiket miliknya; peminjaman oleh guru dan murid dicatat oleh pengelola (C\*).

## Lampiran C — Glosarium

| Istilah | Arti |
| --- | --- |
| Lab scope (cakupan lab) | Daftar lab yang menjadi tanggung jawab seorang user (assignment lab); kosong berarti tidak ada akses data lab |
| Peran global | Creator Web dan Kaprog, berakses semua lab (hanya Creator Web yang mengelola user); Kepala Lab TIK setingkat Kaprog tetapi berlingkup lab |
| Magic link | Tautan sekali pakai berbatas waktu yang dikirim lewat email; dipakai untuk mengaktifkan akun yang diundang |
| Better Auth | Pustaka autentikasi yang menjadi fondasi login, sesi, 2FA, role, dan manajemen user |
| 2FA / TOTP | Verifikasi dua langkah dengan kode sementara dari aplikasi authenticator, ditambah password; wajib hanya untuk Creator Web |
| Backup code | Kode sekali pakai pengganti TOTP |
| Soft delete | Penghapusan logis; data tetap ada untuk histori. Pada user: ditandai dihapus dan dinonaktifkan, dapat dipulihkan Creator Web |
| Arsip (peminjaman) | Status tampilan untuk peminjaman yang sudah berstatus akhir; tidak tampil di tabel utama, hanya di tab Arsip (baca saja) |
| Atas nama | Peminjaman yang dicatat pengelola untuk guru/murid; karena mereka tidak memiliki akun, semua peminjaman bersifat atas nama |
| Pengelola | Pemegang peran yang mengelola lab: Creator Web, Kaprog, Kepala Lab TIK, dan Staf Lab (istilah "petugas" tidak dipakai) |
| Staf | Staf Lab saja (Staf 1 dan Staf 2); Kepala Lab TIK bukan "Staf" melainkan setingkat Kaprog yang dibatasi lab yang ditugaskan |
| Pemberi izin | Pengelola yang menyetujui peminjaman; namanya tercatat dan ia bertanggung jawab atas peminjaman yang disetujui di lab yang ditugaskan kepadanya |
| Penanggung jawab lab | Pengelola yang memiliki assignment aktif pada lab tersebut (bukan istilah terpisah dari assignment) |
| User dan Pengguna | "User" = akun di sistem (istilah teknis, mis. Manajemen User, `users`); "Pengguna" = label menu/halaman (`/pengguna`) dan sebutan umum orang yang memakai aplikasi |
| Status akun | Menunggu aktivasi, Tautan kedaluwarsa, Aktif, Nonaktif, Dihapus (diturunkan dari data akun) |
| Status akhir | Status peminjaman yang tidak berubah lagi (lab: Selesai, Ditolak, Dibatalkan; alat: Dikembalikan, Ditolak, Dibatalkan) dan memicu arsip |
| Break-glass | Prosedur darurat server-only untuk mereset 2FA Creator Web; hanya dijalankan Creator Web, teraudit, bukan endpoint HTTP dan tanpa menu di UI |
| Kuota storage | Batas total penyimpanan (`STORAGE_QUOTA_MB`) yang diatur lewat `.env` |
| SeaweedFS | Penyimpanan objek S3-kompatibel (Docker) untuk dokumen, foto, dan lampiran |
| Audit log | Catatan append-only seluruh aksi penting |
| Presigned URL | URL sementara bertanda tangan untuk upload/unduh langsung ke storage |
| MoSCoW | Teknik prioritas: Must, Should, Could, Won't |

## Lampiran D — Asumsi dan pertanyaan terbuka

### Asumsi

| No. | Asumsi |
| --- | --- |
| 1 | Guru dan murid tidak memiliki akun (dikonfirmasi 29 Okt 2026); semua peminjaman dicatat oleh pengelola atas nama peminjam, dan murid melapor kerusakan lewat form publik |
| 2 | Hanya Creator Web yang mengelola user, role, dan assignment lab; Kaprog tidak memiliki akses Manajemen User (keputusan 22 Okt 2026) |
| 3 | Approval peminjaman satu tingkat: CW, KP, KL, atau SL dalam lab scope; pemberi izin tercatat di log; semua pengelola (CW, KP, KL, SL) boleh menyetujui peminjaman yang dicatatnya sendiri (dikonfirmasi 25 dan 29 Okt 2026); Kepala Lab TIK setingkat Kaprog (bukan Staf) dan dibatasi lab yang di-assign |
| 4 | Jam operasional lab 07.00–17.00 WIB (dikonfirmasi 22 Okt 2026) |
| 5 | "2 authenticator" diartikan sebagai autentikasi dua faktor: password + aplikasi authenticator (TOTP) dengan backup code; wajib hanya untuk Creator Web, opsional untuk lainnya (dikonfirmasi 22 Okt 2026) |
| 6 | Server berada dalam kendali sekolah/pemilik produk dan dapat menjalankan Docker |
| 7 | Prioritas jadwal: KBM rutin > ujian > peminjaman > kegiatan lain |
| 8 | Storage memakai SeaweedFS (Docker); kuota total development 1 GB, production diatur lewat `.env` |
| 9 | User tidak pernah dihapus fisik; hapus = soft delete yang dapat dipulihkan hanya oleh Creator Web |
| 10 | Peminjaman berstatus akhir (Selesai/Dikembalikan, Ditolak, Dibatalkan) diarsipkan otomatis dan hanya terlihat di tab Arsip (baca saja) (dikonfirmasi 25 Okt 2026) |
| 11 | Pengelolaan ruangan hanya Creator Web; Kaprog tidak memiliki akses (keputusan 25 Okt 2026) |
| 12 | Prosedur darurat (CLI) hanya dijalankan Creator Web sebagai pemegang akses server; tidak ada menu UI (keputusan 25 Okt 2026) |

### Pertanyaan terbuka dari draf awal dan jawaban sementara

| No. | Pertanyaan | Jawaban sementara |
| --- | --- | --- |
| 1 | Penyedia layanan email? | Gmail SMTP dengan App Password lewat Nodemailer; template Handlebars |
| 2 | Kebutuhan backup dan recovery? | Backup database harian, backup storage berkala; RPO ≤ 24 jam, RTO ≤ 4 jam [USULAN] |
| 3 | Persyaratan kepatuhan? | Prinsip minimisasi data pribadi (selaras UU PDP); tidak ada regulasi khusus lain yang diketahui [OPEN] |
| 4 | Integrasi pihak ketiga? | Tidak ada pada rilis 1.0 (LMS/SIAKAD out-of-scope) |
| 5 | Dukungan multi-bahasa? | Hanya Bahasa Indonesia; string disiapkan agar dapat diterjemahkan kelak |

### Pertanyaan terbuka lain [OPEN]

| No. | Pertanyaan | Rekomendasi |
| --- | --- | --- |
| 6 | Apakah barang habis pakai (kabel, konektor) perlu dibedakan dari aset tetap? | Ya, dengan penanda dan jumlah stok |
| 7 | Apakah versi dokumen (riwayat revisi file) diperlukan? | Tidak pada rilis 1.0 |
| 8 | Apakah Kaprog boleh mengubah pengaturan sistem? | Hanya sebagian (batas peminjaman, ambang peringatan); sisanya CW; Kaprog tidak mengelola user |
| 9 | Apakah pelapor dapat memberikan email/kontak agar menerima notifikasi? | Opsional |
| 10 | Apakah guru perlu akun (mis. untuk mengajukan sendiri)? | Tidak (dikonfirmasi 29 Okt 2026); guru melapor ke pengelola |
| 11 | Apakah server diakses dari internet atau hanya jaringan sekolah? | Menentukan pilihan queue, captcha login, dan pemeriksaan password bocor (lihat SDD) |
| 12 | Apakah murid perlu mengajukan peminjaman sendiri lewat form publik tanpa login? | Ditunda (dikonfirmasi 25 Okt 2026); murid dan guru melapor ke pengelola yang mencatat atas nama peminjam |
| 13 | Apakah peminjaman terarsip perlu dapat dikembalikan ke status aktif? | Tidak pada rilis 1.0; koreksi lewat Creator Web bila perlu |
| 14 | Bagaimana akses darurat bila Creator Web kehilangan authenticator, backup code, dan akses email? | Prosedur break-glass server-only; hanya Creator Web yang menjalankan (dikonfirmasi 25 Okt 2026); pastikan akses SSH/Docker server tidak dibagikan ke pihak lain [USULAN] |
| 15 | Apakah SeaweedFS menegakkan batas ukuran pada presigned POST (`content-length-range`)? | Diverifikasi saat implementasi; cadangan presigned PUT + pengecekan ukuran saat konfirmasi |
| 16 | Apakah perlu lead time minimal untuk peminjaman? | Tidak (bawaan 0), karena semua peminjaman dicatat langsung oleh pengelola; dapat diatur di Pengaturan sistem [USULAN]; jam operasional, durasi, dan bentrok tetap berlaku |

## Lampiran E — Daftar notifikasi email

| Kode | Pemicu | Penerima | Template Handlebars |
| --- | --- | --- | --- |
| EM-01 | Undangan user | Calon user | `invitation` |
| EM-02 | Lupa password | Pemilik akun | `reset-password` |
| EM-03 | Password diubah | Pemilik akun | `password-changed` |
| EM-04 | Peminjaman lab dicatat tanpa langsung disetujui | Penanggung jawab lab (selain pencatat) | `booking-requested` |
| EM-05 | Peminjaman lab disetujui/ditolak/dibatalkan | Pencatat (bila bukan pelaku keputusan) | `booking-decision` |
| EM-06 | Jadwal berubah/dibatalkan | Pihak terkait | `schedule-changed` |
| EM-07 | Peminjaman alat dicatat tanpa langsung disetujui | Penanggung jawab lab (selain pencatat) | `loan-requested` |
| EM-08 | Keputusan peminjaman alat | Pencatat (bila bukan pelaku keputusan) | `loan-decision` |
| EM-09 | Pengingat jatuh tempo/terlambat | Pencatat dan penanggung jawab lab | `loan-reminder` |
| EM-10 | Laporan kerusakan/kehilangan baru | Penanggung jawab lab | `report-new` |
| EM-11 | Status laporan berubah | Pelapor (jika email diisi) | `report-status` |
| EM-12 | Peringatan sistem (disk/CPU/RAM, layanan down) | CW, KP | `system-alert` |
| EM-13 | Pemulihan akun (magic link pemulihan) | User yang dipulihkan | `account-recovery` |
| EM-14 | Pemakaian storage mencapai 80% kuota | CW | `storage-quota-warning` |
| EM-15 | Reset 2FA darurat (break-glass) | Creator Web | `breakglass-notice` |

## Lampiran F — Checklist kelengkapan PRD

- [x] Problem statement dan tujuan produk
- [x] Target users dan user stories
- [x] Scope dan daftar fitur
- [x] Functional dan non-functional requirements
- [x] Business rules dan user flow
- [x] Acceptance criteria dan success metrics
