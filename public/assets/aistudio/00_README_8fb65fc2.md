# SIMLAB TKJ — Paket Dokumen Perancangan (versi paket 1.7)

Panel administrator manajemen laboratorium TKJ, SMK Muhammadiyah 2 Cileungsi. Paket ini berisi tiga dokumen utama yang disusun berurutan: **PRD → ERD → SDD**, ditambah laporan audit `04_AUDIT.md`, roadmap pengembangan `05_ROADMAP.md`, tiga dokumen kinerja dan API (`06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`, `08_CONCURRENCY.md`), dan kontrak OpenAPI `09_openapi.json`. Nomor versi **sama di semua dokumen** (versi paket 1.7): v1.0 dokumen awal; v1.1 audit Better Auth (**Better Auth sebagai fondasi semua yang berkaitan dengan autentikasi**, bukan auth buatan sendiri, dan fitur bawaan library diutamakan pada domain lain); v1.2 **struktur folder berlapis ala praktik Next.js** (`app`, `components`, `actions`, `config`, `hooks`, `lib`, `services`, `styles`, `types`) dengan **Server Actions untuk mutasi**; v1.3 **keputusan pemilik produk 22 Okt 2026** (storage **SeaweedFS**, 2FA wajib hanya Creator Web, Kaprog tanpa Manajemen User, approval tercatat, peminjaman atas nama dan arsip, serta soft delete + pemulihan user; ringkasan di bagian "Perubahan v1.3"); v1.4 **keputusan 25 Okt 2026** (persetujuan sendiri hanya untuk Staf, Kaprog, dan Creator Web; ruangan dan prosedur darurat (CLI) hanya Creator Web; bagian "Perubahan v1.4") serta penyelarasan istilah antardokumen (`04_AUDIT.md` Bagian 14.4); v1.5 **keputusan 29 Okt 2026** (Kepala Lab setingkat Kaprog tetapi fokus pada lab yang ditugaskan; **tidak ada akun guru**, semua peminjaman dicatat dan disetujui oleh Staf, Kepala Lab, Kaprog, atau Creator Web; bagian "Perubahan v1.5", `04_AUDIT.md` Bagian 15); v1.6 **permintaan 31 Okt 2026** (alur caching ETag/`If-None-Match`/`304`, cache browser, Redis, cache tag Next.js, timeout semua aksi, standar request/response, anti N+1, aturan blocking dan non-blocking dengan worker thread, serta dokumentasi OpenAPI JSON; **jalur baca klien = REST `/api/v1`**; bagian "Perubahan v1.6", `04_AUDIT.md` Bagian 16); v1.7 **permintaan 4 Nov 2026** (**format respons standar** `status`/`code`/`request_id`/`timestamp` untuk sukses dan error, 53 `error_code`, galat validasi 422 per field, paginasi halaman, penamaan `snake_case` yang seragam, dan pembaruan OpenAPI; bagian "Perubahan v1.7", `04_AUDIT.md` Bagian 17).

| File | Isi | Pertanyaan yang dijawab |
| --- | --- | --- |
| `01_PRD.md` | Product Requirements Document (v1.7): 15 komponen + 6 lampiran | Apa yang dibuat dan mengapa? |
| `02_ERD.md` | Entity Relationship Diagram (v1.7): 27 tabel (5 tabel Better Auth + 22 tabel domain), 8 diagram Mermaid, data dictionary, constraint SQL, trigger perlindungan user | Data apa dan bagaimana relasinya? |
| `03_SDD.md` | Software Design Document (v1.7): 17 bagian + 8 lampiran; struktur folder berlapis di Bagian 5, ADR-18 (Server Actions untuk mutasi), ADR-19 (struktur folder), ADR-20 s.d. ADR-23 (SeaweedFS, soft delete user, 2FA Creator Web + break-glass, arsip), ADR-24 (empat role, tanpa akun peminjam), ADR-25 s.d. ADR-28 (REST `GET /api/v1` sebagai jalur baca dengan ETag/304, Redis berversi dan satu pintu `invalidateTags`, standar API dan timeout, aturan non-blocking), ADR-29 (amplop respons standar dan pengecualian format asli Better Auth), ADR-30 (paginasi halaman); Bagian 7.2 dan 7.3 (format respons dan paginasi), 14.6 dan 14.7 (konkurensi dan timeout) | Bagaimana sistem dibangun? |
| `04_AUDIT.md` | Audit atas v1.0 (hasil: v1.1) dan v1.5: 25 temuan autentikasi, 16 temuan modul lain, konfigurasi Better Auth target, risiko residual, daftar [VERIFIKASI]; Bagian 12 mencatat penyesuaian v1.2, Bagian 13 penyesuaian v1.3, Bagian 14 penyesuaian v1.4, Bagian 15 penyesuaian v1.5, Bagian 16 penyesuaian v1.6, dan Bagian 17 penyesuaian v1.7 | Apa yang diubah dan mengapa? |
| `05_ROADMAP.md` | Roadmap pengembangan (v1.7): 51 slice dari fitur kecil ke besar, dengan folder/file pada struktur berlapis, package, Server Action dan rute REST, flowchart Mermaid, dan jalur maju/mundur fitur | Dikerjakan dalam urutan apa, di folder apa, dengan package apa? |
| `06_CACHING_PERFORMANCE.md` | Caching dan kinerja (v1.7): alur lima langkah ETag/`If-None-Match`/`304`, cache browser (HTTP dan IndexedDB), cache Redis berversi, cache tag Next.js dan sinkronisasi frontend-backend, anti N+1, matriks cache untuk 29 endpoint `GET` | Bagaimana data dibuat cepat dan tetap segar? |
| `07_API_STANDARD.md` | Standar API (v1.7): aturan penamaan, amplop respons sukses dan error (`status`, `code`, `message`, `request_id`, `timestamp`), katalog status HTTP 2xx/3xx/4xx/5xx, 53 `error_code`, kosakata `rule` validasi, header, paginasi halaman, 12 kelas timeout, idempotensi, rate limit, kerangka `defineRoute` dan `runAction`, panduan OpenAPI | Bentuk request, response, dan timeout seperti apa? |
| `08_CONCURRENCY.md` | Konkurensi (v1.7): model eksekusi Node, aturan blocking dan non-blocking (NB-01 s.d. NB-14), anggaran event loop, antrean worker dan thread pekerja, penegakan ESLint | Apa yang boleh memblokir dan apa yang harus dipindah? |
| `09_openapi.json` | Kontrak OpenAPI 3.1 dalam JSON (1.7.0): 61 operasi (29 `GET`, 10 rute khusus, 22 endpoint Better Auth), 49 Server Action (`x-server-actions`), 107 skema, parameter query/path/header/cookie, status HTTP standar, amplop respons sukses dan error pada semua operasi | Kontrak mesin-terbaca |

## Ringkasan produk

- **12 fitur** (F01–F12): dashboard monitor, inventaris, peminjaman lab, jadwal lab, peminjaman alat, storage & dokumen, tambah/hapus ruangan, riwayat aktivitas, manajemen user (khusus Creator Web: magic link bawaan Better Auth, Gmail App Password, Handlebars, soft delete + pemulihan), autentikasi (Better Auth: email+password, 2FA authenticator + backup code, lupa password), settings & profil (termasuk ganti password), laporan kerusakan & kehilangan.
- **5 lab**: TKJ 1, TKJ 2, TKJ 3, TIK Umum, Server/Kaprog (data awal, dapat ditambah/dikurangi lewat fitur ruangan).
- **Peran**: Creator Web (super admin permanen, satu-satunya pengelola user dan ruangan), Kaprog (semua lab, menyetujui peminjaman, tanpa Manajemen User dan tanpa pengelolaan ruangan), Kepala Lab TIK (setingkat Kaprog tetapi hanya pada lab yang ditugaskan: TIK dan TKJ 2), dan Staf Lab (Staf 1: TKJ 1, Staf 2: TKJ 3). **Empat role; guru dan murid tidak punya akun**, peminjaman dicatat dan disetujui pengelola. Akses = peran × cakupan lab, dan cakupan lab diatur dinamis lewat penugasan.
- **Arsitektur**: monolith Next.js 16 berlapis (`app → components / actions / services → lib → types, config`) + worker terpisah; PostgreSQL, Redis (dua instance: inti dan cache), dan SeaweedFS (storage S3-kompatibel, kuota lewat `.env`) di Docker. Mutasi dari UI lewat **Server Actions** (`src/actions`), pembacaan interaktif lewat **REST `GET /api/v1`** (ETag, `304`, cache Redis dan cache tag) + TanStack Query, aturan bisnis di `src/services/<domain>`; satu guard bersama untuk semuanya.
- **Autentikasi dan otorisasi**: Better Auth dengan plugin `admin` (role, access control, ban, manajemen user), `twoFactor`, `magicLink` (undangan), `haveIBeenPwned`, dan `captcha` (opsional). Satu-satunya data otorisasi kustom adalah **lab scope** (`user_lab_assignments`), karena Better Auth tidak memiliki otorisasi per lab.

Isi dokumen dalam angka: PRD memuat 75 user story, 103 functional requirement, 84 acceptance criteria, 42 business rule, 33 non-functional requirement (v1.6: +8 untuk kinerja, konkurensi, dan API; v1.7: +1 untuk penamaan dan pesan seragam), dan 13 KPI. Semua ID saling terhubung (ada tabel traceability di Lampiran A PRD).

## Perbedaan PRD, ERD, dan SDD

| Aspek | PRD | ERD | SDD |
| --- | --- | --- | --- |
| Tujuan | Mendefinisikan kebutuhan produk | Merancang struktur data | Merancang solusi teknis |
| Pertanyaan utama | Apa dan mengapa? | Data apa dan bagaimana relasinya? | Bagaimana sistem dibangun? |
| Fokus | Pengguna dan bisnis | Entitas dan relasi database | Arsitektur dan implementasi |
| Bentuk utama | Dokumen requirement | Diagram dan data dictionary | Dokumen desain teknis |
| Pengguna utama | PM, BA, Designer, QA, Developer | DBA, Backend Developer, Analyst | Architect, Developer, DevOps, QA |
| Output | Requirement dan acceptance criteria | Model data yang siap diimplementasikan | Blueprint teknis sistem |

## Urutan pengerjaan yang disarankan

1. **PRD — Definisikan kebutuhan.** Tentukan masalah, pengguna, fitur, business rules, dan acceptance criteria.
2. **ERD — Rancang data.** Identifikasi entitas yang dibutuhkan fitur PRD, lalu tentukan atribut, primary key, foreign key, dan relasinya.
3. **SDD — Rancang implementasi.** Tentukan arsitektur, struktur folder, API, integrasi database, keamanan, dan deployment berdasarkan kebutuhan produk.
4. **Development & Testing.** Implementasikan desain dan uji setiap requirement terhadap acceptance criteria.

Ketiganya tidak selalu dikerjakan secara linear. Dalam pengembangan Agile, PRD, ERD, dan SDD dapat diperbarui secara iteratif saat requirement atau desain berubah. Ringkasan tahap ada di `03_SDD.md` Lampiran F dan rencana rilis di `01_PRD.md` Bagian 15; urutan kerja rinci per slice (folder, file, package) ada di `05_ROADMAP.md`.

## Checklist kelengkapan dokumen

**19/19 selesai**

### PRD

- [x] Problem statement dan tujuan produk
- [x] Target users dan user stories
- [x] Scope dan daftar fitur
- [x] Functional dan non-functional requirements
- [x] Business rules dan user flow
- [x] Acceptance criteria dan success metrics

### ERD

- [x] Semua entitas dan atribut
- [x] Primary key dan foreign key
- [x] Relasi dan cardinality
- [x] Data types dan constraints
- [x] Data dictionary
- [x] Aturan normalisasi dan indeks yang relevan

### SDD

- [x] Arsitektur sistem
- [x] Technology stack dan desain modul
- [x] API specification
- [x] Database design atau referensi ERD
- [x] Alur data dan diagram interaksi
- [x] Security, error handling, dan logging
- [x] Deployment dan strategi testing

## Keputusan yang perlu Anda konfirmasi

Dokumen memakai label **[ASUMSI]**, **[USULAN]**, **[OPEN]**, dan **[VERIFIKASI]** untuk hal yang belum pasti. Yang paling berpengaruh:

| No. | Keputusan | Pilihan di dokumen | Dampak jika berbeda |
| --- | --- | --- | --- |
| 1 | Wewenang Kaprog | **Dikonfirmasi 22 Okt 2026:** Kaprog tidak memiliki akses Manajemen User (undang, ubah, hapus, pulihkan, assign lab); Kaprog menyetujui peminjaman. Hanya Creator Web mengelola user; **sejak 25 Okt 2026 pengelolaan ruangan (F07) juga hanya Creator Web** | Mengubah BR-03/BR-41/BR-42 dan permission `user:*` serta `lab:create/update/archive/delete` pada role `kaprog` (lihat `05_ROADMAP.md` Lampiran E) |
| 2 | Peminjam | **Dikonfirmasi 29 Okt 2026: tidak ada akun guru** (dan tidak ada akun murid); guru dan murid meminjam lewat Staf, Kepala Lab, Kaprog, atau Creator Web, yang mencatat atas nama peminjam, menyetujui, dan bertanggung jawab. Murid tetap melapor kerusakan lewat form publik. Form publik peminjaman **ditunda (dikonfirmasi 25 Okt 2026)** | Menambah form publik dan rate limit/captcha untuk peminjaman, atau role peminjam baru |
| 3 | 2FA | **Dikonfirmasi:** password + aplikasi authenticator + backup code; **wajib hanya Creator Web**, opsional untuk Kaprog dan lainnya (diaktifkan di Pengaturan). Prosedur darurat Creator Web (CLI break-glass) usulan saya **disetujui 25 Okt 2026 dan hanya untuk Creator Web**; risiko Kaprog tanpa 2FA wajib **diterima** | Mengubah `TWO_FACTOR_REQUIRED_ROLES` dan BR-08 |
| 4 | Antrean | Default **BullMQ (Redis)**; QStash/Inngest hanya adapter opsional | Bila server publik dan Anda ingin QStash, cukup ganti driver (ADR-06) |
| 5 | Server publik atau hanya LAN sekolah? | Belum diketahui **[OPEN]** | Memengaruhi pilihan antrean, captcha, TLS, dan domain |
| 6 | Paket yang tidak dipakai | **Dikonfirmasi:** Axios, UploadThing, React Email, `helmet`, `cors`, `crypto-js`; plugin `organization` Better Auth | Alasan dan penggantinya ada di SDD Bagian 4, ADR-12, dan ADR-17 |
| 7 | Parameter aturan bisnis | Jam operasional **07.00–17.00 WIB dikonfirmasi**; undangan 48 jam, password ≥ 12 karakter, lead time peminjaman bawaan 0 hari (v1.5), kuota peringatan 80% masih [USULAN] | Ubah sesuai kebijakan sekolah (`app_settings`) |
| 8 | Kondisi awal inventaris | Diasumsikan dicatat manual/tersebar | Memengaruhi rencana migrasi data di PRD 15.2 |
| 9 | Server dapat mengakses internet? | Diasumsikan ya untuk `haveIBeenPwned` dan Gmail SMTP **[OPEN]** | Bila tidak, matikan `HIBP_ENABLED` dan andalkan panjang password ≥ 12 |
| 10 | Captcha pada login | Opsional (plugin `captcha` Better Auth); captcha form laporan publik memakai verifikasi sendiri **[OPEN]** | Tanpa captcha, andalkan rate limit per IP dan 2FA |
| 11 | Jalur mutasi dari UI | **Server Actions** (jawaban Anda); login/2FA/reset password tetap lewat `authClient`. **Sejak v1.6 pembacaan klien memakai REST `GET /api/v1` dan tRPC ditunda** (keputusan 20) | Bila ingin memakai tRPC kembali, lihat SDD ADR-18 dan ADR-25; `services/` tidak berubah |
| 12 | Struktur folder | Kerangka contoh Anda dipertahankan; tambahan `(public)`, `worker/`, `proxy.ts`, `prisma/`, `docker/`, `tests/`, `docs/`; `next.config.ts` dan tanpa `tailwind.config.js` (Tailwind v4) | Perbedaan dan alasannya ada di SDD Bagian 5.1 |
| 13 | Storage | **Dikonfirmasi:** SeaweedFS (Docker) menggantikan MinIO; development dibatasi 1 GB, production diatur lewat `STORAGE_QUOTA_MB` di `.env`; kuota ditegakkan aplikasi (otoritatif) dan bucket SeaweedFS (lunak) | Penegakan `content-length-range` dan kuota bucket perlu diverifikasi; cadangan presigned PUT + HEAD |
| 14 | Arsip peminjaman | Status akhir (Selesai/Dikembalikan, Ditolak, Dibatalkan) diarsipkan otomatis dan hanya tampil di tab Arsip (baca saja), **dikonfirmasi 25 Okt 2026**; tidak ada fitur kembalikan dari arsip **[OPEN]** | Mengubah BR-37 dan filter tabel |
| 15 | Persetujuan sendiri | **Dikonfirmasi 25 Okt 2026, diperjelas 29 Okt 2026:** Staf, Kepala Lab, Kaprog, dan Creator Web boleh menyetujui peminjaman yang ia catat sendiri, terbatas pada lab yang di-assign (Staf dan Kepala Lab) dan ia bertanggung jawab atas peminjaman itu; tetap tercatat dengan penanda `selfApproved`. Kepala Lab setingkat Kaprog, bukan Staf (tafsiran lama dicabut) | Mengubah BR-35/BR-36; bila sebagian role dikecualikan, perlu permission terpisah (mis. `approve-own`) |
| 16 | Pemulihan user | **Dikonfirmasi 25 Okt 2026:** assignment lab tidak otomatis kembali, password lama tidak berlaku, role dipertahankan, magic link pemulihan 48 jam, hanya Creator Web; alurnya di PRD UF-09 dan SDD 9.12 | Mengubah BR-39 |
| 17 | Pengelolaan ruangan | **Dikonfirmasi 25 Okt 2026:** tambah, ubah, arsip, pulihkan, dan hapus ruangan hanya Creator Web; Kaprog hanya melihat lab di pilihan fitur lain | Mengubah BR-42 dan permission `lab:*` pada role `kaprog` |
| 18 | Kepala Lab | **Dikonfirmasi 29 Okt 2026:** Kepala Lab setingkat Kaprog tetapi hanya fokus pada lab yang ditugaskan. Saya terapkan: hak Kaprog pada resource berbasis lab (inventaris, peminjaman, jadwal, dokumen, laporan, riwayat aktivitas lab) berlaku dengan batas lab scope; data dan pengaturan global (monitor server, penggunaan storage, kategori, pengaturan operasional), Manajemen User, dan ruangan tetap hanya CW/KP **[ASUMSI]** | Mengubah Lampiran B PRD/SDD dan `src/config/permissions.ts`; tes T-39 |
| 19 | Akun guru | **Dikonfirmasi 29 Okt 2026:** tidak ada. Role `peminjam` dihapus (empat role), kolom `requester_id` dan `borrower_id` dihapus, `borrower_name` wajib; email peminjaman hanya ke pengelola; `defaultRole` `staf_lab` sebagai pengaman **[ASUMSI]** | Mengubah ERD (`lab_bookings`, `equipment_loans`, `users.role`), SDD ADR-24, tes T-38; bila guru kelak perlu akun, tambah role dan kolom pemohon |
| 20 | Jalur baca klien | **Dikonfirmasi 31 Okt 2026: REST `/api/v1` (GET)**; tRPC ditunda; mutasi UI tetap Server Action; Axios tetap ditolak (pakai `fetch`) | Mengubah ADR-25; bila tRPC dipakai lagi, ETag/304 dan OpenAPI harus dibangun ulang di atasnya |
| 21 | Redis | Dua instance: `redis` (inti: sesi, rate limit, antrean, versi tag; `noeviction`, AOF) dan `redis-cache` (cache respons; `allkeys-lru`, tanpa persistensi) **[USULAN]** | Satu instance lebih sederhana tetapi cache dapat menyingkirkan sesi atau antrean (ADR-26) |
| 22 | Cache di browser | IndexedDB hanya untuk data tidak sensitif (`REF`, `LISTP`); cache HTTP untuk berkas; bukan `localStorage` **[USULAN]** | Mengubah `config/cache.ts`, `CCH-2`, dan T-48 |
| 23 | Ekspor dan impor besar | XLSX lebih dari 5.000 baris menjadi job `export-large` di thread pekerja (202 + polling); impor diparse di Web Worker browser **[ASUMSI]** | Mengubah `INV-4` dan `WRK-1`; `08_CONCURRENCY.md` Bagian 11 |
| 24 | SSE sinkronisasi cache | Opsional dan default mati (`RT-1`); tanpa SSE tetap benar lewat refetch saat fokus dan `BroadcastChannel` | Aktifkan bila dibutuhkan |
| 25 | Angka timeout, TTL cache, anggaran query | Nilai awal **[USULAN]**; hierarki klien > deadline handler > dependensi wajib dijaga | Disetel saat uji beban (`HRD-4`) |
| 26 | Format respons standar (v1.7) | Sukses: `status`, `code`, `message`, `request_id`, `timestamp`, `data`, `pagination` (hanya daftar). Error: `status`, `code`, `message`, `error_code`, `request_id`, `timestamp`, `errors` (selalu ada), `debug` (hanya development). `code` = status HTTP; satu pesan tetap per `error_code` dan per operasi. Bentuk dasarnya dari contoh Anda; detail lain **[USULAN]** | Mengubah ADR-29, `07` Bagian 3 s.d. 6, dan seluruh contoh di `09_openapi.json` |
| 27 | Penamaan | `snake_case` untuk semua kunci JSON, query, dan path di batas API; segmen URL `kebab-case`; enum domain `UPPER_SNAKE_CASE`; `error_code` berawalan `ERR_`; kode internal TypeScript tetap `camelCase` dengan pemeta eksplisit **[USULAN]** | Bila ingin `camelCase` di JSON, ubah `07` Bagian 2, skema Zod, dan DTO; OpenAPI dibangkitkan ulang |
| 28 | Paginasi | **Halaman** (`page`, `per_page`; bawaan 10, maksimum 100) dengan `total_items`, `total_pages`, dan `links` absolut, menggantikan kursor; `COUNT(*)` eksak, batas offset 50.000 **[USULAN]** | Kursor lebih cepat pada tabel besar tetapi tidak dapat memberi `total_pages` (ADR-30; risiko R-A16) |
| 29 | `/api/auth/*` (Better Auth) | Tetap **format asli Better Auth**, diterjemahkan di klien oleh `fromAuthError()`; tidak dibungkus amplop **[USULAN]** | Membungkus ulang 22 endpoint memutus `authClient` resmi dan mempersulit pembaruan (ADR-29) |
| 30 | Server Action dan galat validasi | Amplop sama dengan REST; transport selalu HTTP 200 sehingga `code` bersifat semantik; sukses menambah `invalidated_tags` dan `redirect_to`; `errors[]` boleh memuat `context` opsional; validasi **422**, bukan 400 **[USULAN]** | Mengubah `runAction`, `ActionResult`, dan T-65 |
| 31 | Riwayat aktivitas | Daftar berawal pada jendela **30 hari terakhir** agar `COUNT(*)` tetap cepat; rentang lebih lebar diminta eksplisit (`from`, `to`) **[USULAN]** | Mengubah FR-F08-02 dan indeks audit |

## Perubahan v1.1 (hasil audit Better Auth)

Rincian lengkap, termasuk alasan setiap perubahan, ada di `04_AUDIT.md`.

| Aspek | v1.0 | v1.1 |
| --- | --- | --- |
| Role dan permission | Tabel `roles`, `permissions`, `role_permissions` | Plugin `admin` + access control Better Auth (`createAccessControl`, `newRole`), didefinisikan di kode |
| Undangan user | Tabel dan endpoint undangan kustom | `admin.createUser` + plugin `magicLink`; status diturunkan dari `email_verified` dan `banned` |
| Nonaktif / hapus user | `is_active`, `deleted_at` | `banned` (sesi otomatis dicabut); hapus fisik via `admin.removeUser` hanya untuk user tanpa riwayat (v1.1), **diganti soft delete + pemulihan pada v1.3** |
| Hierarki akun (Creator Web terlindungi; v1.3: hanya Creator Web memanggil `/admin/*`) | Hanya di tRPC (dapat dilewati lewat `/api/auth/admin/*`) | `hooks.before` + `databaseHooks` Better Auth + trigger DB sebagai lapis terakhir |
| Rate limit login/2FA/reset | `rate-limiter-flexible` kustom | `rateLimit` bawaan Better Auth (storage Redis); `rate-limiter-flexible` hanya untuk jalur non-auth |
| Enkripsi secret 2FA | AES-256-GCM kustom | Ditangani plugin `twoFactor`; `node:crypto` hanya untuk HMAC |
| Tabel | 33 | 27 |

Tetap kustom (dan alasannya di `04_AUDIT.md` Bagian 6): lab scope, guard kebijakan 2FA (sejak v1.3 hanya Creator Web), reset 2FA oleh Creator Web, kebijakan hierarki akun, serta soft delete/pemulihan user dan prosedur darurat (v1.3).

## Perubahan v1.2 (struktur folder berlapis dan Server Actions)

| Dokumen | Perubahan |
| --- | --- |
| `03_SDD.md` v1.2 | Bagian 5 ditulis ulang (pohon folder, matriks impor antar-layer, penamaan, daftar periksa fitur baru); guard terpusat `runAction` / tRPC / `requirePage` di Bagian 10.3; katalog operasi memakai tipe `query`, `action`, `route`; ADR-02 digantikan ADR-18, ditambah ADR-19; tes T-25 dan T-26 |
| `05_ROADMAP.md` v1.2 | Seluruh path slice dikonversi ke struktur baru; bagian 1.6 (tabel "Saya ingin ... → buat di") dan alur kerja per slice; slice `FND-6` kini juga membangun kerangka Server Action |
| `04_AUDIT.md` v1.2 | Bagian 12: pemetaan lokasi file dan jalur mutasi; keputusan audit tidak berubah |
| `01_PRD.md`, `02_ERD.md` | Tidak berubah pada v1.2 (tetap isi v1.1); berubah pada keputusan 22 Okt 2026 (menjadi v1.3) |

## Perubahan v1.3 (keputusan pemilik produk 22 Okt 2026)

Rincian dan alasan ada di `04_AUDIT.md` Bagian 13.

| Keputusan | Dampak utama |
| --- | --- |
| Storage: **SeaweedFS** (Docker) menggantikan MinIO; development 1 GB, production lewat `.env` | Compose `seaweedfs` + `seaweedfs-init`, variabel `S3_*` dan `STORAGE_QUOTA_MB`; kuota dua lapis; peringatan 80% (EM-14); ADR-20; PRD FR-F06-09, BR-40 |
| Jam operasional **07.00–17.00 WIB** | Nilai awal `lab.operating_hours`; PRD BR-15; tes T-36 |
| 2FA: authenticator + backup code + password; **wajib hanya Creator Web**, opsional untuk lainnya | `TWO_FACTOR_REQUIRED_ROLES = ['creator_web']`; PRD BR-08, FR-F10-07; prosedur darurat `AUTH-8` (EM-15, T-31); ADR-22; risiko R15 dan R16 |
| Paket yang tidak dipakai (Axios, UploadThing, React Email, `helmet`, `cors`, `crypto-js`) | Dikonfirmasi; tidak ada perubahan |
| Kaprog tidak dapat mengakses Manajemen User | Hanya Creator Web memanggil `/admin/*` (hook `ERR_ADMIN_ENDPOINT_FORBIDDEN`); PRD BR-03, BR-41; T-27 |
| Kaprog dan pengguna lain dapat **menyetujui** peminjaman; pemberi izin **tercatat** | `decided_by`/`approved_by` + audit `booking.approve`/`loan.approve`; PRD BR-35; T-33 |
| Staf dan Kaprog dapat **menambah, mengedit, dan menandai selesai** peminjaman | Pencatatan atas nama guru/murid (+ "langsung disetujui"), `update`, `complete`; PRD BR-36; T-34 |
| Peminjaman selesai/dikembalikan **diarsipkan**, tidak tampil di tabel utama | `archived_at` otomatis + tab Arsip (baca saja); PRD BR-37; T-35; ADR-23 |
| **Soft delete** user (bukan hard delete) dan **pemulihan** user lewat magic link, hanya Creator Web | `deleted_at`, `restored_at`; trigger `forbid_user_hard_delete`; `deleteUser`, `restoreUser`, template `account-recovery` (EM-13); PRD BR-38, BR-39; T-28, T-29; ADR-21 |

Dokumen yang berubah: `01_PRD.md`, `02_ERD.md`, `03_SDD.md`, `04_AUDIT.md`, `05_ROADMAP.md` (slice baru `AUTH-8`) dan `00_README.md`; seluruhnya menjadi v1.3.

## Perubahan v1.4 (keputusan pemilik produk 25 Okt 2026)

Rincian ada di `04_AUDIT.md` Bagian 14.

| Keputusan | Dampak utama |
| --- | --- |
| **Hanya Staf, Kaprog, dan Creator Web** boleh menyetujui pengajuannya sendiri (Peminjam tidak); murid melapor ke staf, staf mencatat atas nama murid dan menyetujuinya sendiri, terbatas pada lab yang dikelolanya dan ia bertanggung jawab atas lab itu | Larangan persetujuan sendiri dihapus; audit memakai penanda `selfApproved`; PRD BR-35, BR-36, AC-F03-10, AC-F05-09; SDD 9.4, T-33 |
| Pengelolaan ruangan (F07) **hanya Creator Web**, Kaprog tidak memiliki akses | `lab:create/update/archive/delete` hanya `creator_web`; PRD BR-42, AC-F07-05; SDD Lampiran B; tes T-37; Roadmap `LAB-1` |
| Prosedur darurat CLI (break-glass) disetujui, **hanya Creator Web** | Tidak ada menu UI; pembatasan = kepemilikan akses server (SSH/Docker) oleh Creator Web, ditambah audit dan email EM-15; PRD FR-F10-09; Roadmap `AUTH-8` |
| Risiko Kaprog tanpa 2FA wajib diterima | PRD R15 dan Audit R-A6 ditandai diterima |
| Detail pemulihan user disetujui; pengguna tanpa assignment lab tidak melihat data lab apa pun | PRD BR-04, AC-F09-13; SDD 9.12, 10.6; Roadmap `LAB-2`, `USR-2` |
| Arsip (termasuk Ditolak/Dibatalkan) dikonfirmasi; form publik peminjaman murid ditunda | Tanda [ASUMSI]/[OPEN] diganti "dikonfirmasi"; tidak ada perubahan desain |
| Penyelarasan istilah, nama rute, nama permission, dan **nomor versi** antardokumen (satu nomor versi paket) | Daftar 14 temuan dan perbaikannya di `04_AUDIT.md` Bagian 14.4; tidak ada perubahan desain |

Dokumen yang berubah: seluruh dokumen menjadi v1.4. `02_ERD.md` hanya berubah pada istilah; struktur data tetap karena kolom keputusan sudah mendukung persetujuan sendiri.

## Perubahan v1.5 (keputusan pemilik produk 29 Okt 2026)

Rincian ada di `04_AUDIT.md` Bagian 15.

| Keputusan | Dampak utama |
| --- | --- |
| **Kepala Lab setingkat Kaprog**, bukan setingkat Staf, tetapi hanya fokus pada lab yang ditugaskan | Kepala Lab memegang hak Kaprog pada resource berbasis lab dengan batas lab scope (termasuk riwayat aktivitas dan ekspor per lab, hapus laporan); data global dan pengaturan global tetap CW/KP **[ASUMSI]**; PRD 4.2, BR-35, Lampiran B; SDD Lampiran B, ADR-24; tes T-39 |
| **Tidak ada akun guru**; guru dan murid meminjam lewat Staf, Kepala Lab, Kaprog, atau Creator Web, yang mencatat, menyetujui, dan bertanggung jawab | Role `peminjam` dihapus (4 role); `requester_id` dan `borrower_id` dihapus, `borrower_name` wajib; form "Catat peminjaman" menggantikan pengajuan oleh peminjam; email hanya ke pengelola; lead time bawaan 0; PRD F03, F05, BR-35, BR-36; ERD; SDD ADR-24; tes T-38; Roadmap `BKG-1`, `LON-1`, `AUTH-2` |
| Prosedur darurat CLI dibatasi lewat akses server (dikonfirmasi) dan ruangan hanya Creator Web (dikonfirmasi) | Tidak ada perubahan desain |

Dokumen yang berubah: `01_PRD.md`, `02_ERD.md`, `03_SDD.md`, `04_AUDIT.md`, `05_ROADMAP.md`, dan `00_README.md`; seluruhnya menjadi v1.5. Jumlah user story (75), kebutuhan fungsional (103), kriteria penerimaan (84), aturan bisnis (42), tabel (27), dan slice roadmap (44) tidak berubah; ADR menjadi 24 dan tes menjadi T-01 s.d. T-39.

## Perubahan v1.6 (permintaan pemilik produk 31 Okt 2026)

Rincian ada di `04_AUDIT.md` Bagian 16; desain lengkap di `06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`, `08_CONCURRENCY.md`, dan `09_openapi.json`. Bentuk amplop, `appCode`, `meta.invalidated`, paginasi kursor, dan angka skema pada tabel berikut adalah **keadaan v1.6**; v1.7 menggantikannya (bagian "Perubahan v1.7").

| Permintaan | Dampak utama |
| --- | --- |
| Alur caching: respons ber-ETag, data berat disimpan di browser, `If-None-Match`, `304 Not Modified` tanpa data, klien memakai cache | Alur lima langkah (`06` Bagian 3); ETag weak per pengguna dan lingkup lab; `304` hanya setelah autentikasi; HTTP cache untuk berkas (`/api/v1/files/{objectId}`), TanStack Query, dan IndexedDB (allowlist); SDD 14.1; PRD NFR-PERF-04 s.d. 06 |
| Timeout untuk semua aksi | 12 kelas timeout dan hierarki berlapis (Caddy, Node, PostgreSQL, Redis, S3, SMTP, job); `07` Bagian 8; SDD 14.7 |
| Standardisasi request dan response | Amplop `{ ok, data, meta }`, galat dipetakan ke RFC 9457, 41 `appCode`, paginasi kursor, `Idempotency-Key`, `RateLimit-*`; `07`; ADR-27. **Bentuk amplop, `appCode`, RFC 9457, dan paginasi kursor digantikan pada v1.7 (lihat di bawah)** |
| Redis cache di server Next.js | Dua instance Redis, kunci berversi, *single-flight*, *circuit breaker* ke `BYPASS`; `06` Bagian 6; ADR-26; `CCH-1` |
| Perbaiki N+1 | Aturan Q-01 s.d. Q-07, lint, anggaran query per endpoint, uji N=5 versus N=50; `06` Bagian 10; T-49; `NPO-1` |
| Cache tag Next.js untuk data UI dan sinkronisasi frontend-backend | `invalidateTags()` satu pintu, `meta.invalidated` ke klien, kamus tag tunggal, SSE opsional; `06` Bagian 7 dan 8; `CCH-1`, `CCH-2`, `RT-1` |
| Multi-threading worker dan aturan blocking/non-blocking | `08_CONCURRENCY.md` (NB-01 s.d. NB-14), antrean `heavy` di thread terisolasi, semaphore Argon2 dan `sharp`, ESLint; ADR-28; `NPO-1`, `WRK-1` |
| Dokumentasi OpenAPI dalam JSON | `09_openapi.json`: 61 operasi, 49 Server Action (`x-server-actions`), 102 skema; dibangkitkan dari registri dan dijaga di CI; `API-1` |
| Jalur baca klien (dikonfirmasi: REST `/api/v1`) | tRPC keluar dari jalur baca; `FND-6` ditulis ulang; rute `app/api/v1/**` menggantikan router tRPC; ADR-25 (mengubah sebagian ADR-18) |

Dokumen yang berubah: `01_PRD.md`, `02_ERD.md`, `03_SDD.md`, `04_AUDIT.md`, `05_ROADMAP.md`, dan `00_README.md`; dokumen baru: `06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`, `08_CONCURRENCY.md`, dan `09_openapi.json`. Seluruhnya menjadi v1.6. Jumlah user story (75), kebutuhan fungsional (103), kriteria penerimaan (84), aturan bisnis (42), KPI (13), dan tabel (27) tidak berubah; NFR menjadi 32 (+8), ADR menjadi 28 (+4: ADR-25 s.d. 28), tes menjadi T-01 s.d. T-58 (+19), dan slice roadmap menjadi 51 (+7: `API-1`, `NPO-1`, `CCH-1`, `CCH-2`, `CCH-3`, `WRK-1`, `RT-1`). ERD hanya mendapat satu nilai enum (`storage_purpose` `EXPORT`) dan satu kolom opsional (`storage_objects.checksum_sha256`).

## Perubahan v1.7 (permintaan pemilik produk 4 Nov 2026)

Rincian ada di `04_AUDIT.md` Bagian 17; desain lengkap di `07_API_STANDARD.md` (Bagian 2 s.d. 7, contoh di Bagian 13, Lampiran D), SDD 7.2, 7.3, ADR-29, ADR-30, dan `09_openapi.json` (1.7.0).

| Permintaan | Dampak utama |
| --- | --- |
| OpenAPI dengan standar respons yang lebih baik dan konsisten, mengikuti dua contoh acuan | Dua amplop tetap dengan urutan kunci tetap; `code` = status HTTP; `request_id` `req-<UUID v4>`; `timestamp` ISO 8601 UTC; `errors` selalu ada pada error; `debug` hanya development (`APP_ENV=development` dan `API_DEBUG=true`); dipakai di semua operasi dan Server Action; `07` Bagian 3 s.d. 5; ADR-29 |
| Format penulisan kata yang sama di semua tempat | `snake_case` di batas API, `kebab-case` untuk URL, `UPPER_SNAKE_CASE` untuk enum domain dan `error_code`; pesan Bahasa Indonesia, satu per kode; `07` Bagian 2 dan Lampiran D; PRD NFR-API-03 |
| Contoh acuan paginasi | Paginasi halaman (`page`, `per_page`, `pagination` dengan `current_page`, `total_items`, `total_pages`, `links`); SDD 7.3; ADR-30; anggaran query daftar +1 untuk `COUNT(*)` |
| Contoh acuan error validasi | Galat validasi menjadi 422 `ERR_VALIDATION_FAILED` dengan `errors[]` (`field`, `rule`, `message`); 53 `error_code`; 31 `rule` dari isu Zod; `07` Bagian 5 |
| Konsistensi semua jalur | Server Action memakai amplop yang sama; pengecualian tanpa amplop hanya `304`, `307`, biner atau stream, SSE, dan `/api/auth/*` (format asli Better Auth); `07` Bagian 3.7 |

Dokumen yang berubah: seluruh sepuluh berkas menjadi v1.7 (`08_CONCURRENCY.md` hanya nomor versi dan tanggal). Jumlah user story (75), kebutuhan fungsional (103), kriteria penerimaan (84), aturan bisnis (42), KPI (13), tabel (27), dan slice roadmap (51) tidak berubah; NFR menjadi 33 (+1: NFR-API-03), ADR menjadi 30 (+2: ADR-29 dan ADR-30), tes menjadi T-01 s.d. T-66 (+8: T-59 s.d. T-66), `error_code` menjadi 53 (sebelumnya 41 `appCode`), dan skema OpenAPI menjadi 107 (sebelumnya 102). ERD tidak berubah struktur: hanya catatan paginasi halaman, format `request_id`, dan kunci JSON `snake_case` pada `before_data` dan `after_data`. Tidak ada perubahan fitur, peran, atau aturan bisnis.

**Verifikasi lanjutan (7 Nov 2026, `04_AUDIT.md` Bagian 17.6).** Pemetaan isu Zod ke `rule` terverifikasi pada Zod 4.0.0 (38 kasus; fungsi pemeta menjadi `zodIssueToErrorItems` dan mengembalikan daftar, `07` Bagian 5.3.1); seluruh 63 diagram Mermaid dirender dengan `mmdc` tanpa galat (menemukan dan memperbaiki 9 sisa `ok true` v1.6 di diagram SDD); Redocly dan Spectral asli tetap belum dijalankan (registri paket ditolak), diganti pemeriksa tiruan sebagian aturan dengan 0 error dan 5 peringatan yang diterima.

## Catatan penting

- **Versi paket tidak dikarang.** Dokumen menulis "latest stable saat setup". Daftar API/konfigurasi yang harus dicek ke dokumentasi resmi (Next.js 16 Cache Components, Prisma terbaru, Better Auth, SeaweedFS, BullMQ, batas Gmail, dll.) ada di `03_SDD.md` Lampiran H dan `04_AUDIT.md` Bagian 10.
- **Diagram Mermaid** (38 blok pada PRD/ERD/SDD, 19 pada roadmap, dan 6 pada `06` s.d. `08`; total 63) sudah diperiksa sintaksnya dengan skrip (nol masalah) dan **dirender dengan `mmdc`** pada 7 Nov 2026: 63 dari 63 berhasil tanpa galat. Dua diagram diperiksa visual (ERD dan sequence undangan user; pemeriksaan ini menemukan dan memperbaiki 9 sisa `ok true` v1.6 di diagram SDD); 61 lainnya hanya diperiksa lolos render, jadi tata letaknya tetap perlu dilihat di GitHub, VS Code (ekstensi Mermaid), atau mermaid.live.
- **OpenAPI** (`09_openapi.json`) diperiksa dengan pemeriksa struktur buatan sendiri (semua `$ref` valid, skema valid terhadap meta-skema JSON Schema 2020-12, contoh sesuai skema, termasuk 554 contoh amplop; nol galat dan nol peringatan) dan dengan pemeriksa tambahan yang meniru **sebagian** aturan Redocly dan Spectral (0 error, 5 peringatan yang diterima; `07` Bagian 11.2). **Validator resmi (Redocly atau Spectral) belum dijalankan** karena registri paket (npm, PyPI, JSR, GitHub) ditolak kebijakan jaringan lingkungan penyusunan; jalankan `npx @redocly/cli lint 09_openapi.json` dan `npx @stoplight/spectral-cli lint 09_openapi.json` pada mesin yang dapat mengunduh paket sebelum dipakai. Angka timeout, TTL, dan anggaran query adalah nilai awal yang perlu diukur saat uji beban.
- **Skema Prisma** (`schema.prisma`) belum disertakan. Tabel Better Auth sebaiknya **dibangkitkan** dengan `npx auth@latest generate` lalu `prisma migrate`; ERD memuat kolom, tipe, enum, constraint, dan SQL kustom sebagai acuan untuk tabel domain dan untuk memeriksa hasil generate.
- **Pemetaan isu Zod ke `rule` validasi** (31 kata, `07` Bagian 5.3 dan 5.3.1) **terverifikasi** pada Zod 4.0.0 (`zod/v4` dari `zod@3.25.76`): 38 kasus sesuai, termasuk cuplikan acuan (lulus `tsc --strict`). Rilis 4.x yang lebih baru belum diuji; jalankan ulang tes T-63 setiap `zod` dinaikkan.
- **Risiko residual autentikasi** (rinci di `04_AUDIT.md` Bagian 10): tidak ada lockout per akun lintas IP; rotasi `BETTER_AUTH_SECRET` memengaruhi secret 2FA yang tersimpan; `haveIBeenPwned` memerlukan akses keluar; beberapa perilaku (mis. `createUser` tanpa password, hook pada panggilan `auth.api` dari server) ditandai [VERIFIKASI] dan wajib dites sebelum implementasi.
- Draf PRD awal ("LabManager") yang Anda lampirkan dipakai sebagai referensi dan diperluas: user story, fungsi, dan pertanyaan terbuka dari draf tersebut sudah tercakup (jawaban sementara ada di PRD Lampiran D).
