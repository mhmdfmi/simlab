# ROADMAP — Alur Pengembangan Bertahap

## SIMLAB TKJ: Panel Administrator Manajemen Laboratorium TKJ

| Atribut | Nilai |
| --- | --- |
| Produk | SIMLAB TKJ, SMK Muhammadiyah 2 Cileungsi |
| Versi dokumen | 1.7 (nomor versi paket, sama di semua dokumen; v1.7: format respons standar, katalog `error_code`, paginasi halaman, dan penamaan `snake_case` pada slice `FND-6` dan `API-1` serta slice yang menyentuh API; v1.6: caching ETag/304, Redis, timeout, standar API, aturan non-blocking, dan jalur baca REST (tRPC keluar); v1.5: keputusan pemilik produk 29 Okt 2026 (tanpa akun guru, Kepala Lab setingkat Kaprog); v1.4: keputusan pemilik produk 25 Okt 2026 dan penyelarasan istilah; v1.3: keputusan 22 Okt 2026; v1.2: struktur folder berlapis ala praktik Next.js, mutasi lewat Server Actions, query lewat tRPC; rancangan awal roadmap memakai `src/modules` dan `src/server`) |
| Tanggal | 5 November 2026 |
| Tujuan | Urutan membangun sistem dari fitur kecil sampai besar: di folder dan file mana setiap bagian dibuat, package apa yang dipasang, dan fitur lain apa yang perlu ditarik maju atau dimundurkan |
| Dokumen terkait | `01_PRD.md` (kebutuhan), `02_ERD.md` (tabel), `03_SDD.md` (desain teknis, struktur folder Bagian 5, API Bagian 7), `04_AUDIT.md` (keputusan Better Auth dan penyesuaian v1.3 sampai v1.7), `06_CACHING_PERFORMANCE.md` (ETag/304, Redis, cache tag, N+1), `07_API_STANDARD.md` (envelope, status, timeout), `08_CONCURRENCY.md` (non-blocking, worker), `09_openapi.json` (kontrak OpenAPI 3.1) |
| Perubahan v1.3 (22 Okt 2026) | MinIO diganti **SeaweedFS** (Docker; kuota dev 1 GB, production lewat `.env`); 2FA wajib hanya Creator Web (slice baru `AUTH-8` prosedur darurat); Kaprog tidak mengelola user (`USR-1`/`USR-2` hanya Creator Web); soft delete + pemulihan user (`USR-1`, `USR-2`); approval tercatat, pencatatan atas nama, tandai selesai, dan arsip peminjaman (`BKG-1`, `LON-1`); jam operasional 07.00–17.00 WIB (`SET-1`). Rincian di `00_README.md` |
| Perubahan v1.4 (25 Okt 2026) | Persetujuan sendiri diizinkan hanya bagi Staf (Staf Lab dan Kepala Lab TIK, terbatas lab scope dan bertanggung jawab atas lab itu), Kaprog, dan Creator Web, dengan penanda `self_approved`; Peminjam tidak (`BKG-1`, `LON-1`); pengguna tanpa assignment lab tidak melihat data lab (`LAB-2`, `USR-2`); pengelolaan ruangan **hanya Creator Web** (`LAB-1`); skrip break-glass hanya untuk Creator Web (`AUTH-8`); risiko Kaprog tanpa 2FA wajib diterima. Rincian di `00_README.md` |
| Perubahan v1.5 (29 Okt 2026) | Tanpa akun guru: role `peminjam` dihapus (`FND-*` auth, `AUTH-*` undangan), semua peminjaman dicatat pengelola atas nama peminjam (`BKG-1`, `LON-1`: form catat peminjaman, `borrower` wajib, kolom pemohon-berakun dihapus, email hanya ke pengelola); Kepala Lab setingkat Kaprog dalam lab scope (audit per lab, `report:delete`, tes T-39); tes baru T-38. Rincian di `00_README.md` |
| Perubahan v1.6 (31 Okt 2026) | Jalur baca klien = **REST `GET /api/v1`** (ETag, `If-None-Match`, `304`); tRPC dan `superjson` keluar dari roadmap (`FND-6` ditulis ulang, router tRPC pada slice domain diganti rute REST dan hook `hooks/queries`); slice baru: `API-1` (kerangka REST, envelope, deadline), `NPO-1` (aturan non-blocking, anti-N+1, ESLint), `CCH-1` (Redis cache dua instance, `invalidateTags`, ETag versi tag), `CCH-2` (cache klien: `staleTime`, IndexedDB, sinkronisasi), `CCH-3` (rute berkas stabil dan cache gambar), `WRK-1` (worker thread untuk `export-large`), `RT-1` (SSE opsional); setiap slice domain menyebut kelas cache dan kelas timeout endpoint-nya; kontrak `09_openapi.json` dijaga di CI. Total 51 slice; tes T-40 sampai T-58. Rincian di `00_README.md` |
| Perubahan v1.7 (4 Nov 2026) | **Format respons standar** (`status`, `code`, `message`, `request_id`, `timestamp`, `data`/`errors`), katalog 53 `error_code`, kosakata `rule` validasi, **paginasi halaman** menggantikan kursor, dan nama `snake_case` di batas API. Dampak: `FND-6` (tipe `ApiSuccess`/`ApiError`/`ActionResult`), `API-1` (berkas baru: katalog error, kosakata validasi, pemeta isu Zod, paginasi, `fromAuthError`, aturan lint `simlab/no-manual-envelope`, variabel `APP_ENV` dan `API_DEBUG`, tes T-59 s.d. T-66), dan slice daftar berpaginasi (anggaran query +1 untuk `COUNT`). Tidak ada slice baru; urutan dan dependensi tidak berubah. Rincian: `07_API_STANDARD.md`, SDD ADR-29 dan ADR-30 |

**Konvensi label** (sama dengan dokumen lain)

- **[USULAN]**: pilihan atau angka awal yang bisa Anda ubah.
- **[OPEN]**: keputusan yang belum diambil.
- **[VERIFIKASI]**: nama API, opsi, atau paket yang harus dicek ke dokumentasi resmi versi yang terpasang saat setup. Dokumen ini **tidak menulis nomor versi**; semua paket dipasang dengan `pnpm add <nama>` (versi stabil terbaru saat itu) dan dikunci oleh `pnpm-lock.yaml`.

---

## Daftar Isi

1. [Cara membaca dokumen](#1-cara-membaca-dokumen)
2. [Peta besar roadmap](#2-peta-besar-roadmap)
3. [Peta dependensi dan jalur maju/mundur](#3-peta-dependensi-dan-jalur-majumundur)
4. [Alur kerja yang sama untuk setiap slice](#4-alur-kerja-yang-sama-untuk-setiap-slice)
5. [Fase 0 — Fondasi proyek](#5-fase-0--fondasi-proyek)
6. [Fase 1 — Autentikasi (Better Auth)](#6-fase-1--autentikasi-better-auth)
7. [Fase 2 — Ruangan, lab scope, user, riwayat aktivitas, pengaturan](#7-fase-2--ruangan-lab-scope-user-riwayat-aktivitas-pengaturan)
8. [Fase 3 — Inventaris dan dashboard dasar](#8-fase-3--inventaris-dan-dashboard-dasar)
9. [Fase 4 — Jadwal, peminjaman lab, peminjaman alat](#9-fase-4--jadwal-peminjaman-lab-peminjaman-alat)
10. [Fase 5 — Storage, dokumen, laporan kerusakan, monitoring](#10-fase-5--storage-dokumen-laporan-kerusakan-monitoring)
11. [Fase 6 — Hardening dan rilis](#11-fase-6--hardening-dan-rilis)
12. [Lampiran](#12-lampiran)

---

## 1. Cara membaca dokumen

### 1.1 Satuan kerja: slice

Pekerjaan dipecah menjadi **slice** bertanda ID (mis. `AUTH-1`). Satu slice adalah satu potongan fitur yang **utuh dari database sampai layar** (tabel, repository, service, Server Action atau query, halaman, tes) dan bisa dijalankan sendiri. Slice dikerjakan berurutan dari kecil ke besar; fitur besar lahir dari slice-slice kecil yang ditumpuk.

| Kode | Arti | Contoh |
| --- | --- | --- |
| `FND-n` | Fondasi proyek (tooling, database, UI dasar) | `FND-5` Prisma + PostgreSQL |
| `INFRA-n` | Layanan pendukung yang boleh ditarik maju bila dibutuhkan | `INFRA-2` Mail service |
| `AUTH-n` | Autentikasi dan sesi | `AUTH-6` 2FA TOTP |
| `LAB-n`, `USR-n`, `ADT-n`, `SET-n` | Ruangan, user, riwayat aktivitas, pengaturan | `USR-2` Undang user |
| `INV-n`, `DSH-n` | Inventaris, dashboard | `INV-1` CRUD aset |
| `SCH-n`, `BKG-n`, `LON-n` | Jadwal, peminjaman lab, peminjaman alat | `BKG-1` Peminjaman lab |
| `STO-n`, `DOC-n`, `RPT-n`, `MON-n` | Storage, dokumen, laporan, monitoring | `RPT-1` Form laporan publik |
| `HRD-n` | Hardening dan rilis | `HRD-1` Penegakan 2FA Creator Web |

Ukuran slice: **S** (setengah sampai 1 hari), **M** (1–3 hari), **L** (3–5 hari) untuk satu pengembang [USULAN, kasar].

### 1.2 Isi setiap slice

Setiap slice memakai bentuk yang sama: **Tujuan** dan prasyarat minimum, **Package**, **File** (path lengkap), **Langkah**, **API** (endpoint REST `GET /api/v1` dan Server Action, lengkap dengan kelas cache dan kelas timeout), **Selesai bila**, dan **Upgrade nanti** (bagian yang sengaja ditunda).

### 1.3 Penulisan path dan URL

Semua path relatif terhadap akar repo `simlab-tkj/`. Folder dengan tanda kurung seperti `(auth)` dan `(dashboard)` adalah **route group** Next.js: folder itu mengatur pembagian layout dan **tidak muncul di URL**.

| File | URL |
| --- | --- |
| `src/app/(auth)/login/page.tsx` | `/login` |
| `src/app/(dashboard)/dashboard/page.tsx` | `/dashboard` |
| `src/app/(dashboard)/inventaris/[assetId]/page.tsx` | `/inventaris/<id>` |
| `src/app/api/auth/[...all]/route.ts` | `/api/auth/*` |

Contoh dari permintaan Anda, `src/app/auth/page.tsx`, di proyek ini menjadi `src/app/(auth)/login/page.tsx` agar halaman login, 2FA, lupa password, dan onboarding berbagi satu layout tanpa menambah segmen `/auth` di URL.

Catatan Next.js 16 yang berlaku di seluruh slice [VERIFIKASI ke dokumentasi versi terpasang]:

- Pengganti `middleware.ts` adalah `src/proxy.ts`.
- `cookies()`, `headers()`, dan `params` bersifat asinkron: gunakan `await`.
- Dengan Cache Components, komponen yang membaca data per pengguna (sesi, cookie) dibungkus `<Suspense>`; data yang boleh dibagi memakai `'use cache'` + `cacheTag`.

### 1.4 Aturan paket

- Package manager: **pnpm**. Pasang dengan `pnpm add <nama>` (runtime) dan `pnpm add -D <nama>` (pengembangan).
- Komponen UI: `pnpm dlx shadcn@latest add <komponen>`, dipasang **hanya saat slice membutuhkannya**.
- Paket yang tidak dipakai (diputuskan di SDD Bagian 4): tRPC dan `superjson` (jalur baca = REST, ADR-25), Axios, UploadThing, React Email, `helmet`, `cors`, `crypto-js`, QStash (adapter opsional), plugin `organization` Better Auth.
- Paket tambahan v1.6, dipasang hanya oleh slice yang memerlukannya: `idb-keyval` (`CCH-2`), `ioredis` (`INFRA-1`), `p-limit` (`NPO-1`), `eslint-plugin-n` dan `eslint-plugin-security` (`NPO-1`), `@redocly/cli` (`API-1`) [VERIFIKASI semuanya].

### 1.5 Aturan emas yang berlaku di semua slice

| No. | Aturan |
| --- | --- |
| 1 | Identitas, kredensial, sesi, 2FA, role, dan siklus hidup akun **hanya** lewat Better Auth; Prisma hanya **membaca** tabel auth |
| 2 | Otorisasi selalu di server: satu guard (`services/access/guards.ts`) dipakai Server Action (`runAction`), Route Handler REST (`defineRoute`), dan halaman; lab scope di repository; UI hanya menyembunyikan menu |
| 3 | Setiap mutasi menulis audit dalam transaksi yang sama (`audit.record(tx, ...)`) |
| 4 | Setiap slice menambah migrasi Prisma sendiri (bukan satu migrasi raksasa di awal) |
| 5 | Bangun dahulu versi paling sederhana yang berjalan, lalu upgrade; jangan menunda tes sampai akhir |
| 6 | Rahasia (App Password Gmail, secret auth) hanya di `.env` lokal dan secret manager; tidak pernah di repo |
| 7 | Mutasi dari UI = **Server Action** lewat `runAction`; baca interaktif di klien = **`GET /api/v1`** lewat `defineRoute` dan hook TanStack Query (`apiGet`); baca awal halaman = Server Component memanggil `services/*-queries`. Login, 2FA, dan reset password memakai `authClient` (Better Auth), bukan Server Action |
| 8 | Setiap `GET` punya **kelas cache** (`config/cache.ts`) dan **kelas timeout** (`config/timeouts.ts`) serta daftar tag dependensi (`config/cache-tags.ts`); setiap mutasi memanggil `invalidateTags()` **setelah commit dan sebelum aksi mengembalikan hasil** |
| 9 | Event loop tidak boleh diblokir: tanpa I/O sinkron, tanpa query Prisma di dalam perulangan (anggaran query per endpoint diuji), pekerjaan CPU lebih dari 50 ms dipindah ke worker (SDD Bagian 14.2 dan 14.6) |

### 1.6 Struktur folder yang dipakai

Struktur mengikuti praktik umum Next.js yang berlapis (SDD Bagian 5.1, ADR-19). Setiap layer punya satu tugas; file milik domain (labs, inventory, dan seterusnya) dikelompokkan sebagai subfolder di layer yang berisi banyak fitur.

```text
simlab-tkj/
├─ public/{images,icons}/
├─ prisma/            # schema.prisma, migrations/, seed.ts
├─ docker/  tests/  docs/
├─ src/
│  ├─ app/            # routing saja: (auth) (dashboard) (public) api/{auth,v1}/  layout.tsx  page.tsx  favicon.ico
│  ├─ components/     # ui/ (shadcn)  common/  forms/  <domain>/
│  ├─ actions/        # Server Actions (mutasi): <entitas>-actions.ts  +  _shared/run-action.ts
│  ├─ config/         # site-config.ts  navigation.ts  permissions.ts  security.ts  cache-tags.ts  cache.ts  timeouts.ts  concurrency.ts
│  ├─ hooks/          # use-*.ts (hook klien umum) + queries/ (pembungkus apiGet + TanStack Query)
│  ├─ lib/            # db.ts redis.ts utils.ts env.ts errors.ts logger.ts
│  │                  #   + auth/ api/ cache/ observability/ mail/ queue/ storage/ security/ audit/ export/ access/ validations/
│  ├─ services/       # aturan bisnis + akses data per domain, dan access/ (guard tunggal)
│  ├─ styles/         # globals.css (Tailwind v4)
│  ├─ types/          # access.ts  action.ts  dto/
│  ├─ worker/         # index.ts + jobs/ + processors/ (thread pekerja untuk pekerjaan CPU berat)
│  └─ proxy.ts
└─ .env.local  .env.example  next.config.ts  package.json  tsconfig.json  components.json
```

| Saya ingin ... | Buat di |
| --- | --- |
| Mengubah data dari UI (simpan, hapus, setujui) | `src/actions/<entitas>-actions.ts` |
| Menampilkan data saat halaman dibuka | Server Component memanggil `src/services/<domain>/<domain>-queries.ts` |
| Tabel interaktif, filter, pencarian di klien | `src/app/api/v1/<sumber>/route.ts` (`defineRoute`) + `src/hooks/queries/use-<entitas>.ts` |
| Menentukan cache dan timeout sebuah endpoint | Kelas di `src/config/cache.ts` dan `src/config/timeouts.ts`, tag di `src/config/cache-tags.ts`, kontrak di `09_openapi.json` |
| Aturan bisnis dan transaksi | `src/services/<domain>/<domain>-service.ts` |
| Query Prisma | `src/services/<domain>/<domain>-repository.ts` |
| Skema Zod | `src/lib/validations/<entitas>-schema.ts` |
| Komponen | `src/components/<domain>/` (khusus fitur), `common/` (lintas fitur), `forms/` (elemen form) |
| Login, 2FA, lupa password | `authClient` (Better Auth) di `src/components/auth/`, bukan Server Action |

Arah impor: `app → components / actions / services → lib → types, config` (matriks lengkap di SDD Bagian 5.4). Perbedaan dengan kerangka contoh yang Anda berikan (tambahan `(public)`, `worker/`, `proxy.ts`, subfolder domain, `next.config.ts`, tidak ada `tailwind.config.js` karena Tailwind v4 dikonfigurasi di `globals.css`) dirinci di SDD Bagian 5.1.

---

## 2. Peta besar roadmap

Ringkasan tujuh fase. Panah menunjukkan urutan umum; detail dependensi antar slice ada di Bagian 3.

```mermaid
flowchart TD
  subgraph P0["Fase 0 - Fondasi"]
    FND1["FND-1 Init proyek"] --> FND2["FND-2 Env dan logger"]
    FND2 --> FND3["FND-3 Docker dev"]
    FND3 --> FND4["FND-4 UI dasar"]
    FND4 --> FND5["FND-5 Prisma"]
    FND5 --> FND6["FND-6 Query dan Action"]
    FND6 --> FND7["FND-7 Tes dan CI"]
    FND7 --> API1["API-1 Kerangka REST"]
    API1 --> NPO1["NPO-1 Non-blocking dan N+1"]
    NPO1 --> FND8["FND-8 Sentry"]
  end
  subgraph P1["Fase 1 - Autentikasi"]
    AUTH1["AUTH-1 Login"] --> AUTH2["AUTH-2 Role dan guard"]
    AUTH2 --> AUTH3["AUTH-3 Hierarki dan audit"]
    AUTH3 --> AUTH5["AUTH-5 Profil dan sesi"]
    AUTH5 --> AUTH6["AUTH-6 2FA TOTP"]
    AUTH6 --> AUTH8["AUTH-8 Prosedur darurat 2FA"]
    INFRA2["INFRA-2 Mail"] --> AUTH4["AUTH-4 Lupa password"]
    INFRA1["INFRA-1 Redis"] --> INFRA3["INFRA-3 Antrean"]
  end
  subgraph P2["Fase 2 - Ruangan dan user"]
    LAB1["LAB-1 Ruangan"] --> LAB2["LAB-2 Lab scope"]
    LAB2 --> USR1["USR-1 Manajemen User"]
    USR1 --> USR2["USR-2 Undang user"]
    USR1 --> ADT1["ADT-1 Riwayat aktivitas"]
    LAB2 --> SET1["SET-1 Pengaturan"]
    LAB2 --> CCH1["CCH-1 Cache Redis dan tag"]
    CCH1 --> CCH2["CCH-2 Cache klien"]
  end
  subgraph P3["Fase 3 - Inventaris"]
    INV1["INV-1 CRUD aset"] --> INV2["INV-2 Riwayat dan stok"]
    INV2 --> INV3["INV-3 QR"]
    INV2 --> INV4["INV-4 Impor dan ekspor"]
    INV1 --> DSH1["DSH-1 Dashboard dasar"]
  end
  subgraph P4["Fase 4 - Operasional"]
    SCH1["SCH-1 Jadwal"] --> BKG1["BKG-1 Peminjaman lab"]
    BKG1 --> SCH2["SCH-2 Jadwal berulang"]
    LON1["LON-1 Peminjaman alat"]
  end
  subgraph P5["Fase 5 - Dokumen dan laporan"]
    STO1["STO-1 Storage SeaweedFS"] --> DOC1["DOC-1 Dokumen"]
    STO1 --> RPT1["RPT-1 Laporan publik"]
    RPT1 --> RPT2["RPT-2 Laporan internal"]
    STO1 --> LON2["LON-2 Foto serah terima"]
    STO1 --> CCH3["CCH-3 Rute berkas stabil"]
    STO1 --> WRK1["WRK-1 Worker thread"]
    MON1["MON-1 Monitoring server"]
  end
  subgraph P6["Fase 6 - Hardening"]
    RT1["RT-1 SSE opsional"] -.-> HRD3
    HRD1["HRD-1 2FA wajib Creator Web"] --> HRD2["HRD-2 Header keamanan"]
    HRD2 --> HRD3["HRD-3 Deploy dan backup"]
    HRD3 --> HRD4["HRD-4 UAT dan rilis"]
  end
  P0 --> P1
  P1 --> P2
  P2 --> P3
  P3 --> P4
  P4 --> P5
  P5 --> P6
```

Pemetaan ke fase pada PRD Bagian 15 dan SDD Lampiran F:

| Fase roadmap ini | Fase PRD/SDD | Fitur PRD |
| --- | --- | --- |
| 0, 1, 2 (sampai `SET-1`) | Fase 0 Fondasi dan sebagian Fase 1 MVP | F09, F10, F08, F07, F11 |
| 3 | Fase 1 MVP | F02, F01 (inventaris) |
| 4 | Fase 2 Operasional | F03, F04, F05 |
| 5 | Fase 3 Dokumen dan laporan | F06, F12, F01 (resource server) |
| 6 | Fase 4 Hardening dan rilis 1.0 | Semua |

---

## 3. Peta dependensi dan jalur maju/mundur

### 3.1 Graf dependensi

Garis **tegas** = prasyarat keras (tanpa itu slice tidak bisa dibuat). Garis **putus-putus** = prasyarat lunak: slice tetap bisa dibuat dalam bentuk lebih sederhana, lalu di-upgrade setelah prasyarat itu ada.

```mermaid
flowchart LR
  FND["FND-1 s.d. FND-7"] --> AUTH1["AUTH-1 Login"]
  FND --> API1["API-1 Kerangka REST"]
  API1 --> NPO1["NPO-1 Non-blocking dan N+1"]
  AUTH1 --> AUTH2["AUTH-2 Role dan guard"]
  API1 --> AUTH2
  AUTH2 --> AUTH3["AUTH-3 Hierarki dan audit"]
  AUTH2 --> AUTH5["AUTH-5 Profil"]
  AUTH2 --> AUTH6["AUTH-6 2FA TOTP"]
  AUTH5 -.-> AUTH6
  AUTH1 -.-> INFRA1["INFRA-1 Redis"]
  FND --> INFRA2["INFRA-2 Mail"]
  INFRA1 --> INFRA3["INFRA-3 Antrean"]
  INFRA2 -.-> INFRA3
  AUTH1 --> AUTH4["AUTH-4 Lupa password"]
  INFRA2 --> AUTH4
  AUTH6 --> AUTH7["AUTH-7 OTP email"]
  AUTH6 --> AUTH8["AUTH-8 Prosedur darurat 2FA"]
  AUTH8 --> HRD1
  INFRA2 --> AUTH7
  AUTH3 --> LAB1["LAB-1 Ruangan"]
  LAB1 --> LAB2["LAB-2 Lab scope"]
  LAB2 --> USR1["USR-1 Manajemen User"]
  USR1 --> USR2["USR-2 Undang user"]
  INFRA2 --> USR2
  INFRA3 -.-> USR2
  AUTH6 -.-> USR2
  USR1 --> ADT1["ADT-1 Riwayat aktivitas"]
  AUTH2 --> SET1["SET-1 Pengaturan"]
  LAB2 --> CCH1["CCH-1 Cache Redis dan tag"]
  INFRA1 --> CCH1
  CCH1 --> CCH2["CCH-2 Cache klien"]
  LAB2 --> INV1["INV-1 CRUD aset"]
  CCH1 --> INV1
  CCH2 -.-> INV1
  INV1 --> INV2["INV-2 Riwayat dan stok"]
  INV2 --> INV3["INV-3 QR"]
  INV2 --> INV4["INV-4 Impor ekspor"]
  INV1 --> DSH1["DSH-1 Dashboard"]
  LAB2 --> SCH1["SCH-1 Jadwal"]
  SET1 --> SCH1
  SCH1 --> BKG1["BKG-1 Peminjaman lab"]
  INFRA2 -.-> BKG1
  INFRA3 -.-> BKG1
  BKG1 --> SCH2["SCH-2 Jadwal berulang"]
  INFRA3 --> SCH2
  INV2 --> LON1["LON-1 Peminjaman alat"]
  INFRA2 -.-> LON1
  FND --> STO1["STO-1 Storage SeaweedFS"]
  STO1 --> DOC1["DOC-1 Dokumen"]
  STO1 --> CCH3["CCH-3 Rute berkas stabil"]
  CCH1 --> CCH3
  STO1 --> WRK1["WRK-1 Worker thread"]
  INFRA3 --> WRK1
  INV4 --> WRK1
  CCH2 -.-> RT1["RT-1 SSE opsional"]
  STO1 -.-> RPT1["RPT-1 Laporan publik"]
  INFRA1 --> RPT1
  RPT1 --> RPT2["RPT-2 Laporan internal"]
  INV1 --> RPT2
  STO1 -.-> LON2["LON-2 Foto serah terima"]
  LON1 --> LON2
  INFRA3 --> MON1["MON-1 Monitoring server"]
  DSH1 --> MON1
  RPT2 --> HRD1["HRD-1 s.d. HRD-4"]
  LON2 --> HRD1
  MON1 --> HRD1
  DOC1 --> HRD1
  SCH2 --> HRD1
  INV4 --> HRD1
  CCH3 --> HRD1
  WRK1 --> HRD1
  NPO1 --> HRD1
  RT1 -.-> HRD1
```

### 3.2 Menarik maju atau memundurkan fitur: bagian minimum yang dibutuhkan

Tabel ini menjawab pertanyaan "saya ingin mengerjakan X lebih dulu, apa yang **cukup** disiapkan?".

| Ingin mengerjakan lebih dulu | Cukup tarik maju | Boleh ditunda | Bentuk sementara |
| --- | --- | --- | --- |
| OTP email saat login (contoh Anda) | `INFRA-2` Mail service (kirim email langsung) + `AUTH-6` | `INFRA-3` antrean, `INFRA-1` Redis | `MAIL_DRIVER=inline`; OTP dikirim lewat callback plugin `twoFactor` (`AUTH-7`) |
| Lupa password | `INFRA-2` | Antrean, Redis | Email dikirim langsung; rate limit login memakai penyimpanan bawaan |
| Undang user lewat magic link (hanya Creator Web) | `USR-1`, `INFRA-2`, `LAB-2` | Antrean, 2FA | Onboarding tanpa langkah 2FA (2FA opsional bagi user undangan); penegakan 2FA Creator Web diaktifkan di `HRD-1` |
| Pulihkan user yang dihapus (soft delete) | `USR-1` (soft delete + tab Dihapus), `INFRA-2` | Antrean | Email magic link pemulihan dikirim langsung (`MAIL_DRIVER=inline`) |
| Membuat banyak user uji sebelum fitur undang ada | Skrip `scripts/create-user.ts` (memanggil `auth.api.createUser`) | `USR-2` | Dipakai hanya di lingkungan dev |
| Peminjaman lab | `SCH-1` (tabel `lab_schedules` + constraint bentrok) | Email, antrean, jadwal berulang | Status hanya tampil di UI; job kedaluwarsa dijalankan manual dulu |
| Peminjaman alat | `INV-2` (stok) | Email, pengingat, foto serah terima | Tanpa foto (`LON-1`), foto ditambah di `LON-2` |
| Upload foto aset atau avatar | `STO-1` bagian provider dan presign | `DOC-1` (folder dokumen) | Komponen `file-uploader` dipakai ulang oleh dokumen nanti |
| Laporan kerusakan oleh murid lebih awal | `INFRA-1` (rate limit form publik) | `STO-1` (foto), captcha | `RPT-1a` hanya teks; foto dan captcha ditambah belakangan |
| Dashboard monitoring server | `INFRA-3` (worker menjalankan collector) | Grafik historis | `GET /api/v1/monitoring/current` membaca metrik saat diminta, tanpa riwayat |
| Kalender | Tampilan tabel di `SCH-1` | Library kalender | Daftar sesi per hari; kalender menyusul |
| Redis | Tidak perlu di awal | Semua yang memakai Redis | Dev memakai penyimpanan memori; **wajib** sebelum produksi (`INFRA-1`); cache aplikasi (`CCH-1`) memakai instance `redis-cache` terpisah |
| 2FA wajib untuk Creator Web (opsional untuk lainnya) | `AUTH-6`, `AUTH-8` (prosedur darurat) | Penegakan wajib | Guard dibuat dengan penanda `ENFORCE_2FA=false` di dev; aktif di `HRD-1` setelah `AUTH-8` ada |
| `GET` dengan `ETag` dan `304` lebih awal | `API-1` (ETag dari hash isi respons) | `CCH-1` (Redis), `CCH-2` (IndexedDB) | `304` sudah berlaku; invalidasi memakai tag Next.js saja, ETag versi tag dan cache Redis menyusul |
| Ekspor besar (XLSX lebih dari 5.000 baris) | `WRK-1`, `INFRA-3`, `STO-1` | — | Ekspor stream sinkron untuk 5.000 baris atau kurang (`INV-4`); di atas batas itu ditolak dengan pesan jelas sampai `WRK-1` ada |
| Data terasa real-time antar tab dan perangkat | `CCH-2` (refetch saat fokus, `BroadcastChannel`) | `RT-1` (SSE) | Polling lewat `staleTime` dan `refetchInterval` per kelas cache; SSE opsional |

### 3.3 Alur keputusan untuk fitur yang butuh layanan lain

```mermaid
flowchart TD
  A["Mau mengerjakan fitur baru"] --> B{"Butuh kirim email?"}
  B -- "Ya" --> C{"INFRA-2 sudah ada?"}
  C -- "Belum" --> D["Kerjakan INFRA-2 minimum: Nodemailer + Handlebars, driver inline"]
  C -- "Sudah" --> E{"Butuh kirim massal atau terjadwal?"}
  B -- "Tidak" --> F{"Butuh job terjadwal atau retry?"}
  D --> E
  E -- "Ya" --> G["Kerjakan INFRA-1 dan INFRA-3"]
  E -- "Tidak" --> F
  F -- "Ya" --> G
  F -- "Tidak" --> H{"Butuh upload file?"}
  G --> H
  H -- "Ya" --> I["Kerjakan STO-1 minimum: provider dan presign"]
  H -- "Tidak" --> J["Kerjakan fitur sekarang"]
  I --> J
```

---

## 4. Alur kerja yang sama untuk setiap slice

Setiap slice dikerjakan dengan urutan yang sama agar hasilnya seragam dan mudah dirawat.

```mermaid
flowchart TD
  S1["1. Skema Prisma dan migrasi"] --> S2["2. Skema Zod di lib/validations"]
  S2 --> S3["3. Repository di services/nama: query Prisma + withLabScope"]
  S3 --> S4["4. Service dan queries di services/nama: aturan bisnis, transaksi, audit"]
  S4 --> S5["5. Server Action di actions: mutasi lewat runAction"]
  S5 --> S6["6. Rute REST GET di app/api/v1: defineRoute (kelas cache dan timeout), daftarkan di 09_openapi.json"]
  S6 --> S7["7. Hook use-nama di hooks/queries: apiGet + TanStack Query"]
  S7 --> S8["8. Komponen di components/nama + halaman di src/app"]
  S8 --> S9["9. Menu di config/navigation + permission"]
  S9 --> S10["10. Tag cache: invalidates di runAction dan dependensi tag di GET"]
  S10 --> S11["11. Tes unit, integrasi (anggaran query, ETag dan 304), e2e"]
  S11 --> S12{"Semua kriteria Selesai bila terpenuhi?"}
  S12 -- "Ya" --> S13["Merge dan lanjut slice berikutnya"]
  S12 -- "Tidak" --> S4
```

Satu domain `<nama>` tersebar di layer berikut (SDD Bagian 5.1 dan 5.3); slice hanya membuat file yang ia butuhkan:

```text
src/
├─ lib/validations/<entitas>-schema.ts    # Zod, dipakai bersama klien dan server
├─ services/<nama>/
│  ├─ <nama>-repository.ts                # Prisma saja, menerima scope
│  ├─ <nama>-service.ts                   # perintah: aturan bisnis, transaksi, audit, enqueue
│  ├─ <nama>-queries.ts                   # pembacaan: dipakai Server Component dan Route Handler REST
│  └─ index.ts                            # satu-satunya pintu masuk dari domain lain
├─ actions/<entitas>-actions.ts           # Server Actions (mutasi): runAction = guard + Zod + service + tag cache
├─ app/api/v1/<sumber>/route.ts           # GET lewat defineRoute: guard + Zod + ETag/304 + cache Redis; tanpa aturan bisnis
├─ config/cache-tags.ts                   # kamus tag (tambah tag domain)
├─ hooks/queries/use-<entitas>.ts         # pembungkus apiGet + TanStack Query (query key dari keys.ts)
├─ components/<nama>/*.tsx                # UI khusus domain
└─ app/(dashboard)/<rute>/page.tsx        # halaman (Server Component)
```

Contoh nama: domain `labs`, entitas `lab` → `actions/lab-actions.ts` (fungsi `createLab`, `updateLab`, ...), `app/api/v1/labs/route.ts` dan `app/api/v1/labs/[lab_id]/route.ts` (`GET /api/v1/labs`, `GET /api/v1/labs/{lab_id}`), `hooks/queries/use-labs.ts`. Aturan pemetaan nama ada di SDD Bagian 5.5.

Slice yang tidak punya Server Action atau rute REST (mis. `auth`) cukup memakai sebagian struktur ini.

---

## 5. Fase 0 — Fondasi proyek

Tujuan fase: repo yang bisa dijalankan, lint dan tes hijau, database dan layanan pendukung hidup di Docker, UI dasar, serta satu endpoint REST `GET` (dengan `ETag` dan `304`) dan satu Server Action contoh yang bisa dipanggil, lengkap dengan pagar otomatis (lint, anggaran query). Belum ada fitur untuk pengguna.

```mermaid
flowchart LR
  A["FND-1 Init proyek"] --> B["FND-2 Env dan logger"]
  A --> C["FND-3 Docker dev"]
  A --> D["FND-4 UI dasar"]
  C --> E["FND-5 Prisma"]
  B --> F["FND-6 Query dan Action"]
  E --> F
  F --> G["FND-7 Tes dan CI"]
  G --> I["API-1 Kerangka REST"]
  I --> J["NPO-1 Non-blocking dan N+1"]
  J --> H["FND-8 Sentry"]
```

### FND-1 — Init proyek dan kualitas kode (S)

**Tujuan.** Kerangka Next.js yang ketat: TypeScript strict, lint, format, serta **batas layer dan domain** pada struktur folder berlapis.

**Package**

```bash
pnpm create next-app@latest simlab-tkj   # pilih: TypeScript, ESLint, Tailwind, src/ dir, App Router, Turbopack, alias @/*
cd simlab-tkj
pnpm add server-only client-only
pnpm add -D prettier prettier-plugin-tailwindcss eslint-plugin-boundaries eslint-plugin-import
```

**File**

| Path | Isi |
| --- | --- |
| `tsconfig.json` | `strict: true`, `noUncheckedIndexedAccess: true`, alias `@/*` → `src/*` |
| `eslint.config.mjs` | Config Next.js + `boundaries` (arah impor antar layer sesuai matriks SDD Bagian 5.4; domain hanya mengimpor `services/<x>/index.ts`) + larang impor `services/**`, `lib/db`, dan `lib/auth/auth.ts` dari Client Component |
| `prettier.config.mjs` | Plugin Tailwind |
| `.editorconfig`, `.gitignore`, `.nvmrc` | Standar repo (`.env*` kecuali `.env.example` di-ignore) |
| `package.json` | Skrip: `dev`, `build`, `start`, `lint`, `typecheck` (`tsc --noEmit`), `format` |
| `next.config.ts` | `output: 'standalone'` (dasar; header, `serverActions`, dan Cache Components menyusul) |
| `src/app/layout.tsx`, `src/app/page.tsx`, `src/app/favicon.ico` | Dari generator; `page.tsx` mengalihkan ke `/dashboard` nanti |
| `src/config/site-config.ts` | Nama aplikasi, deskripsi, metadata, tautan (dipakai `layout.tsx` dan sidebar) |
| `public/images/`, `public/icons/` | Logo sekolah dan ikon statis |

**Langkah**

1. Jalankan generator, `git init`, commit awal.
2. Kunci versi Node (`.nvmrc`, `engines`) dan pnpm (`packageManager`).
3. Pindahkan `globals.css` hasil generator ke `src/styles/globals.css` dan perbarui impornya di `src/app/layout.tsx`.
4. Tambah aturan `boundaries` sesuai SDD Bagian 5.4.
5. Buat folder kosong sesuai SDD Bagian 5.1 dengan `.gitkeep`: `public/{images,icons}`, `src/components/{ui,common,forms}`, `src/actions/_shared`, `src/config`, `src/hooks`, `src/lib`, `src/services`, `src/styles`, `src/types`, `src/worker`, `tests/{unit,integration,e2e,helpers}`. Subfolder domain dan integrasi (`lib/auth`, `services/labs`, dan seterusnya) dibuat **oleh slice yang membutuhkannya**, bukan sekaligus.

**Selesai bila:** `pnpm lint`, `pnpm typecheck`, dan `pnpm build` hijau pada repo kosong.

### FND-2 — Validasi environment dan logger (S)

**Package**

```bash
pnpm add zod @t3-oss/env-nextjs pino
pnpm add -D pino-pretty
```

**File**

| Path | Isi |
| --- | --- |
| `src/lib/env.ts` | Skema Zod untuk variabel server dan klien (`createEnv`); build gagal bila variabel wajib hilang |
| `.env.example` | Daftar variabel tanpa nilai rahasia (Lampiran A SDD) |
| `src/lib/logger.ts` | Instance `pino`, `redact` untuk `password`, `token`, `authorization`, `cookie`, `secret`; `pino-pretty` hanya di dev |
| `src/lib/errors.ts` | `AppError` + kode error standar (SDD Bagian 7.2) |

**Langkah.** Mulai dari variabel yang sudah dibutuhkan: `DATABASE_URL`, `APP_URL`, `NODE_ENV`. Variabel lain ditambahkan **bersama slice yang memakainya**, bukan sekaligus.

**Selesai bila:** menghapus `DATABASE_URL` dari `.env` membuat `pnpm build` gagal dengan pesan jelas.

### FND-3 — Docker Compose untuk pengembangan (S)

**Tujuan.** Layanan pendukung hidup lokal dengan satu perintah.

**File**

| Path | Isi |
| --- | --- |
| `docker/compose.yml` | Layanan: `postgres`, `redis`, `seaweedfs` (`weed server -dir=/data -filer -s3`, port S3 8333) + `seaweedfs-init` (membuat bucket privat, CORS, dan kuota bucket sesuai `STORAGE_QUOTA_MB`, lalu loop penegakan kuota), `mailpit` (SMTP palsu untuk uji email lokal [USULAN]) |
| `docker/seaweedfs/{entrypoint.sh,s3.json.tmpl,init.sh}` | Entrypoint merender `s3.json` dari variabel `S3_*` (kunci tidak ditulis di repo); `init.sh` menyiapkan bucket lewat `weed shell` (SDD 13.2) |
| `docker/postgres/init.sql` | `CREATE EXTENSION IF NOT EXISTS btree_gist;` dan ekstensi lain yang dibutuhkan ERD |
| `.env.example` | `POSTGRES_*`, `REDIS_URL`, `S3_*`, `SEAWEEDFS_TAG`, `STORAGE_QUOTA_MB=1024` (nilai contoh, bukan rahasia; production wajib mengisi `STORAGE_QUOTA_MB` sendiri) |

**Langkah**

1. Gunakan tag image yang Anda pilih (tag mayor stabil terbaru) [VERIFIKASI]; simpan data di volume bernama.
2. Layanan yang belum dibutuhkan (`seaweedfs`, `redis`) boleh dinyalakan belakangan, tetapi definisinya ditulis sekarang agar port dan nama stabil.
3. Tambah skrip `docker:up` dan `docker:down` di `package.json`.

**Selesai bila:** `pnpm docker:up` menyalakan Postgres dan Mailpit; kotak masuk Mailpit dapat dibuka di browser.

### FND-4 — UI dasar: Tailwind v4, shadcn, tema, layout kosong (M)

**Package**

```bash
pnpm dlx shadcn@latest init
pnpm dlx shadcn@latest add button input label card form sonner separator skeleton alert dropdown-menu avatar sheet sidebar tooltip breadcrumb
pnpm add next-themes
# lucide-react, clsx, tailwind-merge, class-variance-authority biasanya dipasang oleh init: cek package.json
```

`react-hook-form`, `@hookform/resolvers`, dan `zod` dipasang oleh komponen `form`; bila tidak, pasang manual.

**File**

| Path | Isi |
| --- | --- |
| `src/styles/globals.css` | Token warna (mode terang/gelap), konfigurasi Tailwind v4 berbasis CSS (`@theme`); tidak ada `tailwind.config.js` |
| `components.json` | Konfigurasi shadcn (alias ke `src/components/ui`) |
| `src/components/ui/*` | Komponen shadcn (jangan diedit sembarangan; bungkus di `common/` atau `forms/`) |
| `src/components/common/theme-provider.tsx` | `next-themes` |
| `src/components/common/app-shell.tsx` | Kerangka sidebar + topbar (isi menu diisi di `AUTH-2`) |
| `src/components/common/page-header.tsx` | Judul halaman + aksi |
| `src/components/common/empty-state.tsx` | Tampilan kosong |
| `src/components/forms/form-field.tsx` | Pembungkus React Hook Form + shadcn `form` (label, deskripsi, pesan error) yang dipakai semua form |
| `src/components/forms/submit-button.tsx` | Tombol kirim yang nonaktif dan menampilkan indikator saat Server Action berjalan |
| `src/app/layout.tsx` | Font, `<ThemeProvider>`, `<Toaster />` (sonner) |

**Selesai bila:** halaman uji menampilkan tombol, kartu, toast, dan tema gelap bekerja.

**Upgrade nanti:** animasi dengan `motion` (penerus `framer-motion`, impor `motion/react` [VERIFIKASI]); `usehooks-ts` dan `zustand` dipasang saat pertama kali dibutuhkan (`INV-4`).

### FND-5 — Prisma dan PostgreSQL (M)

**Package**

```bash
pnpm add @prisma/client @prisma/adapter-pg pg
pnpm add -D prisma @types/pg tsx
pnpm add dayjs
```

Pada Prisma terbaru, koneksi memakai **driver adapter** dan file `prisma.config.ts`; ikuti panduan versi terpasang [VERIFIKASI].

**File**

| Path | Isi |
| --- | --- |
| `prisma.config.ts` | Lokasi skema, migrasi, dan skrip seed |
| `prisma/schema.prisma` | Generator + datasource saja (model ditambah per slice) |
| `prisma/migrations/` | Dihasilkan `prisma migrate dev` |
| `prisma/seed.ts` | Kerangka seed (diisi di `AUTH-1`, `LAB-1`) |
| `src/lib/db.ts` | Instance Prisma tunggal (hindari duplikat saat hot reload); ekspor `db` dan helper `tx` |
| `src/lib/dayjs.ts` | Plugin `utc`, `timezone`, `relativeTime`; locale `id`; zona `Asia/Jakarta` |

Skrip `package.json`: `db:migrate`, `db:generate`, `db:seed`, `db:studio`, `db:reset` (hanya dev).

**Langkah**

1. Isi `DATABASE_URL` dan jalankan `pnpm db:migrate --name init` pada skema kosong.
2. Konvensi (ERD Bagian 1.2): tabel `snake_case` jamak lewat `@@map`, ID `uuid(7)`, waktu `timestamptz`.
3. Migrasi SQL kustom (constraint, trigger) disimpan sebagai berkas migrasi biasa di `prisma/migrations/<stempel>_<nama>/migration.sql`.

**Selesai bila:** `pnpm db:migrate` dan `pnpm db:studio` berjalan; `db` dapat dipakai dari skrip `tsx`.

### FND-6 — TanStack Query dan kerangka Server Action (M)

**Tujuan.** Dua kerangka dasar siap dipakai: **mutasi** lewat Server Action berbentuk `runAction` + `ActionResult`, dan `QueryClient` TanStack Query untuk pembacaan di klien. Endpoint REST yang dibaca `QueryClient` dibangun di `API-1`; guard menyusul di `AUTH-2`. tRPC dan `superjson` **tidak dipasang** (ADR-25).

**Package**

```bash
pnpm add @tanstack/react-query
```

Server Action tidak butuh paket tambahan (fitur bawaan Next.js).

**File**

| Path | Isi |
| --- | --- |
| `src/lib/api/query-client.ts` | Pabrik `QueryClient`: `staleTime` bawaan 30 detik, `retry` hanya untuk galat jaringan dan 5xx (tidak untuk 4xx); peta `staleTime` per kelas cache menyusul di `CCH-2` |
| `src/components/common/query-provider.tsx` | `QueryClientProvider` untuk Client Component; dipasang di `src/app/layout.tsx` |
| `src/types/api.ts` | Tipe amplop: `ApiSuccess<T>`, `ApiError`, `ApiErrorItem`, `ApiPagination`, `ApiDebug` (tipe saja; `07_API_STANDARD.md` Bagian 3.4) |
| `src/types/action.ts` | `ActionResult<T>` = `ApiSuccess<T>` + `invalidated_tags` dan `redirect_to`, atau `ApiError` (SDD Bagian 5.3) |
| `src/actions/_shared/run-action.ts` | Kerangka `runAction`: validasi Zod `z.strictObject()`, pemetaan `AppError` dan `ZodError` ke `ActionResult` (pembangun amplop minimal: `status`, `code`, `message`, `request_id`, `timestamp`; diganti `buildSuccess`/`buildError` penuh di `API-1`), lempar ulang `redirect`/`notFound`, log ke Sentry untuk error tak terduga. Guard ditambah di `AUTH-2`; deadline, idempotensi, dan `invalidateTags` di `API-1`/`CCH-1`. Berkas ini **bukan** berkas `'use server'` |
| `src/actions/ping-actions.ts` | `'use server'`; Server Action contoh `echo` untuk menguji kerangka (dihapus saat Server Action nyata pertama dibuat di `LAB-1`) |

Berkas `'use server'` hanya boleh mengekspor fungsi `async`; helper berada di `_shared` [VERIFIKASI aturan ekspor pada versi Next.js terpasang].

**API**

| Operasi | Tipe | Fungsi |
| --- | --- | --- |
| `echo` (`ping-actions.ts`) | action | Mengembalikan input; input tidak valid menghasilkan `status: "error"`, `code: 422`, dan `errors[]` |

**Selesai bila:** Server Action `echo` mengembalikan `status: "success"` untuk input valid dan `status: "error"` (`code: 422`, dengan `errors[]`) untuk input tidak valid; sebuah Client Component contoh memakai `useQuery` dengan fungsi dummy lewat `QueryProvider` tanpa galat.

### FND-7 — Tes dan CI (S)

**Package**

```bash
pnpm add -D vitest @vitejs/plugin-react vite-tsconfig-paths jsdom @testing-library/react @testing-library/jest-dom
pnpm add -D @playwright/test
pnpm add -D testcontainers @testcontainers/postgresql @testcontainers/redis
```

**File**

| Path | Isi |
| --- | --- |
| `vitest.config.ts` | Dua proyek: `unit` (jsdom) dan `integration` (node, Testcontainers) |
| `tests/unit/`, `tests/integration/`, `tests/e2e/` | Folder tes |
| `tests/helpers/db.ts` | Menyalakan Postgres uji + menerapkan migrasi |
| `playwright.config.ts` | Browser Chromium, `baseURL`, `webServer` |
| `.github/workflows/ci.yml` | Pipeline: install → lint → typecheck → unit → integration → build; `pnpm audit` |

**Selesai bila:** satu tes unit dan satu tes integrasi (koneksi DB) lolos di CI.

### API-1 — Kerangka REST `/api/v1`: `defineRoute`, envelope, ETag/304, deadline (L)

**Tujuan.** Jalur baca klien siap dipakai: satu pembungkus `defineRoute` menjalankan **guard → validasi → ETag/304 → handler (dengan deadline) → envelope**, dengan request/response (amplop `status`/`code`/`request_id`), status HTTP, katalog `error_code`, paginasi halaman, dan timeout yang seragam sejak awal (SDD Bagian 7 dan 10.3; `06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md`). Di slice ini ETag dihitung dari **hash muatan `{ data, pagination }`** (tanpa `request_id`, `timestamp`, `message`) dan invalidasi memakai tag Next.js; cache Redis dan ETag versi tag menyusul di `CCH-1` (prinsip: versi sederhana dulu, lalu upgrade).

**Prasyarat.** `FND-6`, `FND-7` (tes dan CI).

**Package**

```bash
pnpm add -D @redocly/cli
```

`@redocly/cli` untuk lint OpenAPI [VERIFIKASI nama paket dan aturan bawaan]. Pembangkit OpenAPI memakai `z.toJSONSchema` bawaan Zod 4 (terverifikasi pada 4.0.0) atau `@asteasolutions/zod-to-openapi` [VERIFIKASI kompatibilitas versi Zod]; tidak ada paket tambahan lain.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/api/envelope.ts` | `buildSuccess(message, data, { code?, pagination? })` dan `buildError(error_code, { errors?, debug? })` menghasilkan amplop dengan urutan kunci tetap; `newRequestId()` (`req-<UUID v4>`); `timestamp` dayjs `YYYY-MM-DDTHH:mm:ss[Z]` (UTC); pembangun `debug` hanya bila `APP_ENV=development` dan `API_DEBUG=true`. Satu-satunya tempat amplop dibuat (lint `simlab/no-manual-envelope`) |
| `src/config/error-codes.ts` | Katalog 53 `error_code` → status HTTP dan pesan tetap (sumber tunggal; selaras `07_API_STANDARD.md` Bagian 5.1) (T-62) |
| `src/config/validation-rules.ts`, `src/config/validation-messages.ts` | Kosakata tertutup 31 `rule` dan pesan Bahasa Indonesia per `rule` (`07_API_STANDARD.md` Bagian 5.3) |
| `src/lib/api/zod-issues.ts` | `zodIssueToErrorItems(issue, input)`: isu Zod → daftar `{ field, rule }` (pesan dari `validation-messages.ts`); `field` berupa jalur `snake_case`; `unrecognized_keys` menjadi satu item per kunci (T-63; terverifikasi pada Zod 4.0.0, 07 Bagian 5.3.1) |
| `src/lib/api/pagination.ts` | `paginationQuerySchema` (`page`, `per_page`: bawaan 1 dan 10, maksimum 100) dan `buildPagination({ page, perPage, totalItems, url })` dengan `links` absolut dari `APP_URL` (parameter query berurutan alfabet); batas `page × per_page` ≤ 50.000 (422 `max_offset`) (T-61) |
| `src/lib/auth/from-auth-error.ts` | `fromAuthError(err)`: galat bawaan Better Auth → `error_code` katalog (dipakai `authClient` di slice `AUTH-*`; T-66) |
| `src/lib/errors.ts` (ubah) | `AppError(errorCode, errors?)` dengan 53 `error_code`; status HTTP dan pesan diambil dari `error-codes.ts`; dipakai `defineRoute` dan `runAction` |
| `src/lib/api/define-route.ts` | `defineRoute(spec)` untuk `GET`: `id`, `path`, `permission`, `query` (Zod), `cache` (kelas), `timeout` (kelas), `message` (pesan sukses tetap), `handler` (mengembalikan `{ data, totalItems? }`); urutan guard → Zod → ETag/304 → handler → `buildSuccess` (dengan `pagination` untuk daftar berpaginasi); header `X-Request-Id`, `Cache-Control`, `Vary: Cookie, Accept-Encoding`; `405` (+ `Allow`) dan `415` untuk metode atau media type yang salah |
| `src/lib/api/etag.ts` | `weakEtag(...)` (`W/"<22 karakter base64url>"`), pembanding `If-None-Match` (daftar nilai, `*`, perbandingan weak) |
| `src/lib/api/deadline.ts` | `withDeadline(ms, signal)`: `AbortSignal` diteruskan ke Prisma dan `fetch`; lewat batas → `504 ERR_DEADLINE_EXCEEDED` |
| `src/lib/api/client.ts` | `apiGet<T>(path, { query, signal, timeoutClass })`: `fetch` dengan `cache: 'no-store'` dan `If-None-Match` manual dari `{ etag, data, pagination }` terakhir; pada `304` memakai data lama; timeout klien per kelas; `ApiClientError` (membawa `error_code`, `errors`, `request_id`) [VERIFIKASI perilaku `fetch` dan cache HTTP pada versi terpasang] |
| `src/config/timeouts.ts` | 12 kelas timeout (klien dan deadline server) dan `JOB_TIMEOUTS` (SDD Bagian 14.7) |
| `src/config/cache.ts` | 12 kelas cache (`Cache-Control`, TTL server, `staleTime` klien, penyimpanan klien); di slice ini hanya `Cache-Control` dan `staleTime` yang aktif |
| `src/config/cache-tags.ts` | Kamus tag tunggal (`tags.labList()`, `tags.dash(labId)`, ...) |
| `src/lib/cache/invalidate.ts` | `invalidateTags(list, ctx)` **versi minimal**: `updateTag` (di Server Action) atau `revalidateTag(tag, { expire: 0 })` (di Route Handler) [VERIFIKASI API]; Redis ditambah di `CCH-1` |
| `src/actions/_shared/run-action.ts` (ubah) | Deadline kelas `M_STD`/`M_HEAVY`, opsi `idempotent` (`Idempotency-Key`), opsi `invalidates` memanggil `invalidateTags` setelah commit; `invalidated_tags` dikembalikan ke klien; hasil dibangun `buildSuccess`/`buildError` |
| `src/hooks/queries/keys.ts` | Pabrik query key (satu sumber untuk hook dan invalidasi) |
| `src/app/api/v1/ping/route.ts` | `GET /api/v1/ping`: endpoint contoh lewat `defineRoute` (dihapus di `LAB-1`) |
| `src/app/api/v1/health/route.ts` | `GET /api/v1/health` (kelas `HEALTH`, `no-store`): `200` amplop sukses dengan `data: { status }` bila sehat; `503` amplop error `ERR_DEPENDENCY_DOWN` saat proses mulai berhenti |
| `scripts/gen-openapi.ts` | Membangkitkan `docs/openapi.json` dari registri `defineRoute` dan `runAction`; salinan awal kontrak = `09_openapi.json` paket dokumen ini |
| `package.json` (ubah) | `openapi:gen`, `openapi:lint` (`redocly lint docs/openapi.json`) |
| `.github/workflows/ci.yml` (ubah) | Langkah drift (`pnpm openapi:gen && git diff --exit-code docs/openapi.json`) dan lint OpenAPI |
| `src/lib/env.ts` (ubah) | `APP_ENV` dan `API_DEBUG`; boot ditolak bila `API_DEBUG=true` tetapi `APP_ENV` bukan `development` (T-59) |
| `eslint-rules/no-manual-envelope.mjs` | Aturan kustom `simlab/no-manual-envelope`: literal objek berbentuk amplop (`status` + `request_id`) di luar `envelope.ts` ditolak |
| `tests/unit/etag.test.ts` | Perbandingan `If-None-Match`: nilai tunggal, daftar, `*`, weak |
| `tests/integration/api-contract.test.ts` | T-40, T-60 (kontrak amplop), T-64 (ETag tidak bergantung `request_id`/`timestamp`), T-65 (bentuk hasil Server Action), dan format error (di bawah) |
| `tests/unit/{error-catalog,zod-issues,pagination,from-auth-error}.test.ts` | T-62, T-63, T-61, T-66 |
| `tests/integration/debug-block.test.ts` | T-59 |

**Langkah**

1. Tulis `etag.ts`, `error-codes.ts`, `validation-*.ts`, `zod-issues.ts`, `pagination.ts`, `envelope.ts`, `deadline.ts`, dan pemeta error **dengan tes unit lebih dulu** (T-61 sampai T-63).
2. Bangun `defineRoute` dan endpoint `ping`; tes integrasi: `200` + `ETag`, lalu `If-None-Match` sama → `304` tanpa badan.
3. Bangun `apiGet` dan satu hook contoh; pastikan klien memakai data lama saat `304` dan membatalkan permintaan di batas timeout kelasnya.
4. Ubah `runAction`: deadline, idempotensi, `invalidateTags`; tes bahwa tag dipanggil **setelah** commit dan **sebelum** hasil dikembalikan.
5. Bangun pembangkit OpenAPI, pasang drift check dan lint di CI.
6. `GET /api/v1/health` menggantikan `GET /api/health` yang lama (tidak ada lagi rute `/api/health`).

**API**

| Operasi | Tipe | Kelas cache / timeout | Status |
| --- | --- | --- | --- |
| `GET /api/v1/ping` | route (contoh) | `NONE` / `Q_FAST` | 200, 304 |
| `GET /api/v1/health` | route | `NONE` / `HEALTH` | 200, 503 |

**Selesai bila**

- [ ] `GET /api/v1/ping` pertama → `200` dengan `ETag` weak, `Cache-Control: private, no-cache`, `Vary: Cookie, Accept-Encoding`; permintaan kedua dengan `If-None-Match` sama → `304` tanpa badan (T-40).
- [ ] Respons error berbentuk `{ status: "error", code, message, error_code, request_id, timestamp, errors }` (urutan kunci tetap), berheader `Cache-Control: no-store`, tanpa `ETag`; `code` sama dengan status HTTP (T-60, T-62).
- [ ] Query tidak valid (mis. `per_page=500`) → 422 `ERR_VALIDATION_FAILED` dengan `errors[]` berisi `field`, `rule`, `message` (T-63); daftar berpaginasi memuat `pagination` benar (T-61).
- [ ] Blok `debug` tidak pernah muncul bila `APP_ENV` bukan `development`, walau `API_DEBUG=true` dan header `X-Debug` dikirim (T-59); dua `GET` identik menghasilkan ETag sama walau `request_id` berbeda (T-64).
- [ ] Handler yang lebih lama dari deadline → `504 ERR_DEADLINE_EXCEEDED`; klien membatalkan permintaan pada batas kelasnya.
- [ ] Metode selain `GET` → `405` dengan `Allow`; media type salah → `415`.
- [ ] `pnpm openapi:gen` tidak menghasilkan diff dan lint OpenAPI lulus.
- [ ] Penegakan "tanpa sesi + `If-None-Match` benar → `401`, bukan `304`" (T-44) diaktifkan di `AUTH-2` setelah guard ada.

**Upgrade nanti:** cache Redis dan ETag versi tag (`CCH-1`); cache klien (`CCH-2`); rute berkas dan ekspor (`CCH-3`, `WRK-1`).

### NPO-1 — Aturan non-blocking, anti-N+1, dan batas konkurensi (M)

**Tujuan.** Pagar otomatis sebelum fitur domain dibangun: lint yang menolak pola yang memblokir event loop, anggaran query per endpoint yang diuji, batas konkurensi untuk pekerjaan CPU, dan pemantauan event loop (SDD Bagian 14.2 dan 14.6; `08_CONCURRENCY.md`, aturan NB-01 sampai NB-14 dan Q-01 sampai Q-07).

**Prasyarat.** `FND-7`, `API-1`.

**Package**

```bash
pnpm add p-limit
pnpm add -D eslint-plugin-n eslint-plugin-security
```

[VERIFIKASI kompatibilitas plugin dengan konfigurasi flat ESLint terpasang.]

**File**

| Path | Isi |
| --- | --- |
| `eslint.config.mjs` (ubah) | `n/no-sync`; `no-restricted-imports` untuk `worker_threads`, `child_process`, `exceljs`, `xlsx` di luar `src/worker/**` dan `src/lib/export/**`; `security/detect-unsafe-regex`; `no-await-in-loop` (pengecualian harus beranotasi alasan) |
| `eslint-rules/no-prisma-in-loop.mjs` | Aturan kustom `simlab/no-prisma-in-loop`: panggilan Prisma di dalam perulangan atau `map` ditolak (Q-01) |
| `src/config/concurrency.ts` | Batas: semaphore Argon2 = 2, `sharp` concurrency = 2, ukuran batch, konkurensi antrean worker |
| `src/lib/concurrency/semaphore.ts` | Pembungkus `p-limit` untuk Argon2 dan `sharp` |
| `src/lib/observability/event-loop.ts` | `monitorEventLoopDelay`: p99 ditulis ke log dan `metrics:latest`; peringatan bila lebih dari 100 ms |
| `src/lib/observability/query-counter.ts` | Penghitung query Prisma per permintaan (hook `$extends` atau event `query` [VERIFIKASI]); `X-Query-Count` hanya di dev dan tes |
| `tests/helpers/expect-max-queries.ts` | `expectMaxQueries(n, fn)` untuk tes integrasi per endpoint |
| `src/instrumentation.ts` (ubah) | Menyalakan monitor event loop |
| `src/lib/env.ts` (ubah) | `UV_THREADPOOL_SIZE` (produksi, bawaan 8 [USULAN]) |

**Langkah**

1. Pasang plugin dan aturan lint; tambahkan berkas sampel pelanggaran di `tests/lint-fixtures/` dan tes yang memastikan lint **gagal** pada sampel (T-56).
2. Bangun penghitung query dan `expectMaxQueries`; tulis tes contoh dengan skala N=5 versus N=50 (cikal T-49).
3. Pasang monitor event loop dan semaphore; cetak ringkasan NB-01..NB-14 di `docs/` dan rujuk di templat PR.

**Selesai bila**

- [ ] Berkas sampel dengan `readFileSync`, `child_process`, atau `await` dalam perulangan gagal lint (T-56).
- [ ] `expectMaxQueries` gagal pada kode contoh yang memanggil Prisma dalam perulangan, lulus pada versi ber-batch (N=5 dan N=50 menghasilkan jumlah query sama).
- [ ] Event loop delay p99 tercatat di log; peringatan muncul bila melewati 100 ms.
- [ ] Panduan NB-01..NB-14 dirujuk di templat PR.

**Upgrade nanti:** thread pekerja untuk pekerjaan CPU berat (`WRK-1`); uji beban event loop (`HRD-4`).

### FND-8 — Sentry (S, boleh ditunda sampai `AUTH-1` jalan)

**Package**

```bash
pnpm dlx @sentry/wizard@latest -i nextjs
```

**File**

| Path | Isi |
| --- | --- |
| `sentry.server.config.ts`, `sentry.edge.config.ts` | `sendDefaultPii: false`, `beforeSend` menghapus password, token, cookie |
| `src/instrumentation.ts`, `src/instrumentation-client.ts` | Registrasi Sentry |
| `src/app/global-error.tsx` | Melaporkan error render ke Sentry |
| `next.config.ts` | Dibungkus `withSentryConfig` (sourcemap upload memakai token CI) |

**Selesai bila:** error uji muncul di proyek Sentry tanpa data sensitif.

---
## 6. Fase 1 — Autentikasi (Better Auth)

Fitur autentikasi dibangun sebagai satu rangkaian slice yang dimulai dari yang paling kecil (login email + password) dan ditumpuk sampai utuh (role, hierarki akun, audit, lupa password, profil, 2FA). Prinsip utamanya: **Better Auth adalah fondasi**; aplikasi hanya mengatur konfigurasi, hook, dan tampilan.

### 6.1 Urutan pengerjaan dan titik keputusan

```mermaid
flowchart TD
  A1["AUTH-1 Login email + password + seed Creator Web"] --> A2["AUTH-2 Role, permission, guard terpusat"]
  A2 --> A3["AUTH-3 Hierarki akun, proteksi Creator Web, audit inti"]
  A3 --> Q{"Butuh kirim email sekarang?"}
  Q -- "Ya" --> I2["INFRA-2 Mail service"]
  Q -- "Belum" --> A5["AUTH-5 Profil, ganti password, sesi aktif"]
  I2 --> A4["AUTH-4 Lupa dan reset password"]
  A4 --> A5
  A5 --> A6["AUTH-6 2FA TOTP + backup code"]
  A6 --> A8["AUTH-8 Prosedur darurat 2FA Creator Web"]
  A8 --> R{"Ingin OTP lewat email juga?"}
  R -- "Ya" --> A7["AUTH-7 OTP email (opsional)"]
  R -- "Tidak" --> N["Lanjut ke Fase 2"]
  A7 --> N
  A3 -.-> I1["INFRA-1 Redis: sesi sekunder dan rate limit"]
  I1 -.-> I3["INFRA-3 Antrean dan worker"]
  I2 -.-> I3
```

Aturan penting dalam fase ini:

- `AUTH-1` sampai `AUTH-3` **berurutan dan tidak boleh dilewati**. Setelah `AUTH-2` aktif, endpoint `/api/auth/admin/*` sudah terbuka untuk klien berizin, sehingga **jangan deploy ke jaringan sekolah sebelum `AUTH-3` selesai** (hook hierarki akun).
- `INFRA-1` boleh di belakang: di dev, rate limit dan sesi memakai penyimpanan bawaan. Wajib ada sebelum produksi.
- `INFRA-2` hanya ditarik maju bila slice berikutnya memang butuh email (`AUTH-4`, `AUTH-7`, `USR-2`).
- 2FA yang dirancang di PRD/SDD adalah **password + TOTP (aplikasi authenticator) atau backup code**; ini tidak butuh email. 2FA **wajib hanya untuk Creator Web**; Kaprog dan peran lain mengaktifkannya sendiri di Pengaturan → Keamanan (keputusan 22 Okt 2026). Bila Anda ingin **OTP lewat email**, itu `AUTH-7` dan butuh `INFRA-2`.
- `AUTH-8` (prosedur darurat) **harus selesai sebelum** `ENFORCE_2FA` diaktifkan di produksi, karena Kaprog tidak dapat mereset 2FA Creator Web.

### 6.2 Bagaimana satu permintaan diproses (hasil akhir fase)

```mermaid
flowchart TD
  U["Browser"] --> P{"proxy.ts: ada cookie sesi?"}
  P -- "Tidak" --> L["Alihkan ke /login"]
  P -- "Ya" --> LY["Layout (dashboard): requirePage"]
  LY -- "Sesi tidak valid" --> L
  LY --> T["Server Action (runAction) atau GET /api/v1 (defineRoute)"]
  T --> G1["getActor: sesi + lab scope"]
  G1 --> G2["assertTwoFactorPolicy"]
  G2 --> G3["assertPermission: access control Better Auth"]
  G3 --> G4["assertLabInScope: cek lab scope"]
  G4 --> ET["Khusus GET: validasi, ETag dan 304, cache Redis"]
  ET --> SV["Service: aturan bisnis, transaksi, audit"]
  SV --> RP["Repository: Prisma + withLabScope"]
  RP --> DB[("PostgreSQL")]
  U --> BA["/api/auth/*: Better Auth"]
  BA --> RL["rateLimit bawaan"]
  RL --> HB["hooks.before: hierarki akun, blok endpoint yang dimatikan"]
  HB --> EP["Endpoint Better Auth"]
  EP --> DH["databaseHooks: protectSystemOwner"]
  DH --> HA["hooks.after: audit"]
```

### 6.3 Peta file fitur autentikasi yang utuh

Kolom kanan menunjuk slice yang membuat atau mengubah file tersebut.

```text
src/
├─ app/
│  ├─ (auth)/                                   # layout tanpa sidebar
│  │  ├─ layout.tsx                             # AUTH-1  kartu di tengah, alihkan ke /dashboard bila sudah login
│  │  ├─ login/page.tsx                         # AUTH-1  URL /login
│  │  ├─ forgot-password/page.tsx               # AUTH-4
│  │  ├─ reset-password/page.tsx                # AUTH-4
│  │  ├─ two-factor/page.tsx                    # AUTH-6  (AUTH-7 menambah tab OTP email)
│  │  └─ onboarding/page.tsx                    # USR-2
│  ├─ (dashboard)/
│  │  ├─ layout.tsx                             # AUTH-1 guard sesi, AUTH-2 sidebar + requirePage, AUTH-6 pemeriksaan 2FA
│  │  ├─ dashboard/page.tsx                     # AUTH-1 placeholder, isi di DSH-1
│  │  ├─ setup-2fa/page.tsx                     # AUTH-6  halaman paksa setup 2FA
│  │  └─ pengaturan/
│  │     ├─ layout.tsx                          # AUTH-5  tab: Profil, Keamanan, Sesi
│  │     ├─ profil/page.tsx                     # AUTH-5
│  │     ├─ keamanan/page.tsx                   # AUTH-5 ganti password, AUTH-6 kartu 2FA
│  │     └─ sesi/page.tsx                       # AUTH-5
│  └─ api/
│     ├─ auth/[...all]/route.ts                 # AUTH-1  handler Better Auth
│     └─ v1/me/route.ts                         # AUTH-2  GET /api/v1/me (profil, permission, lab scope)
├─ proxy.ts                                     # AUTH-1  pengalihan cepat (optimistic)
├─ config/
│  ├─ permissions.ts                            # AUTH-2  access control (isomorfik, tanpa impor server)
│  ├─ navigation.ts                             # AUTH-2  menu + permission
│  └─ security.ts                               # AUTH-6  TWO_FACTOR_REQUIRED_ROLES = ['creator_web']
├─ types/
│  └─ access.ts                                 # AUTH-2  ActorContext, LabScope
├─ lib/
│  ├─ auth/
│  │  ├─ auth.ts                                # AUTH-1  betterAuth({...}), diperluas tiap slice
│  │  ├─ auth-client.ts                         # AUTH-1  createAuthClient, diubah AUTH-2/5/6
│  │  ├─ password.ts                            # AUTH-1  Argon2id hash/verify
│  │  ├─ policy.ts                              # AUTH-3  assertCanManageTarget (hanya Creator Web; hard delete ditolak)
│  │  ├─ hooks.ts                               # AUTH-3  hooks.before dan hooks.after
│  │  ├─ protect-system-owner.ts                # AUTH-3  databaseHooks
│  │  └─ secondary-storage.ts                   # INFRA-1 Redis
│  ├─ audit/
│  │  ├─ record.ts                              # AUTH-3  audit.record(tx, entry)
│  │  └─ redact.ts                              # AUTH-3
│  ├─ api/
│  │  └─ define-route.ts                        # API-1 membuat; AUTH-2 menambah guard; AUTH-6 kebijakan 2FA; LAB-2 lab scope
│  ├─ validations/
│  │  ├─ auth-schema.ts                         # AUTH-1/4/6  login, password, two-factor
│  │  └─ profile-schema.ts                      # AUTH-5/USR-2
│  └─ can.ts                                    # AUTH-2  can(role, resource, action) untuk UI
├─ services/
│  ├─ access/
│  │  ├─ get-actor.ts                           # AUTH-2  getActor(headers) -> ActorContext
│  │  ├─ guards.ts                              # AUTH-2  assertPermission; AUTH-6 assertTwoFactorPolicy; LAB-2 assertLabInScope
│  │  └─ page-guard.ts                          # AUTH-2  requirePage (layout dan halaman)
│  ├─ auth/session.ts                           # AUTH-1  getSession() untuk Server Component
│  └─ profile/
│     ├─ profile-queries.ts                     # AUTH-2  profile.get
│     ├─ profile-service.ts                     # USR-2   setInitialPassword
│     └─ index.ts
├─ actions/
│  ├─ _shared/run-action.ts                     # FND-6 kerangka, AUTH-2 guard
│  └─ profile-actions.ts                        # USR-2   setInitialPassword
└─ components/
   ├─ auth/
   │  ├─ login-form.tsx                         # AUTH-1
   │  ├─ forgot-password-form.tsx               # AUTH-4
   │  ├─ reset-password-form.tsx                # AUTH-4
   │  └─ two-factor-verify-form.tsx             # AUTH-6
   ├─ profile/                                  # AUTH-5/6: profile-form, change-password-form,
   │                                            #   session-list, two-factor-setup, two-factor-manage, onboarding-wizard (USR-2)
   └─ common/
      ├─ app-sidebar.tsx                        # AUTH-2
      └─ user-menu.tsx                          # AUTH-1
scripts/
└─ break-glass/reset-creator-2fa.ts             # AUTH-8  prosedur darurat server-only (bukan bagian bundle aplikasi)
prisma/
├─ seed.ts                                      # AUTH-1 Creator Web, AUTH-2 role
└─ migrations/                                  # skema Better Auth (CLI), audit_logs, trigger (protect_system_owner, forbid_user_hard_delete)
```

Domain `auth` **tidak memiliki rute REST `/api/v1` maupun Server Action**: semua jalur identitas (login, logout, 2FA, lupa dan reset password, ganti password, sesi) dilayani Better Auth di `/api/auth/*` lewat `authClient`, agar rate limit dan hook bawaan Better Auth tetap berlaku (panggilan `auth.api.*` dari Server Action tidak terkena rate limit HTTP Better Auth). Server Action hanya dipakai untuk langkah yang memang harus dipicu server, seperti `setInitialPassword` (USR-2).

---

### AUTH-1 — Login email + password dan seed Creator Web (M)

**Tujuan.** Satu akun (Creator Web) bisa login dan logout; halaman dashboard hanya terbuka bila sudah login. Belum ada role granular, email, atau 2FA.

**Prasyarat.** `FND-1` sampai `FND-6`.

**Package**

```bash
pnpm add better-auth @node-rs/argon2 uuid
pnpm dlx shadcn@latest add card form input button alert
```

`react-hook-form`, `@hookform/resolvers`, dan `zod` sudah ada dari `FND-4`/`FND-2`.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/auth/auth.ts` | Konfigurasi Better Auth (lihat pola di bawah) |
| `src/lib/auth/password.ts` | `argon2idHash` dan `argon2idVerify` memakai `@node-rs/argon2` (Argon2id; parameter awal 19 MiB, iterasi 2, paralelisme 1 [USULAN]) |
| `src/services/auth/session.ts` | `getSession()` = `auth.api.getSession({ headers: await headers() })`, dibungkus `cache()` React |
| `src/app/api/auth/[...all]/route.ts` | `export const { GET, POST } = toNextJsHandler(auth)` |
| `src/lib/auth/auth-client.ts` | `createAuthClient()` (dari `better-auth/react`) |
| `src/lib/validations/auth-schema.ts` | Zod `loginSchema`: `email` (huruf kecil, valid), `password` (wajib) |
| `src/components/auth/login-form.tsx` | React Hook Form + `authClient.signIn.email`, pesan error generik |
| `src/app/(auth)/layout.tsx` | Kartu tengah; alihkan ke `/dashboard` bila sudah login |
| `src/app/(auth)/login/page.tsx` | Halaman `/login` |
| `src/proxy.ts` | Tanpa cookie sesi → alihkan ke `/login` (hanya pemeriksaan keberadaan cookie) |
| `src/app/(dashboard)/layout.tsx` | Validasi sesi penuh di server; `redirect('/login')` bila kosong |
| `src/app/(dashboard)/dashboard/page.tsx` | Placeholder "Selamat datang" |
| `src/components/common/user-menu.tsx` | Menu pengguna + tombol Keluar (`authClient.signOut`) |
| `prisma/schema.prisma` + migrasi `auth_core` | Tabel Better Auth hasil CLI |
| `prisma/seed.ts` | Membuat Creator Web lewat `auth.api.createUser` (bukan `prisma.user.create`) |
| `.env.example` | `BETTER_AUTH_SECRET`, `BETTER_AUTH_URL`, `SEED_OWNER_EMAIL`, `SEED_OWNER_PASSWORD` (nilai asli hanya di `.env` lokal) |

Pola konfigurasi (kontrak, cek nama opsi ke dokumentasi versi terpasang [VERIFIKASI]):

```ts
// src/lib/auth/auth.ts (AUTH-1)
export const auth = betterAuth({
  appName: 'SIMLAB TKJ',
  baseURL: env.BETTER_AUTH_URL,
  trustedOrigins: [env.APP_URL],
  database: prismaAdapter(db, { provider: 'postgresql' }),
  emailAndPassword: {
    enabled: true,
    disableSignUp: true,            // akun hanya dibuat admin atau seed
    minPasswordLength: 12,
    password: { hash: argon2idHash, verify: argon2idVerify },
  },
  session: { expiresIn: 60 * 60 * 24 * 7, updateAge: 60 * 60 * 24, cookieCache: { enabled: true, maxAge: 60 } },
  advanced: {
    useSecureCookies: env.NODE_ENV === 'production',
    database: { generateId: () => uuidv7() },
  },
  plugins: [admin(), nextCookies()], // admin dipasang sekarang agar seed memakai createUser; nextCookies harus terakhir
});
```

**Langkah**

1. Tulis `lib/auth/auth.ts`, lalu bangkitkan skema: `pnpm dlx auth@latest generate`, tempel hasilnya ke `prisma/schema.prisma`, sesuaikan `@@map` snake_case sesuai ERD, lalu `pnpm db:migrate --name auth_core`.
2. Buat route handler, klien, dan helper sesi.
3. Buat halaman login dan layout `(auth)`. Pesan kegagalan **tidak** membedakan "email salah" dan "password salah".
4. Buat `proxy.ts` dan guard di layout `(dashboard)`; bungkus bagian yang membaca sesi dengan `<Suspense>` bila Cache Components aktif.
5. Isi `seed.ts`: panggil `auth.api.createUser` dengan email dan password dari env, `role: 'admin'` dulu (diganti `creator_web` di `AUTH-2`).
6. Tombol Keluar di `user-menu.tsx`.

**API yang tersedia setelah slice ini**

| Jalur | Pemilik | Fungsi |
| --- | --- | --- |
| `POST /api/auth/sign-in/email` | Better Auth | Login |
| `POST /api/auth/sign-out` | Better Auth | Logout |
| `GET /api/auth/get-session` | Better Auth | Sesi saat ini |

**Selesai bila**

- [ ] `pnpm db:seed` membuat Creator Web; password tersimpan sebagai hash Argon2id.
- [ ] Login benar → `/dashboard`; login salah → pesan generik; logout → `/login`.
- [ ] Membuka `/dashboard` tanpa sesi → `/login`.
- [ ] Pendaftaran publik ditolak (`POST /api/auth/sign-up/email` gagal).
- [ ] Tes: unit hash/verify; integrasi login benar/salah; e2e login → dashboard → logout.

**Upgrade nanti:** role granular (`AUTH-2`), Redis dan rate limit (`INFRA-1`), lupa password (`AUTH-4`), 2FA (`AUTH-6`).

---

### AUTH-2 — Role, permission, dan guard terpusat (M)

**Tujuan.** Setiap Server Action, rute REST `GET /api/v1`, dan halaman tahu siapa pemanggilnya dan apa yang boleh dilakukannya lewat **satu implementasi guard** (SDD Bagian 10.3); menu sidebar mengikuti permission.

**Prasyarat.** `AUTH-1`, `API-1`.

**Package.** Tidak ada paket baru (access control adalah bagian dari `better-auth`). Komponen UI: `pnpm dlx shadcn@latest add sidebar collapsible badge` bila belum ada.

**File**

| Path | Isi |
| --- | --- |
| `src/config/permissions.ts` | `statements` + `createAccessControl` + empat role lewat `ac.newRole` (`creator_web`, `kaprog`, `kepala_lab_tik`, `staf_lab`; tidak ada role Peminjam karena guru dan murid tidak memiliki akun). **Mulai kecil**: `dashboard`, `profile`, `user`, `session`, `lab`; resource lain ditambah bersama domainnya |
| `src/lib/can.ts` | `can(role, resource, action)` murni (tanpa dependensi server) untuk UI |
| `src/lib/auth/auth.ts` (ubah) | `admin({ ac, roles, defaultRole: 'staf_lab' })` (pengaman; akun selalu dibuat dengan role eksplisit); `user.additionalFields`: `phone`, `position`, `employeeNo`, `isSystemOwner` (`input: false`) |
| `src/lib/auth/auth-client.ts` (ubah) | `adminClient({ ac, roles })` |
| `src/types/access.ts` | `ActorContext` dan `LabScope` (SDD Bagian 5.3); sementara semua peran memakai `{ kind: 'ALL' }` |
| `src/services/access/get-actor.ts` | `getActor(headers)`: `auth.api.getSession` lalu membentuk `ActorContext` |
| `src/services/access/guards.ts` | `assertPermission` dan `assertSystemOwner`. `assertTwoFactorPolicy` ditambah di `AUTH-6`, `assertLabInScope` di `LAB-2` |
| `src/services/access/page-guard.ts` | `requirePage({ permission? })` untuk layout dan halaman: tanpa sesi → `redirect('/login')`, tanpa permission → `notFound()` |
| `src/actions/_shared/run-action.ts` (ubah) | Menambah guard: `getActor` → `assertPermission` → validasi Zod (urutan SDD Bagian 10.3); opsi `permission` dan `systemOwnerOnly` |
| `src/lib/api/define-route.ts` (ubah) | Menambah guard: `getActor` → `assertPermission` → validasi Zod → ETag/304 (urutan SDD Bagian 10.3); opsi `permission` dan `systemOwnerOnly` hanya membungkus `guards.ts`. Tanpa sesi → `401` **sebelum** `If-None-Match` dibandingkan |
| `src/services/profile/profile-queries.ts`, `src/services/profile/index.ts` | `getOwnProfile(actor)` |
| `src/app/api/v1/me/route.ts` | `GET /api/v1/me` (`profileGet`): endpoint REST pertama yang dijaga; kelas cache `ME`, timeout `Q_FAST`; dependensi tag `scope:{actor}` |
| `src/hooks/queries/use-me.ts` | Hook `useMe` (profil, permission, lab scope untuk UI) |
| `src/config/navigation.ts` | Daftar menu: `{ title, href, icon, permission }` |
| `src/components/common/app-sidebar.tsx` | Sidebar shadcn yang menyaring menu memakai `can()` |
| `src/app/(dashboard)/layout.tsx` (ubah) | Memakai `requirePage()` dan menampilkan sidebar |
| `prisma/seed.ts` (ubah) | Role Creator Web menjadi `creator_web` dan penanda `isSystemOwner` [VERIFIKASI cara mengisi field `input: false` lewat `createUser`; cadangan: satu pembaruan Prisma di seed sebagai pengecualian tercatat] |
| `tests/unit/permissions.test.ts` | Matriks role × permission (empat role) dibandingkan dengan SDD Lampiran B |
| `tests/integration/no-borrower-role.test.ts` | Tes T-38: nilai role `peminjam` ditolak (CK `chk_users_role`, `admin.setRole`, undangan) dan `borrower_name` kosong ditolak |
| `tests/helpers/action-context.ts` | Menyiapkan sesi uji agar `headers()` tersedia saat Server Action dipanggil langsung dari Vitest [ASUMSI; VERIFIKASI cara mensimulasikan `next/headers`] |
| `tests/integration/guards.test.ts` | `runAction` dengan spec contoh: tanpa sesi, tanpa permission, input tidak valid |

**Langkah**

1. Definisikan `statements` dan empat role; notasi `resource:action` di dokumen dipetakan ke `resource: ['action']` (SDD Bagian 10.2).
2. Pasang plugin `admin` dengan `ac` dan `roles`; ulangi `pnpm dlx auth@latest generate` karena kolom baru, lalu `pnpm db:migrate --name auth_roles`.
3. Bangun `ActorContext` dari sesi; permission **tidak** disalin ke konteks (diperiksa lewat access control).
4. Tulis guard di `services/access/guards.ts` (`getActor` → `assertPermission`), lalu pasang tipis di tiga adaptor: `runAction`, `defineRoute`, dan `requirePage`. (`assertTwoFactorPolicy` ditambah di `AUTH-6`, `assertLabInScope` di `LAB-2`.)
5. Pindahkan menu ke `config/navigation.ts` dan sembunyikan item tanpa izin.
6. Seed: Creator Web diberi role `creator_web`.

**API**

| Operasi | Tipe | Perm | Fungsi |
| --- | --- | --- | --- |
| `GET /api/v1/me` (`profileGet`) | query | sesi | Data profil sendiri (nama, role, lab scope); kelas cache `ME` |

**Selesai bila**

- [ ] `GET /api/v1/me` tanpa sesi → 401, juga bila `If-None-Match` benar (T-44); dengan sesi → 200 dengan `ETag`.
- [ ] `runAction` dengan spec contoh tanpa sesi → `status: "error"` (`ERR_SESSION_INVALID`); dengan sesi tanpa permission → `status: "error"` (`ERR_FORBIDDEN`) dan handler tidak dijalankan (cikal T-25).
- [ ] Staf Lab tidak melihat menu admin (Pengguna, Ruangan); Creator Web melihat semua.
- [ ] Tes matriks permission hijau.
- [ ] Tes integrasi: `GET /api/v1/...` dengan permission yang tidak dimiliki → 403.

---

### AUTH-3 — Hierarki akun, proteksi Creator Web, dan audit inti (M)

**Tujuan.** Tiga aturan berlaku untuk **semua jalur**, termasuk panggilan langsung ke `/api/auth/admin/*`: (1) hanya Creator Web yang boleh memanggil endpoint admin (Kaprog dan peran lain tidak), (2) akun Creator Web tidak boleh disentuh siapa pun, dan (3) user tidak pernah dihapus fisik. Semua mutasi tercatat.

**Prasyarat.** `AUTH-2`. **Wajib selesai sebelum deploy ke luar mesin dev.**

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/auth/policy.ts` | `assertCanManageTarget(actor, target, change)` (SDD Bagian 10.4): `ERR_HARD_DELETE_FORBIDDEN` (semua pemanggil), `ERR_ADMIN_ENDPOINT_FORBIDDEN` (bukan Creator Web), `ERR_PROTECTED_ACCOUNT` (target akun Creator Web), `ERR_SELF_ACTION_FORBIDDEN` |
| `src/lib/auth/hooks.ts` | `authPolicyBefore` (blok `/sign-in/magic-link` dari HTTP, periksa `/admin/*`; `/admin/remove-user` selalu ditolak), `authAuditAfter` (catat peristiwa auth ke `audit_logs`, termasuk `auth.policy_denied`) |
| `src/lib/auth/protect-system-owner.ts` | `databaseHooks.user.update.before`: menolak perubahan atas akun `isSystemOwner`; `databaseHooks.user.delete.before`: menolak **semua** penghapusan baris user (`ERR_HARD_DELETE_FORBIDDEN`) |
| `src/lib/auth/auth.ts` (ubah) | Menambah `hooks` dan `databaseHooks` |
| `prisma/schema.prisma` (tambah) | Model `AuditLog` (ERD, tabel `audit_logs`) |
| `prisma/migrations/<stempel>_audit_and_guards/migration.sql` | Trigger `protect_system_owner` (UPDATE saja; mencakup `role`, `banned`, `deleted_at`), `forbid_user_hard_delete` (BEFORE DELETE pada `users`, ERD Bagian 11 trigger A2), `forbid_audit_mutation` (audit tak bisa diubah), `REVOKE DELETE, TRUNCATE ON users` dari role aplikasi [VERIFIKASI nama role; dev boleh satu role], constraint dan indeks audit |
| `src/lib/audit/record.ts` | `audit.record(tx, { action, entity, entityId, before?, after?, result })` |
| `src/lib/audit/redact.ts` | Menghapus field sensitif sebelum disimpan |
| `tests/integration/auth-hierarchy.test.ts` | Tes T-03, T-04, T-21, T-23, T-27 (bagian endpoint admin), T-28 (bagian hard delete) |

**Langkah**

1. Tambah model dan migrasi audit; tulis trigger dalam berkas SQL migrasi. Partisi bulanan boleh ditunda ke `HRD-3` (ERD Bagian 10) [OPEN].
2. Tulis `assertCanManageTarget` sebagai fungsi murni dan uji unit terlebih dahulu.
3. Pasang `hooks.before` dan `hooks.after`; mulai dengan peristiwa `auth.login`, `auth.login_failed`, `auth.logout`, `user.role_change`, `user.ban`, `auth.policy_denied`.
4. Pasang `databaseHooks` sebagai lapis kedua.
5. Uji dengan **memanggil endpoint langsung** memakai sesi Kaprog (dan peran non-Creator Web lain), bukan lewat UI.

**Selesai bila**

- [ ] Kaprog memanggil `/api/auth/admin/ban-user`, `set-role`, `remove-user` (atas Creator Web atau siapa pun): ditolak, data tidak berubah (T-21, T-27).
- [ ] Creator Web memanggil `/api/auth/admin/remove-user`: ditolak (`ERR_HARD_DELETE_FORBIDDEN`); `DELETE FROM users` ditolak trigger (T-28).
- [ ] Creator Web tidak dapat mengubah role-nya sendiri (T-04).
- [ ] Ubah role atau ban mencabut sesi target (T-23).
- [ ] Login berhasil dan gagal tercatat di `audit_logs`; kolom sensitif tidak tersimpan.
- [ ] Mengubah atau menghapus baris `audit_logs` lewat SQL ditolak trigger.

---

### INFRA-1 — Redis: penyimpanan sesi sekunder dan rate limit (S, boleh di belakang)

**Tujuan.** Rate limit dan cache sesi berjalan lintas instance dan tidak hilang saat restart. Ini adalah instance Redis **inti** (`redis`: `noeviction`, AOF `everysec`, `requirepass`, 256 MB [USULAN]); instance `redis-cache` untuk cache respons ditambah di `CCH-1` agar data cache yang boleh hilang tidak pernah menyingkirkan sesi, rate limit, atau antrean.

**Prasyarat.** `FND-3` (Redis hidup). Boleh dikerjakan kapan saja setelah `AUTH-1`; wajib sebelum produksi.

**Package**

```bash
pnpm add ioredis @better-auth/redis-storage rate-limiter-flexible
```

`@better-auth/redis-storage` [VERIFIKASI nama paket]. Cadangan bila tidak ada: implementasikan antarmuka `secondaryStorage` (`get`, `set` dengan TTL, `delete`) sendiri di `src/lib/auth/secondary-storage.ts` memakai `ioredis`.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/redis.ts` | Klien `ioredis` tunggal, pembuat kunci (`scope:user:{id}`, `metrics:latest`, `idem:{key}`), dan pembantu kunci (lock) |
| `src/lib/auth/secondary-storage.ts` | Adaptor Redis untuk Better Auth |
| `src/lib/auth/auth.ts` (ubah) | `secondaryStorage`, `rateLimit` dengan `storage: 'secondary-storage'` dan `customRules` login, reset password, verifikasi 2FA, `/magic-link/verify`; `advanced.ipAddress.ipAddressHeaders` mengikuti header dari reverse proxy [VERIFIKASI nama opsi] |
| `src/lib/security/rate-limit.ts` | Pabrik `RateLimiterRedis` + `insuranceLimiter` (memori) untuk jalur **non-auth** (kirim ulang undangan, form publik, upload, ekspor) |
| `src/lib/env.ts` (ubah) | `REDIS_URL`, `AUTH_IP_HEADER` |

**Selesai bila**

- [ ] Login gagal 5 kali dalam 15 menit dari satu IP → 429; IP berbeda tidak berbagi bucket (T-22).
- [ ] Restart aplikasi tidak mereset hitungan rate limit.
- [ ] Mematikan Redis tidak membuat aplikasi mati; perilaku fallback tercatat dan diuji [VERIFIKASI].

---

### INFRA-2 — Mail service: Nodemailer + Handlebars (M)

**Tujuan.** Satu pintu mengirim email, dipakai oleh lupa password, undangan, OTP, dan notifikasi lain. Dibangun minimum dulu: **kirim langsung** (inline); antrean menyusul di `INFRA-3` tanpa mengubah pemanggil.

**Prasyarat.** `FND-2`, `FND-3` (Mailpit), `FND-5` (tabel `email_logs`).

**Package**

```bash
pnpm add nodemailer handlebars
pnpm add -D @types/nodemailer
pnpm add html-to-text   # [USULAN] versi teks dari HTML
```

Prasyarat akun Gmail untuk produksi: aktifkan verifikasi 2 langkah, lalu buat **App Password** untuk akun pengirim. App Password hanya disimpan di `.env`/secret manager. Di dev, gunakan Mailpit sehingga tidak ada email sungguhan terkirim.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/mail/mail-provider.ts` | Antarmuka `MailProvider` (`send({ to, subject, html, text })`) |
| `src/lib/mail/nodemailer-provider.ts` | Transport Nodemailer: Gmail SMTP (`smtp.gmail.com`, port 465, `secure`) di produksi; Mailpit di dev, dipilih lewat env |
| `src/lib/mail/render.ts` | Mengompilasi template Handlebars sekali dan men-cache; helper terbatas `formatDate`, `upper`, `join` |
| `src/lib/mail/templates.ts` | Tipe `TemplateName`, peta subjek, dan tipe data per template |
| `src/lib/mail/enqueue.ts` | **Fasad** `enqueueEmail(template, to, data)`: driver `inline` (kirim langsung + catat) atau `queue` (`INFRA-3`) |
| `src/lib/mail/log.ts` | Menulis `email_logs` (status SENT/FAILED, tanpa isi sensitif) |
| `src/lib/mail/views/layouts/base.hbs` | Kerangka HTML email |
| `src/lib/mail/views/partials/{header,footer,button}.hbs` | Potongan umum |
| `src/lib/mail/views/templates/` | Template ditambah per slice: `reset-password.hbs`, `password-changed.hbs` (`AUTH-4`), `invitation.hbs` (`USR-2`), dst. |
| `prisma/schema.prisma` (tambah) | Model `EmailLog` + migrasi |
| `src/lib/env.ts` (ubah) | `MAIL_DRIVER` (`inline` atau `queue`), `MAIL_FROM`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_APP_PASSWORD` |
| `tests/unit/mail-render.test.ts` | Render template dengan data contoh; periksa HTML ter-escape |

**Langkah**

1. Tulis `MailProvider` dan implementasi Nodemailer; arahkan dev ke Mailpit.
2. Tulis `render.ts` dan satu template contoh (`reset-password`).
3. Tulis `enqueueEmail` dengan driver `inline`: kirim di `try/catch`, selalu catat ke `email_logs`; **kegagalan email tidak boleh menggagalkan permintaan pengguna**.
4. Tambah skrip `scripts/send-test-email.ts` untuk uji manual.

**Selesai bila**

- [ ] Email uji tampil di kotak masuk Mailpit dengan layout benar.
- [ ] Variabel Handlebars ter-escape (uji dengan `<script>` pada nama).
- [ ] Gagal kirim tercatat `FAILED` dan tidak melempar error ke pemanggil.

**Upgrade nanti:** driver `queue` (`INFRA-3`) dengan retry; kuota Gmail diperhatikan lewat `pool` dan batas kirim.

---

### INFRA-3 — Antrean dan worker minimal (BullMQ) (M)

**Tujuan.** Pekerjaan latar (kirim email, job terjadwal) berjalan di proses worker terpisah dengan retry. Dibuat minimum: satu antrean, satu job `send-email`, lalu job lain didaftarkan saat domainnya dibangun. Antrean dipisah menurut sifat pekerjaan: `mail` (konkurensi 5) dan `system` (2); antrean `heavy` untuk pekerjaan CPU berat ditambah di `WRK-1`. Setiap job dibatasi waktu (`JOB_TIMEOUTS`).

**Prasyarat.** `INFRA-1` (Redis).

**Package**

```bash
pnpm add bullmq
pnpm add -D tsx
```

(`ioredis` dipasang di `INFRA-1`.)

**File**

| Path | Isi |
| --- | --- |
| `src/lib/queue/queue-provider.ts` | Antarmuka `QueueProvider` (`enqueue`, `schedule`) |
| `src/lib/queue/bullmq-provider.ts` | Implementasi BullMQ: `attempts` + `backoff` eksponensial bawaan |
| `src/lib/queue/registry.ts` | Daftar nama job → handler (handler sendiri di `src/worker/jobs/`) |
| `src/worker/jobs/send-email.ts` | Memanggil `renderEmail` + `MailProvider` + `email_logs` |
| `src/worker/with-job-timeout.ts` | `withJobTimeout(name, handler)`: batas waktu dari `JOB_TIMEOUTS` (`send-email` 45 detik, SDD Bagian 14.7), `AbortSignal` diteruskan ke handler |
| `src/worker/index.ts` | Entry worker: mendaftarkan semua handler dan **Job Scheduler** (`upsertJobScheduler`) [VERIFIKASI API] |
| `Dockerfile.worker` | Image worker |
| `docker/compose.yml` (ubah) | Layanan `worker` dengan `stop_grace_period: 30s` |
| `package.json` (ubah) | `worker:dev`: `tsx watch src/worker/index.ts` |

**Langkah**

1. Bangun provider dan registry; satu job `send-email`.
2. Ubah `MAIL_DRIVER=queue`: `enqueueEmail` kini hanya memasukkan job; pemanggil tidak berubah.
3. Worker ditutup dengan benar saat SIGTERM (selesaikan job berjalan).
4. Tes integrasi dengan Testcontainers Redis: job diproses, gagal diulang sesuai `attempts`.

**Selesai bila**

- [ ] Email dikirim oleh proses worker, bukan proses web.
- [ ] Job gagal diulang lalu berstatus failed dan tercatat di `email_logs`.
- [ ] Mematikan worker tidak menghentikan aplikasi web; job menunggu di antrean.
- [ ] Job `send-email` yang melewati 45 detik dibatalkan dan dicatat gagal (cikal T-55).
- [ ] `SIGTERM` pada worker saat job berjalan: job selesai atau kembali ke antrean, tidak ada job hilang (T-58).

**Upgrade nanti:** job terjadwal (`booking-expire-pending`, `loan-reminders`, `collect-server-metrics`, dst.) ditambahkan oleh slice masing-masing (SDD Lampiran E).

---

### AUTH-4 — Lupa dan reset password (M)

**Tujuan.** Pengguna yang lupa password memulihkan akses sendiri lewat email.

**Prasyarat.** `AUTH-1`, `INFRA-2`. (`INFRA-1` meningkatkan rate limit tetapi tidak wajib.)

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/auth/auth.ts` (ubah) | `emailAndPassword.sendResetPassword` → `enqueueEmail('reset-password', user, { url })`; `resetPasswordTokenExpiresIn` (1 jam [USULAN]); `revokeSessionsOnPasswordReset: true`; `onPasswordReset` → email `password-changed`; `rateLimit.customRules['/request-password-reset']` |
| `src/lib/mail/views/templates/reset-password.hbs`, `password-changed.hbs` | Template EM-02 dan EM-03 |
| `src/lib/validations/auth-schema.ts` (ubah) | Menambah Zod `forgotPasswordSchema` dan `resetPasswordSchema`: panjang ≥ 12, konfirmasi cocok |
| `src/components/auth/forgot-password-form.tsx` | `authClient.requestPasswordReset({ email, redirectTo: '/reset-password' })`; selalu tampilkan pesan netral |
| `src/components/auth/reset-password-form.tsx` | `authClient.resetPassword({ newPassword, token })`; membaca `token` dari query string |
| `src/app/(auth)/forgot-password/page.tsx` | `/forgot-password` |
| `src/app/(auth)/reset-password/page.tsx` | `/reset-password?token=...` |
| `src/components/auth/login-form.tsx` (ubah) | Tautan "Lupa password?" |

**Alur**

```mermaid
flowchart TD
  A["Pengguna buka /forgot-password"] --> B["Isi email, kirim"]
  B --> C["requestPasswordReset"]
  C --> D["Pesan netral: jika email terdaftar, tautan dikirim"]
  C --> E["sendResetPassword mengantre email"]
  E --> F["Pengguna membuka tautan /reset-password?token=..."]
  F --> G{"Token valid dan belum kedaluwarsa?"}
  G -- "Tidak" --> H["Tampilkan pesan, tawarkan kirim ulang"]
  G -- "Ya" --> I["Isi password baru"]
  I --> J["resetPassword"]
  J --> K["Semua sesi lama dicabut + email password-changed"]
  K --> L["Alihkan ke /login"]
```

**Selesai bila**

- [ ] Email terdaftar dan tidak terdaftar menghasilkan respons yang sama (tidak membuka daftar akun).
- [ ] Token hanya dapat dipakai sekali dan kedaluwarsa sesuai konfigurasi.
- [ ] Setelah reset, sesi lama tidak lagi valid; email `password-changed` terkirim.
- [ ] e2e membaca email dari API Mailpit, mengikuti tautan, lalu login dengan password baru.

---

### AUTH-5 — Profil, ganti password, dan sesi aktif (M)

**Tujuan.** Pengguna mengelola profil dan keamanan akunnya sendiri (F11: profil, ganti password, sesi; 2FA menyusul di `AUTH-6`).

**Prasyarat.** `AUTH-2`. (Foto profil menunggu `STO-1`.)

**Package**

```bash
pnpm dlx shadcn@latest add tabs table badge alert-dialog
```

**File**

| Path | Isi |
| --- | --- |
| `src/app/(dashboard)/pengaturan/layout.tsx` | Kerangka dengan tab Profil, Keamanan, Sesi |
| `src/app/(dashboard)/pengaturan/profil/page.tsx` | `/pengaturan/profil` |
| `src/app/(dashboard)/pengaturan/keamanan/page.tsx` | `/pengaturan/keamanan` |
| `src/app/(dashboard)/pengaturan/sesi/page.tsx` | `/pengaturan/sesi` |
| `src/components/profile/profile-form.tsx` | Nama, telepon, jabatan, NIP/NIK (`authClient.updateUser`); email tampil tetapi tidak dapat diubah |
| `src/components/profile/change-password-form.tsx` | `authClient.changePassword({ currentPassword, newPassword, revokeOtherSessions: true })` |
| `src/components/profile/session-list.tsx` | `authClient.listSessions`, `revokeSession`, `revokeOtherSessions`; sesi saat ini ditandai |
| `src/lib/validations/profile-schema.ts` | Zod: `profileSchema` dan `changePasswordSchema` |
| `src/config/navigation.ts` (ubah) | Menu Pengaturan |

**Selesai bila**

- [ ] Ubah profil tersimpan dan tercatat di audit (`profile.update`).
- [ ] Ganti password memerlukan password lama; sesi lain dicabut.
- [ ] Mencabut sesi lain membuat perangkat lain keluar pada permintaan berikutnya.
- [ ] Email tidak dapat diubah sendiri (fitur `changeEmail` tetap mati).

**Upgrade nanti:** avatar (`STO-1`), preferensi tampilan (`SET-1`).

---

### AUTH-6 — 2FA TOTP dan backup code (L)

**Tujuan.** Pengguna mengaktifkan autentikator (TOTP) dan memakai backup code sebagai faktor tambahan setelah password. 2FA **wajib hanya untuk Creator Web**; Kaprog dan peran lain **opsional** dan mengaktifkannya sendiri di Pengaturan → Keamanan. **Tidak membutuhkan email.**

**Prasyarat.** `AUTH-2`, `AUTH-5` (lokasi pengaturan keamanan).

**Package**

```bash
pnpm add qrcode.react
pnpm dlx shadcn@latest add input-otp checkbox dialog
```

**File**

| Path | Isi |
| --- | --- |
| `src/lib/auth/auth.ts` (ubah) | Plugin `twoFactor({ issuer: 'SIMLAB TKJ' })` |
| `src/lib/auth-client.ts` (ubah) | `twoFactorClient({ onTwoFactorRedirect })` mengalihkan ke `/two-factor` [VERIFIKASI] |
| `src/config/security.ts` | `TWO_FACTOR_REQUIRED_ROLES = ['creator_web']` dan penanda `ENFORCE_2FA` dari env |
| `src/services/access/guards.ts` (ubah) | `assertTwoFactorPolicy(actor)` dan `isTwoFactorRequired(role)`: Creator Web tanpa 2FA → 403 `ERR_TWO_FACTOR_REQUIRED`; peran lain tidak dibatasi |
| `src/lib/api/define-route.ts` (ubah) | Memanggil `assertTwoFactorPolicy` setelah `getActor` (403 `ERR_TWO_FACTOR_REQUIRED`), kecuali spec memakai `allowWithoutTwoFactor` (mis. `GET /api/v1/me`, agar halaman setup 2FA tetap dapat memuat profil) |
| `src/actions/_shared/run-action.ts` (ubah) | Memanggil `assertTwoFactorPolicy` setelah `getActor`, kecuali spec memakai `allowWithoutTwoFactor` (aksi setup 2FA, profil, keluar) |
| `src/lib/validations/auth-schema.ts` (ubah) | Menambah Zod `twoFactorCodeSchema`: kode 6 digit, backup code |
| `src/components/auth/two-factor-verify-form.tsx` | Input OTP 6 digit + tautan "Gunakan backup code" + opsi "Percayai perangkat ini" [USULAN] |
| `src/app/(auth)/two-factor/page.tsx` | `/two-factor` (setelah password benar, sebelum sesi penuh) |
| `src/components/profile/two-factor-setup.tsx` | Langkah: konfirmasi password → tampilkan QR (`QRCodeSVG` dari `totpURI`) → verifikasi kode → tampilkan backup code sekali |
| `src/components/profile/two-factor-manage.tsx` | Aktifkan (opsional bagi non-Creator Web), nonaktifkan (minta password; disembunyikan untuk Creator Web), buat ulang backup code |
| `src/app/(dashboard)/setup-2fa/page.tsx` | Halaman paksa setup bagi Creator Web |
| `src/app/(dashboard)/layout.tsx` (ubah) | Creator Web tanpa 2FA → `/setup-2fa`; hanya rute setup, profil, dan keluar yang diizinkan |
| `src/app/(dashboard)/pengaturan/keamanan/page.tsx` (ubah) | Kartu 2FA (semua peran dapat mengaktifkan; Creator Web tidak dapat menonaktifkan) |
| `prisma/` | Migrasi tabel `two_factors` (CLI) |

**Alur login dengan 2FA**

```mermaid
flowchart TD
  A["/login: email + password"] --> B{"Password benar?"}
  B -- "Tidak" --> A
  B -- "Ya" --> C{"Akun mengaktifkan 2FA?"}
  C -- "Tidak" --> D{"Akun Creator Web?"}
  D -- "Tidak" --> G["/dashboard"]
  D -- "Ya" --> E["/setup-2fa: pindai QR, verifikasi, simpan backup code"]
  E --> G
  C -- "Ya" --> F["/two-factor: kode TOTP atau backup code"]
  F --> H{"Kode benar?"}
  H -- "Ya" --> G
  H -- "Tidak" --> F
```

**Selesai bila**

- [ ] Aktivasi: QR terbaca aplikasi authenticator, kode diverifikasi, backup code tampil sekali.
- [ ] Login akun ber-2FA meminta kode; backup code hanya berlaku sekali.
- [ ] Percobaan kode salah berulang dibatasi (lockout bawaan plugin + rate limit `/two-factor/verify-totp`).
- [ ] Creator Web tanpa 2FA tidak dapat memakai action atau query apa pun kecuali setup 2FA, profil, dan keluar (T-24); Kaprog dan peran lain tanpa 2FA tetap dapat memakai panel (T-30).
- [ ] Kaprog mengaktifkan 2FA di Pengaturan → Keamanan; login berikutnya menuntut TOTP atau backup code (T-30, AC-F10-08).
- [ ] Menonaktifkan 2FA meminta password; Creator Web tidak dapat menonaktifkan 2FA-nya.

**Catatan.** Penegakan wajib di produksi mengikuti `ENFORCE_2FA` (aktif di `HRD-1`, setelah `AUTH-8` ada); di dev boleh `false` agar pengembangan tidak terhambat. Reset 2FA user lain oleh Creator Web dibuat di `USR-1`; reset 2FA Creator Web sendiri hanya lewat prosedur darurat `AUTH-8`.

---

### AUTH-7 — OTP lewat email (opsional, M)

**Tujuan.** Menyediakan kode sekali pakai yang dikirim ke email sebagai faktor kedua tambahan atau alternatif TOTP. Ini jawaban untuk skenario "OTP saat login butuh mail service dulu".

**Prasyarat.** `AUTH-6` dan `INFRA-2` (driver inline cukup; `INFRA-3` meningkatkan keandalan).

**Perubahan lingkup.** PRD mendefinisikan 2FA sebagai TOTP + backup code + password. Bila OTP email diadopsi, **perbarui PRD (F10) dan SDD Bagian 10** serta tambah template email baru ke katalog (mis. EM-16 `otp` [USULAN]; EM-13 s.d. EM-15 sudah dipakai).

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `src/lib/auth/auth.ts` (ubah) | `twoFactor({ otpOptions: { sendOTP } })` → `enqueueEmail('otp', user, { otp })` [VERIFIKASI nama opsi] |
| `src/lib/mail/views/templates/otp.hbs` | Template kode (masa berlaku singkat) |
| `src/lib/mail/templates.ts` (ubah) | Menambah `otp` |
| `src/components/auth/two-factor-verify-form.tsx` (ubah) | Tab "Kode email": `authClient.twoFactor.sendOtp()` lalu `verifyOtp({ code })` |
| `src/lib/auth/auth.ts` (ubah) | `rateLimit.customRules['/two-factor/send-otp']` (mis. 3 per 5 menit [USULAN]) |

**Selesai bila**

- [ ] Kode tiba di Mailpit, berlaku singkat, dan tidak dapat dipakai dua kali.
- [ ] Kirim ulang dibatasi; permintaan berulang tidak membanjiri email pengguna.

---

### AUTH-8 — Prosedur darurat reset 2FA Creator Web (S)

**Tujuan.** Creator Web yang kehilangan perangkat authenticator **dan** semua backup code tidak terkunci dari sistem. Kaprog tidak memiliki akses Manajemen User, sehingga tidak ada orang lain yang dapat mereset 2FA-nya; **prosedur ini hanya untuk Creator Web** (pemegang akses server), tanpa menu di UI, dan peran lain tidak memiliki akses (keputusan 25 Okt 2026; SDD Bagian 10.9, PRD FR-F10-09, BR-42, dan AC-F10-09).

**Prasyarat.** `AUTH-6`, `AUTH-3` (audit). `INFRA-2` hanya untuk email pemberitahuan (bila belum ada, email dilewati dan tercatat di log).

**Package.** Tidak ada (`tsx` sudah terpasang sebagai dev dependency sejak `FND-5`).

**File**

| Path | Isi |
| --- | --- |
| `scripts/break-glass/reset-creator-2fa.ts` | Skrip server-only di luar `src/` (tidak diimpor aplikasi, tidak masuk bundle): menerima `--email`, memastikan akun itu `is_system_owner`, meminta pengetikan ulang email, lalu dalam satu transaksi menghapus baris `two_factors`, mengosongkan `two_factor_enabled`, mencabut semua sesi, dan menulis `audit_logs` `breakglass.2fa_reset` (`actor_id` NULL, `metadata.source = "cli"`, pengguna OS dan host); mengantre email `breakglass-notice` (EM-15) |
| `src/lib/mail/views/templates/breakglass-notice.hbs` | Template pemberitahuan reset 2FA darurat (`name`, `performedAt`, `host`) |
| `src/lib/mail/templates.ts` (ubah) | Menambah `breakglass-notice` |
| `package.json` (ubah) | Skrip `break-glass:2fa` yang memanggil `tsx scripts/break-glass/reset-creator-2fa.ts` [USULAN] |
| `docs/runbook/break-glass.md` | Langkah, siapa yang berwenang, dan tindak lanjut (isi lengkap dibuat di `HRD-3`) |
| `tests/integration/break-glass.test.ts` | Tes T-31 |

**Langkah**

1. Tulis skrip dengan pemeriksaan ketat: tolak email yang bukan akun Creator Web, tolak jalan tanpa konfirmasi, dan jangan pernah menerima argumen yang menyentuh password.
2. Jalankan seluruh efek dalam satu transaksi Prisma sebagai pengecualian terdokumentasi atas aturan "Prisma hanya membaca tabel auth" (SDD Bagian 10.9; pola sama dengan pemulihan user).
3. Tambahkan template email dan uji lewat Mailpit.
4. Catat prosedur ini di runbook: hanya Creator Web yang menjalankannya; akses SSH/Docker server tidak dibagikan ke pihak lain [USULAN] (skrip berada di luar RBAC aplikasi, jadi pembatasannya adalah kepemilikan akses server, ditambah audit dan email EM-15 sebagai deteksi).

**Selesai bila**

- [ ] Skrip menolak email yang bukan akun Creator Web dan tidak mengubah apa pun (T-31).
- [ ] Setelah skrip berjalan: data 2FA hilang, sesi dicabut, `audit_logs` memuat `breakglass.2fa_reset`, email EM-15 tiba di Mailpit.
- [ ] Login Creator Web berikutnya dipaksa ke `/setup-2fa` sebelum panel dapat dipakai.
- [ ] Tidak ada rute HTTP, Server Action, atau menu UI yang memicu reset ini, termasuk untuk Kaprog (dibuktikan lewat pencarian di kode dan tes).

**Upgrade nanti.** Penanganan Creator Web yang juga kehilangan akses email [OPEN].

---

## 7. Fase 2 — Ruangan, lab scope, user, riwayat aktivitas, pengaturan

Tujuan fase: sistem tahu **lab apa saja** yang ada dan **siapa boleh mengelola lab mana**; **hanya Creator Web** yang dapat mengelola user (Kaprog tidak memiliki menu Pengguna); user tidak pernah dihapus fisik dan dapat dipulihkan; semua aktivitas dapat dilihat.

```mermaid
flowchart TD
  L1["LAB-1 CRUD ruangan"] --> L2["LAB-2 Lab scope dan assignment lab"]
  L2 --> U1["USR-1 Daftar, detail, role, ban, soft delete, assignment lab"]
  U1 --> U2["USR-2 Undang dan pulihkan user: magic link + onboarding"]
  U1 --> A1["ADT-1 Riwayat aktivitas"]
  L2 --> S1["SET-1 Pengaturan sistem dan preferensi"]
  L2 --> C1["CCH-1 Cache Redis, versi tag, invalidateTags"]
  I1["INFRA-1 Redis"] --> C1
  C1 --> C2["CCH-2 Cache klien: staleTime, IndexedDB, sinkronisasi"]
  I2["INFRA-2 Mail"] --> U2
  I3["INFRA-3 Antrean"] -.-> U2
  T6["AUTH-6 2FA"] -.-> U2
```

### LAB-1 — CRUD ruangan (M)

**Tujuan.** Fitur F07: tambah, ubah, arsipkan, dan hapus ruangan, **hanya untuk Creator Web** (keputusan 25 Okt 2026; Kaprog tidak memiliki akses); lima lab awal tersedia lewat seed.

**Prasyarat.** `AUTH-3` (guard dan audit).

**Package**

```bash
pnpm add @tanstack/react-table nuqs
pnpm dlx shadcn@latest add table dialog alert-dialog select textarea badge dropdown-menu pagination
```

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `labs` | Model `Lab` (kolom sesuai ERD: `code`, `name`, `description`, `location`, `capacity`, `status` `ACTIVE`/`ARCHIVED`, `archivedAt`, ...) |
| `prisma/seed.ts` (ubah) | Lima lab awal: `TKJ1`, `TKJ2`, `TKJ3`, `TIK`, `SRV` |
| `src/config/permissions.ts` (ubah) | Pernyataan `lab: ['read','create','update','archive','delete']`: `create`/`update`/`archive`/`delete` hanya untuk `creator_web`, `read` untuk semua peran (Lampiran B SDD) |
| `src/lib/validations/lab-schema.ts` | Zod: kode (unik, huruf besar), nama, lokasi, kapasitas > 0 |
| `src/services/labs/{lab-repository,lab-service,lab-queries}.ts` | Repository, perintah (`create`, `update`, `archive`, `remove`, semuanya dengan `audit.record(tx, ...)`), dan pembacaan (`list`, `get`, `checkArchive`) |
| `src/actions/lab-actions.ts` | `'use server'`: `createLab`, `updateLab`, `archiveLab`, `deleteLab` lewat `runAction` |
| `src/app/api/v1/labs/route.ts`, `src/app/api/v1/labs/[lab_id]/route.ts`, `src/app/api/v1/labs/[lab_id]/archive-check/route.ts` | `GET /api/v1/labs` (`labsList`), `GET /api/v1/labs/{lab_id}` (`labsGet`), `GET /api/v1/labs/{lab_id}/archive-check` (`labsCheckArchive`) lewat `defineRoute`; kelas cache `REF` (`archive-check`: `NONE`), timeout `Q_FAST` |
| `src/actions/ping-actions.ts`, `src/app/api/v1/ping/route.ts` | **Dihapus**: Server Action dan rute REST nyata pertama sudah ada |
| `src/services/labs/lab-dependency-checks.ts` | Registri pemeriksa dependensi sebelum arsip/hapus; awalnya kosong, **setiap domain berikutnya mendaftarkan pemeriksanya** (aset, peminjaman, jadwal, dokumen, laporan) |
| `src/components/labs/{lab-table,lab-form-dialog,lab-archive-dialog}.tsx` | UI |
| `src/hooks/queries/use-labs.ts` | Pembungkus TanStack Query |
| `src/services/labs/index.ts` | Pintu masuk domain (public API) |
| `src/components/common/{data-table,confirm-dialog,status-badge}.tsx` | Komponen bersama pertama (tabel dengan sort, filter URL lewat `nuqs`, paginasi halaman `page`/`per_page`) |
| `src/app/(dashboard)/ruangan/page.tsx` | `/ruangan` |
| `src/app/(dashboard)/ruangan/[labId]/page.tsx` | `/ruangan/<id>` detail |
| `src/config/cache-tags.ts` (ubah) | Tag `lab-list` dan `lab:{id}` (`tags.labList()`, `tags.lab(id)`) |
| `src/config/navigation.ts` (ubah) | Menu Ruangan (hanya tampil bagi Creator Web) |
| `tests/integration/lab-permissions.test.ts` | Tes T-37: Kaprog, Kepala Lab, dan Staf ditolak pada aksi ruangan dan `/ruangan` |

**API**

| Operasi | Tipe | Perm | Audit | Cache tag |
| --- | --- | --- | --- | --- |
| `GET /api/v1/labs` | query | `lab:read` | — | dependensi `lab-list` (kelas `REF`) |
| `GET /api/v1/labs/{lab_id}` | query | `lab:read` | — | dependensi `lab:{id}` (kelas `REF`) |
| `createLab` | action | `lab:create` | `lab.create` | `lab-list` |
| `updateLab` | action | `lab:update` | `lab.update` | `lab-list`, `lab:{id}` |
| `GET /api/v1/labs/{lab_id}/archive-check` | query | `lab:archive` | — | tanpa cache (`NONE`) |
| `archiveLab` | action | `lab:archive` (+ ketik kode untuk konfirmasi) | `lab.archive` | `lab-list`, `lab:{id}` |
| `deleteLab` | action | `lab:delete` (hanya bila tidak ada dependensi) | `lab.delete` | `lab-list` |

**Langkah penting**

1. Pembacaan awal halaman di `lab-queries.ts` memakai `'use cache'` + `cacheTag(tags.labList())` + `cacheLife('simlab-ref')`; `GET /api/v1/labs` memakai kelas `REF`. Server Action menginvalidasi lewat opsi `invalidates` pada `runAction` (`invalidateTags`, `updateTag`) **setelah transaksi commit dan sebelum aksi mengembalikan hasil**; klien menerima daftar tag di `invalidated_tags` pada hasil aksi [VERIFIKASI API `updateTag`/`revalidateTag`]. Di slice ini ETag masih dari hash isi; versi tag menyusul di `CCH-1`.
2. Hapus lab hanya bila `checkArchive` melaporkan nol dependensi; jika tidak, tawarkan arsip.
3. Setiap perintah di service memanggil `audit.record(tx, ...)` dalam transaksi yang sama; `runAction` tidak menulis audit.

**Selesai bila**

- [ ] Lima lab tampil setelah `pnpm db:seed`; kode ganda ditolak.
- [ ] Arsip meminta ketik kode lab; lab arsip tidak muncul di pilihan lab domain lain.
- [ ] Kaprog, Kepala Lab, dan Staf tidak melihat menu Ruangan; membuka `/ruangan` atau memanggil `createLab`/`updateLab`/`archiveLab`/`deleteLab` ditolak (T-37); Kaprog tetap melihat semua lab di pilihan fitur lain (`lab:read`).
- [ ] Daftar lab ter-cache dan diperbarui setelah Server Action berhasil.

**Upgrade nanti:** penanggung jawab lab dan pemulihan lab arsip (Could); pemeriksa dependensi ditambah oleh `INV-1`, `SCH-1`, `BKG-1`, `LON-1`, `DOC-1`, `RPT-2`.

---

### LAB-2 — Lab scope dan assignment lab (M)

**Tujuan.** Membatasi data berdasarkan lab: Kaprog dan Creator Web melihat semua, Kepala Lab TIK dan Staf hanya lab yang ditugaskan. Ini **satu-satunya** otorisasi kustom yang bersifat data (K-01 di `04_AUDIT.md`).

**Prasyarat.** `LAB-1`, `AUTH-2`.

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `user_lab_assignments` | Model `UserLabAssignment`; migrasi SQL: indeks unik parsial `(user_id, lab_id)` saat `revoked_at IS NULL` |
| `src/lib/access/with-lab-scope.ts` | `withLabScope(scope, field)` (SDD Bagian 5.3) |
| `src/services/access/lab-scope-cache.ts` | `resolveLabScope(userId, role)`: peran global → `ALL`; peran lab-scoped → penugasan aktif; cache Redis `scope:user:{id}` bila `INFRA-1` sudah ada |
| `src/services/access/get-actor.ts` (ubah) | `ActorContext.scope` terisi dari `resolveLabScope` |
| `src/lib/redis.ts` (ubah) | Pembuat kunci `scope:user:{id}` (TTL 5 menit; dihapus saat assign/cabut) — dipakai bila `INFRA-1` sudah ada, jika belum, tanpa cache |
| `src/services/access/guards.ts` (ubah) | `assertLabInScope(actor, labId)`: objek ada tetapi di luar scope → `ERR_NOT_FOUND` |
| `src/lib/api/define-route.ts` (ubah) | Opsi `labScope`: `assertLabInScope` dan `LabScope` diteruskan ke handler; lab di luar scope = `404`; fingerprint scope pengguna ikut membentuk ETag (T-43, diaktifkan penuh di `CCH-1`) |
| `src/actions/_shared/run-action.ts` (ubah) | Opsi `labId: (input) => string` memanggil `assertLabInScope` sebelum handler |
| `scripts/create-user.ts` | CLI dev: membuat user dengan role dan lab tertentu lewat `auth.api.createUser` (jalur sementara sebelum `USR-2`) |
| `prisma/seed.dev.ts` | Akun uji dev: Kaprog, Kepala Lab TIK (TIK + TKJ2), Staf 1 (TKJ1), Staf 2 (TKJ3); password dari env dev, **tidak** dikomit |
| `tests/integration/lab-scope.test.ts` | Tes lintas lab (T-01, T-02) |
| `tests/unit/repository-scope.test.ts` | Memastikan fungsi repository untuk tabel ber-`lab_id` menerima parameter `scope` (aturan SDD Bagian 5.4) |

**Selesai bila**

- [ ] Staf 1 hanya melihat data TKJ1; mengakses objek lab lain lewat ID langsung → `ERR_NOT_FOUND`.
- [ ] Kaprog dan Creator Web melihat semua lab.
- [ ] Staf/Kepala Lab tanpa assignment tidak melihat data lab apa pun (`labIds` kosong = hasil kosong, bukan semua lab) dan melihat pesan "Belum ada lab yang ditugaskan, hubungi Creator Web".
- [ ] Mencabut penugasan langsung menghilangkan akses (cache scope ikut dibersihkan).
- [ ] Tes lintas lab hijau di CI.

---

### CCH-1 — Cache Redis, versi tag, dan `invalidateTags` penuh (L)

**Tujuan.** Menaikkan ETag dari "hash isi" menjadi **ETag versi tag** (jawaban `304` tanpa menjalankan query database) dan menambah cache respons di Redis; semua invalidasi lewat satu fungsi `invalidateTags` (SDD Bagian 14.1, ADR-26; `06_CACHING_PERFORMANCE.md`). Frontend dan backend memakai kamus tag yang sama sehingga data UI mengikuti perubahan di server.

**Prasyarat.** `API-1`, `INFRA-1` (Redis inti), `LAB-2` (fingerprint lab scope).

**Package.** Tidak ada paket baru (`ioredis` dipasang di `INFRA-1`).

**File**

| Path | Isi |
| --- | --- |
| `docker/compose.yml`, `docker/compose.prod.yml` (ubah) | Layanan `redis-cache`: `maxmemory 128mb`, `allkeys-lru`, tanpa persistensi (`save ""`, `appendonly no`), `requirepass`; Redis inti tetap `noeviction` + AOF `everysec` |
| `src/lib/redis.ts` (ubah) | Dua klien: `redis` (inti) dan `redisCache`; timeout perintah 300 ms (cache) dan 1 detik (inti); pembuat kunci `cv:{tag}`, `cache:epoch`, `tagclock`, `rc:{BUILD_ID}:{routeId}:{sha1}` |
| `src/lib/cache/versions.ts` | Membaca versi semua tag dependensi dengan satu `MGET` ke Redis inti **sebelum** query database; `bumpTags` |
| `src/lib/cache/redis-cache.ts` | Get/set `rc:*` dengan TTL dari kelas cache, batas badan `CACHE_MAX_BODY_KB`, *single-flight* per kunci |
| `src/lib/cache/invalidate.ts` (ubah) | `invalidateTags(list, ctx)` lengkap: `INCR cv:{tag}` + `HSET tagclock` + `PUBLISH cache:inv`; `updateTag` di Server Action, `revalidateTag(tag, { expire: 0 })` di Route Handler, hanya-Redis dari worker; dipanggil setelah commit |
| `src/lib/cache/next-cache-handler.mjs` | `cacheHandlers` Next.js berbasis Redis dengan `tagclock` untuk `'use cache'` [VERIFIKASI API `cacheHandlers` pada versi terpasang] |
| `src/lib/api/etag.ts` (ubah) | ETag dari `routeId`, query kanonik, fingerprint scope (+ pengguna bila kelas pribadi), vektor versi tag, `epochBucket`, `BUILD_ID`, `cache:epoch` |
| `src/lib/api/define-route.ts` (ubah) | Urutan: guard → Zod → baca versi tag → bandingkan ETag (`304`) → cache Redis → handler; header `X-Cache: HIT \| MISS \| BYPASS`; *circuit breaker* ke `BYPASS` (ETag kembali ke hash isi) saat Redis cache bermasalah; pemulihan menaikkan `cache:epoch` |
| `src/services/access/lab-scope-cache.ts` | `scope:{userId}` di Redis inti; dibatalkan saat assignment lab berubah |
| `src/config/cache.ts` (ubah) | Profil `cacheLife`: `simlab-ref`, `simlab-list`, `simlab-agg` |
| `src/lib/api/query-registry.ts` | Registri `tag → query key` (dipakai klien di `CCH-2`) |
| `src/lib/env.ts` (ubah) | `CACHE_REDIS_URL`, `CACHE_ENABLED`, `CACHE_MAX_BODY_KB`, `CACHE_REDIS_TIMEOUT_MS`, `BUILD_ID` |
| `tests/integration/tag-matrix.test.ts` | T-42: setiap `invalidates` aksi mencakup dependensi semua `GET` yang datanya berubah; dimulai dengan `lab-list` dan `lab:{id}`, **bertambah di setiap slice domain** |
| `tests/integration/cache-etag.test.ts`, `tests/integration/cache-resilience.test.ts` | T-41, T-43, T-44, T-45, T-46, T-47 |

**Langkah**

1. Tambah `redis-cache`, klien kedua, dan *circuit breaker*; sampai di sini cache boleh dimatikan lewat `CACHE_ENABLED=false` tanpa mengubah perilaku.
2. Versi tag dan ETag baru; tes T-41 dan T-44.
3. Cache Redis dan *single-flight*; tes T-47.
4. `invalidateTags` lengkap; matriks tag T-42 mulai dari `lab-list`.
5. Tes ketahanan: `redis-cache` dimatikan (T-45) dan `FLUSHALL` (T-46).

**Selesai bila**

- [ ] Ubah data lalu `GET` dengan ETag lama → `200` data baru dengan ETag berbeda, tidak pernah `304` (T-41).
- [ ] Pengguna TKJ1 dan TKJ3 dengan URL sama: ETag berbeda; ETag satu pengguna tidak menghasilkan `304` untuk pengguna lain; lab di luar scope = `404` (T-43).
- [ ] `If-None-Match` benar tanpa sesi → `401`, bukan `304` (T-44).
- [ ] 100 permintaan serentak setelah invalidasi → satu query database (T-47).
- [ ] `redis-cache` mati → `GET` tetap `200` dengan `X-Cache: BYPASS`; setelah pulih `cache:epoch` naik (T-45); `FLUSHALL` pada `redis-cache` hanya menyebabkan *cache miss*, Redis inti tidak terpengaruh (T-46).
- [ ] Matriks tag (T-42) gagal bila ada aksi yang tidak mencantumkan tag dependensi sebuah `GET`.

**Upgrade nanti:** `cacheHandlers` Redis untuk `'use cache'` bila cache memori bawaan tidak memadai.

### CCH-2 — Cache klien: `staleTime`, IndexedDB, dan sinkronisasi (M)

**Tujuan.** Sisi browser dari alur lima langkah (SDD Bagian 14.1): data berat yang jarang berubah disimpan di browser; permintaan berikutnya mengirim `If-None-Match`; server membalas `304` tanpa data dan klien memakai salinan lokal, atau `200` dengan data baru yang disimpan ulang. Mutasi menyegarkan data lewat `invalidated_tags`, dan tab lain ikut tersinkron.

**Prasyarat.** `CCH-1`, `AUTH-1` (logout), `LAB-1` (hook pertama).

**Package**

```bash
pnpm add idb-keyval
```

**File**

| Path | Isi |
| --- | --- |
| `src/config/cache.ts` (ubah) | `staleTime` per kelas; allowlist IndexedDB: hanya `REF` dan `LISTP`, maksimal 512 KB per entri, total 4 MB atau 200 entri (LRU), umur 24 jam |
| `src/lib/cache/idb-store.ts` | Penyimpanan `{ key, etag, data, savedAt, userId, buildId }` lewat `idb-keyval`; LRU dan pembersihan |
| `src/lib/api/client.ts` (ubah) | Baca IndexedDB → kirim `If-None-Match` → pada `304` pakai data lokal, pada `200` simpan data baru; timeout kelas |
| `src/lib/api/query-registry.ts` (ubah) | `queryKeysForTag(tag)` untuk mengubah daftar tag menjadi query key |
| `src/hooks/queries/invalidate-from-action.ts` | Setelah `ActionResult.invalidated_tags`: `invalidateQueries` per query key dari registri |
| `src/lib/cache/broadcast.ts` | `BroadcastChannel`: tab lain ikut `invalidateQueries`; hapus IndexedDB saat logout |
| `src/lib/cache/purge.ts` | Pembersihan saat logout, ganti pengguna, perubahan `me`, dan perubahan `BUILD_ID` |
| `src/lib/auth/hooks.ts` atau `src/proxy.ts` (ubah) | Header `Clear-Site-Data` pada logout [VERIFIKASI dukungan browser] |
| `src/hooks/queries/use-labs.ts` (ubah) | Memakai kelas `REF` (IndexedDB) |
| `tests/e2e/cache-client.spec.ts` | T-48 dan pemeriksaan allowlist |

**Selesai bila**

- [ ] Daftar lab dibuka dua kali: permintaan kedua mengirim `If-None-Match` dan memakai data lokal saat `304` (diperiksa di tes E2E lewat respons `304`).
- [ ] Setelah `updateLab`, hasil aksi memuat `invalidated_tags`; daftar lab di tab lain ikut diperbarui.
- [ ] Logout lalu login pengguna lain di browser yang sama: IndexedDB kosong dan data pengguna pertama tidak terbaca (T-48).
- [ ] Data kelas `SENS`, `AUDIT`, `ME`, dan `LIVE` tidak pernah ditulis ke IndexedDB (tes allowlist).
- [ ] Perubahan `BUILD_ID` mengosongkan cache klien.

**Upgrade nanti:** SSE (`RT-1`) bila refetch saat fokus dan `BroadcastChannel` belum cukup.

### USR-1 — Manajemen User (khusus Creator Web): daftar, detail, role, nonaktifkan, soft delete, assignment lab (L)

**Tujuan.** Fitur F09 tanpa undangan dulu: melihat, mengubah, menonaktifkan, **menghapus (soft delete)**, dan menugaskan lab untuk user yang sudah ada. **Seluruh slice ini hanya untuk Creator Web**; Kaprog dan peran lain tidak mendapat menu maupun izin (BR-03, BR-41). Aksi akun memakai `authClient.admin.*`; hanya orkestrasi domain yang melalui Server Action (mutasi) dan query tRPC (baca).

**Prasyarat.** `LAB-2`, `AUTH-3`.

**Package.** Tidak ada (komponen UI: `pnpm dlx shadcn@latest add tabs checkbox command popover`).

**File**

| Path | Isi |
| --- | --- |
| `src/config/permissions.ts` (ubah) | `lab_assignment: ['manage']`, `user_security: ['reset-2fa']`, `user` ditambah aksi `restore` (dipakai `USR-2`); `user`, `session`, `lab_assignment`, `user_security` **hanya** pada role `creator_web` (SDD Lampiran B) |
| `src/lib/auth/auth.ts` (ubah) | `user.additionalFields`: `deletedAt` dan `restoredAt` (`input: false`); `bannedUserMessage` generik; ulangi `pnpm dlx auth@latest generate` lalu `pnpm db:migrate --name user_soft_delete` (indeks `idx_users_deleted`, ERD) |
| `src/lib/validations/user-schema.ts` | Zod: `userFilterSchema` (`status`: `AKTIF`, `MENUNGGU_AKTIVASI`, `TAUTAN_KEDALUWARSA`, `NONAKTIF`, `DIHAPUS`, `SEMUA`; default tanpa `DIHAPUS`), `assignLabsSchema`, `deleteUserSchema` (`id`, `confirmEmail`) |
| `src/services/users/{user-repository,user-service,user-queries}.ts`, `index.ts` | Pembacaan user (tabel auth, hanya baca; default tanpa yang dihapus), `assignLabs`, `reset2fa`, `deleteUser` (soft delete; audit dalam transaksi) |
| `src/actions/user-actions.ts` | `'use server'`: `assignLabs`, `reset2fa`, `deleteUser` (spec `permission: ['lab_assignment','manage']`, `['user_security','reset-2fa']`, `['user','delete']`) |
| `src/app/api/v1/users/route.ts`, `src/app/api/v1/users/[userId]/route.ts` | `GET /api/v1/users` (parameter `status`; `usersList`), `GET /api/v1/users/{userId}` (`usersGet`); kelas cache `SENS` (ETag ada, tidak disimpan di browser) |
| `src/hooks/queries/use-users.ts` | Pembungkus TanStack Query untuk `users.*` |
| `src/components/users/user-table.tsx` | Tabel + filter role/status/lab; tab **Aktif** dan **Dihapus** |
| `src/components/users/user-detail-tabs.tsx` | Tab: Ringkasan, Lab, Sesi, Aktivitas |
| `src/components/users/assign-labs-dialog.tsx` | Pilih lab (semua lab aktif) |
| `src/components/users/role-select.tsx` | Ubah role (`authClient.admin.setRole`) |
| `src/components/users/user-actions-menu.tsx` | Nonaktifkan/aktifkan (`admin.banUser`/`unbanUser`), hapus (Server Action `deleteUser`), cabut sesi (`admin.revokeUserSessions`), reset 2FA. **Tidak ada** pemanggilan `admin.removeUser` |
| `src/components/users/delete-user-dialog.tsx` | Konfirmasi dengan mengetik email; menjelaskan bahwa akun hanya disembunyikan dan dapat dipulihkan |
| `src/app/(dashboard)/pengguna/page.tsx` | `/pengguna` (`requirePage({ permission: user:list })`: Kaprog dan lainnya mendapat 404) |
| `src/app/(dashboard)/pengguna/[userId]/page.tsx` | `/pengguna/<id>` |
| `src/config/navigation.ts`, `src/config/cache-tags.ts` (ubah) | Menu Pengguna (permission `user:list`, tampil hanya untuk Creator Web); tag `users` dan `user:{id}` |

**API**

| Aksi | Jalur | Perm | Catatan |
| --- | --- | --- | --- |
| Daftar dan detail user | `GET /api/v1/users`, `GET /api/v1/users/{userId}` (REST; membaca tabel auth) | `user:list`, `user:get` | Default tidak memuat user dihapus; `status: 'DELETED'` untuk tab Dihapus |
| Tugaskan lab | `assignLabs` (Server Action, `user-actions.ts`) | `lab_assignment:manage` | Invalidasi `scope:user:{id}`; audit `user.lab_assign` |
| Reset 2FA | `reset2fa` (Server Action, `user-actions.ts`) | `user_security:reset-2fa` | Pengecualian kustom K-03; audit dan cabut sesi |
| Hapus (soft delete) | `deleteUser` (Server Action) | `user:delete` | Isi `deleted_at`, `banned`, `ban_reason = 'DELETED'`, cabut sesi, audit `user.delete` (`soft = true`); tolak bila target Creator Web atau diri sendiri |
| Ubah role, nonaktifkan, sesi user lain | `authClient.admin.*` (Better Auth) | `user:set-role`, `user:ban`, `session:*` | Hanya Creator Web (hook `ERR_ADMIN_ENDPOINT_FORBIDDEN`, `AUTH-3`); audit dari `hooks.after`; `unbanUser` atas user dihapus ditolak (pakai `restoreUser`, `USR-2`) |

**Selesai bila**

- [ ] Kaprog tidak melihat menu Pengguna; membuka `/pengguna` atau memanggil Server Action dan `/api/auth/admin/*` langsung ditolak dan tercatat (T-27, AC-F09-05, AC-F09-08).
- [ ] Hanya Creator Web yang dapat memakai "Ubah role", "Reset 2FA", dan "Hapus"; tombol untuk akun Creator Web tidak muncul dan panggilan langsung ditolak (T-03, T-21).
- [ ] Hapus user mengisi `deleted_at` dan `banned`, mencabut sesi, memindahkan user ke tab Dihapus; log dan riwayat tetap menampilkan user itu; login user dihapus ditolak dengan pesan generik (T-28, AC-F09-06).
- [ ] `DELETE FROM users` dan `admin.removeUser` ditolak untuk semua pemanggil (AC-F09-12).
- [ ] Nonaktifkan mencabut sesi target; aktifkan kembali memulihkan akses (hanya untuk user yang tidak dihapus).

---

### USR-2 — Undang dan pulihkan user: magic link dan onboarding (L)

**Tujuan.** Melengkapi F09 (hanya Creator Web): menambah user dengan mengirim magic link ke email, **dan memulihkan user yang sudah dihapus** lewat magic link pemulihan. Penerima mengatur password dan melengkapi profil.

**Prasyarat.** `USR-1`, `INFRA-2`. Ditunda boleh: `INFRA-3` (email dikirim langsung), `AUTH-6` (tanpa langkah 2FA di onboarding; 2FA opsional bagi user undangan).

**Package.** Tidak ada baru (`rate-limiter-flexible` dari `INFRA-1`; bila `INFRA-1` belum ada, tunda batas kirim ulang).

**File**

| Path | Isi |
| --- | --- |
| `src/lib/auth/auth.ts` (ubah) | Plugin `magicLink({ expiresIn: 48 jam, storeToken: 'hashed', disableSignUp: true, sendMagicLink })` → `enqueueEmail('invitation' atau 'account-recovery', ...)` (template dipilih dari status akun) |
| `src/lib/auth-client.ts` (ubah) | `magicLinkClient()` |
| `src/lib/auth/hooks.ts` (ubah) | Menolak `/sign-in/magic-link` dari HTTP; hanya panggilan server yang diizinkan |
| `src/lib/mail/views/templates/invitation.hbs` | Template EM-01 |
| `src/lib/mail/views/templates/account-recovery.hbs` | Template EM-13 (`name`, `url`, `expiresAt`, `supportContact`) |
| `src/lib/validations/user-schema.ts` (ubah) | Menambah Zod `inviteUserSchema`: nama, email (huruf kecil), role, `labIds`; `restoreUserSchema` (`id`) |
| `src/services/users/user-service.ts` (ubah) | `invite()`, `resendInvite()`, `restore()` (transaksi pemulihan, SDD Bagian 10.6 langkah 6) |
| `src/actions/user-actions.ts` (ubah) | `inviteUser`, `resendInvite`, `restoreUser` (spec `permission: ['user','create']` / `['user','restore']`, `rateLimit` `invite-resend`, `idempotencyKey`) |
| `src/components/users/invite-user-dialog.tsx` | Form undangan; email milik akun dihapus → pesan "Pulihkan dari tab Dihapus" (`ERR_EMAIL_TAKEN` dengan `errors[0].context.is_deleted = true`) |
| `src/components/users/restore-user-dialog.tsx` | Konfirmasi pemulihan di tab Dihapus; menjelaskan efeknya (menunggu aktivasi, password lama tidak berlaku, lab perlu ditugaskan ulang) |
| `src/components/users/invitation-status-badge.tsx` | Status akun turunan: Menunggu aktivasi, Tautan kedaluwarsa, Aktif, Nonaktif, Dihapus |
| `src/services/profile/profile-service.ts` | `setInitialPassword()` → `auth.api.setPassword` (server-only) |
| `src/actions/profile-actions.ts` | `'use server'`: `setInitialPassword` (spec `allowWithoutTwoFactor: true`; aksi onboarding) |
| `src/components/profile/onboarding-wizard.tsx` | Langkah: password → profil → tawaran 2FA opsional (bila `AUTH-6` ada) |
| `src/app/(auth)/onboarding/page.tsx` | `/onboarding` |
| `src/lib/security/rate-limit.ts` (ubah) | Kebijakan `invite-resend`: 5 per hari per email |

**Alur undangan**

```mermaid
flowchart TD
  A["Creator Web: Undang user (nama, email, role, lab)"] --> B["inviteUser (Server Action): validasi Zod + izin user:create"]
  B --> C{"Email sudah terdaftar?"}
  C -- "Ya, akun dihapus" --> X["Ditolak: ERR_EMAIL_TAKEN (is_deleted), arahkan ke tab Dihapus"]
  C -- "Ya, akun lain" --> Y["Ditolak: CONFLICT"]
  C -- "Tidak" --> D["auth.api.createUser tanpa password"]
  D --> E["Simpan user_lab_assignments (transaksi)"]
  E --> F["auth.api.signInMagicLink (dipicu server)"]
  F --> G["sendMagicLink mengantre email invitation"]
  G --> H["Penerima membuka tautan"]
  H --> I["/api/auth/magic-link/verify: token valid, email terverifikasi, sesi dibuat"]
  I --> J["/onboarding: atur password, lengkapi profil"]
  J --> K["Tawaran aktivasi 2FA (opsional; wajib hanya Creator Web)"]
  K --> M["/dashboard"]
  E -- "Gagal setelah createUser" --> R["User tetap Menunggu aktivasi: Creator Web kirim ulang atau hapus (soft delete)"]
```

**Alur pemulihan**

```mermaid
flowchart TD
  A["Creator Web: tab Dihapus, klik Pulihkan"] --> B["restoreUser (Server Action): izin user:restore"]
  B --> C["Transaksi: deleted_at NULL, restored_at, unban, email belum terverifikasi, password lama dikosongkan"]
  C --> D["Cabut sesi lama, assignment lab tidak kembali, audit user.restore"]
  D --> E["auth.api.signInMagicLink dipicu server"]
  E --> F["Email account-recovery (EM-13) diantre, audit user.recovery_link_sent"]
  F --> G["Pengguna membuka tautan"]
  G --> H["/onboarding: atur password baru"]
  H --> I["Akun aktif; role tetap"]
  I --> J["Kaprog langsung melihat semua lab; Staf atau Kepala Lab kosong sampai Creator Web menugaskan ulang lab"]
```

**Catatan [VERIFIKASI]:** `createUser` tanpa password. Bila password wajib, buat akun dengan password acak yang tidak pernah ditampilkan dan ganti langkah onboarding dengan alur reset password bawaan. Pada pemulihan, kosongkan hash password credential agar `setPassword` dapat dipakai; bila tidak kompatibel, kirim tautan reset password sebagai pengganti magic link (SDD Bagian 10.6).

**Selesai bila**

- [ ] Undangan membuat akun, assignment lab, dan email di Mailpit; tautan hanya berlaku sekali dan kedaluwarsa 48 jam.
- [ ] Akun Menunggu aktivasi dapat dikirim ulang (maks 5/hari) atau dihapus (soft delete).
- [ ] Magic link **tidak** dapat dipakai untuk login biasa (T-08).
- [ ] Mengundang email milik akun yang dihapus ditolak `ERR_EMAIL_TAKEN` (`context.is_deleted = true`) dengan petunjuk pemulihan (T-29, AC-F09-11).
- [ ] Pulihkan dari tab Dihapus: akun kembali Menunggu aktivasi, role tetap, assignment lab kosong, email EM-13 terkirim; magic link pemulihan sekali pakai; password lama tidak berlaku (T-29, AC-F09-09, AC-F09-10).
- [ ] Setelah aktif, Kaprog langsung melihat semua lab, sedangkan Staf/Kepala Lab tidak melihat data lab sampai Creator Web menugaskan ulang (T-29, AC-F09-13).
- [ ] Kaprog dan peran lain tidak dapat mengundang, menghapus, atau memulihkan (T-27).
- [ ] e2e: undang → buka tautan → atur password → login berikutnya dengan email + password; hapus → pulihkan → tautan → password baru → login.

---

### ADT-1 — Riwayat aktivitas (M)

**Tujuan.** Fitur F08: Creator Web dan Kaprog melihat semua log (termasuk siapa yang menyetujui atau menolak peminjaman, `booking.approve`/`loan.approve`, serta `user.delete`/`user.restore`), pengguna biasa hanya log sendiri.

**Prasyarat.** `AUTH-3` (tabel dan penulisan audit), `USR-1` (filter pengguna).

**Package.** Tidak ada baru (ekspor CSV ditunda ke `INV-4`).

**File**

| Path | Isi |
| --- | --- |
| `src/config/permissions.ts` (ubah) | `audit: ['read-all','read-own','export']` |
| `src/lib/validations/audit-schema.ts` | Zod: rentang tanggal, aktor, aksi, entitas, hasil |
| `src/services/audit/{audit-repository,audit-queries}.ts`, `index.ts` | Pembacaan `list` dan `get` (otomatis memaksa `actorId = me` bila hanya `audit:read-own` (SL); untuk KL memaksa `lab_id` dalam lab scope ditambah log miliknya). Tidak ada `audit-service.ts`: penulisan audit ada di `lib/audit/record.ts` |
| `src/app/api/v1/audit-logs/route.ts`, `src/app/api/v1/audit-logs/[auditLogId]/route.ts` | `GET /api/v1/audit-logs` (`auditList`), `GET /api/v1/audit-logs/{auditLogId}` (`auditGet`); `audit:read-all` atau `audit:read-own`; kelas cache `AUDIT` (tanpa cache Redis, ETag dari hash isi), timeout `Q_HEAVY` |
| `src/hooks/queries/use-audit.ts` | Pembungkus TanStack Query |
| `src/components/audit/{audit-table,audit-filter-bar,audit-detail-sheet}.tsx` | Tabel, filter, rincian sebelum/sesudah (sudah diredaksi) |
| `src/app/(dashboard)/aktivitas/page.tsx` | `/aktivitas` |
| `src/config/navigation.ts` (ubah) | Menu Riwayat Aktivitas |
| `tests/integration/audit-scope.test.ts` | Tes T-39: Kepala Lab hanya melihat dan mengekspor log pada `lab_id` dalam assignment; Staf Lab hanya log miliknya |

**Selesai bila**

- [ ] Staf Lab hanya melihat aktivitasnya sendiri dan Kepala Lab hanya melihat log pada lab yang di-assign ditambah miliknya (T-39); mengubah filter `actorId` atau `labId` lewat URL tidak membuka data orang lain.
- [ ] Filter tanggal/aksi/aktor bekerja dengan paginasi halaman (`page`, `per_page`, `pagination.total_items` benar; rentang bawaan 30 hari; T-61).
- [ ] Tidak ada field sensitif (password, token, secret) di detail.

**Upgrade nanti:** `audit.export` (`INV-4`), retensi dan partisi (`HRD-3`).

---

### SET-1 — Pengaturan sistem dan preferensi pengguna (S)

**Tujuan.** Parameter yang dibutuhkan domain operasional (jam operasional, batas hari pemesanan, dst.) dapat diubah tanpa deploy; preferensi tampilan per pengguna. Kuota storage **tidak** diatur di sini melainkan lewat `.env` (`STORAGE_QUOTA_MB`).

**Prasyarat.** `AUTH-2`.

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `settings` | Model `AppSetting`, `UserPreference` |
| `prisma/seed.ts` (ubah) | Kunci awal: `lab.operating_hours` = **07.00–17.00 WIB** (ditetapkan pemilik produk), `booking.max_days_ahead`, `booking.lead_time_hours` = 0 (semua peminjaman dicatat langsung oleh pengelola), `storage.warn_percent` = 80, dst. (nilai selain jam operasional [USULAN] PRD) |
| `src/lib/validations/settings-schema.ts` | Zod per kunci (tipe nilai, rentang) |
| `src/services/settings/{settings-repository,settings-service,settings-queries}.ts`, `index.ts` | Pembacaan dibungkus `'use cache'` + tag `app-settings`; perintah ubah dengan audit |
| `src/actions/settings-actions.ts` | `'use server'`: `updateSetting`, `updatePreferences` (`settings:update-system` atau `settings:update-operational`; `invalidates: ['app-settings']`) |
| `src/app/api/v1/settings/route.ts` | `GET /api/v1/settings` (`settingsGet`): sesi; kelas cache `REF`, dependensi tag `app-settings`, timeout `Q_FAST` |
| `src/components/settings/{system-settings-form,preferences-form}.tsx` | UI |
| `src/app/(dashboard)/pengaturan/sistem/page.tsx` | `/pengaturan/sistem` (Creator Web; sebagian Kaprog) |
| `src/app/(dashboard)/pengaturan/preferensi/page.tsx` | `/pengaturan/preferensi` |
| `src/services/settings/get-setting.ts` | Helper tipe-aman `getSetting('booking.max_days_ahead')`, diekspor lewat `services/settings/index.ts` dan dipakai domain lain |

**Selesai bila:** nilai awal `lab.operating_hours` adalah 07.00–17.00 WIB; mengubah jam operasional memengaruhi validasi di `SCH-1`/`BKG-1` tanpa restart (T-36); hanya peran berizin dapat mengubah.

---

## 8. Fase 3 — Inventaris dan dashboard dasar

Tujuan fase: data aset lengkap dengan riwayat, stok, QR, serta impor dari lembar kerja lama; dashboard menampilkan ringkasan pertama.

```mermaid
flowchart TD
  CC1["CCH-1 Cache Redis dan tag"] --> I1["INV-1 CRUD aset dan kategori"]
  I1 --> I2["INV-2 Riwayat, pindah lab, stok"]
  I2 --> I3["INV-3 QR dan label cetak"]
  I2 --> I4["INV-4 Impor dan ekspor CSV/XLSX"]
  I1 --> D1["DSH-1 Dashboard dasar"]
  D1 -.-> W["Widget tambahan dari fase berikutnya"]
```

### INV-1 — CRUD aset dan kategori (L)

**Tujuan.** Fitur F02 inti: daftar, tambah, ubah, soft delete aset per lab; kategori aset.

**Prasyarat.** `LAB-2`, `CCH-1` (invalidasi tag dan ETag versi tag). `CCH-2` bersifat lunak: tanpanya daftar aset tetap memakai cache memori TanStack Query.

**Package.** Tidak ada baru (`dayjs`, `@tanstack/react-table`, `nuqs` sudah ada). Pasang `isomorphic-dompurify` hanya bila catatan aset dirender sebagai HTML (default: teks biasa ter-escape): `pnpm add isomorphic-dompurify`.

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `inventory_core` | `AssetCategory`, `Asset` (enum `asset_condition`, `asset_status`), **tanpa** kolom `photo_object_id` (ditambah `STO-1`); CHECK stok (`quantity_available` 0..`quantity_total`) lewat SQL migrasi |
| `src/lib/db.ts` (ubah) | Menambah client extension Prisma: menyaring `deleted_at IS NULL` secara default |
| `src/config/permissions.ts` (ubah) | `asset` dan `category` (`read`, `create`, `update`, `delete`, ...) sesuai Lampiran B |
| `src/lib/validations/{asset-schema,category-schema}.ts` | Zod (termasuk filter daftar) |
| `src/services/inventory/{asset-repository,asset-service,asset-queries,category-service,category-queries}.ts`, `index.ts` | Repository, perintah (audit dalam transaksi), dan pembacaan untuk aset dan kategori |
| `src/actions/asset-actions.ts` | `'use server'`: `createAsset`, `updateAsset`, `deleteAsset` |
| `src/actions/category-actions.ts` | `'use server'`: `createCategory`, `updateCategory`, `deleteCategory` (operasi logis `assetCategories.manage`) |
| `src/app/api/v1/assets/route.ts`, `src/app/api/v1/assets/[assetId]/route.ts`, `src/app/api/v1/asset-categories/route.ts` | `GET /api/v1/assets` (kelas `LISTP`, boleh disimpan di IndexedDB), `GET /api/v1/assets/{assetId}` (`DETAIL`), `GET /api/v1/asset-categories` (`REF`); semuanya `defineRoute` dengan `labScope` |
| `src/config/cache-tags.ts` (ubah) | Tag `assets:{lab}`, `asset:{id}`, `asset-categories`, `dash:{lab}` |
| `src/services/inventory/asset-code.ts` | Pembangkit kode aset (`<KODE-KATEGORI>-<KODE-LAB>-<urut>`, tidak dipakai ulang) [USULAN] |
| `src/components/inventory/{asset-table,asset-filter-bar,asset-form,asset-detail-tabs,asset-condition-badge,category-manager}.tsx` | UI |
| `src/hooks/queries/use-assets.ts` | Pembungkus TanStack Query |
| `src/services/labs/lab-dependency-checks.ts` (ubah) | Mendaftarkan pemeriksa "lab masih memiliki aset" |
| `src/app/(dashboard)/inventaris/page.tsx` | `/inventaris` |
| `src/app/(dashboard)/inventaris/baru/page.tsx` | `/inventaris/baru` |
| `src/app/(dashboard)/inventaris/[assetId]/page.tsx` | `/inventaris/<id>` |
| `src/app/(dashboard)/inventaris/[assetId]/edit/page.tsx` | `/inventaris/<id>/edit` |
| `src/app/(dashboard)/inventaris/kategori/page.tsx` | `/inventaris/kategori` |

**API**

| Operasi | Tipe | Perm | Audit | Cache tag |
| --- | --- | --- | --- | --- |
| `GET /api/v1/assets`, `GET /api/v1/assets/{assetId}` | query | `asset:read` | — | dependensi `assets:{lab}`, `asset-categories`, `lab-list` / `asset:{id}` |
| `createAsset` | action | `asset:create` (lab) | `asset.create` | `assets:{lab}`, `dash:{lab}` |
| `updateAsset` | action | `asset:update` (lab) | `asset.update` | `assets:{lab}`, `dash:{lab}` |
| `deleteAsset` | action | `asset:delete` (lab); ditolak bila ada peminjaman aktif | `asset.delete` | `assets:{lab}`, `dash:{lab}` |
| `GET /api/v1/asset-categories` | query | `asset:read` | — | dependensi `asset-categories` (kelas `REF`) |
| `createCategory` / `updateCategory` / `deleteCategory` | action | `category:manage` | `category.*` | `asset-categories` |

**Selesai bila**

- [ ] Staf lab hanya melihat dan mengelola aset lab-nya; Kaprog dan Creator Web melihat semua lab.
- [ ] `asset_code` unik dan tidak dipakai ulang setelah soft delete.
- [ ] Filter lab/kategori/kondisi/status bertahan di URL; paginasi halaman (`page`, `per_page`; T-61).
- [ ] Setiap mutasi tercatat di audit; aset terhapus tidak muncul di daftar.
- [ ] `GET /api/v1/assets` dengan 5 aset dan dengan 50 aset menghasilkan jumlah query database yang sama dan dalam anggaran (T-49); tidak ada query di dalam perulangan.
- [ ] Setiap aksi aset mencantumkan tag dependensi `GET` terkait; matriks tag (T-42) hijau.

---

### INV-2 — Riwayat aset, pindah lab, dan stok (M)

**Tujuan.** Jejak perubahan kondisi/lokasi aset, pemindahan antar lab, dan stok barang habis pakai dengan peringatan stok menipis.

**Prasyarat.** `INV-1`.

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `asset_histories` | Model `AssetHistory` (append-only) |
| `src/services/inventory/asset-history.ts` | Menulis riwayat dalam transaksi yang sama dengan perubahan aset |
| `src/services/inventory/asset-service.ts` (ubah) | `move(actor, id, toLabId, reason)`: perlu hak di lab asal **dan** tujuan |
| `src/actions/asset-actions.ts` (ubah) | Menambah `moveAsset`; penyesuaian stok memakai `updateAsset` (riwayat dicatat oleh service) |
| `src/components/inventory/{asset-history-timeline,move-asset-dialog,stock-adjust-dialog}.tsx` | UI |
| `src/components/inventory/asset-detail-tabs.tsx` (ubah) | Tab Riwayat |

**API.** `GET /api/v1/assets/{assetId}/history` (`assetsHistory`, kelas `DETAIL`, `asset:read`), `assets.move` (action `moveAsset` di `asset-actions.ts`, `asset:move`, audit `asset.move`, tag `assets:{from}`, `assets:{to}`, `dash:*`).

**Selesai bila**

- [ ] Ubah kondisi/status/lokasi menambah baris riwayat; riwayat tidak dapat diubah.
- [ ] Pindah lab memerlukan alasan dan hak di kedua lab.
- [ ] Barang habis pakai di bawah `min_stock` ditandai.

---

### INV-3 — QR dan label cetak (S)

**Tujuan.** Setiap aset punya QR (token acak `qr_token`, bukan ID internal) untuk membuka detail aset dengan cepat.

**Prasyarat.** `INV-2`.

**Package.** `qrcode.react` (dipasang di `AUTH-6`; jika belum, `pnpm add qrcode.react`).

**File**

| Path | Isi |
| --- | --- |
| `src/components/inventory/asset-qr.tsx` | Komponen QR (render di klien lewat `qrcode.react`) |
| `src/app/api/v1/assets/[assetId]/qr/route.ts` | `GET /api/v1/assets/{assetId}/qr` (`assetsQr`): gambar QR dari `qr_token` untuk cetak dan unduh; kelas `FILE_IMM` (ID aset dan token tidak berubah) |
| `src/app/(dashboard)/inventaris/label/page.tsx` | `/inventaris/label?ids=...` halaman cetak label (CSS cetak) |
| `src/app/(dashboard)/inventaris/qr/[token]/page.tsx` | Tujuan hasil pindai: mengalihkan ke detail bila pemindai berhak, selain itu meminta login |

**Selesai bila:** label tercetak rapi; memindai QR membuka detail aset hanya bagi pengguna yang berhak (`GET /api/v1/assets/{assetId}/qr` tidak membocorkan data tanpa sesi).

---

### INV-4 — Impor dan ekspor CSV/XLSX (L)

**Tujuan.** Memigrasikan data aset dari lembar kerja yang ada dengan pratinjau dan validasi; ekspor daftar aset (dan audit) ke CSV/XLSX.

**Prasyarat.** `INV-2`.

**Package**

```bash
pnpm add exceljs papaparse zustand
pnpm add -D @types/papaparse
```

(`zustand` dipakai untuk state wizard impor; pasang di sini karena inilah kebutuhan UI-state pertama yang nyata.)

**File**

| Path | Isi |
| --- | --- |
| `src/services/inventory/import/{import-template,import-validate,import-commit}.ts` | Template unduhan, validasi ulang per baris di server (batch 500 dengan `await setImmediate()`, laporan galat per baris), commit dalam satu transaksi (kelas `M_HEAVY`) |
| `src/lib/import/import-parser.worker.ts` | **Web Worker browser**: mem-parse CSV/XLSX (maksimal 2.000 baris) agar UI tidak membeku dan server tidak menanggung CPU parsing; mengirim baris terstruktur ke thread utama [ASUMSI; alternatif job `heavy`] |
| `src/hooks/use-import-wizard-store.ts` | Store Zustand: berkas → pratinjau → konfirmasi |
| `src/components/inventory/import-wizard.tsx` | Wizard 3 langkah |
| `src/app/(dashboard)/inventaris/impor/page.tsx` | `/inventaris/impor` |
| `src/lib/export/{csv,xlsx}.ts` | Penulis berbasis stream (pembungkus `exceljs` dan CSV), dipakai Route Handler ekspor |
| `src/app/api/v1/exports/[kind]/route.ts` | `GET /api/v1/exports/{kind}` (`assets`, `audit`, ...): sesi + permission + lab scope; stream per batch (keyset 1.000) untuk 5.000 baris atau kurang; kelas timeout `EXPORT` (klien 150 detik, server 120 detik). XLSX di atas 5.000 baris: `202` + job (`WRK-1`); sebelum `WRK-1` ada, ditolak dengan pesan jelas |
| `src/lib/security/rate-limit.ts` (ubah) | Kebijakan `export`: 10 per jam per pengguna |

**API.** `assets.importPreview` dan `assets.importCommit` (action `previewAssetImport` dan `commitAssetImport` di `asset-actions.ts`, `asset:import`, audit `asset.import`). Keduanya menerima **baris terstruktur** (hasil parser di browser, maksimal 2.000 baris); server memvalidasi ulang di kedua langkah (tidak mempercayai hasil pratinjau dari klien) dan memakai kelas timeout `M_HEAVY` (klien 60 detik, server 45 detik) serta `Idempotency-Key`. Ukuran badan 2.000 baris tetap perlu `serverActions.bodySizeLimit` yang cukup [VERIFIKASI]; `GET /api/v1/exports/{kind}` (200, 202, 400, 401, 403, 429, 504).

**Selesai bila**

- [ ] Impor menolak baris tidak valid dengan laporan jelas dan tidak menyimpan apa pun bila pratinjau belum dikonfirmasi.
- [ ] Impor tidak melewati lab scope (staf tidak dapat mengimpor ke lab lain).
- [ ] Ekspor memuat hanya data dalam scope pengguna; sel yang diawali `=`, `+`, `-`, `@` dinetralkan (CSV injection).
- [ ] Impor 2.000 baris: event loop delay p99 proses `app` tetap di bawah 100 ms selama validasi (T-54).

---

### DSH-1 — Dashboard dasar (M)

**Tujuan.** Fitur F01 bagian inventaris: kartu ringkasan per lab (jumlah aset, kondisi, stok menipis) dan pemilih lab.

**Prasyarat.** `INV-1`.

**Package**

```bash
pnpm dlx shadcn@latest add chart   # menambahkan recharts
```

**File**

| Path | Isi |
| --- | --- |
| `src/services/dashboard/{dashboard-repository,dashboard-queries}.ts`, `index.ts` | `getLabSummaryCached(labId)`: agregat dari tabel aset; dibungkus `'use cache'` + `cacheLife('simlab-agg')` + `cacheTag(tags.dash(labId))`; otorisasi dan lab scope dilakukan **di luar** fungsi cache |
| `src/app/api/v1/dashboard/summary/route.ts` | `GET /api/v1/dashboard/summary?lab_id=` (`dashboardSummary`): kelas cache `AGG` (TTL 30 detik, `epochBucket` 60 detik), timeout `Q_HEAVY`, dependensi tag `dash:{lab}` |
| `src/components/dashboard/widgets/registry.ts` | Daftar widget `{ id, permission, component, size }`; domain lain **mendaftarkan widget-nya sendiri**. Widget adalah komponen klien yang mengambil data lewat `GET /api/v1/dashboard/summary` (`src/hooks/queries/use-dashboard.ts`), bukan memanggil service (aturan impor) |
| `src/hooks/queries/use-dashboard.ts` | Pembungkus `apiGet` + TanStack Query untuk `GET /api/v1/dashboard/summary` |
| `src/components/dashboard/{summary-cards,asset-condition-chart,low-stock-list,lab-switcher}.tsx` | Widget awal |
| `src/app/(dashboard)/dashboard/page.tsx` (ubah) | Merender widget yang boleh dilihat peran; data awal dibaca Server Component dari `dashboard-queries` (`'use cache'`) dan diteruskan sebagai `initialData` ke hook; klien menyegarkan lewat REST setelah `staleTime` kelas `AGG` |

**Selesai bila**

- [ ] Staf hanya melihat angka lab-nya; Kaprog/Creator Web dapat memilih "semua lab" atau satu lab.
- [ ] Mengubah aset memperbarui dashboard lewat invalidasi tag.
- [ ] Menambah widget baru tidak mengubah halaman dashboard (cukup mendaftar di registry).
- [ ] Jumlah query `GET /api/v1/dashboard/summary` tidak bergantung pada jumlah aset, kategori, atau widget (anggaran query, T-49).

**Upgrade nanti:** widget peminjaman/jadwal/laporan (`BKG-1`, `LON-1`, `RPT-2`), resource server (`MON-1`).

---
## 9. Fase 4 — Jadwal, peminjaman lab, peminjaman alat

Tujuan fase: keterpakaian lab dan alat dikelola tanpa bentrok. Urutannya penting: **jadwal dibangun sebelum peminjaman lab**, karena peminjaman yang disetujui menjadi satu baris di `lab_schedules` dan constraint bentrok hidup di tabel itu.

```mermaid
flowchart TD
  S1["SCH-1 Jadwal tunggal + kalender + constraint bentrok"] --> B1["BKG-1 Peminjaman lab + approval"]
  SET["SET-1 Pengaturan jam operasional"] --> S1
  B1 --> S2["SCH-2 Jadwal berulang (RRULE)"]
  I3["INFRA-3 Antrean"] --> S2
  I3 -.-> B1
  I2["INFRA-2 Mail"] -.-> B1
  INV2["INV-2 Stok aset"] --> L1["LON-1 Peminjaman alat"]
  I2 -.-> L1
```

### SCH-1 — Jadwal lab tunggal dan kalender (L)

**Tujuan.** Fitur F04 dasar: Staf/Kepala Lab/Kaprog membuat sesi pemakaian lab (kelas, praktik) dan melihatnya di kalender; bentrok di lab yang sama ditolak oleh database.

**Prasyarat.** `LAB-2`, `SET-1` (jam operasional).

**Package** (pilih satu kalender [OPEN])

```bash
# Opsi A (disarankan [USULAN]: ringan, MIT, mendukung dayjs)
pnpm add react-big-calendar
pnpm add -D @types/react-big-calendar

# Opsi B (lebih kaya fitur; periksa lisensi plugin tertentu [VERIFIKASI])
pnpm add @fullcalendar/react @fullcalendar/core @fullcalendar/daygrid @fullcalendar/timegrid @fullcalendar/interaction
```

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `lab_schedules` | Model `LabSchedule` (sumber, status, `startAt`, `endAt`, `labId`, ...) |
| `prisma/migrations/<stempel>_schedule_constraints/migration.sql` | `CREATE EXTENSION IF NOT EXISTS btree_gist`, CHECK (`end_at > start_at`), **EXCLUDE** `USING gist (lab_id WITH =, tstzrange(start_at, end_at) WITH &&) WHERE (status = 'AKTIF')` (ERD Bagian 10; dukungan tipe `uuid` pada `btree_gist` [VERIFIKASI]) |
| `src/lib/errors.ts` (ubah) | `mapDbError`: kode Postgres `23P01` → `AppError('ERR_SCHEDULE_OVERLAP')` (409); dipakai `runAction` dan `defineRoute` |
| `src/config/permissions.ts` (ubah) | `schedule: ['read','manage']` |
| `src/lib/validations/schedule-schema.ts` | Zod: lab, judul, mulai/selesai (aturan jam operasional ada di service) |
| `src/services/schedule/{schedule-repository,schedule-service,schedule-queries}.ts`, `index.ts` | Rentang kalender, pembuatan/ubah/batal (jam operasional dicek di service, bentrok oleh database), audit dalam transaksi |
| `src/actions/schedule-actions.ts` | `'use server'`: `createSchedule`, `updateSchedule`, `cancelSchedule` |
| `src/app/api/v1/schedules/route.ts` | `GET /api/v1/schedules` (`schedulesRange`; parameter `lab_id`, `from`, `to`): kelas `LIST`, timeout `Q_LIST`, dependensi tag `schedule:{lab}` |
| `src/components/schedule/{schedule-calendar,schedule-form-dialog,lab-filter,conflict-alert}.tsx` | Kalender (bulan/minggu/hari), form, pemilih lab, pesan bentrok yang menyebut sesi yang bertabrakan |
| `src/hooks/queries/use-schedules.ts` | Query rentang tanggal (pembungkus `GET /api/v1/schedules`) |
| `src/app/(dashboard)/jadwal/page.tsx` | `/jadwal` |
| `src/components/dashboard/widgets/today-schedule.tsx` | Widget "Jadwal hari ini" (didaftarkan ke registry `DSH-1`) |
| `src/services/labs/lab-dependency-checks.ts` (ubah) | Pemeriksa "ada jadwal mendatang" (memanggil `services/schedule/index.ts`) |
| `tests/integration/schedule-overlap.test.ts` | T-05: dua permintaan paralel ke slot yang sama → tepat satu berhasil |

**API**

| Operasi | Tipe | Perm | Audit | Cache tag |
| --- | --- | --- | --- | --- |
| `GET /api/v1/schedules` | query | `schedule:read` | — | dependensi `schedule:{lab}` (kelas `LIST`) |
| `createSchedule` | action | `schedule:manage` (lab) | `schedule.create` | `schedule:{lab}`, `dash:{lab}` |
| `updateSchedule` / `cancelSchedule` | action | `schedule:manage` (lab) | `schedule.update` / `cancel` | `schedule:{lab}` |

**Selesai bila**

- [ ] Sesi yang tumpang tindih di lab sama ditolak dengan `409 ERR_SCHEDULE_OVERLAP`, termasuk saat dua permintaan datang bersamaan (T-05).
- [ ] Sesi di luar jam operasional ditolak.
- [ ] Staf hanya dapat mengelola jadwal lab-nya; semua orang berizin dapat melihat ketersediaan.
- [ ] Kalender menampilkan sesi per lab dengan warna berbeda; zona waktu `Asia/Jakarta`.

**Boleh dimundurkan:** library kalender. Mulailah dengan tampilan daftar per hari, lalu ganti ke kalender tanpa mengubah operasi di `services/schedule` maupun Server Action.

---

### BKG-1 — Peminjaman lab: approval tercatat, atas nama, selesai, dan arsip (L)

**Tujuan.** Fitur F03: guru dan murid tidak memiliki akun, sehingga **CW, KP, KL, atau SL (dalam lab scope) mencatat peminjaman atas nama peminjam, menyetujui atau menolak, dan pemberi izinnya tercatat**; pengelola juga dapat **mengedit dan menandai selesai** peminjaman; yang disetujui otomatis menjadi blok di jadwal; peminjaman berstatus akhir **diarsipkan otomatis** dan hanya tampil di tab Arsip.

**Prasyarat.** `SCH-1`, `SET-1`. Ditunda boleh: `INFRA-2` (email), `INFRA-3` (job kedaluwarsa dan penyelesaian otomatis).

**Package.** Tidak ada baru.

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `lab_bookings` | Model `LabBooking`: tanpa kolom pemohon-berakun, `borrowerType` (enum `GURU`, `MURID`, `LAINNYA`), `borrowerName` (wajib), `borrowerClass`, `borrowerContact`, `createdBy`, `decidedBy`/`decidedAt`, `completedBy`/`completedAt`, `archivedAt`; relasi 1:1 opsional ke `LabSchedule` (terisi saat disetujui) |
| `prisma/migrations/<stempel>_booking_sequence/migration.sql` | Sequence `booking_no_seq` untuk nomor `BK-YYYYMM-NNNN` |
| `prisma/migrations/<stempel>_booking_constraints/migration.sql` | CK `chk_bookings_borrower`, `chk_bookings_student_class`, `chk_bookings_decided`, `chk_bookings_archive` (status akhir ⇔ `archived_at` terisi), FK aktor `RESTRICT`, indeks parsial aktif (`WHERE archived_at IS NULL`) dan arsip (ERD Bagian 11 butir 11a–11d dan Bagian 12) |
| `src/config/permissions.ts` (ubah) | `booking: ['read','create-on-behalf','approve','update','complete','cancel']`; semuanya untuk CW, KP, KL, SL (lab scope) |
| `src/lib/validations/booking-schema.ts` | Zod: lab, rentang waktu, tujuan, jumlah peserta, `borrower` (wajib: `type`, `name`, `class?` wajib untuk `MURID`, `contact?`), `approve_immediately?` |
| `src/services/lab-booking/{booking-repository,booking-service,booking-queries}.ts`, `index.ts` | Perintah (`create`, `update`, `approve`, `reject`, `complete`, `cancel`) dan pembacaan (`archived?`: default tidak memuat arsip); `approve` memanggil `services/schedule/index.ts` di transaksi yang sama; `approve`/`reject` mengisi `decided_by`/`decided_at` dan audit; setiap transisi ke status akhir mengisi `archived_at` di transaksi yang sama; persetujuan peminjaman yang dicatat sendiri diizinkan (KL dan SL hanya di lab scope) dan diberi penanda `self_approved` pada audit |
| `src/actions/booking-actions.ts` | `'use server'`: `createBooking` (selalu atas nama peminjam; opsi `approve_immediately`), `updateBooking`, `approveBooking`, `rejectBooking`, `completeBooking`, `cancelBooking` |
| `src/app/api/v1/bookings/route.ts`, `src/app/api/v1/bookings/[bookingId]/route.ts`, `src/app/api/v1/bookings/availability/route.ts` | `GET /api/v1/bookings` (parameter `archived`; `LIST`), `GET /api/v1/bookings/{bookingId}` (`DETAIL`), `GET /api/v1/bookings/availability` (kelas `AGG`, timeout `Q_FAST`, dependensi `schedule:{lab}`, `bookings:{lab}`) |
| `src/components/lab-booking/{booking-form,availability-picker,booking-table,approval-queue,booking-decision-dialog,booking-timeline}.tsx` | UI; `booking-form` adalah form catat peminjaman (identitas peminjam, opsi "Langsung disetujui"); `availability-picker` memakai `GET /api/v1/bookings/availability`; `booking-timeline` menampilkan "Disetujui oleh ... pada ..." |
| `src/components/lab-booking/{booking-borrower-fields,booking-complete-button,booking-archive-tab}.tsx` | Bidang identitas peminjam (jenis, nama, kelas untuk murid, kontak) yang dipakai `booking-form`, tombol tandai selesai, tab Arsip (baca saja) |
| `src/hooks/queries/use-bookings.ts` | Pembungkus TanStack Query |
| `src/app/(dashboard)/peminjaman-lab/page.tsx` | `/peminjaman-lab` daftar + kalender, tab **Aktif** dan **Arsip** |
| `src/app/(dashboard)/peminjaman-lab/baru/page.tsx` | `/peminjaman-lab/baru` (catat peminjaman) |
| `src/app/(dashboard)/peminjaman-lab/[bookingId]/page.tsx` | `/peminjaman-lab/<id>` |
| `src/app/(dashboard)/peminjaman-lab/antrean/page.tsx` | `/peminjaman-lab/antrean` untuk pengelola yang berwenang menyetujui |
| `src/lib/mail/views/templates/{booking-requested,booking-decision}.hbs` | EM-04 (ke penanggung jawab lab selain pencatat), EM-05 (ke pencatat bila keputusan oleh pengelola lain) (bila `INFRA-2` ada); peminjam tidak menerima email |
| `src/worker/jobs/{booking-expire-pending,booking-status-advance}.ts` | Job terjadwal (bila `INFRA-3` ada), memanggil `services/lab-booking`; `booking-status-advance` menandai BERLANGSUNG lalu SELESAI otomatis dan mengisi `archived_at`; sementara jalankan manual lewat `scripts/run-job.ts` |
| `src/components/dashboard/widgets/pending-bookings.tsx` | Widget "Menunggu approval" |
| `src/services/labs/lab-dependency-checks.ts` (ubah) | Pemeriksa "ada peminjaman aktif" (hanya baris dengan `archived_at IS NULL`) |
| `tests/integration/booking-decision.test.ts` | T-33 (pemberi izin tercatat), T-34 (atas nama), T-35 (arsip), T-36 (jam operasional 07.00–17.00) |

**Alur persetujuan**

```mermaid
flowchart TD
  P["Pengelola: catat atas nama guru atau murid (lab, waktu, tujuan, identitas peminjam)"] --> B["createBooking (Server Action): validasi jam operasional 07.00-17.00 dan bentrok"]
  B --> Q{"Langsung disetujui?"}
  Q -- "Tidak" --> C["Status DIAJUKAN, audit, email ke penanggung jawab lab lain"]
  Q -- "Ya" --> F
  C --> D{"CW, KP, KL, atau SL memutuskan"}
  D -- "Tolak + alasan" --> E["DITOLAK, decided_by tercatat, diarsipkan"]
  D -- "Setujui" --> F["Transaksi: set DISETUJUI, decided_by dan decided_at, INSERT lab_schedules"]
  F --> G{"Constraint bentrok (23P01)?"}
  G -- "Ya" --> H["Rollback, 409 ERR_SCHEDULE_OVERLAP"]
  G -- "Tidak" --> I["Commit, audit booking.approve, invalidasi tag, email ke pencatat bila pelaku keputusan orang lain"]
  C --> J["Job: kedaluwarsa bila waktu mulai terlewat, DIBATALKAN dan diarsipkan"]
  I --> K["Job: BERLANGSUNG"]
  K --> L["Pengelola menandai SELESAI atau job otomatis"]
  L --> M["archived_at terisi: hilang dari tabel utama, tampil di tab Arsip"]
```

**API**

| Operasi | Tipe | Perm | Audit |
| --- | --- | --- | --- |
| `GET /api/v1/bookings`, `GET /api/v1/bookings/{bookingId}` | query | `booking:read` (lab) | — |
| `GET /api/v1/bookings/availability` | query | `schedule:read` | — |
| `createBooking` | action | `booking:create-on-behalf` (lab); `approve_immediately` juga memerlukan `booking:approve` | `booking.create` (+ `booking.approve` dengan `direct_approval`) |
| `updateBooking` | action | `booking:update` (lab) | `booking.update` |
| `approveBooking` / `rejectBooking` | action | `booking:approve` (lab) | `booking.approve` / `reject` (`after_data`: `decided_by`, alasan) |
| `completeBooking` | action | `booking:complete` (lab) | `booking.complete` |
| `cancelBooking` | action | `booking:cancel` (lab) | `booking.cancel` |

**Selesai bila**

- [ ] Pengelola yang berwenang menyetujui melihat antrean lab dalam lab scope-nya; user tanpa assignment lab tidak melihat dan tidak dapat mencatat apa pun.
- [ ] Menyetujui atau menolak mencatat pelaku dan waktu; detail menampilkan "Disetujui oleh ..."; entri `booking.approve`/`reject` muncul di riwayat aktivitas (T-33, AC-F03-08).
- [ ] CW, KP, KL, dan SL (KL dan SL hanya di lab scope; di luar scope ditolak) dapat menyetujui peminjaman yang dicatatnya sendiri, tercatat dengan `self_approved`; guru dan murid tidak memiliki akun dan tidak ada role Peminjam (T-33, T-38); detail menampilkan "Disetujui oleh ..." sebagai penanggung jawab.
- [ ] Pengelola dapat mencatat peminjaman atas nama guru dan murid (nama wajib, kelas wajib untuk murid), dengan atau tanpa "langsung disetujui"; peminjam tidak menerima email (T-34, AC-F03-07).
- [ ] Menyetujui dua pengajuan yang bentrok: yang kedua mendapat `409` dan status tetap `DIAJUKAN`.
- [ ] Tandai selesai (manual atau job) mengisi `completed_by`/`completed_at` dan `archived_at`; baris hilang dari tabel utama dan muncul di tab Arsip (baca saja) (T-35, AC-F03-09).
- [ ] Pengajuan di luar 07.00–17.00 WIB ditolak sesuai pengaturan (T-36).
- [ ] Pembatalan membebaskan slot di jadwal dan mengarsipkan baris.
- [ ] Tanpa `INFRA-2`: status tampil di UI; dengan `INFRA-2`: email terkirim sesuai keputusan.
- [ ] Job `booking-status-advance` (worker) mengubah status peminjaman: klien melihat perubahan pada pengambilan ulang berikutnya karena worker memanggil `invalidateTags` (Redis saja) (T-50).

---

### SCH-2 — Jadwal berulang (RRULE) (L)

**Tujuan.** Jadwal mingguan (mis. kelas rutin) dibuat sekali dan dimaterialisasi menjadi sesi-sesi terpisah sehingga constraint bentrok tetap bekerja.

**Prasyarat.** `SCH-1`, `INFRA-3` (job perpanjangan horizon). Boleh dikerjakan sebelum `BKG-1`.

**Package**

```bash
pnpm add rrule
```

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `schedule_recurrences` | Model `ScheduleRecurrence` (`rrule`, `dtstart`, `durationMinutes`, `until`, `generatedUntil`) |
| `src/services/schedule/schedule-recurrence.ts` | Memperluas RRULE menjadi sesi dalam horizon (mis. 90 hari [USULAN]); melaporkan **seluruh** tanggal yang bentrok sebelum menyimpan |
| `src/worker/jobs/schedule-extend-horizon.ts` | Job harian memperpanjang horizon (memanggil `services/schedule`) |
| `src/components/schedule/recurrence-picker.tsx` | Pemilih pola (harian/mingguan, hari, sampai tanggal) |
| `src/services/schedule/schedule-service.ts` (ubah) | Ubah/batalkan dengan cakupan "satu sesi" atau "seluruh seri" |
| `src/actions/schedule-actions.ts` (ubah) | `createRecurringSchedule`; `updateSchedule` dan `cancelSchedule` menerima `scope: 'ONE' \| 'SERIES'` |

**Selesai bila**

- [ ] Membuat seri menghasilkan sesi sesuai pola; bentrok sebagian dilaporkan lengkap dan tidak ada sesi yang tersimpan sebagian.
- [ ] Mengubah satu sesi tidak mengubah sesi lain; mengubah seri memperbarui sesi mendatang saja.
- [ ] Job memperpanjang horizon tanpa menggandakan sesi (idempoten).

---

### LON-1 — Peminjaman alat (L)

**Tujuan.** Fitur F05: peminjaman alat/aset per lab dengan approval (pemberi izin tercatat), pencatatan atas nama guru atau murid (tanpa akun peminjam), serah terima, pengembalian, dan stok yang konsisten; peminjaman yang sudah dikembalikan (atau ditolak/dibatalkan) **diarsipkan otomatis** dan tidak tampil di tabel utama.

**Prasyarat.** `INV-2`, `LAB-2`. Ditunda boleh: email, pengingat, foto serah terima (`LON-2`).

**Package.** Tidak ada baru.

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `equipment_loans` | `EquipmentLoan` (tanpa kolom peminjam-berakun, `borrowerType`, `borrowerName` wajib, `borrowerClass`, `borrowerContact`, `createdBy`, `approvedBy`/`approvedAt`, `archivedAt`), `EquipmentLoanItem` |
| `prisma/migrations/<stempel>_loan_constraints/migration.sql` | CK `chk_loans_student_class`, `chk_loans_approved`, `chk_loans_archive` (status akhir ⇔ `archived_at` terisi), FK aktor `RESTRICT`, indeks parsial aktif dan arsip (ERD Bagian 11 dan 12) |
| `prisma/migrations/<stempel>_loan_sequence/migration.sql` | Sequence `loan_no_seq` (`LN-YYYYMM-NNNN`) |
| `src/config/permissions.ts` (ubah) | `loan: ['read','create-on-behalf','approve','update','release','return','cancel']`; semuanya untuk CW, KP, KL, SL (lab scope) |
| `src/lib/validations/loan-schema.ts` | Zod: lab, daftar item, rencana ambil, batas kembali, tujuan, `borrower` (wajib: `type`, `name`, `class?` wajib untuk `MURID`, `contact?`), `approve_immediately?` |
| `src/services/equipment-loan/{loan-repository,loan-service,loan-queries}.ts`, `index.ts` | Perintah dan pembacaan (`archived?`: default tidak memuat arsip); pengurangan/penambahan stok **atomik** dalam transaksi (`UPDATE ... WHERE quantity_available >= n`); `approve`/`reject` mengisi `approved_by`/`approved_at` dan audit; `return`, `reject`, dan `cancel` mengisi `archived_at` di transaksi yang sama; persetujuan peminjaman yang dicatat sendiri diizinkan (KL dan SL hanya di lab scope) dan diberi penanda `self_approved` pada audit |
| `src/actions/loan-actions.ts` | `'use server'`: `createLoan` (selalu atas nama peminjam; opsi `approve_immediately`), `updateLoan`, `approveLoan`, `rejectLoan`, `releaseLoan`, `returnLoan`, `cancelLoan` |
| `src/app/api/v1/loans/route.ts`, `src/app/api/v1/loans/[loanId]/route.ts` | `GET /api/v1/loans` (parameter `archived`; `LIST`), `GET /api/v1/loans/{loanId}` (`DETAIL`); dependensi tag `loans:{lab}`, `loan:{id}` |
| `src/services/inventory/index.ts` (ubah) | Mengekspor fungsi publik untuk reservasi stok dan pembaruan status aset (domain lain tidak boleh menyentuh repository inventaris) |
| `src/components/equipment-loan/{loan-form,loan-table,loan-approval-queue,release-dialog,return-dialog,loan-timeline}.tsx` | UI; `loan-form` adalah form catat peminjaman (identitas peminjam, opsi "Langsung disetujui"); `release`/`return` mencatat kondisi per item; `loan-timeline` menampilkan "Disetujui oleh ..." |
| `src/components/equipment-loan/{loan-borrower-fields,loan-archive-tab}.tsx` | Bidang identitas peminjam (jenis, nama, kelas untuk murid, kontak) yang dipakai `loan-form` dan tab Arsip (baca saja) |
| `src/app/(dashboard)/peminjaman-alat/page.tsx` | `/peminjaman-alat`, tab **Aktif** dan **Arsip** |
| `src/app/(dashboard)/peminjaman-alat/baru/page.tsx` | `/peminjaman-alat/baru` (catat peminjaman) |
| `src/app/(dashboard)/peminjaman-alat/[loanId]/page.tsx` | `/peminjaman-alat/<id>` |
| `src/lib/mail/views/templates/{loan-requested,loan-decision}.hbs` | EM-07 (ke penanggung jawab lab selain pencatat), EM-08 (ke pencatat bila keputusan oleh pengelola lain); peminjam tidak menerima email |
| `src/components/dashboard/widgets/active-loans.tsx` | Widget "Peminjaman aktif dan terlambat" |
| `tests/integration/loan-stock.test.ts` | T-06: peminjaman paralel tidak membuat stok negatif |
| `tests/integration/loan-decision.test.ts` | T-33 (pemberi izin tercatat), T-34 (atas nama), T-35 (arsip) |

**Alur status.** `DIAJUKAN` → `DISETUJUI` → `DIPINJAM` (serah terima) → `DIKEMBALIKAN`; cabang `DITOLAK` dan `DIBATALKAN`. Pengembalian adalah "selesai" untuk peminjaman alat. Status akhir (`DIKEMBALIKAN`, `DITOLAK`, `DIBATALKAN`) otomatis mengisi `archived_at`. Stok berkurang saat serah terima dan kembali saat pengembalian (kondisi rusak mengubah status aset). Karena semua peminjaman dicatat atas nama, pilihan "langsung disetujui" melompat dari pembuatan ke `DISETUJUI` dengan pencatat sebagai pemberi izin.

**Selesai bila**

- [ ] Dua pencatatan berebut stok terakhir: satu berhasil, satu ditolak jelas (T-06).
- [ ] Pengembalian dengan kondisi rusak memperbarui kondisi aset dan tercatat di riwayat aset.
- [ ] Setelah dikembalikan, peminjaman otomatis hilang dari tabel utama dan tampil di tab Arsip (baca saja) (T-35, AC-F05-08).
- [ ] Menyetujui atau menolak mencatat pelaku dan waktu serta audit `loan.approve`/`reject` (T-33, FR-F05-10).
- [ ] Pengelola dapat mencatat peminjaman alat atas nama guru atau murid (nama wajib, kelas wajib untuk murid) dan mengeditnya sebelum dikembalikan (T-34, AC-F05-07).
- [ ] Staf hanya mengelola peminjaman lab-nya.

---

## 10. Fase 5 — Storage, dokumen, laporan kerusakan, monitoring

```mermaid
flowchart TD
  ST["STO-1 SeaweedFS, StorageProvider, kuota"] --> DOC["DOC-1 Storage dan dokumen"]
  ST --> CC3["CCH-3 Rute berkas stabil"]
  ST --> WK["WRK-1 Worker thread: ekspor besar"]
  I3W["INFRA-3 Antrean"] --> WK
  ST --> RP1["RPT-1 Laporan publik"]
  ST -.-> LN2["LON-2 Foto serah terima dan pengingat"]
  ST -.-> RET["Retrofit: foto aset dan avatar"]
  RP1 --> RP2["RPT-2 Laporan internal"]
  I1["INFRA-1 Redis"] --> RP1
  I3["INFRA-3 Antrean"] --> MON["MON-1 Monitoring server"]
  D1["DSH-1 Dashboard"] --> MON
```

### STO-1 — SeaweedFS, StorageProvider, dan kuota penyimpanan (L)

**Tujuan.** Satu abstraksi penyimpanan file (S3-kompatibel; **SeaweedFS** lewat Docker menggantikan MinIO) dengan unggah langsung dari browser lewat **presigned POST policy**, validasi tipe/ukuran, **kuota total yang diatur lewat `.env`** (development 1 GB), dan pembersihan. Dikerjakan minimum dulu (provider + presign) lalu dipakai ulang oleh dokumen, foto aset, avatar, dan laporan.

**Prasyarat.** `FND-3` (layanan `seaweedfs` dan `seaweedfs-init` hidup), `SET-1` (kunci `storage.warn_percent`). `INFRA-1` untuk rate limit unggah.

**Package**

```bash
pnpm add @aws-sdk/client-s3 @aws-sdk/s3-request-presigner @aws-sdk/s3-presigned-post file-type sharp
```

SeaweedFS diakses lewat klien S3 standar dengan `forcePathStyle: true`. Penegakan `content-length-range` pada presigned POST oleh gateway S3 SeaweedFS belum terkonfirmasi [VERIFIKASI]; **cadangan:** presigned PUT dengan batas ukuran diperiksa lewat `HEAD` di `confirmUpload` (objek yang melebihi batas dihapus). UploadThing **tidak dipakai** (menghindari dua sistem storage).

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `storage_objects` | Model `StorageObject` (status `PENDING`/`READY`/`DELETED`, `sizeBytes`, `mimeType`, `purpose` (termasuk `EXPORT`), `checksumSha256` (opsional, diisi worker, dipakai sebagai ETag berkas), pemilik) dan indeks `idx_storage_usage` untuk penjumlahan kuota (ERD) |
| `prisma/migrations/<stempel>_asset_photo/migration.sql` | Menambah `assets.photo_object_id` + FK (kolom ditunda dari `INV-1`) |
| `src/lib/storage/storage-provider.ts` | Antarmuka `StorageProvider`: `presignPost`, `presignGet`, `head`, `put`, `delete` |
| `src/lib/storage/s3-provider.ts` | Implementasi S3 untuk SeaweedFS (`forcePathStyle`, `S3_ENDPOINT` untuk server, `S3_PUBLIC_ENDPOINT` untuk URL yang dilihat browser) |
| `src/lib/storage/presign.ts` | Pembuat presigned POST policy (ukuran + tipe + kunci); cadangan presigned PUT bila `content-length-range` tidak ditegakkan |
| `src/lib/storage/{keys,file-validation}.ts` | Pembuat kunci objek (`tmp/` lalu `final/`), allowlist MIME + ukuran, pemeriksaan magic bytes (`file-type`) |
| `src/lib/storage/image.ts` | `sharp`: ubah ukuran, buang EXIF |
| `src/services/storage/{storage-service,storage-queries,storage-repository}.ts`, `index.ts` | `initUpload`: dalam satu transaksi ambil `pg_advisory_xact_lock`, jumlahkan `size_bytes` status `PENDING` + `READY`, tolak `ERR_QUOTA_EXCEEDED` (HTTP 413) bila melebihi `STORAGE_QUOTA_MB`, lalu buat baris `PENDING`; `confirmUpload` memverifikasi objek (HEAD + magic bytes); `usage()` mengembalikan `{ usedBytes, quotaBytes, percent }`; infrastruktur lintas domain, dipanggil domain lain lewat `index.ts` |
| `src/actions/storage-actions.ts` | `'use server'`: `initUpload`, `confirmUpload` (berkas **tidak** lewat Server Action; hanya metadata); kelas timeout `SIGN` (klien 10 detik, server 8 detik) |
| `src/app/api/v1/storage/usage/route.ts` | `GET /api/v1/storage/usage` (`storageUsage`, `storage:view-usage`): kelas `AGG`, dependensi tag `storage-usage` |
| `src/components/common/file-uploader.tsx` | Komponen unggah dengan progres dan pembatalan; memanggil `initUpload`, mengunggah langsung ke SeaweedFS, lalu `confirmUpload`; menampilkan pesan jelas bila kuota penuh |
| `src/lib/env.ts` (ubah) | `S3_ENDPOINT`, `S3_PUBLIC_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_FORCE_PATH_STYLE`, `STORAGE_QUOTA_MB` (bilangan bulat positif; **tanpa nilai bawaan di production**: aplikasi gagal start bila kosong) |
| `docker/seaweedfs/init.sh` (lengkapi dari `FND-3`) | Membuat bucket privat, CORS untuk `APP_URL`, kuota bucket `s3.bucket.quota -sizeMB=$STORAGE_QUOTA_MB`, lalu loop 15 menit `s3.bucket.quota.enforce -apply` (lapis kedua, lunak) [VERIFIKASI] |
| `src/worker/jobs/storage-usage-check.ts` | Menghitung pemakaian dan mengirim peringatan di `storage.warn_percent` (bawaan 80%) ke Creator Web lewat email EM-14 `storage-quota-warning` (bila `INFRA-3` dan `INFRA-2` ada) |
| `src/lib/mail/views/templates/storage-quota-warning.hbs` | Template EM-14 (`usedMb`, `quotaMb`, `percent`, `url`) |
| `src/worker/jobs/cleanup-expired.ts` | Sinkronisasi baris `PENDING` > 24 jam (bila `INFRA-3` ada) sehingga kuota ikut turun |
| `tests/integration/storage-quota.test.ts` | T-32: kuota tepat pada batas, dua `initUpload` bersamaan pada sisa kuota terakhir hanya satu yang lolos, kuota turun setelah objek dipurge, form publik tunduk pada kuota yang sama |

**Alur unggah**

```mermaid
flowchart TD
  A["Browser memilih file"] --> B["initUpload (Server Action): nama, MIME, ukuran"]
  B --> C{"Lolos allowlist dan batas ukuran per file?"}
  C -- "Tidak" --> X["Ditolak: 400"]
  C -- "Ya" --> Q["Transaksi: advisory lock, jumlahkan PENDING dan READY"]
  Q --> Q2{"Pemakaian + ukuran melebihi STORAGE_QUOTA_MB?"}
  Q2 -- "Ya" --> Q3["Rollback, ERR_QUOTA_EXCEEDED (413)"]
  Q2 -- "Tidak" --> D["Baris PENDING dan presigned POST (policy: ukuran + tipe + kunci)"]
  D --> E["Browser mengunggah langsung ke SeaweedFS"]
  E --> F["confirmUpload (Server Action)"]
  F --> G["Server: HEAD objek, cek ukuran, cek magic bytes"]
  G --> H{"Valid?"}
  H -- "Tidak" --> I["Hapus objek, tandai gagal"]
  H -- "Ya" --> J["Status READY, audit, kaitkan ke entitas"]
```

**Kuota dua lapis.** Lapis utama (otoritatif) adalah pemeriksaan aplikasi di `initUpload`; lapis kedua adalah kuota bucket SeaweedFS yang ditegakkan berkala oleh `seaweedfs-init` (lunak dan tertunda). Untuk development, batas keras tambahan dapat dipasang lewat opsi volume (`-master.volumeSizeLimitMB`, `-volume.max`) agar disk tidak tumbuh melebihi sekitar 1 GB walau aplikasi lalai [VERIFIKASI semantik opsi].

**Selesai bila**

- [ ] `STORAGE_QUOTA_MB=1024` di `.env.example`; production wajib mengisi nilainya sendiri (aplikasi gagal start bila kosong).
- [ ] Unggahan yang membuat total melebihi kuota ditolak `ERR_QUOTA_EXCEEDED` tanpa meninggalkan baris atau objek (T-32, AC-F06-06).
- [ ] `GET /api/v1/storage/usage` menampilkan pemakaian terhadap kuota; peringatan 80% tampil dan email EM-14 terkirim ke Creator Web (AC-F06-07).
- [ ] File melebihi batas per file atau bertipe tidak diizinkan ditolak **oleh storage** (policy) bila SeaweedFS menegakkan `content-length-range`; bila tidak, ditolak di `confirmUpload` dan objek dihapus (cadangan presigned PUT + HEAD).
- [ ] File yang ekstensinya palsu (isi bukan sesuai MIME) ditolak saat konfirmasi.
- [ ] Bucket tidak publik; unduhan memakai URL bertanda tangan berumur pendek; kredensial aplikasi hanya Read/Write/List, kredensial admin hanya dipakai `seaweedfs-init`.
- [ ] Unggah tanpa konfirmasi tidak meninggalkan objek permanen (lifecycle `tmp/` dan job sinkronisasi `PENDING`).

**Retrofit setelah slice ini (kecil, boleh dikerjakan langsung):** foto aset di `asset-form` (`INV-1`), avatar di `profile-form` (`AUTH-5`), foto serah terima (`LON-2`).

---

### CCH-3 — Rute berkas stabil dan cache gambar (M)

**Tujuan.** Gambar dan berkas disajikan lewat URL stabil `/api/v1/files/{object_id}`, bukan presigned URL yang berubah tiap permintaan, sehingga cache browser benar-benar dipakai: gambar `immutable` 24 jam (pembukaan kedua tanpa jaringan), dokumen `no-cache` + ETag sehingga permintaan berikutnya dijawab `304` tanpa badan (alur lima langkah, `06_CACHING_PERFORMANCE.md` Bagian 3 dan 5).

**Prasyarat.** `STO-1`, `CCH-1`.

**Package.** Tidak ada paket baru (`sharp` dari `STO-1`).

**File**

| Path | Isi |
| --- | --- |
| `src/app/api/v1/files/[object_id]/route.ts` | `GET /api/v1/files/{object_id}` (`filesGet`): otorisasi per berkas (sesuai `purpose` dan lab scope), `If-None-Match` → `304`, `Range` → `206`, varian `?v=thumb\|preview\|original`; berkas hingga 5 MB di-stream lewat server, yang lebih besar dijawab `307` ke presigned GET berumur pendek [VERIFIKASI ambang]; kelas `FILE_IMM` (gambar) dan `FILE_REV` (dokumen dan lampiran), timeout `FILE` (120 detik, idle 30 detik) |
| `src/lib/storage/image.ts` (ubah) | Membuat varian `thumb` dan `preview` saat `confirmUpload` (`sharp`, konkurensi 2) |
| `src/components/common/app-image.tsx` | `<AppImage>` memakai URL stabil dan varian [VERIFIKASI interaksi dengan `next/image` agar permintaan tidak dioptimasi ulang] |
| `src/config/cache.ts` (ubah) | Kelas `FILE_IMM` dan `FILE_REV` |
| `tests/integration/files-route.test.ts` | Otorisasi per berkas, `304`, `Range` |
| `tests/e2e/image-cache.spec.ts` | T-51 |

**Selesai bila**

- [ ] Gambar dibuka dua kali: permintaan kedua tidak keluar jaringan (cache HTTP, `immutable`) (T-51).
- [ ] Berkas dokumen dibuka ulang dengan `If-None-Match` benar → `304` tanpa badan.
- [ ] Pengguna di luar lab scope tidak dapat membuka berkas walaupun mengetahui `objectId` (`403` atau `404`).
- [ ] Mengganti foto aset membuat objek baru dengan ID baru (URL baru); tidak ada gambar basi.

**Upgrade nanti:** pengisian `checksum_sha256` oleh worker (opsional, berkas ≤ 25 MB, ERD) untuk ETag berbasis isi; sebelum terisi ETag memakai `"obj-{id}"` sehingga fitur ini tidak bergantung padanya.

### WRK-1 — Worker thread untuk ekspor besar (`export-large`) (L)

**Tujuan.** Ekspor XLSX di atas 5.000 baris tidak boleh membebani event loop proses web: dikerjakan job `export-large` di antrean `heavy` (pemroses *sandboxed* di thread terisolasi), hasilnya masuk storage (`purpose = EXPORT`, retensi 24 jam), dan klien menerima `202` lalu memantau status lewat `GET /api/v1/exports/jobs/{job_id}` (`08_CONCURRENCY.md` Bagian 6).

**Prasyarat.** `INFRA-3`, `STO-1`, `INV-4` (ekspor sinkron untuk 5.000 baris atau kurang), `CCH-1`.

**Package.** Tidak ada paket baru (`exceljs` dan `bullmq` sudah ada).

**File**

| Path | Isi |
| --- | --- |
| `src/config/concurrency.ts` (ubah) | Antrean `heavy`: konkurensi `min(2, jumlah core − 1)`; ambang 5.000 baris |
| `src/lib/queue/bullmq-provider.ts` (ubah) | Antrean `heavy` dengan pemroses *sandboxed* dan `useWorkerThreads: true` [VERIFIKASI opsi pada versi BullMQ terpasang] |
| `src/worker/processors/export-large.ts` | Berkas mandiri (dibuild ke `dist/worker/processors/*.js`): membaca per batch (keyset 1.000), menulis XLSX bertahap ke berkas sementara, mengunggah ke storage, mengisi objek `EXPORT` |
| `package.json` (ubah) | `build:worker` membangun pemroses ke `dist/worker/processors/` [VERIFIKASI alat build] |
| `src/worker/jobs/export-large.ts` | Pendaftaran job: `jobId` deterministik (pengguna + jenis + filter), batas waktu `JOB_TIMEOUTS['export-large']` = 600 detik, kegagalan menghapus objek yatim |
| `src/app/api/v1/exports/[kind]/route.ts` (ubah) | XLSX di atas 5.000 baris: `202` + `Location: /api/v1/exports/jobs/{job_id}` |
| `src/app/api/v1/exports/jobs/[job_id]/route.ts` | `GET /api/v1/exports/jobs/{job_id}` (`exportsJob`): hanya pemilik job; status `QUEUED`, `RUNNING`, `DONE`, `FAILED`; tautan unduh ke `/api/v1/files/{object_id}`; kelas timeout `Q_FAST` |
| `src/worker/jobs/cleanup-expired.ts` (ubah) | Menghapus objek `EXPORT` lebih dari 24 jam dan menurunkan pemakaian kuota |
| `src/components/inventory/export-button.tsx` (ubah) | Menangani `202`: polling status (`refetchInterval` kecil), tombol unduh bila selesai |
| `tests/integration/export-large.test.ts` | T-55 dan alur `202` sampai `DONE` |

**Selesai bila**

- [ ] Ekspor XLSX 10.000 baris: `202`, status berpindah `ACTIVE` → `DONE`, berkas dapat diunduh; proses web tidak menjalankan penulisan XLSX.
- [ ] Event loop delay p99 proses `app` ≤ 100 ms selama ekspor berjalan (cikal T-52; uji beban penuh di `HRD-4`).
- [ ] Job yang melewati 600 detik dibatalkan, kegagalan tercatat, dan tidak ada objek yatim (T-55).
- [ ] Objek ekspor dihapus setelah 24 jam dan kuota turun.
- [ ] Ekspor CSV dan XLSX 5.000 baris atau kurang tetap sinkron (stream).

**Upgrade nanti:** job `heavy` lain (mis. laporan PDF); memindahkan parsing impor ke job `heavy` bila impor tanpa JavaScript klien diperlukan [ASUMSI di `08_CONCURRENCY.md` Bagian 11].

### DOC-1 — Storage dan dokumen (L)

**Tujuan.** Fitur F06: folder dan dokumen per lab dengan visibilitas, pencarian, dan tempat sampah.

**Prasyarat.** `STO-1`. Pembersihan trash otomatis butuh `INFRA-3`.

**Package.** Tidak ada baru. Pencarian nama: ekstensi PostgreSQL `pg_trgm` untuk indeks `ILIKE` [USULAN].

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `documents` | `DocumentFolder`, `Document` (+ enum `document_visibility`, soft delete); migrasi SQL `pg_trgm` dan indeks nama |
| `src/config/permissions.ts` (ubah) | `document: ['read','upload','update','delete','restore']`, `storage: ['view-usage']` |
| `src/lib/validations/document-schema.ts` | Zod |
| `src/services/documents/{document-repository,document-service,document-queries}.ts`, `index.ts` | Folder, daftar, ubah, pindah, hapus/pulihkan, cari, unduh via URL bertanda tangan |
| `src/actions/document-actions.ts` | `'use server'`: `createFolder`, `renameFolder`, `deleteFolder`, `updateDocument`, `moveDocument`, `deleteDocument`, `restoreDocument` |
| `src/app/api/v1/documents/route.ts`, `src/app/api/v1/documents/search/route.ts`, `src/app/api/v1/documents/[documentId]/route.ts`, `src/app/api/v1/documents/[documentId]/download/route.ts` | `GET /api/v1/documents` (isi folder; `LIST`, tag `docs:{lab}`, `folder:{folderId}`), `GET /api/v1/documents/search` (`LIST`, timeout `Q_HEAVY`), `GET /api/v1/documents/{documentId}` (`DETAIL`), `GET /api/v1/documents/{documentId}/download` (`307` ke URL bertanda tangan; kelas timeout `SIGN`, tanpa cache) |
| `src/hooks/queries/use-documents.ts` | Pembungkus TanStack Query |
| `src/components/documents/{folder-tree,document-table,upload-dialog,document-preview-dialog,trash-view,storage-usage-card}.tsx` | UI memakai `file-uploader` dari `STO-1`; `storage-usage-card` menampilkan pemakaian terhadap kuota (`GET /api/v1/storage/usage`) dan peringatan 80% untuk Creator Web |
| `src/app/(dashboard)/dokumen/page.tsx` | `/dokumen` |
| `src/app/(dashboard)/dokumen/[folderId]/page.tsx` | `/dokumen/<id>` |
| `src/worker/jobs/cleanup-expired.ts` (ubah) | Menghapus dokumen trash > 30 hari beserta objek SeaweedFS (kuota ikut turun) |
| `src/services/labs/lab-dependency-checks.ts` (ubah) | Pemeriksa "lab memiliki dokumen" |

**Selesai bila**

- [ ] Dokumen berkunci pada lab: staf lain lab tidak dapat membuka walaupun mengetahui ID.
- [ ] Unduhan memakai URL berumur pendek; tautan tidak dapat dipakai ulang lama setelahnya.
- [ ] Hapus → trash → pulihkan; objek fisik hilang hanya setelah 30 hari.
- [ ] Pencarian nama dokumen tetap cepat pada ribuan baris.
- [ ] Kartu pemakaian menampilkan terpakai/kuota; saat kuota penuh, unggahan ditolak dengan pesan jelas dan dokumen yang dihapus permanen mengembalikan kuota.

---

### RPT-1 — Form laporan kerusakan/kehilangan publik (L)

**Tujuan.** Fitur F12 sisi murid: melapor tanpa akun lewat QR/tautan lab, mendapat nomor tiket dan token untuk cek status. Dikerjakan bertahap: `RPT-1a` hanya teks, `RPT-1b` menambah foto, `RPT-1c` menambah captcha. Pengiriman memakai **Route Handler** (bukan Server Action) karena pemanggilnya anonim, mengirim multipart dengan foto, dan membutuhkan captcha serta rate limit per IP.

**Prasyarat.** `INFRA-1` (rate limit). `STO-1` untuk foto; `INFRA-2` untuk email ke pengelola.

**Package**

```bash
pnpm add isomorphic-dompurify            # jika belum ada
pnpm add @marsidev/react-turnstile       # opsional [USULAN]; Turnstile juga bisa dipasang dengan skrip biasa
```

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `damage_reports` | `DamageReport`, `DamageReportAttachment`, `DamageReportEvent`; sequence `report_no_seq` (`RPT-YYYYMM-NNNN`); kolom `ip_hash`, `status_token_hash` |
| `src/app/(public)/layout.tsx` | Layout publik tanpa sidebar |
| `src/app/(public)/laporan/[labCode]/page.tsx` | `/laporan/<kode-lab>` form laporan |
| `src/app/(public)/laporan/status/page.tsx` | `/laporan/status` cek status (tiket + token) |
| `src/app/api/v1/public/reports/route.ts` | `POST /api/v1/public/reports` (`publicReportsCreate`): multipart, teks + maksimal 3 foto; captcha + rate limit; kelas timeout `PUBLIC` (klien 30 detik, server 20 detik); Turnstile 3 detik dan gagal berarti ditolak (*fail-closed*) |
| `src/app/api/v1/public/reports/status/route.ts` | `POST /api/v1/public/reports/status` (`publicReportsStatus`): `{ ticket_no, status_token }`; kelas `PUBLIC` |
| `src/lib/validations/public-report-schema.ts` | Zod; teks dibersihkan `isomorphic-dompurify` bila ditampilkan sebagai HTML |
| `src/services/public-report/{public-report-service,public-report-repository}.ts`, `index.ts` | Membuat laporan + tiket + `status_token` (HMAC); membaca status. Dipanggil oleh Route Handler di atas |
| `src/components/public-report/{report-form,status-lookup-form}.tsx` | UI |
| `src/lib/security/{hmac,turnstile}.ts` | HMAC-SHA256 (`node:crypto`) untuk hash IP dan token status; verifikasi Turnstile di server (K-05) |
| `src/lib/security/rate-limit.ts` (ubah) | Kebijakan `public-report` (5/jam/IP-hash) dan `public-status` (30/jam/IP-hash) |
| `src/components/labs/lab-report-qr.tsx` | QR tautan laporan per lab untuk dicetak dan ditempel di lab |
| `src/lib/mail/views/templates/report-new.hbs` | EM-10 ke pengelola lab (bila `INFRA-2` ada) |

**Alur**

```mermaid
flowchart TD
  A["Murid memindai QR lab"] --> B["/laporan/kode-lab: isi form"]
  B --> C["POST /api/v1/public/reports"]
  C --> D{"Rate limit dan captcha lolos?"}
  D -- "Tidak" --> X["429 atau 400"]
  D -- "Ya" --> E["Validasi + sanitasi, unggah foto (RPT-1b)"]
  E --> F["Buat laporan, nomor tiket, status_token, simpan hash IP"]
  F --> G["Audit + email report-new ke pengelola lab"]
  F --> H["Tampilkan tiket dan token sekali"]
  H --> I["Murid mengecek status di /laporan/status"]
```

**Selesai bila**

- [ ] Laporan tanpa login berhasil dan menghasilkan tiket; spam dibatasi (429).
- [ ] Cek status memerlukan tiket **dan** token; menebak tiket tidak membuka detail.
- [ ] IP pelapor tersimpan hanya sebagai hash; teks dan nama file disanitasi.
- [ ] Respons error tidak membocorkan keberadaan tiket lain.

---

### RPT-2 — Laporan internal: penanganan oleh pengelola (M)

**Tujuan.** Pengelola memverifikasi, menugaskan, mengubah status, dan mengomentari laporan; verifikasi dapat memperbarui kondisi aset.

**Prasyarat.** `RPT-1`, `INV-1`.

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `src/config/permissions.ts` (ubah) | `report: ['read','update','assign','delete']` |
| `src/lib/validations/report-schema.ts` | Zod |
| `src/services/damage-reports/{report-repository,report-service,report-queries}.ts`, `index.ts` | Pembacaan (`list`, `get`) dan perintah (`verify`, `changeStatus`, `assign`, `comment`, `delete`) |
| `src/actions/report-actions.ts` | `'use server'`: `verifyReport`, `changeReportStatus`, `assignReport`, `commentReport`, `deleteReport` |
| `src/app/api/v1/reports/route.ts`, `src/app/api/v1/reports/[reportId]/route.ts` | `GET /api/v1/reports` (`LIST`, tag `reports:{lab}`, `lab-list`), `GET /api/v1/reports/{reportId}` (`DETAIL`, tag `report:{id}`) |
| `src/hooks/queries/use-reports.ts` | Pembungkus TanStack Query |
| `src/services/inventory/index.ts` (ubah) | Fungsi publik `updateConditionFromReport` (dipanggil `verifyReport` lewat `report-service`; tidak menyentuh repository inventaris secara langsung) |
| `src/components/damage-reports/{report-table,report-detail,report-timeline,verify-report-dialog,assign-dialog,status-change-dialog,comment-box}.tsx` | UI; komentar dibedakan internal vs catatan publik |
| `src/app/(dashboard)/laporan/page.tsx` | `/laporan` |
| `src/app/(dashboard)/laporan/[reportId]/page.tsx` | `/laporan/<id>` |
| `src/lib/mail/views/templates/report-status.hbs` | EM-11 (opsional) |
| `src/components/dashboard/widgets/open-reports.tsx` | Widget "Laporan terbuka" |
| `src/services/labs/lab-dependency-checks.ts` (ubah) | Pemeriksa "ada laporan terbuka" |

**Selesai bila**

- [ ] Verifikasi dengan pembaruan aset mengubah kondisi aset dan menambah riwayat aset.
- [ ] Staf hanya melihat laporan lab-nya; catatan internal tidak tampil di cek status publik.
- [ ] Setiap perubahan status tercatat di timeline dan audit.

---

### LON-2 — Foto serah terima dan pengingat (M)

**Tujuan.** Bukti foto kondisi alat saat serah terima/pengembalian dan pengingat batas kembali.

**Prasyarat.** `LON-1`; `STO-1` untuk foto; `INFRA-2` dan `INFRA-3` untuk pengingat.

**File**

| Path | Isi |
| --- | --- |
| `src/components/equipment-loan/{release-dialog,return-dialog}.tsx` (ubah) | Memakai `file-uploader` (maksimal beberapa foto per item) |
| `src/worker/jobs/loan-reminders.ts` | Terjadwal harian 07.00 WIB: H-1 dan keterlambatan (maksimal 3 kali); memanggil `services/equipment-loan` |
| `src/lib/mail/views/templates/loan-reminder.hbs` | EM-09 |

**Selesai bila:** pengingat terkirim sesuai jadwal tanpa duplikat; foto terlihat di timeline peminjaman.

---

### MON-1 — Monitoring server dan kesehatan layanan (L)

**Tujuan.** Fitur F01 bagian resource: CPU, RAM, disk, uptime, dan kesehatan Postgres/Redis/SeaweedFS/SMTP/antrean serta pemakaian kuota penyimpanan di dashboard (hanya Creator Web dan Kaprog).

**Prasyarat.** `DSH-1`; `INFRA-3` untuk collector terjadwal. **Mundur sederhana:** `GET /api/v1/monitoring/current` membaca metrik saat diminta, tanpa riwayat dan tanpa worker.

**Package**

```bash
pnpm add systeminformation
```

**File**

| Path | Isi |
| --- | --- |
| `prisma/schema.prisma` + migrasi `server_metrics` | `ServerMetricSnapshot` (PK `BIGINT` identity) |
| `src/services/monitoring/{monitoring-collector,monitoring-probes,monitoring-thresholds}.ts` | Membaca metrik; probe Postgres/Redis/SeaweedFS (HEAD bucket lewat `StorageProvider`)/SMTP/antrean; ambang dengan debounce |
| `src/worker/jobs/collect-server-metrics.ts` | Tiap 1 menit: simpan ke Redis (`metrics:latest`), snapshot DB tiap 5 menit, email `system-alert` bila melewati ambang berturut-turut |
| `src/services/monitoring/{monitoring-service,monitoring-queries}.ts`, `index.ts` | `getCurrent()` dan `getHistory(range)` (`dashboard:view-server`) |
| `src/app/api/v1/monitoring/current/route.ts`, `src/app/api/v1/monitoring/history/route.ts` | `GET /api/v1/monitoring/current` (`monitoringCurrent`; kelas `LIVE`: TTL 10 detik, `refetchInterval` 15 detik, tidak disimpan di browser), `GET /api/v1/monitoring/history` (`AGG`, timeout `Q_HEAVY`); tanpa Server Action: hanya baca |
| `src/components/monitoring/{resource-gauge,service-health-list,metrics-history-chart}.tsx` | UI |
| `src/components/dashboard/widgets/server-resources.tsx` | Didaftarkan ke registry dashboard |
| `src/app/api/v1/health/route.ts` (ubah), `src/app/api/v1/health/details/route.ts` | `GET /api/v1/health` ringkas untuk publik; `GET /api/v1/health/details` untuk internal dengan token (probe Postgres, Redis inti dan cache, SeaweedFS, SMTP, antrean); kelas `HEALTH` (klien 3 detik, server 2 detik) |
| `src/lib/mail/views/templates/system-alert.hbs` | EM-12 |

**Catatan.** Bila aplikasi berjalan di dalam kontainer, `systeminformation` membaca sudut pandang kontainer, bukan host. Untuk metrik host, mungkin perlu opsi Docker tertentu (mis. membagikan namespace proses atau memasang `/proc`) [VERIFIKASI].

**Selesai bila**

- [ ] Widget resource hanya tampil untuk peran berizin.
- [ ] Mematikan Redis atau SeaweedFS tampak sebagai probe gagal dalam beberapa menit.
- [ ] Peringatan email tidak membanjiri (debounce).

---

## 11. Fase 6 — Hardening dan rilis

```mermaid
flowchart TD
  H1["HRD-1 Penegakan 2FA, password bocor, captcha login"] --> H2["HRD-2 Header keamanan, CSP, uji keamanan"]
  H2 --> H3["HRD-3 Deploy produksi, backup, restore"]
  H3 --> H4["HRD-4 Uji beban, UAT, pelatihan, migrasi, rilis pilot"]
  RT["RT-1 SSE sinkronisasi (opsional)"] -.-> H3
  H4 --> R["Rilis 1.0 bertahap per lab"]
```

### HRD-1 — Penegakan keamanan autentikasi (S)

**Prasyarat.** `AUTH-6`, `AUTH-8` (prosedur darurat harus sudah teruji sebelum 2FA ditegakkan).

| Pekerjaan | File / konfigurasi |
| --- | --- |
| Aktifkan wajib 2FA untuk Creator Web | `ENFORCE_2FA=true` (`src/config/security.ts`, `TWO_FACTOR_REQUIRED_ROLES = ['creator_web']`); uji T-24 dan T-30 (Kaprog dan peran lain tetap opsional) |
| Cek password bocor | `haveIBeenPwned` di `src/lib/auth/auth.ts`; `HIBP_ENABLED` (butuh akses internet dari server) |
| Captcha login (opsional) | Plugin `captcha` Better Auth dengan Turnstile; `TURNSTILE_SECRET_KEY` [OPEN] |
| Tinjau fitur yang dimatikan | Impersonasi, `set-user-password`, `changeEmail`, login sosial, pendaftaran publik: uji tiap endpoint mengembalikan penolakan |
| Tinjau rate limit | Semua `customRules` aktif dan terbukti per IP di belakang proxy (T-22) |

**Selesai bila:** Creator Web tidak dapat memakai panel tanpa 2FA, sedangkan Kaprog dan peran lain dapat mengaktifkannya sendiri di Pengaturan (T-24, T-30); prosedur darurat `AUTH-8` teruji (T-31); daftar fitur yang dimatikan terbukti lewat tes.

### HRD-2 — Header keamanan dan uji keamanan (M)

| Pekerjaan | File / konfigurasi |
| --- | --- |
| Header keamanan | `next.config.ts` `headers()`: CSP, `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`; nonce dinamis di `src/proxy.ts`; HSTS di Caddy |
| CORS | Same-origin default; tidak memasang paket `cors` |
| Pencegahan kebocoran data | Tinjau `redact` pino dan `beforeSend` Sentry; tes bahwa log tidak memuat password/token |
| Dependensi | `pnpm audit` di CI; Dependabot/Renovate mingguan |
| Uji keamanan | Suite T-03, T-21, T-22, T-27, T-28 dan uji otorisasi lintas lab; ETag tidak lintas pengguna (T-43) dan `If-None-Match` tanpa sesi → `401` (T-44); pemindaian dasar (mis. OWASP ZAP baseline [USULAN]) |
| Header respons API | Semua rute `/api/v1`: `Cache-Control` sesuai kelas, `Vary: Cookie, Accept-Encoding`, `X-Request-Id`, `RateLimit-*`, dan `no-store` tanpa `ETag` pada galat (SDD Bagian 11.2); lint dan drift OpenAPI lulus di CI |
| Lint non-blocking | Berkas sampel pelanggaran gagal lint (T-56) tetap hijau sebagai tes di CI |

**Selesai bila:** halaman dimuat tanpa pelanggaran CSP; tidak ada temuan kritis/tinggi yang terbuka.

### RT-1 — Sinkronisasi cache real-time lewat SSE (opsional, M)

**Tujuan.** Klien menerima peristiwa invalidasi tag dari server tanpa menunggu pengambilan ulang, sehingga perubahan oleh pengguna lain atau worker tampak dalam hitungan detik. **Default mati** (`SSE_ENABLED=false`): sistem tetap benar tanpa slice ini karena `staleTime`, refetch saat fokus, dan `BroadcastChannel` (`CCH-2`) sudah menjaga data tidak basi (`06_CACHING_PERFORMANCE.md` Bagian 8).

**Prasyarat.** `CCH-1`, `CCH-2`.

**Package.** Tidak ada.

**File**

| Path | Isi |
| --- | --- |
| `src/app/api/v1/events/route.ts` | `GET /api/v1/events` (`eventsStream`): SSE, wajib sesi; hanya tag yang boleh dilihat pengguna (lab scope) yang dikirim; *heartbeat* berkala; kelas timeout `STREAM` (tanpa deadline); `429` bila koneksi per pengguna melewati batas |
| `src/lib/cache/sse-hub.ts` | Satu koneksi subscriber Redis ke kanal `cache:inv` (terpisah dari klien perintah) yang meneruskan ke semua koneksi SSE |
| `src/lib/cache/sse-client.ts` | `EventSource` dengan backoff; jatuh kembali ke polling bila gagal; memanggil `invalidateQueries` lewat `queryKeysForTag` |
| `src/lib/env.ts` (ubah) | `SSE_ENABLED` |
| `docker/caddy/Caddyfile` (ubah) | Tanpa buffering untuk `/api/v1/events` [VERIFIKASI] |

**Selesai bila**

- [ ] Dua pengguna dalam lab yang sama: perubahan dari satu tampak di yang lain dalam beberapa detik tanpa interaksi.
- [ ] Pengguna hanya menerima tag lab dalam scope-nya.
- [ ] `SSE_ENABLED=false` atau koneksi terputus: aplikasi tetap benar (polling dan refetch).
- [ ] `SIGTERM` pada `app`: koneksi SSE ditutup rapi dan tidak menghalangi shutdown (T-57).

### HRD-3 — Deploy produksi, backup, dan pemulihan (L)

| Path | Isi |
| --- | --- |
| `Dockerfile`, `Dockerfile.worker` | Image aplikasi (`output: 'standalone'`) dan worker |
| `docker/compose.prod.yml` | `app`, `worker`, `postgres`, `redis` (inti), `redis-cache`, `seaweedfs`, `seaweedfs-init`, `caddy` pada jaringan privat; `stop_grace_period: 30s` untuk `app` dan `worker`; health check `/api/v1/health`; hanya Caddy yang membuka port; `STORAGE_QUOTA_MB`, `S3_*`, dan `SEAWEEDFS_TAG` diisi lewat `.env` produksi (tanpa nilai bawaan kuota) |
| `docker/caddy/Caddyfile` | Reverse proxy TLS, header IP asli, kompresi; batas waktu upstream lebih panjang daripada deadline handler terpanjang (SDD Bagian 14.7); `/api/v1/events` tanpa buffering bila SSE aktif; `files.<domain>` → `reverse_proxy seaweedfs:8333` (host harus sama dengan `S3_PUBLIC_ENDPOINT` yang ditandatangani) [VERIFIKASI] |
| Timeout berlapis | Node (`keepAliveTimeout` 65 detik, `headersTimeout` 66 detik, `requestTimeout` 120 detik), PostgreSQL (`statement_timeout` 10 detik, `lock_timeout` 5 detik, `idle_in_transaction_session_timeout` 20 detik), Redis (300 ms cache, 1 detik inti) [USULAN]; urutan wajib: batas klien > deadline handler > dependensi (SDD Bagian 14.7) |
| `docker/backup/{pg_dump.sh,rotate.sh}` | Backup Postgres terjadwal + rotasi; salinan volume `/data` SeaweedFS atau sinkronisasi bucket lewat klien S3 (`rclone`); enkripsi sebelum disimpan di luar server; uji restore menyertakan verifikasi acak beberapa objek [VERIFIKASI] |
| `src/worker/jobs/{db-backup-verify,audit-partition-maintenance}.ts` | Verifikasi backup harian; partisi audit bulanan (bila diadopsi) |
| `.github/workflows/deploy.yml` | Build image, jalankan migrasi (`prisma migrate deploy`), deploy |
| `docs/runbook/` | Prosedur: deploy, rollback, restore, rotasi secret (termasuk peringatan rotasi `BETTER_AUTH_SECRET`), jawaban insiden, **prosedur darurat 2FA Creator Web** (`break-glass.md`, siapa berwenang menjalankan skrip `AUTH-8`), menaikkan `STORAGE_QUOTA_MB` |

**Selesai bila:** restore dari backup ke server kosong **sudah dicoba dan berhasil**; deploy dan rollback terdokumentasi dan diuji; `SIGTERM` pada `app` saat ada permintaan berjalan menyelesaikan permintaan itu dan health menjawab `503` sebelum berhenti, tanpa `502` (T-57); `SIGTERM` pada `worker` saat job berjalan membuat job selesai atau kembali ke antrean tanpa ada yang hilang (T-58).

### HRD-4 — Uji beban, UAT, pelatihan, migrasi, dan rilis (L)

| Pekerjaan | Rincian |
| --- | --- |
| Uji beban | Skenario login, daftar aset, pengajuan peminjaman; target dari NFR PRD (mis. k6 [USULAN]). Wajib: beban campuran ekspor `export-large` 10.000 baris bersamaan dengan 50 `GET`/detik, p95 `GET` dalam anggaran dan event loop delay p99 proses `app` ≤ 100 ms (T-52); 20 hash Argon2 serentak dengan maksimal 2 berjalan dan `GET` lain tetap dalam anggaran (T-53); ukur rasio `304` dan `X-Cache: HIT` terhadap target di `06_CACHING_PERFORMANCE.md` Bagian 12 |
| UAT | Bersama Kaprog, Kepala Lab TIK, Staf 1, Staf 2 memakai skenario PRD Bagian 12 |
| Pelatihan | Singkat per peran |
| Migrasi data | Impor aset lewat `INV-4`; pencacahan fisik untuk rekonsiliasi (KPI-05); user lewat undangan, bukan impor password |
| Rilis | Pilot satu lab (mis. Lab TKJ 1 [USULAN]), masa paralel 2–4 minggu, lalu lab lain; rencana rollback |

**Selesai bila:** Definition of Done PRD Bagian 15.4 terpenuhi dan UAT disetujui pemilik produk.

---
## 12. Lampiran

### Lampiran A — Ringkasan package per slice

Hanya paket yang **dipasang pada slice tersebut**. Paket bawaan generator (`next`, `react`, `react-dom`, `typescript`, `tailwindcss`) tidak diulang. Semua dipasang tanpa nomor versi (`pnpm add <nama>`), lalu dikunci lockfile.

| Slice | Runtime (`pnpm add`) | Pengembangan (`pnpm add -D`) |
| --- | --- | --- |
| FND-1 | `server-only`, `client-only` | `prettier`, `prettier-plugin-tailwindcss`, `eslint-plugin-boundaries`, `eslint-plugin-import` |
| FND-2 | `zod`, `@t3-oss/env-nextjs`, `pino` | `pino-pretty` |
| FND-3 | (Docker saja: image `seaweedfs`, `postgres`, `redis`, `mailpit`) | — |
| FND-4 | `next-themes`; shadcn (CLI) membawa `lucide-react`, `clsx`, `tailwind-merge`, `class-variance-authority`, `sonner`, `react-hook-form`, `@hookform/resolvers` | — |
| FND-5 | `@prisma/client`, `@prisma/adapter-pg`, `pg`, `dayjs` | `prisma`, `@types/pg`, `tsx` |
| FND-6 | `@tanstack/react-query` | — |
| FND-7 | — | `vitest`, `@vitejs/plugin-react`, `vite-tsconfig-paths`, `jsdom`, `@testing-library/react`, `@testing-library/jest-dom`, `@playwright/test`, `testcontainers`, `@testcontainers/postgresql`, `@testcontainers/redis` |
| FND-8 | `@sentry/nextjs` (lewat wizard) | — |
| API-1 | — | `@redocly/cli` [VERIFIKASI] |
| NPO-1 | `p-limit` | `eslint-plugin-n`, `eslint-plugin-security` |
| AUTH-1 | `better-auth`, `@node-rs/argon2`, `uuid` | — |
| AUTH-2, AUTH-3, AUTH-4, AUTH-7, AUTH-8 | — | — |
| INFRA-1 | `ioredis`, `@better-auth/redis-storage` [VERIFIKASI], `rate-limiter-flexible` | — |
| INFRA-2 | `nodemailer`, `handlebars`, `html-to-text` | `@types/nodemailer` |
| INFRA-3 | `bullmq` | — (`tsx` sudah ada) |
| AUTH-5 | komponen shadcn: `tabs`, `table`, `badge`, `alert-dialog` | — |
| AUTH-6 | `qrcode.react`; komponen shadcn: `input-otp`, `checkbox`, `dialog` | — |
| LAB-1 | `@tanstack/react-table`, `nuqs` | — |
| LAB-2, USR-1, USR-2, ADT-1, SET-1 | — | — |
| CCH-1 | — (`ioredis` dipasang di `INFRA-1`) | — |
| CCH-2 | `idb-keyval` | — |
| INV-1 | `isomorphic-dompurify` (hanya bila memakai HTML) | — |
| INV-2, INV-3 | (`qrcode.react` sudah ada) | — |
| INV-4 | `exceljs`, `papaparse`, `zustand` | `@types/papaparse` |
| DSH-1 | komponen shadcn `chart` (membawa `recharts`) | — |
| SCH-1 | `react-big-calendar` **atau** paket `@fullcalendar/*` [OPEN] | `@types/react-big-calendar` (opsi A) |
| SCH-2 | `rrule` | — |
| BKG-1, LON-1, LON-2 | — | — |
| STO-1 | `@aws-sdk/client-s3`, `@aws-sdk/s3-request-presigner`, `@aws-sdk/s3-presigned-post`, `file-type`, `sharp` | — |
| CCH-3, WRK-1, RT-1 | — | — |
| DOC-1 | — (ekstensi DB `pg_trgm`) | — |
| RPT-1 | `isomorphic-dompurify` (bila belum), `@marsidev/react-turnstile` (opsional) | — |
| RPT-2 | — | — |
| MON-1 | `systeminformation` | — |
| HRD-1 s.d. HRD-4 | — (alat eksternal: k6, OWASP ZAP, `rclone` untuk salinan bucket bersifat opsional) | `husky`, `lint-staged`, `commitlint` (opsional) |
| Polesan (kapan saja) | `motion` (penerus `framer-motion` [VERIFIKASI]), `usehooks-ts` | — |

Tidak dipasang: tRPC dan `superjson` (jalur baca = REST, ADR-25), Axios, UploadThing, React Email, `helmet`, `cors`, `crypto-js`, QStash/Inngest (adapter opsional), plugin `organization` Better Auth.

### Lampiran B — "Di mana saya membuat ...?" (jalan pintas)

Kolom **Mutasi / Query** memakai istilah SDD: mutasi = Server Action (`src/actions/*-actions.ts`), query = rute REST `GET /api/v1/...` (`src/app/api/v1/<sumber>/route.ts` lewat `defineRoute`; kontrak di `09_openapi.json`). Logika bisnis selalu di `src/services/<domain>/`, komponen di `src/components/<domain>/`, skema Zod di `src/lib/validations/`.

| Fitur PRD | Slice | Halaman (URL) | Mutasi / Query | Folder utama |
| --- | --- | --- | --- | --- |
| F10 Authentication | `AUTH-1` s.d. `AUTH-8` | `/login`, `/forgot-password`, `/reset-password`, `/two-factor`, `/setup-2fa` | `/api/auth/*` (Better Auth lewat `authClient`); prosedur darurat: skrip server-only `scripts/break-glass/reset-creator-2fa.ts` (bukan endpoint) | `src/lib/auth`, `src/services/auth`, `src/components/auth`, `src/app/(auth)`, `scripts/break-glass` |
| F11 Settings & Profile | `AUTH-5`, `AUTH-6`, `SET-1` | `/pengaturan/profil`, `/keamanan`, `/sesi`, `/sistem`, `/preferensi` | Better Auth (`updateUser`, `changePassword`, `twoFactor.*`); `profile-actions.ts`, `settings-actions.ts`; `GET /api/v1/me`, `GET /api/v1/settings` | `src/services/profile`, `src/services/settings`, `src/components/profile`, `src/components/settings` |
| F07 Ruangan | `LAB-1`, `LAB-2` | `/ruangan`, `/ruangan/<id>` | `lab-actions.ts`; `GET /api/v1/labs*` | `src/services/labs`, `src/components/labs`, `src/services/access` |
| F09 Manajemen User (hanya Creator Web) | `USR-1`, `USR-2` | `/pengguna` (tab Aktif dan Dihapus), `/pengguna/<id>`, `/onboarding` | `user-actions.ts` (`inviteUser`, `resendInvite`, `assignLabs`, `reset2fa`, `deleteUser`, `restoreUser`), `setInitialPassword` (`profile-actions.ts`); `authClient.admin.*` (tanpa `removeUser`); `GET /api/v1/users*` | `src/services/users`, `src/components/users` |
| F08 Riwayat Aktivitas | `AUTH-3`, `ADT-1` | `/aktivitas` | `GET /api/v1/audit-logs*` | `src/services/audit`, `src/lib/audit`, `src/components/audit` |
| F02 Inventaris | `INV-1` s.d. `INV-4` | `/inventaris`, `/baru`, `/<id>`, `/kategori`, `/label`, `/impor` | `asset-actions.ts`, `category-actions.ts`; `GET /api/v1/assets*`, `GET /api/v1/asset-categories`; `GET /api/v1/exports/*` | `src/services/inventory`, `src/components/inventory` |
| F01 Dashboard | `DSH-1`, `MON-1` | `/dashboard` | `GET /api/v1/dashboard/summary`, `GET /api/v1/monitoring/*`; `GET /api/v1/health` | `src/services/dashboard`, `src/services/monitoring`, `src/components/dashboard`, `src/components/monitoring` |
| F04 Jadwal | `SCH-1`, `SCH-2` | `/jadwal` | `schedule-actions.ts`; `GET /api/v1/schedules` | `src/services/schedule`, `src/components/schedule` |
| F03 Peminjaman Lab | `BKG-1` | `/peminjaman-lab` (tab Aktif dan Arsip), `/baru`, `/<id>`, `/antrean` | `booking-actions.ts` (termasuk atas nama, `updateBooking`, `completeBooking`); `GET /api/v1/bookings*` | `src/services/lab-booking`, `src/components/lab-booking` |
| F05 Peminjaman Alat | `LON-1`, `LON-2` | `/peminjaman-alat` (tab Aktif dan Arsip), `/baru`, `/<id>` | `loan-actions.ts` (termasuk atas nama, `updateLoan`); `GET /api/v1/loans*` | `src/services/equipment-loan`, `src/components/equipment-loan` |
| F06 Storage & Documents | `STO-1`, `DOC-1` | `/dokumen`, `/dokumen/<id>` | `storage-actions.ts` (kuota `STORAGE_QUOTA_MB`), `document-actions.ts`; `GET /api/v1/storage/usage`, `GET /api/v1/documents*`, `GET /api/v1/files/{object_id}` | `src/lib/storage`, `src/services/storage`, `src/services/documents`, `src/components/documents`, `docker/seaweedfs` |
| F12 Laporan (publik) | `RPT-1` | `/laporan/<kode-lab>`, `/laporan/status` | Route Handler `POST /api/v1/public/reports`, `POST /api/v1/public/reports/status` | `src/services/public-report`, `src/components/public-report`, `src/lib/security` |
| F12 Laporan (pengelola) | `RPT-2` | `/laporan`, `/laporan/<id>` | `report-actions.ts`; `GET /api/v1/reports*` | `src/services/damage-reports`, `src/components/damage-reports` |
| Email dan antrean | `INFRA-2`, `INFRA-3` | — | Fasad `enqueueEmail()` | `src/lib/mail` (termasuk `views/*.hbs`), `src/lib/queue`, `src/worker` |
| Kerangka API, cache, dan worker thread | `API-1`, `NPO-1`, `CCH-1` s.d. `CCH-3`, `WRK-1`, `RT-1` | — | `defineRoute`, `runAction`, `invalidateTags`, `GET /api/v1/events` (opsional) | `src/lib/api`, `src/lib/cache`, `src/lib/observability`, `src/config/{cache,cache-tags,timeouts,concurrency}.ts`, `src/worker/processors`, `docs/openapi.json` |

### Lampiran C — Template checklist satu slice

Salin ke deskripsi PR/issue untuk setiap slice (sesuai Definition of Done PRD Bagian 15.4).

```markdown
## <ID slice> — <nama>

- [ ] Skema Prisma + migrasi (termasuk SQL kustom bila ada) dan seed
- [ ] Skema Zod di `src/lib/validations/<nama>-schema.ts`
- [ ] `services/<domain>/<domain>-repository.ts` menerima `scope` untuk tabel ber-lab
- [ ] `<domain>-service.ts`: aturan bisnis dalam transaksi + `audit.record(tx, ...)`; `<domain>-queries.ts` untuk pembacaan; `index.ts` sebagai pintu masuk
- [ ] Server Action di `src/actions/<entitas>-actions.ts` lewat `runAction` (permission, Zod, `invalidates`, timeout kelas `M_STD`/`M_HEAVY`); rute REST `GET` di `src/app/api/v1/<sumber>/route.ts` lewat `defineRoute` (kelas cache, kelas timeout, dependensi tag) dan terdaftar di OpenAPI (`pnpm openapi:gen`)
- [ ] Hook di `src/hooks/queries/use-<nama>.ts` (+ entri `query-registry.ts`), komponen di `src/components/<domain>`, halaman di `src/app/(dashboard)/...`
- [ ] Menu di `config/navigation.ts` dengan permission
- [ ] Cache tag (`cacheTag`) di `config/cache-tags.ts` dan `invalidateTags` lewat `invalidates` **setelah commit dan sebelum aksi mengembalikan hasil**; matriks tag (T-42) diperbarui
- [ ] Anggaran query endpoint baru (`expectMaxQueries`) dan uji N=5 versus N=50 (T-49); tanpa query di dalam perulangan, I/O sinkron, atau CPU berat di jalur web (NB-01..NB-14)
- [ ] Kelas cache dan kelas timeout ditetapkan; `docs/openapi.json` dibangkitkan ulang dan lint lulus
- [ ] Tes: unit (aturan bisnis), integrasi (otorisasi lintas lab, konkurensi bila relevan, Server Action dipanggil langsung), e2e jalur utama
- [ ] Aturan impor lolos (`pnpm lint`: tidak ada impor lintas layer terlarang)
- [ ] Acceptance criteria PRD terkait lolos
- [ ] Tidak ada error baru di Sentry (staging); log tanpa data sensitif
- [ ] Dokumentasi: ubah PRD/ERD/SDD bila ada keputusan baru; catat keputusan besar di `docs/adr`
```

### Lampiran D — Pemetaan slice ke fitur PRD dan fase PRD

Semua acceptance criteria sebuah fitur harus lolos setelah **seluruh** slice fitur itu selesai.

| Fitur PRD | Acceptance criteria | Slice | Fase PRD (Bagian 15) |
| --- | --- | --- | --- |
| F10 Authentication | AC-F10-01 s.d. 09 | `AUTH-1` s.d. `AUTH-8`, `INFRA-1`, `INFRA-2`, `HRD-1` | 0 (dasar), 4 (penegakan) |
| F08 Riwayat Aktivitas | AC-F08-01 s.d. 04 | `AUTH-3`, `ADT-1` | 0 (inti), 1 |
| F07 Add/Delete Ruangan | AC-F07-01 s.d. 05 | `LAB-1`, `LAB-2` | 1 |
| F09 Manajemen User | AC-F09-01 s.d. 12 | `USR-1`, `USR-2` | 1 |
| F11 Settings & Profile | AC-F11-01 s.d. 04 | `AUTH-5`, `AUTH-6`, `SET-1` | 1 |
| F02 Inventaris Lab | AC-F02-01 s.d. 06 | `INV-1` s.d. `INV-4`, `WRK-1` (ekspor besar) | 1 |
| F01 Dashboard Monitor | AC-F01-01 s.d. 05 | `DSH-1` (inventaris), `MON-1` (server) | 1 dan 3 |
| F04 Jadwal Lab | AC-F04-01 s.d. 05 | `SCH-1`, `SCH-2` | 2 |
| F03 Peminjaman Lab | AC-F03-01 s.d. 09 | `BKG-1` | 2 |
| F05 Peminjaman Alat Lab | AC-F05-01 s.d. 08 | `LON-1`, `LON-2` | 2 dan 3 |
| F06 Storage & Documents | AC-F06-01 s.d. 07 | `STO-1`, `CCH-3`, `DOC-1` | 3 |
| F12 Laporan Kerusakan & Kehilangan | AC-F12-01 s.d. 07 | `RPT-1`, `RPT-2` | 3 |
| NFR kinerja, konkurensi, dan standar API | NFR-PERF-04 s.d. 08, NFR-CON-01, NFR-API-01 s.d. 03 | `API-1`, `NPO-1`, `CCH-1` s.d. `CCH-3`, `WRK-1`, `RT-1` (opsional), `HRD-4` | 0 (kerangka), 1 sampai 3, 4 (uji beban) |

Estimasi kasar PRD Bagian 15 (satu pengembang, sprint 2 minggu [USULAN]): Fase 0 = 2 sprint, MVP = 3, Operasional = 3, Dokumen dan laporan = 2, Hardening = 2. Pada roadmap ini, Fase 0 sampai 3 di atas setara dengan Fase 0 dan MVP PRD (±5 sprint), Fase 4 setara Operasional, Fase 5 setara Dokumen dan laporan, Fase 6 setara Hardening. Slice baru v1.6 (`API-1`, `NPO-1`, `CCH-1` s.d. `CCH-3`, `WRK-1`, `RT-1`) menambah kira-kira 1,5 sprint [USULAN], tersebar di Fase 0, 2, 5, dan 6 (`RT-1` opsional). Estimasi disesuaikan setelah kapasitas tim jelas.

### Lampiran E — Perubahan pada dokumen lain bila Anda mengambil opsi tertentu

| Keputusan | Dokumen yang perlu diperbarui |
| --- | --- |
| Mengadopsi OTP email (`AUTH-7`) | PRD F10 (definisi 2FA dan AC), SDD Bagian 10.1, 10.8, Lampiran E (template `otp`, EM-16 [USULAN]), ERD tidak berubah |
| Mengganti storage (mis. kembali ke MinIO atau memakai Garage) | Hanya `src/lib/storage` (antarmuka `StorageProvider`), `docker/seaweedfs`, variabel `S3_*`; SDD ADR-20 dan Bagian 13.6 |
| Mewajibkan 2FA juga untuk Kaprog di kemudian hari | `TWO_FACTOR_REQUIRED_ROLES` di `src/config/security.ts`; PRD BR-08, FR-F10-07, KPI-11, R15; SDD Bagian 10.1 |
| Mengizinkan Kaprog mengelola ruangan | Keputusan 25 Okt 2026 melarangnya; bila berubah: permission `lab:create/update/archive/delete` pada role `kaprog`, PRD BR-42 dan FR-F07, SDD Lampiran B, T-37 |
| Menambah akun guru (role Peminjam) | Keputusan 29 Okt 2026: tidak ada akun guru; bila berubah: nilai role dan `chk_users_role` (ERD), role baru di `permissions.ts`, kolom pemohon di `lab_bookings`/`equipment_loans`, form dan antrean peminjaman, email ke peminjam, PRD BR-35/BR-36, SDD Bagian 10.2, Lampiran B, ADR-24, T-38 |
| Mengizinkan Kaprog mengelola sebagian user | Keputusan 22 Okt 2026 melarangnya; bila berubah: permission `user:*` pada role `kaprog`, hook `ERR_ADMIN_ENDPOINT_FORBIDDEN`, PRD BR-03 dan BR-41, SDD Bagian 10.4, T-27 |
| Memilih FullCalendar atau react-big-calendar (`SCH-1`) | SDD Bagian 4.3 (menutup [OPEN]), Lampiran H nomor 11 |
| Memakai QStash/Inngest alih-alih BullMQ (`INFRA-3`) | SDD ADR-06; hanya `src/lib/queue` yang berubah (antarmuka `QueueProvider` dipertahankan); butuh server dapat dijangkau publik [OPEN] |
| Mengaktifkan captcha login (`HRD-1`) | SDD Bagian 10.1 (menutup [OPEN]); `TURNSTILE_SECRET_KEY` pada env |
| Server hanya LAN sekolah | `haveIBeenPwned` dimatikan, captcha berbasis internet tidak dipakai, Gmail SMTP memerlukan akses keluar: periksa semua yang bergantung internet (PRD [OPEN]) |
| Menambah notifikasi in-app (Could) | ERD tabel `notifications` sudah ada; tambah slice baru setelah `HRD-4` |
| Mengaktifkan SSE (`RT-1`) | `SSE_ENABLED=true`, Caddyfile tanpa buffering untuk `/api/v1/events`, CSP `connect-src`; SDD Bagian 14.1; `06_CACHING_PERFORMANCE.md` Bagian 8 |
| Mematikan cache Redis | `CACHE_ENABLED=false`: `X-Cache: BYPASS` dan ETag dari hash isi; semua fitur tetap benar, hanya lebih lambat; `06_CACHING_PERFORMANCE.md` Bagian 11 |
| Memakai kembali tRPC untuk RPC internal | Tidak mengubah jalur baca klien (ADR-25); bila dipakai, hanya untuk panggilan tanpa cache HTTP; SDD Bagian 3.4 dan 16 |
| Memindahkan parsing impor ke server (tanpa JavaScript klien) | Job `heavy` baru dengan status job; `INV-4`, SDD Bagian 14.6, `08_CONCURRENCY.md` Bagian 11 |

### Lampiran F — Daftar [VERIFIKASI] yang spesifik untuk roadmap

| No. | Hal yang harus dicek | Slice |
| --- | --- | --- |
| 1 | Flag `create-next-app`, `proxy.ts` (nama ekspor), Cache Components (`'use cache'`, `cacheLife`, `cacheTag`, `updateTag`) pada Next.js terpasang | `FND-1`, `LAB-1` |
| 2 | Pola konfigurasi Prisma terbaru (driver adapter, `prisma.config.ts`, lokasi klien hasil generate) | `FND-5` |
| 3 | Pola `fetch` dengan `cache: 'no-store'` dan `If-None-Match` manual pada klien `apiGet`, serta perilaku cache HTTP browser terhadap `ETag` dan `304` pada versi terpasang | `API-1`, `CCH-2` |
| 4 | Hasil `npx auth@latest generate` untuk adapter Prisma: nama tabel/kolom, pemetaan `@@map` snake_case, tipe ID UUID | `AUTH-1`, `AUTH-2` |
| 5 | `createUser` pada plugin `admin` tanpa password; pengisian field `input: false` (`isSystemOwner`) saat seed | `AUTH-2`, `USR-2` |
| 6 | Apakah `hooks.before/after` berjalan untuk panggilan `auth.api.*` dari server dan bagaimana mengakses sesi aktor di hook | `AUTH-3` |
| 7 | Nama paket dan API penyimpanan sekunder Redis; nama opsi alamat IP; perilaku rate limit saat Redis mati | `INFRA-1` |
| 8 | API Job Scheduler BullMQ (`upsertJobScheduler`), `attempts`/`backoff` | `INFRA-3` |
| 9 | Opsi `twoFactor` (`otpOptions.sendOTP`), `twoFactorClient({ onTwoFactorRedirect })`, perilaku `trustDevice` | `AUTH-6`, `AUTH-7` |
| 10 | Dukungan tipe `uuid` pada `btree_gist` untuk exclusion constraint | `SCH-1` |
| 11 | Presigned POST dengan SeaweedFS (`content-length-range`, `Content-Type`; cadangan presigned PUT + HEAD), CORS bucket, aturan lifecycle, kuota bucket (`s3.bucket.quota`, `s3.bucket.quota.enforce`), format `s3.json`, opsi `-master.volumeSizeLimitMB` dan `-volume.max` | `FND-3`, `STO-1` |
| 12 | Cara membaca metrik host dari dalam kontainer pada `systeminformation` | `MON-1` |
| 13 | Lisensi plugin FullCalendar yang dibutuhkan bila memilih opsi B | `SCH-1` |
| 14 | Server Action: aturan ekspor berkas `'use server'` (hanya fungsi `async`), cara melempar ulang `redirect`/`notFound` (`unstable_rethrow` atau padanannya), dan `updateTag` di dalam action | `FND-6`, `LAB-1` |
| 15 | Server Action sebagai endpoint POST publik: pemeriksaan Origin/Host bawaan, `serverActions.allowedOrigins`, dan `serverActions.bodySizeLimit` (impor berkas) | `FND-6`, `INV-4` |
| 16 | Version skew saat deploy: klien lama memanggil Server Action versi baru; perilaku dan kunci enkripsi ID action | `HRD-3` |
| 17 | Server Action dipakai sebagai `mutationFn` TanStack Query (bila diinginkan untuk state loading terpusat) | `FND-6` |
| 18 | Penulisan field `deletedAt`/`restoredAt` (`input: false`) dari panggilan server, kompatibilitas `setPassword` setelah hash password dikosongkan pada pemulihan, dan blokir login user dihapus | `USR-1`, `USR-2` |
| 19 | Perilaku `twoFactor` pada jalur `/magic-link/verify` (apakah menantang 2FA untuk peran yang mengaktifkannya) | `AUTH-6`, `USR-2` |
| 20 | Skrip break-glass menulis tabel auth lewat Prisma (pengecualian terdokumentasi) dan format argumen CLI | `AUTH-8` |
| 21 | `updateTag`, `revalidateTag(tag, { expire: 0 })`, `cacheHandlers`, dan profil `cacheLife` kustom pada Next.js terpasang | `API-1`, `CCH-1` |
| 22 | Opsi `useWorkerThreads` dan pemroses *sandboxed* BullMQ; build pemroses ke `dist/worker/processors` | `WRK-1` |
| 23 | `relationLoadStrategy: 'join'` dan penghitung query Prisma (`$extends` atau event `query`) pada versi terpasang | `NPO-1`, `INV-1` |
| 24 | Pembangkit OpenAPI (`z.toJSONSchema` Zod terpasang atau `@asteasolutions/zod-to-openapi`) dan lint Redocly; **validator resmi belum dijalankan pada paket dokumen ini** | `API-1` |
| 25 | `Clear-Site-Data` pada logout, `BroadcastChannel`, dan IndexedDB pada mode privat browser | `CCH-2` |
| 26 | Caddy: tanpa buffering untuk SSE dan batas waktu upstream | `RT-1`, `HRD-3` |
| 27 | Ambang `307` untuk berkas besar ke presigned GET dan interaksi `next/image` dengan `/api/v1/files/*` | `CCH-3` |
| 28 | Better Auth `advanced.cookiePrefix: 'simlab'` dan nama kuki `__Secure-simlab.*` yang tercantum di `09_openapi.json` | `AUTH-1` |

### Lampiran G — Ringkasan

| Ukuran | Jumlah |
| --- | --- |
| Slice | 51 (`FND` 8, `INFRA` 3, `AUTH` 8, `LAB` 2, `USR` 2, `ADT` 1, `SET` 1, `INV` 4, `DSH` 1, `SCH` 2, `BKG` 1, `LON` 2, `STO` 1, `DOC` 1, `RPT` 2, `MON` 1, `HRD` 4, `API` 1, `NPO` 1, `CCH` 3, `WRK` 1, `RT` 1) |
| Diagram Mermaid | 19 diagram `flowchart` (sudah diperiksa sintaksnya dengan skrip, belum dirender) |
| Urutan paling kecil menuju sistem yang berguna | `FND-1..7` → `API-1` → `AUTH-1..3` → `LAB-1..2` → `CCH-1` → `INV-1` → `DSH-1` (inventaris per lab dengan login dan hak akses) |
