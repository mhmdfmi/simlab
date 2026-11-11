# Caching & Performa — Alur ETag/304, Redis, Cache Tags, dan Anti-N+1

## SIMLAB TKJ: Panel Administrator Manajemen Laboratorium TKJ

| Atribut | Nilai |
| --- | --- |
| Produk | SIMLAB TKJ, SMK Muhammadiyah 2 Cileungsi |
| Versi dokumen | 1.7 (nomor versi paket, sama di semua dokumen; dokumen baru sejak v1.6, diperbarui v1.7 untuk format respons standar dan paginasi halaman) |
| Tanggal | 5 November 2026 |
| Dokumen terkait | `03_SDD.md` (Bagian 7 dan 14 diperbarui oleh dokumen ini, ADR-25 dan ADR-26), `07_API_STANDARD.md` (amplop respons, katalog error, paginasi, timeout), `08_CONCURRENCY.md` (non-blocking dan worker thread), `09_openapi.json` (kontrak HTTP), `05_ROADMAP.md` (slice `CCH-*`) |
| Permintaan asal | Pemilik produk, 31 Okt 2026: alur caching ETag, timeout, standardisasi request dan respons, cache Redis di sisi server, perbaikan N+1, cache tag Next.js untuk UI dan data real-time dengan frontend dan backend sinkron, multi-threading untuk worker, dan OpenAPI JSON |

**Konvensi label**: **[ASUMSI]** perlu dikonfirmasi; **[VERIFIKASI]** harus dicek ke dokumentasi versi terpasang; **[OPSIONAL]** boleh ditunda; **[USULAN]** angka awal yang boleh diubah. Kode adalah **kontrak dan pola**, bukan implementasi penuh.

## Daftar Isi

1. Tujuan, ruang lingkup, dan keputusan utama
2. Gambaran lapisan cache
3. Alur caching ETag dan 304 (alur lima langkah)
4. Desain ETag di server
5. Cache browser di klien
6. Cache Redis di server
7. Cache tags Next.js dan invalidasi terpusat
8. Sinkronisasi frontend dan backend
9. Matriks cache per endpoint
10. Masalah N+1 query dan cara mencegahnya
11. Mode gagal dan penanganannya
12. Metrik, target, dan pengujian
13. Konfigurasi
14. Keputusan dan hal yang perlu dikonfirmasi

---

## 1. Tujuan, ruang lingkup, dan keputusan utama

### 1.1 Masalah yang diselesaikan

Versi 1.0–1.5 hanya menyebut cache secara garis besar (SDD 14.1). Tidak ada kebijakan `ETag`/`304`, tidak ada cache respons di Redis, tidak ada kebijakan timeout, dan N+1 hanya disebut satu kalimat. Akibatnya: setiap perpindahan halaman memanggil database lagi walaupun data tidak berubah, gambar dan berkas diunduh ulang, dan tidak ada jaminan bahwa tampilan langsung segar setelah data diubah. Dokumen ini menutup celah itu.

### 1.2 Keputusan utama (ringkas)

| No. | Keputusan | Alasan singkat |
| --- | --- | --- |
| 1 | **Jalur baca klien = REST `GET /api/v1/*`** (bukan tRPC). Mutasi UI tetap **Server Action**. | `ETag`/`If-None-Match`/`304`, `Cache-Control`, dan `Vary` adalah mekanisme HTTP; hanya `GET` yang dapat di-cache oleh browser dan proxy. tRPC query memakai `GET` dengan input di URL dan amplop sendiri sehingga `304` dan dokumentasi OpenAPI menjadi tidak wajar. Pilihan ini dikonfirmasi pemilik produk (31 Okt 2026). |
| 2 | Validasi cache memakai **ETag lemah berbasis vektor versi tag** (dari Redis), bukan hash isi. | Server dapat menjawab `304` **tanpa query database dan tanpa membangun isi**. Hash isi hanya dipakai bila tidak ada tag (riwayat aktivitas, metrik). |
| 3 | Cache Redis memakai **kunci berversi** (invalidasi = menaikkan nomor versi tag), bukan menghapus kunci satu per satu. | Tidak ada race "hapus lalu tertulis ulang data lama"; kunci lama kedaluwarsa sendiri lewat TTL. |
| 4 | **Dua instance Redis**: `redis` (inti: tanpa eviction) dan `redis-cache` (hanya cache, LRU). | Antrean BullMQ, sesi, rate limit, dan versi tag **tidak boleh** terhapus oleh eviction; cache boleh. |
| 5 | **Satu fungsi `invalidateTags()`** menjadi satu-satunya jalan invalidasi: Redis (versi tag), cache komponen Next.js (`updateTag`/`revalidateTag`), dan sinyal ke klien (`ActionResult.invalidated_tags`, SSE opsional). | Frontend dan backend memakai **nama tag yang sama** sehingga tidak mungkin tersinkron sebagian. |
| 6 | Gambar dan berkas lewat **rute berkas stabil** `/api/v1/files/{objectId}` ber-ETag, bukan presigned URL. | URL presigned berubah tiap permintaan sehingga cache browser tidak pernah kena. |
| 7 | Data yang disimpan **di browser** (IndexedDB) dibatasi **allowlist** per kelas cache dan dihapus saat logout. | PC lab dipakai bergantian; data pribadi dan sensitif tidak boleh tertinggal. |

### 1.3 Catatan tentang daftar lima langkah dari pemilik produk

Daftar yang diberikan bernomor 1, 2, 4, 5 (tanpa nomor 3). Saya mengisi langkah 3 sebagai **"klien menyimpan ETag bersama datanya"** [ASUMSI]; langkah itu implisit pada langkah 2 dan diperlukan agar langkah 4 dapat mengirim `If-None-Match`. Pemetaan lengkap ke implementasi ada di Bagian 3.2.

---

## 2. Gambaran lapisan cache

```mermaid
flowchart LR
  subgraph BR["Browser"]
    TQ["TanStack Query: cache memori"]
    IDB[("IndexedDB: ETag dan data (allowlist)")]
    HC["Cache HTTP browser: gambar dan berkas"]
  end
  CD["Caddy: TLS dan kompresi"]
  subgraph NX["Next.js app"]
    RH["Route Handler GET /api/v1: ETag dan 304"]
    RSC["Server Component: use cache dan cacheTag"]
    SA["Server Action: invalidateTags"]
  end
  subgraph RD["Redis"]
    RC[("redis-cache: rc:* tubuh respons, LRU")]
    RK[("redis-core: cv:* versi tag, cache:epoch, tagclock")]
  end
  DB[("PostgreSQL")]
  WK["Worker BullMQ"]
  TQ --> IDB
  TQ --> CD
  HC --> CD
  CD --> RH
  CD --> RSC
  CD --> SA
  RH --> RK
  RH --> RC
  RH --> DB
  RSC --> RK
  RSC --> DB
  SA --> DB
  SA --> RK
  WK --> DB
  WK --> RK
```

| Lapisan | Alat | Isi | Umur / validasi | Invalidasi |
| --- | --- | --- | --- | --- |
| L1 Browser (memori) | TanStack Query | Hasil query aktif | `staleTime` per kelas (Bagian 9) | `invalidateQueries` dari `invalidated_tags`; fokus jendela; interval untuk `AGG`/`LIVE` |
| L2 Browser (persisten) | IndexedDB (lewat `idb-keyval`) | ETag + data kelas `REF` dan `LISTP` saja | Divalidasi `If-None-Match` tiap pemakaian setelah `staleTime`; umur maks 24 jam | Logout, ganti pengguna, ganti `BUILD_ID`, 200 baru menimpa |
| L3 Browser (HTTP) | Cache HTTP bawaan | Gambar dan berkas dari `/api/v1/files/*` | `immutable` 24 jam (gambar) atau `no-cache` + ETag (dokumen) | Objek baru = ID baru; logout: `Clear-Site-Data` + hapus manual |
| L4 Server (respons) | Redis `redis-cache` | Tubuh JSON per (rute, scope, query, vektor versi) | TTL per kelas (Bagian 9) | Naik versi tag (kunci lama tak terbaca lagi) |
| L5 Server (komponen) | Cache Components Next.js | Hasil fungsi `'use cache'` untuk render awal halaman | `cacheLife` per profil | `updateTag`/`revalidateTag`, atau jam tag di Redis dari worker |
| L6 Sumber | PostgreSQL | Kebenaran data | — | — |

---

## 3. Alur caching ETag dan 304 (alur lima langkah)

### 3.1 Alur

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant S as Next.js Route Handler
    participant R as Redis
    participant D as PostgreSQL
    Note over B: Kunjungan pertama, belum ada cache
    B->>S: GET /api/v1/assets?lab_id=L1 (tanpa If-None-Match)
    S->>S: autentikasi, guard lab scope, validasi query
    S->>R: MGET versi tag + cache:epoch
    S->>R: GET rc:... (data dan pagination)
    alt Redis MISS
        S->>D: query (anggaran maksimum 4, termasuk COUNT)
        S->>R: SET rc:... dengan TTL
    end
    S->>S: bangun amplop (message, request_id, timestamp baru)
    S-->>B: 200 + ETag W/abc + Cache-Control private no-cache
    B->>B: simpan ETag dan data (memori, IndexedDB bila diizinkan)
    Note over B: Permintaan berikutnya setelah staleTime lewat
    B->>S: GET /api/v1/assets?lab_id=L1 + If-None-Match W/abc
    S->>S: autentikasi dan guard (selalu dijalankan)
    S->>R: MGET versi tag + cache:epoch
    alt ETag sama (data tidak berubah)
        S-->>B: 304 Not Modified tanpa isi
        B->>B: pakai data dari cache browser
    else ETag berbeda (data berubah)
        S->>R: GET rc:... (HIT atau MISS lalu DB)
        S-->>B: 200 + ETag baru + isi terbaru
        B->>B: perbarui cache browser
    end
```

### 3.2 Pemetaan ke permintaan pemilik produk

| Langkah (daftar pemilik produk) | Implementasi |
| --- | --- |
| 1. Browser meminta ke server Next.js dan menerima respons beserta ETag | `GET /api/v1/...` lewat `apiGet()` (Bagian 5.2). Server selalu mengirim `ETag` lemah, `Cache-Control: private, no-cache`, dan `Vary: Cookie, Accept-Encoding` pada respons 200 yang dapat di-cache. |
| 2. Data berat yang jarang berubah (gambar dan sejenisnya) disimpan di cache browser/local storage | **Gambar dan berkas**: cache HTTP browser lewat rute berkas stabil (`max-age=86400, immutable` untuk gambar; `no-cache` + ETag untuk dokumen). **Data JSON besar yang jarang berubah** (daftar aset, referensi lab/kategori/pengaturan): **IndexedDB** (bagian dari penyimpanan lokal browser; dipilih dibanding `localStorage` karena API-nya asinkron, kapasitas jauh lebih besar, dan menyimpan objek tanpa `JSON.stringify` sinkron di thread utama). Hanya kelas pada allowlist (Bagian 5.3). |
| 3. (tersirat) Klien menyimpan ETag bersama datanya | Entri IndexedDB dan cache TanStack menyimpan `{ etag, data, savedAt, buildId }`. |
| 4. Permintaan berikutnya menyertakan `If-None-Match`; bila berubah server memproses dan mengembalikan respons terbaru, bila tidak membalas **304 tanpa data** | Klien mengirim `If-None-Match` manual. Server memvalidasi **setelah** autentikasi dan guard, membandingkan dengan ETag saat ini, dan menjawab 304 tanpa membuka database (Bagian 4.3). |
| 5. Klien menerima respons: 304 → pakai cache browser; selain itu → perbarui dan simpan data baru | `apiGet()` mengembalikan `entry.data` pada 304 dan menimpa entri pada 200 (Bagian 5.2). |
| Tujuan: peningkatan performa, **termasuk timeout** | Setiap permintaan memiliki batas waktu klien dan deadline server (`07_API_STANDARD.md` Bagian 8); timeout pada permintaan bersyarat sama dengan kelasnya. |

### 3.3 Jalur lain yang sama-sama bersyarat

| Jalur | Mekanisme |
| --- | --- |
| Gambar `<img src="/api/v1/files/{id}">` | Browser mengelola sendiri: gambar immutable tidak diminta ulang selama 24 jam; dokumen memakai `If-None-Match` otomatis oleh browser. |
| Render awal (Server Component) | Tidak melalui HTTP cache; memakai `'use cache'` + `cacheTag` (Bagian 7). |
| Server Action (mutasi) | Tidak di-cache; `Cache-Control: no-store`. Setelah sukses, klien memvalidasi ulang query terkait (Bagian 8). |

---

## 4. Desain ETag di server

### 4.1 Format dan sumber nilai

ETag adalah **validator lemah**: `W/"<22 karakter base64url>"` (potongan SHA-256). Lemah karena representasi yang sama secara makna dapat berbeda byte (kompresi, urutan kunci), dan perbandingan `If-None-Match` memang memakai perbandingan lemah.

Yang diwakili ETag adalah **muatan data** respons, yaitu `data` dan `pagination`. Bidang amplop yang berubah pada setiap respons (`request_id`, `timestamp`) dan pesan tetap (`message`) **tidak** ikut dihitung; bila ikut, setiap respons akan berbeda dan `304` tidak akan pernah terjadi. Amplop dibangun ulang per respons, termasuk pada `200` yang berasal dari cache Redis.

Nilai dihitung **tanpa membangun isi respons**:

```text
ETag = 'W/"' + base64url( sha256(
          routeId        | id operasi, mis. assets.list
        + canonicalQuery | parameter diurutkan, nilai bawaan dibuang
        + scopeFp        | hash(peran + lab scope efektif + hash permission)
        + perUser        | id pengguna hanya untuk rute per-pengguna (me, audit-own, ekspor)
        + tagVersions    | nilai cv:{tag} untuk setiap tag dependensi (satu MGET)
        + epochBucket    | floor(waktu / bucket kelas cache)
        + BUILD_ID       | berubah setiap deploy
        + cache:epoch    | penanda global di Redis (berubah bila Redis kosong/pulih)
      ) ).slice(0, 22) + '"'
```

| Komponen | Mengapa ada |
| --- | --- |
| `canonicalQuery` | `?a=1&b=2` dan `?b=2&a=1` harus berbagi cache dan ETag; parameter bawaan dibuang. |
| `scopeFp` | Dua pengguna dengan lab scope berbeda **tidak boleh** berbagi ETag; ETag orang lain tidak pernah cocok. Perubahan penugasan lab otomatis mengubah ETag. |
| `tagVersions` | Inti validasi: data berubah ⇒ `invalidateTags` menaikkan versi ⇒ ETag berubah. |
| `epochBucket` | **Jaring pengaman**: bila ada invalidasi terlewat (bug), perubahan lewat SQL manual, atau data yang bergantung waktu, ETag tetap berubah paling lambat satu bucket (kelas `REF` 1 jam, `LIST` 5 menit, `AGG` 1 menit, `LIVE` 10 detik). Biayanya satu respons 200 penuh (dari cache Redis) per bucket per klien. |
| `BUILD_ID` | Deploy dapat mengubah bentuk DTO; semua ETag lama gugur. |
| `cache:epoch` | Bila Redis kosong atau dipulihkan, versi tag kembali ke 0 dan dapat **bertabrakan** dengan ETag lama. Saat start, aplikasi menjalankan `SET cache:epoch <timestamp> NX`; kunci hilang ⇒ nilai baru ⇒ semua ETag lama gugur. |

Endpoint yang hasilnya bergantung pada **waktu sekarang** (bukan hanya pada penulisan data) menurunkan bucket-nya: kelas `AGG` 60 detik (dashboard, ketersediaan), `LIVE` 10 detik, dan `loans.list` dengan `overdue=true` 60 detik.

**ETag dari hash isi** dipakai hanya untuk `audit.list`, `audit.get`, `monitoring.*` (tidak ada tag yang relevan): server membangun muatan `{ data, pagination }`, menghitung SHA-256 atas JSON kanonik (kunci terurut, tanpa `request_id`, `timestamp`, dan `message`), lalu menjawab 304 bila sama. Penghematan hanya bandwidth, bukan beban database; karena itu data itu ditandai kelas `AUDIT`/`LIVE`.

**ETag berkas**: `checksum_sha256` objek bila sudah terisi; bila belum, `"obj-{objectId}"` (objek immutable, jadi ID sudah cukup mewakili isi).

### 4.2 Kontrak perhitungan

```ts
// src/lib/api/etag.ts (kontrak; hanya hitungan kecil, aman untuk event loop)
import { createHash } from 'node:crypto';

export async function computeEtag(i: {
  routeId: string; canonicalQuery: string; scopeFp: string; perUser?: string;
  tags: string[]; bucketSeconds: number;
}): Promise<{ etag: string; versions: string[] }> {
  const [versions, epoch] = await Promise.all([
    cacheCore.mget(i.tags.map((t) => `cv:${t}`)),         // 1 round trip
    getGlobalEpoch(),                                      // cache dalam memori 5 detik
  ]);
  const v = versions.map((x) => x ?? '0');
  const bucket = i.bucketSeconds ? Math.floor(Date.now() / 1000 / i.bucketSeconds) : 0;
  const h = createHash('sha256')
    .update([i.routeId, i.canonicalQuery, i.scopeFp, i.perUser ?? '', v.join(','), bucket, BUILD_ID, epoch].join('\u0000'))
    .digest('base64url').slice(0, 22);
  return { etag: `W/"${h}"`, versions: v };
}

export function matchesIfNoneMatch(header: string | null, etag: string): boolean {
  if (!header) return false;
  if (header.trim() === '*') return true;
  const strip = (s: string) => s.trim().replace(/^W\//, '');
  const want = strip(etag);
  return header.split(',').some((c) => strip(c) === want);   // perbandingan lemah (RFC 9110)
}
```

### 4.3 Urutan di handler (`defineRoute`)

```text
1. request_id (req-<UUID v4>), timer deadline (kelas timeout)  — Bagian 8 dokumen 07
2. rate limit
3. autentikasi (getActor) → 401 bila gagal               ← 304 TIDAK PERNAH dijawab sebelum ini
4. guard permission + lab scope → 403/404
5. validasi query/path (Zod strict) → 422 (ERR_VALIDATION_FAILED)
6. tentukan tag dependensi efektif (dari registri + scope)
7. computeEtag()                                          ← 1 MGET Redis, tanpa DB
8. If-None-Match cocok?  ── ya ──► 304 (ETag, Cache-Control, Vary, X-Request-Id, Server-Timing; tanpa isi)
9. cache respons Redis (kunci berversi): HIT ─► 200
                                         MISS ─► single-flight → service → DTO → simpan { data, pagination } → 200
10. bangun amplop (message tetap, request_id, timestamp baru; pagination dengan links absolut) lalu header: ETag, Cache-Control, Vary, X-Cache, Server-Timing, RateLimit-*
```

Aturan keamanan yang tidak boleh dilonggarkan:

- **304 hanya setelah autentikasi dan otorisasi.** Permintaan tanpa sesi tetap 401 walaupun membawa `If-None-Match` yang benar; lab di luar scope tetap 404.
- ETag memuat `scopeFp`, sehingga ETag milik pengguna A tidak pernah cocok untuk pengguna B walaupun URL sama.
- `Vary: Cookie, Accept-Encoding` agar cache bersama (bila ada proksi di antara) tidak mencampur pengguna. Respons selalu `private`.
- Respons error tidak membawa ETag dan memakai `Cache-Control: no-store`; respons 304 tidak memakai amplop (hanya header).

### 4.4 Header respons

| Kondisi | `Cache-Control` | Header lain |
| --- | --- | --- |
| GET JSON dapat di-cache | `private, no-cache` | `ETag`, `Vary`, `X-Cache`, `Server-Timing`, `X-Request-Id` |
| 304 | sama dengan 200 | `ETag`, `Vary`, `X-Request-Id`, `Server-Timing` (tanpa `Content-*`) |
| Gambar immutable | `private, max-age=86400, immutable` | `ETag`, `Content-Disposition: inline`, `X-Content-Type-Options: nosniff` |
| Dokumen/lampiran | `private, no-cache` | `ETag`, `Content-Disposition` sesuai tipe |
| Error, mutasi, data sangat sensitif | `no-store` | `X-Request-Id` |

`private, no-cache` berarti: browser **boleh menyimpan**, tetapi **wajib memvalidasi ulang** ke server sebelum memakai (alur 304 di atas). Ini kebijakan yang tepat untuk data per-pengguna yang tetap harus segar.

---

## 5. Cache browser di klien

### 5.1 Tiga penyimpanan dan pembagian tugasnya

| Penyimpanan | Untuk apa | Dikelola oleh |
| --- | --- | --- |
| Cache HTTP browser | Gambar dan berkas (`<img>`, pratinjau PDF) | Browser, berdasarkan header (Bagian 4.4) |
| Cache memori TanStack Query | Semua hasil query selama tab hidup; `staleTime` menghindari permintaan jaringan sama sekali | `QueryClient` |
| IndexedDB `simlab-http-cache` | Salinan ETag + data kelas allowlist agar kunjungan/refresh berikutnya langsung tampil dan divalidasi dengan `If-None-Match` | `etagStore` (Bagian 5.2) |

### 5.2 `apiGet()` — satu-satunya pintu baca klien

```ts
// src/lib/api/client.ts (kontrak, hanya klien)
type Entry<T> = { etag: string; data: T; pagination: ApiPagination | null; savedAt: number; buildId: string; cls: CacheClass };

export async function apiGet<T>(path: string, opts: { cls: CacheClass; timeoutMs: number; signal?: AbortSignal }): Promise<ApiResult<T>> {
  const key = `${currentUserId()}|${canonical(path)}`;
  const cached = persistable(opts.cls) ? await etagStore.get<T>(key) : memoryEtag.get<T>(key);
  const headers = new Headers({ Accept: 'application/json', 'X-Request-Id': newRequestId() });   // newRequestId() = `req-${crypto.randomUUID()}`
  if (cached && cached.buildId === BUILD_ID) headers.set('If-None-Match', cached.etag);

  const signal = AbortSignal.any([AbortSignal.timeout(opts.timeoutMs), ...(opts.signal ? [opts.signal] : [])]);
  let res: Response;
  try {
    // 'no-store': browser tidak memakai/menyimpan cache HTTP-nya untuk panggilan ini; kita yang mengelola ETag.
    // Dengan header kondisional buatan sendiri, status 304 diteruskan ke JavaScript apa adanya [VERIFIKASI perilaku tiap browser].
    res = await fetch(path, { headers, cache: 'no-store', credentials: 'same-origin', signal });
  } catch (e) {
    if (cached && isStaleAllowed(opts.cls)) return { data: cached.data, pagination: cached.pagination, stale: true };  // offline/timeout: tampilkan salinan lama bertanda
    throw toClientError(e);                                                                               // TimeoutError → ERR_DEADLINE_EXCEEDED
  }

  if (res.status === 304 && cached) {                       // langkah 5a: pakai cache browser
    await touch(key, cached);
    return { data: cached.data, pagination: cached.pagination, stale: false };   // amplop tidak disimpan: hanya data dan pagination
  }
  if (res.ok) {                                             // langkah 5b: perbarui dan simpan
    const body = (await res.json()) as ApiSuccess<T>;
    const etag = res.headers.get('ETag');
    if (etag) await save(key, { etag, data: body.data, pagination: body.pagination ?? null, savedAt: Date.now(), buildId: BUILD_ID, cls: opts.cls });
    return { data: body.data, pagination: body.pagination ?? null, stale: false };
  }
  throw await toApiError(res);                              // 4xx/5xx → ApiError (amplop galat: status, code, error_code, errors)
}
```

Integrasi dengan TanStack Query (satu-satunya tempat `apiGet` dipanggil):

```ts
// src/hooks/queries/use-assets.ts (pola)
export function useAssets(filter: AssetFilter) {
  const cls = 'LISTP' as const;
  return useQuery({
    queryKey: qk.assets.list(filter),                        // dari registri tag → queryKey (Bagian 8.2)
    queryFn: ({ signal }) => apiGet<Asset[]>(`/api/v1/assets?${toQuery(filter)}`, { cls, timeoutMs: T.Q_LIST.clientMs, signal }),
    staleTime: C[cls].staleTimeMs,
    retry: retryGet,                                         // hanya galat jaringan/502/503/504, maks 2, backoff 500 ms dan 1,5 detik
  });
}
```

Lapisan memori TanStack (`staleTime`) menghilangkan permintaan jaringan; setelah `staleTime` lewat, `queryFn` mengirim permintaan bersyarat sehingga yang melintas jaringan hanya header (304) selama data tidak berubah. Struktur data yang sama dipertahankan (referensi objek stabil) agar komponen tidak render ulang tanpa perlu.

### 5.3 Allowlist penyimpanan persisten

| Kelas | Disimpan di IndexedDB? | Alasan |
| --- | --- | --- |
| `REF` (lab, kategori, pengaturan) | **Ya** | Kecil, jarang berubah, dipakai di hampir semua halaman. |
| `LISTP` (daftar aset) | **Ya** | Besar dan jarang berubah; data inventaris tidak pribadi. |
| `LIST`, `DETAIL`, `AGG` | Tidak (memori saja) | Sering berubah; dampak bila tertinggal lebih besar daripada manfaat. |
| `SENS` (pengguna), `AUDIT`, `ME`, `LIVE` | **Tidak pernah** | Data pribadi/sensitif atau sangat dinamis. |

Aturan penyimpanan: kunci `${userId}|${url kanonik}`; satu entri maksimum 512 KB (lebih besar tidak disimpan); total maksimum 4 MB dan 200 entri dengan buang-yang-terlama (LRU); umur maksimum 24 jam; entri dengan `buildId` berbeda dibuang saat dibaca. IndexedDB yang tidak tersedia (mode privat, kuota penuh) **tidak** menggagalkan apa pun: klien jatuh ke memori saja.

### 5.4 Pembersihan (PC lab dipakai bergantian)

| Pemicu | Tindakan |
| --- | --- |
| Logout | Hapus seluruh IndexedDB `simlab-http-cache`, kosongkan `QueryClient`, hapus Cache Storage (bila dipakai), lalu siarkan lewat `BroadcastChannel('simlab-auth')` agar tab lain ikut membersihkan. Respons `sign-out` juga mengirim `Clear-Site-Data: "cache", "storage"` sebagai lapis kedua [VERIFIKASI dukungan per browser]. |
| Login sebagai pengguna lain | Kunci diawali `userId`, sehingga entri lama tidak terbaca; entri milik `userId` lain dibuang saat start. |
| `GET /api/v1/me` berubah (peran, lab scope) | Persisten dibersihkan dan query diulang; cegah data lab yang sudah tidak berhak tampil. |
| Deploy baru (`BUILD_ID` berbeda) | Entri lama dibuang saat dibaca. |

### 5.5 Pratinjau gambar dan berkas

Komponen `<AppImage>` memakai `/api/v1/files/{objectId}?v=thumb|preview|original` (varian dibuat saat unggah oleh `sharp`). Karena ID objek tidak berubah, gambar disajikan dari cache browser tanpa permintaan jaringan selama 24 jam; mengganti foto membuat objek baru dengan ID baru (URL baru), sehingga tidak ada gambar basi. Berkas besar (> 5 MB) dijawab **307** ke presigned GET singkat sehingga aplikasi tidak menjadi jalur data besar; unduhan dokumen (`/documents/{id}/download`) selalu 307 dan tidak di-cache.

---

## 6. Cache Redis di server

### 6.1 Dua peran Redis

| Instance | Isi | Kebijakan | Alasan |
| --- | --- | --- | --- |
| `redis` (inti) | BullMQ (antrean dan jadwal), secondary storage Better Auth (sesi), rate limit, `idem:*`, kunci penguncian (`lock:*`), `cv:*` (versi tag), `cache:epoch`, `tagclock`, `scope:*`, `metrics:latest` | `maxmemory-policy noeviction`, AOF `everysec` | BullMQ mewajibkan `noeviction`; kehilangan kunci ini merusak antrean, sesi, atau validasi ETag. |
| `redis-cache` | `rc:*` (tubuh respons) | `maxmemory 128mb` [USULAN], `allkeys-lru`, tanpa persistensi | Boleh dibuang kapan saja; hilang = cache miss, bukan kerusakan data. |

Kedua instance berada di jaringan Docker internal (Bagian 13.2). Satu instance dengan `volatile-lru` **tidak** dipilih karena kunci penguncian job BullMQ memiliki TTL dan bisa ikut terbuang [VERIFIKASI perilaku pada versi terpasang].

### 6.2 Pola cache-aside dengan kunci berversi

```text
Kunci cache : rc:{BUILD_ID}:{routeId}:{sha1(scopeFp | canonicalQuery | versions | perUser)}
Versi tag   : cv:{tag}        → INCR saat data berubah (redis-core)
Nilai       : JSON { data, pagination } (tanpa message, request_id, timestamp; gzip bila > 4 KB, lewat zlib asinkron)
TTL         : sesuai kelas (Bagian 9); batas ukuran 256 KB per entri, lebih besar tidak di-cache
```

Membaca:

1. `MGET cv:{tag...}` **sebelum** query database (dipakai ulang untuk ETag).
2. `GET rc:{...}` → HIT: kembalikan.
3. MISS: ambil kunci penguncian `SET lock:rc:{kunci} NX PX 5000` (**single-flight**); pemegang kunci menjalankan service, menyimpan hasil, melepas kunci. Pemanggil lain di instance yang sama menunggu `Promise` yang sama (peta dalam memori); di instance lain menunggu paling lama 1,5 detik sambil membaca ulang `rc:`; lewat itu menghitung sendiri. Ini mencegah **cache stampede** saat banyak klien bertanya bersamaan setelah invalidasi.

Menulis (invalidasi): `INCR cv:{tag}` untuk tiap tag. Kunci `rc:` lama **tidak dihapus**; kunci itu tidak pernah dibaca lagi karena vektor versi di kuncinya berubah, lalu kedaluwarsa lewat TTL atau terbuang LRU.

**Mengapa versi dibaca sebelum query.** Bila penulisan terjadi di antara pembacaan versi dan query database, data yang tersimpan bisa lebih baru daripada versinya, tetapi **tidak pernah lebih lama**: pembaca berikutnya melihat versi yang sudah naik dan membuat kunci baru. Urutan sebaliknya (query dulu, baru baca versi) dapat menyimpan data lama di bawah versi baru, yaitu cache basi yang permanen sampai TTL.

### 6.3 Yang di-cache dan tidak

| Di-cache di Redis | Tidak |
| --- | --- |
| `REF`, `LIST`, `LISTP`, `DETAIL`, `AGG`, `LIVE`, `SENS` (di sisi server saja; aman karena kunci memuat `scopeFp`) | `AUDIT` (selalu segar, ETag dari hash isi), `NONE` (mutasi, ekspor, unduhan, health), respons error, data > 256 KB |

Data kecil dan sangat sering dibaca yang bukan respons API juga memakai Redis inti: `scope:{userId}` (lab scope efektif, dibaca tiap permintaan; dihapus oleh `assignLabs`, `deleteUser`, `restoreUser`) dan `metrics:latest` (metrik terbaru dari worker).

### 6.4 Mode terdegradasi

| Kondisi | Perilaku |
| --- | --- |
| Redis lambat/mati | `commandTimeout` 300 ms; **circuit breaker**: 5 kegagalan dalam 10 detik ⇒ terbuka 30 detik. Selama terbuka, GET **melewati cache** (`X-Cache: BYPASS`), langsung ke database dengan anggaran query yang sama, dan **ETag memakai hash isi** atas `{ data, pagination }` (benar walaupun tanpa penghematan database). |
| Redis pulih | Breaker menutup; `cache:epoch` dinaikkan sehingga semua ETag yang dibuat selama kekacauan gugur. |
| Rate limit | Tetap `insuranceLimiter` memori yang lebih ketat (SDD 11.6). |
| Sesi (Better Auth) | Cookie cache 60 detik + database; login tetap jalan [VERIFIKASI perilaku `secondaryStorage` saat Redis mati]. |

### 6.5 Serialisasi dan sandi

Isi cache adalah **DTO** (bukan baris database) berformat JSON. Tanggal berupa string ISO 8601 UTC, sehingga tidak diperlukan `superjson` pada jalur baca. Tidak ada rahasia dalam DTO (hash password, secret 2FA, token tidak pernah masuk DTO).

---

## 7. Cache tags Next.js dan invalidasi terpusat

### 7.1 Dua sistem tag, satu kamus

| Sistem | Dipakai oleh | Cara kerja |
| --- | --- | --- |
| **Cache Components Next.js** (`'use cache'`, `cacheTag`, `cacheLife`) | Server Component untuk render awal halaman (dashboard per lab, daftar lab, kategori, pengaturan) | Fungsi bertanda tag disimpan oleh `cacheHandlers`; `updateTag`/`revalidateTag` menandainya kedaluwarsa |
| **Versi tag Redis** (`cv:{tag}`) | Route Handler `GET /api/v1` (ETag dan cache respons) | `INCR` versi |

Keduanya memakai **nama tag yang sama** (Lampiran D SDD, diperluas di Bagian 9.2), didefinisikan sekali di `src/config/cache-tags.ts`:

```ts
// src/config/cache-tags.ts (kontrak)
export const tags = {
  labList: () => 'lab-list',
  lab: (id: string) => `lab:${id}`,
  assetCategories: () => 'asset-categories',
  appSettings: () => 'app-settings',
  assets: (labId: string) => `assets:${labId}`,
  asset: (id: string) => `asset:${id}`,
  loans: (labId: string) => `loans:${labId}`,
  loan: (id: string) => `loan:${id}`,
  bookings: (labId: string) => `bookings:${labId}`,
  booking: (id: string) => `booking:${id}`,
  schedule: (labId: string) => `schedule:${labId}`,
  docs: (labId: string) => `docs:${labId}`,
  folder: (id: string) => `folder:${id}`,
  doc: (id: string) => `doc:${id}`,
  reports: (labId: string) => `reports:${labId}`,
  report: (id: string) => `report:${id}`,
  dash: (labId: string) => `dash:${labId}`,
  users: () => 'users',
  user: (id: string) => `user:${id}`,
  scope: (userId: string) => `scope:${userId}`,
  storageUsage: () => 'storage-usage',
} as const;               // setiap tag ≤ 256 karakter dan peka huruf besar/kecil (batas Next.js)
```

### 7.2 `invalidateTags()` — satu-satunya jalan invalidasi

```ts
// src/lib/cache/invalidate.ts (kontrak)
export type InvalidateCtx = 'action' | 'route' | 'worker';

export async function invalidateTags(list: string[], ctx: InvalidateCtx): Promise<string[]> {
  const uniq = [...new Set(list)];
  // 1) Redis: versi tag (ETag + cache respons), jam tag (cache komponen), siaran (SSE/instance lain). Satu pipeline.
  await cacheCore.multi()
    .pipeline(uniq.map((t) => ['incr', `cv:${t}`]))
    .hset('tagclock', Object.fromEntries(uniq.map((t) => [t, Date.now()])))
    .publish('cache:inv', JSON.stringify({ tags: uniq, at: new Date().toISOString() }))
    .exec();
  // 2) Cache komponen Next.js (hanya bila konteks memungkinkan)
  if (ctx === 'action') uniq.forEach((t) => updateTag(t));                          // Server Action: hasil langsung terlihat (read-your-own-writes)
  if (ctx === 'route') uniq.forEach((t) => revalidateTag(t, { expire: 0 }));        // Route Handler: kedaluwarsakan segera [VERIFIKASI bentuk argumen]
  // ctx === 'worker': tidak ada API Next.js; cacheHandlers membaca 'tagclock' dari Redis (Bagian 7.4)
  return uniq;                                                                       // dikembalikan ke ActionResult.invalidated_tags
}
```

Aturan:

1. **Hanya setelah commit.** Dipanggil oleh `runAction` setelah service selesai dan transaksi database commit, **sebelum** hasil dikembalikan ke klien. Memanggil di dalam transaksi berisiko membuat cache terisi ulang dari data yang belum terlihat.
2. Daftar tag berasal dari opsi `invalidates` pada `runAction` (Bagian 9.2). Aksi yang menyentuh dua lab menaikkan tag kedua lab.
3. Kegagalan Redis **tidak** menggagalkan mutasi yang sudah commit: dicoba ulang 3 kali (50, 150, 450 ms), lalu dicatat ke Sentry dan circuit breaker terbuka sehingga GET tidak menyajikan ETag basi (Bagian 6.4).
4. Job worker memanggil `invalidateTags(tags, 'worker')` sesudah mengubah data (daftar di Bagian 9.3).
5. Tidak ada kode lain yang boleh memanggil `updateTag`, `revalidateTag`, `INCR cv:*`, atau `queryClient.invalidateQueries` untuk data domain. Aturan ESLint `no-restricted-imports` menegakkannya.

### 7.3 Fungsi `'use cache'` (render awal halaman)

```ts
// src/services/dashboard/dashboard-queries.ts (pola)
export async function getLabSummaryCached(labId: string) {
  'use cache';
  cacheLife('simlab-agg');
  cacheTag(tags.dash(labId), tags.assets(labId), tags.loans(labId), tags.reports(labId));
  return dashboardRepo.labSummary(labId);        // tanpa cookies()/headers(): otorisasi dilakukan pemanggil
}
```

Aturan Cache Components yang berlaku (diverifikasi pada dokumentasi Next.js 16): fungsi tidak boleh membaca `cookies()`/`headers()`; nilai dari luar masuk sebagai argumen (kunci cache = ID build + ID fungsi + argumen yang dapat diserialisasi); data per pengguna tidak di-cache bersama. Profil `cacheLife` kustom (angka [USULAN]; `stale` klien minimum 30 detik menurut dokumentasi):

```ts
// next.config.ts (pola)
const nextConfig: NextConfig = {
  cacheComponents: true,
  cacheLife: {
    'simlab-ref': { stale: 300, revalidate: 3600, expire: 86400 },
    'simlab-list': { stale: 30, revalidate: 60, expire: 300 },
    'simlab-agg': { stale: 30, revalidate: 30, expire: 300 },
  },
  cacheHandlers: {
    default: require.resolve('./src/lib/cache/next-cache-handler.mjs'),   // bersama lewat Redis [VERIFIKASI nama dan bentuk]
  },
};
```

### 7.4 `cacheHandlers` berbasis Redis

Handler bawaan Next.js menyimpan cache **di memori per proses**; dengan lebih dari satu instance `app` (SDD 14.5) setiap instance memiliki cache sendiri dan invalidasi di satu instance tidak sampai ke yang lain. Handler kustom menyimpan entri di `redis-cache` dan memeriksa **jam tag**:

| Metode handler | Perilaku |
| --- | --- |
| `get(key, softTags)` | Baca entri dari `redis-cache`; bila `max(tagclock[tag]) > entry.timestamp` ⇒ anggap kedaluwarsa |
| `set(key, entry)` | Tulis dengan TTL = `expire` profil |
| `refreshTags()` | Muat `HGETALL tagclock` ke memori lokal (diperbarui lewat `SUBSCRIBE cache:inv`) |
| `getExpiration(tags)` | Kembalikan jam terbesar dari tag-tag tersebut |
| `updateTags(tags, durations)` | `HSET tagclock` + `PUBLISH cache:inv` |

Dengan ini **worker** (yang tidak dapat memanggil API cache Next.js) cukup menulis `tagclock` lewat `invalidateTags(..., 'worker')`, dan semua instance `app` melihatnya. Struktur antarmuka `cacheHandlers` mengikuti dokumentasi Next.js 16 tetapi detailnya dicek lagi saat implementasi [VERIFIKASI]; bila ternyata tidak memadai, fallback: satu instance `app` (handler memori) ditambah `cacheLife` pendek, dan versi tag Redis tetap menjadi sumber kebenaran untuk jalur API.

---

## 8. Sinkronisasi frontend dan backend

Istilah **"synchronous"** pada permintaan diartikan sebagai **konsisten**: setelah sebuah perubahan, tampilan yang berikutnya diminta pengguna tidak boleh menampilkan data lama. Ini **bukan** pemanggilan yang memblokir (event loop tetap non-blocking, `08_CONCURRENCY.md`).

### 8.1 Urutan jaminan setelah mutasi

```mermaid
sequenceDiagram
    autonumber
    participant UI as Komponen klien
    participant SA as Server Action
    participant DB as PostgreSQL
    participant RK as redis-core
    participant TQ as TanStack Query
    participant API as GET /api/v1
    UI->>SA: createBooking(input) via useMutation
    SA->>SA: guard, validasi, deadline
    SA->>DB: transaksi (tulis + audit)
    DB-->>SA: commit
    SA->>RK: invalidateTags (INCR cv, tagclock, PUBLISH)
    SA->>SA: updateTag untuk cache komponen
    SA-->>UI: ActionResult (status success) + invalidated_tags
    UI->>TQ: invalidateQueries sesuai tag
    TQ->>API: GET dengan If-None-Match lama
    API->>RK: MGET versi (sudah naik)
    API-->>TQ: 200 + ETag baru + data terbaru
    TQ-->>UI: render data baru
```

Kunci jaminannya: `invalidateTags` selesai **sebelum** aksi mengembalikan hasil, sehingga permintaan ulang oleh klien **tidak mungkin** menerima 304 basi atau isi cache lama.

### 8.2 Peta tag → queryKey (satu sumber)

Klien tidak menebak query mana yang harus diperbarui. `src/config/cache-tags.ts` dan `src/hooks/queries/keys.ts` berbagi satu registri:

```ts
// src/lib/api/query-registry.ts (kontrak)
export const registry = {
  'assets:{lab}': (labId: string) => [qk.assets.all, { labId }],
  'asset:{id}': (id: string) => qk.assets.detail(id),
  'dash:{lab}': (labId: string) => qk.dashboard.summary,
  'lab-list': () => qk.labs.list,
  // ... satu baris per keluarga tag pada Bagian 9.2
};
export function queryKeysForTag(tag: string): QueryKey[];     // mengurai 'assets:abc' → kunci terkait
```

Setelah aksi sukses, `useActionMutation` memanggil `queryKeysForTag` untuk setiap tag pada `invalidated_tags` lalu `invalidateQueries`. Tes konsistensi (T-42) memastikan setiap tag pada `invalidates` mempunyai pembaca dan setiap dependensi GET mempunyai aksi pengubah.

### 8.3 Perubahan oleh pengguna lain atau worker

| Sumber perubahan | Cara klien mengetahui |
| --- | --- |
| Pengguna lain mengubah data yang sama | `staleTime` per kelas + `refetchOnWindowFocus`; kelas `AGG`/`LIVE` memakai `refetchInterval` (60/15 detik). Permintaan bersyarat murah: biasanya 304. |
| Job worker (status peminjaman otomatis, pengingat, metrik) | Worker memanggil `invalidateTags(..., 'worker')`; klien mengetahuinya pada pengambilan ulang berikutnya (versi tag berubah ⇒ ETag berubah) atau lewat SSE bila aktif. |
| **SSE `GET /api/v1/events` [OPSIONAL]** | Server mengirim event `invalidate` berisi daftar tag yang **boleh dilihat** pengguna (disaring dengan lab scope; sinyal saja, tanpa data bisnis) dari saluran Redis `cache:inv`; klien memanggil `queryKeysForTag` lalu `invalidateQueries`. Heartbeat 25 detik, maksimal 2 koneksi per pengguna, tanpa deadline (kelas `STREAM`). Diaktifkan lewat `SSE_ENABLED`; tanpa SSE sistem tetap benar, hanya pembaruan lintas pengguna lebih lambat (sampai `staleTime`/bucket berikutnya). |

### 8.4 Render awal tanpa permintaan ganda

Server Component memuat data pertama lewat fungsi `'use cache'` dan meneruskannya ke komponen klien sebagai `initialData` dengan `initialDataUpdatedAt`; kunci query yang sama dipakai klien, jadi tidak ada pengambilan ulang langsung setelah hidrasi dan permintaan berikutnya sudah bersyarat. DTO yang dibangun untuk RSC dan untuk REST **berasal dari service yang sama** (`services/*-queries`) sehingga bentuknya tidak bisa menyimpang.

---

## 9. Matriks cache per endpoint

### 9.1 Kelas cache

| Kelas | TTL Redis (detik) | `Cache-Control` | `staleTime` klien (detik) | `refetchInterval` (detik) | Simpan di browser | Epoch ETag (detik) | Pemakaian |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `REF` | 3600 | `private, no-cache` | 300 | — | IndexedDB | 3600 | Data referensi yang jarang berubah (lab, kategori, pengaturan) |
| `LIST` | 60 | `private, no-cache` | 30 | — | memori saja | 300 | Daftar domain (aset, peminjaman, laporan, dokumen) |
| `LISTP` | 60 | `private, no-cache` | 60 | — | IndexedDB | 300 | Daftar domain tidak sensitif yang besar (aset): boleh disimpan di IndexedDB |
| `DETAIL` | 120 | `private, no-cache` | 30 | — | memori saja | 300 | Detail satu entitas |
| `AGG` | 30 | `private, no-cache` | 15 | 60 | memori saja | 60 | Agregat (dashboard, ketersediaan, pemakaian storage) |
| `LIVE` | 10 | `private, no-cache` | 5 | 15 | tidak | 10 | Data hampir real-time (metrik server) |
| `SENS` | 30 | `private, no-cache` | 15 | — | tidak | 60 | Data pribadi (pengguna): tanpa penyimpanan persisten di browser |
| `AUDIT` | — | `private, no-cache` | 15 | — | tidak | — | Riwayat aktivitas: tanpa cache Redis; ETag dari hash isi |
| `ME` | 60 | `private, no-cache` | 60 | — | tidak | 300 | Profil sesi, permission, dan lab scope |
| `FILE_IMM` | — | `private, max-age=86400, immutable` | — | — | cache HTTP browser | — | Berkas gambar tidak berubah (ID objek immutable) |
| `FILE_REV` | — | `private, no-cache` | — | — | cache HTTP browser | — | Berkas yang aksesnya bisa dicabut (dokumen, lampiran) |
| `NONE` | — | `no-store` | — | — | tidak | — | Tanpa cache |

### 9.2 Operasi baca dan dependensi tag

| Operasi | Kelas | Tag (dependensi) | ETag dari | Anggaran query |
| --- | --- | --- | --- | --- |
| `GET /api/v1/me` | `ME` | `scope:{actor}` | vektor versi tag | 2 |
| `GET /api/v1/users` | `SENS` | `users` | vektor versi tag | 4 |
| `GET /api/v1/users/{user_id}` | `SENS` | `user:{id}` | vektor versi tag | 3 |
| `GET /api/v1/labs` | `REF` | `lab-list` | vektor versi tag | 2 |
| `GET /api/v1/labs/{lab_id}` | `REF` | `lab:{id}` | vektor versi tag | 2 |
| `GET /api/v1/labs/{lab_id}/archive-check` | `NONE` | — | — | 4 |
| `GET /api/v1/asset-categories` | `REF` | `asset-categories` | vektor versi tag | 1 |
| `GET /api/v1/assets` | `LISTP` | `assets:{lab}`, `asset-categories`, `lab-list` | vektor versi tag | 4 |
| `GET /api/v1/assets/{asset_id}` | `DETAIL` | `asset:{id}` | vektor versi tag | 3 |
| `GET /api/v1/assets/{asset_id}/history` | `DETAIL` | `asset:{id}` | vektor versi tag | 4 |
| `GET /api/v1/assets/{asset_id}/qr` | `FILE_IMM` | `asset:{id}` | vektor versi tag | 2 |
| `GET /api/v1/bookings` | `LIST` | `bookings:{lab}`, `lab-list` | vektor versi tag | 4 |
| `GET /api/v1/bookings/{booking_id}` | `DETAIL` | `booking:{id}` | vektor versi tag | 3 |
| `GET /api/v1/bookings/availability` | `AGG` | `schedule:{lab}`, `bookings:{lab}` | vektor versi tag | 3 |
| `GET /api/v1/schedules` | `LIST` | `schedule:{lab}` | vektor versi tag | 2 |
| `GET /api/v1/loans` | `LIST` | `loans:{lab}`, `lab-list` | vektor versi tag | 4 |
| `GET /api/v1/loans/{loan_id}` | `DETAIL` | `loan:{id}` | vektor versi tag | 3 |
| `GET /api/v1/documents` | `LIST` | `docs:{lab}`, `folder:{folderId}` | vektor versi tag | 5 |
| `GET /api/v1/documents/{document_id}` | `DETAIL` | `doc:{id}` | vektor versi tag | 3 |
| `GET /api/v1/documents/search` | `LIST` | `docs:{lab}` | vektor versi tag | 4 |
| `GET /api/v1/storage/usage` | `AGG` | `storage-usage` | vektor versi tag | 1 |
| `GET /api/v1/reports` | `LIST` | `reports:{lab}`, `lab-list` | vektor versi tag | 4 |
| `GET /api/v1/reports/{report_id}` | `DETAIL` | `report:{id}` | vektor versi tag | 4 |
| `GET /api/v1/audit-logs` | `AUDIT` | — | hash isi | 3 |
| `GET /api/v1/audit-logs/{audit_log_id}` | `AUDIT` | — | hash isi | 1 |
| `GET /api/v1/dashboard/summary` | `AGG` | `dash:{lab}` | vektor versi tag | 6 |
| `GET /api/v1/monitoring/current` | `LIVE` | — | hash isi | 0 |
| `GET /api/v1/monitoring/history` | `AGG` | — | hash isi | 1 |
| `GET /api/v1/settings` | `REF` | `app-settings` | vektor versi tag | 1 |
| `GET /api/v1/files/{object_id}` | `FILE_IMM` / `FILE_REV` | — | checksum objek atau `obj-{id}` | 2 |

Dalam kolom tag, `{lab}` diganti setiap lab pada lab scope efektif (satu `MGET` untuk semuanya), `{id}` oleh ID dari path, `{actor}` oleh ID pengguna pemanggil.

### 9.3 Tag yang diinvalidasi oleh Server Action

| Aksi (Server Action) | Tag yang diinvalidasi setelah commit | Permission |
| --- | --- | --- |
| `users.invite` → `inviteUser` | `users` | `user:create` |
| `users.resendInvite` → `resendInvite` | `user:{id}` | `user:create` |
| `users.assignLabs` → `assignLabs` | `users`, `user:{id}`, `scope:{id}` | `lab_assignment:manage` |
| `users.reset2fa` → `resetUser2fa` | `user:{id}` | `user_security:reset-2fa` |
| `users.delete` → `deleteUser` | `users`, `user:{id}`, `scope:{id}` | `user:delete` |
| `users.restore` → `restoreUser` | `users`, `user:{id}`, `scope:{id}` | `user:restore` |
| `profile.setInitialPassword` → `setInitialPassword` | — | `profile:update-own` |
| `labs.create` → `createLab` | `lab-list` | `lab:create` |
| `labs.update` → `updateLab` | `lab-list`, `lab:{id}` | `lab:update` |
| `labs.archive` → `archiveLab` | `lab-list`, `lab:{id}` | `lab:archive` |
| `labs.delete` → `deleteLab` | `lab-list` | `lab:delete` |
| `assets.create` → `createAsset` | `assets:{lab}`, `dash:{lab}` | `asset:create` |
| `assets.update` → `updateAsset` | `assets:{lab}`, `asset:{id}`, `dash:{lab}` | `asset:update` |
| `assets.move` → `moveAsset` | `assets:{from}`, `assets:{to}`, `asset:{id}`, `dash:{from}`, `dash:{to}` | `asset:move` |
| `assets.delete` → `deleteAsset` | `assets:{lab}`, `asset:{id}`, `dash:{lab}` | `asset:delete` |
| `assets.importPreview` → `previewAssetImport` | — | `asset:import` |
| `assets.importCommit` → `commitAssetImport` | `assets:{lab}`, `dash:{lab}` | `asset:import` |
| `assetCategories.manage` → `manageAssetCategory` | `asset-categories` | `category:manage` |
| `bookings.create` → `createBooking` | `bookings:{lab}`, `dash:{lab}`, `schedule:{lab}` | `booking:create-on-behalf (+ booking:approve bila approve_immediately)` |
| `bookings.update` → `updateBooking` | `bookings:{lab}`, `booking:{id}`, `schedule:{lab}`, `dash:{lab}` | `booking:update` |
| `bookings.approve` → `approveBooking` | `bookings:{lab}`, `booking:{id}`, `schedule:{lab}`, `dash:{lab}` | `booking:approve` |
| `bookings.reject` → `rejectBooking` | `bookings:{lab}`, `booking:{id}`, `dash:{lab}` | `booking:approve` |
| `bookings.cancel` → `cancelBooking` | `bookings:{lab}`, `booking:{id}`, `schedule:{lab}`, `dash:{lab}` | `booking:cancel` |
| `bookings.complete` → `completeBooking` | `bookings:{lab}`, `booking:{id}`, `schedule:{lab}`, `dash:{lab}` | `booking:complete` |
| `schedules.create` → `createSchedule` | `schedule:{lab}`, `dash:{lab}` | `schedule:manage` |
| `schedules.update` → `updateSchedule` | `schedule:{lab}`, `dash:{lab}` | `schedule:manage` |
| `schedules.cancel` → `cancelSchedule` | `schedule:{lab}`, `dash:{lab}` | `schedule:manage` |
| `loans.create` → `createLoan` | `loans:{lab}`, `dash:{lab}` | `loan:create-on-behalf (+ loan:approve bila approve_immediately)` |
| `loans.update` → `updateLoan` | `loans:{lab}`, `loan:{id}`, `dash:{lab}` | `loan:update` |
| `loans.approve` → `approveLoan` | `loans:{lab}`, `loan:{id}`, `dash:{lab}` | `loan:approve` |
| `loans.reject` → `rejectLoan` | `loans:{lab}`, `loan:{id}`, `dash:{lab}` | `loan:approve` |
| `loans.release` → `releaseLoan` | `assets:{lab}`, `loans:{lab}`, `loan:{id}`, `dash:{lab}` | `loan:release` |
| `loans.return` → `returnLoan` | `assets:{lab}`, `loans:{lab}`, `loan:{id}`, `dash:{lab}` | `loan:return` |
| `loans.cancel` → `cancelLoan` | `loans:{lab}`, `loan:{id}`, `dash:{lab}` | `loan:cancel` |
| `documents.createFolder` → `createFolder` | `folder:{parent}` | `document:upload` |
| `documents.renameFolder` → `renameFolder` | `folder:{parent}`, `folder:{id}` | `document:update` |
| `documents.deleteFolder` → `deleteFolder` | `folder:{parent}`, `folder:{id}` | `document:delete` |
| `storage.initUpload` → `initUpload` | — | `document:upload` |
| `storage.confirmUpload` → `confirmUpload` | `folder:{folderId}`, `docs:{lab}`, `storage-usage` | `document:upload` |
| `documents.update` → `updateDocument` | `folder:{folder}`, `docs:{lab}`, `doc:{id}` | `document:update` |
| `documents.move` → `moveDocument` | `docs:{lab}`, `doc:{id}`, `folder:{from}`, `folder:{to}` | `document:update` |
| `documents.delete` → `deleteDocument` | `folder:{folder}`, `docs:{lab}`, `doc:{id}`, `storage-usage` | `document:delete` |
| `documents.restore` → `restoreDocument` | `folder:{folder}`, `docs:{lab}`, `doc:{id}`, `storage-usage` | `document:restore` |
| `reports.verify` → `verifyReport` | `reports:{lab}`, `report:{id}`, `assets:{lab}`, `dash:{lab}` | `report:update` |
| `reports.changeStatus` → `changeReportStatus` | `reports:{lab}`, `report:{id}`, `dash:{lab}` | `report:update` |
| `reports.assign` → `assignReport` | `reports:{lab}`, `report:{id}` | `report:assign` |
| `reports.comment` → `commentReport` | `report:{id}` | `report:update` |
| `reports.delete` → `deleteReport` | `reports:{lab}`, `report:{id}` | `report:delete` |
| `settings.update` → `updateSetting` | `app-settings` | `settings:update-system \| settings:update-operational` |

Hubungan keluarga tag, pembaca, dan pengubah:

| Tag (keluarga) | Dibaca oleh (GET) | Diinvalidasi oleh (aksi) |
| --- | --- | --- |
| `app-settings` | `settings.get` | `settings.update` |
| `asset-categories` | `assetCategories.list`, `assets.list` | `assetCategories.manage` |
| `asset:{…}` | `assets.get`, `assets.history`, `assets.qr` | `assets.delete`, `assets.move`, `assets.update` |
| `assets:{…}` | `assets.list` | `assets.create`, `assets.delete`, `assets.importCommit`, `assets.move`, `assets.update`, `loans.release`, `loans.return`, `reports.verify` |
| `booking:{…}` | `bookings.get` | `bookings.approve`, `bookings.cancel`, `bookings.complete`, `bookings.reject`, `bookings.update` |
| `bookings:{…}` | `bookings.availability`, `bookings.list` | `bookings.approve`, `bookings.cancel`, `bookings.complete`, `bookings.create`, `bookings.reject`, `bookings.update` |
| `dash:{…}` | `dashboard.summary` | `assets.create`, `assets.delete`, `assets.importCommit`, `assets.move`, `assets.update`, `bookings.approve`, `bookings.cancel`, `bookings.complete`, `bookings.create`, `bookings.reject`, `bookings.update`, `loans.approve`, `loans.cancel`, `loans.create`, `loans.reject`, `loans.release`, `loans.return`, `loans.update`, `reports.changeStatus`, `reports.verify`, `schedules.cancel`, `schedules.create`, `schedules.update` |
| `doc:{…}` | `documents.get` | `documents.delete`, `documents.move`, `documents.restore`, `documents.update` |
| `docs:{…}` | `documents.listFolder`, `documents.search` | `documents.delete`, `documents.move`, `documents.restore`, `documents.update`, `storage.confirmUpload` |
| `folder:{…}` | `documents.listFolder` | `documents.createFolder`, `documents.delete`, `documents.deleteFolder`, `documents.move`, `documents.renameFolder`, `documents.restore`, `documents.update`, `storage.confirmUpload` |
| `lab-list` | `assets.list`, `bookings.list`, `labs.list`, `loans.list`, `reports.list` | `labs.archive`, `labs.create`, `labs.delete`, `labs.update` |
| `lab:{…}` | `labs.get` | `labs.archive`, `labs.update` |
| `loan:{…}` | `loans.get` | `loans.approve`, `loans.cancel`, `loans.reject`, `loans.release`, `loans.return`, `loans.update` |
| `loans:{…}` | `loans.list` | `loans.approve`, `loans.cancel`, `loans.create`, `loans.reject`, `loans.release`, `loans.return`, `loans.update` |
| `report:{…}` | `reports.get` | `reports.assign`, `reports.changeStatus`, `reports.comment`, `reports.delete`, `reports.verify` |
| `reports:{…}` | `reports.list` | `reports.assign`, `reports.changeStatus`, `reports.delete`, `reports.verify` |
| `schedule:{…}` | `bookings.availability`, `schedules.range` | `bookings.approve`, `bookings.cancel`, `bookings.complete`, `bookings.create`, `bookings.update`, `schedules.cancel`, `schedules.create`, `schedules.update` |
| `scope:{…}` | `profile.get` | `users.assignLabs`, `users.delete`, `users.restore` |
| `storage-usage` | `storage.usage` | `documents.delete`, `documents.restore`, `storage.confirmUpload` |
| `user:{…}` | `users.get` | `users.assignLabs`, `users.delete`, `users.resendInvite`, `users.reset2fa`, `users.restore` |
| `users` | `users.list` | `users.assignLabs`, `users.delete`, `users.invite`, `users.restore` |

**Tag yang diinvalidasi job worker** (`invalidateTags(..., 'worker')`, setelah transaksi job commit):

| Job | Tag |
| --- | --- |
| `booking-status-advance`, `booking-expire-pending` | `bookings:{lab}`, `booking:{id}`, `schedule:{lab}`, `dash:{lab}` |
| `loan-reminders` | `loan:{id}` (kolom `reminder_count`) |
| `schedule-extend-horizon` | `schedule:{lab}` |
| `cleanup-expired` | `folder:{id}`, `docs:{lab}`, `storage-usage` (trash dihapus permanen) |
| `storage-usage-check` | `storage-usage` |
| `collect-server-metrics` | — (`metrics:latest` ditimpa langsung; ETag `monitoring.*` dari hash isi) |
| `export-large` | — (hasil berupa objek baru `EXPORT`; tidak memengaruhi daftar) |

---

## 10. Masalah N+1 query dan cara mencegahnya

### 10.1 Definisi dan aturan

**N+1**: satu query mengambil N baris induk, lalu **N query tambahan** (satu per baris) mengambil relasinya. Dampaknya linear terhadap jumlah data: 50 baris peminjaman ⇒ 51 query. Aturan wajib:

| No. | Aturan |
| --- | --- |
| Q-01 | **Dilarang** memanggil Prisma (atau fungsi repository) di dalam `for`, `map`, `forEach`, atau `Promise.all(items.map(...))` atas hasil query lain. |
| Q-02 | Relasi dimuat dengan `include`/`select` terarah pada query induk, atau satu query `findMany({ where: { id: { in: ids } } })` lalu dipetakan lewat `Map` di memori. |
| Q-03 | Agregat (hitung per kondisi, per status, per lab) memakai **satu** query `groupBy`/`GROUP BY` untuk semua lab pada scope, bukan satu query per lab. |
| Q-04 | Daftar berpaginasi menghitung `pagination.total_items` dengan **satu** `COUNT(*)` eksak yang memakai filter `where` yang sama dengan query data (tanpa `orderBy`, `select`, `include`), dijalankan bersama query data (`Promise.all([findMany, count])`). Biayanya **+1 query** pada anggaran; `page × per_page` dibatasi 50.000 (ADR-30). Nilai `COUNT` ikut tersimpan pada entri cache sehingga HIT tidak menjalankannya lagi. |
| Q-05 | `select` hanya kolom yang dipakai DTO (tidak mengambil kolom besar seperti `before_data`/`after_data` pada daftar audit). |
| Q-06 | Setiap operasi baca punya **anggaran query maksimum** (Bagian 10.4) yang diuji otomatis. |
| Q-07 | Lookup per-baris di worker (mis. pengingat peminjaman) memuat data dalam batch (`in`) dan memproses per batch. |

### 10.2 Pola benar dan salah

```ts
// SALAH: N+1 (1 query peminjaman + N query pemberi izin + N query item)
const loans = await prisma.equipmentLoan.findMany({ where, take: 50 });
return Promise.all(loans.map(async (l) => ({
  ...l,
  approvedBy: await prisma.user.findUnique({ where: { id: l.approvedById! } }),
  items: await prisma.equipmentLoanItem.findMany({ where: { loanId: l.id } }),
})));

// BENAR 1: relasi dalam query induk (Prisma memuat relasi dengan satu query IN per relasi)
const loans = await prisma.equipmentLoan.findMany({
  where, take: limit + 1, orderBy: [{ dueAt: 'asc' }, { id: 'asc' }],
  select: { id: true, loanNo: true, status: true, dueAt: true, lab: { select: { id: true, code: true, name: true } },
            approvedBy: { select: { id: true, name: true } }, items: { select: { id: true, quantity: true, asset: { select: { id: true, assetCode: true, name: true } } } } },
  // relationLoadStrategy: 'join'   // alternatif: satu query JOIN (PostgreSQL) [VERIFIKASI ketersediaan dan stabilitas di versi terpasang]
});

// BENAR 2: batch manual bila relasi tidak dimodelkan di Prisma
const ids = rows.map((r) => r.decidedById).filter(isString);
const users = new Map((await prisma.user.findMany({ where: { id: { in: ids } }, select: { id: true, name: true } })).map((u) => [u.id, u]));
return rows.map((r) => ({ ...r, decidedBy: users.get(r.decidedById!) ?? null }));

// BENAR 3: agregat dashboard — satu query untuk semua lab pada scope
const rows = await prisma.asset.groupBy({ by: ['labId', 'condition'], where: { labId: { in: scope.labIds }, deletedAt: null }, _count: { _all: true } });
```

Catatan Prisma: `include`/`select` pada relasi **bukan** N+1 (Prisma mengumpulkan relasi dengan satu query `IN` per tingkat, dan strategi `join` menggabungkannya dalam satu query). Prisma juga menggabungkan beberapa `findUnique` dengan kolom sama yang dijalankan pada tick yang sama menjadi satu query (dataloader internal), tetapi desain **tidak boleh bergantung** pada perilaku itu.

### 10.3 Titik rawan di SIMLAB

| Endpoint/proses | Risiko | Penanganan |
| --- | --- | --- |
| `loans.list`, `loans.get` | item → aset, pemberi izin, penerima | `select` bersarang (Bagian 10.2 benar 1); anggaran 4 untuk `loans.list` (3 + `COUNT`) dan 3 untuk `loans.get` |
| `bookings.list` | lab, peminjam, pembuat, pemberi izin | `select` bersarang; anggaran 4 (3 + `COUNT`) |
| `assets.list` | kategori, lab, foto | `select` bersarang; foto hanya `objectId`; anggaran 4 (3 + `COUNT`) |
| `dashboard.summary` | agregat per lab × metrik | `groupBy` per kelompok metrik atas `labId IN (...)`: 6 query tetap berapa pun jumlah lab |
| `audit.list` | aktor per baris | kolom aktor sudah di-denormalisasi pada `audit_logs` (`actor_email`, `actor_role`); tanpa join per baris; anggaran 3 (2 + `COUNT`; jendela bawaan 30 hari menjaga `COUNT` tetap murah) |
| `users.list` | lab per pengguna | `include` penugasan lab + `IN`; anggaran 4 (3 + `COUNT`) |
| `documents.listFolder` | folder, dokumen, pengunggah, breadcrumb | breadcrumb dari satu query rekursif (CTE) atau kolom `path`; anggaran 5 (4 + `COUNT` untuk isi folder) |
| `reports.get` | lampiran, linimasa, pengguna | `select` bersarang; anggaran 4 |
| Ekspor | baris demi baris | cursor/keyset **internal** berbatch 1.000 (bukan paginasi API), relasi dimuat per batch |
| Job pengingat | peminjaman terlambat → pengelola lab | satu query peminjaman + satu query pengelola `IN` |
| Impor aset | cek kode ganda per baris | satu query `IN` atas semua `assetCode` dalam file |

### 10.4 Anggaran query per operasi baca

| Operasi | Anggaran maksimum | Catatan |
| --- | --- | --- |
| `profile.get` | 2 |  |
| `users.list` | 4 | relasi dimuat dengan `include`/`IN` |
| `users.get` | 3 |  |
| `labs.list` | 2 | relasi dimuat dengan `include`/`IN` |
| `labs.get` | 2 |  |
| `labs.checkArchive` | 4 |  |
| `assetCategories.list` | 1 | relasi dimuat dengan `include`/`IN` |
| `assets.list` | 4 | relasi dimuat dengan `include`/`IN` |
| `assets.get` | 3 |  |
| `assets.history` | 4 | relasi dimuat dengan `include`/`IN` |
| `assets.qr` | 2 |  |
| `bookings.list` | 4 | relasi dimuat dengan `include`/`IN` |
| `bookings.get` | 3 |  |
| `bookings.availability` | 3 |  |
| `schedules.range` | 2 | relasi dimuat dengan `include`/`IN` |
| `loans.list` | 4 | relasi dimuat dengan `include`/`IN` |
| `loans.get` | 3 |  |
| `documents.listFolder` | 5 |  |
| `documents.get` | 3 |  |
| `documents.search` | 4 | relasi dimuat dengan `include`/`IN` |
| `storage.usage` | 1 |  |
| `reports.list` | 4 | relasi dimuat dengan `include`/`IN` |
| `reports.get` | 4 |  |
| `audit.list` | 3 | relasi dimuat dengan `include`/`IN` |
| `audit.get` | 1 |  |
| `dashboard.summary` | 6 | agregat; tanpa query per lab |
| `monitoring.current` | 0 | dari Redis; tanpa DB |
| `monitoring.history` | 1 |  |
| `settings.get` | 1 |  |

Anggaran dihitung sebagai jumlah pernyataan SQL ke PostgreSQL (termasuk autentikasi/lab scope yang tidak ditangani cache). Nilai 0 berarti tidak ada query database (data dari Redis).

### 10.5 Deteksi dan pengujian

| Lapisan | Mekanisme |
| --- | --- |
| Pengembangan | Prisma `$extends` mencatat setiap query ke `AsyncLocalStorage` per permintaan; bila **sidik jari SQL** yang sama (parameter dibuang) muncul > 3 kali dalam satu permintaan, konsol memberi peringatan beserta stack. |
| Tes integrasi | Helper `expectMaxQueries(budget, () => app.get(...))` pada setiap operasi baca (Testcontainers + seed). |
| Tes skala | Setiap GET dijalankan dengan data N=5 dan N=50; jumlah query **harus sama** (jumlah query tidak boleh bergantung pada N). |
| CI | Kegagalan anggaran = gagal build. Anggaran naik hanya lewat perubahan registri yang direview. |
| Produksi | `Server-Timing: db;dur=..` dan hitungan query per permintaan dikirim ke Sentry (span); alarm bila p95 hitungan query > anggaran. |

Indeks yang mendukung kueri di atas sudah tercantum pada ERD Bagian 7; tambahan v1.6 diringkas di Bagian 13.4.

---

## 11. Mode gagal dan penanganannya

| Situasi | Risiko | Penanganan |
| --- | --- | --- |
| Redis mati | Cache hilang, ETag versi tak terbaca | Breaker, `BYPASS`, ETag hash isi (Bagian 6.4) |
| Redis kosong/dipulihkan | Versi kembali 0 ⇒ ETag lama bertabrakan | `cache:epoch` baru (Bagian 4.1) |
| Invalidasi terlewat (bug) | Data basi sampai TTL | `epochBucket`; tes T-42; alarm bila rasio 304 abnormal tinggi |
| Penulisan lewat SQL manual / migrasi data | Cache tidak tahu | Prosedur: jalankan `pnpm cache:flush` (naikkan `cache:epoch`) setelah perubahan manual |
| Deploy bentuk DTO berubah | Klien menerima data bentuk lama | `BUILD_ID` pada ETag dan pada entri IndexedDB; deploy mengosongkan cache Next.js (kunci memuat ID build) |
| Lab scope/peran pengguna berubah | Data lab lama tertinggal di browser | `scopeFp` pada ETag; `me` berubah ⇒ bersihkan persisten (Bagian 5.4); sesi dicabut pada `set-role` |
| PC lab bersama | Data tertinggal setelah logout | Allowlist sempit, purge saat logout, `Clear-Site-Data` |
| IndexedDB tidak tersedia/penuh | Tidak ada persistensi | Jatuh ke memori; tidak ada galat bagi pengguna |
| Banyak tab | Penyimpanan tertimpa | Tulis idempoten per kunci; `BroadcastChannel` untuk purge |
| Stampede setelah invalidasi | Lonjakan query | Single-flight (Bagian 6.2) |
| 304 pada respons tanpa cache klien | Klien tak punya data | Klien hanya mengirim `If-None-Match` bila entri ada; bila 304 datang tanpa entri, ulangi tanpa header |
| Cache poisoning antar pengguna | Kebocoran data | Kunci dan ETag memuat `scopeFp`/`perUser`; `Vary: Cookie`; tes lintas lab (T-43) |
| Proksi/CDN ikut menyimpan | Respons pribadi tersimpan bersama | `private`; Caddy tidak memakai cache |

---

## 12. Metrik, target, dan pengujian

### 12.1 Target [USULAN]

| Metrik | Target | Cara ukur |
| --- | --- | --- |
| p95 respons 304 | ≤ 80 ms (server) | `Server-Timing`, log `durationMs` |
| p95 respons 200 HIT Redis | ≤ 150 ms | idem |
| p95 respons 200 MISS | ≤ 300 ms (sama dengan SDD 14.4) | idem |
| Rasio 304 dari permintaan bersyarat | ≥ 60% pada pemakaian normal | metrik `http_conditional_total{status}` |
| Rasio HIT Redis (`rc:*`) | ≥ 80% | metrik `cache_total{result}` |
| Query per permintaan | ≤ anggaran (Bagian 10.4) | Sentry span, tes CI |
| Event loop delay p99 | ≤ 100 ms | `08_CONCURRENCY.md` Bagian 7 |

### 12.2 Pengujian tambahan (lanjutan T-39 pada SDD Bagian 15; T-61 dan T-64 ditambahkan v1.7 dan didefinisikan sama pada SDD Bagian 15)

| ID | Skenario | Hasil yang diharapkan |
| --- | --- | --- |
| T-40 | GET pertama lalu GET dengan `If-None-Match` | 200 + ETag, lalu 304 tanpa isi dan tanpa query database |
| T-41 | Ubah data (Server Action) lalu GET dengan ETag lama | 200 dengan data baru dan ETag berbeda; tidak pernah 304 |
| T-42 | Matriks tag: setiap `invalidates` aksi mencakup dependensi semua GET yang datanya berubah | Lulus untuk seluruh 49 aksi |
| T-43 | Pengguna A (lab TKJ1) dan B (lab TKJ3), URL sama | ETag berbeda; ETag A tidak menghasilkan 304 untuk B; lab di luar scope = 404 |
| T-44 | `If-None-Match` benar tanpa sesi | 401 (bukan 304) |
| T-45 | Matikan Redis | GET tetap 200 (`X-Cache: BYPASS`), ETag hash isi; Redis pulih ⇒ `cache:epoch` naik |
| T-46 | `FLUSHALL` pada `redis-cache` | Cache miss, tidak ada data salah; `redis-core` tak terpengaruh |
| T-47 | 100 permintaan serentak setelah invalidasi | Satu query database (single-flight) |
| T-48 | Logout lalu login pengguna lain di browser yang sama | IndexedDB kosong; data pengguna pertama tidak terbaca |
| T-49 | Anggaran query dan skala N=5 vs N=50 | Jumlah query sama dan ≤ anggaran untuk 29 GET |
| T-50 | Worker mengubah status peminjaman | Klien melihat perubahan pada pengambilan ulang berikutnya (versi tag naik) |
| T-51 | Gambar: dua kali buka halaman | Permintaan kedua tidak keluar jaringan (cache HTTP, `immutable`) |
| T-64 | Dua GET identik berturut-turut (`request_id` dan `timestamp` berbeda) | ETag **sama**; permintaan kedua dengan `If-None-Match` ⇒ 304; ETag tidak berubah hanya karena `request_id`, `timestamp`, atau `message` berbeda |
| T-61 | Cache HIT untuk daftar berpaginasi | `pagination` identik dengan hasil MISS; `COUNT` tidak dijalankan pada HIT; `links` memakai `APP_URL` |

---

## 13. Konfigurasi

### 13.1 Variabel lingkungan baru (melengkapi SDD Lampiran A)

| Variabel | Contoh | Keterangan |
| --- | --- | --- |
| `REDIS_URL` | `redis://redis:6379` | Redis inti (BullMQ, sesi, rate limit, versi tag) |
| `CACHE_REDIS_URL` | `redis://redis-cache:6379` | Redis cache (`rc:*`, cache komponen) |
| `CACHE_ENABLED` | `true` | `false` mematikan cache Redis dan memakai ETag hash isi (diagnosis) |
| `CACHE_MAX_BODY_KB` | `256` | Batas ukuran satu entri cache |
| `CACHE_REDIS_TIMEOUT_MS` | `300` | `commandTimeout` Redis cache |
| `SSE_ENABLED` | `false` | Aliran invalidasi opsional |
| `BUILD_ID` | otomatis | Dari `generateBuildId` Next.js atau hash commit |

### 13.2 Redis di Docker Compose (kerangka)

```yaml
# docker/compose.prod.yml (tambahan; tag image dari env)
redis:
  image: redis:${REDIS_TAG}
  command: ["redis-server", "--appendonly", "yes", "--appendfsync", "everysec", "--maxmemory-policy", "noeviction"]
  volumes: [redis-data:/data]
  networks: [internal]
redis-cache:
  image: redis:${REDIS_TAG}
  command: ["redis-server", "--save", "", "--appendonly", "no", "--maxmemory", "128mb", "--maxmemory-policy", "allkeys-lru"]
  networks: [internal]
```

Tidak ada port yang dipublikasikan ke host; kata sandi/ACL mengikuti SDD 11.9 [USULAN].

### 13.3 Caddy

`encode zstd gzip` (kompresi) dan **tanpa** cache: respons API bersifat `private`. Timeout proksi mengikuti `07_API_STANDARD.md` Bagian 8.2. Header `X-Accel-Buffering: no` dan `flush_interval -1` untuk jalur `/api/v1/events` bila SSE aktif.

### 13.4 Indeks dan kolom tambahan (v1.6)

| Perubahan | Tujuan |
| --- | --- |
| Enum `storage_purpose` + `EXPORT` | Hasil ekspor besar (24 jam; dibersihkan `cleanup-expired`) |
| `storage_objects.checksum_sha256` diisi oleh worker (opsional, berkas ≤ 25 MB) | ETag berkas stabil; sebelum terisi memakai `obj-{id}` |
| Indeks `audit_logs (lab_id, created_at DESC)` dan `(actor_id, created_at DESC)` | Daftar audit berpaginasi halaman (`ORDER BY created_at DESC, id DESC` + `OFFSET`, jendela bawaan 30 hari) tanpa sort besar [sudah ada pada ERD 7; dikonfirmasi] |

---

## 14. Keputusan dan hal yang perlu dikonfirmasi

| No. | Keputusan / asumsi | Dampak bila berbeda |
| --- | --- | --- |
| 1 | Jalur baca klien memakai REST `GET /api/v1` (dikonfirmasi 31 Okt 2026); tRPC keluar dari jalur baca (ADR-25) | Bila tRPC dipertahankan, `304` dan OpenAPI harus dibuat di atas adaptor tRPC (tidak dianjurkan) |
| 2 | Langkah 3 pada daftar lima langkah diisi "simpan ETag bersama data" **[ASUMSI]** | Tidak ada |
| 3 | Penyimpanan persisten browser = IndexedDB dengan allowlist `REF` dan `LISTP` **[ASUMSI]** | Bila pemilik produk ingin gambar dan daftar lain ikut disimpan, ubah allowlist (perhatikan PC bersama) |
| 4 | Dua instance Redis (`redis`, `redis-cache`) | Satu instance memaksa `noeviction` untuk cache juga (risiko memori penuh) atau mengorbankan keamanan antrean |
| 5 | Bucket epoch ETag per kelas (1 jam sampai 10 detik) dan TTL Redis per kelas **[USULAN]** | Ubah di `src/config/cache.ts` (`CACHES`) |
| 6 | SSE sebagai opsi, bukan inti **[OPSIONAL]** | Tanpa SSE, pembaruan lintas pengguna menunggu `staleTime` |
| 7 | `cacheHandlers` kustom berbasis Redis **[VERIFIKASI]** | Fallback: satu instance `app` |
| 8 | `Clear-Site-Data` pada logout sebagai lapis kedua **[VERIFIKASI dukungan browser]** | Purge manual tetap berjalan |
| 9 | Paket baru: `idb-keyval` (IndexedDB), `ioredis` (dipakai BullMQ) | Tanpa `idb-keyval`, tulis pembungkus IndexedDB sendiri |
| 10 | Semua angka target (Bagian 12.1) harus diukur pada server sekolah sebenarnya **[USULAN]** | Sesuaikan setelah uji beban |

**Daftar [VERIFIKASI] khusus dokumen ini** (ditambahkan ke SDD Lampiran H): (a) `cacheHandlers` dan semantik `updateTag`/`revalidateTag` pada versi Next.js terpasang; (b) perilaku `fetch` dengan header `If-None-Match` buatan sendiri dan `cache: 'no-store'` pada Chrome, Firefox, Safari (status 304 terlihat oleh JavaScript); (c) `relationLoadStrategy: 'join'` pada Prisma terpasang; (d) kebijakan `volatile-lru` vs `noeviction` pada BullMQ versi terpasang; (e) API `AbortSignal.any` dan `AbortSignal.timeout` pada versi Node dan browser target; (f) `Clear-Site-Data` per browser; (g) integrasi `setQueryData` dengan `updatedAt` pada TanStack Query terpasang.
