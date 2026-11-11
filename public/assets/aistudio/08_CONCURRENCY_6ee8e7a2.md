# Concurrency & Non-Blocking — Aturan Kode Blocking, Worker Thread, dan Event Loop

## SIMLAB TKJ: Panel Administrator Manajemen Laboratorium TKJ

| Atribut | Nilai |
| --- | --- |
| Produk | SIMLAB TKJ, SMK Muhammadiyah 2 Cileungsi |
| Versi dokumen | 1.7 (nomor versi paket, sama di semua dokumen; dokumen baru sejak v1.6, isi tidak berubah selain nomor versi dan tanggal pada v1.7) |
| Tanggal | 5 November 2026 |
| Dokumen terkait | `03_SDD.md` (Bagian 3, 5.4, 13, 14; ADR-28), `06_CACHING_PERFORMANCE.md`, `07_API_STANDARD.md` (timeout), `05_ROADMAP.md` (slice `NPO-1`, `WRK-1`) |
| Permintaan asal | Pemilik produk, 31 Okt 2026: Node.js memakai event loop single-thread, sehingga worker perlu multi-threading bila memungkinkan agar tidak menghambat program utama, disertai aturan yang jelas tentang kode non-blocking dan blocking |

**Konvensi label**: **[ASUMSI]**, **[VERIFIKASI]**, **[OPSIONAL]**, **[USULAN]**. Angka adalah titik awal dan **harus diukur** pada server sekolah sebenarnya.

## Daftar Isi

1. Model eksekusi Node.js yang relevan
2. Definisi blocking dan non-blocking
3. Anggaran event loop
4. Aturan kode: dilarang, dibatasi, dan dianjurkan
5. Di mana menjalankan apa (pohon keputusan)
6. Multi-threading dan multi-proses
7. Pengamatan event loop
8. Penegakan otomatis (ESLint, tes, CI) dan daftar periksa review
9. Shutdown yang rapi dan skala
10. Kasus-kasus SIMLAB
11. Keputusan dan hal yang perlu dikonfirmasi

---

## 1. Model eksekusi Node.js yang relevan

| Komponen | Fakta | Akibat bagi SIMLAB |
| --- | --- | --- |
| **Thread JavaScript utama** | Satu thread menjalankan seluruh JavaScript proses: semua permintaan HTTP, Server Component, Server Action, dan callback. Satu operasi sinkron yang lama menahan **semua** pengguna | Satu ekspor besar atau regex jahat dapat membekukan seluruh aplikasi |
| **Event loop** | Menjadwalkan callback saat I/O selesai; `await` pada I/O **tidak** memblokir thread (thread melayani permintaan lain selama menunggu) | Kode I/O-bound (database, Redis, HTTP, storage) aman; yang berbahaya adalah **CPU-bound** |
| **Threadpool libuv** | Empat thread bawaan (`UV_THREADPOOL_SIZE`, hingga 1024) menjalankan `fs`, `dns.lookup`, `crypto` tertentu (pbkdf2, scrypt, randomBytes), `zlib`, dan tugas asinkron modul native | Hash Argon2 (modul native asinkron), `sharp`, kompresi, dan operasi berkas **berebut** thread yang sama; terlalu banyak memperlambat DNS dan berkas |
| **Worker threads** (`node:worker_threads`) | Thread JavaScript tambahan dengan heap dan event loop sendiri; berkomunikasi lewat pesan (structured clone) atau `SharedArrayBuffer` | Cara menjalankan CPU berat tanpa menahan thread utama dalam **satu proses** |
| **Proses terpisah** | Kontainer `app` (web) dan `worker` (BullMQ) sudah proses berbeda dengan event loop berbeda | Pekerjaan latar tidak pernah berebut thread utama dengan permintaan web |

Kesalahpahaman umum yang dicegah dokumen ini: `async function` atau `Promise` **tidak** memindahkan CPU ke thread lain. Fungsi `async` yang melakukan perulangan 500.000 iterasi tetap menahan event loop sampai selesai. Hanya I/O yang benar-benar asinkron (atau pekerjaan yang dijalankan di thread/proses lain) yang tidak memblokir.

---

## 2. Definisi blocking dan non-blocking

| Istilah | Definisi pada dokumen ini | Contoh |
| --- | --- | --- |
| **Non-blocking** | Kode yang tidak menahan thread utama lebih dari anggaran (Bagian 3): menunggu I/O dengan `await`, atau CPU sangat singkat | `await prisma.asset.findMany(...)`, `await redis.get(...)`, `pipeline(stream, ...)`, pembentukan DTO untuk 50 baris |
| **Blocking** | Kode yang menahan thread utama melebihi anggaran: API `*Sync`, perulangan CPU besar, parsing/serialisasi data besar, regex dengan backtracking berat | `readFileSync`, `execSync`, `JSON.parse` 20 MB, menyortir 200.000 baris, membuat XLSX 20.000 baris, `while` menunggu kondisi |
| **I/O-bound** | Waktu habis menunggu sistem lain | Query SQL, Redis, S3, SMTP |
| **CPU-bound** | Waktu habis menghitung di CPU | Hash, kompresi, parsing XLSX, render PDF, transformasi besar |
| **Long task** | Satu langkah sinkron > 50 ms (istilah yang sama dengan di browser) | Pelanggaran anggaran |

---

## 3. Anggaran event loop

| Ukuran | Batas [USULAN] | Tindakan bila terlampaui |
| --- | --- | --- |
| Satu langkah CPU sinkron di proses web | ≤ **20 ms** | Boleh |
| Langkah CPU **20–50 ms** | Pecah menjadi batch dan beri jeda (`await setImmediate()` dari `node:timers/promises`) | Wajib diperbaiki di review |
| Langkah CPU **> 50 ms** | **Dilarang** di proses web | Pindahkan ke worker thread/job (Bagian 5) |
| Event loop delay p99 (diukur) | ≤ **100 ms**; peringatan bila > 100 ms tiga interval berturut-turut; error bila > 500 ms | Selidiki dengan profil; Bagian 7 |
| Ukuran payload JSON yang diurai/dibuat sinkron | ≤ **1 MB** | Lebih besar: stream, batasi, atau pindahkan |
| Konkurensi pekerjaan native (Argon2, `sharp`) | Dibatasi semaphore (Bagian 4.2) | Antre, jangan ditumpuk |

---

## 4. Aturan kode

### 4.1 Dilarang di proses web (jalur permintaan, Server Component, Server Action)

| ID | Dilarang | Gantinya |
| --- | --- | --- |
| NB-01 | API sinkron: `fs.*Sync`, `child_process.*Sync`/`execSync`, `crypto.pbkdf2Sync`/`scryptSync`/`randomFillSync` besar, `zlib.*Sync` | Versi asinkron (`fs/promises`, `crypto.promises`, `zlib` stream) atau worker. **Pengecualian**: pemuatan sekali saat start (`instrumentation.ts`, `config/`, skrip `scripts/`) |
| NB-02 | Perulangan atau transformasi CPU atas koleksi besar (> 5.000 elemen) tanpa jeda | Kerjakan di SQL (`GROUP BY`, `ORDER BY`), pecah per batch dengan `setImmediate`, atau job |
| NB-03 | `JSON.parse`/`JSON.stringify` payload > 1 MB; membaca seluruh berkas besar ke memori | Stream (NDJSON/CSV), batasi ukuran (413), atau worker |
| NB-04 | Regex dengan backtracking berpotensi katastrofik (ReDoS) atas input pengguna | Batasi panjang input lewat Zod (`max`), pola sederhana, atau pencocokan manual; lint `detect-unsafe-regex` |
| NB-05 | Membuat/mengurai XLSX, CSV besar, PDF, atau gambar secara sinkron/dalam proses web untuk volume besar | Ekspor ≤ 5.000 baris: **stream** per batch; di atasnya job `export-large` di worker thread (Bagian 6). Impor: parsing di **Web Worker browser**; server hanya memvalidasi |
| NB-06 | Hash password murni-JavaScript (`bcryptjs`, `argon2-browser`) | Argon2id native asinkron (`@node-rs/argon2`/`argon2`) di belakang semaphore |
| NB-07 | `await` di dalam perulangan atas query (N+1) | `include`/`IN` + `Map` (dokumen 06 Bagian 10) |
| NB-08 | `Promise.all` tanpa batas atas ribuan item (menghabiskan koneksi dan memori) | `p-limit` (5–10 serentak) atau batch |
| NB-09 | *Busy-wait* atau polling rapat (`while (!ready)`, `setInterval` < 1 detik untuk pekerjaan berat) | Event/`await`, penjadwal job |
| NB-10 | Mengumpulkan seluruh hasil ekspor/unggah di memori (`Buffer.concat` besar) | `stream.pipeline` dengan *backpressure* |
| NB-11 | Memanggil layanan eksternal tanpa timeout (SMTP, HIBP, captcha, S3) | Timeout per dependensi (dokumen 07 Bagian 8.2) |
| NB-12 | Membuat `Worker` thread baru per permintaan di proses web | Dilarang; thread hanya di proses worker (Bagian 6) |
| NB-13 | Melakukan hashing berkas penuh (`createHash` atas berkas besar) di proses web | Dihitung worker; ETag berkas memakai `obj-{id}` sampai checksum tersedia |
| NB-14 | Mengimpor pustaka CPU-berat (`exceljs`, `xlsx`, `sharp` untuk batch) ke jalur web di luar modul yang ditetapkan | ESLint membatasi lokasi impor (Bagian 8.1) |

### 4.2 Diperbolehkan dengan batas

| Operasi | Syarat |
| --- | --- |
| Hash Argon2id (login, set/ubah password) | Asinkron native; **semaphore 2** (memori 19 MiB × 2); rate limit login 5/15 menit; `UV_THREADPOOL_SIZE` dinaikkan ke 8 [USULAN] agar `fs`/DNS tidak kelaparan |
| `sharp` (thumbnail, buang EXIF) saat konfirmasi unggah | `sharp.concurrency(2)` dan semaphore 2; `sharp.cache({ memory: 50 })`; gambar ≤ 5 MB; gambar besar/banyak ⇒ job |
| Validasi Zod atas baris impor | Maks 2.000 baris, diproses per batch 500 dengan `await setImmediate()` di antaranya |
| Ekspor CSV/XLSX ≤ 5.000 baris | Stream dengan kursor keyset batch 1.000; tidak ada penumpukan memori; kelas `EXPORT` |
| Pembentukan DTO, pemetaan hasil query ≤ 100 baris | Boleh (di bawah 1 ms per baris) |
| Render template Handlebars (email) | Template dikompilasi sekali dan di-cache; render dilakukan di **worker** (job `send-email`), bukan di web |
| Ekspansi RRULE untuk seri jadwal | Batas jumlah sesi (`RECURRENCE_TOO_LONG`, maks 200 sesi per seri [USULAN]); kelas `M_HEAVY` |
| Pembangkitan QR SVG untuk satu aset | Boleh (kecil); PNG lewat `sharp` dengan semaphore |
| `crypto.randomUUID()`, HMAC, SHA-256 string pendek | Boleh |

### 4.3 Dianjurkan (pola non-blocking)

| Pola | Contoh |
| --- | --- |
| I/O asinkron dengan timeout | `await withDeadline(ctx, () => prisma...)`, `AbortSignal.timeout()` pada `fetch` |
| Aliran data dengan backpressure | `await pipeline(rowsStream, csvStringifier, res)` |
| Pecah pekerjaan CPU | `for (const batch of chunk(rows, 500)) { process(batch); await setImmediate(); }` |
| Pekerjaan paralel terbatas | `pLimit(5)` untuk I/O independen |
| Memindahkan CPU berat | BullMQ job di thread terisolasi (Bagian 6.2) atau Web Worker browser (Bagian 6.4) |
| Menghindari kerja ulang | Cache (dokumen 06), `304`, memoization fungsi murni |

### 4.4 Contoh pola

```ts
// BLOCKING: menahan event loop selama seluruh perulangan (walaupun fungsi ini 'async')
export async function exportAssets(labId: string) {
  const rows = await prisma.asset.findMany({ where: { labId } });          // bisa puluhan ribu baris
  const sheet = buildWorkbookSync(rows);                                    // CPU berat
  return sheet.toBuffer();                                                  // seluruh berkas di memori
}

// NON-BLOCKING: stream per batch + jeda; hasil besar dikerjakan job di thread terisolasi
export async function exportAssetsCsv(labId: string, res: Writable, signal: AbortSignal) {
  const csv = stringify({ header: true, columns: ASSET_COLUMNS });
  csv.pipe(res);
  let cursor: string | undefined;
  for (;;) {
    const batch = await prisma.asset.findMany({ where: { labId }, take: 1000, ...(cursor ? { skip: 1, cursor: { id: cursor } } : {}), orderBy: { id: 'asc' } });
    if (batch.length === 0) break;
    for (const r of batch) if (!csv.write(toCsvRow(r))) await once(csv, 'drain');   // backpressure
    cursor = batch.at(-1)!.id;
    signal.throwIfAborted();
    await setImmediate();                                                            // beri kesempatan permintaan lain
  }
  csv.end();
}
```

```ts
// Semaphore sederhana untuk pekerjaan native yang memakai threadpool libuv
const argonSlots = new Semaphore(2);
export async function hashPassword(pw: string) {
  return argonSlots.run(() => argon2.hash(pw, ARGON2_PARAMS));   // antre bila sudah 2 yang berjalan
}
```

---

## 5. Di mana menjalankan apa (pohon keputusan)

```mermaid
flowchart TD
  A["Pekerjaan baru"] --> B{"Hanya menunggu I/O? (DB, Redis, HTTP, storage)"}
  B -- "ya" --> C["async/await di proses web dengan timeout"]
  B -- "tidak, ada CPU" --> D{"CPU sinkron <= 20 ms per langkah dan data <= 1 MB?"}
  D -- "ya" --> C
  D -- "tidak" --> E{"Hasil dibutuhkan pengguna secara interaktif sekarang?"}
  E -- "tidak" --> F["Job BullMQ di worker: antrean heavy (thread terisolasi) atau system/mail"]
  E -- "ya" --> G{"CPU dilakukan di sisi klien?"}
  G -- "ya (mis. parsing impor)" --> H["Web Worker di browser"]
  G -- "tidak" --> I{"Dapat dipecah per batch < 20 ms?"}
  I -- "ya" --> J["Stream atau batch + jeda setImmediate di web"]
  I -- "tidak" --> K["Job heavy dengan status job (202 dan polling)"]
```

| Pekerjaan | Tempat | Alasan |
| --- | --- | --- |
| Query/Redis/S3 | Web (async) | I/O murni |
| Hash Argon2 | Web, native async + semaphore | Dikerjakan thread libuv, bukan thread JavaScript; dibatasi |
| Thumbnail gambar | Web, `sharp` async + semaphore (kecil) / job (banyak) | `sharp` memakai threadpool libuv/libvips |
| Parsing berkas impor (XLSX/CSV) | **Web Worker browser** | CPU berat dipindah ke perangkat pengguna |
| Validasi baris impor | Web, batch 500 + jeda | Zod kecil per baris |
| Ekspor ≤ 5.000 baris | Web, stream | Memori konstan |
| Ekspor XLSX > 5.000 baris | **Job `export-large` (worker thread)** | CPU berat |
| Render email, kirim SMTP | Worker (`mail`) | I/O + render template |
| Metrik server (`systeminformation`) | Worker (`system`) | Memanggil perintah/baca `/proc` |
| Pengingat, kedaluwarsa, partisi, backup check | Worker (`system`/`mail`) | Terjadwal |
| Hash checksum berkas | Worker | Membaca berkas penuh |

---

## 6. Multi-threading dan multi-proses

### 6.1 Lapisan isolasi (dari terluas ke tersempit)

| Lapisan | Mekanisme | Melindungi |
| --- | --- | --- |
| **Proses terpisah** | Kontainer `app` (web) dan `worker` (BullMQ), masing-masing event loop sendiri | Web dari semua pekerjaan latar |
| **Thread terisolasi di worker** | Sandboxed processor BullMQ dengan `useWorkerThreads: true` untuk antrean `heavy` | Event loop worker (perpanjangan *lock*, deteksi macet) dari job CPU berat |
| **Web Worker browser** | `new Worker(new URL('./import-parser.worker.ts', import.meta.url))` | Server dari parsing impor dan UI dari pembekuan |
| **Replika** | Lebih dari satu kontainer `app` di belakang Caddy (SDD 14.5) | Kapasitas dan ketahanan; tiap replika punya event loop sendiri |

### 6.2 Antrean dan pekerja

| Antrean | Isi | Mode eksekusi | Konkurensi [USULAN] |
| --- | --- | --- | --- |
| `mail` | `send-email`, `loan-reminders` | Dalam proses worker (I/O + render kecil) | 5 |
| `system` | `collect-server-metrics`, `booking-*`, `schedule-extend-horizon`, `cleanup-expired`, `storage-usage-check`, `audit-partition-maintenance`, `db-backup-verify` | Dalam proses worker (I/O) | 2 |
| **`heavy`** | `export-large` (dan job CPU berat lain di masa depan) | **Sandboxed processor, thread terisolasi** (`useWorkerThreads: true`) | `min(2, jumlah core − 1)` |

```ts
// src/worker/index.ts (pola)
new Worker('mail',   mailProcessor,   { connection: coreRedis, concurrency: 5 });
new Worker('system', systemProcessor, { connection: coreRedis, concurrency: 2 });
new Worker('heavy',  path.join(__dirname, 'processors/heavy.js'), {      // berkas JS hasil build, bukan fungsi
  connection: coreRedis,
  concurrency: Math.min(2, Math.max(1, os.availableParallelism() - 1)),
  useWorkerThreads: true,                                               // thread terisolasi; bukan proses anak [VERIFIKASI nama opsi di versi terpasang]
});
```

Aturan thread (processor `heavy`):

1. Thread menerima **parameter job** berupa data polos (ID, filter); tidak berbagi objek, koneksi, atau Prisma client dengan thread lain.
2. Bila perlu membaca database, thread membuat **client sendiri** dengan pool kecil (1–2 koneksi) dan menutupnya di akhir job; jumlah koneksi total worker dihitung dalam anggaran koneksi PostgreSQL [ASUMSI].
3. Hasil ditulis ke storage (multipart, objek `EXPORT`, 24 jam) dan job mengembalikan `{ objectId }`; tidak ada data besar yang dikirim lewat pesan.
4. Batas memori thread: `resourceLimits.maxOldGenerationSizeMb` (mis. 512) agar satu job tidak menjatuhkan seluruh worker [VERIFIKASI].
5. **Timeout dan pembatalan kooperatif**: `withJobTimeout(ms)` (batas pada `JOB_TIMEOUTS`) menyalakan `AbortSignal` yang diperiksa tiap batch; BullMQ tidak memiliki timeout per job bawaan [VERIFIKASI].
6. Job idempoten: `jobId` deterministik (`export:{userId}:{hash filter}`) mencegah dua ekspor identik serentak.
7. Pekerjaan ke thread hanya untuk **komputasi/penyusunan berkas**; I/O jaringan tetap asinkron.
8. Processor harus berupa **berkas JavaScript hasil build** (tsup/esbuild) di `dist/worker/processors/*.js` [VERIFIKASI keperluan di versi BullMQ terpasang].

### 6.3 Alur ekspor besar

```mermaid
sequenceDiagram
    autonumber
    participant UI as Browser
    participant API as GET /api/v1/exports/assets
    participant Q as Antrean heavy (redis-core)
    participant W as Thread terisolasi (worker)
    participant DB as PostgreSQL
    participant S as Storage (EXPORT)
    UI->>API: ekspor XLSX 12.000 baris
    API->>API: guard, rate limit 10/jam, hitung perkiraan baris
    API->>Q: tambah job export-large dengan jobId deterministik
    API-->>UI: 202 Accepted + Location ke status job
    Q->>W: ambil job
    W->>DB: baca kursor keyset batch 1000 (client sendiri)
    W->>S: tulis XLSX streaming (multipart)
    W-->>Q: selesai dengan objectId
    UI->>API: GET /exports/jobs/{jobId} (polling berjarak 3 detik)
    API-->>UI: 200 status DONE + downloadUrl (/api/v1/files/{objectId})
```

### 6.4 Pekerjaan CPU di browser (Web Worker)

Parsing berkas impor aset (CSV/XLSX, ≤ 2.000 baris) dilakukan di **Web Worker** di browser: UI tidak membeku dan server tidak menanggung CPU parsing. Worker mengirim baris terstruktur ke thread utama; server memvalidasi ulang seluruh baris (tidak mempercayai klien) dan menerapkannya dalam satu transaksi. Pola `new Worker(new URL(..., import.meta.url), { type: 'module' })` didukung bundler Next.js/Turbopack [VERIFIKASI]. Pustaka parsing (`papaparse`, `xlsx`) hanya dimuat di Worker lewat `import()` dinamis sehingga tidak masuk bundel halaman lain.

### 6.5 Alokasi sumber daya

| Item | Titik awal [USULAN] | Catatan |
| --- | --- | --- |
| `app` | 1 replika; `--max-old-space-size` ≈ 70% batas memori kontainer | Naikkan replika sebelum menaikkan memori |
| `worker` | 1 kontainer; thread `heavy` ≤ core − 1 | Satu core selalu tersisa untuk event loop worker |
| `UV_THREADPOOL_SIZE` | 8 di `app` dan `worker` | Argon2 (2) + `sharp` (2) + `fs`/DNS/zlib |
| Pool Prisma | `app`: 10 koneksi; `worker`: 5; thread `heavy`: 1–2 per job | Total < `max_connections` PostgreSQL dikurangi cadangan administrasi |
| Redis | Dua instance (dokumen 06 Bagian 6.1) | BullMQ memakai koneksi terpisah tanpa `commandTimeout` |

---

## 7. Pengamatan event loop

| Pengukuran | Cara | Keluaran |
| --- | --- | --- |
| Event loop delay | `perf_hooks.monitorEventLoopDelay({ resolution: 20 })`; baca p50/p99/max tiap 10 detik, lalu `reset()` | Log pino level `info`; metrik; `GET /health/details` (`eventLoop.p99Ms`) |
| Event loop utilization | `performance.eventLoopUtilization()` (selisih antar interval) | `eventLoop.utilization` pada health rinci |
| Peringatan | p99 > 100 ms tiga interval berturut-turut ⇒ `warn` + Sentry breadcrumb; p99 > 500 ms ⇒ `error` + Sentry event | Alarm Uptime Kuma/email (EM-12) |
| Query lambat | Prisma `$on('query')` bila durasi > 200 ms ⇒ log `warn` dengan sidik jari SQL | Menemukan N+1 dan indeks hilang |
| Profil sesuai kebutuhan | `node --cpu-prof` pada staging; hasil dianalisis di Chrome DevTools | Menemukan fungsi yang memblokir |
| Antrean | BullMQ: jumlah `waiting`/`active`/`failed` per antrean ke health rinci dan dashboard monitor | Job macet terlihat |

Contoh pemantau (kontrak):

```ts
// src/lib/observability/event-loop.ts (pola)
import { monitorEventLoopDelay, performance } from 'node:perf_hooks';
const h = monitorEventLoopDelay({ resolution: 20 }); h.enable();
let last = performance.eventLoopUtilization();
setInterval(() => {
  const now = performance.eventLoopUtilization();
  const util = performance.eventLoopUtilization(now, last).utilization; last = now;
  const p99 = h.percentile(99) / 1e6;                                  // ns → ms
  state.set({ p50Ms: h.percentile(50) / 1e6, p99Ms: p99, maxMs: h.max / 1e6, utilization: util });
  if (p99 > 500) logger.error({ p99 }, 'event loop sangat lambat'); else if (p99 > 100) logger.warn({ p99 }, 'event loop lambat');
  h.reset();
}, 10_000).unref();
```

---

## 8. Penegakan otomatis dan daftar periksa review

### 8.1 ESLint (kerangka; nama plugin dan opsi dicek ke versi terpasang [VERIFIKASI])

| Aturan | Tujuan | Pengecualian |
| --- | --- | --- |
| `n/no-sync` (`eslint-plugin-n`) | Larang API `*Sync` (NB-01) | `src/instrumentation.ts`, `src/config/**`, `scripts/**`, `prisma/seed.ts` |
| `no-restricted-imports` | Larang `child_process`, `node:worker_threads` di luar `src/worker/**` (NB-12); larang `exceljs`, `xlsx` di luar `src/worker/**` dan `src/lib/export/**` (NB-14); larang `updateTag`/`revalidateTag` di luar `src/lib/cache/**` | — |
| `security/detect-unsafe-regex` (`eslint-plugin-security`) | ReDoS (NB-04) | — |
| `@typescript-eslint/no-floating-promises` | Promise yang lepas (galat tak tertangkap) | — |
| `no-await-in-loop` (warn) | N+1 dan serialisasi tak sengaja (NB-07) | Perulangan batch dengan komentar `// batch-seq: alasan` |
| `boundaries/element-types` | Matriks impor antar-layer (SDD 5.4) | — |
| Aturan kustom `simlab/no-prisma-in-loop` | Larang pemanggilan `prisma.*`/repository di dalam callback `map/forEach/for` atas hasil query (Q-01) | — |

### 8.2 Tes dan CI

| Tes | Isi |
| --- | --- |
| **T-52** | Beban campuran: ekspor `export-large` 10.000 baris berjalan **bersamaan** dengan 50 GET/detik; p95 GET tetap dalam anggaran dan event loop delay p99 proses `app` ≤ 100 ms |
| **T-53** | Panggilan hash Argon2 serentak 20: paling banyak 2 berjalan; GET lain tidak melambat melewati anggaran |
| **T-54** | Impor 2.000 baris: event loop delay p99 ≤ 100 ms selama validasi (batch + `setImmediate`) |
| **T-55** | Job `export-large` melewati batas waktu: dibatalkan, retry/gagal tercatat, tidak ada berkas yatim |
| **T-56** | ESLint: berkas sampel dengan `readFileSync`, `child_process`, `await` di perulangan harus gagal lint |
| **T-57** | `SIGTERM` pada `app` saat ada permintaan berjalan: permintaan selesai, health `503` sebelum berhenti, tidak ada 502 pada klien yang terhubung |
| **T-58** | `SIGTERM` pada `worker` saat job berjalan: job selesai atau dikembalikan ke antrean; tidak ada job hilang |
| CI | Skrip pemindaian sederhana menolak `*Sync` baru di `src/**` di luar pengecualian |

### 8.3 Daftar periksa review kode (centang untuk setiap PR yang menyentuh jalur permintaan)

| No. | Pertanyaan |
| --- | --- |
| 1 | Adakah API `*Sync`, perulangan besar, atau parse/stringify > 1 MB di jalur permintaan? |
| 2 | Pekerjaan CPU > 50 ms sudah dipindah ke job/thread/Web Worker? |
| 3 | Adakah query dalam perulangan (N+1)? Anggaran query diuji? |
| 4 | Semua I/O punya timeout dan `AbortSignal` diteruskan? |
| 5 | `Promise.all` atas koleksi dinamis dibatasi `p-limit`? |
| 6 | Data besar dialirkan (stream) dengan *backpressure*, bukan ditumpuk di memori? |
| 7 | Pekerjaan native (Argon2, `sharp`) lewat semaphore? |
| 8 | Efek samping (email, job) dilakukan setelah commit? |
| 9 | Regex pada input pengguna aman dan input dibatasi panjangnya? |
| 10 | Job baru idempoten, punya timeout, dan tercatat di katalog job? |

---

## 9. Shutdown yang rapi dan skala

### 9.1 Shutdown

| Komponen | Urutan |
| --- | --- |
| `app` | `SIGTERM` ⇒ tandai tidak sehat (`/health` 503 agar Caddy berhenti mengarahkan) ⇒ tunggu 5 detik ⇒ hentikan menerima koneksi baru dan tunggu permintaan berjalan (maks 20 detik) ⇒ tutup Redis dan Prisma ⇒ keluar. `stop_grace_period: 30s` di Compose [VERIFIKASI penanganan sinyal pada server standalone Next.js] |
| `worker` | `SIGTERM` ⇒ `worker.close()` (tunggu job aktif selesai, tidak mengambil job baru) ⇒ tutup koneksi ⇒ keluar; job yang melebihi batas dikembalikan ke antrean (aman karena idempoten) |
| Pemantau | `docker stop` memakai `stop_grace_period`; setelah itu `SIGKILL` |

### 9.2 Jalur skala

| Gejala | Tindakan |
| --- | --- |
| Event loop delay p99 naik tetapi CPU container belum penuh | Cari kode blocking (profil), pindahkan ke job/thread |
| CPU `app` mendekati batas | Tambah replika `app` (stateless) di belakang Caddy; cache Next.js bersama lewat `cacheHandlers` Redis (dokumen 06 Bagian 7.4) |
| Antrean `heavy` menumpuk | Naikkan konkurensi (≤ core − 1) atau tambah kontainer `worker` |
| Koneksi PostgreSQL habis | Turunkan pool per proses atau pasang PgBouncer [OPSIONAL] |

---

## 10. Kasus-kasus SIMLAB

| Kasus | Sifat | Penanganan |
| --- | --- | --- |
| Login (Argon2id, HIBP) | CPU native + I/O | Argon2 native async di belakang semaphore 2; HIBP timeout 2 detik fail-open; rate limit 5/15 menit |
| Unggah dokumen | I/O (presigned POST langsung ke storage) | Aplikasi tidak menyentuh byte berkas; `confirmUpload` hanya `HEAD` + baca 4 KB pertama (magic bytes) |
| Foto aset/laporan | CPU (gambar kecil) | `sharp` async, semaphore 2, ≤ 5 MB, buang EXIF |
| Impor aset | CPU parsing | Web Worker di browser; validasi server per batch 500; satu transaksi `M_HEAVY` |
| Ekspor CSV | I/O + CPU ringan | Stream kursor; `EXPORT` |
| Ekspor XLSX > 5.000 baris | CPU berat | Job `heavy` di thread terisolasi; 202 + polling |
| Dashboard | Agregat | SQL `GROUP BY`, 6 query tetap; cache Redis 30 detik |
| Daftar audit | Data besar | Keyset `limit 100`; kolom `before_data/after_data` tidak diambil pada daftar |
| Jadwal berulang | CPU kecil (RRULE) | Batas 200 sesi per seri; insert batch dalam satu transaksi |
| Email | I/O + render | Worker `mail`; template Handlebars dikompilasi sekali |
| Metrik server | I/O native | Worker `system`; hasil ke Redis; web hanya membaca |
| QR aset | CPU kecil | SVG langsung; PNG via `sharp` + semaphore |
| Pembersihan, pengingat | Terjadwal | Worker `system`/`mail` |

---

## 11. Keputusan dan hal yang perlu dikonfirmasi

| No. | Keputusan / asumsi | Dampak bila berbeda |
| --- | --- | --- |
| 1 | Multi-threading ditempatkan di **proses worker** (sandbox BullMQ `useWorkerThreads`), bukan di proses web (ADR-28) | Menambah thread di web memperumit memori dan *shutdown* tanpa manfaat berarti pada skala sekolah |
| 2 | Parsing impor di **browser** (Web Worker) **[ASUMSI]** | Bila ingin impor tanpa JavaScript klien, pindahkan ke job `heavy` (menambah status job) |
| 3 | Ambang 20/50 ms, event loop p99 100 ms, semaphore 2, konkurensi `heavy` ≤ core − 1 **[USULAN]** | Ukur pada server sekolah; ubah di `src/config/concurrency.ts` |
| 4 | `UV_THREADPOOL_SIZE=8` **[USULAN]** | Naikkan bila `sharp`/`fs` bersaing dengan Argon2 |
| 5 | Pustaka tambahan: `p-limit`, `eslint-plugin-n`, `eslint-plugin-security` (+ aturan kustom kecil) | Tanpa itu penegakan bergantung pada review manual |
| 6 | Thread boleh memiliki Prisma client sendiri (pool 1–2) **[ASUMSI]** | Alternatif "thread komputasi murni" (data dikirim lewat pesan) lebih ketat tetapi lebih rumit |
| 7 | Pengecualian `*Sync` hanya saat boot dan skrip | Menambah pengecualian harus lewat review |

**Daftar [VERIFIKASI] khusus dokumen ini**: (a) opsi `useWorkerThreads` dan persyaratan berkas processor pada BullMQ terpasang; (b) BullMQ tidak memiliki timeout per job bawaan; (c) perilaku `@node-rs/argon2`/`argon2` terhadap threadpool libuv; (d) sinyal `SIGTERM` pada server standalone Next.js; (e) nama dan opsi plugin ESLint; (f) pola `new Worker(new URL(...))` pada Turbopack; (g) `resourceLimits` pada worker thread.
