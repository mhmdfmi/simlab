# SDD — Software Design Document

## SIMLAB TKJ: Panel Administrator Manajemen Laboratorium TKJ

| Atribut | Nilai |
| --- | --- |
| Produk | SIMLAB TKJ, SMK Muhammadiyah 2 Cileungsi |
| Versi dokumen | 1.7 (nomor versi paket, sama di semua dokumen; v1.7: format respons standar `status`/`code`/`request_id`, katalog `error_code`, paginasi halaman, dan `snake_case` di batas API; v1.6: caching ETag/304, Redis, cache tag, timeout, standar API, concurrency, OpenAPI, dan jalur baca REST; v1.5: tanpa akun guru/peminjam dan Kepala Lab setingkat Kaprog; v1.4: persetujuan sendiri, ruangan hanya Creator Web, CLI hanya Creator Web; v1.3: SeaweedFS + kuota storage, 2FA wajib hanya Creator Web, manajemen user hanya Creator Web dengan soft delete dan pemulihan, approval/arsip peminjaman; v1.2: struktur folder berlapis dan mutasi lewat Server Actions; v1.1: Better Auth sebagai fondasi autentikasi, lihat `04_AUDIT.md`) |
| Tanggal | 5 November 2026 |
| Gaya arsitektur | Monolith berlapis per domain (Next.js App Router) + worker terpisah |
| Dokumen terkait | `01_PRD.md` (kebutuhan), `02_ERD.md` (model data), `04_AUDIT.md` (audit dan alasan perubahan v1.1 sampai v1.7), `05_ROADMAP.md` (urutan pembangunan per slice), `06_CACHING_PERFORMANCE.md` (alur ETag/304, cache Redis, cache tag, anti-N+1), `07_API_STANDARD.md` (amplop respons, katalog `error_code`, paginasi, status HTTP, timeout semua aksi), `08_CONCURRENCY.md` (kode blocking vs non-blocking, worker thread), `09_openapi.json` (kontrak HTTP OpenAPI 3.1) |
| Perubahan v1.3 (keputusan pemilik produk, 22 Okt 2026) | (1) MinIO diganti **SeaweedFS** (Docker) dengan kuota dua lapis, `STORAGE_QUOTA_MB` (development 1 GB, production lewat `.env`): Bagian 9.7, 11.7, 13, ADR-20. (2) **2FA wajib hanya Creator Web**; peran lain opsional; prosedur darurat Creator Web: Bagian 10.8–10.9, ADR-22. (3) **Menu Pengguna hanya Creator Web**; hierarki akun disederhanakan: Bagian 10.4. (4) **Soft delete user + pemulihan lewat magic link** (hanya Creator Web): Bagian 9.12, 10.6, ADR-21. (5) **Approval tercatat, peminjaman atas nama, tandai selesai, arsip otomatis**: Bagian 7.5, 9.4, 9.5, 9.10, 9.13, ADR-23. (6) Jam operasional 07.00–17.00 dikonfirmasi |
| Perubahan v1.4 (keputusan pemilik produk, 25 Okt 2026) | (1) **Persetujuan sendiri diizinkan hanya bagi Staf (Staf Lab dan Kepala Lab TIK), Kaprog, dan Creator Web** (Staf hanya di lab scope-nya dan bertanggung jawab atas lab itu; Peminjam tidak); tetap dicatat dengan penanda `selfApproved`: Bagian 9.4, 9.5, T-33. (2) **Pengelolaan ruangan hanya Creator Web**: permission `lab:create/update/archive/delete` dicabut dari `kaprog`: Bagian 10.2 dan Lampiran B, T-37. (3) **Skrip break-glass hanya untuk Creator Web** (pemegang akses server), tanpa menu UI: Bagian 10.9, ADR-22. (4) Risiko Kaprog tanpa 2FA wajib diterima pemilik produk. (5) Dikonfirmasi: arsip mencakup Ditolak/Dibatalkan; form publik peminjaman murid ditunda. (6) Detail pemulihan user dikonfirmasi; `labIds` kosong berarti tidak ada data lab (bukan semua lab): Bagian 9.12, 10.6, T-29 |
| Perubahan v1.5 (keputusan pemilik produk, 29 Okt 2026) | (1) **Tidak ada akun guru/peminjam**: role `peminjam` dihapus (empat role); semua peminjaman lab dan alat dicatat pengelola atas nama peminjam (`borrower` wajib): Bagian 7.5, 7.7, 9.4, 9.13, 10.2, Lampiran B, ADR-24, T-33, T-34, T-37, T-38. Permission `*:read-own`, `*:create`, `*:cancel-own`, `dashboard:view-own`, dan `asset:read-availability` dihapus; `defaultRole` menjadi `staf_lab`. (2) **Kepala Lab setingkat Kaprog** dan dibatasi lab yang di-assign: `audit:read-all`/`audit:export` dan `report:delete` kini berlaku bagi KL dalam lab scope (Lampiran B, T-39); data dan pengaturan global tetap CW/KP [ASUMSI]. (3) Email keputusan dan pengingat dikirim ke pencatat dan penanggung jawab lab, bukan ke peminjam (katalog template email). |
| Perubahan v1.6 (permintaan pemilik produk, 31 Okt 2026) | (1) **Jalur baca klien = REST `GET /api/v1`** (dikonfirmasi); tRPC keluar dari jalur baca dan tidak dipakai (ditunda, opsional); mutasi UI tetap Server Action: Bagian 3.4, 5, 7, ADR-25 (mengubah sebagian ADR-18). (2) **Alur caching ETag/`If-None-Match`/304**, cache browser (IndexedDB allowlist), cache Redis berversi, cache tag Next.js terpusat lewat `invalidateTags()`, sinkronisasi frontend-backend, anti-N+1 dengan anggaran query: Bagian 14, `06_CACHING_PERFORMANCE.md`, ADR-26. (3) **Standardisasi request/respons**, katalog status HTTP, `appCode`, header, paginasi, dan **timeout untuk semua aksi**: Bagian 7, 12, `07_API_STANDARD.md`, ADR-27. (4) **Aturan kode blocking/non-blocking** dan worker thread terisolasi untuk pekerjaan CPU berat: Bagian 14.6, `08_CONCURRENCY.md`, ADR-28. (5) **OpenAPI 3.1 (JSON)** `09_openapi.json`. (6) Dua instance Redis (`redis` inti dan `redis-cache`), rute berkas stabil `/api/v1/files/{objectId}`, purpose `EXPORT` dan ekspor besar asinkron, tes T-40 s.d. T-58 |
| Perubahan v1.7 (permintaan pemilik produk, 4 Nov 2026) | (1) **Format respons standar** untuk semua JSON yang dibuat aplikasi: sukses `{ status, code, message, request_id, timestamp, data, pagination? }`, error `{ status, code, message, error_code, request_id, timestamp, errors, debug? }`; Server Action memakai amplop yang sama (ditambah `invalidated_tags` dan `redirect_to`): Bagian 5.3, 7.2, 12.1, ADR-29. (2) **Penamaan seragam**: semua kunci JSON, parameter query, dan parameter path `snake_case`; segmen URL `kebab-case`; nilai enum domain `UPPER_SNAKE_CASE`; kode internal TypeScript tetap `camelCase` dan diterjemahkan di batas API. (3) **`appCode` menjadi `error_code`** berawalan `ERR_` (53 kode), `code` kini selalu berarti status HTTP, dan galat validasi menjadi **422** dengan `errors[]` per field (`field`, `rule`, `message`). (4) **Paginasi halaman** (`page`, `per_page`, `pagination` dengan `total_items`, `total_pages`, `links`) menggantikan kursor: Bagian 7.3, ADR-30. (5) Blok `debug` hanya pada development. (6) `/api/auth/*` tetap bentuk bawaan Better Auth, diterjemahkan di klien lewat `fromAuthError()`: ADR-29. (7) Tes T-59 s.d. T-66. Rincian: `07_API_STANDARD.md` (Bagian 3 sampai 7, Lampiran D) dan `09_openapi.json` (1.7.0) |

**Konvensi label**

- **[ASUMSI]**: keputusan teknis yang perlu dikonfirmasi.
- **[VERIFIKASI]**: API/konfigurasi yang harus dicek ke dokumentasi resmi versi yang dipakai saat setup (versi bergerak cepat; dokumen ini tidak mengarang nomor versi).
- **[OPEN]**: pertanyaan terbuka.
- **[USULAN]**: angka/parameter awal.
- Kode ditulis sebagai **kontrak dan pola**, bukan implementasi penuh.

## Daftar Isi

1. Introduction & Purpose
2. System Overview
3. Architecture Design
4. Technology Stack
5. Component / Module Design
6. Database Design
7. API Design
8. Data Flow
9. Sequence / Activity Diagrams
10. Authentication & Authorization
11. Security Design
12. Error Handling & Logging
13. Deployment / Infrastructure
14. Performance & Scalability
15. Testing Strategy
16. Design Decisions
17. Assumptions & Constraints
- Lampiran A–H

---

## 1. Introduction & Purpose

### 1.1 Tujuan

Dokumen ini menjelaskan **bagaimana** SIMLAB TKJ dirancang dan dibangun secara teknis untuk memenuhi kebutuhan pada PRD dan model data pada ERD: arsitektur, struktur folder dan domain, API, keamanan, deployment, performa, dan pengujian.

### 1.2 Ruang lingkup

Mencakup seluruh fitur F01–F12. Tidak mencakup desain visual rinci (lihat PRD Bagian 10) maupun skema kolom (lihat ERD Bagian 3).

### 1.3 Audiens

Software architect, backend/frontend developer, DevOps, dan QA.

### 1.4 Definisi singkat

| Istilah | Arti |
| --- | --- |
| RSC | React Server Component |
| REST `/api/v1` | Jalur **baca** klien: `GET` ber-`ETag` yang mendukung `If-None-Match` dan respons `304` (ADR-25). Menggantikan tRPC pada jalur baca; tRPC tidak dipakai |
| ETag / 304 | Validator versi data: klien mengirim `If-None-Match`; bila tidak berubah server menjawab `304 Not Modified` tanpa isi (`06_CACHING_PERFORMANCE.md`) |
| `invalidateTags()` | Satu-satunya jalan invalidasi cache: menaikkan versi tag di Redis, memberi tahu cache komponen Next.js, dan mengembalikan daftar tag ke klien (ADR-26) |
| Kelas timeout / kelas cache | Kategori tetap (mis. `Q_LIST`, `M_STD`; `REF`, `LIST`) yang menentukan batas waktu dan kebijakan cache setiap operasi (`07_API_STANDARD.md`, `06_CACHING_PERFORMANCE.md`) |
| Server Action | Fungsi server Next.js (`'use server'`) yang dipanggil dari komponen; dipakai untuk **semua mutasi** dari UI (ADR-18) |
| Service | Lapisan aturan bisnis dan akses data di `src/services/<domain>`; dipakai bersama oleh Server Component, Server Action, Route Handler REST `/api/v1`, dan worker |
| Domain | Satu area fitur (mis. `labs`, `inventory`); muncul sebagai subfolder di tiap layer (ADR-19) |
| `ActionResult` | Bentuk hasil seragam Server Action: amplop sukses (`status: "success"`, `data`, `invalidated_tags`) atau amplop error (`status: "error"`, `error_code`, `errors`), sama dengan REST (Bagian 7.2) |
| Lab scope | Himpunan lab yang boleh diakses seorang user |
| Peran global | Creator Web dan Kaprog (cakupan **semua lab**). Istilah ini hanya soal lab scope; hak mengelola user dan kewajiban 2FA tidak mengikuti istilah ini (khusus Creator Web, Bagian 10.4 dan 10.8) |
| Access control (AC) | Definisi role dan permission milik Better Auth (`createAccessControl`, `newRole`), ditulis di kode |
| Hook Better Auth | `hooks.before/after` dan `databaseHooks`: titik ekstensi resmi untuk kebijakan dan audit |
| Presigned URL | URL sementara bertanda tangan untuk akses langsung ke storage |
| Soft delete user | Penghapusan user tanpa menghapus baris: `deleted_at` diisi, akun di-ban, sesi dicabut; dapat dipulihkan Creator Web (ADR-21) |
| Arsip peminjaman | Peminjaman berstatus akhir (`archived_at` terisi): disembunyikan dari tabel utama, tersedia di tab Arsip (ADR-23) |
| ADR | Architecture Decision Record (Bagian 16) |

---

## 2. System Overview

### 2.1 Konteks sistem

```mermaid
flowchart LR
  U1["Pengelola<br/>CW, Kaprog, KL, Staf"]
  U3["Murid<br/>(tanpa akun)"]
  S["SIMLAB TKJ<br/>(Next.js + Worker)"]
  G["Gmail SMTP<br/>(App Password)"]
  Q["Layanan antrean<br/>(opsional, lihat ADR-06)"]
  SE["Sentry"]
  CF["Captcha<br/>(Turnstile)"]

  U1 -->|"HTTPS"| S
  U3 -->|"HTTPS (form publik)"| S
  S -->|"SMTP"| G
  S -.->|"job"| Q
  S -->|"error dan trace"| SE
  S -->|"verifikasi token"| CF
```

### 2.2 Ringkasan

Satu aplikasi Next.js menyajikan antarmuka panel, form publik, mutasi data (Server Actions), pembacaan klien (REST `GET /api/v1` ber-ETag), dan endpoint autentikasi. Proses **worker** terpisah menjalankan pekerjaan latar (email, pengumpul metrik, pengingat, pembersihan). Data disimpan di PostgreSQL, cache/rate-limit/antrean di Redis (dua instance: inti dan cache), dan file di SeaweedFS (gateway S3, Docker) dengan kuota total yang diatur lewat `.env`.

### 2.3 Pemetaan fitur ke domain

| Fitur | Domain (subfolder di tiap layer) | Tabel utama (ERD) |
| --- | --- | --- |
| F01 Dashboard | `dashboard`, `monitoring` | server_metric_snapshots, assets, lab_bookings, equipment_loans, damage_reports |
| F02 Inventaris | `inventory` | assets, asset_categories, asset_histories |
| F03 Peminjaman Lab | `lab-booking` | lab_bookings, lab_schedules |
| F04 Jadwal Lab | `schedule` | lab_schedules, schedule_recurrences |
| F05 Peminjaman Alat | `equipment-loan` | equipment_loans, equipment_loan_items |
| F06 Storage & Documents | `documents`, `storage` | documents, document_folders, storage_objects |
| F07 Ruangan | `labs` | labs, user_lab_assignments |
| F08 Riwayat Aktivitas | `audit` | audit_logs |
| F09 Manajemen User (hanya Creator Web) | `users` (orkestrasi undangan, soft delete, pemulihan, dan lab scope) di atas plugin `admin` + `magicLink` Better Auth | users, user_lab_assignments, verifications, email_logs |
| F10 Authentication | `auth` (konfigurasi dan hook Better Auth) | users, accounts, sessions, two_factors, verifications |
| F11 Settings & Profile | `settings`, `profile` | users (kolom profil), user_preferences, app_settings |
| F12 Laporan Kerusakan | `damage-reports`, `public-report` | damage_reports (+attachments, events) |

### 2.4 Batasan sistem

Antarmuka Bahasa Indonesia; zona waktu Asia/Jakarta; satu sekolah (bukan multi-tenant antar sekolah); web responsif tanpa aplikasi native.

---

## 3. Architecture Design

### 3.1 Gaya arsitektur

**Monolith berlapis per domain**: satu basis kode, satu deployable utama (`app`), satu proses `worker`. Kode disusun **berlapis** mengikuti praktik umum Next.js (`app`, `components`, `actions`, `services`, `hooks`, `lib`, `config`, `types`) dan di dalam tiap layer dikelompokkan **per domain** (ADR-19). Pemisahan menjadi layanan terpisah **tidak** dilakukan (ADR-01) tetapi batas domain pada `services/` dan aplikasi yang stateless menyiapkan jalan bila diperlukan kelak.

### 3.2 Arsitektur berlapis (contoh sederhana, mengikuti template)

```text
Frontend
  Browser (HP / Tablet / Laptop)  -  React Server Components + Client Components
        |
Backend API
  Next.js (Server Actions untuk mutasi, Route Handler REST /api/v1 untuk baca, Better Auth)  -  Lapisan services per domain (auth, inventory, booking, loan, ...)
        |
Database dan Layanan Pendukung
  PostgreSQL  -  Redis  -  SeaweedFS  -  Gmail SMTP  -  Sentry
```

Diagram di atas menyederhanakan arsitektur tiga lapis; rincian kontainer ada pada Bagian 3.3.

### 3.3 Diagram kontainer

```mermaid
flowchart TB
  subgraph Client["Browser"]
    UI["UI: RSC + Client Components<br/>shadcn/ui, TanStack Query, IndexedDB, Zustand, RHF"]
  end

  subgraph Edge["Reverse proxy"]
    CADDY["Caddy (TLS, gzip, header)"]
  end

  subgraph App["Kontainer app (Next.js standalone)"]
    PROXY["proxy.ts<br/>cek cepat sesi, nonce CSP"]
    PAGES["App Router<br/>halaman + Cache Components"]
    ACT["Server Actions<br/>src/actions (mutasi)"]
    API["REST GET /api/v1<br/>(baca klien: ETag, 304, cache Redis)"]
    AUTH["Better Auth /api/auth<br/>plugin admin, twoFactor, magicLink<br/>hook kebijakan dan audit"]
    PUB["Route Handlers khusus<br/>/api/v1/public, files, exports, health"]
    SVC["Lapisan services per domain<br/>src/services"]
  end

  subgraph Worker["Kontainer worker (Node)"]
    JOBS["Job handlers<br/>email, metrik, pengingat, cleanup"]
  end

  subgraph Data["Layanan data"]
    PG[("PostgreSQL")]
    RD[("Redis inti")]
    RC[("Redis cache")]
    MN[("SeaweedFS (S3)")]
  end

  EXT1["Gmail SMTP"]
  EXT2["Sentry"]

  UI --> CADDY --> PROXY --> PAGES
  PROXY --> ACT
  PROXY --> API
  PROXY --> AUTH
  PROXY --> PUB
  PAGES --> SVC
  ACT --> SVC
  API --> SVC
  API --> RC
  PUB --> SVC
  AUTH --> PG
  AUTH --> RD
  SVC --> PG
  SVC --> RD
  SVC --> MN
  SVC -->|"enqueue"| RD
  RD -->|"consume"| JOBS
  JOBS --> PG
  JOBS --> EXT1
  JOBS --> MN
  App --> EXT2
  Worker --> EXT2
  UI -.->|"upload/unduh langsung via presigned URL"| MN
```

### 3.4 Pembagian peran komponen Next.js

| Komponen | Dipakai untuk | Aturan |
| --- | --- | --- |
| Server Components | Halaman, daftar, detail, dashboard; **membaca data langsung dari `services/<domain>/*-queries`** | Default; tidak membawa JS ke klien; otorisasi lewat guard bersama |
| Client Components | Form, tabel interaktif, kalender, dialog, grafik | Ditandai `'use client'`; baca data lewat hook `use-*` (`apiGet` ke REST `/api/v1` + TanStack Query, ETag/304); mutasi lewat Server Action |
| Server Actions (`src/actions`) | **Semua mutasi dari UI**: buat, ubah, hapus, setujui, serah terima, dan sebagainya | Wajib lewat `runAction`: guard → validasi Zod → service → invalidasi cache → `ActionResult` (Bagian 10.3). Bukan untuk membaca data |
| Route Handler REST `GET /api/v1/*` | **Semua pembacaan interaktif** dari Client Component: tabel dengan filter dan pagination, pencarian, polling, kalender | Wajib lewat `defineRoute` (guard → validasi → ETag/304 → cache Redis → handler); hanya `GET`; kontrak di `09_openapi.json` |
| Route Handlers khusus | Better Auth, form publik, penerima job, health check, rute berkas, ekspor, SSE opsional | Hanya untuk kebutuhan yang butuh HTTP khusus (multipart, stream, redirect, webhook, tanpa sesi) |
| `proxy.ts` | Redirect cepat tanpa sesi, nonce CSP, header | **Bukan** satu-satunya kontrol akses |

Alasan pembagian: Server Action adalah mekanisme mutasi bawaan Next.js (fungsi biasa yang dipanggil dari form, mendukung progressive enhancement, tanpa klien RPC tambahan), sedangkan pembacaan interaktif di klien memerlukan cache, refetch, dan pagination yang ditangani TanStack Query di atas **REST `GET` ber-ETag**: hanya `GET` yang dapat memanfaatkan `ETag`/`304`, `Cache-Control`, dan `Vary` milik HTTP, dan hanya REST yang dapat didokumentasikan penuh dengan OpenAPI (ADR-25). Keseragaman guard, audit, dan error dijaga oleh **satu implementasi guard** dan **satu lapisan `services/`** yang dipakai kedua jalur (ADR-18).

### 3.5 Strategi rendering per halaman

| Halaman | Strategi |
| --- | --- |
| Login, lupa password, form laporan publik | Statis/dinamis ringan; form di Client Component |
| Dashboard | RSC dinamis; ringkasan per lab dibungkus `use cache` + `cacheTag` (Bagian 14; `06_CACHING_PERFORMANCE.md` Bagian 7); grafik dimuat lazy di klien |
| Daftar (inventaris, peminjaman, log, user) | RSC memuat halaman awal (diteruskan sebagai `initialData`); interaksi filter/pagination lewat TanStack Query di atas REST `GET` + state URL (nuqs) |
| Kalender | Client Component (dimuat lazy), data per rentang tanggal |
| Detail dan form | RSC + Client form (kirim lewat Server Action) |

### 3.6 Aturan dependensi

Arah impor satu arah, dari lapisan atas ke bawah:

```mermaid
flowchart LR
  APP["app/<br/>routing, halaman"] --> COMP["components/<br/>ui, common, forms, domain"]
  APP --> ACT["actions/<br/>Server Actions"]
  APP --> SVC["services/<br/>bisnis + data"]
  COMP --> HOOKS["hooks/"]
  COMP --> ACT
  HOOKS --> LIB["lib/<br/>integrasi pihak ketiga, util"]
  ACT --> SVC
  SVC --> LIB
  LIB --> BASE["types/ dan config/"]
```

- `app/` hanya komposisi routing dan halaman; tidak berisi logika bisnis.
- `components/` dan `hooks/` berjalan di klien (atau komponen server) dan **tidak boleh** mengimpor `services/`, `lib/db`, atau konfigurasi Better Auth sisi server; mereka memanggil `actions/` (mutasi) atau REST `/api/v1` lewat `lib/api/client.ts` (`apiGet`) di dalam hook (baca).
- `actions/` adalah pintu mutasi: memanggil `services/`, tidak mengakses Prisma langsung.
- `services/<domain>` berisi aturan bisnis dan akses data. Domain lain hanya diakses lewat `services/<domain>/index.ts` (public API domain), bukan file internalnya.
- `lib/` berisi inisialisasi pihak ketiga dan util lintas layer. **Satu pengecualian terdokumentasi:** `lib/api/define-route.ts` dan `lib/cache/*` boleh memanggil `services/*-queries` dan primitif Redis karena keduanya adaptor tipis (REST `GET` dan invalidasi cache).
- `types/` dan `config/` tidak mengimpor layer lain (kecuali tipe).
- `worker/` memanggil `services/` dan `lib/`, tidak pernah `app/` atau `components/`.
- Tidak ada impor sirkular; ditegakkan oleh lint (Bagian 5.4).

### 3.7 Alternatif yang dipertimbangkan

| Alternatif | Alasan tidak dipilih |
| --- | --- |
| Microservices | Kompleksitas operasional tidak sebanding skala; tim kecil |
| Backend terpisah (NestJS/Express) + frontend Next.js | Dua deployable, duplikasi tipe; satu aplikasi Next.js dengan lapisan `services/` lebih sederhana |
| tRPC untuk baca klien (rancangan v1.2 sampai v1.5) | Diganti REST `GET /api/v1` pada v1.6: `ETag`/`If-None-Match`/`304`, `Cache-Control`, dan `Vary` adalah mekanisme HTTP `GET`; tRPC membungkus input di URL dan amplop sendiri sehingga `304` tidak wajar dan dokumentasi OpenAPI sulit (ADR-25). Dikonfirmasi pemilik produk 31 Okt 2026 |
| tRPC untuk semua operasi, termasuk mutasi (rancangan v1.1) | Berfungsi baik, tetapi mutasi lebih natural lewat Server Actions bawaan Next.js; keseragaman guard/audit tetap dijaga `runAction` + `services/` (ADR-18) |
| Struktur per-modul penuh `src/modules/<fitur>/{components,hooks,server}` (rancangan v1.1) | Diganti struktur berlapis yang lazim dipakai komunitas Next.js agar mudah dipahami dan dirawat; batas domain tetap dijaga lewat subfolder dan lint (ADR-19) |
| BaaS (Supabase/Firebase) | Kontrol penuh dan data on-premise diinginkan; kebutuhan RBAC+lab scope khusus |

---

## 4. Technology Stack

### 4.1 Prinsip

- Versi: **"latest stable" saat setup**, dikunci lewat lockfile (`pnpm-lock.yaml`); tidak ada nomor versi yang diasumsikan di dokumen ini.
- Integrasi bertahap: tidak semua teknologi wajib dipakai sekaligus; status per teknologi diberikan di bawah.
- Status: **Wajib** (fase 0–1), **Fase 2** (setelah MVP), **Opsional**, **Ditunda**, **Ditolak**.

### 4.2 Teknologi yang diminta

| No. | Teknologi | Peran | Status | Catatan integrasi |
| --- | --- | --- | --- | --- |
| 1 | Next.js (seri 16.x) | Framework, App Router, Turbopack, Cache Components | Wajib | `proxy.ts` menggantikan `middleware.ts`; verifikasi API terbaru [VERIFIKASI] |
| 2 | shadcn/ui | Komponen UI | Wajib | Di-copy ke `src/components/ui`; dibungkus di `components/common` dan `components/forms`; tema via token CSS |
| 3 | Better Auth | **Fondasi** autentikasi, sesi, 2FA, role (RBAC), manajemen user, magic link, rate limit auth | Wajib | Adapter Prisma; plugin `admin`, `twoFactor`, `magicLink`, `haveIBeenPwned`, `captcha` (opsional), `nextCookies`; hash Argon2id lewat `password.hash/verify` [VERIFIKASI] |
| 4 | lucide-react | Ikon | Wajib | |
| 5 | Sentry | Error tracking dan performa | Wajib (fase 1) | `@sentry/nextjs`; scrubbing data sensitif |
| 6 | Prisma + PostgreSQL (Docker) | ORM dan database | Wajib | Konfigurasi sesuai versi (config file, driver adapter) [VERIFIKASI] |
| 7 | Redis (Docker) | Cache, rate limit, secondary storage Better Auth, cache lab scope, antrean | Wajib | **Dua instance (v1.6, ADR-26)**: `redis` (inti: `noeviction`, AOF; BullMQ, sesi, rate limit, idempotensi, kunci, versi tag `cv:*`) dan `redis-cache` (`allkeys-lru`, 128 MB; isi respons `rc:*`). Klien `ioredis`; detail di `06_CACHING_PERFORMANCE.md` Bagian 6 |
| 8 | Tailwind CSS v4 | Styling | Wajib | Konfigurasi berbasis CSS |
| 9 | TypeScript ^5 | Bahasa | Wajib | `strict: true`, `noUncheckedIndexedAccess` |
| 10 | SeaweedFS (Docker) | Object storage lewat gateway S3 (menggantikan MinIO, ADR-20) | Wajib (fase 3) | Akses lewat abstraksi `StorageProvider` (klien S3); kuota total `STORAGE_QUOTA_MB` diperiksa aplikasi dan di-backup bucket quota SeaweedFS; lihat risiko di PRD R10 dan R14 |
| 11 | Zod | Validasi skema (input, env) | Wajib | Skema dibagi client-server |
| 12 | Zustand | State UI lokal | Wajib | Hanya UI state (sidebar, filter sementara, wizard) |
| 13 | Axios | HTTP client | **Ditolak** | `fetch` bawaan cukup; `apiGet()` (`lib/api/client.ts`) membungkus `fetch` untuk ETag, timeout, dan pembatalan |
| 14 | Framer Motion | Animasi | Opsional | Transisi halus; hormati `prefers-reduced-motion` |
| 15 | TanStack Query | Server state di klien | Wajib | `queryFn` memanggil `apiGet()` (REST `GET /api/v1`); `staleTime` mengikuti kelas cache; setelah Server Action sukses, query terkait di-`invalidate` lewat registri tag → query key (`06_CACHING_PERFORMANCE.md` Bagian 8) |
| 16 | React Hook Form | Form | Wajib | `@hookform/resolvers` + Zod |
| 17 | QStash / Inngest (antrean) | Job latar | **Ditunda** (adapter opsional) | Default BullMQ; lihat ADR-06 |
| 18 | Argon2 | Hash password | Wajib | Argon2id lewat `emailAndPassword.password.hash/verify` Better Auth (titik ekstensi resmi); `@node-rs/argon2` (prebuilt) atau `argon2` [VERIFIKASI] |
| 19 | Cache Components | Cache tingkat komponen | Wajib (fase 1) | `'use cache'`, `cacheLife` (profil `simlab-ref`/`list`/`agg`), `cacheTag`; `cacheHandlers` kustom di atas Redis agar worker dan banyak instance konsisten [VERIFIKASI] |
| 20 | Turbopack | Bundler | Wajib | Bawaan Next.js 16 |
| 21 | ESLint | Lint | Wajib | Config Next.js + aturan batas layer dan domain |
| 22 | Prettier | Format | Wajib | `prettier-plugin-tailwindcss` |
| 23 | tRPC | API bertipe | **Ditunda (v1.6, ADR-25)** | Tidak dipakai pada jalur baca: baca klien lewat REST `GET /api/v1` agar ETag/304 dan OpenAPI berlaku; mutasi UI tetap Server Action. Dapat dipertimbangkan lagi bila ada kebutuhan RPC internal yang tidak membutuhkan cache HTTP |
| 24 | Nodemailer | Pengirim email | Wajib | Transport Gmail SMTP (App Password) |
| 25 | React Email | Template email | **Ditolak** | Engine template = Handlebars (permintaan pemilik produk) |
| 26 | cacheTag | Invalidasi cache | Wajib | Kamus tag tunggal `config/cache-tags.ts`; invalidasi hanya lewat `invalidateTags()` (Lampiran D; `06_CACHING_PERFORMANCE.md` Bagian 7) |
| 27 | day.js | Tanggal/waktu | Wajib | Plugin utc, timezone, relativeTime; locale `id` |
| 28 | usehooks-ts | Hooks utilitas | Opsional | Mis. `useDebounceValue`, `useLocalStorage` |
| 29 | sonner | Toast | Wajib | Via shadcn |
| 30 | UploadThing | Upload | **Ditolak** | Tumpang tindih dengan SeaweedFS; hindari dua sistem storage |
| 31 | UUID | ID acak | Wajib | UUID v7 untuk `advanced.database.generateId` Better Auth; tabel domain memakai `@default(uuid(7))` Prisma |
| 32 | rate-limiter-flexible | Rate limiting **non-auth** | Wajib | Form publik, upload, ekspor, API umum, batas kirim ulang undangan; store Redis (`RateLimiterRedis`) dengan `insuranceLimiter`. Jalur auth memakai `rateLimit` bawaan Better Auth |
| 33 | isomorphic-dompurify | Sanitasi teks bebas | Wajib | Untuk deskripsi/catatan yang dirender sebagai HTML; default tetap escape |
| 34 | helmet | Header keamanan | **Ditolak (diganti)** | Middleware Express; padanan: `headers()` di `next.config.ts` dan `proxy.ts` |
| 35 | cors | Kebijakan origin | **Ditolak (diganti)** | Same-origin default; CORS manual pada Route Handler bila perlu |
| 36 | crypto-js | Enkripsi | **Ditolak (diganti)** | Secret 2FA dienkripsi plugin Better Auth; `node:crypto` hanya untuk HMAC (hash IP, token status laporan) |

### 4.3 Rekomendasi tambahan

| Teknologi | Peran | Status |
| --- | --- | --- |
| BullMQ | Antrean dan job terjadwal berbasis Redis | Wajib (fase 2) |
| pino | Logging terstruktur | Wajib |
| @t3-oss/env-nextjs | Validasi environment variable | Wajib |
| @tanstack/react-table | Tabel data | Wajib |
| nuqs | State filter/pagination di URL | Wajib |
| idb-keyval | Cache IndexedDB klien untuk kelas data allowlist (REF, LISTP), dibersihkan saat logout | Wajib (fase 1) [VERIFIKASI] |
| ioredis | Klien Redis (inti dan cache), pipeline `MGET`, pub/sub invalidasi | Wajib (fase 1) |
| p-limit | Pembatas konkurensi di dalam proses (mis. Argon2, sharp, I/O massal) | Wajib (fase 2) |
| eslint-plugin-n, eslint-plugin-security | Larang API sinkron dan regex rawan ReDoS di jalur web (`08_CONCURRENCY.md` Bagian 8) | Wajib |
| @redocly/cli | Lint `09_openapi.json` di CI | Wajib (CI) [VERIFIKASI] |
| Handlebars | Engine template email | Wajib |
| systeminformation | Pembacaan resource server | Wajib (fase 3) |
| rrule | Jadwal berulang (iCal RRULE) | Wajib (fase 2) |
| FullCalendar atau react-big-calendar | Kalender | Wajib (fase 2) [OPEN: pilih satu] |
| recharts (via shadcn chart) | Grafik | Wajib |
| qrcode / react-qr-code | QR aset dan lab | Fase 2 |
| sharp | Kompres/resize gambar, buang EXIF | Wajib (fase 3) |
| Cloudflare Turnstile (atau hCaptcha) | Captcha form publik | Wajib (fase 3) |
| file-type | Validasi magic bytes upload | Wajib (fase 3) |
| `@aws-sdk/s3-presigned-post` | Presigned POST policy (batas ukuran dan tipe diterapkan storage) | Wajib (fase 3) [VERIFIKASI dukungan dan penegakan `content-length-range` di SeaweedFS] |
| `@better-auth/redis-storage` | Redis sebagai secondary storage Better Auth | Wajib (fase 1) [VERIFIKASI nama paket] |
| xlsx/exceljs, papaparse | Impor/ekspor Excel/CSV | Fase 2 |
| Vitest, Testing Library, Playwright, Testcontainers | Pengujian | Wajib |
| eslint-plugin-boundaries | Menegakkan batas layer dan domain | Wajib |
| server-only, client-only | Menandai file yang hanya boleh dibundel di server atau klien | Wajib |
| next-safe-action | Alternatif pembungkus Server Action bertipe jika tidak ingin memelihara `runAction` sendiri | Opsional [OPEN] |
| Husky, lint-staged, commitlint | Quality gate commit | Opsional |
| pnpm | Package manager | Wajib |
| Docker Compose, Caddy | Orkestrasi dan reverse proxy TLS | Wajib |
| GitHub Actions | CI/CD | Wajib |
| Uptime Kuma | Monitoring uptime eksternal | Opsional |

### 4.4 Konfigurasi inti

| Area | Ketentuan |
| --- | --- |
| `tsconfig` | `strict`, `noUncheckedIndexedAccess`, path alias `@/*` ke `src/*` |
| ESLint | `eslint-config-next`, aturan `no-restricted-imports`/boundaries (arah impor antar layer, Bagian 5.4), larang impor `services/` dan `lib/db` dari Client Component |
| Prettier | Format otomatis + plugin Tailwind |
| `next.config.ts` | `output: 'standalone'`, `headers()` (keamanan), `images` (domain storage), `serverActions.allowedOrigins` dan `bodySizeLimit`, `cacheComponents`, profil `cacheLife` (`simlab-ref`, `simlab-list`, `simlab-agg`), dan `cacheHandlers` kustom (Redis) sesuai versi [VERIFIKASI] |
| Environment | Divalidasi Zod saat start/build; build gagal bila variabel wajib hilang |
| Konstanta kinerja | `config/timeouts.ts` (12 kelas timeout), `config/cache.ts` (12 kelas cache), `config/cache-tags.ts` (kamus tag), `config/concurrency.ts` (batas konkurensi): satu sumber untuk kode, OpenAPI, dan tes |
| Dependensi | Dependabot/Renovate mingguan; `pnpm audit` di CI |

---

## 5. Component / Module Design

Struktur kode mengikuti **praktik umum Next.js (App Router) yang berlapis**: setiap layer punya satu tanggung jawab (`app`, `components`, `actions`, `services`, `hooks`, `lib`, `config`, `types`, `styles`). Di layer yang berisi banyak fitur, file dikelompokkan **per domain** (`labs`, `inventory`, `lab-booking`, dan seterusnya). Pemula mudah menemukan file ("mutasi? `actions/`; aturan bisnis? `services/`"), sedangkan fitur baru cukup menambah satu file atau subfolder di tiap layer (ADR-19).

### 5.1 Struktur folder

```text
simlab-tkj/
├─ public/
│  ├─ images/                     # logo sekolah, ilustrasi, placeholder gambar
│  └─ icons/                      # ikon statis (varian favicon, ikon PWA bila ada)
├─ prisma/
│  ├─ schema.prisma
│  ├─ migrations/                 # termasuk migrasi SQL kustom (constraint, trigger)
│  └─ seed.ts                     # labs, kategori, settings, Creator Web (lewat auth.api)
├─ docker/
│  ├─ compose.yml  compose.prod.yml
│  ├─ caddy/Caddyfile
│  ├─ seaweedfs/                  # entrypoint.sh (render s3.json dari env), init.sh (bucket, CORS, bucket quota)
│  └─ backup/                     # skrip pg_dump + rotasi
├─ docs/                          # prd/  erd/  sdd/  adr/  runbook.md
├─ scripts/
│  └─ break-glass/                # reset-creator-2fa.ts: prosedur darurat Creator Web, hanya dari shell server (Bagian 10.9)
├─ tests/
│  ├─ unit/  integration/  e2e/  helpers/
├─ src/
│  ├─ app/                        # ROUTING SAJA: page, layout, route handler (tanpa logika bisnis)
│  │  ├─ (public)/laporan/[labCode]/page.tsx      # form laporan murid
│  │  ├─ (public)/laporan/status/page.tsx         # cek status tiket
│  │  ├─ (auth)/                  # login/  two-factor/  forgot-password/  reset-password/  onboarding/
│  │  ├─ (dashboard)/
│  │  │  ├─ layout.tsx            # guard sesi penuh + sidebar dinamis
│  │  │  ├─ dashboard/  inventaris/  peminjaman-lab/  jadwal/  peminjaman-alat/
│  │  │  ├─ dokumen/  laporan/  ruangan/  aktivitas/  pengguna/  pengaturan/
│  │  │  └─ setup-2fa/            # setup paksa 2FA bagi Creator Web
│  │  ├─ api/
│  │  │  ├─ auth/[...all]/route.ts            # Better Auth (/api/auth/*)
│  │  │  └─ v1/                               # REST; kontrak: 09_openapi.json
│  │  │     ├─ labs/ assets/ asset-categories/ bookings/ loans/ schedules/ documents/ reports/
│  │  │     │  users/ audit-logs/ dashboard/ monitoring/ settings/ storage/ me/   # <sumber>/route.ts: GET lewat defineRoute
│  │  │     ├─ files/[object_id]/route.ts        # berkas stabil: ETag, 304, Range, otorisasi per berkas
│  │  │     ├─ exports/[kind]/route.ts  exports/jobs/[job_id]/route.ts   # ekspor stream / status job ekspor besar
│  │  │     ├─ public/reports/route.ts  public/reports/status/route.ts  # form publik (captcha + rate limit)
│  │  │     ├─ jobs/[name]/route.ts             # penerima job (jika antrean HTTP)
│  │  │     ├─ events/route.ts                  # SSE sinkronisasi cache (opsional, SSE_ENABLED)
│  │  │     └─ health/route.ts  health/details/route.ts
│  │  ├─ error.tsx  global-error.tsx  not-found.tsx
│  │  ├─ favicon.ico
│  │  ├─ layout.tsx               # root layout: font, ThemeProvider, Toaster, provider query
│  │  └─ page.tsx                 # mengalihkan ke /dashboard
│  ├─ components/
│  │  ├─ ui/                      # shadcn/ui (hasil generator)
│  │  ├─ common/                  # dipakai lintas fitur: app-shell, sidebar, topbar, page-header,
│  │  │                           #   data-table, confirm-dialog, file-uploader, empty-state, status-badge
│  │  ├─ forms/                   # elemen form bersama (RHF + shadcn): form-field, text-field,
│  │  │                           #   select-field, date-time-field, lab-select, submit-button
│  │  └─ <domain>/                # komponen khusus fitur: auth/ users/ labs/ inventory/ lab-booking/
│  │                              #   schedule/ equipment-loan/ documents/ damage-reports/ public-report/
│  │                              #   audit/ dashboard/ settings/ profile/
│  ├─ actions/                    # Server Actions: SEMUA mutasi dari UI ('use server')
│  │  ├─ _shared/                 # run-action.ts, action-result.ts (helper, bukan 'use server')
│  │  ├─ user-actions.ts          # inviteUser, resendInvite, assignLabs, reset2fa, deleteUser, restoreUser
│  │  ├─ lab-actions.ts  asset-actions.ts  category-actions.ts
│  │  ├─ booking-actions.ts       # create (juga atas nama), update, approve, reject, cancel, complete
│  │  ├─ schedule-actions.ts  loan-actions.ts
│  │  ├─ document-actions.ts  storage-actions.ts  report-actions.ts
│  │  └─ settings-actions.ts  profile-actions.ts
│  ├─ config/
│  │  ├─ site-config.ts           # nama aplikasi, metadata, tautan
│  │  ├─ navigation.ts            # menu + permission yang dibutuhkan
│  │  ├─ permissions.ts           # access control Better Auth (statements + role)
│  │  ├─ security.ts              # TWO_FACTOR_REQUIRED_ROLES = ['creator_web'], daftar path admin yang diblokir
│  │  ├─ cache-tags.ts            # kamus tag tunggal (frontend dan backend memakai nama yang sama)
│  │  ├─ cache.ts                 # 12 kelas cache: TTL server, staleTime klien, strategi refetch, allowlist IndexedDB
│  │  ├─ timeouts.ts              # 12 kelas timeout (klien/deadline) dan JOB_TIMEOUTS
│  │  └─ concurrency.ts           # batas konkurensi: semaphore Argon2, sharp, antrean worker
│  ├─ hooks/                      # hook klien umum: use-debounce.ts, use-mobile.ts, ...
│  │  └─ queries/                 # keys.ts (query key factory), use-labs.ts, use-assets.ts, ... (pembungkus apiGet + TanStack Query)
│  ├─ lib/                        # inisialisasi pustaka pihak ketiga dan util lintas layer
│  │  ├─ db.ts                    # Prisma client tunggal (+ extension soft delete)
│  │  ├─ redis.ts                 # klien Redis, key builder, lock
│  │  ├─ utils.ts  dayjs.ts  errors.ts  logger.ts  env.ts
│  │  ├─ auth/                    # auth.ts (Better Auth server), auth-client.ts, policy.ts (hierarki akun),
│  │  │                           #   hooks.ts (kebijakan + audit), password.ts (Argon2id)
│  │  ├─ api/                     # define-route.ts (guard, validasi, ETag/304, cache, deadline), etag.ts, client.ts (apiGet),
│  │  │                           #   query-registry.ts (tag → query key), amplop dan pemeta error (nama berkas indikatif)
│  │  ├─ cache/                   # invalidate.ts (invalidateTags), next-cache-handler.mjs (cacheHandlers di Redis),
│  │  │                           #   redis-cache.ts (rc:*), versi tag (cv:*), idb-store.ts (klien)
│  │  ├─ observability/           # event-loop.ts (monitorEventLoopDelay), penghitung query per permintaan
│  │  ├─ mail/                    # mail-provider.ts (Nodemailer), render.ts, views/{layouts,partials,templates}/*.hbs
│  │  ├─ queue/                   # queue-provider.ts (BullMQ; adapter QStash opsional), registry job
│  │  ├─ storage/                 # storage-provider.ts (klien S3 untuk SeaweedFS), presign.ts, file-validation.ts, quota.ts
│  │  ├─ security/                # rate-limit.ts, hmac.ts, turnstile.ts, sanitize.ts, csp.ts
│  │  ├─ audit/                   # record.ts (audit.record(tx, ...)), redact.ts
│  │  ├─ export/                  # csv.ts, xlsx.ts (penulis stream untuk Route Handler ekspor)
│  │  ├─ access/                  # with-lab-scope.ts
│  │  └─ validations/             # skema Zod bersama klien + server: lab-schema.ts, asset-schema.ts, ...
│  ├─ services/                   # aturan bisnis + akses data; dipakai Server Component, Server Action, Route Handler REST, worker
│  │  ├─ access/                  # get-actor.ts, guards.ts, page-guard.ts, lab-scope-cache.ts (guard tunggal)
│  │  └─ <domain>/                # auth/ users/ labs/ inventory/ lab-booking/ schedule/ equipment-loan/ documents/
│  │     │                        #   storage/ damage-reports/ public-report/ audit/ dashboard/ monitoring/
│  │     │                        #   settings/ profile/
│  │     ├─ <domain>-service.ts       # perintah: aturan bisnis, transaksi, audit, enqueue
│  │     ├─ <domain>-queries.ts       # pembacaan (+ fungsi 'use cache' bila perlu)
│  │     ├─ <domain>-repository.ts    # query Prisma murni (menerima LabScope)
│  │     └─ index.ts                  # PUBLIC API domain
│  ├─ styles/
│  │  └─ globals.css              # Tailwind v4 (@import, @theme), token warna terang/gelap
│  ├─ types/                      # tipe global: access.ts (ActorContext, LabScope), action.ts (ActionResult),
│  │                              #   dto/*.ts, env.d.ts
│  ├─ worker/
│  │  ├─ index.ts                 # entry worker: mendaftarkan job dan jadwal
│  │  ├─ jobs/                    # send-email.ts, collect-server-metrics.ts, loan-reminders.ts, storage-usage-check.ts, ...
│  │  └─ processors/              # pemroses sandboxed (worker_threads) untuk pekerjaan CPU berat: export-large, ... (dibuild ke dist/worker/processors/*.js)
│  ├─ instrumentation.ts  instrumentation-client.ts   # Sentry
│  └─ proxy.ts                    # pengganti middleware.ts (Next.js 16)
├─ .env.local                     # rahasia lokal (tidak di-commit)
├─ .env.example                   # daftar variabel tanpa nilai rahasia
├─ .github/workflows/ci.yml
├─ Dockerfile  Dockerfile.worker
└─ components.json  next.config.ts  prisma.config.ts  eslint.config.mjs  prettier.config.mjs  tsconfig.json  package.json
```

#### Perbedaan dengan struktur contoh

Struktur di atas mengikuti kerangka contoh (`public`, `src/app`, `components`, `actions`, `config`, `hooks`, `lib`, `services`, `styles`, `types`). Perbedaan dibuat hanya bila kebutuhan proyek menuntutnya:

| Pada contoh | Pada proyek ini | Alasan |
| --- | --- | --- |
| `public/{images,icons}` | Sama | — |
| `src/app/(auth)`, `(dashboard)`, `api/`, `favicon.ico`, `layout.tsx`, `page.tsx` | Sama, ditambah `(public)` | Form laporan murid dan cek status tiket tanpa login |
| `components/{ui,common,forms}` | Sama, ditambah subfolder per domain | Dengan 12 fitur, komponen khusus fitur tidak dicampur ke `common` |
| `actions/` | Sama; satu file per entitas dan helper `_shared/` | Menjaga file tetap pendek; `runAction` dipakai bersama |
| `config/site-config.ts` | Sama, ditambah `navigation.ts`, `permissions.ts`, dan `security.ts` | Menu berbasis permission dan access control Better Auth |
| `hooks/` | Sama; pembungkus query di `hooks/queries/` | Hook klien, termasuk pembungkus `apiGet` + TanStack Query |
| `lib/` (`db.ts`, `utils.ts`, inisialisasi pihak ketiga) | Sama; integrasi dikelompokkan dalam subfolder (`auth`, `api`, `cache`, `observability`, `mail`, `queue`, `storage`, `security`, `audit`, `export`) | Satu tempat untuk semua pustaka pihak ketiga |
| `services/` | Sama, dikelompokkan per domain dan dipecah `service`/`queries`/`repository` | Memisahkan perintah, pembacaan, dan akses data |
| `styles/globals.css` | Sama | Tailwind v4 dikonfigurasi di CSS ini |
| `types/` | Sama | — |
| `.env.local` | Sama, ditambah `.env.example` | Contoh variabel tanpa rahasia untuk repositori |
| `next.config.js` | `next.config.ts` | Konfigurasi bertipe |
| `tailwind.config.js` | **Tidak ada** | Tailwind v4 memakai konfigurasi berbasis CSS (`@theme` di `globals.css`); shadcn memakai `components.json` |
| `package.json`, `tsconfig.json` | Sama | — |
| (tidak ada) | Tambahan: `src/proxy.ts`, `src/worker/`, `prisma/`, `docker/`, `tests/`, `docs/`, `src/instrumentation*.ts` | Kebutuhan proyek: guard rute, job latar, database, deployment, pengujian, Sentry |

### 5.2 Daftar domain dan tanggung jawab

Mengikuti format "C. Module design" pada template. "Domain" adalah satu area fitur yang muncul sebagai subfolder di `components/`, `services/`, dan (bila ada mutasi) satu file di `actions/`.

| Domain | Tanggung jawab |
| --- | --- |
| `auth` | **Konfigurasi dan titik ekstensi Better Auth** (di `lib/auth/`): plugin, access control, hook kebijakan hierarki dan audit, Argon2id; guard kebijakan 2FA (di `services/access`); UI login/2FA/lupa-reset password yang memanggil `authClient` |
| `users` | **Hanya Creator Web.** Orkestrasi "Undang user" (`admin.createUser` + magic link), daftar user (baca; tab Dihapus), assign lab (lab scope), reset 2FA, **soft delete** (`deleteUser`) dan **pemulihan** (`restoreUser` + magic link pemulihan). Ubah role dan nonaktifkan/aktifkan memakai `authClient.admin.*` langsung; `admin.removeUser` diblokir (ADR-21) |
| `labs` | **Hanya Creator Web (v1.4):** CRUD ruangan, arsip/hapus aman, pemeriksaan dependensi, penanggung jawab; peran lain hanya membaca daftar lab sesuai cakupan |
| `inventory` | CRUD aset, kategori, riwayat, QR, impor/ekspor, pindah lab, stok |
| `lab-booking` | Pencatatan peminjaman atas nama guru/murid oleh pengelola (guru dan murid tidak memiliki akun), approval tercatat, ubah, tandai selesai, pembatalan, kedaluwarsa otomatis, arsip otomatis, notifikasi |
| `schedule` | Jadwal tunggal/berulang, kalender, deteksi bentrok, pembuat sesi dari RRULE |
| `equipment-loan` | Pencatatan peminjaman atas nama guru/murid oleh pengelola, approval tercatat, ubah, serah terima, pengembalian (= selesai), arsip otomatis, pengingat, stok atomik |
| `documents` | Folder, dokumen, visibilitas, trash, pencarian |
| `storage` | Alur upload presigned (`initUpload`, `confirmUpload`), validasi, HEAD, hapus, **kuota total (`STORAGE_QUOTA_MB`)**; abstraksi SeaweedFS (S3) di `lib/storage` |
| `damage-reports` | Daftar laporan, verifikasi, penugasan, timeline, pembaruan kondisi aset |
| `public-report` | Form publik, captcha, rate limit, tiket, cek status (Route Handler) |
| `audit` | Pembacaan (sendiri vs semua), filter, ekspor; penulisan dan redaksi di `lib/audit` |
| `dashboard` | Agregasi ringkasan inventaris/operasional per lab (cache) |
| `monitoring` | Collector metrik (dijalankan worker), health probe layanan, ambang peringatan |
| `settings` | Pengaturan sistem (`app_settings`) dan preferensi pengguna |
| `profile` | Antarmuka di atas API Better Auth: profil (`updateUser`), ganti password (`changePassword`), 2FA/backup code (`twoFactor.*`), sesi aktif (`listSessions`, `revokeSession`); atur password pertama (`setPassword`, server-only, lewat Server Action) |
| Mail dan antrean (infrastruktur) | `lib/mail` (Nodemailer + Handlebars), `lib/queue` (BullMQ), job `send-email` di `worker/jobs`, `email_logs` |

Letak file tiap domain pada tiap layer:

| Domain | `components/` | `actions/` | `services/` | Rute baca REST (`app/api/v1/`) |
| --- | --- | --- | --- | --- |
| auth | `auth/` | — (login, 2FA, reset lewat `authClient` agar rate limit Better Auth berlaku) | `auth/` | — |
| users | `users/` | `user-actions.ts` | `users/` | `users/` |
| labs | `labs/` | `lab-actions.ts` | `labs/` | `labs/` |
| inventory | `inventory/` | `asset-actions.ts`, `category-actions.ts` | `inventory/` | `assets/`, `asset-categories/` |
| lab-booking | `lab-booking/` | `booking-actions.ts` | `lab-booking/` | `bookings/` |
| schedule | `schedule/` | `schedule-actions.ts` | `schedule/` | `schedules/` |
| equipment-loan | `equipment-loan/` | `loan-actions.ts` | `equipment-loan/` | `loans/` |
| documents | `documents/` | `document-actions.ts` | `documents/` | `documents/`, `files/` |
| storage | (memakai `common/file-uploader`) | `storage-actions.ts` | `storage/` | `storage/usage/` |
| damage-reports | `damage-reports/` | `report-actions.ts` | `damage-reports/` | `reports/` |
| public-report | `public-report/` | — (Route Handler `/api/v1/public/reports`) | `public-report/` | — |
| audit | `audit/` | — (ekspor lewat `/api/v1/exports/audit`) | `audit/` | `audit-logs/`, `exports/audit` |
| dashboard | `dashboard/` | — | `dashboard/` | `dashboard/` |
| monitoring | `dashboard/` (widget) | — | `monitoring/` | `monitoring/` |
| settings | `settings/` | `settings-actions.ts` | `settings/` | `settings/` |
| profile | `profile/` | `profile-actions.ts` | `profile/` | `me/` |

### 5.3 Pola lapisan dan jalur data

**Memilih jalur**

| Kebutuhan | Pakai | Alasan |
| --- | --- | --- |
| Menampilkan data saat halaman dibuka | Server Component memanggil `services/<domain>/*-queries` | Tanpa JS tambahan di klien; dapat memakai `'use cache'` |
| Tabel dengan filter, pagination, pencarian, polling, kalender di klien | Hook `use-*` memanggil REST `GET /api/v1` lewat `apiGet` (TanStack Query) | Cache klien, ETag/304, refetch, status loading/error, timeout |
| Menyimpan, mengubah, menghapus, menyetujui dari UI | Server Action di `src/actions` | Satu fungsi bertipe, progressive enhancement, tanpa klien RPC tambahan |
| Login, 2FA, lupa password, ubah role, nonaktifkan/aktifkan user | `authClient` (Better Auth) | Rate limit dan hook bawaan Better Auth berlaku |
| Hapus (soft delete) dan pulihkan user | Server Action `deleteUser` / `restoreUser` | Better Auth tidak punya soft delete; `admin.removeUser` diblokir (ADR-21) |
| Form publik tanpa sesi, multipart, ekspor stream, berkas, health, penerima job, SSE | Route Handler khusus di `app/api/v1` | Butuh perilaku HTTP khusus |
| Pekerjaan latar (email, metrik, pengingat) | `worker/jobs/*` memanggil `services/` | Proses terpisah dari web |

**Alur mutasi dan baca**

```text
Mutasi:   Form (RHF + Zod)  ->  Server Action  ->  service  ->  repository (Prisma)  ->  DB
                                 runAction:         aturan bisnis,   query murni
                                 guard, Zod,        transaksi, audit,
                                 invalidateTags     enqueue job

Baca awal:       Server Component -> <domain>-queries -> repository
Baca interaktif: Client Component -> hooks/queries/use-* -> apiGet -> GET /api/v1 (defineRoute: guard, ETag/304, cache Redis)
                 -> <domain>-queries -> repository
```

| Lapisan | Boleh | Tidak boleh |
| --- | --- | --- |
| Server Action (`actions/`) | Memanggil `runAction` (guard, validasi Zod, rate limit), memanggil service, menentukan tag cache yang diinvalidasi | Query DB langsung, aturan bisnis |
| Handler REST (`app/api/v1/**/route.ts` dengan `defineRoute`) | Guard, validasi query string (Zod), ETag/304, cache Redis, deadline, memanggil `*-queries` | Query DB langsung, aturan bisnis, mutasi data domain (mutasi UI lewat Server Action) |
| `*-service.ts` | Aturan bisnis, transaksi (`prisma.$transaction`), audit, enqueue job, memanggil service domain lain lewat `index.ts` | Mengakses `headers()`/`cookies()` atau konteks HTTP (menerima `ActorContext`), mengimpor `actions/` |
| `*-queries.ts` | Pembacaan, pemetaan ke DTO, fungsi `'use cache'` untuk data bersama | Efek samping (email, job, audit tulis), membaca cookie di dalam fungsi cache |
| `*-repository.ts` | Query Prisma, penerapan `withLabScope` | Aturan bisnis, efek samping |

Kontrak konteks yang dioper ke service dan repository (dibentuk dari `auth.api.getSession` ditambah lab scope oleh `getActor`):

```ts
// src/types/access.ts (kontrak)
export type LabScope =
  | { kind: 'ALL' }                       // peran global
  | { kind: 'LABS'; labIds: string[] };   // peran lab-scoped

export interface ActorContext {
  userId: string;
  roleKey: 'creator_web' | 'kaprog' | 'kepala_lab_tik' | 'staf_lab';
  isSystemOwner: boolean;
  twoFactorEnabled: boolean;
  // permission tidak disalin ke konteks: diperiksa lewat access control Better Auth (Bagian 10.2)
  scope: LabScope;
  requestId: string;
  ip?: string;
  userAgent?: string;
}

// src/lib/access/with-lab-scope.ts (kontrak). Helper wajib dipakai repository untuk tabel ber-lab_id
export function withLabScope(scope: LabScope, field = 'labId') {
  return scope.kind === 'ALL' ? {} : { [field]: { in: scope.labIds } };   // labIds kosong => hasil kosong (tanpa assignment = tanpa data lab, bukan semua lab)
}
```

Pola Server Action dan `ActionResult` (kontrak; detail guard di Bagian 10.3):

```ts
// src/types/action.ts (kontrak). Amplop dibagi dengan REST: src/types/api.ts (07_API_STANDARD.md Bagian 3.4)
import type { ApiSuccess, ApiError } from '@/types/api';

export type ActionResult<T> =
  | (ApiSuccess<T> & { invalidated_tags: string[]; redirect_to?: string | null })   // invalidated_tags = tag yang sudah dinaikkan
  | ApiError;                                                                        // status 'error', code semantik, error_code, errors[]
// Transport Server Action selalu 200; klien membaca `status` dan `code` pada isi hasil.

```

```ts
// src/actions/lab-actions.ts (pola)
'use server';
import { runAction } from '@/actions/_shared/run-action';
import { createLabSchema } from '@/lib/validations/lab-schema';
import { tags } from '@/config/cache-tags';
import { labService } from '@/services/labs';

export async function createLab(input: unknown) {
  return runAction(
    { name: 'lab.create', schema: createLabSchema, permission: ['lab', 'create'], timeout: 'M_STD', invalidates: () => [tags.labList()] },
    input,
    ({ actor, data }) => labService.create(actor, data),   // transaksi + audit ada di service
  );
}
```

Pemakaian di komponen: formulir memanggil `await createLab(values)`; bila `status === 'error'` dan `errors` memuat `field`, tiap item dipetakan ke `setError` React Hook Form (`errors[].field`, `errors[].message`); bila `status === 'success'`, tampilkan toast dari `message`, `invalidateQueries` untuk query terkait (dari `invalidated_tags` lewat registri tag → query key), dan `router.refresh()` bila halaman dibangun dari Server Component. Skema Zod membaca kunci `snake_case` dari batas API dan menghasilkan objek `camelCase` untuk service (transformasi eksplisit per skema; tidak ada konverter kunci generik, `07_API_STANDARD.md` Bagian 3.9). Server Action dapat juga dipakai sebagai `mutationFn` TanStack Query bila memerlukan status mutasi atau pembaruan optimistik [VERIFIKASI].

### 5.4 Aturan impor dan penegakan

Matriks arah impor (baris mengimpor kolom; ✓ = boleh):

| Dari \ Ke | app | components | actions | hooks | services | lib | config | types |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `app/` | ✓ | ✓ | ✓ | ✓ | ✓ (baca di Server Component) | ✓ | ✓ | ✓ |
| `components/` | — | ✓ | ✓ (panggil mutasi) | ✓ | — | ✓ (util, validations, `auth-client`) | ✓ | ✓ |
| `hooks/` | — | — | ✓ (bungkus mutasi) | ✓ | — | ✓ (`lib/api/client`, util) | ✓ | ✓ |
| `actions/` | — | — | ✓ (`_shared`) | — | ✓ | ✓ | ✓ | ✓ |
| `services/` | — | — | — | — | ✓ (domain lain hanya lewat `index.ts`) | ✓ | ✓ | ✓ |
| `lib/` | — | — | — | — | hanya `lib/api/define-route.ts` dan `lib/cache/*` | ✓ | ✓ | ✓ |
| `worker/` | — | — | — | — | ✓ | ✓ | ✓ | ✓ |
| `config/`, `types/` | — | — | — | — | — | — | — | ✓ (tipe) |

| Aturan | Penegakan |
| --- | --- |
| Arah impor sesuai matriks di atas | `eslint-plugin-boundaries` / `no-restricted-imports` |
| Domain A tidak mengimpor `services/B/**` selain `services/B/index.ts` | Aturan boundaries per domain |
| Client Component dan hook tidak mengimpor `services/**`, `lib/db`, `lib/auth/auth.ts`, `lib/redis` | Aturan lint + paket `server-only` pada file server |
| File di `actions/` diawali `'use server'` dan hanya mengekspor fungsi `async`; helper berada di `actions/_shared` | Lint kustom/review; build Next.js menolak ekspor non-async |
| `app/`, `actions/`, dan handler REST tidak mengimpor `*-repository.ts` | Aturan boundaries |
| `updateTag`/`revalidateTag`/`INCR cv:*`/`invalidateQueries` untuk data domain hanya di `lib/cache/**` dan `lib/api/**` | `no-restricted-imports` (dokumen 06 Bagian 7.2, aturan 5) |
| `node:worker_threads`/`child_process` hanya di `src/worker/**`; pustaka XLSX hanya di `src/worker/**` dan `src/lib/export/**`; API sinkron (`*Sync`) dilarang di jalur web | `no-restricted-imports`, `eslint-plugin-n` (dokumen 08 Bagian 8) |
| Tidak ada Prisma di dalam `for`/`map`/`await` berulang | Aturan lint kustom `no-prisma-in-loop` + tes anggaran query (dokumen 06 Bagian 10) |
| Semua fungsi repository untuk tabel ber-lab berparameter `scope` | Tes otomatis (Bagian 15) |
| Tidak ada impor sirkular | `eslint-plugin-import` (`no-cycle`) |

### 5.5 Konvensi penamaan

- Folder dan file: `kebab-case`; komponen React: `PascalCase`; hook: `useXxx` di file `use-xxx.ts`.
- File per layer memakai akhiran: `*-actions.ts`, `*-service.ts`, `*-queries.ts`, `*-repository.ts`, `*-schema.ts` (Zod); rute REST berupa `app/api/v1/<sumber>/route.ts`.
- ID operasi logis pada dokumen ini: `<entitas>.<operasi>` (mis. `labs.create`). Pemetaan ke kode: baca menjadi `GET /api/v1/labs` (`operationId` `labsList` di `09_openapi.json`) pada `app/api/v1/labs/route.ts`; mutasi menjadi fungsi Server Action `createLab` di `lab-actions.ts` (`<kata kerja><Entitas>`).
- Aksi audit: `entitas.aksi` (contoh `asset.update`, `booking.approve`).
- Cache tag: `kind:id` (Lampiran D).

### 5.6 Checklist menambah domain baru

1. Skema Zod di `lib/validations/<domain>-schema.ts` dan tipe DTO di `types/dto/`.
2. Permission baru di `config/permissions.ts` (access control Better Auth; tidak ada seed ke DB).
3. Folder `services/<domain>/` berisi repository (dengan `scope`), service (transaksi + audit), queries, dan `index.ts`.
4. Mutasi: `actions/<entitas>-actions.ts` memakai `runAction`. Baca klien: `app/api/v1/<sumber>/route.ts` dengan `defineRoute` (kelas timeout, kelas cache, dependensi tag), didaftarkan ke registri OpenAPI, lalu hook `hooks/queries/use-<entitas>.ts` dan entri `query-registry.ts`.
5. Halaman di `app/(dashboard)/<rute>/` (Server Component) dan komponen di `components/<domain>/`; tambah item menu di `config/navigation.ts` (berbasis permission).
6. Tambah aksi audit ke katalog, tag di `config/cache-tags.ts` bila ada data baca berat (dan daftarkan di `invalidates` semua aksi pengubah), anggaran query per endpoint, dan job di `worker/jobs/` bila perlu.
7. Tes unit service, tes integrasi action dan query (termasuk otorisasi lintas lab), dan E2E alur utama.
8. Jalankan `pnpm openapi:gen` dan lint OpenAPI; perbarui PRD/ERD/SDD terkait dan tambah ADR bila ada keputusan baru.

---

## 6. Database Design

### 6.1 Rujukan

Struktur tabel, relasi, constraint, indeks, dan strategi retensi dijelaskan lengkap di **`02_ERD.md`**. SDD ini hanya menetapkan cara akses dan operasinya.

### 6.2 Pengaturan Prisma

| Aspek | Keputusan |
| --- | --- |
| Skema | `schema.prisma` dengan `@@map`/`@map` snake_case; enum PostgreSQL |
| Client | Satu singleton `PrismaClient` per proses (app dan worker), dibuat di `src/lib/db.ts` |
| Koneksi | Driver adapter `pg` atau konfigurasi koneksi sesuai versi Prisma [VERIFIKASI]; pool kecil (mis. 10 per proses) [USULAN]. Batas waktu (v1.6): `statement_timeout` 10 s bawaan, `lock_timeout` 5 s, `idle_in_transaction_session_timeout` 20 s, `connectionTimeoutMillis` 3 s; transaksi memakai `SET LOCAL statement_timeout` = deadline kelas − 3 s (`07_API_STANDARD.md` Bagian 8.2) [VERIFIKASI] |
| Migrasi | `prisma migrate dev` (lokal), `prisma migrate deploy` (produksi); SQL kustom (constraint pengecualian, trigger, partial index) berada di folder migrasi yang sama |
| Seed | `prisma db seed` menjalankan `seed.ts` (idempoten): labs, kategori, settings, Creator Web. Creator Web dibuat lewat `auth.api.createUser`, bukan penulisan Prisma langsung |
| Soft delete | Client extension menyaring `deleted_at IS NULL` pada model yang relevan secara default (bukan `users`); query "termasuk terhapus" harus eksplisit. Tabel `users` **tidak** memakai extension: `users-queries` menyaring berdasarkan `status` (default tanpa `DELETED`) agar tab Dihapus dan pemulihan tetap dapat membaca baris terhapus |
| Arsip peminjaman | `lab_bookings` dan `equipment_loans` memakai `archived_at` (bukan `deleted_at`); `*-queries` menerima `archived?: boolean` (default `false` → `archived_at IS NULL`) dan memakai index parsial ERD (ADR-23) |
| Tabel auth | Skema dibangkitkan `npx auth@latest generate`; **ditulis hanya lewat Better Auth**, Prisma hanya membaca (aturan P2) |

### 6.3 Lab scope: eksplisit, bukan "ajaib"

Setiap fungsi repository untuk tabel ber-`lab_id` **wajib** menerima `LabScope` dan memakai `withLabScope`. Pendekatan eksplisit dipilih daripada Prisma extension otomatis (ADR-09) karena lebih mudah diuji dan tidak menyembunyikan perilaku.

```ts
// contoh pola repository (paginasi halaman, ADR-30)
export async function listAssets(
  db: Db, scope: LabScope, f: AssetFilter, p: { page: number; perPage: number },
) {
  const where = {
    ...withLabScope(scope),
    ...(f.labId && { labId: f.labId }),   // filter UI, tetap di dalam scope
    ...(f.condition && { condition: f.condition }),
  };
  const [rows, totalItems] = await Promise.all([
    db.asset.findMany({
      where,
      orderBy: [{ createdAt: 'desc' }, { id: 'desc' }],   // kolom urut + id: urutan stabil antar halaman
      skip: (p.page - 1) * p.perPage,
      take: p.perPage,
    }),
    db.asset.count({ where }),                             // total_items eksak, filter sama; +1 query pada anggaran
  ]);
  return { rows, totalItems };   // defineRoute membangun `pagination` dari page, per_page, dan totalItems
}

```

Untuk objek tunggal (`getById`), query selalu memakai `where: { id, ...withLabScope(scope) }`; hasil kosong dipetakan menjadi `ERR_NOT_FOUND` (bukan `ERR_FORBIDDEN`) agar keberadaan data lintas lab tidak bocor.

### 6.4 Transaksi dan konkurensi

| Kasus | Strategi |
| --- | --- |
| Setujui peminjaman lab | Satu transaksi: update booking → insert `lab_schedules`; pelanggaran exclusion constraint (`23P01`) → 409 `ERR_SCHEDULE_OVERLAP` |
| Buat jadwal berulang | Generator idempoten (`UNIQUE (recurrence_id, start_at)`); transaksi per batch; bila ada bentrok, laporkan daftar sesi bentrok dan batalkan batch |
| Serah terima/pengembalian alat | `UPDATE ... WHERE quantity_available >= $n` atomik (ERD 6.4); `isolation level` default cukup (Read Committed) |
| Arsip ruangan | Transaksi dengan `SELECT ... FOR UPDATE` pada baris lab, cek dependensi, lalu ubah status |
| Penomoran dokumen (BK/LN/RPT) | Sequence PostgreSQL via `nextval` dalam transaksi |
| Perubahan assignment lab | Transaksi + invalidasi cache `scope:user` setelah commit; perubahan role lewat Better Auth dan hook mencabut sesi target |
| Penulisan audit | Dalam transaksi yang sama dengan mutasi data (Bagian 12.4) |

Pembaruan kritis diberi **idempotensi** bila dapat diulang klien (mis. kirim laporan publik memakai `Idempotency-Key`; disimpan 24 jam di Redis inti). Invalidasi cache (`invalidateTags`) dipanggil **setelah commit**, tidak pernah di dalam transaksi.

### 6.5 Perlindungan di database

Trigger `protect_system_owner` (lapis terakhir; penegakan utama oleh hook Better Auth, Bagian 10.4; diperluas agar `deleted_at` Creator Web tidak dapat diisi), `forbid_user_hard_delete` (`BEFORE DELETE ON users` selalu menolak: user hanya soft delete, ADR-21), dan `forbid_audit_mutation`, serta `REVOKE` hak ubah `audit_logs` untuk role aplikasi (`simlab_app`), disebutkan di ERD 6.3. Constraint tambahan: CK arsip (`status` terminal ⇔ `archived_at IS NOT NULL`) dan CK peminjam atas nama (`borrower_name` wajib dan tidak kosong; `borrower_class` wajib untuk `MURID`) pada `lab_bookings` dan `equipment_loans`; semua FK dari tabel domain ke `users` bersifat `RESTRICT` (ERD 6.5 dan 8). Dua role database: `simlab_app` (hak terbatas CRUD, tanpa DDL) dan `simlab_migrator` (DDL, dipakai pipeline).

### 6.6 Backup dan restore

| Aspek | Ketentuan |
| --- | --- |
| Backup database | `pg_dump` harian (format custom), disimpan di volume host dan disalin ke bucket SeaweedFS terpisah/lokasi offsite; retensi 14 harian + 8 mingguan [USULAN] |
| Backup objek | Sinkronisasi bucket berkala lewat klien S3 (mis. `rclone sync`) atau salinan volume data `/data` SeaweedFS saat layanan di-snapshot, ke lokasi cadangan [VERIFIKASI prosedur backup/`filer.backup` SeaweedFS]. Kuota (`STORAGE_QUOTA_MB`) tidak mencakup bucket cadangan |
| Uji restore | Bulanan di lingkungan staging (kriteria RPO ≤ 24 jam, RTO ≤ 4 jam) |
| Migrasi produksi | Backup sebelum `migrate deploy`; migrasi berfase (expand → migrate → contract) untuk perubahan destruktif |

---

## 7. API Design

### 7.1 Prinsip

- **Server Actions** (`src/actions`) untuk **semua mutasi** dari UI. **REST `GET /api/v1`** untuk **semua pembacaan interaktif** dari Client Component (ETag/304, cache; ADR-25). Server Component membaca langsung dari `services/*-queries`.
- **Route Handler khusus** hanya untuk: Better Auth, form publik, penerima job, berkas, ekspor, SSE opsional, health check.
- **Standar lengkap** request, amplop respons, status HTTP, `error_code`, header, paginasi, timeout, idempotensi, dan rate limit ada di **`07_API_STANDARD.md`**; kontrak mesin-terbaca di **`09_openapi.json`** (OpenAPI 3.1). Bagian 7 ini merangkum dan memetakan operasi per domain; bila ada perbedaan, `07_API_STANDARD.md` dan `09_openapi.json` yang berlaku.
- Setiap operasi mempunyai **kelas timeout** dan **kelas cache** (12 kelas masing-masing) yang ditetapkan di `config/timeouts.ts` dan `config/cache.ts`; tidak ada operasi tanpa batas waktu kecuali SSE.
- Semua input divalidasi Zod `strict()` (menolak field tak dikenal); output dipetakan ke DTO (tidak mengembalikan baris DB mentah).
- Otorisasi memakai **satu implementasi guard** (`services/access/guards.ts`) yang dipakai `runAction`, `defineRoute` (REST), dan guard halaman (Bagian 10.3). Server Action adalah **endpoint POST yang dapat dipanggil langsung**, sehingga otorisasi dilakukan di dalam setiap action, bukan dengan menyembunyikan tombol di UI.
- Setiap mutasi menghasilkan audit (ditulis oleh service dalam transaksi yang sama).
- Server Action bukan API publik terdokumentasi dan tidak dipakai untuk integrasi eksternal; integrasi eksternal memakai rute REST di bawah `/api/v1`.

### 7.2 Format respons dan error standar (v1.7)

Semua respons JSON yang dibuat aplikasi memakai **dua amplop** yang sama di setiap jalur (Server Action dan REST `/api/v1`). Spesifikasi lengkap, katalog `error_code` (53 kode), kosakata `rule`, dan contoh ada di `07_API_STANDARD.md` Bagian 3 sampai 5; kontrak mesin-terbaca di `09_openapi.json`.

| Amplop | Kunci (urutan tetap) |
| --- | --- |
| Sukses | `status` (`"success"`), `code` (200, 201, atau 202), `message`, `request_id` (`req-<UUID v4>`), `timestamp` (ISO 8601 UTC tanpa milidetik, akhiran `Z`), `data`, `pagination` (hanya daftar berpaginasi) |
| Error | `status` (`"error"`), `code` (status HTTP), `message`, `error_code` (`ERR_…`), `request_id`, `timestamp`, `errors` (larik; boleh kosong), `debug` (hanya development) |

| Jalur | Bentuk | Status HTTP |
| --- | --- | --- |
| Server Action | Amplop yang sama; hasil sukses menambah `invalidated_tags` dan `redirect_to` | Transport selalu 200; makna ada pada `code` di isi |
| REST `/api/v1` (baca dan rute khusus JSON) | Amplop sukses atau error | `code` sama dengan status HTTP; error tidak membawa `ETag` dan memakai `Cache-Control: no-store` |
| 304, berkas, unduhan, ekspor sinkron, QR, SSE | Tanpa amplop (header saja atau aliran biner) | 304, 200, 206 |
| Better Auth (`/api/auth/*`) | **Bentuk bawaan Better Auth**; klien menerjemahkan galatnya lewat `fromAuthError()` ke `error_code` katalog (ADR-29) | Sesuai Better Auth |

`message` bersifat tetap per operasi (sukses) dan per `error_code` (error), berbahasa Indonesia, dan tidak pernah berisi detail internal. Klien bercabang pada `error_code`, bukan pada teks `message`. Setiap item `errors[]` berisi `field` (jalur `snake_case`, atau `null`), `rule` (kosakata tertutup, mis. `email_format`, `min_length`), `message`, dan `context` opsional (mis. jadwal yang bentrok, `retry_after_seconds`).

Contoh hasil gagal Server Action (bentrok jadwal):

```json
{
  "status": "error",
  "code": 409,
  "message": "Slot waktu bentrok dengan jadwal lain.",
  "error_code": "ERR_SCHEDULE_OVERLAP",
  "request_id": "req-1f6b3c9a-5d2e-4a7b-8c1d-9e0f2a3b4c5d",
  "timestamp": "2026-11-05T08:01:12Z",
  "errors": [
    {
      "field": null,
      "rule": "schedule_overlap",
      "message": "Slot waktu bentrok dengan jadwal lain.",
      "context": { "schedule_id": "018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f02", "start_at": "2026-11-09T01:00:00Z", "end_at": "2026-11-09T03:00:00Z" }
    }
  ]
}
```

Contoh galat validasi REST (`GET /api/v1/assets?per_page=500`):

```json
{
  "status": "error",
  "code": 422,
  "message": "Proses gagal karena kesalahan input atau validasi.",
  "error_code": "ERR_VALIDATION_FAILED",
  "request_id": "req-7c2da4a1-1b2c-4d4e-8f6a-7b8c9d0e1f2a",
  "timestamp": "2026-11-05T07:57:05Z",
  "errors": [ { "field": "per_page", "rule": "max_value", "message": "Nilai per_page maksimal 100." } ]
}
```

Status HTTP dan `error_code` utamanya (katalog penuh: `07_API_STANDARD.md` Bagian 5.1):

| `code` | `error_code` utama | Pemakaian |
| --- | --- | --- |
| 400 | `ERR_BAD_REQUEST` | Sintaks permintaan rusak (JSON tidak dapat di-parse). Validasi isi **bukan** 400 |
| 401 | `ERR_SESSION_INVALID`, `ERR_INVALID_CREDENTIALS`, `ERR_TWO_FACTOR_INVALID`, `ERR_TOKEN_INVALID` | Belum login atau sesi tidak valid; kredensial, kode 2FA, atau token tautan salah |
| 403 | `ERR_FORBIDDEN`, `ERR_TWO_FACTOR_REQUIRED`, `ERR_PROTECTED_ACCOUNT`, `ERR_SELF_ACTION_FORBIDDEN`, `ERR_ADMIN_ENDPOINT_FORBIDDEN`, `ERR_HARD_DELETE_FORBIDDEN` | Tidak punya permission, 2FA wajib belum aktif, atau aksi terlarang |
| 404 | `ERR_NOT_FOUND`, `ERR_LAB_NOT_FOUND`, `ERR_ASSET_OUT_OF_SCOPE`, `ERR_OBJECT_NOT_FOUND` | Tidak ada **atau** di luar lab scope (tidak dibedakan) |
| 405, 415 | `ERR_METHOD_NOT_ALLOWED` (header `Allow`), `ERR_MIME_NOT_ALLOWED`, `ERR_MIME_MISMATCH` | Metode atau tipe berkas tidak didukung |
| 409 | `ERR_SCHEDULE_OVERLAP`, `ERR_STOCK_INSUFFICIENT`, `ERR_INVALID_TRANSITION`, `ERR_EMAIL_TAKEN`, `ERR_IDEMPOTENCY_KEY_REUSED`, dan lainnya | Bentrok jadwal, kode duplikat, stok tidak cukup, transisi status tidak valid |
| 412 | `ERR_LAB_HAS_DEPENDENCIES`, `ERR_OUTSIDE_OPERATING_HOURS`, `ERR_DURATION_EXCEEDED`, dan lainnya | Aturan bisnis tidak terpenuhi |
| 413 | `ERR_FILE_TOO_LARGE`, `ERR_QUOTA_EXCEEDED`, `ERR_IMPORT_TOO_LARGE` | Ukuran berkas melebihi batas atau **kuota storage total terlampaui** (pesan Bahasa Indonesia; Bagian 11.7) |
| 422 | `ERR_VALIDATION_FAILED`, `ERR_CONFIRM_MISMATCH`, `ERR_LAB_REQUIRED`, `ERR_PASSWORD_POLICY`, `ERR_PASSWORD_PWNED`, `ERR_SETTING_UNKNOWN`, `ERR_SETTING_INVALID` | Validasi gagal; `errors[]` per field |
| 429 | `ERR_RATE_LIMITED` | Rate limit (`Retry-After` dan `RateLimit-*` pada REST; `errors[0].context.retry_after_seconds`) |
| 500 | `ERR_INTERNAL_SERVER_ERROR` | Error tak terduga (pesan generik, detail di Sentry, dicari lewat `request_id`) |
| 503 | `ERR_DEPENDENCY_DOWN` | Dependensi tidak tersedia atau sedang pemeliharaan (`Retry-After`) |
| 504 | `ERR_DEADLINE_EXCEEDED` | Batas waktu operasi terlampaui (kelas timeout, `07_API_STANDARD.md` Bagian 8) |

### 7.3 Pagination, filter, sorting, idempotensi

| Aspek | Ketentuan |
| --- | --- |
| Pagination | **Halaman** untuk semua daftar besar (`audit-logs`, `assets`, `bookings`, `loans`, `reports`, `users`, `documents`): parameter `page` (≥ 1, bawaan 1) dan `per_page` (1..100, bawaan 10); respons `data: [...]` dengan `pagination { current_page, per_page, total_items, total_pages, links { previous, next } }`. `total_items` dari `COUNT(*)` eksak (+1 query pada anggaran), `links` URL absolut dari `APP_URL`, halaman di luar rentang → 200 dengan `data: []`, `page × per_page` > 50.000 → 422 `max_offset` (ADR-30). Daftar kecil (`labs`, `asset-categories`, `settings`) tanpa paginasi |
| Filter | Parameter query terpisah per field (`status`, `lab_id`, `from`/`to`, `q`); state UI disinkronkan ke URL (nuqs); parameter tak dikenal ditolak **422** (`rule: unknown_field`) |
| Sorting | `?sort=kolom` atau `?sort=-kolom` (`snake_case`, mis. `-created_at`); whitelist kolom per endpoint (`x-sortable-columns`), kolom di luar whitelist → 422 `invalid_option`; satu kolom urut ditambah `id` sebagai pemecah seri |
| Idempotensi | Field `idempotency_key` pada input Server Action yang dapat diulang (pengajuan peminjaman, kirim ulang undangan); header `Idempotency-Key` pada form publik (kirim laporan). Disimpan 24 jam di Redis inti (`idem:{key}`); kunci sama dengan isi berbeda → 409 `ERR_IDEMPOTENCY_KEY_REUSED`; pengulangan identik mengembalikan hasil semula dengan `request_id` dan `timestamp` baru (`07_API_STANDARD.md` Bagian 9) |
| Waktu | Input/output ISO 8601 UTC dengan `Z` dan tanpa milidetik (`2026-11-05T01:00:00Z`); `from` inklusif, `to` eksklusif; konversi ke Asia/Jakarta di UI |
| Timeout | Setiap operasi memiliki kelas timeout (klien dan deadline server); peta per operasi di `07_API_STANDARD.md` Lampiran A |
| Cache | `GET` menyertakan `ETag` dan menjawab `304` untuk `If-None-Match`; kelas cache per operasi (`06_CACHING_PERFORMANCE.md` Bagian 9) |

### 7.4 Struktur rute REST dan Server Actions

```text
Baca (REST GET, src/app/api/v1)              Mutasi (Server Actions, src/actions)
/api/v1                                      user-actions.ts      lab-actions.ts
├─ users          ├─ labs                    asset-actions.ts     category-actions.ts
├─ assets         ├─ asset-categories        booking-actions.ts   schedule-actions.ts
├─ bookings       ├─ schedules               loan-actions.ts      document-actions.ts
├─ loans          ├─ documents               storage-actions.ts   report-actions.ts
├─ storage/usage  ├─ reports                 settings-actions.ts  profile-actions.ts
├─ audit-logs     ├─ dashboard/summary
├─ monitoring     ├─ settings
└─ me
Khusus: files/{object_id}, exports/{kind}, exports/jobs/{job_id}, public/reports, jobs/{name}, events, health
```

Daftar lengkap 61 operasi (29 `GET` ber-ETag, 10 rute khusus, 22 endpoint Better Auth) ada di `07_API_STANDARD.md` Lampiran B dan `09_openapi.json`; 49 Server Action di Lampiran C dokumen yang sama (bagian `x-server-actions`).

Better Auth menangani seluruh jalur identitas di `/api/auth/*`: `signIn`, `signOut`, `twoFactor.*`, `requestPasswordReset`/`resetPassword`, `changePassword`, `updateUser`, `listSessions`/`revokeSession(s)`, serta `admin.*` (daftar user, ubah role, ban/unban, sesi user lain; **hanya Creator Web**). Endpoint `admin/remove-user` **diblokir** (soft delete lewat Server Action `deleteUser`, ADR-21). Aturan akses akun dan audit untuk jalur ini ditegakkan oleh **hook Better Auth** (Bagian 10.4 dan 10.7), bukan oleh Server Action atau rute REST. Endpoint `/sign-in/magic-link` dan impersonasi/`set-user-password` admin ditolak bila datang dari HTTP. Login, 2FA, dan reset password **tidak** dibungkus Server Action agar rate limit dan hook bawaan Better Auth tetap berlaku (panggilan `auth.api.*` dari server tidak terkena rate limit HTTP Better Auth).

### 7.5 Daftar operasi per domain

Kolom **Operasi** memakai ID logis `<entitas>.<operasi>`. **Tipe**: `query` = REST `GET /api/v1/...` ber-ETag (lewat `defineRoute`; path dan `operationId` di `09_openapi.json`); `action` = Server Action; `route` = Route Handler khusus. Pemetaan nama ke kode ada di Bagian 5.5 (mis. `labs.create` menjadi fungsi `createLab` di `lab-actions.ts`). Kolom **Perm** menunjuk key di Lampiran B. **Audit** = aksi yang dicatat. **Cache** = tag yang diinvalidasi lewat opsi `invalidates` pada `runAction` (Lampiran D).

**users / profile** (orkestrasi domain; aksi akun lain lewat Better Auth). **Seluruh `users.*` hanya untuk Creator Web** (`systemOwnerOnly`); Kaprog dan peran lain tidak memiliki permission `user:*`

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| users.list | query | filter (`status`: `AKTIF`, `MENUNGGU_AKTIVASI`, `TAUTAN_KEDALUWARSA`, `NONAKTIF`, `DIHAPUS`, `SEMUA`; default tanpa `DIHAPUS`), page, per_page | user:list | — | — |
| users.get | query | id | user:get | — | — |
| users.invite | action | name, email, role_key, lab_ids | user:create | user.invite | scope:user |
| users.resendInvite | action | id | user:create | user.invite_resend | — |
| users.assignLabs | action | id, lab_ids | lab_assignment:manage | user.lab_assign | scope:user |
| users.reset2fa | action | id | user_security:reset-2fa | user.2fa_reset | — |
| users.delete | action (`deleteUser`) | id, confirm_email | user:delete | user.delete (`soft=true`) | scope:user |
| users.restore | action (`restoreUser`) | id | user:restore | user.restore, user.recovery_link_sent | scope:user |
| profile.setInitialPassword | action | new_password | profile:update-own | auth.password_set | — |

**Aksi akun yang dilakukan langsung lewat Better Auth (tanpa Server Action atau rute REST)**

| Aksi | API Better Auth | Permission (access control) | Audit (`hooks.after`) |
| --- | --- | --- | --- |
| Ubah data user lain | `admin.updateUser` [VERIFIKASI] | user:update (hanya CW) | user.update |
| Ubah role | `admin.setRole` | user:set-role (hanya CW, bukan atas diri sendiri) | user.role_change |
| Nonaktifkan / aktifkan | `admin.banUser` / `admin.unbanUser` | user:ban (hanya CW); `unbanUser` atas user terhapus ditolak (gunakan `restoreUser`) | user.ban / user.unban |
| Hapus permanen user | `admin.removeUser` | **Diblokir** di `hooks.before` untuk semua pemanggil (`ERR_HARD_DELETE_FORBIDDEN`); trigger DB `forbid_user_hard_delete` sebagai lapis terakhir | — (percobaan dicatat `result = FAILED`) |
| Sesi user lain | `admin.listUserSessions` / `admin.revokeUserSessions` | session:list / session:revoke (hanya CW) | session.revoke |
| Profil sendiri | `updateUser` | sesi | profile.update |
| Ganti password | `changePassword` | sesi | auth.password_change |
| 2FA dan backup code sendiri | `twoFactor.*` | sesi | auth.2fa_* |
| Sesi sendiri | `listSessions`, `revokeSession(s)`, `revokeOtherSessions` | sesi | session.revoke |

Soft delete dan pemulihan user dilakukan oleh Server Action `deleteUser` dan `restoreUser` (`src/actions/user-actions.ts`; alur di Bagian 9.12 dan 10.6), bukan lewat `admin.removeUser`. Penulisan ke tabel auth tetap lewat API Better Auth (`ban`, `updateUser`, `setPassword`) dan satu pengecualian terbatas yang terdokumentasi di Bagian 10.6 (mengosongkan hash password credential saat pemulihan [VERIFIKASI]).


**labs**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| labs.list | query | include_archived? | lab:read | — | — |
| labs.create | action | code, name, location, capacity | lab:create | lab.create | lab-list |
| labs.update | action | id, data | lab:update | lab.update | lab-list, lab:{id} |
| labs.checkArchive | query | id | lab:archive | — | — |
| labs.archive | action | id, confirm_code | lab:archive | lab.archive | lab-list, lab:{id} |
| labs.delete | action | id, confirm_code | lab:delete | lab.delete | lab-list |

**inventory (assets, assetCategories)**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| assets.list | query | filter, page, per_page | asset:read | — | — |
| assets.get | query | id | asset:read | — | — |
| assets.create | action | data, lab_id | asset:create (lab) | asset.create | assets:{lab}, dash:{lab} |
| assets.update | action | id, data | asset:update (lab) | asset.update | assets:{lab}, dash:{lab} |
| assets.move | action | id, to_lab_id, reason | asset:move | asset.move | assets:{from}, assets:{to}, dash:* |
| assets.delete | action | id | asset:delete (lab) | asset.delete | assets:{lab}, dash:{lab} |
| assets.history | query | id | asset:read | — | — |
| assets.qr | query | id | asset:read | — | — |
| assets.importPreview / importCommit | action | file/rows | asset:import | asset.import | assets:{lab}, dash:{lab} |
| assetCategories.list / manage | query / action | data | asset:read / category:manage | category.* | asset-categories |

**bookings / schedules**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| bookings.list | query | filter, `archived?` (default `false`: hanya `archived_at IS NULL`; `true`: tab Arsip, read-only), page, per_page | booking:read (lab) | — | — |
| bookings.availability | query | lab_id, from, to | schedule:read | — | — |
| bookings.create | action | lab_id, start_at, end_at, purpose, participant_count, `borrower` (wajib: `type`: GURU/MURID/LAINNYA, `name`, `class?` wajib untuk MURID, `contact?`), `approve_immediately?` | booking:create-on-behalf (lab); `approve_immediately` juga memerlukan booking:approve (lab) | booking.create (+ booking.approve bila `approve_immediately`) | bookings:{lab}, dash:{lab} (+ schedule:{lab}) |
| bookings.update | action | id, data (tujuan, waktu, peserta, data peminjam) | booking:update (lab) | booking.update | bookings:{lab}, schedule:{lab}, dash:{lab} |
| bookings.approve | action | id | booking:approve (lab; CW, KP, KL, SL); boleh atas peminjaman yang dicatat sendiri (dikonfirmasi 25 dan 29 Okt 2026), KL/SL tetap dibatasi lab scope | booking.approve (`decided_by`, `direct_approval`, `self_approved`) | bookings:{lab}, schedule:{lab}, dash:{lab} |
| bookings.reject | action | id, reason | booking:approve (lab) | booking.reject (`decided_by`, `reason`) | bookings:{lab}, dash:{lab} |
| bookings.cancel | action | id, reason? | booking:cancel (lab) | booking.cancel | bookings:{lab}, schedule:{lab}, dash:{lab} |
| bookings.complete | action | id, note? | booking:complete (lab) | booking.complete | bookings:{lab}, schedule:{lab}, dash:{lab} |
| schedules.range | query | lab_id?, from, to | schedule:read | — | — |
| schedules.create | action | data (tunggal atau seri) | schedule:manage (lab) | schedule.create | schedule:{lab}, dash:{lab} |
| schedules.update / cancel | action | id, scope (satu/seri) | schedule:manage (lab) | schedule.update / cancel | schedule:{lab} |

Aturan transisi (service `lab-booking`): `approve` dan `reject` mengisi `decided_by` dan `decided_at`; `complete` (dari `DISETUJUI` atau `BERLANGSUNG`) mengisi `completed_by` dan `completed_at`; setiap transisi ke status akhir (`SELESAI`, `DITOLAK`, `DIBATALKAN`), termasuk lewat job `booking-status-advance` dan `booking-expire`, mengisi `archived_at` dalam transaksi yang sama lewat satu fungsi `transitionBooking` (ADR-23). Tidak ada larangan menyetujui peminjaman yang dicatat sendiri: bila `decided_by` sama dengan `created_by`, service menambahkan `self_approved: true` pada metadata audit, sedangkan pemeriksaan lab scope (`assertLabScope`), jam operasional, durasi, dan bentrok tetap berlaku; tidak ada role Peminjam karena guru dan murid tidak memiliki akun, sehingga hanya CW, KP, KL, dan SL yang dapat mencatat maupun menyetujui. Alur utama: guru atau murid melapor ke pengelola, pengelola mencatat atas nama peminjam dengan `approve_immediately` pada lab yang dikelolanya; pemberi izin bertanggung jawab atas peminjaman yang ia setujui di lab itu dan namanya tampil di detail ("Disetujui oleh ..."). Entri atas nama dengan `approve_immediately` membuat baris berstatus `DISETUJUI` dengan `decided_by = created_by`; pemeriksaan bentrok dan pembuatan blok jadwal sama dengan alur approve biasa.

**loans**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| loans.list | query | filter, `archived?` (default `false`; `true` = tab Arsip, read-only), page, per_page | loan:read (lab) | — | — |
| loans.create | action | lab_id, items, planned_loan_at, due_at, purpose, `borrower` (wajib: `type`, `name`, `class?` wajib untuk MURID, `contact?`), `approve_immediately?` | loan:create-on-behalf (lab); `approve_immediately` juga memerlukan loan:approve (lab) | loan.create (+ loan.approve bila `approve_immediately`) | loans:{lab}, dash:{lab} |
| loans.update | action | id, data (item, tanggal, tujuan, data peminjam) selama belum `DIKEMBALIKAN` | loan:update (lab) | loan.update | loans:{lab}, dash:{lab} |
| loans.approve / reject | action | id, reason? | loan:approve (lab; CW, KP, KL, SL); boleh atas peminjaman yang dicatat sendiri (dikonfirmasi 25 dan 29 Okt 2026), KL/SL tetap dibatasi lab scope | loan.approve / reject (`approved_by`/`decided_by`, `reason`, `direct_approval`, `self_approved`) | loans:{lab}, dash:{lab} |
| loans.release | action | id, item_conditions, photo_object_ids? | loan:release (lab) | loan.release | assets:{lab}, loans:{lab}, dash:{lab} |
| loans.return | action | id, item_conditions, photo_object_ids? | loan:return (lab) | loan.return | assets:{lab}, loans:{lab}, dash:{lab} |
| loans.cancel | action | id | loan:cancel (lab) | loan.cancel | loans:{lab}, dash:{lab} |

Pengembalian (`loans.return`, status `DIKEMBALIKAN`) adalah "selesai" untuk peminjaman alat. `approve` mengisi `approved_by` dan `approved_at`; `reject` mengisi `rejection_reason` dan mencatat pelaku di audit `loan.reject`; keduanya dalam transaksi yang sama dengan perubahan status (ERD 6). Status akhir (`DIKEMBALIKAN`, `DITOLAK`, `DIBATALKAN`) mengisi `archived_at` dalam transaksi yang sama lewat `transitionLoan`.

**documents / storage**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| documents.listFolder | query | folder_id, lab_id? | document:read | — | — |
| documents.createFolder / renameFolder / deleteFolder | action | data | document:upload / update / delete | folder.* | — |
| storage.initUpload | action | purpose, folder_id, file_name, mime_type, size_bytes | document:upload | — (gagal kuota dicatat `result = FAILED`) | — |
| storage.confirmUpload | action | object_id, metadata | document:upload | document.upload | — |
| documents.get / download | query | id | document:read (+ visibilitas) | document.download (opsional) | — |
| documents.update / move | action | id, data | document:update | document.update | — |
| documents.delete / restore | action | id | document:delete / restore | document.delete / restore | — |
| documents.search | query | q, lab_id? | document:read | — | — |
| storage.usage | query | — | storage:view-usage | — | — |

`storage.initUpload` memeriksa batas per file (BR-23) **dan kuota total** `STORAGE_QUOTA_MB` (BR-40) dalam transaksi bersama pembuatan baris `storage_objects` `PENDING`; melebihi kuota → 413 `ERR_QUOTA_EXCEEDED`. `storage.usage` mengembalikan `data: { used_bytes, quota_bytes, percent, warn_percent }` (dasar widget dashboard dan peringatan 80%). Jalur unggah lain (foto aset, foto serah terima/pengembalian, lampiran laporan publik lewat Route Handler) memanggil fungsi kuota yang sama di `services/storage`.

**reports**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| reports.list | query | filter, page, per_page | report:read | — | — |
| reports.get | query | id | report:read | — | — |
| reports.verify | action | id, note?, asset_update? | report:update (lab) | report.verify | reports:{lab}, assets:{lab}, dash:{lab} |
| reports.changeStatus | action | id, to_status, note | report:update (lab) | report.status | reports:{lab}, dash:{lab} |
| reports.assign | action | id, user_id | report:assign (lab) | report.assign | reports:{lab} |
| reports.comment | action | id, text, is_internal | report:update (lab) | report.comment | — |
| reports.delete | action | id | report:delete | report.delete | reports:{lab} |

**audit / dashboard / monitoring / settings / profile**

| Operasi | Tipe | Input utama | Perm | Audit | Cache |
| --- | --- | --- | --- | --- | --- |
| audit.list | query | filter, page, per_page | audit:read-all (CW, KP: semua log; KL: dipaksa `lab_id` dalam lab scope-nya ditambah log miliknya) atau otomatis dipaksa `actor_id = me` bila hanya audit:read-own (SL) | — | — |
| audit.get | query | id | sama seperti di atas | — | — |
| audit.export | route (`GET /api/v1/exports/audit`; >5.000 baris → `202` + job, `08_CONCURRENCY.md`) | filter | audit:export | audit.export | — |
| dashboard.summary | query | lab_id? | dashboard:view (lab scope) | — | (cache per lab) |
| monitoring.current | query | — | dashboard:view-server | — | — |
| monitoring.history | query | range | dashboard:view-server | — | — |
| settings.get / update | query / action | key, value | settings:update-system atau settings:update-operational | settings.update | app-settings |
| profile.get | query | — | profile:update-own | — | — |

### 7.6 Route Handler khusus (di luar Server Actions dan `GET` baca standar)

| Method | Path | Auth | Request | Response | Status |
| --- | --- | --- | --- | --- | --- |
| * | `/api/auth/*` | Better Auth (sesi, access control, hook) | Sesuai Better Auth | Sesuai Better Auth | 200, 400, 401, 403, 429 |
| POST | `/api/v1/public/reports` | Publik + captcha + rate limit | multipart: field laporan + maksimal 3 foto | Amplop sukses, `data: { ticket_no, status_token }` | 201, 413, 415, 422, 429 |
| POST | `/api/v1/public/reports/status` | Publik + rate limit | `{ ticket_no, status_token }` | Amplop sukses, `data: { status, updated_at, public_note? }` | 200, 404, 422, 429 |
| POST | `/api/v1/jobs/[name]` | Signature antrean (bila driver HTTP) | payload job | Amplop sukses, `data: null` | 200, 401, 422, 500 |
| GET | `/api/v1/exports/[kind]` | Sesi + permission | query filter | Stream CSV/XLSX (tanpa amplop), atau `202` + amplop sukses dengan `data.job_id` bila besar | 200, 202, 401, 403, 422, 429 |
| GET | `/api/v1/exports/jobs/[job_id]` | Sesi + permission | — | Amplop sukses, `data` = status job ekspor (+ `download_url` bila selesai) | 200, 401, 403, 404, 422 |
| GET | `/api/v1/files/[object_id]` | Sesi + otorisasi per berkas | `Range?`, `If-None-Match?` | Isi berkas (ETag = checksum SHA-256), `206`/`304` | 200, 206, 304, 401, 403, 404 |
| GET | `/api/v1/events` | Sesi | — | SSE `cache:inv` (opsional, `SSE_ENABLED`) | 200, 401 |
| GET | `/api/v1/health` | Publik (ringkas) | — | Amplop sukses, `data: { status }`; 503 memakai amplop error `ERR_DEPENDENCY_DOWN` | 200, 503 |
| GET | `/api/v1/health/details` | Token/IP internal | — | Amplop sukses, `data: { status, checks, … }` | 200, 401, 403, 503 |

### 7.7 Contoh request dan response

Server Action dipanggil dari komponen sebagai fungsi biasa. Secara transport, browser mengirim `POST` ke URL halaman dengan header khusus Next.js; bentuk transport itu bersifat internal dan **bukan** kontrak yang boleh dipanggil pihak ketiga [VERIFIKASI]. Contoh berikut menunjukkan **kontrak logis** (input dan `ActionResult`); kunci input dan hasil memakai `snake_case`, dan `data` dipersingkat (bentuk penuh ada pada skema di `09_openapi.json`).

#### Contoh 1 — Catat peminjaman lab atas nama guru (menunggu keputusan)

Server Action `createBooking` di `src/actions/booking-actions.ts`:

```ts
export async function createBooking(input: unknown): Promise<ActionResult<BookingDto>>;
```

Input:

```json
{
  "lab_id": "018f3c1a-7b20-7a31-9d11-2c5d9e5a0001",
  "start_at": "2026-10-22T01:00:00Z",
  "end_at": "2026-10-22T03:00:00Z",
  "purpose": "Praktik konfigurasi jaringan kelas XI TKJ 2",
  "participant_count": 32,
  "borrower": { "type": "GURU", "name": "Contoh Guru, S.Kom." }
}
```

Hasil berhasil:

```json
{
  "status": "success",
  "code": 201,
  "message": "Pengajuan peminjaman lab berhasil dibuat.",
  "request_id": "req-3a7d9c52-1e4b-4f68-9a0c-5b2d8e6f1a73",
  "timestamp": "2026-10-21T07:15:30Z",
  "data": {
    "id": "018f3c1b-0c42-7e0d-8c11-9a4be1d70002",
    "booking_no": "BK-202610-0012",
    "status": "DIAJUKAN",
    "lab": { "id": "018f3c1a-7b20-7a31-9d11-2c5d9e5a0001", "code": "TKJ1", "name": "Lab TKJ 1" },
    "start_at": "2026-10-22T01:00:00Z",
    "end_at": "2026-10-22T03:00:00Z"
  },
  "invalidated_tags": [
    "bookings:018f3c1a-7b20-7a31-9d11-2c5d9e5a0001",
    "dash:018f3c1a-7b20-7a31-9d11-2c5d9e5a0001",
    "schedule:018f3c1a-7b20-7a31-9d11-2c5d9e5a0001"
  ],
  "redirect_to": null
}
```

Hal yang ditegakkan server: autentikasi; permission `booking:create-on-behalf` (ditambah `booking:approve` bila `approve_immediately`); validasi Zod (`end_at > start_at`, durasi 30 menit–8 jam, lead time dan horizon dari `app_settings`; lead time minimal bernilai 0 secara bawaan karena semua peminjaman dicatat langsung oleh pengelola [USULAN, PRD BR-15]; di dalam jam operasional 07.00–17.00 WIB); pengecekan ketersediaan; nomor booking dari sequence; audit `booking.create`; job email ke penanggung jawab lab lain (bila tidak langsung disetujui). Jika slot sudah terisi: hasil `status: "error"`, `code: 409`, `error_code: "ERR_SCHEDULE_OVERLAP"`, dan daftar bentrok di `errors[].context` (contoh di Bagian 7.2). Waktu di luar jam operasional: 412 `ERR_OUTSIDE_OPERATING_HOURS`; input tidak valid (mis. `end_at` sebelum `start_at`): 422 `ERR_VALIDATION_FAILED` dengan `rule: end_after_start`.

#### Contoh 1b — Catat peminjaman lab atas nama guru (langsung disetujui)

Server Action `createBooking` yang sama, dipanggil Staf Lab dalam lab scope-nya (permission `booking:create-on-behalf` dan `booking:approve`):

```json
{
  "lab_id": "018f3c1a-7b20-7a31-9d11-2c5d9e5a0001",
  "start_at": "2026-10-22T01:00:00Z",
  "end_at": "2026-10-22T03:00:00Z",
  "purpose": "Ujian praktik Administrasi Infrastruktur Jaringan",
  "participant_count": 30,
  "borrower": { "type": "GURU", "name": "Contoh Guru, S.Kom.", "contact": "08xxxxxxxxxx" },
  "approve_immediately": true
}
```

Hasil: `data.status: "DISETUJUI"`, `created_by` dan `decided_by` = pengelola yang mencatat, `direct_approval: true` di audit `booking.approve`, blok jadwal terbentuk. Untuk `type: "MURID"`, `borrower.class` wajib. Guru dan murid tidak memiliki akun sehingga tidak menerima email; notifikasi hanya ke penanggung jawab lab lain bila ada.

#### Contoh 2 — Undang user

Server Action `inviteUser` di `src/actions/user-actions.ts`:

```json
{ "name": "Staf Satu", "email": "staf1@smkm2cileungsi.sch.id", "role_key": "staf_lab", "lab_ids": ["018f3c1a-7b20-7a31-9d11-2c5d9e5a0001"] }
```

Hasil:

```json
{
  "status": "success",
  "code": 201,
  "message": "Undangan pengguna berhasil dikirim.",
  "request_id": "req-8e1c4b7a-6d3f-4a95-b2e0-1c7f9d3a5b68",
  "timestamp": "2026-10-18T08:00:00Z",
  "data": { "id": "018f3c1c-4d0b-7c8e-b5f2-0f7aa6e90003", "name": "Staf Satu", "email": "staf1@smkm2cileungsi.sch.id", "role": "staf_lab", "status": "MENUNGGU_AKTIVASI" },
  "invalidated_tags": ["users"],
  "redirect_to": null
}
```

Urutan di server: `runAction` memeriksa izin `user:create` → `userService.invite` memanggil `auth.api.createUser` (hook memastikan pemanggil adalah Creator Web) → menyimpan `user_lab_assignments` → `auth.api.signInMagicLink` (dipicu server) → callback `sendMagicLink` mengantre email. Kegagalan: 403 `ERR_FORBIDDEN` bila pemanggil bukan Creator Web (mis. Kaprog); 409 `ERR_EMAIL_TAKEN` bila email sudah terdaftar, termasuk akun yang sudah dihapus (`errors[0].context.is_deleted = true`; UI mengarahkan ke tab Dihapus untuk pemulihan).

#### Contoh 2b — Pulihkan user yang dihapus

Server Action `restoreUser` di `src/actions/user-actions.ts`, hanya Creator Web:

```json
{ "id": "018f3c1c-4d0b-7c8e-b5f2-0f7aa6e90003" }
```

Hasil: amplop sukses `code: 200`, `message: "Pengguna berhasil dipulihkan."`, `data: null`, ditambah `invalidated_tags` dan `redirect_to`. Urutan di server: guard (`systemOwnerOnly`) → transaksi pemulihan → `auth.api.signInMagicLink` (dipicu server) → email `account-recovery` diantre; audit `user.restore` dan `user.recovery_link_sent`. Kegagalan: 403 `ERR_FORBIDDEN` bila bukan Creator Web; 409 `ERR_USER_NOT_DELETED` bila akun tidak berstatus terhapus. Rinciannya di Bagian 10.6.

#### Contoh 3 — Serah terima alat

Server Action `releaseLoan` di `src/actions/loan-actions.ts`:

```json
{
  "id": "018f3c20-91aa-7f10-a0b3-3e8c4d110004",
  "item_conditions": [ { "loan_item_id": "018f3c10-2222-7000-8000-aaaaaaaaaaaa", "condition": "BAIK", "note": "Lengkap dengan charger" } ]
}
```

Hasil: amplop sukses `code: 200`, `message: "Alat berhasil diserahkan kepada peminjam."`, `data: { "id": "018f3c20-…", "loan_no": "LN-202610-0045", "status": "DIPINJAM", "loaned_at": "2026-10-22T01:05:00Z" }` (sebagian field `Loan`), ditambah `invalidated_tags`. Stok gagal: `status: "error"`, `code: 409`, `error_code: "ERR_STOCK_INSUFFICIENT"`.

#### Contoh 4 — Kirim laporan publik

`POST /api/v1/public/reports` (Route Handler, multipart/form-data): field `lab_id`, `report_type`, `asset_id?`, `asset_name_text?`, `description`, `incident_date?`, `reporter_name`, `reporter_class`, `reporter_contact?`, `captcha_token`, `photos[]` (dan field honeypot `website` yang harus kosong).

Response `201 Created`:

```json
{
  "status": "success",
  "code": 201,
  "message": "Laporan berhasil dikirim.",
  "request_id": "req-5d2a8f1c-9b4e-4c73-8a16-7e0f3b9d2c41",
  "timestamp": "2026-10-22T02:10:00Z",
  "data": { "ticket_no": "RPT-202610-0007", "status_token": "k9Xr...(acak 32 byte, ditampilkan sekali)" }
}
```

Status lain: `422` validasi atau captcha gagal (`errors[]` per field); `413`/`415` untuk foto terlalu besar atau tipe tidak diizinkan; `429` melewati batas laporan per jam (header `Retry-After` dan `RateLimit-*`). Contoh lengkap baca ber-ETag (`200` + `ETag`, lalu `If-None-Match` → `304`), galat validasi, bentrok jadwal, 429, dan ekspor `202` ada di `07_API_STANDARD.md` Bagian 13.

#### Contoh 5 — Presign upload dokumen

Server Action `initUpload` (`src/actions/storage-actions.ts`) dengan input `{ "purpose": "DOCUMENT", "folder_id": "018f…", "file_name": "panduan.pdf", "mime_type": "application/pdf", "size_bytes": 1048576 }` mengembalikan amplop sukses (`code: 200`, `message: "Izin unggah berhasil dibuat."`) dengan `data: { "object_id": "018f...", "url": "https://files.example.sch.id/simlab", "fields": { "key": "docs/...", "Content-Type": "application/pdf", "policy": "...", "x-amz-signature": "..." }, "expires_at": "2026-10-22T01:10:00Z" }` (presigned POST). Policy memuat kondisi `content-length-range` dan `Content-Type` sehingga batas ukuran/tipe ditegakkan oleh storage [VERIFIKASI penegakan `content-length-range` di gateway S3 SeaweedFS; fallback: presigned PUT lalu `HEAD` ukuran di `confirmUpload`]. Sebelum menerbitkan policy, `initUpload` memeriksa kuota total; bila terlampaui hasilnya amplop error `code: 413`, `error_code: "ERR_QUOTA_EXCEEDED"`, `message: "Kuota penyimpanan tidak mencukupi."`. Berkas **tidak** dikirim lewat Server Action (batas ukuran badan action): klien mengunggah langsung ke storage (POST multipart), lalu `confirmUpload` memverifikasi objek (HEAD + magic bytes) dan membuat dokumen.

### 7.8 Versioning dan kompatibilitas

REST memakai versi di path: **`/api/v1`**. Perubahan kompatibel (properti baru, parameter opsional, enum baru, endpoint baru) tidak menaikkan versi; perubahan tidak kompatibel membuka `/api/v2` berdampingan dengan header `Deprecation`/`Sunset` pada versi lama (`07_API_STANDARD.md` Bagian 12). `BUILD_ID` ikut membentuk ETag sehingga deploy memaksa validasi ulang cache klien. Server Action tidak berversi karena klien dan server satu repositori dan di-deploy bersamaan. Catatan operasional: tab browser yang masih terbuka saat deploy dapat memanggil Server Action versi lama; Next.js menangani kasus ini lewat mekanisme versi build/skew protection dan klien menampilkan pesan "muat ulang halaman" [VERIFIKASI].

---

## 8. Data Flow

### 8.1 Level 0 — DFD konteks

```mermaid
flowchart LR
  P1["Pengelola (CW, KP, KL, SL)"] -->|"permintaan, data input"| SYS(("SIMLAB TKJ"))
  SYS -->|"halaman, laporan, notifikasi"| P1
  P3["Murid"] -->|"laporan kerusakan"| SYS
  SYS -->|"nomor tiket, status"| P3
  SYS -->|"email"| MAIL["Gmail SMTP"]
  SYS -->|"error dan trace"| SENTRY["Sentry"]
```

### 8.2 Level 1 — Proses utama

```mermaid
flowchart TB
  A["1. Autentikasi<br/>dan otorisasi"] --> DB1[("PostgreSQL:<br/>users (role), sessions, accounts")]
  A --> RD1[("Redis:<br/>rate limit, scope cache")]

  B["2. Inventaris dan<br/>peminjaman alat"] --> DB2[("assets, equipment_loans")]
  C["3. Peminjaman lab<br/>dan jadwal"] --> DB3[("lab_bookings, lab_schedules")]
  D["4. Laporan kerusakan"] --> DB4[("damage_reports")]
  D --> MN1[("SeaweedFS: foto laporan")]
  E["5. Dokumen"] --> DB5[("documents")]
  E --> MN2[("SeaweedFS: berkas dokumen")]
  F["6. Audit"] --> DB6[("audit_logs")]
  G["7. Monitoring"] --> DB7[("server_metric_snapshots")]
  G --> RD2[("Redis: metrik terbaru")]

  B -. "pencatatan" .-> F
  C -. "pencatatan" .-> F
  D -. "pembaruan kondisi aset" .-> B
  C -. "blok jadwal" .-> C
  A -. "pencatatan login" .-> F
  H["8. Email dan job (worker)"] --> MAIL["Gmail SMTP"]
  B -. "enqueue" .-> H
  C -. "enqueue" .-> H
  D -. "enqueue" .-> H
```

### 8.3 Aliran data sensitif

| Data | Dari → ke | Perlindungan |
| --- | --- | --- |
| Password | Browser → server (HTTPS) → hash Argon2id (Better Auth) → `accounts.password` | Tidak pernah dicatat/ditampilkan; tidak masuk log/Sentry |
| Token magic link/reset | Dibuat Better Auth → email → browser | Disimpan ter-hash oleh Better Auth (`storeToken: "hashed"` pada magic link); sekali pakai; berbatas waktu |
| Secret TOTP & backup code | Better Auth → `two_factors` | Dienkripsi/dikelola plugin `twoFactor` (kunci dari `BETTER_AUTH_SECRET`) [VERIFIKASI] |
| Sesi | Cookie httpOnly, secure, sameSite=lax | Dicabut saat ubah/reset password (opsi Better Auth), ubah role, atau nonaktif |
| File dokumen | Browser ↔ SeaweedFS (gateway S3) via presigned URL berumur pendek | Bucket privat; tidak ada URL publik permanen; total pemakaian dibatasi `STORAGE_QUOTA_MB` |
| IP pelapor publik | Request → hash HMAC → `damage_reports.ip_hash` | IP mentah tidak disimpan di tabel laporan |
| Isi audit | Service → `audit_logs` | Redaksi field sensitif sebelum simpan |

---

## 9. Sequence / Activity Diagrams

### 9.1 Login dengan 2FA

```mermaid
sequenceDiagram
  autonumber
  actor U as Pengguna
  participant W as Web (Client)
  participant A as Better Auth
  participant R as Redis
  participant D as PostgreSQL
  U->>W: Isi email dan password
  W->>A: POST /api/auth/sign-in/email
  A->>R: Cek rate limit (per IP dan endpoint)
  A->>D: Ambil user dan hash password
  A->>A: Verifikasi Argon2id
  alt Kredensial salah
    A->>A: hooks.after mencatat audit auth.login_failed
    A-->>W: 401 pesan generik (429 bila melewati batas)
  else Kredensial benar tetapi akun nonaktif atau dihapus
    A->>A: hooks.after mencatat audit auth.login_blocked
    A-->>W: 403 pesan generik, tanpa membedakan nonaktif dan dihapus
  else Kredensial benar dan 2FA aktif
    A-->>W: 200 twoFactorRedirect
    U->>W: Kode TOTP atau backup code
    W->>A: POST /api/auth/two-factor/verify-totp
    A->>D: Verifikasi kode (lockout bawaan plugin) dan buat sesi
    A->>A: hooks.after mencatat audit auth.login
    A-->>W: 200 cookie sesi
  else Creator Web belum mengaktifkan 2FA
    A-->>W: 200 sesi
    W->>W: Guard kebijakan 2FA memaksa setup 2FA sebelum halaman lain dapat dibuka
  else Peran lain tanpa 2FA (opsional)
    A-->>W: 200 sesi
    W->>W: Dashboard menampilkan anjuran mengaktifkan 2FA di Pengaturan
  end
```

### 9.2 Lupa password

```mermaid
sequenceDiagram
  autonumber
  actor U as Pengguna
  participant W as Web
  participant A as Better Auth
  participant Q as Antrean (Redis)
  participant K as Worker
  participant M as Gmail SMTP
  U->>W: Masukkan email
  W->>A: POST /api/auth/request-password-reset
  A->>A: Rate limit bawaan (per IP dan endpoint)
  A->>Q: sendResetPassword mengantre email reset-password (jika akun ada dan tidak dihapus)
  A-->>W: 200 pesan netral
  Q->>K: Ambil job
  K->>K: Render template Handlebars
  K->>M: Kirim email berisi tautan sekali pakai
  U->>W: Buka tautan, isi password baru
  W->>A: POST /api/auth/reset-password
  A->>A: Validasi token, kebijakan password (panjang, haveIBeenPwned)
  A->>A: Hash Argon2id, cabut semua sesi (revokeSessionsOnPasswordReset)
  A->>Q: onPasswordReset mengantre email password-changed
  A-->>W: 200 arahkan ke login
```

### 9.3 Undangan user lewat magic link

```mermaid
sequenceDiagram
  autonumber
  actor AD as Creator Web
  participant T as Server Actions (user, profile)
  participant A as Better Auth
  participant D as PostgreSQL
  participant Q as Antrean
  participant K as Worker
  participant M as Gmail SMTP
  actor N as Calon user
  AD->>T: inviteUser(nama, email, role, labs)
  T->>T: runAction: guard user:create (hanya Creator Web)
  T->>D: Cek email terdaftar, termasuk akun yang dihapus
  alt Email sudah terdaftar
    T-->>AD: status error, ERR_EMAIL_TAKEN (context is_deleted bila akun dihapus: gunakan Pulihkan)
  else Email baru
    T->>A: admin.createUser tanpa password (hooks.before: hanya creator_web)
    A->>D: Simpan user (email_verified = false)
    T->>D: Simpan user_lab_assignments
    T->>A: signInMagicLink (dipicu server)
    A->>Q: sendMagicLink mengantre email invitation
    A->>A: hooks.after mencatat audit user.invite
    T-->>AD: status success, akun MENUNGGU_AKTIVASI
  end
  Q->>K: Ambil job
  K->>M: Kirim email Handlebars
  N->>A: GET /api/auth/magic-link/verify
  A->>D: Validasi token ter-hash, tandai email terverifikasi, buat sesi
  A-->>N: Redirect ke /onboarding
  N->>T: setInitialPassword(password)
  T->>A: setPassword (server-only)
  N->>A: updateUser (profil) dan twoFactor.enable
  A-->>N: Akun aktif (2FA wajib bila Creator Web, opsional untuk peran lain)
```

### 9.4 Persetujuan peminjaman lab dengan deteksi bentrok

```mermaid
sequenceDiagram
  autonumber
  actor SL as Pengelola (CW, KP, KL, SL)
  participant T as Server Action booking
  participant S as Service
  participant D as PostgreSQL
  participant Q as Antrean
  SL->>T: approveBooking(id)
  T->>T: runAction: guard booking:approve, lab scope, validasi Zod
  T->>S: approve(actor, id)
  S->>D: BEGIN
  S->>D: Ambil booking FOR UPDATE, pastikan DIAJUKAN
  S->>S: Tandai self_approved bila pelaku sama dengan pencatat created_by (diizinkan)
  S->>D: UPDATE booking menjadi DISETUJUI, isi decided_by dan decided_at
  S->>D: INSERT lab_schedules source BOOKING
  alt Exclusion constraint 23P01 (bentrok)
    D-->>S: Error overlap
    S->>D: ROLLBACK
    S-->>T: AppError ERR_SCHEDULE_OVERLAP
    T-->>SL: status error, code 409
  else Berhasil
    S->>D: INSERT audit_logs booking.approve (pelaku = pemberi izin)
    S->>D: COMMIT
    S->>Q: Enqueue email keputusan
    S-->>T: booking DISETUJUI
    T->>T: updateTag schedule, bookings, dashboard
    T-->>SL: status success, DISETUJUI
  end
```

### 9.5 Peminjaman dan pengembalian alat

```mermaid
sequenceDiagram
  autonumber
  actor SL as Pengelola (CW, KP, KL, SL)
  participant T as Server Action loan
  participant S as Service
  participant D as PostgreSQL
  participant Q as Antrean
  SL->>T: releaseLoan(id, kondisi keluar)
  T->>S: release(actor, id, items)
  S->>D: BEGIN
  loop Setiap item
    S->>D: UPDATE assets stok WHERE quantity_available >= n
    alt Baris terpengaruh = 0
      S->>D: ROLLBACK
      S-->>SL: status error, ERR_STOCK_INSUFFICIENT
    end
  end
  S->>D: UPDATE loan DIPINJAM, simpan kondisi keluar
  S->>D: INSERT asset_histories LOANED dan audit
  S->>D: COMMIT
  S->>Q: Jadwalkan pengingat jatuh tempo
  S-->>SL: status success, DIPINJAM
  SL->>T: returnLoan(id, kondisi masuk)
  T->>S: return(actor, id, items)
  S->>D: BEGIN, kembalikan stok, simpan kondisi masuk
  S->>D: Jika kondisi memburuk, update kondisi aset dan histori
  S->>D: UPDATE loan DIKEMBALIKAN dan isi archived_at, audit, COMMIT
  S-->>SL: status success, DIKEMBALIKAN dan diarsipkan (tawarkan laporan kerusakan bila memburuk)
```

### 9.6 Laporan kerusakan publik

```mermaid
sequenceDiagram
  autonumber
  actor M as Murid
  participant W as Browser
  participant H as Route Handler publik
  participant C as Captcha
  participant R as Redis
  participant S as Service
  participant D as PostgreSQL
  participant X as SeaweedFS
  participant Q as Antrean
  M->>W: Isi form dan lampirkan foto
  W->>H: POST /api/v1/public/reports (multipart)
  H->>R: Rate limit per hash IP
  H->>C: Verifikasi token captcha
  H->>H: Validasi Zod, sanitasi teks, cek magic bytes foto
  H->>H: Kompres dan buang EXIF (sharp)
  H->>S: Cek kuota storage total (STORAGE_QUOTA_MB)
  H->>X: Simpan foto (bucket privat)
  H->>S: createReport(...)
  S->>D: Transaksi: nomor tiket, laporan BARU, lampiran, event, audit
  S->>Q: Enqueue email ke penanggung jawab lab
  H-->>W: 201 ticketNo dan statusToken
```

### 9.7 Upload dokumen (presigned POST) dengan kuota

```mermaid
sequenceDiagram
  autonumber
  actor U as Pengguna
  participant W as Browser
  participant T as Server Action storage
  participant D as PostgreSQL
  participant X as SeaweedFS
  U->>W: Pilih file
  W->>T: initUpload(nama, mime, ukuran)
  T->>T: Guard, whitelist tipe, batas ukuran per file (25 MB)
  T->>D: BEGIN dan kunci advisory kuota
  T->>D: Hitung SUM size_bytes status PENDING dan READY
  alt Pemakaian ditambah ukuran melebihi STORAGE_QUOTA_MB
    T->>D: ROLLBACK
    T-->>W: status error, ERR_QUOTA_EXCEEDED (code 413)
  else Masih muat
    T->>D: INSERT storage_objects status PENDING, COMMIT
    T-->>W: URL dan fields POST policy (10 menit, batas ukuran dan tipe di policy)
    W->>X: POST multipart langsung
    W->>T: confirmUpload(objectId)
    T->>X: HEAD (ukuran aktual) dan baca byte awal (magic bytes)
    alt Valid
      T->>D: storage_objects READY, INSERT documents, audit
      T-->>W: status success, dokumen
    else Tidak valid atau ukuran melebihi batas
      T->>X: Hapus objek
      T->>D: Tandai DELETED
      T-->>W: status error, ERR_MIME_MISMATCH, file ditolak
    end
  end
```

Kuota SeaweedFS (`s3.bucket.quota`) adalah lapis kedua: lunak dan tertunda, dijalankan berkala oleh `seaweedfs-init` (mode loop); keputusan otoritatif tetap di `initUpload` (ADR-20).

### 9.8 Penulisan audit

```mermaid
sequenceDiagram
  autonumber
  participant R as Server Action
  participant S as Service
  participant D as PostgreSQL
  R->>S: command(actor, data) setelah runAction
  S->>D: BEGIN
  S->>D: Ambil data sebelum
  S->>D: Mutasi data
  S->>S: audit.record(tx, aksi, entitas, sebelum, sesudah) dengan redaksi
  S->>D: INSERT audit_logs
  S->>D: COMMIT
  Note over S,D: Gagal menulis audit membatalkan mutasi (konsisten)
```

### 9.9 Pengumpul metrik server

```mermaid
sequenceDiagram
  autonumber
  participant K as Worker (terjadwal tiap 1 menit)
  participant SI as systeminformation
  participant H as Health probes
  participant R as Redis
  participant D as PostgreSQL
  K->>SI: Baca CPU, RAM, disk, load, uptime
  K->>H: Cek Postgres, Redis, SeaweedFS, SMTP, antrean
  K->>R: Simpan nilai terbaru (TTL singkat)
  K->>D: INSERT server_metric_snapshots tiap 5 menit
  K->>D: Hitung pemakaian kuota storage untuk dashboard
  K->>K: Bandingkan ambang
  alt Melewati ambang berturut-turut
    K->>K: Enqueue email system-alert (dengan debounce)
  end
```

### 9.10 Diagram aktivitas: siklus status

```mermaid
stateDiagram-v2
  [*] --> DIAJUKAN
  DIAJUKAN --> DISETUJUI: setujui (tanpa bentrok)
  DIAJUKAN --> DITOLAK: tolak + alasan
  DIAJUKAN --> DIBATALKAN: batalkan / kedaluwarsa
  DISETUJUI --> DIBATALKAN: batalkan (blok dilepas)
  DISETUJUI --> BERLANGSUNG: waktu mulai tiba
  DISETUJUI --> SELESAI: pengelola menandai selesai
  BERLANGSUNG --> SELESAI: waktu selesai atau ditandai pengelola
  DITOLAK --> ARSIP: archived_at diisi otomatis
  DIBATALKAN --> ARSIP: archived_at diisi otomatis
  SELESAI --> ARSIP: archived_at diisi otomatis
  ARSIP --> [*]
```

`ARSIP` bukan nilai status: ia menandai baris yang `archived_at`-nya terisi pada transaksi yang sama dengan perpindahan ke status akhir. Baris arsip tidak tampil di tabel utama (tab Arsip, read-only) dan tidak dapat diubah.

```mermaid
stateDiagram-v2
  [*] --> BARU
  BARU --> DIVERIFIKASI: verifikasi valid
  BARU --> DITOLAK: tolak + catatan
  DIVERIFIKASI --> DITANGANI: mulai penanganan
  DITANGANI --> SELESAI: selesai + catatan
  DITOLAK --> [*]
  SELESAI --> [*]
```

```mermaid
stateDiagram-v2
  [*] --> DIAJUKAN
  DIAJUKAN --> DISETUJUI
  DIAJUKAN --> DITOLAK
  DIAJUKAN --> DIBATALKAN
  DISETUJUI --> DIPINJAM: serah terima
  DISETUJUI --> DIBATALKAN
  DIPINJAM --> DIKEMBALIKAN: pengembalian
  DIPINJAM --> DIPINJAM: pengingat, status terlambat diturunkan dari due_at
  DIKEMBALIKAN --> ARSIP: archived_at diisi otomatis
  DITOLAK --> ARSIP: archived_at diisi otomatis
  DIBATALKAN --> ARSIP: archived_at diisi otomatis
  ARSIP --> [*]
```

### 9.11 Pola mutasi dan baca (berlapis)

```mermaid
sequenceDiagram
  autonumber
  actor U as Pengguna
  participant C as Client Component
  participant A as Server Action
  participant G as Guard bersama
  participant S as Service
  participant D as PostgreSQL
  participant RD as Redis
  participant R as REST GET api v1
  U->>C: Isi form dan kirim
  C->>A: createLab(values)
  A->>G: getActor, 2FA, permission, lab scope
  G-->>A: ActorContext atau AppError
  A->>A: Validasi Zod strict dan deadline M_STD
  A->>S: labService.create(actor, data)
  S->>D: Transaksi: mutasi dan audit
  D-->>S: commit
  S-->>A: hasil
  A->>RD: invalidateTags: naikkan versi cv dan tagclock
  A->>A: updateTag lab-list
  A-->>C: ActionResult success, invalidated_tags
  C->>C: toast, router.refresh, invalidateQueries dari registri tag ke query key
  C->>R: GET api v1 labs dengan If-None-Match
  R->>G: getActor (guard yang sama)
  R->>RD: baca versi tag (ETag tidak cocok karena versi naik)
  R->>S: labQueries.list(actor)
  S-->>R: data terbaru
  R-->>C: 200 dengan ETag baru
```

Pembacaan berikutnya yang tidak tersentuh mutasi menerima `304 Not Modified` tanpa isi dan klien memakai salinan lokalnya. Alur ETag/304 lengkap ada di `06_CACHING_PERFORMANCE.md` Bagian 3 dan 8.

### 9.12 Soft delete dan pemulihan user (hanya Creator Web)

```mermaid
sequenceDiagram
  autonumber
  actor CW as Creator Web
  participant T as Server Actions user
  participant A as Better Auth
  participant D as PostgreSQL
  participant Q as Antrean
  participant K as Worker
  participant M as Gmail SMTP
  actor U as User yang dihapus
  CW->>T: deleteUser(id, konfirmasi email)
  T->>T: runAction: guard user:delete, tolak bila target Creator Web atau diri sendiri
  T->>D: BEGIN
  T->>D: UPDATE users deleted_at diisi, banned true, ban_reason DELETED
  T->>A: revokeUserSessions
  T->>D: INSERT audit_logs user.delete (soft true), COMMIT
  T-->>CW: status success, user pindah ke tab Dihapus
  Note over T,D: admin.removeUser diblokir di hooks.before dan trigger DB menolak DELETE pada users
  CW->>T: restoreUser(id)
  T->>T: runAction: guard user:restore (hanya Creator Web)
  T->>D: BEGIN
  T->>D: UPDATE users deleted_at NULL, restored_at diisi, banned false, email_verified false
  T->>D: Kosongkan hash password credential (assignment lab tidak dipulihkan)
  T->>D: INSERT audit_logs user.restore, COMMIT
  T->>A: signInMagicLink (dipicu server)
  A->>Q: sendMagicLink mengantre email account-recovery
  A->>A: hooks.after mencatat audit user.recovery_link_sent
  T-->>CW: status success, akun MENUNGGU_AKTIVASI
  Q->>K: Ambil job
  K->>M: Kirim email Handlebars
  U->>A: GET /api/auth/magic-link/verify
  A->>D: Validasi token ter-hash, email terverifikasi, buat sesi
  A-->>U: Redirect ke /onboarding (mode pemulihan)
  U->>T: setInitialPassword(password)
  T->>A: setPassword (server-only)
  A-->>U: Akun aktif, Kaprog langsung melihat semua lab, Staf/Kepala Lab kosong sampai Creator Web menetapkan ulang assignment lab
```

Hal yang perlu dibuktikan saat implementasi: kompatibilitas `setPassword` setelah hash password dikosongkan, dan apakah login lewat magic link melewati 2FA (Lampiran H).

### 9.13 Peminjaman atas nama, tandai selesai, dan arsip

```mermaid
sequenceDiagram
  autonumber
  actor P as Pengelola (CW, KP, KL, SL)
  participant T as Server Action booking
  participant S as Service
  participant D as PostgreSQL
  participant Q as Antrean
  P->>T: createBooking(lab, waktu, borrower, approve_immediately)
  T->>T: runAction: guard booking:create-on-behalf, lab scope, validasi Zod
  T->>S: create(actor, data)
  S->>D: BEGIN dan INSERT lab_bookings (created_by, borrower_type, borrower_name, borrower_class)
  alt Langsung disetujui
    S->>D: UPDATE DISETUJUI dengan decided_by sama dengan pelaku dan INSERT lab_schedules BOOKING
    S->>D: INSERT audit booking.create dan booking.approve (direct_approval)
  else Menunggu persetujuan
    S->>D: INSERT audit booking.create
  end
  S->>D: COMMIT (bentrok 23P01: ROLLBACK dan ERR_SCHEDULE_OVERLAP)
  S->>Q: Enqueue email ke penanggung jawab lab lain bila DIAJUKAN (peminjam tanpa akun tidak diemail)
  S-->>P: status success
  P->>T: completeBooking(id)
  T->>T: runAction: guard booking:complete, lab scope
  T->>S: complete(actor, id)
  S->>D: BEGIN, ambil FOR UPDATE, pastikan DISETUJUI atau BERLANGSUNG
  S->>D: UPDATE SELESAI, isi completed_by, completed_at, archived_at
  S->>D: INSERT audit booking.complete, COMMIT
  T->>T: updateTag bookings, schedule, dashboard
  T-->>P: status success, baris pindah ke tab Arsip
```

Peminjaman alat memakai pola yang sama (`createLoan`, `updateLoan`); "selesai" untuk alat adalah `returnLoan` yang mengisi `archived_at` pada transaksi pengembalian (Bagian 9.5).

---

## 10. Authentication & Authorization

Prinsip: **Better Auth adalah fondasi** untuk identitas, kredensial, sesi, 2FA, role, dan siklus hidup akun. Kustomisasi hanya lewat titik ekstensi resmi (hook, `additionalFields`, `password.hash/verify`, callback email, `rateLimit.customRules`, access control). Aplikasi **tidak menulis** ke tabel auth lewat Prisma (hanya membaca). Daftar temuan dan alasan ada di `04_AUDIT.md`.

### 10.1 Konfigurasi Better Auth

| Aspek | Keputusan |
| --- | --- |
| Metode | Email + password; **pendaftaran publik dimatikan** (`disableSignUp`); akun dibuat admin lewat `admin.createUser` atau seed |
| Adapter | Prisma (PostgreSQL); skema dibangkitkan `npx auth@latest generate` lalu `prisma migrate` |
| Plugin | `admin` (role, access control, ban, manajemen user; seluruh `/admin/*` hanya untuk Creator Web), `twoFactor`, `magicLink` (undangan), `haveIBeenPwned`, `captcha` (opsional), `nextCookies` (paling akhir) |
| Hash password | **Argon2id** lewat `emailAndPassword.password.hash/verify` (titik ekstensi resmi); parameter awal: memori 19 MiB, iterasi 2, paralelisme 1 (patokan minimum OWASP) [USULAN, sesuaikan dengan kapasitas server] |
| 2FA | Plugin `twoFactor` (aplikasi authenticator TOTP + backup code, ditambah password sebagai faktor pertama); secret dan backup code disimpan dan dienkripsi plugin; `issuer` = nama aplikasi [VERIFIKASI]. **Wajib hanya untuk Creator Web** (`TWO_FACTOR_REQUIRED_ROLES = ['creator_web']`); opsional untuk peran lain dan diaktifkan sendiri di Pengaturan → Keamanan |
| Magic link | Plugin `magicLink`: `expiresIn` 48 jam [USULAN], `storeToken: "hashed"`, `disableSignUp: true`; hanya dipicu dari server (endpoint publik diblokir hook) |
| Sesi | Cookie `httpOnly`, `secure`, `sameSite=lax`; 7 hari dengan pembaruan saat aktif [USULAN]; cookie cache pendek (60 detik); sesi tersimpan di database; Redis sebagai `secondaryStorage` [VERIFIKASI opsi penyimpanan sesi] |
| Rate limit | `rateLimit` bawaan dengan `customRules` per endpoint dan `storage: "secondary-storage"` (Redis); lockout verifikasi 2FA bawaan plugin |
| Alamat IP | `advanced.ipAddress.ipAddressHeaders` mengikuti header dari Caddy; **wajib** agar rate limit tidak dibagi satu IP proxy [VERIFIKASI nama opsi] |
| Origin | `baseURL` dan `trustedOrigins` = `APP_URL`; pemeriksaan origin bawaan untuk `/api/auth/*` |
| Email | Callback `sendResetPassword`, `sendMagicLink`, `onPasswordReset` hanya **mengantre** email lewat `MailProvider`; tidak ada pengiriman sinkron |
| ID | `advanced.database.generateId` memakai UUID v7 |
| Next.js | `nextCookies()` paling akhir (agar cookie sesi dapat ditulis dari Server Action); `auth.api.getSession({ headers })` di server; `proxy.ts` hanya memeriksa keberadaan cookie |

Kontrak konfigurasi (pola, bukan salinan final; cek nama opsi ke dokumentasi versi yang terpasang):

```ts
// src/lib/auth/auth.ts (kontrak)
export const auth = betterAuth({
  appName: 'SIMLAB TKJ',
  baseURL: env.BETTER_AUTH_URL,
  trustedOrigins: [env.APP_URL],
  database: prismaAdapter(prisma, { provider: 'postgresql' }),
  secondaryStorage: redisSecondaryStorage,           // @better-auth/redis-storage [VERIFIKASI]

  emailAndPassword: {
    enabled: true,
    disableSignUp: true,                             // akun via admin.createUser / seed
    minPasswordLength: 12,
    password: { hash: argon2idHash, verify: argon2idVerify },
    resetPasswordTokenExpiresIn: 60 * 60,            // [USULAN]
    revokeSessionsOnPasswordReset: true,
    sendResetPassword: async ({ user, url }) => enqueueEmail('reset-password', user, { url }),
    onPasswordReset: async ({ user }) => enqueueEmail('password-changed', user, {}),
  },

  user: {
    additionalFields: {
      phone:         { type: 'string',  required: false },
      position:      { type: 'string',  required: false },
      employeeNo:    { type: 'string',  required: false },
      isSystemOwner: { type: 'boolean', required: false, defaultValue: false, input: false },
      deletedAt:     { type: 'date',    required: false, input: false },   // soft delete (ADR-21)
      restoredAt:    { type: 'date',    required: false, input: false },   // penanda pemulihan akun
    },
  },

  session: {
    expiresIn: 60 * 60 * 24 * 7,
    updateAge: 60 * 60 * 24,
    cookieCache: { enabled: true, maxAge: 60 },      // pendek agar perubahan role cepat berlaku
  },

  rateLimit: {
    enabled: true,
    storage: 'secondary-storage',
    customRules: {                                   // window dalam detik [USULAN]
      '/sign-in/email':                 { window: 900,  max: 5 },
      '/request-password-reset':        { window: 3600, max: 3 },
      '/two-factor/verify-totp':        { window: 300,  max: 5 },
      '/two-factor/verify-backup-code': { window: 300,  max: 5 },
      '/magic-link/verify':             { window: 3600, max: 10 },
    },
  },

  advanced: {
    useSecureCookies: true,
    cookiePrefix: 'simlab',                                  // kuki: __Secure-simlab.session_token dan __Secure-simlab.two_factor (09_openapi.json) [VERIFIKASI nama kuki]
    ipAddress: { ipAddressHeaders: [env.AUTH_IP_HEADER] },   // di belakang Caddy [VERIFIKASI]
    database: { generateId: () => uuidv7() },
  },

  hooks: {
    before: createAuthMiddleware(authPolicyBefore),  // /admin/* hanya Creator Web; blok endpoint yang dimatikan (Bagian 10.4)
    after:  createAuthMiddleware(authAuditAfter),    // audit; cabut sesi setelah set-role (Bagian 10.7)
  },
  databaseHooks: {
    user: {
      update: { before: protectSystemOwner },        // lapis kedua: berlaku untuk semua jalur tulis (termasuk deletedAt Creator Web)
      delete: { before: forbidUserHardDelete },      // user tidak pernah dihapus fisik (ADR-21)
    },
  },

  plugins: [
    admin({ ac, roles, defaultRole: 'staf_lab',     // pengaman: akun selalu dibuat dengan role eksplisit; tanpa assignment lab = tanpa akses data [VERIFIKASI opsi adminRoles]
      bannedUserMessage: 'Akun tidak dapat digunakan. Hubungi administrator.' }),   // generik; sama untuk nonaktif dan dihapus [VERIFIKASI nama opsi]
    twoFactor({ issuer: 'SIMLAB TKJ' }),
    magicLink({
      expiresIn: 60 * 60 * 48,                       // [USULAN]
      storeToken: 'hashed',
      disableSignUp: true,
      sendMagicLink: async ({ email, url }) => enqueueInvitationEmail(email, url),
    }),
    haveIBeenPwned({ enabled: env.HIBP_ENABLED }),
    // captcha({ provider: 'cloudflare-turnstile', secretKey: env.TURNSTILE_SECRET_KEY }),  // [OPEN]
    nextCookies(),                                   // wajib plugin terakhir
  ],
});
```

#### Fitur yang dimatikan eksplisit

| Fitur | Cara | Alasan |
| --- | --- | --- |
| Pendaftaran publik | `emailAndPassword.disableSignUp`, `magicLink.disableSignUp` | Akun hanya dibuat admin |
| Login magic link publik | Hook menolak `/sign-in/magic-link` bila `ctx.request` ada (panggilan HTTP); panggilan server tetap berjalan | Magic link hanya untuk aktivasi akun |
| Impersonasi dan `set-user-password` admin | Tidak diberikan ke role mana pun; hook menolak dari HTTP | Risiko penyalahgunaan; reset password lewat alur lupa password |
| Login sosial dan account linking | Tanpa provider; `accountLinking.enabled: false` | Tidak dibutuhkan |
| Ganti email mandiri dan hapus akun mandiri | `user.changeEmail`, `user.deleteUser` tetap default (mati) | Email adalah identitas; hapus (soft) hanya lewat Server Action `deleteUser` oleh Creator Web |
| Hapus permanen user (`/admin/remove-user`) | Hook menolak semua pemanggil (`ERR_HARD_DELETE_FORBIDDEN`); `databaseHooks.user.delete.before` dan trigger DB `forbid_user_hard_delete` sebagai lapis berikutnya | Log dan riwayat tidak boleh terputus (ADR-21) |

### 10.2 Model otorisasi: access control Better Auth × lab scope

```text
Akses  =  Role + Permission (apa yang boleh, access control Better Auth)  ×  Lab scope (di lab mana)
```

| Elemen | Sumber | Catatan |
| --- | --- | --- |
| Role | `users.role` (plugin `admin`): `creator_web`, `kaprog`, `kepala_lab_tik`, `staf_lab` (tidak ada role Peminjam: guru dan murid tidak memiliki akun) | Satu role per user; nilai tetap |
| Permission | `createAccessControl` + `newRole` di `src/config/permissions.ts` | Berada di memori; tidak ada tabel; diperiksa dengan `userHasPermission` / `authorize` role [VERIFIKASI signature] |
| Lab scope | `creator_web` dan `kaprog` → ALL; `kepala_lab_tik` dan `staf_lab` → `user_lab_assignments` aktif (tanpa assignment aktif = `labIds` kosong = tanpa akses data lab) | Cache Redis `scope:user:{userId}` (TTL 5 menit, invalidasi saat assign/cabut) |
| Sesi dan status akun | Better Auth (`banned` ditolak oleh plugin `admin`); user dihapus = `banned` + `deleted_at` terisi | Cookie cache 60 detik; perubahan role mencabut sesi target |

Definisi access control (kontrak):

```ts
// src/config/permissions.ts (kontrak)
import { createAccessControl } from 'better-auth/plugins/access';
import { defaultStatements, adminAc } from 'better-auth/plugins/admin/access';

export const statements = {
  ...defaultStatements,                    // user, session (bawaan plugin admin)
  user:          [...defaultStatements.user, 'restore'],   // 'restore' kustom: pulihkan user (hanya Creator Web)
  dashboard:     ['view', 'view-server'],
  lab:           ['read', 'create', 'update', 'archive', 'delete'],
  asset:         ['read', 'create', 'update', 'delete', 'import', 'export', 'move'],
  booking:       ['read', 'create-on-behalf', 'approve', 'update', 'complete', 'cancel'],
  loan:          ['read', 'create-on-behalf', 'approve', 'update', 'release', 'return', 'cancel'],
  // ... resource lain mengikuti Lampiran B
  lab_assignment: ['manage'],               // kustom
  user_security:  ['reset-2fa'],            // kustom
} as const;

export const ac = createAccessControl(statements);
export const roles = {
  creator_web:    ac.newRole({ /* semua pernyataan */ }),
  kaprog:         ac.newRole({ /* sesuai Lampiran B; tanpa user, session, lab_assignment, user_security, dan lab create/update/archive/delete (hanya lab:read) */ }),
  kepala_lab_tik: ac.newRole({ /* setingkat kaprog pada resource berbasis lab (dibatasi lab scope); tanpa dashboard:view-server, storage:view-usage, category:manage, settings:update-operational [ASUMSI] */ }),
  staf_lab:       ac.newRole({ /* sesuai Lampiran B */ }),
};
```

Tidak ada role Peminjam, sehingga permission `*:read-own`, `*:create` (pengajuan sendiri), `*:cancel-own`, `dashboard:view-own`, dan `asset:read-availability` tidak ada; semua peminjaman memakai `create-on-behalf`. Notasi `resource:action` pada dokumen ini sama persis dengan pernyataan di atas (`asset:update` → `asset: ['update']`, `user:set-role` → `user: ['set-role']`); semua nama aksi memakai tanda hubung. Perubahan role/permission dilakukan lewat kode dan rilis (tanpa editor di UI pada rilis 1.0).

### 10.3 Guard terpusat: satu implementasi, beberapa adaptor

Aturan akses ditulis **sekali** di `src/services/access/guards.ts`. Server Action, rute REST (`defineRoute`), guard halaman, dan Route Handler khusus hanyalah adaptor tipis yang memanggil fungsi yang sama dan menerjemahkan hasilnya ke bentuk masing-masing (`ActionResult`, amplop galat REST dengan status HTTP, `redirect`/`notFound`).

```ts
// src/services/access/guards.ts (kontrak): satu-satunya implementasi aturan akses
export async function getActor(h: Headers): Promise<ActorContext>;       // auth.api.getSession + lab scope (cache Redis); ERR_SESSION_INVALID (401) bila kosong
export function assertTwoFactorPolicy(actor: ActorContext): void;        // ERR_TWO_FACTOR_REQUIRED (403) bila peran ada di TWO_FACTOR_REQUIRED_ROLES (hanya Creator Web) dan 2FA belum aktif
export async function assertPermission(actor: ActorContext, resource: Resource, action: string): Promise<void>;  // access control Better Auth
export function assertLabInScope(actor: ActorContext, labId?: string): void;       // ERR_NOT_FOUND (404) bila di luar scope
export function assertSystemOwner(actor: ActorContext): void;                      // hanya Creator Web
```

**Adaptor 1: Server Action (`runAction`).** Semua mutasi dari UI.

```ts
// src/actions/_shared/run-action.ts (kontrak). Berkas helper, bukan berkas 'use server'
export async function runAction<TIn, TOut>(
  spec: {
    name: string;                                          // 'lab.create' (log dan konteks error)
    schema: ZodType<TIn>;                                  // z.strictObject()
    permission?: [Resource, string];
    labId?: (input: TIn) => string | undefined;            // bila input membawa labId: diperiksa terhadap actor.scope
    systemOwnerOnly?: boolean;
    allowWithoutTwoFactor?: boolean;                       // hanya aksi setup 2FA, profil, keluar
    rateLimit?: RateLimitPolicy;
    timeout?: 'M_STD' | 'M_HEAVY' | 'SIGN' | 'AUTH';        // kelas timeout (bawaan M_STD); deadline merambat ke service dan DB
    idempotent?: boolean;                                  // wajib bila aksi dapat diulang; membaca idempotency_key dari input
    invalidates?: (result: TOut, input: TIn) => string[];  // tag dari config/cache-tags.ts; dinaikkan lewat invalidateTags() setelah commit
  },
  input: unknown,
  handler: (ctx: { actor: ActorContext; data: TIn }) => Promise<TOut>,
): Promise<ActionResult<TOut>>;
```

Urutan di dalam `runAction` (v1.6; ringkasannya juga di `07_API_STANDARD.md` Bagian 10.2):

1. Buat `request_id` (`req-<UUID v4>`) dan **deadline** sesuai kelas `timeout`.
2. `getActor(await headers())`, lalu `assertTwoFactorPolicy` (kecuali `allowWithoutTwoFactor`).
3. `assertPermission` (dan `assertSystemOwner` bila `systemOwnerOnly`).
4. Validasi Zod (`z.strictObject()`); gagal → 422 `ERR_VALIDATION_FAILED` dengan `errors[]` (`field`, `rule`, `message`) lewat `zodIssueToErrorItems(issue, input)` (07 Bagian 5.3.1).
5. `assertLabInScope` untuk `lab_id` dari input.
6. Rate limit (`rate-limiter-flexible`) bila `rateLimit` diisi (kunci pengguna atau email target).
7. Idempotensi bila `idempotent`: kunci sama dan isi sama → hasil semula; isi berbeda → 409 `ERR_IDEMPOTENCY_KEY_REUSED`; hasil semula dikembalikan dengan `request_id` dan `timestamp` baru.
8. Jalankan `handler` (service; transaksi, `SET LOCAL statement_timeout` = sisa deadline minus 3 detik, mutasi, dan audit ada di dalam service).
9. Setelah **commit** dan **sebelum hasil dikembalikan**, `invalidateTags(invalidates(result, input), 'action')`: menaikkan versi tag Redis, mencatat `tagclock`, memanggil `updateTag` untuk cache komponen [VERIFIKASI nama API], dan mengembalikan daftar tag.
10. Enqueue email/job (setelah commit), lalu kembalikan amplop sukses lewat `buildSuccess` (`message` tetap per aksi, `request_id`, `timestamp` baru, `data`) ditambah `invalidated_tags` dan `redirect_to`.

Penanganan error: `AppError` dipetakan ke amplop error lewat `buildError(error_code, { errors })` (`code` = status HTTP dari katalog; transport tetap 200); `ZodError` menjadi 422 `ERR_VALIDATION_FAILED`; error kontrol alur Next.js (`redirect`, `notFound`) dilempar ulang dan tidak ditelan (mis. lewat `unstable_rethrow` [VERIFIKASI]); error lain dikirim ke Sentry dan dikembalikan sebagai 500 `ERR_INTERNAL_SERVER_ERROR` dengan pesan generik (blok `debug` hanya pada development).

**Adaptor 2: rute REST (`defineRoute`).** Semua pembacaan klien dan rute HTTP khusus. Kontrak lengkap di `07_API_STANDARD.md` Bagian 10.1.

```ts
// src/lib/api/define-route.ts (kontrak): hanya membungkus guards.ts
export const GET = defineRoute({
  id: 'assets.list',                                  // kunci registri: OpenAPI, cache, timeout, anggaran query
  method: 'GET',
  query: assetListQuerySchema,                        // Zod strict
  permission: ['asset', 'read'],                      // assertPermission; labId di query diperiksa terhadap actor.scope
  cache: { class: 'LISTP', tags: ({ actor, query }) => tagsForAssets(actor, query.labId) },
  timeout: 'Q_LIST',
  handler: ({ actor, query, signal }) => assetQueries.list(actor, query, { signal }),   // hanya memanggil service
});
// Pemeriksaan ETag/If-None-Match (304) dilakukan SETELAH getActor, 2FA, permission, dan lab scope lulus.
// Rute khusus Creator Web memakai systemOwnerOnly: true; rute publik (form laporan, health) memakai rate limit dan captcha.
```

**Adaptor 3: halaman dan layout (Server Component).**

```ts
// src/services/access/page-guard.ts (kontrak)
export async function requirePage(opts?: { permission?: [Resource, string] }): Promise<ActorContext>;
// tanpa sesi: redirect('/login'); 2FA wajib belum aktif: redirect ke halaman setup 2FA; tanpa permission: notFound()
```

**Adaptor 4: Route Handler khusus** (berkas, ekspor, SSE): tetap lewat `defineRoute` bila berupa `GET` sesi; rute publik dan penerima job memakai variannya (tanpa sesi, dengan captcha/rate limit/signature). Semuanya memanggil `getActor`/`assertPermission` yang sama bila berlaku dan memetakan `AppError` ke amplop galat dengan status HTTP.

`assertTwoFactorPolicy` membaca `actor.twoFactorEnabled` (dari sesi Better Auth) dan, untuk peran yang ada di `TWO_FACTOR_REQUIRED_ROLES` (hanya Creator Web) yang belum mengaktifkan 2FA, hanya mengizinkan rute setup 2FA, profil, dan keluar. Peran lain tidak dibatasi; mereka melihat anjuran mengaktifkan 2FA. Pengguna `banned` sudah ditolak oleh Better Auth sehingga tidak ada guard "aktif" tambahan. Layout `(dashboard)` dan `proxy.ts` **bukan** pengganti guard di action: pemanggilan Server Action langsung tidak melewati layout.

Prinsip penolakan: jika objek ada tetapi di luar lab scope → `ERR_NOT_FOUND`; jika objek tidak dikenal permission-nya → `ERR_FORBIDDEN`. Semua penolakan dicatat dengan `result = FAILED` (rate terbatas agar log tidak banjir).

### 10.4 Aturan akun dan hierarki (ditegakkan di hook Better Auth)

Endpoint admin Better Auth (`/api/auth/admin/*`) dapat dipanggil langsung oleh klien yang berizin. Karena itu aturan hubungan aktor-target **tidak** diletakkan di Server Action atau rute REST, melainkan di `hooks.before` dan `databaseHooks` sehingga berlaku untuk semua jalur (UI, HTTP langsung, panggilan server).

Sejak v1.3 hierarkinya sederhana: **hanya Creator Web yang boleh memanggil `/admin/*`**. Kaprog dan peran lain tidak memiliki permission `user:*`, sehingga aturan "Kaprog hanya mengelola peran tertentu" (v1.2) dihapus.

```ts
// src/lib/auth/policy.ts (kontrak)
export function assertCanManageTarget(actor: ActorContext, target: TargetUser, change: Change) {
  if (change.kind === 'REMOVE') throw forbidden('ERR_HARD_DELETE_FORBIDDEN');          // hapus permanen: semua pemanggil
  if (actor.roleKey !== 'creator_web') throw forbidden('ERR_ADMIN_ENDPOINT_FORBIDDEN'); // semua /admin/*
  if (target.isSystemOwner) throw forbidden('ERR_PROTECTED_ACCOUNT');                  // semua aksi atas akun Creator Web
  if (actor.userId === target.id && change.kind === 'SET_ROLE') throw forbidden('ERR_SELF_ACTION_FORBIDDEN');
}

// src/lib/auth/hooks.ts (kontrak)
export const authPolicyBefore = async (ctx: AuthContext) => {
  if (ctx.path === '/sign-in/magic-link' && ctx.request) throw new APIError('NOT_FOUND');   // hanya server
  if (ctx.path.startsWith('/admin/')) {
    const actor  = await getHookActor(ctx);              // sesi aktor di hook [VERIFIKASI]
    const target = await loadTarget(ctx);                // dari body.userId atau body.email
    assertCanManageTarget(actor, target, describeChange(ctx));   // /admin/remove-user menjadi REMOVE
  }
};
```

Panggilan dari server (Server Action `inviteUser`, `deleteUser`, `restoreUser`) tidak membawa `ctx.request`; guard `runAction` (`user:*`, hanya Creator Web) menjadi pagar untuk jalur itu, dan `databaseHooks`/trigger menjadi lapis berikutnya.

| Aturan | Penegakan berlapis |
| --- | --- |
| Manajemen user hanya oleh Creator Web | Permission `user:*`, `lab_assignment:manage`, `user_security:*`, `session:*` hanya pada role `creator_web` + hook `ERR_ADMIN_ENDPOINT_FORBIDDEN` + guard `runAction` + tes T-27 |
| Creator Web tidak dapat diubah/dihapus/dinonaktifkan | `hooks.before` (`ERR_PROTECTED_ACCOUNT`) + `databaseHooks.user.update.before` + trigger DB `protect_system_owner` (mencakup `deleted_at`) + tes T-03 dan T-21 |
| Creator Web tidak mengubah role sendiri | `ERR_SELF_ACTION_FORBIDDEN` di hook |
| User tidak pernah dihapus fisik | `hooks.before` (`ERR_HARD_DELETE_FORBIDDEN`) + `databaseHooks.user.delete.before` + trigger DB `forbid_user_hard_delete` + FK `RESTRICT` pada kolom aktor/keputusan |
| Perubahan role, penonaktifan, atau penghapusan mencabut sesi target | `hooks.after` pada `/admin/set-role`; `banUser` mencabut sesi otomatis; `deleteUser` memanggil pencabutan sesi |
| Lab scope user diperbarui | Setelah assign/cabut atau pemulihan, invalidasi cache `scope:user` |

Endpoint admin dan siapa yang boleh memanggilnya (nama jalur mengikuti Better Auth [VERIFIKASI]):

| Endpoint | Creator Web | Lainnya (termasuk Kaprog) |
| --- | --- | --- |
| `create-user` | ✓ (semua role selain `creator_web`) | — |
| `list-users`, `get-user` | ✓ | — |
| `update-user` | ✓ (bukan akun Creator Web) | — |
| `set-role` | ✓ (bukan atas diri sendiri) | — |
| `ban-user`, `unban-user` | ✓ (bukan akun Creator Web; `unban` atas user dihapus ditolak, gunakan `restoreUser`) | — |
| `remove-user` | **Ditolak untuk semua** (`ERR_HARD_DELETE_FORBIDDEN`) | — |
| `list-user-sessions`, `revoke-user-session(s)` | ✓ | — |
| `impersonate-user`, `set-user-password` | — | — |

### 10.5 Proteksi rute vs proteksi data

| Lapisan | Peran | Catatan |
| --- | --- | --- |
| `proxy.ts` | Pengalihan cepat: tanpa cookie sesi → `/login`; menambahkan header/nonce | **Optimistic**: hanya mengecek keberadaan cookie (`getSessionCookie`), bukan validitas; tidak boleh dijadikan satu-satunya kontrol |
| Layout `(dashboard)` | Validasi sesi penuh di server (`auth.api.getSession`) sebelum render; menyaring menu berdasarkan permission | Menghindari kilasan konten |
| Server Action (`runAction`) | Kontrol akses untuk semua mutasi | Wajib pada setiap action; Server Action adalah endpoint POST yang dapat dipanggil langsung, jadi layout dan `proxy.ts` bukan pengganti |
| Rute REST (`defineRoute`) | Kontrol akses untuk pembacaan klien; ETag/304 hanya setelah semua pemeriksaan lulus | Wajib pada setiap rute kecuali rute publik yang sengaja (form laporan, health) |
| Server Component / `*-queries` | Pembacaan awal halaman: panggil `getActor` atau `requirePage`, teruskan `scope` ke repository | Jangan membaca data hanya karena layout sudah memeriksa sesi |
| Hook Better Auth | `/admin/*` hanya Creator Web; blok hapus permanen | Berlaku juga untuk panggilan HTTP langsung |
| Repository | Filter lab scope | Lapis terakhir |
| Database | Trigger dan constraint | Pengaman bila ada bug aplikasi |

### 10.6 Alur undangan, aktivasi, soft delete, dan pemulihan akun

Seluruh alur ini hanya dapat dijalankan Creator Web.

1. **Undang** (`inviteUser`, Server Action di `user-actions.ts`): `runAction` memeriksa izin `user:create` dan validasi Zod → cek email terdaftar, **termasuk akun yang dihapus** (bila ada: 409 `ERR_EMAIL_TAKEN`, dan untuk akun dihapus `errors[0].context.is_deleted = true` dengan petunjuk "Pulihkan dari tab Dihapus") → `auth.api.createUser` tanpa password → simpan `user_lab_assignments` (transaksi Prisma) → `auth.api.signInMagicLink` (dipicu server; `callbackURL` = `/onboarding`) → callback `sendMagicLink` mengantre email `invitation`; audit `user.invite`. Tidak ada kompensasi hapus fisik: bila langkah setelah `createUser` gagal, user tetap ada berstatus Menunggu aktivasi dan Creator Web dapat mengirim ulang undangan (langkah 4) atau menghapusnya (langkah 5).
2. **Buka tautan**: `/api/auth/magic-link/verify` memvalidasi token ter-hash, menandai `email_verified = true`, membuat sesi, dan mengalihkan ke `/onboarding`.
3. **Onboarding** (dijaga oleh layout): (a) atur password lewat Server Action `setInitialPassword` (`profile-actions.ts`) → `auth.api.setPassword` (server-only); (b) lengkapi profil lewat `authClient.updateUser`; (c) aktifkan 2FA lewat `twoFactor.enable` → pindai QR → `verifyTotp` → tampilkan backup code sekali. Langkah (c) **wajib hanya untuk Creator Web** (guard kebijakan 2FA); untuk peran lain langkah ini dapat dilewati dan dilakukan kemudian di Pengaturan → Keamanan.
4. **Kirim ulang** (`resendInvite`, Server Action): hanya bila `email_verified = false` dan `deleted_at IS NULL`; batas 5 kali per hari per email (rate-limiter-flexible) → ulangi `signInMagicLink`. Template email dipilih dari status akun: `account-recovery` bila `restored_at IS NOT NULL`, selain itu `invitation`.
5. **Hapus user (soft delete)** (`deleteUser`, Server Action; berlaku untuk user aktif maupun yang belum diaktifkan): `runAction` memeriksa `user:delete` dan konfirmasi email → tolak bila target Creator Web atau diri sendiri → transaksi: isi `deleted_at`, `banned = true`, `ban_reason = 'DELETED'` (lewat API Better Auth: `ban` dan pembaruan field server-side [VERIFIKASI: field `input: false` dapat ditulis dari panggilan server]) → `revokeUserSessions` → audit `user.delete` (`soft = true`) → invalidasi `scope:user`. Data, log, dan relasi tetap utuh; email tetap terpakai.
6. **Pulihkan user** (`restoreUser`, Server Action; hanya dari tab Dihapus): `runAction` memeriksa `user:restore` → transaksi: `deleted_at = NULL`, `restored_at = now()`, `banned = false`, `email_verified = false`; hash password credential dikosongkan (pengecualian terbatas atas aturan "tidak menulis tabel auth lewat Prisma"; agar link pemulihan memaksa password baru dan password lama tidak berlaku) [VERIFIKASI: kompatibilitas `setPassword`; alternatif: kirim tautan reset password sebagai pengganti magic link]; `user_lab_assignments` **tidak** dipulihkan otomatis; role terakhir dipertahankan; data 2FA dipertahankan (Creator Web dapat `reset2fa`) → audit `user.restore` → `signInMagicLink` → email `account-recovery` (berlaku 48 jam) → audit `user.recovery_link_sent`. Penerima tautan melewati onboarding langkah 2–3. Creator Web kemudian menetapkan ulang assignment lab (`assignLabs`). Sebelum itu, Staf/Kepala Lab memiliki `scope = { kind: 'LABS', labIds: [] }` sehingga semua query lab kosong dan halaman menampilkan "Belum ada lab yang ditugaskan, hubungi Creator Web"; Kaprog berperan global (`scope = ALL`) dan tidak memerlukan assignment. Jika user sudah mengaktifkan 2FA sebelumnya, 2FA tetap berlaku; Creator Web dapat `reset2fa` bila perangkat hilang.

Catatan [VERIFIKASI]: (i) `admin.createUser` tanpa password. Bila password wajib, akun dibuat dengan password acak yang tidak diungkap dan onboarding diganti memakai alur reset password bawaan. (ii) Apakah plugin `twoFactor` menantang 2FA pada jalur `/magic-link/verify`; kebijakan 2FA Creator Web tetap dijaga karena guard 2FA berlaku pada semua action dan query. Untuk peran lain dengan 2FA opsional aktif, perilaku ini menentukan apakah pemulihan melewati 2FA mereka.

### 10.7 Audit peristiwa autentikasi (`hooks.after`)

Satu hook mencatat peristiwa auth ke `audit_logs` (tanpa data sensitif). Penulisan dilakukan setelah endpoint selesai dan **tidak** satu transaksi dengan penulisan Better Auth (pengecualian ADR-10); kegagalan menulis audit dilaporkan ke Sentry.

| Jalur Better Auth | Aksi audit |
| --- | --- |
| `/sign-in/email` | `auth.login` / `auth.login_failed` (dari `ctx.context.returned`) |
| `/sign-out` | `auth.logout` |
| `/two-factor/*` | `auth.2fa_enable`, `auth.2fa_disable`, `auth.2fa_verify`, `auth.backup_regenerate` |
| `/change-password`, `/reset-password` | `auth.password_change`, `auth.password_reset` |
| `/magic-link/verify` | `auth.activate` |
| `/admin/*` | `user.create`, `user.update`, `user.role_change` (+ cabut sesi), `user.ban`, `user.unban`, `session.revoke` |
| `/admin/remove-user` (ditolak) | `user.hard_delete_blocked` (`result = FAILED`) |
| Pemanggil non-Creator Web ke `/admin/*` (ditolak) | `auth.policy_denied` (`result = FAILED`) |
| Kredensial benar, akun nonaktif atau dihapus | `auth.login_blocked` |
| Server Action `deleteUser`, `restoreUser` (dicatat service) | `user.delete`, `user.restore`, `user.recovery_link_sent` |

### 10.8 Kebijakan

| Kebijakan | Nilai [USULAN] |
| --- | --- |
| Panjang password | ≥ 12 karakter (`minPasswordLength`); tolak password yang pernah bocor lewat `haveIBeenPwned` bila server dapat mengakses internet [OPEN] |
| Pembatasan percobaan | Per IP dan endpoint (`rateLimit.customRules`): login 5 per 15 menit, reset password 3 per jam, verifikasi 2FA 5 per 5 menit; lockout verifikasi 2FA bawaan plugin. Tidak ada lockout per akun lintas IP (risiko R-A1 pada `04_AUDIT.md`) |
| 2FA | Metode: authenticator TOTP + backup code + password. **Wajib hanya untuk Creator Web** (guard, `TWO_FACTOR_REQUIRED_ROLES`); opsional untuk Kaprog dan peran lain, diaktifkan di Pengaturan → Keamanan (banner anjuran; risiko R15 pada PRD) |
| Penghapusan dan pemulihan user | Soft delete oleh Creator Web; hapus permanen diblokir; pemulihan hanya Creator Web lewat magic link 48 jam (kirim ulang maksimal 5 per hari) |
| Autentikasi ulang | `changePassword` memerlukan password lama; `twoFactor.disable` memerlukan password; hapus user memerlukan konfirmasi eksplisit di UI |
| Sesi | 7 hari geser; reset password, ubah role, dan nonaktif mencabut sesi |
| Ganti email / hapus akun mandiri | Dimatikan |

### 10.9 Prosedur darurat Creator Web (break-glass) [USULAN]

Masalah: 2FA wajib bagi Creator Web, sedangkan tidak ada pengguna lain yang dapat mereset 2FA-nya (Kaprog tidak memiliki akses manajemen user, BR-41). Jika perangkat authenticator dan semua backup code hilang, Creator Web terkunci. Prosedur ini menutup celah itu tanpa membuka endpoint baru.

| Aspek | Ketentuan |
| --- | --- |
| Bentuk | Skrip server-only `scripts/break-glass/reset-creator-2fa.ts` (di luar `src/`; tidak diimpor aplikasi dan tidak masuk bundle); **bukan** endpoint HTTP |
| Hak akses | **Hanya Creator Web** (dikonfirmasi 25 Okt 2026): tidak ada menu atau halaman di UI dan tidak ada endpoint; peran lain termasuk Kaprog tidak memiliki akses. Karena skrip berada di luar RBAC aplikasi, pembatasan ditegakkan lewat kepemilikan akses server (SSH/Docker) yang hanya dipegang Creator Web [USULAN], ditambah audit dan email pemberitahuan sebagai deteksi bila dijalankan pihak lain |
| Cara menjalankan | Dari shell server oleh Creator Web, mis. `docker compose exec app pnpm tsx scripts/break-glass/reset-creator-2fa.ts --email <email Creator Web>` [USULAN] |
| Prasyarat | Akses shell ke server produksi dan env aplikasi (`DATABASE_URL`); argumen `--email` harus sama dengan akun `is_system_owner`; skrip meminta pengetikan ulang email sebagai konfirmasi |
| Efek | Menghapus data 2FA akun Creator Web (`two_factors`), mengosongkan `two_factor_enabled`, mencabut semua sesinya, menulis `audit_logs` aksi `breakglass.2fa_reset` (`actor_id` NULL, `metadata.source = "cli"`, pengguna OS dan host), dan mengantre email pemberitahuan ke Creator Web |
| Setelah itu | Creator Web login dengan email + password, guard kebijakan 2FA memaksa setup authenticator dan backup code baru sebelum panel dapat dipakai |
| Batas | Tidak mereset password (pakai alur lupa password); kehilangan akses ke email Creator Web belum tertangani [OPEN]. Skrip menulis ke tabel auth lewat Prisma sebagai pengecualian terdokumentasi, sama seperti pemulihan user (Bagian 10.6) |
| Pengujian | T-31 (skrip menolak email yang bukan Creator Web, menghapus 2FA, mencatat audit, dan memaksa setup ulang) |


---

## 11. Security Design

### 11.1 Ringkasan ancaman (OWASP Top 10 / STRIDE)

| Ancaman | Skenario khusus aplikasi | Kontrol |
| --- | --- | --- |
| Broken access control / IDOR | Staf TKJ 1 membuka aset TKJ 3 lewat ID | Guard + `withLabScope` + ERR_NOT_FOUND; tes otorisasi lintas lab |
| Pemanggilan Server Action langsung | Penyerang memanggil action tanpa lewat UI (tanpa sesi, role salah, `labId` lab lain) | `runAction` selalu menjalankan guard, Zod, dan lab scope; tes T-25 |
| Eskalasi hak | Kaprog atau peran lain memanggil `/api/auth/admin/*` langsung, atau mengubah akun Creator Web/role sendiri | Hook Better Auth (`/admin/*` hanya Creator Web) + `databaseHooks` + trigger DB + `user:set-role` hanya CW; tes T-21 dan T-27 |
| Credential stuffing/brute force | Login berulang | Rate limit Better Auth per IP, lockout verifikasi 2FA, pesan generik, 2FA wajib Creator Web dan opsional untuk lainnya (risiko akun Kaprog tanpa 2FA: banner anjuran, sesi 7 hari, tinjauan status 2FA oleh Creator Web), `haveIBeenPwned` |
| Account takeover via reset | Pencurian tautan reset | Token reset bawaan Better Auth (sekali pakai, berbatas waktu), `revokeSessionsOnPasswordReset` |
| Phishing undangan | Tautan undangan bocor | Magic link ter-hash, 48 jam, sekali pakai; akun Menunggu aktivasi dapat dihapus (soft delete) dan dipulihkan oleh Creator Web; email tanpa data sensitif |
| XSS | Deskripsi laporan/komentar berisi skrip | Escape default React; sanitasi DOMPurify untuk teks yang dirender sebagai HTML; CSP nonce |
| CSRF | Permintaan lintas situs | Cookie `sameSite=lax`; pemeriksaan origin bawaan Better Auth (`trustedOrigins`) untuk `/api/auth/*`; Server Action hanya `POST` dan Next.js membandingkan header `Origin` dengan host (atur `serverActions.allowedOrigins` bila di belakang proxy) [VERIFIKASI]; rute REST `/api/v1` hanya `GET` tanpa efek samping (kecuali form publik yang dijaga captcha dan rate limit, dan penerima job yang dijaga signature) |
| SQL injection | Filter bebas | Prisma terparameter; sorting whitelist; tidak ada raw query dengan input mentah |
| Upload berbahaya | File berekstensi ganda/polyglot | Whitelist MIME, verifikasi magic bytes, nama acak, bucket privat, tanpa eksekusi, `Content-Disposition: attachment` |
| Spam/abuse form publik | Banjir laporan | Captcha, rate limit per hash IP, honeypot, batas foto, moderasi (soft delete) |
| Kebocoran data | Log atau Sentry berisi password/token | Redaksi di logger, `beforeSend` Sentry, audit tanpa field sensitif |
| Kebocoran secret | App Password Gmail di repo | Env/secret manager, `.env` tidak di-commit, rotasi, pemindaian secret di CI |
| SSRF/open redirect | Parameter `callbackUrl` | Whitelist path internal untuk redirect |
| DoS ringan | Permintaan berat (ekspor, impor) | Rate limit, batas ukuran/baris, proses ekspor streaming, antrean untuk impor besar |
| Supply chain | Dependensi berbahaya | Lockfile, audit dependensi, Dependabot, review update |
| Pengubahan log | Penghapusan jejak | `audit_logs` append-only (trigger + REVOKE) |
| Penghapusan permanen user | Jejak aktor di log dan riwayat terputus | `/admin/remove-user` diblokir, trigger `forbid_user_hard_delete`, FK `RESTRICT`; user hanya soft delete (ADR-21) |
| Creator Web terkunci | Perangkat authenticator dan backup code hilang | Prosedur break-glass server-only dan teraudit (Bagian 10.9) |
| Penolakan layanan unggahan | Penyerang atau pengguna memenuhi kuota storage | Kuota total `STORAGE_QUOTA_MB` + batas per file + rate limit `upload-init` dan form publik; peringatan 80% ke Creator Web (ADR-20) |
| Penyangkalan izin peminjaman | Pemberi izin menyangkal | `decided_by`/`approved_by` + audit `booking.approve`/`loan.approve` dalam transaksi yang sama (BR-35) |

### 11.2 Header keamanan (pengganti `helmet`)

`helmet` adalah middleware Express dan tidak dipakai. Header diatur pada `next.config.ts` (`headers()`) dan `proxy.ts` (untuk nonce yang dinamis):

| Header | Nilai awal |
| --- | --- |
| Content-Security-Policy | `default-src 'self'; script-src 'self' 'nonce-<nonce>' 'strict-dynamic'; style-src 'self' 'nonce-<nonce>' (atau 'unsafe-inline' bila library menuntut); img-src 'self' data: blob: https://<domain-storage>; connect-src 'self' https://<domain-storage> https://*.sentry.io; frame-ancestors 'none'; base-uri 'self'; form-action 'self'` + izin domain captcha pada halaman publik |
| Strict-Transport-Security | `max-age=31536000; includeSubDomains` (setelah HTTPS stabil) |
| X-Content-Type-Options | `nosniff` |
| Referrer-Policy | `strict-origin-when-cross-origin` |
| Permissions-Policy | Nonaktifkan kamera/mikrofon/geolokasi kecuali halaman yang butuh (pemindaian QR) |
| X-Frame-Options | `DENY` (selain `frame-ancestors`) |
| Cross-Origin-Opener-Policy | `same-origin` |

Catatan: CSP berbasis nonce membuat halaman dirender dinamis; untuk panel internal ini dapat diterima. Interaksi dengan Cache Components perlu diverifikasi [VERIFIKASI].

**Header respons API (v1.6)**: `GET` yang dapat di-cache memakai `Cache-Control: private, no-cache`, `ETag` lemah, dan `Vary: Cookie, Accept-Encoding` (respons berisi data per pengguna tidak boleh disimpan cache bersama); respons error memakai `Cache-Control: no-store` tanpa `ETag`; semua respons membawa `X-Request-Id`, dan `Server-Timing`, `X-Cache`, serta `RateLimit-*` bila berlaku. Tidak ada `Access-Control-Allow-*` (same-origin). Katalog header: `07_API_STANDARD.md` Bagian 6.

### 11.3 CORS (pengganti paket `cors`)

Default **same-origin** (UI dan API satu domain) sehingga CORS tidak diperlukan. Bila Route Handler perlu menerima origin lain (tidak direncanakan), implementasikan whitelist eksplisit pada handler itu saja. Bucket SeaweedFS memiliki aturan CORS sendiri (diatur oleh `docker/seaweedfs/init.sh` lewat `PutBucketCors` atau opsi origin pada gateway S3 [VERIFIKASI]) yang hanya mengizinkan origin aplikasi untuk `PUT`/`POST`/`GET`.

### 11.4 Validasi dan sanitasi

| Aspek | Ketentuan |
| --- | --- |
| Validasi | Zod pada setiap input (Server Action, query string REST, dan Route Handler), `z.strictObject()`, batas panjang string, enum tertutup |
| Sanitasi | Teks bebas (deskripsi, komentar) disimpan apa adanya setelah normalisasi spasi; **dirender sebagai teks** (escape). Bila fitur rich text diizinkan, sanitasi dengan `isomorphic-dompurify` sebelum simpan dan sebelum render |
| Nama file | Dibersihkan (hapus path, karakter kontrol); file disimpan dengan nama acak |
| Email | Normalisasi huruf kecil; validasi format |
| Redirect | Hanya path internal berawalan `/` |

### 11.5 Enkripsi dan manajemen kunci

| Data | Perlindungan |
| --- | --- |
| Password | Argon2id (`password.hash/verify` Better Auth) |
| Token magic link dan reset | Dikelola Better Auth (`storeToken: "hashed"` pada magic link) |
| Secret TOTP dan backup code | Dienkripsi/dikelola plugin `twoFactor` dengan kunci dari `BETTER_AUTH_SECRET` [VERIFIKASI] |
| Hash IP pelapor dan `statusToken` laporan | HMAC-SHA256 dengan `TOKEN_HMAC_SECRET` (`node:crypto`) |
| Transport | TLS di reverse proxy; koneksi internal antar kontainer pada jaringan privat Docker |
| Data diam | Volume disk server dienkripsi bila memungkinkan [OPEN]; backup dienkripsi sebelum offsite |

Kunci (`BETTER_AUTH_SECRET`, `TOKEN_HMAC_SECRET`) berasal dari env/secret manager dan berbeda per environment. **Peringatan rotasi:** `BETTER_AUTH_SECRET` dipakai Better Auth untuk melindungi data sensitif (termasuk secret 2FA); mengganti nilainya tanpa mengikuti prosedur rotasi dalam dokumentasi Better Auth dapat membuat sesi dan secret 2FA yang tersimpan tidak terbaca [VERIFIKASI]. Rencanakan rotasi sebelum produksi.

```ts
// src/lib/security/hmac.ts (kontrak)
export function hmacSha256(value: string): string;   // hex; hanya untuk hash IP dan statusToken, bukan untuk auth
```

### 11.6 Rate limiting

Dua mekanisme dengan pembagian tegas (satu mekanisme per jalur):

**Jalur autentikasi: `rateLimit` bawaan Better Auth** (storage `secondary-storage` = Redis; kunci = IP + endpoint)

| Endpoint | Batas [USULAN] |
| --- | --- |
| `/sign-in/email` | 5 / 15 menit |
| `/request-password-reset` | 3 / jam |
| `/two-factor/verify-totp`, `/two-factor/verify-backup-code` | 5 / 5 menit (di samping lockout bawaan plugin) |
| `/magic-link/verify` | 10 / jam |

Panggilan server (`auth.api.*`) tidak terkena rate limit Better Auth; karena itu `inviteUser` dan `resendInvite` memakai pembatas sendiri di bawah (opsi `rateLimit` pada `runAction`). Server Action lain yang berat atau rawan disalahgunakan (ekspor, upload-init) mengaktifkan opsi yang sama.

**Jalur non-auth: `rate-limiter-flexible` (store Redis)**

| Kebijakan | Kunci | Batas [USULAN] |
| --- | --- | --- |
| invite-resend | email target | 5 / hari |
| public-report | hash IP | 5 / jam |
| public-status | hash IP | 30 / jam |
| upload-init | user | 60 / jam |
| export | user | 10 / jam |
| API umum (authed) | user | 300 / menit |

Respons memakai status `429` dan header `Retry-After`. Fallback jika Redis tidak tersedia: `insuranceLimiter` (memori) bawaan `rate-limiter-flexible` dengan batas lebih ketat, bukan fail-open untuk endpoint sensitif; perilaku rate limit Better Auth saat Redis mati dicek dan diuji [VERIFIKASI].

### 11.7 Upload aman

| Aspek | Ketentuan |
| --- | --- |
| Whitelist | PDF, DOCX, XLSX, PPTX, JPG, PNG, WEBP, ZIP (dokumen); JPG/PNG/WEBP (foto) |
| Ukuran per file | Dokumen ≤ 25 MB; foto laporan ≤ 5 MB (maksimal 3) [USULAN]; ditegakkan oleh `content-length-range` pada presigned POST policy [VERIFIKASI penegakan di SeaweedFS]; fallback: `HEAD` memeriksa ukuran aktual di `confirmUpload` dan objek berlebih dihapus |
| Kuota total | `STORAGE_QUOTA_MB` (development 1024 MB; production lewat `.env`): `initUpload` menolak dengan `ERR_QUOTA_EXCEEDED` bila pemakaian `PENDING` + `READY` ditambah ukuran file melebihi kuota; berlaku untuk semua jalur unggah termasuk form publik; peringatan 80%; quota bucket SeaweedFS sebagai pengaman kedua (ADR-20) |
| Verifikasi | MIME dari klien tidak dipercaya: baca magic bytes (`file-type`) dan cocokkan dengan ekstensi |
| Pengolahan gambar | `sharp`: ubah ukuran, kompres, buang EXIF (lokasi) |
| Penyimpanan | Bucket privat, key acak, tanpa listing publik |
| Unduhan | Presigned GET 5 menit; `Content-Disposition: attachment` untuk tipe non-gambar |
| Antivirus | ClamAV pada fase lanjutan [OPSIONAL] |
| Pembersihan | Lifecycle rule bucket untuk prefix `tmp/` dan multipart tak selesai (SeaweedFS mendukung aturan kedaluwarsa tanpa transisi [VERIFIKASI]); job `cleanup-expired` menyinkronkan baris `PENDING` > 24 jam sehingga kuota tidak tertahan |

### 11.8 Form publik

Captcha (Turnstile atau hCaptcha) diverifikasi di server oleh fungsi kecil sendiri (plugin `captcha` Better Auth hanya melindungi endpoint Better Auth); honeypot field tersembunyi; rate limit per hash IP; hash IP memakai HMAC dengan secret server; `statusToken` acak 32 byte untuk cek status; halaman cek status tidak menampilkan data pribadi atau catatan internal.

### 11.9 Hardening infrastruktur

Kontainer berjalan sebagai user non-root; jaringan Docker internal untuk Postgres/Redis/SeaweedFS (port master, volume, dan filer SeaweedFS tidak dipublikasikan; hanya gateway S3 yang dapat dijangkau dari luar, lewat reverse proxy; administrasi lewat tunnel); hanya port 80/443 terbuka; firewall host; SSH kunci; pembaruan keamanan OS berkala; `docker scan`/Trivy pada image di CI.

### 11.10 Privasi dan retensi

Data pribadi minimal (nama, email, telepon opsional, jabatan; murid hanya nama dan kelas). IP pelapor di-hash. Retensi sesuai ERD 10.2. Penghapusan user = soft delete (dapat dipulihkan Creator Web); permintaan penghapusan data pribadi dapat ditangani dengan anonimisasi kolom pribadi (nama, email) sambil mempertahankan jejak audit.

---

## 12. Error Handling & Logging

### 12.1 Hierarki error aplikasi

```ts
// src/lib/errors.ts (kontrak)
import { ERROR_CODES, type ErrorCode } from '@/config/error-codes';   // sumber tunggal: katalog di 07_API_STANDARD.md Bagian 5.1
import type { ApiErrorItem } from '@/types/api';

export class AppError extends Error {
  constructor(
    public errorCode: ErrorCode,             // mis. 'ERR_SCHEDULE_OVERLAP', 'ERR_STOCK_INSUFFICIENT', 'ERR_PROTECTED_ACCOUNT'
    public errors: ApiErrorItem[] = [],      // item per field atau konteks: { field, rule, message, context? }
  ) {
    super(ERROR_CODES[errorCode].message);   // pesan tetap per kode (Bahasa Indonesia), bukan teks bebas
  }
  get httpStatus() { return ERROR_CODES[this.errorCode].http; }   // menjadi `code` pada amplop
}
// Subkelas: ValidationError, ForbiddenError, NotFoundError, ConflictError, RateLimitError

```

Service melempar `AppError`. Tiga pemeta menerjemahkannya sesuai jalur lewat satu fungsi `buildError` (`src/lib/api/envelope.ts`): `runAction` menjadi `ActionResult` (`status: "error"`, transport 200), `defineRoute` menjadi amplop error dengan status HTTP sama dengan `code`, dan Route Handler khusus memakai pemeta yang sama. Deadline yang habis menjadi `ERR_DEADLINE_EXCEEDED` (`code` 504) di REST dan hasil serupa di `ActionResult`. Detail disembunyikan untuk error tak terduga (500 `ERR_INTERNAL_SERVER_ERROR`) dan dikirim ke Sentry bersama `request_id`; blok `debug` hanya tampil bila `APP_ENV=development` **dan** `API_DEBUG=true`.

### 12.2 Penanganan di antarmuka

| Lapisan | Mekanisme |
| --- | --- |
| Segmen route | `error.tsx` per segmen penting; `not-found.tsx`; `global-error.tsx` |
| Form | `errors[].field` dan `errors[].message` dipetakan ke field RHF (`setError`); pesan umum (`message`) lewat toast (sonner) |
| Baca klien (`apiGet`) | `onError` global TanStack Query → toast Bahasa Indonesia; `ERR_TWO_FACTOR_REQUIRED` → arahkan ke setup 2FA; 401 → arahkan ke login; timeout klien (pembatalan `AbortSignal`) atau 504 → pesan "Server terlalu lama merespons" dengan tombol coba lagi; data cache lama tetap ditampilkan bila ada (stale-while-error) [USULAN] |
| Server Action | Periksa `ActionResult.status`: `"error"` dengan `errors[].field` → `setError` React Hook Form; pesan umum (`message`) → toast; `ERR_TWO_FACTOR_REQUIRED` → setup 2FA; `ERR_SESSION_INVALID` → login |
| Better Auth (`authClient`) | Galat bentuk bawaan (`{ code, message }`) diterjemahkan oleh `fromAuthError()` ke `error_code` katalog sebelum ditampilkan; kode tak dikenal menjadi `ERR_INTERNAL_SERVER_ERROR` tanpa membocorkan pesan asli (T-66) |
| State halaman | Skeleton (loading), empty state, error state dengan tombol coba lagi |

### 12.3 Sentry

| Aspek | Ketentuan |
| --- | --- |
| SDK | `@sentry/nextjs` untuk client, server, dan edge (jika ada); worker memakai SDK Node |
| Konteks | `user.id` dan `role` saja (tanpa email/nama), tag `lab_scope`, `request_id` |
| Scrubbing | `sendDefaultPii: false` plus `beforeSend`/`beforeBreadcrumb` menghapus password, token, cookie, header otorisasi, isi form sensitif |
| Source map | Diunggah saat build CI; `release` = SHA commit |
| Sampling | Error 100%; trace [USULAN] 10% produksi |
| Filter | Abaikan error yang diharapkan (validasi, 401, 403, 404) agar tidak membanjiri |

### 12.4 Logging

| Aspek | Ketentuan |
| --- | --- |
| Pustaka | `pino`, keluaran JSON ke stdout (dikumpulkan Docker) |
| Level | `error`, `warn`, `info`, `debug` (debug hanya non-produksi) |
| Konteks | `request_id`, `user_id`, `lab_id` (bila ada), `module`, `duration_ms` (kunci log `snake_case`; `request_id` sama dengan yang diterima klien sehingga laporan masalah dapat dicari) |
| Redaksi | Opsi `redact` bawaan pino dengan daftar path sensitif (`password`, `token`, `authorization`, `cookie`, `secret`) |
| Rotasi | Driver log Docker `json-file` dengan `max-size` dan `max-file` |
| Request ID | Dibuat di `proxy.ts`/context, dikembalikan di header `x-request-id` dan di error |

**Audit log vs application log**

| | Audit log | Application log |
| --- | --- | --- |
| Tujuan | Akuntabilitas bisnis ("siapa melakukan apa") | Diagnosa teknis |
| Penyimpanan | Tabel `audit_logs` (PostgreSQL, append-only) | stdout → Docker (dan Sentry untuk error) |
| Pembaca | Pengguna (UI) | Developer (Creator Web) |
| Retensi | 2 tahun | 14–30 hari |

Penulisan audit untuk mutasi data dilakukan **sinkron di transaksi yang sama** (konsistensi: tidak ada perubahan tanpa jejak). Pengecualian: peristiwa dengan volume tinggi dan tidak kritis boleh via antrean.

### 12.5 Health check

`GET /api/v1/health`: publik hanya mengembalikan amplop sukses dengan `data: { "status": "ok" }` (503 dengan amplop error `ERR_DEPENDENCY_DOWN`, tanpa nama dependensi); versi internal `GET /api/v1/health/details` (token/IP terbatas) memuat status Postgres, Redis, SeaweedFS (S3), SMTP (cek ringan/di-cache), dan antrean. Dipakai oleh Docker `healthcheck`, Uptime Kuma, dan collector metrik.

---

## 13. Deployment / Infrastructure

### 13.1 Topologi

```mermaid
flowchart TB
  Internet["Pengguna<br/>(jaringan sekolah / internet)"] --> CADDY
  subgraph Host["Server (Linux + Docker Compose)"]
    CADDY["caddy<br/>:80 :443, TLS otomatis"]
    APP["app<br/>Next.js standalone"]
    WORKER["worker<br/>Node (job)"]
    PG[("postgres")]
    RD[("redis inti<br/>noeviction, AOF")]
    RC[("redis-cache<br/>allkeys-lru 128 MB")]
    MN[("seaweedfs<br/>gateway S3 :8333")]
    MNI["seaweedfs-init<br/>setup bucket, CORS, kuota + loop enforce"]
    BK["backup<br/>pg_dump terjadwal"]
  end
  CADDY --> APP
  CADDY -->|"files.domain (presigned)"| MN
  MNI --> MN
  APP --> PG
  APP --> RD
  APP --> RC
  APP --> MN
  WORKER --> PG
  WORKER --> RD
  WORKER --> RC
  WORKER --> MN
  BK --> PG
  BK --> MN
```

### 13.2 Docker Compose (kerangka; tanpa secret, tag versi dari env)

```yaml
# docker/compose.prod.yml (kerangka)
name: simlab

x-common: &common
  restart: unless-stopped
  logging:
    driver: json-file
    options: { max-size: "10m", max-file: "5" }
  networks: [internal]

services:
  caddy:
    <<: *common
    image: caddy:${CADDY_TAG}
    ports: ["80:80", "443:443"]
    volumes:
      - ./caddy/Caddyfile:/etc/caddy/Caddyfile:ro
      - caddy_data:/data
    networks: [internal, public]
    depends_on: [app]

  app:
    <<: *common
    networks: [internal, public]        # perlu internet: Gmail SMTP, Sentry, captcha
    image: ghcr.io/${GITHUB_OWNER}/simlab-app:${APP_TAG}
    env_file: [.env.production]
    depends_on:
      postgres: { condition: service_healthy }
      redis:    { condition: service_healthy }
      redis-cache: { condition: service_healthy }
    healthcheck:
      test: ["CMD", "node", "-e", "fetch('http://localhost:3000/api/v1/health').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"]
      interval: 30s
      timeout: 5s
      retries: 5
    deploy: { resources: { limits: { memory: 1g } } }

  worker:
    <<: *common
    networks: [internal, public]        # perlu internet: Gmail SMTP, Sentry
    image: ghcr.io/${GITHUB_OWNER}/simlab-worker:${APP_TAG}
    env_file: [.env.production]
    depends_on:
      postgres: { condition: service_healthy }
      redis:    { condition: service_healthy }
      redis-cache: { condition: service_healthy }
    stop_grace_period: 30s                # selesaikan job berjalan sebelum berhenti (08_CONCURRENCY.md Bagian 9)
    # Untuk membaca metrik host (lihat 13.5), tambah mount /proc dan /sys read-only [VERIFIKASI]

  postgres:
    <<: *common
    image: postgres:${POSTGRES_TAG}
    environment:
      POSTGRES_DB: simlab
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD_FILE: /run/secrets/pg_password
    secrets: [pg_password]
    volumes: [pg_data:/var/lib/postgresql/data]
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${POSTGRES_USER} -d simlab"]
      interval: 10s
      retries: 10

  redis:
    <<: *common
    image: redis:${REDIS_TAG}
    # Redis INTI: BullMQ, sesi, rate limit, idempotensi, kunci, versi tag (cv:*). Tidak boleh membuang kunci.
    command: ["redis-server", "--appendonly", "yes", "--appendfsync", "everysec", "--requirepass", "${REDIS_PASSWORD}", "--maxmemory", "256mb", "--maxmemory-policy", "noeviction"]
    volumes: [redis_data:/data]
    healthcheck:
      test: ["CMD", "redis-cli", "-a", "${REDIS_PASSWORD}", "ping"]
      interval: 10s
      retries: 10

  redis-cache:
    <<: *common
    image: redis:${REDIS_TAG}
    # Redis CACHE: isi respons rc:*; boleh hilang kapan saja (tanpa persistensi, LRU).
    command: ["redis-server", "--save", "", "--appendonly", "no", "--requirepass", "${REDIS_PASSWORD}", "--maxmemory", "128mb", "--maxmemory-policy", "allkeys-lru"]
    healthcheck:
      test: ["CMD", "redis-cli", "-a", "${REDIS_PASSWORD}", "ping"]
      interval: 10s
      retries: 10

  seaweedfs:
    <<: *common
    image: chrislusf/seaweedfs:${SEAWEEDFS_TAG}     # tag dari env; lihat catatan 13.6
    entrypoint: ["/bin/sh", "/docker/entrypoint.sh"]   # render s3.json dari env (S3_ACCESS_KEY/S3_SECRET_KEY), lalu jalankan weed [VERIFIKASI ketersediaan envsubst di image; alternatif: render di host saat deploy]
    command: ["server", "-dir=/data", "-filer", "-s3", "-s3.config=/etc/seaweedfs/s3.json", "-s3.port=8333"]
    env_file: [.env.production]
    volumes:
      - seaweedfs_data:/data
      - ./seaweedfs/entrypoint.sh:/docker/entrypoint.sh:ro
      - ./seaweedfs/s3.json.tmpl:/etc/seaweedfs/s3.json.tmpl:ro
    # Port master/volume/filer TIDAK dipublikasikan; hanya gateway S3 (8333) yang dijangkau Caddy lewat jaringan internal.
    # Development: tambahkan -master.volumeSizeLimitMB=128 -volume.max=8 sebagai batas keras tambahan ≈ 1 GB [VERIFIKASI]

  seaweedfs-init:
    image: chrislusf/seaweedfs:${SEAWEEDFS_TAG}
    restart: unless-stopped
    networks: [internal]
    entrypoint: ["/bin/sh", "/docker/init.sh"]       # setup sekali (bucket, CORS dari APP_URL, bucket quota dari STORAGE_QUOTA_MB lewat weed shell), lalu loop 15 menit: s3.bucket.quota.enforce -apply
    env_file: [.env.production]
    volumes: [./seaweedfs/init.sh:/docker/init.sh:ro]
    depends_on: [seaweedfs]

  backup:
    <<: *common
    image: postgres:${POSTGRES_TAG}      # berisi pg_dump; jadwalkan lewat cron/loop skrip
    volumes:
      - ./backup/backup.sh:/backup.sh:ro
      - backup_data:/backups
    entrypoint: ["/bin/sh", "/backup.sh"]
    depends_on: [postgres]

networks:
  internal: { internal: true }   # Postgres, Redis (inti dan cache), SeaweedFS tidak terpapar ke host
  public: {}

secrets:
  pg_password:     { file: ./secrets/pg_password }

volumes: { pg_data: {}, redis_data: {}, seaweedfs_data: {}, caddy_data: {}, backup_data: {} }
```

Catatan: jaringan `internal` (`internal: true`) tidak memiliki akses keluar sehingga Postgres, kedua Redis, SeaweedFS, dan backup terisolasi dari internet. `app` dan `worker` juga tersambung ke jaringan `public` karena membutuhkan internet (Gmail SMTP, Sentry, captcha). Browser mengakses gateway S3 SeaweedFS lewat Caddy (`files.<domain>`), bukan lewat port host. Kredensial S3 aplikasi hanya berhak `Read`/`Write`/`List` pada bucket `simlab`; kredensial admin (`S3_ADMIN_*`) hanya dipakai `seaweedfs-init`. `STORAGE_QUOTA_MB` dibaca aplikasi (kuota otoritatif) dan `seaweedfs-init` (quota bucket); pada development nilainya 1024 (1 GB), pada production diatur Creator Web di `.env`.

### 13.3 Dockerfile (pola multi-stage)

```dockerfile
# Dockerfile (pola)
FROM node:${NODE_TAG} AS deps
WORKDIR /app
RUN corepack enable
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

FROM node:${NODE_TAG} AS build
WORKDIR /app
RUN corepack enable
COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN pnpm prisma generate && pnpm build        # output: 'standalone'

FROM node:${NODE_TAG} AS runner
WORKDIR /app
ENV NODE_ENV=production TZ=UTC
RUN useradd -r -u 1001 app
COPY --from=build /app/.next/standalone ./
COPY --from=build /app/.next/static ./.next/static
COPY --from=build /app/public ./public
USER app
EXPOSE 3000
CMD ["node", "server.js"]
```

Gunakan basis Debian slim (bukan Alpine) bila ada dependensi native yang bermasalah dengan musl [VERIFIKASI]. `Dockerfile.worker` serupa dengan entry `node dist/worker/index.js`. Worker dibangun dengan bundler (mis. tsup atau esbuild) agar alias `@/` terselesaikan dan **pemroses sandboxed** (`dist/worker/processors/*.js`, dijalankan sebagai worker thread oleh BullMQ) berupa berkas JavaScript terpisah [VERIFIKASI], dan image worker menyalin `src/lib/mail/views` (template Handlebars) karena email dirender di worker [ASUMSI].

### 13.4 Caddyfile (pola)

```text
panel.example.sch.id {
  encode zstd gzip
  reverse_proxy app:3000 {
    transport http { dial_timeout 5s  response_header_timeout 60s }   # rute /api/v1/exports/* dan /files/* memakai 150s; /api/v1/events: flush_interval -1
  }
  # Tanpa cache di proksi: respons API bersifat private; timeout lengkap: 07_API_STANDARD.md Bagian 8.2 [VERIFIKASI sintaks]
}
files.example.sch.id {
  reverse_proxy seaweedfs:8333      # presigned URL ditandatangani untuk host publik ini (S3_PUBLIC_ENDPOINT) [VERIFIKASI: header Host/opsi -s3.externalUrl]
}
```

Jika server hanya di jaringan sekolah tanpa domain publik, gunakan domain internal dengan CA internal (Caddy internal TLS) atau Cloudflare Tunnel [OPEN: akses internet atau LAN].

### 13.5 Environment dan konfigurasi

| Environment | Tujuan | Catatan |
| --- | --- | --- |
| local | Pengembangan | Docker Compose dev (Postgres, Redis inti dan `redis-cache`, SeaweedFS dengan `STORAGE_QUOTA_MB=1024`, Mailpit untuk uji email) |
| staging | UAT, uji restore | Data uji; domain terpisah |
| production | Pengguna nyata | Secret terpisah, backup aktif |

Daftar variabel lengkap di **Lampiran A**; divalidasi dengan `@t3-oss/env-nextjs` + Zod. File `.env*` tidak di-commit; contoh `.env.example` berisi placeholder.

**Pemantauan resource host dari dalam kontainer**: `/proc/stat` dan `/proc/meminfo` pada kontainer umumnya mencerminkan host (CPU/RAM), sedangkan disk perlu mount direktori host (read-only) agar `systeminformation.fsSize()` membaca partisi yang benar. Alternatif yang lebih bersih: node-exporter atau agen ringan yang menjadi sumber data [VERIFIKASI, OPEN]. Resource host sebaiknya dibaca oleh worker, bukan oleh app web.

### 13.6 Catatan SeaweedFS

SeaweedFS menggantikan MinIO (ADR-20) dan dijalankan lewat Docker (`weed server` dengan filer dan gateway S3). Aplikasi tetap mengakses storage lewat abstraksi S3 (`StorageProvider` memakai `@aws-sdk/client-s3` + `s3-request-presigner`, `forcePathStyle: true`), sehingga kode domain fitur tidak bergantung pada produk storage.

| Topik | Rancangan | Status |
| --- | --- | --- |
| Identitas S3 | `s3.json` (identitas dengan aksi `Read:simlab`, `Write:simlab`, `List:simlab`) dirender dari env saat kontainer start; tanpa kredensial gateway menerima semua akses, sehingga **wajib** diisi di semua environment selain uji lokal sekali pakai | [VERIFIKASI format aksi per bucket pada versi terpasang] |
| Bucket dan CORS | `seaweedfs-init` membuat bucket `simlab` (privat) dan mengatur CORS agar hanya `APP_URL` yang boleh `PUT`/`POST`/`GET` | [VERIFIKASI `PutBucketCors` atau opsi origin gateway] |
| Kuota dua lapis | (1) Aplikasi: `STORAGE_QUOTA_MB` dicek di `initUpload` (otoritatif, Bagian 9.7). (2) SeaweedFS: `s3.bucket.quota -name=simlab -sizeMB=$STORAGE_QUOTA_MB` dan `s3.bucket.quota.enforce -apply` dijalankan berkala (loop 15 menit) oleh kontainer `seaweedfs-init` karena binary `weed` tidak ada di image worker; job worker `storage-usage-check` hanya menghitung pemakaian dan mengirim peringatan 80%; quota SeaweedFS bersifat lunak dan tertunda sehingga hanya pengaman kedua | [VERIFIKASI perilaku quota dan enforce] |
| Batas keras development | `-master.volumeSizeLimitMB` dan `-volume.max` membatasi jumlah dan ukuran volume sehingga disk tidak dapat tumbuh melebihi sekitar 1 GB walau aplikasi lalai | [VERIFIKASI semantik `-volume.max`] |
| Presigned | URL GET/PUT dan POST policy didukung; penegakan `content-length-range` belum terkonfirmasi; fallback: presigned PUT + `HEAD` di `confirmUpload` | [VERIFIKASI] |
| Reverse proxy | Host publik `files.<domain>` harus sama dengan host yang ditandatangani (`S3_PUBLIC_ENDPOINT`); gunakan opsi alamat eksternal gateway bila perlu | [VERIFIKASI] |
| Lifecycle | Aturan kedaluwarsa objek (prefix `tmp/`, multipart tak selesai) didukung tanpa aturan transisi | [VERIFIKASI] |
| Backup | Salin volume `/data` (atau `weed filer.backup`/`rclone` ke bucket lain) bersama `pg_dump`; uji restore menyertakan verifikasi acak beberapa objek | [VERIFIKASI] |
| Migrasi dari MinIO | Tidak diperlukan pada rilis 1.0 (belum ada data); bila nanti perlu, salin bucket lewat klien S3 (`rclone sync`) | — |
| Alternatif | Garage atau MinIO tetap dapat dipasang di belakang `StorageProvider` bila SeaweedFS bermasalah | — |

### 13.7 CI/CD (GitHub Actions)

```yaml
# .github/workflows/ci.yml (kerangka)
name: ci
on: { pull_request: {}, push: { branches: [main] } }
jobs:
  verify:
    runs-on: ubuntu-latest
    services:
      postgres: { image: "postgres:${{ vars.POSTGRES_TAG }}", env: { POSTGRES_PASSWORD: test }, ports: ["5432:5432"] }
      redis:    { image: "redis:${{ vars.REDIS_TAG }}", ports: ["6379:6379"] }
      redis-cache: { image: "redis:${{ vars.REDIS_TAG }}", ports: ["6380:6379"] }
    steps:
      - uses: actions/checkout@v4
      - uses: pnpm/action-setup@v4
      - uses: actions/setup-node@v4
        with: { node-version-file: ".nvmrc", cache: pnpm }
      - run: pnpm install --frozen-lockfile
      - run: pnpm lint && pnpm typecheck
      - run: pnpm prisma migrate deploy && pnpm test        # unit + integrasi (termasuk T-40..T-66: cache, anggaran query, konkurensi, kontrak respons)
      - run: pnpm openapi:gen && git diff --exit-code docs/openapi.json && pnpm redocly lint docs/openapi.json   # kontrak API tidak boleh melenceng dari kode [VERIFIKASI]
      - run: pnpm build
      - run: pnpm audit --prod --audit-level high
      - run: pnpm playwright install --with-deps && pnpm test:e2e   # alur kritis
  release:
    needs: verify
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-latest
    steps:
      - # build & push image (app, worker) ke GHCR, tag = SHA
      - # unggah source map ke Sentry (release = SHA)
      - # deploy: SSH ke server → backup DB → pull image → prisma migrate deploy → compose up -d → cek /api/v1/health
```

Rollback: kembali ke tag image sebelumnya; bila migrasi destruktif, restore dari backup yang diambil sebelum deploy. Versi aksi (`@v4`) dan tag di atas adalah contoh [VERIFIKASI].

### 13.8 Operasional

Monitoring uptime eksternal (Uptime Kuma, opsional); peringatan disk/CPU via dashboard + email; rotasi log Docker; pembaruan OS dan image berkala; dokumen runbook pemulihan (`docs/runbook.md`).

---

## 14. Performance & Scalability

### 14.1 Strategi cache berlapis

Rancangan lengkap (alur ETag/304, desain ETag, cache browser, Redis, cache tag, sinkronisasi frontend-backend, mode gagal, metrik) ada di **`06_CACHING_PERFORMANCE.md`**; bagian ini merangkum lapisan dan aturannya.

Alur inti sesuai permintaan pemilik produk: (1) browser meminta ke server Next.js dan menerima respons beserta `ETag`; (2) data berat yang jarang berubah (gambar, berkas, referensi) disimpan di cache browser; (3) klien menyimpan ETag bersama datanya; (4) permintaan berikutnya mengirim `If-None-Match`, server menjawab `304 Not Modified` tanpa isi bila tidak berubah, atau respons baru bila berubah; (5) klien memakai cache pada 304 dan memperbarui lalu menyimpan data baru pada 200.

| Lapisan | Alat | Isi | Invalidasi |
| --- | --- | --- | --- |
| Browser: cache HTTP | `Cache-Control` + `ETag` pada `/api/v1/files/{object_id}` | Gambar (immutable 24 jam) dan dokumen (`no-cache` + ETag = checksum SHA-256) | ID berkas stabil; berkas baru = ID baru |
| Browser: TanStack Query + IndexedDB (`idb-keyval`) | `apiGet()` dengan `If-None-Match` manual | Memori: semua kelas (`staleTime` per kelas); IndexedDB: hanya kelas allowlist REF dan LISTP (≤ 512 KB per entri, 4 MB total) | `invalidateQueries` dari `invalidated_tags`; dibersihkan saat logout, ganti pengguna, atau `BUILD_ID` berubah |
| Server: respons REST | `redis-cache` (`rc:{BUILD_ID}:{routeId}:{hash}`) + ETag dari vektor versi tag (`cv:*`, satu `MGET`) | DTO JSON hasil `defineRoute` | `invalidateTags()` menaikkan versi tag; entri lama tidak pernah dibaca lagi (kunci berversi) |
| Server: komponen | Cache Components: `'use cache'` + `cacheLife` + `cacheTag` (`cacheHandlers` di Redis) | Ringkasan dashboard per lab, daftar lab, kategori, pengaturan | `updateTag` (Server Action), `revalidateTag` (Route Handler), `tagclock` (worker) |
| Server: data cepat | Redis inti | Lab scope user, metrik terbaru, rate limit, secondary storage Better Auth, idempotency key | TTL + invalidasi eksplisit |

Prinsip: **satu fungsi `invalidateTags()`** adalah satu-satunya jalan invalidasi; frontend dan backend memakai **kamus tag yang sama** (`config/cache-tags.ts`) sehingga tidak mungkin tersinkron sebagian; Redis cache boleh hilang tanpa salah data (degradasi ke `X-Cache: BYPASS` dengan ETag hash isi); data khusus pengguna memakai kunci yang memuat sidik cakupan pengguna.

**Aturan penting**: fungsi ber-`'use cache'` **tidak boleh** membaca cookie/sesi. Otorisasi dilakukan **di luar** fungsi cache; fungsi cache menerima parameter yang sudah diotorisasi (mis. `labId`) dan hanya menghasilkan data bersama. Data khusus pengguna (mis. "peminjaman saya") tidak di-cache bersama.

```ts
// src/services/dashboard/dashboard-queries.ts (pola)
export async function getLabSummaryCached(labId: string) {
  'use cache';
  cacheLife('simlab-agg');
  cacheTag(tags.dash(labId), tags.assets(labId), tags.loans(labId), tags.reports(labId));   // config/cache-tags.ts
  return dashboardRepo.labSummary(labId);        // tanpa membaca cookies/headers
}
// Pemanggil (di luar cache) sudah menentukan labIds dari ActorContext.scope,
// lalu menjumlahkan ringkasan per lab.
```

### 14.2 Optimasi query dan anti-N+1

Indeks sesuai ERD Bagian 7; paginasi halaman (`page`/`per_page`) dengan `COUNT(*)` eksak dan batas offset 50.000 untuk tabel besar (ADR-30; ekspor internal tetap keyset berbatch); `select` kolom minimal pada daftar; pencarian nama aset memakai `pg_trgm`; ringkasan dashboard memakai agregat (`GROUP BY`) pada indeks `(lab_id, condition)`.

**Aturan N+1 (Q-01 sampai Q-07, `06_CACHING_PERFORMANCE.md` Bagian 10)**: tidak ada pemanggilan Prisma atau repository di dalam perulangan, `map`, atau `forEach` atas hasil query (ditegakkan aturan lint `simlab/no-prisma-in-loop`); relasi dimuat dengan `include`/`select` terarah atau dua query `IN (...)` lalu digabung dengan `Map`; hitungan memakai `groupBy`/agregat; setiap endpoint `GET` mempunyai **anggaran query** (jumlah maksimum) yang diperiksa tes (`expectMaxQueries`) dan tes skala N=5 versus N=50 harus menghasilkan jumlah query yang sama (T-49); mode pengembangan memperingatkan query dengan sidik yang sama berulang dalam satu permintaan. `relationLoadStrategy: 'join'` dipertimbangkan per query [VERIFIKASI].

### 14.3 Optimasi frontend

| Teknik | Penerapan |
| --- | --- |
| Streaming + Suspense | Bagian dashboard dimuat bertahap |
| Lazy load | Kalender, grafik, editor impor via `dynamic()` |
| Gambar | `next/image` + hasil `sharp` (thumbnail); URL stabil `/api/v1/files/{object_id}` dengan cache HTTP `immutable` sehingga pembukaan kedua tidak keluar jaringan (T-51) |
| Bundle | Anggaran ukuran JS per rute [USULAN]; analisis bundle di CI berkala |
| State URL | Filter/pagination di URL (nuqs) agar dapat dibagikan dan di-cache |
| Debounce | Pencarian (`useDebounceValue`) |

### 14.4 Target performa [USULAN] dan pengukuran

| Metrik | Target | Alat |
| --- | --- | --- |
| Respons halaman utama p95 | ≤ 2 detik | Sentry performance, log |
| Query API umum p95 (200 MISS) | ≤ 300 ms | Log `durationMs`, header `Server-Timing` |
| Respons 200 HIT Redis p95 | ≤ 150 ms | idem |
| Respons 304 p95 | ≤ 80 ms (server) | idem |
| Rasio 304 pada permintaan bersyarat | ≥ 60% | Metrik `http_conditional_total{status}` |
| Rasio HIT `redis-cache` | ≥ 80% | Metrik `cache_total{result}` |
| Event loop delay p99 | ≤ 100 ms | `monitorEventLoopDelay` (`08_CONCURRENCY.md` Bagian 7) |
| LCP halaman publik (HP) | ≤ 2,5 detik | Lighthouse, Web Vitals |
| Pengguna bersamaan | 50 | k6 (uji beban ringan) |

### 14.5 Jalur skala

| Tahap | Tindakan |
| --- | --- |
| Awal | Satu server; satu instance `app` dan satu `worker` |
| Tumbuh | Naikkan resource (vertikal); tambah instance `app` di belakang Caddy (aplikasi stateless: sesi di DB/Redis, file di SeaweedFS) |
| Lebih besar | Pisahkan PostgreSQL (managed/host terpisah), Redis (inti dan cache dapat dipindah ke host berbeda tanpa perubahan kode), SeaweedFS (atau layanan S3-compatible); replika baca untuk laporan; worker diperbanyak; SSE `/api/v1/events` memakai pub/sub Redis agar semua instance `app` ikut mengirim invalidasi |
| Struktur | Domain di `services/` dapat diekstrak menjadi layanan bila diperlukan (batas domain sudah jelas lewat `index.ts` dan lint) |


### 14.6 Konkurensi dan kode non-blocking (v1.6)

Node.js menjalankan seluruh JavaScript satu proses pada **satu thread** (event loop); satu langkah sinkron yang lama menahan semua pengguna. Aturan lengkap, definisi, dan penegakan ada di **`08_CONCURRENCY.md`**; ringkasannya:

| Aspek | Ketentuan |
| --- | --- |
| Definisi | **Non-blocking** = menunggu I/O dengan `await` atau CPU sangat singkat; **blocking** = menahan thread utama melebihi anggaran. `async` tidak memindahkan CPU ke thread lain |
| Anggaran event loop [USULAN] | ≤ 20 ms per langkah di proses web aman; 20 sampai 50 ms dipecah per batch dengan `setImmediate`; > 50 ms dipindah dari proses web (job, thread, atau Web Worker browser) |
| Aturan NB-01 sampai NB-14 | Larangan API `*Sync`, perulangan CPU besar tanpa jeda, `JSON.parse` > 1 MB, regex rawan ReDoS, XLSX/PDF/gambar berat di proses web, hash password murni JavaScript, N+1, `Promise.all` tanpa batas, busy-wait, `Buffer.concat` besar, panggilan luar tanpa timeout, pembuatan `Worker` per permintaan, hashing berkas penuh di web, impor pustaka CPU-berat di luar modul yang ditetapkan |
| Argon2 | Argon2id native asinkron di belakang semaphore 2; `UV_THREADPOOL_SIZE=8`; `sharp` konkurensi 2 |
| Worker | Proses `worker` terpisah dari `app`. Antrean BullMQ: `mail` (konkurensi 5), `system` (2), `heavy` (pemroses *sandboxed* `useWorkerThreads: true`, konkurensi min(2, core − 1)) [VERIFIKASI]. `export-large` (XLSX > 5.000 baris) → `202` + job + berkas `EXPORT` 24 jam; ekspor ≤ 5.000 baris di-stream per batch |
| Browser | Parsing berkas impor (≤ 2.000 baris) di Web Worker browser; validasi baris dalam batch + jeda |
| Pengamatan | `monitorEventLoopDelay`: p99 ≤ 100 ms; peringatan Sentry bila terlampaui |
| Penegakan | ESLint (`n/no-sync`, `no-restricted-imports` untuk `worker_threads`/`child_process`/pustaka XLSX, `security/detect-unsafe-regex`, `no-await-in-loop`, `simlab/no-prisma-in-loop`), tes T-52 sampai T-58, daftar periksa review |
| Shutdown | `SIGTERM`: `app` mengubah health ke 503 lalu menyelesaikan permintaan berjalan; `worker` menyelesaikan atau mengembalikan job; `stop_grace_period` 30 detik |

### 14.7 Timeout semua aksi (v1.6)

Setiap operasi I/O mempunyai batas waktu; tidak ada `await` tanpa batas. Hierarki: **batas klien > deadline handler > timeout dependensi**, sehingga dependensi menyerah lebih dulu, lalu handler (504 `ERR_DEADLINE_EXCEEDED` dengan `request_id`), lalu klien. Dua belas **kelas timeout** (Abort klien / Deadline server): `Q_FAST` 8 s / 5 s, `Q_LIST` 10 s / 8 s, `Q_HEAVY` 15 s / 12 s, `M_STD` 20 s / 15 s, `M_HEAVY` 60 s / 45 s, `AUTH` 15 s / 10 s, `SIGN` 10 s / 8 s, `FILE` 120 s (idle 30 s), `EXPORT` 150 s / 120 s, `PUBLIC` 30 s / 20 s, `HEALTH` 3 s / 2 s, `STREAM` tanpa batas (heartbeat). Angka adalah titik awal [USULAN] dan harus diukur.

Pengaturan per lapisan (`07_API_STANDARD.md` Bagian 8.2): Caddy (`read_header`, `response_header_timeout`), Node (`keepAliveTimeout` 65 s, `headersTimeout` 66 s, `requestTimeout` 120 s), PostgreSQL (`statement_timeout` 10 s bawaan; `SET LOCAL statement_timeout` = deadline − 3 s dalam transaksi; `lock_timeout` 5 s; `idle_in_transaction_session_timeout` 20 s), Redis (`commandTimeout` 300 ms cache dan 1 s inti), S3 (2 s sambung, 15 s permintaan), SMTP (10/10/30 s), HaveIBeenPwned 2 s (gagal ⇒ lanjut, dicatat), Turnstile 3 s (gagal ⇒ tolak 503), job BullMQ memakai `withJobTimeout` per job (`JOB_TIMEOUTS`, mis. `export-large` 600 s). Peta timeout per operasi: `07_API_STANDARD.md` Lampiran A.

---

## 15. Testing Strategy

### 15.1 Piramida pengujian

| Level | Alat | Cakupan | Target |
| --- | --- | --- | --- |
| Unit | Vitest | Service (aturan bisnis), validator Zod, kebijakan hierarki akun, util (tanggal, HMAC, penomoran) | ≥ 70% pada service [USULAN] |
| Integrasi | Vitest + pemanggilan langsung Server Action (dengan konteks sesi uji) dan pemanggilan Route Handler REST (`GET` dengan `Request` uji) + PostgreSQL/Redis nyata (Docker/Testcontainers) | Action/rute + service + repository + constraint DB (exclusion, trigger, CHECK), ETag/304, cache, anggaran query | Semua action dan rute `GET` punya minimal satu tes sukses dan satu tes penolakan |
| Kontrak API | Lint OpenAPI (Redocly/Spectral) + tes drift `pnpm openapi:gen` | `09_openapi.json` selalu sama dengan kode (registri `defineRoute` dan `runAction`); contoh valid terhadap skema | Di CI |
| Komponen | Testing Library | Form kritis, tabel, dialog konfirmasi | Komponen bersama |
| E2E | Playwright | Alur kritis lintas halaman | Alur di 15.2 |
| Keamanan | `pnpm audit`, uji header, [OPSIONAL] OWASP ZAP baseline | Dependensi, header, XSS dasar | Di CI/berkala |
| Beban | k6 | 50 pengguna bersamaan pada alur utama | Sebelum rilis 1.0 |
| Aksesibilitas | axe (Playwright) | Halaman utama | Tanpa pelanggaran kritis |

### 15.2 Skenario wajib

| ID | Skenario | Level |
| --- | --- | --- |
| T-01 | Staf TKJ 1 tidak dapat membaca/mengubah aset TKJ 3 (list, get, update) | Integrasi |
| T-02 | Repository menolak dipanggil tanpa `scope` (tes reflektif seluruh fungsi repository ber-lab) | Unit/integrasi |
| T-03 | Kaprog tidak dapat mengubah/menonaktifkan/menghapus Creator Web (lewat UI, endpoint `/api/auth/admin/*` langsung, dan trigger DB) | Integrasi |
| T-04 | Creator Web tidak dapat mengubah role sendiri; hanya CW dapat `admin.setRole` | Integrasi |
| T-05 | Dua persetujuan bentrok bersamaan: hanya satu berhasil | Integrasi (konkurensi) |
| T-06 | Stok terakhir diserahkan dua staf bersamaan: tidak negatif | Integrasi (konkurensi) |
| T-07 | Rate limit login/lupa password/laporan publik mengembalikan 429 | Integrasi |
| T-08 | Magic link: sekali pakai, kedaluwarsa, akun dihapus → ditolak; endpoint publik `/sign-in/magic-link` ditolak | Integrasi |
| T-09 | 2FA: kode salah, backup code sekali pakai, Creator Web tanpa 2FA dibatasi | Integrasi + E2E |
| T-10 | Upload tidak valid (ekstensi ganda, magic bytes tidak cocok, terlalu besar) ditolak | Integrasi |
| T-11 | Form publik: captcha gagal, honeypot terisi, foto terlalu besar | Integrasi |
| T-12 | `audit_logs` tidak dapat di-UPDATE/DELETE oleh role aplikasi | Integrasi (DB) |
| T-13 | Pengguna biasa hanya menerima log miliknya walau memanipulasi filter | Integrasi |
| T-14 | Arsip ruangan ditolak bila ada aset aktif/jadwal mendatang/peminjaman aktif | Integrasi |
| T-15 | Generator jadwal berulang idempoten dan menolak bentrok | Integrasi |
| T-16 | Template email Handlebars dirender benar (snapshot) dan melakukan escape | Unit |
| T-17 | E2E: login → 2FA → buat aset → ajukan peminjaman → setujui → terlihat di kalender | E2E |
| T-18 | E2E: peminjaman alat dari pengajuan sampai pengembalian | E2E |
| T-19 | E2E: murid kirim laporan → staf verifikasi → selesai | E2E |
| T-20 | E2E: undangan user → magic link → atur password → setup 2FA (wajib bila Creator Web, opsional untuk peran lain) → login | E2E |
| T-21 | Kaprog memanggil `/api/auth/admin/ban-user`, `set-role`, `remove-user` atas Creator Web atau Kaprog lain: ditolak dan data tidak berubah | Integrasi (keamanan) |
| T-22 | Rate limit login per IP di belakang proxy: IP berbeda tidak berbagi satu bucket | Integrasi |
| T-23 | Ubah role atau nonaktifkan user mencabut sesi aktif target | Integrasi |
| T-24 | Creator Web tanpa 2FA: semua action dan rute `GET` ditolak `ERR_TWO_FACTOR_REQUIRED` kecuali setup 2FA, profil, dan keluar; Kaprog dan peran lain tanpa 2FA tidak dibatasi | Integrasi |
| T-25 | Server Action dipanggil langsung tanpa sesi, dengan sesi tanpa permission, dan dengan `lab_id` di luar scope: hasil `status: "error"` (`ERR_SESSION_INVALID`/`ERR_FORBIDDEN`/`ERR_NOT_FOUND`) dan data tidak berubah | Integrasi (keamanan) |
| T-26 | Aturan batas layer: lint gagal bila Client Component mengimpor `services/` atau `lib/db`, bila `actions/` mengimpor repository, atau bila domain mengimpor internal domain lain | Lint/CI |
| T-27 | Kaprog dan peran non-Creator Web lain memanggil `/api/auth/admin/*` apa pun serta Server Action `inviteUser`, `deleteUser`, `restoreUser`, `assignLabs`, `reset2fa`: ditolak, data tidak berubah, menu Pengguna tidak tampil | Integrasi (keamanan) |
| T-28 | Soft delete: `deleteUser` mengisi `deleted_at`, `banned`, mencabut sesi, dan riwayat/log tetap terhubung; `/admin/remove-user` ditolak; `DELETE FROM users` ditolak trigger; FK `RESTRICT` menolak penghapusan baris yang dirujuk | Integrasi (DB + keamanan) |
| T-29 | Pemulihan: hanya Creator Web; user kembali Menunggu aktivasi, password lama tidak berlaku, magic link pemulihan sekali pakai dan kedaluwarsa 48 jam, assignment lab tidak kembali; Staf/Kepala Lab tanpa assignment tidak melihat data lab apa pun dan Kaprog melihat semua lab; mengundang email milik akun terhapus menghasilkan 409 `ERR_EMAIL_TAKEN` dengan `errors[0].context.is_deleted = true` | Integrasi + E2E |
| T-30 | Kebijakan 2FA: Kaprog tanpa 2FA dapat memakai panel; setelah mengaktifkan 2FA di Pengaturan, login berikutnya menuntut TOTP atau backup code | Integrasi + E2E |
| T-31 | Break-glass: skrip menolak email yang bukan Creator Web, menghapus data 2FA, mencabut sesi, menulis audit `breakglass.2fa_reset`, dan memaksa setup 2FA saat login berikutnya | Integrasi |
| T-32 | Kuota storage: `initUpload` ditolak `ERR_QUOTA_EXCEEDED` tepat saat `PENDING` + `READY` + ukuran melebihi `STORAGE_QUOTA_MB`; dua `initUpload` bersamaan pada sisa kuota terakhir hanya satu yang lolos; kuota turun setelah objek dipurge; form publik tunduk pada kuota yang sama | Integrasi (konkurensi) |
| T-33 | Keputusan peminjaman tercatat: approve/reject lab dan alat mengisi `decided_by`/`approved_by` dan audit dalam transaksi yang sama; CW, KP, KL, dan SL dapat menyetujui peminjaman yang dicatatnya sendiri (KL dan SL hanya di lab scope; di luar scope ditolak) dengan `self_approved` pada audit; user tanpa assignment lab ditolak mencatat maupun menyetujui | Integrasi |
| T-34 | Peminjaman atas nama: CW/KP/KL/SL (dalam lab scope) dapat membuat untuk GURU/MURID/LAINNYA; `borrower` wajib (nama tidak boleh kosong) dan MURID wajib kelas; `approve_immediately` mengisi `created_by` = `decided_by` dan audit `direct_approval`; bentrok tetap ditolak | Integrasi |
| T-35 | Arsip: transisi ke status akhir mengisi `archived_at` pada transaksi yang sama; CK DB menolak kombinasi tidak konsisten; `list` default tidak memuat arsip dan `archived: true` memuat; baris arsip tidak dapat diubah | Integrasi (DB) |
| T-36 | Jam operasional: pengajuan peminjaman lab di luar 07.00–17.00 WIB ditolak sesuai `app_settings` | Integrasi |
| T-37 | Pengelolaan ruangan: Kaprog, Kepala Lab, dan Staf ditolak pada `createLab`/`updateLab`/`archiveLab`/`deleteLab` dan halaman `/ruangan`; hanya Creator Web berhasil; Kaprog tetap dapat memilih lab di fitur lain (`lab:read`) | Integrasi |
| T-38 | Tanpa akun guru: nilai role `peminjam` ditolak (CK `chk_users_role`, `admin.setRole`, dan undangan); undangan hanya menawarkan empat role; baris peminjaman tidak punya kolom pemohon-berakun dan `borrower_name` kosong ditolak | Integrasi (DB + hook) |
| T-39 | Kepala Lab setingkat Kaprog dalam lab scope: KL dapat `audit:read-all`/`audit:export` hanya untuk `lab_id` dalam assignment (log tanpa `lab_id` hanya miliknya), `report:delete` hanya di lab scope, dan ditolak pada `dashboard:view-server`, `storage:view-usage`, `category:manage`, `settings:update-operational` | Integrasi |
| T-40 | `GET` pertama lalu `GET` dengan `If-None-Match` | Integrasi (cache) |
| T-41 | Ubah data (Server Action) lalu `GET` dengan ETag lama: 200 dengan data baru dan ETag berbeda, tidak pernah 304 | Integrasi (cache) |
| T-42 | Matriks tag: setiap `invalidates` aksi mencakup dependensi semua `GET` yang datanya berubah (49 aksi) | Integrasi (cache) |
| T-43 | Pengguna TKJ1 dan TKJ3 dengan URL sama: ETag berbeda, ETag satu pengguna tidak menghasilkan 304 untuk yang lain; lab di luar scope = 404 | Integrasi (keamanan, cache) |
| T-44 | `If-None-Match` benar tanpa sesi: 401, bukan 304 | Integrasi (keamanan) |
| T-45 | Redis cache dimatikan: `GET` tetap 200 (`X-Cache: BYPASS`), ETag hash isi; pulih ⇒ `cache:epoch` naik | Integrasi (ketahanan) |
| T-46 | `FLUSHALL` pada `redis-cache`: cache miss tanpa data salah; Redis inti tidak terpengaruh | Integrasi (ketahanan) |
| T-47 | 100 permintaan serentak setelah invalidasi: satu query database (single-flight) | Integrasi (cache) |
| T-48 | Logout lalu login pengguna lain pada browser yang sama: IndexedDB kosong, data pengguna pertama tidak terbaca | E2E |
| T-49 | Anggaran query per endpoint dan skala N=5 versus N=50 menghasilkan jumlah query sama dan dalam anggaran (29 `GET`) | Integrasi (kinerja) |
| T-50 | Worker mengubah status peminjaman: klien melihat perubahan pada pengambilan ulang berikutnya | Integrasi (cache) |
| T-51 | Gambar dibuka dua kali: permintaan kedua tidak keluar jaringan (cache HTTP, `immutable`) | E2E |
| T-52 | Beban campuran: ekspor `export-large` 10.000 baris bersamaan dengan 50 `GET`/detik; p95 `GET` dalam anggaran dan event loop delay p99 ≤ 100 ms | Beban |
| T-53 | 20 hash Argon2 serentak: paling banyak 2 berjalan; `GET` lain tidak melambat melewati anggaran | Beban |
| T-54 | Impor 2.000 baris: event loop delay p99 ≤ 100 ms selama validasi | Integrasi (kinerja) |
| T-55 | Job `export-large` melewati batas waktu: dibatalkan, kegagalan tercatat, tidak ada berkas yatim | Integrasi |
| T-56 | ESLint: berkas sampel dengan `readFileSync`, `child_process`, atau `await` di perulangan gagal lint | Lint/CI |
| T-57 | `SIGTERM` pada `app` saat ada permintaan berjalan: permintaan selesai, health 503 sebelum berhenti, tanpa 502 | Integrasi (operasional) |
| T-58 | `SIGTERM` pada `worker` saat job berjalan: job selesai atau kembali ke antrean, tidak ada job hilang | Integrasi (operasional) |
| T-59 | Build produksi dan staging tidak pernah mengeluarkan blok `debug` walau `API_DEBUG=true` dan header `X-Debug: 1` dikirim; aplikasi menolak boot bila `API_DEBUG=true` di luar development | Integrasi (keamanan) |
| T-60 | Tes kontrak: setiap respons nyata (REST dan Server Action) valid terhadap skema OpenAPI; urutan kunci amplop tetap; `code` sama dengan status HTTP (REST); `request_id` berpola `req-<UUID v4>`; `timestamp` berpola `YYYY-MM-DDTHH:mm:ssZ`; semua kunci `snake_case` (kecuali peta data) | Kontrak |
| T-61 | Paginasi: bawaan `page=1`, `per_page=10`, maksimum 100; `total_items` dan `total_pages` benar; `links.previous` null di halaman 1 dan `links.next` null di halaman terakhir; halaman di luar rentang → 200 `data: []`; `page × per_page` > 50.000 → 422 `max_offset`; urutan stabil antar halaman (pemecah seri `id`); HIT cache memberi `pagination` identik tanpa menjalankan `COUNT` | Integrasi |
| T-62 | Katalog error: setiap `error_code` memiliki status dan pesan tetap sesuai `error-codes.ts`; respons error nyata tidak menyimpang; `errors` selalu larik; tidak ada kode di luar katalog | Kontrak |
| T-63 | Pemetaan Zod → `rule`: matriks kasus per jenis isu Zod 4 (`invalid_type` dengan `required` lewat penelusuran input, `too_small`/`too_big` per `origin`, `invalid_format` per `format`, `unrecognized_keys` satu item per kunci, `custom` dengan `params.rule`, dan pengaman `invalid_input`) menghasilkan `rule` dari kosakata tertutup (31) dan pesan dari `validation-messages.ts`; jalur `field` berformat `snake_case`; dijalankan ulang tiap `zod` dinaikkan (acuan: 38 kasus pada Zod 4.0.0, 07 Bagian 5.3.1) | Unit |
| T-64 | ETag tidak bergantung pada `request_id`, `timestamp`, atau `message`: dua `GET` identik berturut-turut menghasilkan ETag sama dan permintaan kedua dengan `If-None-Match` mendapat 304 | Integrasi (cache) |
| T-65 | Bentuk hasil Server Action: sukses memuat `invalidated_tags` dan `redirect_to`, error tidak; transport 200 dengan `code` semantik; replay idempotensi mengembalikan `data` yang sama dengan `request_id` dan `timestamp` baru | Integrasi |
| T-66 | `fromAuthError()`: galat Better Auth (`{ code, message }`) dipetakan ke `error_code` katalog; galat hook kebijakan memakai `error_code` katalog sebagai `code`; kode tak dikenal → `ERR_INTERNAL_SERVER_ERROR` tanpa membocorkan pesan asli | Unit |

### 15.3 Data uji dan quality gate

Fixture dan seed uji deterministik (lab, role, user per peran); pembuat data (factory) untuk entitas; database uji dibersihkan per suite. `tests/helpers/action-context.ts` menyiapkan sesi uji agar `headers()` tersedia saat Server Action dipanggil langsung dari Vitest [ASUMSI; VERIFIKASI cara mensimulasikan `next/headers`]. **Quality gate CI**: lint, typecheck, tes unit/integrasi, build, audit dependensi, dan E2E alur kritis harus lolos sebelum merge.

### 15.4 UAT dan checklist rilis

UAT dengan Kaprog, Kepala Lab TIK, Staf 1, dan Staf 2 memakai skenario acceptance criteria PRD Bagian 12. Checklist rilis: backup terbaru, migrasi diuji di staging, uji restore bulan ini, secret produksi terpasang, 2FA aktif untuk Creator Web, `STORAGE_QUOTA_MB` produksi terisi, health check hijau, Sentry menerima event uji.

---

## 16. Design Decisions

Format ADR ringkas: **Konteks → Opsi → Keputusan → Konsekuensi**.

**ADR-01 Monolith (berlapis per domain), bukan microservices**
Konteks: tim kecil, skala puluhan pengguna. Opsi: monolith, microservices, backend terpisah. Keputusan: satu monolith dengan batas domain di tiap layer dan worker terpisah. Konsekuensi: operasional sederhana; disiplin batas layer dan domain harus ditegakkan lint; ekstraksi layanan di masa depan masih mungkin.

**ADR-02 (digantikan oleh ADR-18) tRPC sebagai satu-satunya jalur API internal; tanpa Server Actions untuk mutasi**
Status: **digantikan pada v1.2.** Keputusan awal (v1.0 dan v1.1): semua operasi lewat tRPC agar guard, rate limit, dan audit seragam. Alasan penggantian dan keputusan baru: lihat ADR-18.

**ADR-03 Better Auth sebagai fondasi autentikasi dan RBAC (plugin admin + twoFactor + magicLink); hanya lab scope yang kustom**
Konteks: pemilik produk mewajibkan semua yang berkaitan dengan autentikasi memakai Better Auth, bukan auth buatan sendiri. Versi 1.0 membangun tabel role/permission, undangan, lockout, dan enkripsi sendiri. Opsi: (a) auth kustom di atas Better Auth, (b) plugin `admin` untuk RBAC dan user, (c) plugin `organization` (tim = lab). Keputusan: (b); role tetap di kode lewat `createAccessControl`; undangan lewat `admin.createUser` + `magicLink`; rate limit, sesi, 2FA, dan reset password bawaan; lab scope tetap tabel domain (`user_lab_assignments`) karena Better Auth tidak punya otorisasi per objek. Konsekuensi: kode auth jauh lebih sedikit; ketergantungan pada API Better Auth meningkat (kunci versi, tes integrasi); empat pengecualian kustom tercatat di `04_AUDIT.md` Bagian 6.

**ADR-04 (digantikan oleh ADR-20) MinIO (S3-compatible) sebagai storage; UploadThing ditolak**
Status: **digantikan pada v1.3.** Keputusan awal: MinIO lewat abstraksi S3, UploadThing ditolak. Penolakan UploadThing tetap berlaku (satu sistem storage on-premise); produk S3-compatible diganti SeaweedFS atas permintaan pemilik produk (ADR-20).

**ADR-05 Handlebars sebagai engine email; React Email ditolak**
Keputusan sesuai permintaan pemilik produk. Konsekuensi: template `.hbs` di `src/lib/mail/views` (dapat diedit non-React), perlu uji snapshot dan helper terbatas; tanpa pratinjau komponen React.

**ADR-06 Antrean: BullMQ (Redis) sebagai default; QStash/Inngest sebagai adapter opsional**
Konteks: Redis sudah ada; server mungkin hanya terjangkau di jaringan sekolah sehingga layanan antrean eksternal (QStash/Inngest) yang memanggil endpoint HTTP aplikasi tidak dapat menjangkau. Opsi: BullMQ, QStash, Inngest. Keputusan: antarmuka `QueueProvider`; implementasi default BullMQ dengan worker terpisah; adapter QStash/Inngest disiapkan bila server publik. Konsekuensi: tidak ada dependensi eksternal tambahan; perlu satu proses worker; job terjadwal memakai repeatable jobs. **[OPEN]** konfirmasi apakah server dapat diakses dari internet.

**ADR-07 Redis untuk rate limit, secondary storage Better Auth, cache lab scope, dan metrik terbaru**
Keputusan: jalur auth memakai `rateLimit` bawaan Better Auth (storage Redis); jalur non-auth memakai `rate-limiter-flexible` dengan `RateLimiterRedis` dan `insuranceLimiter`. Konsekuensi: satu mekanisme per jalur; konsisten lintas instance; fallback memori hanya sebagai pengaman. **Revisi v1.6**: Redis dipisah menjadi dua instance menurut peran (ADR-26).

**ADR-08 cacheTag (Cache Components) untuk data bersama; TanStack Query untuk cache klien**
Keputusan: cache server hanya untuk agregat bersama yang tidak membaca sesi; otorisasi di luar fungsi cache. Konsekuensi: invalidasi lewat tag pada mutasi; data per pengguna tidak di-cache bersama. **Revisi v1.6**: invalidasi dipusatkan di `invalidateTags()` dan cache respons REST memakai versi tag Redis (ADR-26).

**ADR-09 Lab scope eksplisit di repository, bukan Prisma extension otomatis**
Opsi: extension otomatis, row-level security PostgreSQL, helper eksplisit. Keputusan: helper `withLabScope` wajib + tes reflektif. Konsekuensi: kode sedikit lebih panjang tetapi perilaku terlihat dan teruji; RLS dapat ditambahkan kelak sebagai lapisan tambahan.

**ADR-10 Audit sinkron dalam transaksi untuk mutasi data**
Opsi: asinkron via antrean, sinkron. Keputusan: sinkron. Konsekuensi: tidak ada perubahan tanpa jejak; sedikit tambahan latensi; peristiwa non-kritis boleh via antrean.

**ADR-11 Monitoring server lewat collector job**
Opsi: query langsung saat halaman dibuka, collector terjadwal, Prometheus/Grafana. Keputusan: collector worker (`systeminformation`) → snapshot DB + Redis. Konsekuensi: grafik historis ringan tanpa stack tambahan; presisi terbatas; dapat diganti node-exporter kelak.

**ADR-12 Pengganti paket Express (helmet/cors) dan crypto-js**
Keputusan: header via `next.config.ts` + `proxy.ts`; CORS same-origin; secret auth dienkripsi oleh Better Auth, `node:crypto` hanya untuk HMAC. Konsekuensi: lebih sedikit dependensi dan lebih sesuai ekosistem Next.js.

**ADR-13 Hash password Argon2id**
Keputusan: `@node-rs/argon2` (prebuilt) atau `argon2` dipasang lewat `emailAndPassword.password.hash/verify` (titik ekstensi resmi Better Auth), parameter awal sesuai patokan OWASP, disetel ulang dengan benchmark di server sekolah. Konsekuensi: penyetelan memori/waktu mengikuti kapasitas server.

**ADR-14 Jadwal berulang dimaterialisasi**
Keputusan: satu baris per sesi di `lab_schedules` hasil RRULE (horizon berjalan). Konsekuensi: constraint bentrok di DB bekerja; perlu job memperpanjang horizon dan penanganan perubahan seri.

**ADR-15 Undangan = `admin.createUser` + magic link, tanpa tabel undangan**
Opsi: tabel undangan kustom, undangan plugin `organization`, `createUser` + `magicLink`. Keputusan: akun dibuat tanpa password dan diaktifkan lewat magic link 48 jam; status undangan diturunkan dari `email_verified`, `banned`, `deleted_at`, dan `email_logs`; tidak ada kompensasi hapus fisik bila langkah lanjutan gagal (akun tetap Menunggu aktivasi dan undangan dikirim ulang atau akun di-soft-delete, ADR-21). Konsekuensi: tidak ada tabel/token/endpoint undangan sendiri; "kedaluwarsa" adalah status turunan; perlu [VERIFIKASI] pembuatan user tanpa password.

**ADR-16 Hierarki akun ditegakkan di hook Better Auth**
Konteks: endpoint `/api/auth/admin/*` dapat dipanggil langsung. Keputusan: aturan aktor-target di `hooks.before` dan `databaseHooks`, trigger DB sebagai lapis terakhir, Server Action dan rute REST tidak mengulang aturan. **Revisi v1.3**: Kaprog tidak lagi mengelola user, sehingga `/admin/*` hanya untuk Creator Web dan aturan menyempit menjadi: pemanggil harus Creator Web, akun Creator Web terlindungi, tidak ada ubah role sendiri, dan hapus permanen diblokir. Konsekuensi: satu tempat per aturan; wajib tes keamanan yang memanggil endpoint langsung (T-21, T-27).

**ADR-17 Plugin `organization` tidak dipakai**
Alasan: satu tenant; akan ada dua sumber role dan dua definisi access control; undangan organisasi mewajibkan penerima sudah login padahal sign-up publik dimatikan; `teamId` undangan hanya satu sedangkan satu user dapat memegang beberapa lab; tim tidak memberi otorisasi per objek. Konsekuensi: lab scope tetap tabel domain. Dapat ditinjau ulang bila menjadi multi-sekolah [OPEN].

**ADR-18 Server Actions untuk mutasi; baca klien lewat jalur terpisah; satu lapisan `services/` dan satu guard** (bagian baca diubah oleh ADR-25 pada v1.6: tRPC diganti REST `GET /api/v1`)
Konteks: pemilik produk meminta struktur folder mengikuti praktik umum Next.js dengan layer `actions/` (Server Actions) dan `services/` (pengambilan data dan logika). Opsi: (a) tRPC untuk semua operasi (ADR-02 lama), (b) Server Actions untuk mutasi dan tRPC untuk query klien, (c) Server Actions untuk mutasi dan baca tanpa tRPC. Keputusan: (b). Mutasi lewat `src/actions/*` yang dibungkus `runAction` (guard, validasi Zod, service, invalidasi cache, `ActionResult`); query interaktif di klien lewat tRPC + TanStack Query; Server Component membaca langsung dari `services/*-queries`; semuanya memakai `services/` dan guard yang sama (`services/access/guards.ts`). Login, 2FA, dan reset password tetap lewat `authClient` agar rate limit bawaan Better Auth berlaku. Konsekuensi: mutasi lebih sederhana dan sesuai kebiasaan Next.js; keseragaman guard, audit, dan error bergantung pada disiplin memakai `runAction` (ditegakkan lint dan tes T-25); Server Action adalah endpoint POST yang dapat dipanggil langsung sehingga otorisasi wajib di dalam action; hasil dibungkus `ActionResult`; tipe end-to-end untuk baca klien kini dari tipe DTO bersama (`types/dto`) dan skema Zod, bukan dari tRPC (ADR-25); cache klien (TanStack Query) dan cache server (tag) diinvalidasi eksplisit setelah action sukses (ADR-26). Bagian mutasi ADR ini tidak berubah.

**ADR-20 SeaweedFS (Docker) menggantikan MinIO; kuota storage dua lapis lewat `.env`**
Konteks: pemilik produk meminta MinIO diganti SeaweedFS dengan Docker, kuota 1 GB untuk development, dan kuota production diatur lewat `.env`. Opsi: (a) SeaweedFS lewat gateway S3, (b) tetap MinIO, (c) Garage. Keputusan: (a) di belakang abstraksi `StorageProvider`; kuota total `STORAGE_QUOTA_MB` dicek aplikasi di `initUpload` (otoritatif, memakai penjumlahan `storage_objects` `PENDING` + `READY` dan kunci advisory), ditambah quota bucket SeaweedFS (`s3.bucket.quota` + enforce berkala) sebagai pengaman kedua yang lunak. Konsekuensi: batas dapat diubah tanpa deploy ulang kode; perilaku quota SeaweedFS tertunda sehingga tidak boleh menjadi satu-satunya kontrol; beberapa fitur presigned (`content-length-range`, CORS, lifecycle) harus diverifikasi (Lampiran H) dengan fallback `HEAD` di `confirmUpload`.

**ADR-21 User tidak pernah dihapus fisik; soft delete dengan pemulihan oleh Creator Web**
Konteks: hard delete memutus jejak log dan riwayat, dan email yang pernah terdaftar tidak dapat diundang ulang bila akun tersisa. Better Auth tidak memiliki soft delete bawaan. Opsi: (a) hard delete bila tanpa riwayat (v1.1), (b) soft delete (`deleted_at` + ban) dengan pemulihan, (c) anonimisasi. Keputusan: (b). `deleted_at` ditambahkan sebagai additionalField (`input: false`), akun di-ban, sesi dicabut, `/admin/remove-user` diblokir di hook, trigger DB menolak `DELETE`, FK aktor memakai `RESTRICT`. Pemulihan hanya oleh Creator Web: `deleted_at` dikosongkan, akun kembali Menunggu aktivasi, password lama dikosongkan, magic link pemulihan dikirim; assignment lab tidak otomatis kembali. Konsekuensi: email terkunci sampai dipulihkan (undangan ulang ditolak dengan petunjuk); daftar user default menyembunyikan akun dihapus; perlu verifikasi `setPassword` pasca-pemulihan (Lampiran H).

**ADR-22 2FA wajib hanya untuk Creator Web; prosedur break-glass**
Konteks: pemilik produk menetapkan 2FA (authenticator + backup code + password) wajib hanya untuk Creator Web dan opsional untuk Kaprog serta lainnya (diaktifkan di Pengaturan). Opsi: (a) wajib peran global (v1.1/v1.2), (b) wajib Creator Web saja, (c) wajib semua. Keputusan: (b), diatur oleh `TWO_FACTOR_REQUIRED_ROLES = ['creator_web']`. Karena tidak ada pihak lain yang dapat mereset 2FA Creator Web, disediakan skrip break-glass server-only dan teraudit (Bagian 10.9). Konsekuensi: akun Kaprog berhak istimewa dapat tanpa 2FA (risiko dicatat dan **diterima pemilik produk pada 25 Okt 2026**, mitigasi: anjuran, sesi terbatas, tinjauan status 2FA); skrip hanya dijalankan Creator Web; 2FA opsional memengaruhi uji alur login (T-30).

**ADR-23 Arsip peminjaman otomatis berbasis `archived_at`, bukan status baru**
Konteks: peminjaman selesai/dikembalikan harus hilang dari tabel utama tetapi tetap utuh untuk laporan dan audit. Opsi: (a) status `ARSIP`, (b) kolom `archived_at` yang diisi otomatis saat status akhir, (c) filter UI saja. Keputusan: (b) dengan CK `status akhir ⇔ archived_at terisi` dan indeks parsial `WHERE archived_at IS NULL`; tab Arsip read-only memakai `archived: true`. Konsekuensi: status tetap menjelaskan akhir cerita (SELESAI/DITOLAK/DIBATALKAN/DIKEMBALIKAN); tidak ada fitur kembalikan dari arsip pada rilis 1.0 [OPEN].

**ADR-19 Struktur folder berlapis (layered) dengan subfolder domain**
Konteks: rancangan v1.1 memakai `src/modules/<fitur>/` (komponen, hook, router, service, repository dalam satu folder per fitur) dan `src/server/` untuk infrastruktur. Pemilik produk meminta struktur yang mengikuti praktik umum Next.js (`app`, `components`, `actions`, `config`, `hooks`, `lib`, `services`, `styles`, `types`). Opsi: (a) per-fitur penuh (`modules/`), (b) berlapis per jenis file dengan subfolder domain, (c) berlapis datar tanpa subfolder domain. Keputusan: (b). Konsekuensi: struktur dikenali komunitas Next.js dan mudah dipelajari; satu fitur tersebar di beberapa layer (diatasi peta domain di Bagian 5.2 dan konvensi nama di Bagian 5.5); batas domain tidak lagi ditegakkan oleh satu folder sehingga bergantung pada lint (`services/<domain>/index.ts` sebagai public API dan matriks impor Bagian 5.4); fitur baru cukup menambah file di tiap layer (Bagian 5.6).

**ADR-24 Tanpa akun guru/peminjam; semua peminjaman dicatat pengelola; Kepala Lab setingkat Kaprog**
Konteks: pemilik produk menetapkan (29 Okt 2026) bahwa guru dan murid tidak memiliki akun; peminjaman lab dan alat dicatat oleh Creator Web, Kaprog, Kepala Lab, atau Staf, yang menyetujui dan bertanggung jawab atas semuanya, dan Kepala Lab setingkat Kaprog tetapi hanya untuk lab yang ditugaskan. Opsi: (a) role `peminjam` dipertahankan untuk guru, (b) tanpa akun peminjam, semua peminjaman atas nama, (c) form publik peminjaman tanpa login. Keputusan: (b). Role menjadi empat; `lab_bookings.requester_id` dan `equipment_loans.borrower_id` dihapus; `borrower_name` wajib; permission `*:read-own`, `*:create`, `*:cancel-own`, `dashboard:view-own`, dan `asset:read-availability` dihapus; email peminjaman hanya ke pengelola; KL memegang hak KP pada resource berbasis lab (dibatasi lab scope). Konsekuensi: tidak ada pengelolaan akun guru, permukaan serangan lebih kecil, dan pertanggungjawaban selalu jelas lewat `created_by` dan `decided_by`; pengelola memikul beban pencatatan dan tidak ada notifikasi ke peminjam. Form publik peminjaman (opsi c) tetap ditunda dan dapat ditinjau ulang [OPEN]. Hak KL atas data global [ASUMSI].


**ADR-25 Jalur baca klien = REST `GET /api/v1` ber-ETag; tRPC keluar dari jalur baca**
Konteks: pemilik produk (31 Okt 2026) meminta alur cache berbasis `ETag`, `If-None-Match`, dan `304 Not Modified` untuk kinerja dan timeout, serta dokumentasi OpenAPI dalam JSON. Opsi: (a) tetap tRPC untuk query dan menambah ETag manual, (b) REST `GET /api/v1` untuk baca dengan mutasi UI tetap Server Action, (c) REST untuk semua operasi termasuk mutasi. Keputusan (dikonfirmasi pemilik produk): (b). Semua pembacaan interaktif memakai `GET` yang dibungkus `defineRoute` (guard, validasi Zod, deadline, ETag/304, cache Redis); mutasi UI tetap Server Action; Server Component tetap membaca langsung dari `services/*-queries`; tRPC tidak dipakai (ditunda, opsional); Axios tetap ditolak (`fetch` lewat `apiGet()`). Konsekuensi: `ETag`, `Cache-Control`, `Vary`, dan `304` adalah mekanisme HTTP `GET` yang tidak wajar dipaksakan lewat tRPC; seluruh kontrak baca terdokumentasi di `09_openapi.json`; hilangnya inferensi tipe otomatis tRPC diganti DTO dan skema Zod bersama serta tes kontrak; dua jalur (Server Action dan REST) tetap memakai guard dan `services/` yang sama sehingga aturan akses tidak ganda.

**ADR-26 Cache Redis berversi, dua instance Redis, dan satu pintu invalidasi `invalidateTags()`**
Konteks: cache harus cepat, tidak boleh menyajikan data basi sesudah mutasi (termasuk perubahan dari worker), tidak boleh menggusur kunci penting (BullMQ, sesi, rate limit), dan frontend serta backend harus tersinkron. Opsi: (a) satu Redis dengan kebijakan LRU, (b) satu Redis `noeviction` untuk semua, (c) dua instance menurut peran. Keputusan: (c). `redis` inti (`noeviction`, AOF) menyimpan BullMQ, sesi, rate limit, idempotensi, kunci, versi tag `cv:*`, `cache:epoch`, `tagclock`; `redis-cache` (`allkeys-lru`, 128 MB, tanpa persistensi) menyimpan isi respons `rc:{BUILD_ID}:{routeId}:{hash}`. Kunci berversi (versi dibaca **sebelum** query database) sehingga entri lama tidak pernah dibaca lagi; single-flight mencegah *stampede*; *circuit breaker* mengalihkan ke `BYPASS` dengan ETag hash isi bila Redis cache gagal dan menaikkan `cache:epoch` saat pulih. `invalidateTags(list, ctx)` adalah satu-satunya jalan invalidasi (naikkan `cv:*`, tulis `tagclock`, publikasi, `updateTag`/`revalidateTag`, daftar tag ke klien lewat `ActionResult.invalidated_tags`), selalu setelah commit dan sebelum aksi mengembalikan hasil. Konsekuensi: satu instance tambahan di Compose; kehilangan `redis-cache` hanya menurunkan kecepatan; bentuk `cacheHandlers` Next.js dan perilaku `updateTag` perlu diverifikasi saat implementasi (fallback: satu instance `app` dengan `cacheLife` pendek) [VERIFIKASI]. Rincian: `06_CACHING_PERFORMANCE.md`.

**ADR-27 (bentuk amplop digantikan ADR-29 pada v1.7) Standar request/respons, katalog status HTTP, dan timeout per kelas operasi**
Konteks: pemilik produk meminta standardisasi request dan respons, status HTTP standar (2xx/3xx/4xx/5xx), timeout untuk semua aksi, dan OpenAPI. Opsi untuk bentuk error: (a) `application/problem+json` murni (RFC 9457), (b) amplop `{ ok, data, meta }` / `{ ok: false, error }` dengan isi `error` yang dipetakan ke anggota RFC 9457. Keputusan: (b); status HTTP tetap bermakna pada REST (bukan "selalu 200"), Server Action tetap `ActionResult` dengan transport 200. Timeout dipilih per **kelas operasi** (12 kelas), bukan per endpoint, dengan hierarki klien > deadline handler > dependensi. `error_code` stabil (53 kode sejak v1.7; semula `appCode`). `09_openapi.json` dihasilkan dari registri `defineRoute` dan `runAction`. Konsekuensi: satu klien dan satu pola tes untuk sukses dan gagal; `application/problem+json` dapat ditambahkan lewat negosiasi `Accept` bila ada integrasi eksternal [OPSIONAL]; semua angka timeout adalah usulan yang harus diukur. Rincian: `07_API_STANDARD.md`. **Catatan v1.7**: bentuk amplop (opsi b) dan pemetaan ke RFC 9457 digantikan oleh ADR-29; keputusan status HTTP bermakna, kelas timeout, dan OpenAPI tetap berlaku.

**ADR-28 Aturan blocking/non-blocking; thread hanya di proses worker**

Konteks: Node.js menjalankan JavaScript pada satu thread; pekerjaan CPU di proses web menghambat semua pengguna. Pemilik produk meminta multi-threading untuk worker dengan aturan blocking dan non-blocking yang jelas. Opsi: (a) `worker_threads` ad hoc di proses web, (b) semua pekerjaan berat di proses `worker` terpisah dengan thread terisolasi untuk antrean `heavy`, (c) layanan terpisah. Keputusan: (b). Proses web hanya melakukan I/O `async` dan CPU di bawah anggaran (≤ 20 ms; 20 sampai 50 ms dipecah per batch); CPU berat dipindah ke job `heavy` (sandboxed `useWorkerThreads`), ke Web Worker browser (parsing impor), atau diubah menjadi stream; pembuatan `Worker` di proses web dilarang (NB-12). Aturan NB-01 sampai NB-14 ditegakkan ESLint dan tes T-52 sampai T-58. Konsekuensi: pemroses `heavy` harus berupa berkas JavaScript hasil build; konkurensi `heavy` dibatasi min(2, core − 1); perilaku `useWorkerThreads` BullMQ diverifikasi di versi terpasang [VERIFIKASI]. Rincian: `08_CONCURRENCY.md`.

**ADR-29 Amplop respons seragam `status`/`code`/`request_id` dan pengecualian Better Auth**
Konteks: pemilik produk (4 Nov 2026) meminta format respons standar yang lebih baik dan konsisten dengan penulisan kata yang sama di semua tempat, dengan referensi: sukses `{ status, code, message, request_id, timestamp, data, pagination }` dan error `{ status, code, message, error_code, request_id, timestamp, errors, debug }`. Opsi: (a) mempertahankan `{ ok, data, meta }` v1.6 dengan pemetaan RFC 9457, (b) memakai format referensi untuk semua JSON yang dibuat aplikasi, (c) memakai format referensi dan membungkus juga Better Auth. Keputusan: (b). `code` selalu status HTTP; `error_code` berawalan `ERR_` dan stabil; validasi menjadi 422 dengan `errors[]` (`field`, `rule`, `message`); semua kunci, parameter query, dan parameter path `snake_case`; `request_id` `req-<UUID v4>`; `timestamp` ISO 8601 UTC tanpa milidetik; `debug` hanya pada development (`APP_ENV` dan `API_DEBUG`, tanpa header atau query pengaktif). Server Action memakai amplop yang sama ditambah `invalidated_tags` dan `redirect_to`. Tanpa amplop: 304, berkas, unduhan, ekspor sinkron, QR, SSE, dan `/api/auth/*` (Better Auth). Opsi (c) ditolak karena membungkus Better Auth mematahkan `authClient` dan plugin; sebagai gantinya klien memakai `fromAuthError()`. Konsekuensi: `request_id`, `timestamp`, dan `message` tidak ikut ETag, kunci cache, maupun hash isi, sehingga amplop dibangun per respons dan cache Redis hanya menyimpan `{ data, pagination }`; pemeta DTO dan skema Zod ditulis eksplisit (tanpa konverter kunci generik) karena kode internal tetap `camelCase`; ada dua bentuk error di sistem (Better Auth dan sisanya) yang diterima dan diisolasi di klien; pesan sukses tetap per operasi (`07_API_STANDARD.md` Lampiran D); tes kontrak T-60 sampai T-66; v1.6 belum diimplementasikan sehingga tidak ada klien yang perlu dimigrasi dan `/api/v2` tidak dibuka. Rincian: `07_API_STANDARD.md` Bagian 3 sampai 5.

**ADR-30 Paginasi halaman (`page`, `per_page`) dengan `COUNT(*)` eksak**
Konteks: format referensi memuat `pagination { current_page, per_page, total_items, total_pages, links }` yang mensyaratkan total, sedangkan v1.6 memakai kursor/keyset tanpa `COUNT(*)`. Opsi: (a) tetap kursor dan menambah total terpisah, (b) paginasi halaman dengan `COUNT(*)` eksak, (c) kursor dengan `current_page` semu. Keputusan: (b) dengan mitigasi: `per_page` bawaan 10 dan maksimum 100; `page × per_page` ≤ 50.000 (di atasnya 422 `max_offset`); `ORDER BY` kolom urut ditambah `id` agar stabil; daftar audit memakai jendela bawaan 30 hari; `COUNT` dijalankan bersama query data dengan filter yang sama dan hasilnya ikut di cache Redis; anggaran query bertambah 1. Konsekuensi: pada tabel besar `OFFSET` melambat dan baris dapat bergeser bila data berubah saat pengguna berpindah halaman (diterima untuk skala sekolah, kisaran puluhan ribu baris); ekspor internal tetap memakai keyset berbatch (bukan paginasi API); risiko dicatat sebagai R-A16 di `04_AUDIT.md`.

---

## 17. Assumptions & Constraints

### 17.1 Asumsi

| No. | Asumsi |
| --- | --- |
| 1 | Satu server Linux dengan Docker dapat disediakan dan dikelola oleh pemilik produk |
| 2 | Maintainer tunggal (Creator Web) pada awal; dokumentasi dan otomasi mengurangi bus factor |
| 3 | Gmail App Password tersedia (akun Google dengan verifikasi 2 langkah) |
| 4 | Pengguna memakai browser modern dan memiliki aplikasi authenticator (HP) |
| 5 | Volume data rendah-sedang: ratusan–ribuan aset, puluhan pengguna |
| 6 | Akses dari jaringan sekolah dan/atau internet [OPEN] |
| 7 | Satu zona waktu (Asia/Jakarta) |
| 8 | Jam operasional lab 07.00–17.00 WIB (dikonfirmasi pemilik produk; disimpan di `app_settings`) |
| 9 | Murid tidak memiliki akun; peminjaman oleh murid dicatat oleh pengelola (form publik peminjaman murid = [OPEN]) |
| 10 | Pemilik produk (Creator Web) memiliki akses shell ke server produksi untuk prosedur break-glass |

### 17.2 Batasan teknis

| Batasan | Dampak/mitigasi |
| --- | --- |
| Batas pengiriman email Gmail (akun biasa jauh lebih kecil dari Workspace) [VERIFIKASI angka terkini] | Antrean + rate limit + email ringkas; siapkan SMTP alternatif |
| Single point of failure (satu server) | Backup + restart policy + prosedur pemulihan |
| Versi stack bergerak cepat (Next.js 16, Prisma, Better Auth) | Verifikasi dokumentasi saat setup; kunci versi; uji sebelum upgrade |
| Pembacaan metrik host dari kontainer terbatas | Mount `/proc`/`/sys` read-only atau agen; dokumentasikan keterbatasan |
| CSP nonce membuat halaman dinamis | Dapat diterima untuk panel internal |
| Prisma tidak mendukung exclusion constraint/trigger/partisi secara native | Migrasi SQL kustom dan disiplin pengelolaan |
| Server Action dieksekusi berurutan per klien dan bukan API publik | Dipakai hanya untuk mutasi; baca interaktif lewat REST `GET /api/v1`; integrasi eksternal lewat rute REST [VERIFIKASI perilaku antrean action] |
| Thread JavaScript tunggal per proses Node.js | Anggaran event loop, aturan NB-01 sampai NB-14, pekerjaan berat di worker (Bagian 14.6) |
| Cache respons bergantung pada Redis | Redis cache boleh hilang (degradasi ke `BYPASS`); Redis inti tidak boleh dipakai sebagai cache umum (ADR-26) |

### 17.3 Risiko teknis dan mitigasi

| Risiko | Mitigasi |
| --- | --- |
| Kebocoran akses lintas lab | Guard terpusat, `withLabScope`, tes T-01/T-02 wajib di CI |
| Perubahan API Better Auth/Next.js | Kunci versi, tes integrasi autentikasi (termasuk T-21 s.d. T-24), baca changelog sebelum upgrade |
| Hook hierarki akun gagal membuka celah | Tes T-21 memanggil endpoint langsung; `databaseHooks` dan trigger DB sebagai lapis berikutnya |
| Rotasi `BETTER_AUTH_SECRET` membuat secret 2FA tak terbaca | Prosedur rotasi sesuai dokumentasi Better Auth, diuji di staging sebelum produksi |
| Kehilangan data | Backup harian + uji restore bulanan |
| Penyalahgunaan form publik | Captcha + rate limit + honeypot + moderasi |
| Kebocoran secret | Env/secret manager, pemindaian secret, rotasi |
| Ketergantungan SeaweedFS | Abstraksi S3 (`StorageProvider`), alternatif Garage/MinIO, daftar [VERIFIKASI] di Lampiran H |
| Kuota storage penuh menghentikan unggahan | Peringatan 80%, rate limit unggah, purge trash terjadwal, kuota production disetel di `.env` |
| Kaprog tanpa 2FA wajib (akun berhak istimewa) | Banner anjuran, sesi 7 hari, Creator Web memantau status 2FA per user, rate limit login (R15 PRD); **diterima pemilik produk (25 Okt 2026)** |
| Creator Web terkunci karena kehilangan 2FA | Prosedur break-glass server-only dan teraudit (Bagian 10.9) |
| Akun terhapus menumpuk dan email terkunci | Pemulihan oleh Creator Web; tab Dihapus; kebijakan retensi ditinjau [OPEN] |
| Server Action tanpa guard (lupa memakai `runAction`) | Lint kustom, tes T-25, checklist menambah domain (Bagian 5.6) |
| Klien lama memanggil Server Action setelah deploy | Skew protection atau pesan "muat ulang halaman" [VERIFIKASI] |
| Cache menyajikan data basi atau data pengguna lain | Kunci berversi, ETag memuat sidik cakupan pengguna, `304` hanya setelah guard lulus, IndexedDB dibersihkan saat logout; tes T-41, T-43, T-44, T-48 |
| Invalidasi tidak lengkap (aksi lupa menaikkan tag) | Satu pintu `invalidateTags()`, tes matriks T-42 untuk 49 aksi, lint larangan invalidasi di luar `lib/cache` |
| N+1 menyelinap lewat kode baru | Aturan lint `no-prisma-in-loop`, anggaran query per endpoint, tes skala T-49 |
| Pekerjaan CPU menahan event loop | Anggaran event loop, ESLint, pemantauan p99 ≤ 100 ms, tes T-52 sampai T-54 |
| Kontrak OpenAPI melenceng dari kode | Dibangkitkan dari registri, tes drift di CI, lint Redocly [VERIFIKASI] |

### 17.4 Di luar cakupan

Aplikasi mobile native, integrasi SIAKAD/LMS, multi-tenant antar sekolah, pembayaran, high availability multi-node pada rilis 1.0.

---

## Lampiran A — Environment Variable

| Nama | Fungsi | Contoh (placeholder) | Wajib | Rahasia |
| --- | --- | --- | --- | --- |
| NODE_ENV | Mode runtime | `production` | Ya | Tidak |
| APP_URL | URL publik aplikasi | `https://panel.example.sch.id` | Ya | Tidak |
| TZ | Zona waktu proses | `UTC` | Ya | Tidak |
| LOG_LEVEL | Level log | `info` | Tidak | Tidak |
| DATABASE_URL | Koneksi PostgreSQL (role `simlab_app`) | `postgresql://simlab_app:***@postgres:5432/simlab` | Ya | Ya |
| DATABASE_MIGRATE_URL | Koneksi migrasi (role `simlab_migrator`) | `postgresql://...` | CI/deploy | Ya |
| REDIS_URL | Koneksi Redis **inti** (BullMQ, sesi, rate limit, idempotensi, kunci, versi tag) | `redis://:***@redis:6379/0` | Ya | Ya |
| CACHE_REDIS_URL | Koneksi Redis **cache** (`rc:*`, cache komponen); boleh hilang | `redis://:***@redis-cache:6379/0` | Ya | Ya |
| CACHE_ENABLED | `false` mematikan cache Redis dan memakai ETag hash isi (diagnosis) | `true` | Tidak | Tidak |
| CACHE_MAX_BODY_KB | Batas ukuran satu entri cache respons | `256` | Tidak | Tidak |
| CACHE_REDIS_TIMEOUT_MS | `commandTimeout` Redis cache | `300` | Tidak | Tidak |
| SSE_ENABLED | Mengaktifkan aliran invalidasi `/api/v1/events` (opsional) | `false` | Tidak | Tidak |
| APP_ENV | Lingkungan aplikasi (`development`, `staging`, `production`); menentukan blok `debug` pada respons error | `production` | Ya | Tidak |
| API_DEBUG | `true` menyertakan blok `debug` pada respons error; **hanya** boleh `true` bila `APP_ENV=development` (aplikasi menolak boot bila tidak); tidak ada header atau query untuk mengaktifkannya | `false` | Tidak | Tidak |
| BUILD_ID | ID build (ikut membentuk ETag dan kunci cache); otomatis dari `generateBuildId` atau hash commit | `<otomatis>` | Ya | Tidak |
| UV_THREADPOOL_SIZE | Ukuran threadpool libuv (Argon2, `sharp`, `fs`); naikkan dari bawaan 4 | `8` | Disarankan | Tidak |
| BETTER_AUTH_SECRET | Secret Better Auth (juga melindungi secret 2FA; rotasi perlu prosedur) | acak ≥ 32 byte | Ya | Ya |
| BETTER_AUTH_URL | Base URL auth | `https://panel.example.sch.id` | Ya | Tidak |
| AUTH_IP_HEADER | Header IP klien dari reverse proxy untuk rate limit Better Auth | `x-forwarded-for` | Ya | Tidak |
| HIBP_ENABLED | Aktifkan pemeriksaan password bocor (butuh akses keluar) | `true` | Tidak | Tidak |
| TOKEN_HMAC_SECRET | Secret HMAC untuk hash IP pelapor dan status token laporan | acak ≥ 32 byte | Ya | Ya |
| SMTP_HOST | Host SMTP | `smtp.gmail.com` | Ya | Tidak |
| SMTP_PORT | Port SMTP | `465` | Ya | Tidak |
| SMTP_USER | Akun Gmail pengirim | `noreply.simlab@gmail.com` | Ya | Tidak |
| SMTP_APP_PASSWORD | Google App Password | `***` | Ya | Ya |
| MAIL_FROM | Alamat pengirim tampil | `SIMLAB TKJ <noreply.simlab@gmail.com>` | Ya | Tidak |
| S3_ENDPOINT | Endpoint internal gateway S3 SeaweedFS | `http://seaweedfs:8333` | Ya | Tidak |
| S3_PUBLIC_ENDPOINT | Endpoint publik untuk presigned URL | `https://files.example.sch.id` | Ya | Tidak |
| S3_REGION | Region (nominal) | `us-east-1` | Ya | Tidak |
| S3_BUCKET | Nama bucket utama | `simlab` | Ya | Tidak |
| S3_ACCESS_KEY | Access key aplikasi (hanya `Read`/`Write`/`List` pada bucket; bukan admin) | `***` | Ya | Ya |
| S3_SECRET_KEY | Secret key aplikasi | `***` | Ya | Ya |
| S3_FORCE_PATH_STYLE | Path-style addressing untuk klien S3 | `true` | Ya | Tidak |
| S3_ADMIN_ACCESS_KEY / S3_ADMIN_SECRET_KEY | Kredensial admin gateway; hanya dipakai `seaweedfs-init` (bukan aplikasi) | `***` | Production | Ya |
| STORAGE_QUOTA_MB | Kuota total storage dalam MB; **development: 1024 (1 GB)**; production diatur Creator Web di `.env`; dicek aplikasi di `initUpload` dan dipakai `seaweedfs-init` untuk quota bucket | `1024` | Ya | Tidak |
| SEAWEEDFS_TAG | Tag image SeaweedFS untuk Docker Compose (variabel compose, bukan aplikasi) | `<tag>` | Compose | Tidak |
| QUEUE_DRIVER | `bullmq` / `qstash` | `bullmq` | Ya | Tidak |
| QSTASH_TOKEN | Token QStash (bila dipakai) | `***` | Opsional | Ya |
| QSTASH_CURRENT_SIGNING_KEY / QSTASH_NEXT_SIGNING_KEY | Verifikasi signature | `***` | Opsional | Ya |
| TURNSTILE_SITE_KEY | Kunci situs captcha | `***` | Ya | Tidak |
| TURNSTILE_SECRET_KEY | Kunci rahasia captcha | `***` | Ya | Ya |
| SENTRY_DSN | DSN Sentry | `https://...@sentry.io/...` | Ya | Tidak (publik pada klien) |
| SENTRY_AUTH_TOKEN | Unggah source map (CI) | `***` | CI | Ya |
| CREATOR_EMAIL | Email Creator Web (seed) | `creator@example.com` | Seed | Tidak |
| CREATOR_NAME | Nama Creator Web (seed) | `Creator Web` | Seed | Tidak |
| CREATOR_INITIAL_PASSWORD | Password awal (wajib diganti) | `***` | Seed | Ya |

`.env.example` dan `.env.development` memuat `STORAGE_QUOTA_MB=1024`; nilai production tidak memiliki default dan harus diisi eksplisit (validasi Zod: bilangan bulat positif; start gagal bila kosong). Persentase peringatan (`storage.warn_percent`, default 80) ada di `app_settings`. Semua variabel divalidasi Zod saat start; variabel `NEXT_PUBLIC_*` hanya untuk nilai non-rahasia (site key captcha, DSN klien).

## Lampiran B — Peta permission

Legenda: ✓ = diizinkan di semua lab; ✓(L) = hanya lab dalam scope; own = hanya data milik sendiri; — = tidak. CW = Creator Web, KP = Kaprog, KL = Kepala Lab TIK, SL = Staf Lab. Tidak ada role Peminjam: guru dan murid tidak memiliki akun.

| Permission | CW | KP | KL | SL |
| --- | --- | --- | --- | --- |
| dashboard:view | ✓ | ✓ | ✓(L) | ✓(L) |
| dashboard:view-server | ✓ | ✓ | — | — |
| lab:read | ✓ | ✓ | ✓(L) | ✓(L) |
| lab:create / lab:update / lab:archive / lab:delete | ✓ | — | — | — |
| asset:read | ✓ | ✓ | ✓(L) | ✓(L) |
| asset:create / update / delete / import / export | ✓ | ✓ | ✓(L) | ✓(L) |
| asset:move | ✓ | ✓ | ✓(L, kedua lab) | ✓(L, kedua lab) |
| category:manage | ✓ | ✓ | — | — |
| booking:read | ✓ | ✓ | ✓(L) | ✓(L) |
| booking:create-on-behalf / approve / update / complete / cancel | ✓ | ✓ | ✓(L) | ✓(L) |
| schedule:read | ✓ | ✓ | ✓ | ✓ |
| schedule:manage | ✓ | ✓ | ✓(L) | ✓(L) |
| loan:read | ✓ | ✓ | ✓(L) | ✓(L) |
| loan:create-on-behalf / approve / update / release / return / cancel | ✓ | ✓ | ✓(L) | ✓(L) |
| document:read | ✓ | ✓ | ✓(L) | ✓(L) |
| document:upload / update / delete / restore | ✓ | ✓ | ✓(L) | ✓(L) |
| document:manage-visibility | ✓ | ✓ | ✓(L) | — |
| storage:view-usage | ✓ | ✓ | — | — |
| report:read / update / assign | ✓ | ✓ | ✓(L) | ✓(L) |
| report:delete | ✓ | ✓ | ✓(L) | — |
| audit:read-all / audit:export | ✓ | ✓ | ✓(L, berdasarkan `lab_id`) | — |
| audit:read-own | ✓ | ✓ | ✓ | ✓ |
| user:list / user:get / user:create / user:update / user:delete (soft) / user:ban / user:restore | ✓ | — | — | — |
| lab_assignment:manage | ✓ | — | — | — |
| user:set-role / user_security:reset-2fa | ✓ | — | — | — |
| session:list / session:revoke (sesi user lain) | ✓ | — | — | — |
| user:impersonate / user:set-password | — | — | — | — |
| settings:update-operational | ✓ | ✓ | — | — |
| settings:update-system | ✓ | — | — | — |
| profile:update-own / security:manage-own | ✓ | ✓ | ✓ | ✓ |

Kepala Lab TIK setingkat Kaprog: pada resource berbasis lab, hak KL sama dengan KP tetapi dibatasi lab scope (L); data dan pengaturan global (`dashboard:view-server`, `storage:view-usage`, `category:manage`, `settings:update-operational`) tetap hanya CW/KP [ASUMSI].

Kaprog tidak memiliki permission manajemen user, assignment lab, keamanan user, sesi user lain (BR-41), maupun pengelolaan ruangan (`lab:create/update/archive/delete`, BR-42); `booking:approve`/`loan:approve` bagi CW, KP, KL, dan SL tercatat sebagai pemberi izin dan boleh dipakai pada peminjaman yang dicatat sendiri (BR-35); tidak ada permission untuk guru dan murid karena keduanya tidak memiliki akun. Semua nama aksi memakai tanda hubung, sama dengan kode (mis. `create-on-behalf`). Katalog permission berada di `src/config/permissions.ts` sebagai access control Better Auth (`createAccessControl`, `newRole`); tidak ada tabel `permissions`/`role_permissions`. Notasi `resource:action` dipetakan ke pernyataan `resource: [action]` (Bagian 10.2).

## Lampiran C — Daftar operasi (baca REST dan Server Action)

Lihat Bagian 7.5 (daftar lengkap per domain beserta tipe, permission, audit, dan tag cache). Kontrak mesin-terbaca: `09_openapi.json` (61 operasi: 29 `GET` ber-ETag, 10 rute khusus, 22 endpoint Better Auth; 49 Server Action pada ekstensi `x-server-actions`). Indeks endpoint dan peta timeout per operasi: `07_API_STANDARD.md` Lampiran A sampai C.

## Lampiran D — Peta cacheTag dan invalidasi

| Tag | Data yang di-cache | Diinvalidasi oleh |
| --- | --- | --- |
| `lab-list` | Daftar lab aktif | labs.create/update/archive/delete |
| `lab:{labId}` | Detail lab | labs.update/archive |
| `asset-categories` | Daftar kategori | assetCategories.manage |
| `app-settings` | Pengaturan sistem | settings.update |
| `assets:{labId}` | Agregat aset per lab (kondisi, status, stok menipis) | assets.create/update/delete/move/import, loans.release/return, reports.verify |
| `loans:{labId}` | Agregat peminjaman alat (aktif, terlambat) | loans.* |
| `bookings:{labId}` | Agregat peminjaman lab (menunggu) | bookings.* |
| `schedule:{labId}` | Jadwal hari ini per lab | schedules.*, bookings.approve/cancel/complete, bookings.create (`approve_immediately`) |
| `reports:{labId}` | Agregat laporan terbuka | reports.* |
| `dash:{labId}` | Ringkasan dashboard per lab (gabungan) | Semua mutasi di atas yang relevan |
| `asset:{id}`, `loan:{id}`, `booking:{id}`, `report:{id}` | Detail dan riwayat satu entitas (respons REST `GET .../{id}`) | Mutasi entitas itu |
| `docs:{labId}`, `folder:{id}`, `doc:{id}` | Daftar folder/dokumen dan pencarian (REST) | documents.*, storage.confirmUpload, trash/restore/purge |
| `users`, `user:{id}` | Daftar dan detail user (hanya Creator Web) | users.* |
| `scope:{userId}` | Lab scope dan tampilan "saya" (`/api/v1/me`) | users.assignLabs, users.delete/restore, profile.update |
| `storage-usage` | Pemakaian storage (`/api/v1/storage/usage`) | storage.*, job `storage-usage-check` |

**Revisi v1.6**: kamus tag tunggal ada di `src/config/cache-tags.ts` (frontend dan backend memakai nama yang sama) dan daftar lengkap tag per aksi serta per job worker ada di `06_CACHING_PERFORMANCE.md` Bagian 9. Satu fungsi `invalidateTags(list, ctx)` adalah satu-satunya jalan invalidasi: ia menaikkan versi `cv:{tag}` di Redis inti (dasar ETag dan kunci cache respons), menulis `tagclock`, menyiarkan `cache:inv`, dan memanggil `updateTag` (Server Action) atau `revalidateTag` (Route Handler); job worker hanya menulis ke Redis. `runAction` memanggilnya setelah commit dan sebelum hasil dikembalikan, dan daftar tagnya dikembalikan ke klien (`ActionResult.invalidated_tags`) untuk `invalidateQueries`. `cacheLife`: profil `simlab-ref` (lab, kategori, pengaturan), `simlab-list`, `simlab-agg` (dashboard) [USULAN]. Nama dan semantik API Next.js dicek ke dokumentasi versi yang dipakai [VERIFIKASI]. ID operasi pada kolom "Diinvalidasi oleh" merujuk Bagian 7.5.

## Lampiran E — Katalog job dan template email

| Job | Pemicu | Antrean | Keterangan |
| --- | --- | --- | --- |
| `send-email` | Berbagai aksi | `mail` | Render Handlebars → Nodemailer; retry eksponensial (maks 5); log ke `email_logs` |
| `collect-server-metrics` | Terjadwal 1 menit | `system` | Baca metrik, simpan Redis + snapshot DB tiap 5 menit |
| `loan-reminders` | Terjadwal harian 07.00 WIB | `mail` | H-1 dan keterlambatan (maks 3 kali) |
| `booking-expire-pending` | Terjadwal tiap 15 menit | `system` | Batalkan pengajuan yang waktu mulainya lewat |
| `booking-status-advance` | Terjadwal tiap 5 menit | `system` | DISETUJUI → BERLANGSUNG → SELESAI |
| `schedule-extend-horizon` | Terjadwal harian | `system` | Perpanjang horizon sesi berulang |
| `cleanup-expired` | Terjadwal harian | `system` | Sesi/verifikasi kedaluwarsa bila tidak dibersihkan otomatis; sinkronisasi baris `storage_objects` PENDING (objek tmp dibersihkan lifecycle bucket); dokumen trash > 30 hari (termasuk objek SeaweedFS) |
| `storage-usage-check` | Terjadwal tiap 15 menit | `system` | Hitung pemakaian (`SUM storage_objects`), simpan di Redis untuk dashboard, kirim email `storage-quota-warning` sekali per hari bila ≥ `storage.warn_percent` dari `STORAGE_QUOTA_MB`; enforcement quota bucket SeaweedFS dijalankan `seaweedfs-init` (Bagian 13.6) |
| `audit-partition-maintenance` | Terjadwal bulanan | `system` | Buat partisi berikutnya, lepas partisi di luar retensi |
| `db-backup-verify` | Terjadwal harian | `system` | Cek berkas backup terbaru ada dan berukuran wajar, kirim peringatan bila tidak |
| `export-large` | `exports/{kind}` bila > 5.000 baris (202 + `job_id`) | `heavy` (pemroses sandboxed, thread terisolasi) | Bangun XLSX per batch, simpan sebagai objek `EXPORT` (24 jam, checksum SHA-256), kirim tautan lewat status job; batas job 600 s; dibersihkan `cleanup-expired` |

| Template Handlebars | Kode PRD | Variabel utama |
| --- | --- | --- |
| `invitation` | EM-01 | `name?`, `inviterName`, `roleLabel`, `labs[]`, `url` (magic link dari callback `sendMagicLink`), `expiresAt` |
| `reset-password` | EM-02 | `name`, `url`, `expiresInMinutes` |
| `password-changed` | EM-03 | `name`, `changedAt`, `ip`, `supportContact` |
| `booking-requested` | EM-04 | `lab`, `recordedBy`, `borrower`, `start`, `end`, `purpose`, `url` |
| `booking-decision` | EM-05 | `lab`, `decision`, `decidedBy`, `borrower`, `reason?`, `start`, `end`, `url` |
| `schedule-changed` | EM-06 | `lab`, `title`, `oldTime`, `newTime`, `reason?` |
| `loan-requested` | EM-07 | `lab`, `borrower`, `items[]`, `dueAt`, `url` |
| `loan-decision` | EM-08 | `decision`, `decidedBy`, `borrower`, `reason?`, `items[]`, `dueAt` |
| `loan-reminder` | EM-09 | `borrower`, `items[]`, `dueAt`, `overdueDays` |
| `report-new` | EM-10 | `ticketNo`, `lab`, `type`, `asset?`, `description`, `url` |
| `report-status` | EM-11 | `ticketNo`, `status`, `publicNote?` |
| `system-alert` | EM-12 | `metric`, `value`, `threshold`, `since`, `url` |
| `account-recovery` | EM-13 | `name`, `url` (magic link pemulihan), `expiresAt`, `supportContact` |
| `storage-quota-warning` | EM-14 | `usedMb`, `quotaMb`, `percent`, `url` |
| `breakglass-notice` | EM-15 | `name`, `performedAt`, `host` (pemberitahuan reset 2FA darurat) |

Email peminjaman dikirim hanya ke pengelola: `booking-requested`/`loan-requested` ke penanggung jawab lab selain pencatat, `booking-decision`/`loan-decision` ke pencatat bila pelaku keputusan orang lain, dan `loan-reminder` ke pencatat dan penanggung jawab lab. Guru dan murid tidak memiliki akun sehingga tidak pernah menerima email; kontak peminjam (`borrower_contact`) hanya catatan pengelola. Handler job berada di `src/worker/jobs/<nama>.ts` dan memanggil `services/`; pendaftaran di `src/worker/index.ts`. Semua job terjadwal didaftarkan sebagai **BullMQ Job Scheduler** (`upsertJobScheduler`) saat worker start; retry memakai `attempts` + `backoff` bawaan BullMQ [VERIFIKASI API versi terpasang].

Setiap job memiliki batas waktu pada `JOB_TIMEOUTS` (`config/timeouts.ts`; mis. `send-email` 45 s, `export-large` 600 s) yang ditegakkan `withJobTimeout`, dan job yang mengubah data memanggil `invalidateTags(tags, 'worker')` setelah transaksinya commit (`06_CACHING_PERFORMANCE.md` Bagian 9.3). Konkurensi antrean: `mail` 5, `system` 2, `heavy` min(2, core − 1) (`08_CONCURRENCY.md` Bagian 6).

Pola engine (kontrak):

```ts
// src/lib/mail/render.ts (pola)
import Handlebars from 'handlebars';
// 1) Registrasi layout + partials dari src/lib/mail/views/{layouts,partials}
// 2) Helper terbatas: formatDate (dayjs, zona Asia/Jakarta), upper, join
// 3) Template dikompilasi sekali dan di-cache di memori; escape HTML aktif (default Handlebars)
export function renderEmail(name: TemplateName, data: TemplateData): { html: string; text: string; subject: string };
```

```handlebars
{{!-- src/lib/mail/views/templates/invitation.hbs (contoh) --}}
{{#> base title="Undangan akun SIMLAB TKJ"}}
  <p>Halo{{#if name}} {{name}}{{/if}},</p>
  <p>{{inviterName}} mengundang Anda sebagai <strong>{{roleLabel}}</strong>{{#if labs.length}} untuk {{join labs ", "}}{{/if}}.</p>
  {{> button url=url label="Aktifkan akun"}}
  <p>Tautan berlaku sampai {{formatDate expiresAt "DD MMM YYYY HH:mm"}} WIB dan hanya dapat dipakai sekali.</p>
  <p>Jika Anda tidak merasa diundang, abaikan email ini.</p>
{{/base}}
```

Transport Nodemailer (pola): `host smtp.gmail.com`, `port 465`, `secure true`, `auth { user, pass: SMTP_APP_PASSWORD }`, `pool: true` dengan `maxConnections` kecil dan `rateLimit` untuk menghormati batas Gmail. Email tidak memuat data sensitif selain tautan sekali pakai.

## Lampiran F — Roadmap implementasi bertahap

| Tahap | Isi | Dependensi | Definition of Done |
| --- | --- | --- | --- |
| 0. Fondasi | Repo, TypeScript/ESLint/Prettier, struktur folder berlapis, env validation, Docker Compose dev, Prisma + migrasi awal + SQL kustom, seed, Better Auth (email+password, Argon2id, plugin admin + twoFactor + magicLink, access control, hook kebijakan dan audit), kerangka `defineRoute` (REST `GET /api/v1`, amplop, ETag/304, deadline), `apiGet` + TanStack Query, dan `runAction` dasar (dengan `invalidateTags` dan kelas timeout), Redis inti + `redis-cache`, registri OpenAPI dan lint, aturan ESLint blocking/N+1, guard terpusat + `ActorContext`, audit inti, layout panel, CI | — | Login bekerja, guard + tes lintas lab hijau, CI lolos |
| 1. MVP | `labs`, `users` (undang user, soft delete + pemulihan, lab scope; hanya Creator Web; mail service Handlebars + worker), `inventory`, `dashboard` dasar, `profile/settings`, 2FA | Tahap 0 | Alur undangan → login → 2FA → kelola aset lengkap; acceptance criteria F02, F07, F09, F10, F11 lolos |
| 2. Operasional | `lab-booking` (approve tercatat, atas nama, tandai selesai, arsip), `schedule` (RRULE), `equipment-loan` (atas nama, arsip), pengingat, ekspor/impor | Tahap 1 | AC F03–F05 lolos; tes konkurensi T-05/T-06 hijau |
| 3. Dokumen & laporan | `storage` (SeaweedFS + kuota `STORAGE_QUOTA_MB`), `documents`, `public-report` + captcha, `damage-reports`, monitoring server | Tahap 1–2 | AC F06, F12, F01 (server) lolos; uji upload aman dan uji kuota |
| 4. Hardening & rilis | Wajib 2FA Creator Web (opsional lainnya) + prosedur break-glass, rate limit penuh, uji keamanan, uji beban, UAT, pelatihan, migrasi data, backup + uji restore, dokumentasi runbook | Semua | KPI teknis tercapai; UAT disetujui |

Rincian per slice (folder, file, package, API) ada di `05_ROADMAP.md`. Urutan dependensi domain: `auth` → `users` → `labs` → `inventory` → `lab-booking/schedule` → `equipment-loan` → `documents/storage` → `damage-reports/public-report` → `dashboard/monitoring`.

## Lampiran G — Risiko teknis dan mitigasi

Lihat Bagian 17.3; risiko produk pada PRD Bagian 14.

## Lampiran H — Daftar [VERIFIKASI]

| No. | Hal yang harus dicek ke dokumentasi resmi versi terbaru |
| --- | --- |
| 1 | Next.js 16: API Cache Components (`'use cache'`, `cacheLife`, `cacheTag`, `updateTag`/`revalidateTag`), `proxy.ts`, `output: 'standalone'`, interaksi CSP nonce dengan caching |
| 2 | Prisma (versi terbaru): file konfigurasi, driver adapter, generator output, `uuid(7)` |
| 3 | Better Auth: skema hasil CLI `generate`, plugin `admin`/`twoFactor`/`magicLink`/`haveIBeenPwned`/`captcha`, hook hash `password.hash/verify`, `disableSignUp` vs `createUser` tanpa password, `hooks.before` pada panggilan server, `rateLimit.customRules`, opsi alamat IP, cookie cache, secondary storage. Daftar rinci: `04_AUDIT.md` Bagian 10.2 |
| 4 | REST `GET` dengan `fetch`: perilaku status 304 pada `fetch` dengan header kondisional buatan sendiri (`cache: 'no-store'` + `If-None-Match` manual) di browser yang didukung; `Clear-Site-Data` pada logout; integrasi `apiGet` dengan TanStack Query (menggantikan tRPC, ADR-25) |
| 5 | `@node-rs/argon2` vs `argon2`: ketersediaan prebuilt untuk platform kontainer; parameter yang direkomendasikan saat ini |
| 6 | SeaweedFS: citra Docker resmi, perintah `weed server` (opsi `-filer`, `-s3`, `-s3.config`), format `s3.json` (aksi per bucket), perilaku tanpa kredensial |
| 7 | Batas pengiriman Gmail untuk akun yang dipakai |
| 8 | `btree_gist` dengan tipe `uuid` pada versi PostgreSQL yang dipakai |
| 9 | Pembacaan metrik host dari kontainer (`systeminformation`, mount `/proc` dan `/sys`) |
| 10 | Versi image (Postgres, Redis, SeaweedFS, Caddy, Node) dan versi GitHub Actions pada pipeline |
| 11 | Pemilihan kalender (FullCalendar vs react-big-calendar) dan lisensinya |
| 12 | SeaweedFS: dukungan presigned POST policy (penegakan `content-length-range`, `Content-Type`), CORS bucket, dan lifecycle rule (kedaluwarsa tanpa transisi) |
| 13 | BullMQ: API Job Scheduler (`upsertJobScheduler`), `attempts`/`backoff` pada versi terpasang |
| 14 | Server Actions: aturan ekspor berkas `'use server'` (hanya fungsi async), `serverActions.allowedOrigins` dan `bodySizeLimit`, perilaku `redirect`/`notFound` di dalam action (`unstable_rethrow`), `updateTag` vs `revalidateTag`, skew protection saat deploy, pemakaian action sebagai `mutationFn` TanStack Query |
| 15 | Konfigurasi `eslint-plugin-boundaries` untuk matriks impor Bagian 5.4, serta `server-only`/`client-only` pada versi Next.js yang dipakai |
| 16 | SeaweedFS: perilaku `s3.bucket.quota` dan `s3.bucket.quota.enforce -apply` (bucket menjadi read-only, tertunda), menjalankan `weed shell -master=...` dari kontainer lain, dan batas keras development lewat `-master.volumeSizeLimitMB` dan `-volume.max` |
| 17 | SeaweedFS di belakang Caddy: penandatanganan presigned URL untuk host publik (`S3_PUBLIC_ENDPOINT`), header `Host`, dan opsi alamat eksternal gateway |
| 18 | Better Auth: menulis field `input: false` (`deletedAt`, `restoredAt`) dari panggilan server; opsi `bannedUserMessage`; kompatibilitas `setPassword` setelah hash password credential dikosongkan; apakah login via magic link melewati 2FA |
| 19 | Ketersediaan `envsubst` pada image SeaweedFS untuk merender `s3.json`; alternatif render di host saat deploy |
| 20 | Backup volume SeaweedFS (`/data`) dan uji restore (salin volume, `weed filer.backup`, atau `rclone`) |
| 21 | `cacheHandlers` kustom Next.js 16 di atas Redis (bentuk antarmuka, `get`/`set`/`updateTags`, `softTags`), perilaku `updateTag` dan `revalidateTag(tag, { expire: 0 })`; fallback satu instance `app` dengan `cacheLife` pendek (ADR-26) |
| 22 | Redis: `volatile-lru` versus `allkeys-lru` pada instance cache; perilaku `secondaryStorage` Better Auth saat Redis mati (cookie cache 60 detik + database); `commandTimeout` tidak dipasang pada koneksi worker BullMQ |
| 23 | Prisma `relationLoadStrategy: 'join'` (ketersediaan dan stabilitas), opsi `statement_timeout`/`lock_timeout` pada adapter pool, `maxWait` dan `timeout` transaksi interaktif |
| 24 | BullMQ: `useWorkerThreads` pada sandboxed processor, kebutuhan berkas JavaScript hasil build, tidak adanya timeout per job bawaan (`withJobTimeout`), konkurensi `heavy` |
| 25 | OpenAPI: pembangkit dari registri (`z.toJSONSchema` Zod versi terpasang atau `@asteasolutions/zod-to-openapi`) dan lint Redocly/Spectral. **Validator resmi belum dijalankan pada paket ini**; hanya pemeriksa struktur buatan sendiri |
| 26 | Caddy: sintaks `servers { timeouts }`, `response_header_timeout` per rute, `flush_interval -1` untuk SSE; Node standalone: `keepAliveTimeout`/`headersTimeout`/`requestTimeout`; penanganan `SIGTERM` server standalone Next.js |
| 27 | Better Auth `advanced.cookiePrefix` dan nama kuki (`__Secure-simlab.session_token`, `__Secure-simlab.two_factor`) yang tercantum di `09_openapi.json` |

---

## Checklist SDD

- [x] Arsitektur sistem
- [x] Technology stack, struktur folder, dan desain domain
- [x] API specification (REST, Server Action, `09_openapi.json`, standar di `07_API_STANDARD.md`)
- [x] Database design atau referensi ERD
- [x] Alur data dan diagram interaksi
- [x] Security, error handling, dan logging
- [x] Deployment dan strategi testing
- [x] Caching, performa, timeout, dan konkurensi (`06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`, `08_CONCURRENCY.md`)
