# Standar API — Request, Respons, Status HTTP, Header, dan Timeout

## SIMLAB TKJ: Panel Administrator Manajemen Laboratorium TKJ

| Atribut | Nilai |
| --- | --- |
| Produk | SIMLAB TKJ, SMK Muhammadiyah 2 Cileungsi |
| Versi dokumen | 1.7 (nomor versi paket, sama di semua dokumen; v1.7 **mengganti** amplop respons, katalog error, dan paginasi dari v1.6) |
| Tanggal | 5 November 2026 |
| Dokumen terkait | `03_SDD.md` (Bagian 7, 11, 12 diperbarui oleh dokumen ini; ADR-27, ADR-29, ADR-30), `06_CACHING_PERFORMANCE.md` (ETag, cache), `08_CONCURRENCY.md` (non-blocking), `09_openapi.json` (kontrak mesin-terbaca) |
| Cakupan | Standardisasi **request** dan **respons** untuk semua jalur (REST `GET /api/v1`, Route Handler, Server Action, Better Auth), katalog status HTTP, header, paginasi, idempotensi, rate limit, dan **timeout untuk semua aksi** |

**Konvensi label**: **[ASUMSI]**, **[VERIFIKASI]**, **[OPSIONAL]**, **[USULAN]** (angka awal yang boleh diubah). Kode adalah kontrak dan pola.

## Daftar Isi

1. Jalur akses dan pembagian tugas
2. Konvensi umum request
3. Amplop respons
4. Katalog status HTTP
5. Katalog `error_code` dan vocabulary `rule`
6. Header standar
7. Paginasi, urutan, filter, pencarian
8. Timeout untuk semua aksi
9. Idempotensi, rate limit, dan percobaan ulang
10. Kerangka `defineRoute` dan `runAction`
11. OpenAPI (`09_openapi.json`)
12. Versioning dan kompatibilitas
13. Contoh lengkap
14. Daftar periksa menambah endpoint atau aksi
- Lampiran A — Peta timeout per operasi
- Lampiran B — Indeks endpoint
- Lampiran C — Katalog Server Action
- Lampiran D — Kode dan pesan sukses per operasi

---

## 1. Jalur akses dan pembagian tugas

| Jalur | Dipakai untuk | Pembungkus respons | Status HTTP bermakna? | Terdokumentasi di OpenAPI |
| --- | --- | --- | --- | --- |
| **`GET /api/v1/*`** | **Semua pembacaan data oleh klien** (TanStack Query) | Amplop sukses/error (Bagian 3) | Ya (`code` = status HTTP) | `paths` |
| **Server Action** | **Semua mutasi dari UI** | `ActionResult` = amplop yang sama (+ `invalidated_tags`) | **Tidak**: transport selalu 200; makna pada `code` dan `error_code` | `x-server-actions` |
| `/api/v1/*` khusus | Berkas, ekspor, SSE, form publik, health, penerima job | Amplop untuk JSON; biner/stream apa adanya (Bagian 3.7) | Ya | `paths` |
| `/api/auth/*` | Identitas (Better Auth) | **Bentuk bawaan Better Auth** (Bagian 3.7, ADR-29) | Ya | `paths` (ringkas) |

Server Action adalah transport internal Next.js (`POST` ke URL halaman dengan header khusus) yang **tidak** menjadi API publik dan tidak boleh dipanggil pihak ketiga; karena itu kontraknya ditulis sebagai **ekstensi `x-server-actions`** (input, output, kode dan pesan sukses, permission, audit, tag, timeout), bukan sebagai `paths`. Server Component membaca langsung dari `services/*-queries` (tanpa HTTP).

Aturan: **tidak ada** jalur baca selain `GET`; **tidak ada** mutasi lewat REST dari UI (tidak ada `POST/PUT/PATCH/DELETE` pada `/api/v1` selain form publik, penerima job, dan status publik). Integrasi eksternal di masa depan menambah rute REST baru di bawah `/api/v1`, bukan memanggil Server Action.

---

## 2. Konvensi umum request

| Aspek | Ketentuan |
| --- | --- |
| Base path | `/api/v1`; same-origin saja (tanpa CORS; tidak ada `Access-Control-Allow-*`; SDD 11.3) |
| Nama | Segmen path: `kebab-case` jamak (`/asset-categories`, `/audit-logs`). **Parameter path, parameter query, dan semua kunci JSON (request dan respons): `snake_case`** (`lab_id`, `per_page`, `asset_code`). Nilai enum domain: `UPPER_SNAKE_CASE` sesuai ERD. Aturan ini berlaku di **batas** HTTP, Server Action, dan OpenAPI; kode internal TypeScript (variabel, parameter, objek konteks seperti `ActorContext`) tetap `camelCase` dan diterjemahkan oleh pemeta DTO dan skema Zod secara eksplisit (Bagian 3.9) |
| Metode | `GET` baca; `POST` hanya untuk form publik, penerima job, dan Better Auth. Metode lain → 405 dengan `Allow` |
| Media type | Request `application/json; charset=utf-8` (atau `multipart/form-data` pada unggah publik); respons `application/json; charset=utf-8` |
| Waktu | ISO 8601 UTC **tepat sampai detik** dengan `Z` (`2026-11-04T07:57:00Z`, tanpa milidetik); parameter `from` inklusif, `to` eksklusif; konversi ke Asia/Jakarta hanya di UI |
| ID | UUID v7 (string). Nomor tampilan (`booking_no`, `loan_no`, `ticket_no`) bukan kunci. ID korelasi `request_id`: `req-<UUID v4>` |
| Null | Properti DTO **selalu hadir**; nilai tidak ada ditulis `null` (bukan dihilangkan), sehingga bentuk respons stabil |
| Angka | Bilangan bulat untuk jumlah/byte; tidak ada nilai uang pada produk ini |
| Teks | Dipangkas (trim) dan dinormalisasi Unicode NFC di server; batas panjang per field (Zod `max`) |
| Validasi | Zod `z.strictObject()`: parameter atau properti tak dikenal → **422** `ERR_VALIDATION_FAILED` dengan `rule: unknown_field` (bukan diabaikan). Parameter ganda (`?a=1&a=2`) → 422 `duplicate_value` kecuali didokumentasikan. Sintaks rusak (JSON tidak dapat di-parse) → 400 `ERR_BAD_REQUEST` |
| Bahasa pesan | Bahasa Indonesia, aman ditampilkan (memakai "kata sandi"); tidak berisi nama tabel, SQL, atau stack |
| Ukuran body | Route Handler memeriksa `Content-Length` dan menghentikan pembacaan melebihi batas: JSON 64 KB; form publik 20 MB (3 foto × 5 MB + field); Server Action `bodySizeLimit` 4 MB [USULAN, VERIFIKASI] |
| Header wajib | Cookie sesi (kecuali jalur publik); `Origin` pada permintaan non-GET (diperiksa Better Auth/Next.js) |
| Keamanan transport | HTTPS saja (Caddy); `Secure; HttpOnly; SameSite=Lax` pada kuki |

---

## 3. Amplop respons

Satu format untuk **semua** respons JSON dari `/api/v1` dan semua hasil Server Action. Bentuknya mengikuti format acuan dari permintaan pemilik produk (4 November 2026): sukses `{ status, code, message, request_id, timestamp, data, pagination }`, gagal `{ status, code, message, error_code, request_id, timestamp, errors, debug }`. Pengecualian yang disengaja dirinci di 3.7.

### 3.1 Respons sukses

| Kunci | Tipe | Selalu ada? | Keterangan |
| --- | --- | --- | --- |
| `status` | `"success"` | Ya | Penanda sukses; huruf kecil |
| `code` | integer | Ya | Sama dengan status HTTP: `200`, `201`, atau `202` |
| `message` | string | Ya | Pesan Indonesia yang tetap per operasi (Lampiran D); bukan teks dinamis |
| `request_id` | string | Ya | `req-<UUID v4>`; sama dengan header `X-Request-Id` dan ID di log/Sentry |
| `timestamp` | string | Ya | Waktu respons dibuat, ISO 8601 UTC sampai detik, akhiran `Z` |
| `data` | objek, larik, atau `null` | Ya | Muatan hasil. Daftar = larik; detail = objek; operasi tanpa muatan = `null` |
| `pagination` | objek | Hanya daftar berpaginasi | `current_page`, `per_page`, `total_items`, `total_pages`, `links` (`previous`, `next`); Bagian 7 |

Urutan kunci tetap (seperti tabel). Tidak ada kunci lain pada respons REST. Hasil **Server Action** menambah dua kunci khusus aksi: `invalidated_tags` (larik tag cache yang baru diinvalidasi) dan `redirect_to` (opsional); Bagian 3.6.

### 3.2 Respons error

| Kunci | Tipe | Selalu ada? | Keterangan |
| --- | --- | --- | --- |
| `status` | `"error"` | Ya | Penanda gagal; huruf kecil |
| `code` | integer | Ya | Sama dengan status HTTP (400..599). Pada Server Action: makna semantik (transport tetap 200) |
| `message` | string | Ya | Pesan umum per `error_code` dari katalog (Bagian 5.1); rincian ada di `errors` |
| `error_code` | string | Ya | `ERR_UPPER_SNAKE_CASE`, stabil lintas versi; klien bercabang pada nilai ini |
| `request_id` | string | Ya | Sama dengan header `X-Request-Id` |
| `timestamp` | string | Ya | Seperti pada sukses |
| `errors` | larik | Ya | **Selalu ada**; `[]` bila tidak ada rincian per field. Setiap entri: `field`, `rule`, `message`, dan `context` (opsional) |
| `debug` | objek | **Hanya development** | `exception`, `file`, `line`, `stack_trace` (Bagian 3.5) |

Entri `errors[]`:

| Kunci | Tipe | Keterangan |
| --- | --- | --- |
| `field` | string atau `null` | Jalur field dengan notasi titik (`email`, `items.0.quantity`); `null` bila galat tidak terkait satu field |
| `rule` | string | Aturan yang dilanggar, `snake_case`, dari vocabulary Bagian 5.3 (mis. `email_format`, `min_length`) |
| `message` | string | Pesan untuk pengguna, spesifik field (mis. "Format alamat email tidak valid.") |
| `context` | objek | **Opsional**. Data terstruktur pendukung dengan kunci `snake_case`, dipakai hanya bila UI membutuhkannya: jadwal yang bentrok (`schedule_id`, `start_at`, `end_at`), `retry_after_seconds` |

### 3.3 Dua kunci khusus Server Action

Server Action tidak memiliki header HTTP yang dapat dibaca klien, sehingga dua informasi yang pada REST ada di header atau tidak diperlukan dibawa di isi hasil sukses:

| Kunci | Tipe | Keterangan |
| --- | --- | --- |
| `invalidated_tags` | larik string | Tag cache yang diinvalidasi sebelum aksi mengembalikan hasil (dokumen 06, Bagian 8). Klien memetakannya ke `queryKey` TanStack Query lalu `invalidateQueries` |
| `redirect_to` | string atau `null` | Tujuan navigasi setelah aksi (opsional) |

Hanya dua kunci ini yang berbeda antara hasil Server Action dan respons REST; keduanya diperlakukan sebagai bagian dari kontrak dan ada di OpenAPI (`ActionSuccess`).

### 3.4 Tipe (kontrak kode)

```ts
// src/types/api.ts (kontrak; dipakai REST, Server Action, dan klien)
// ErrorCode dibangkitkan dari src/config/error-codes.ts (sumber tunggal: katalog Bagian 5.1)
export type ErrorCode = keyof typeof ERROR_CODES;                 // 'ERR_VALIDATION_FAILED' | 'ERR_FORBIDDEN' | ...

export interface ApiLinks { previous: string | null; next: string | null }
export interface ApiPagination {
  current_page: number; per_page: number; total_items: number; total_pages: number; links: ApiLinks;
}
export interface ApiSuccess<T> {
  status: 'success';
  code: 200 | 201 | 202;
  message: string;
  request_id: string;                    // `req-${uuid v4}`
  timestamp: string;                     // 'YYYY-MM-DDTHH:mm:ssZ'
  data: T;                               // objek | larik | null
  pagination?: ApiPagination;            // hanya daftar berpaginasi
}
export interface ApiErrorItem { field: string | null; rule: string; message: string; context?: Record<string, unknown> }
export interface ApiDebug { exception: string; file: string; line: number; stack_trace: string }
export interface ApiError {
  status: 'error';
  code: number;                          // 400..599
  message: string;
  error_code: ErrorCode;
  request_id: string;
  timestamp: string;
  errors: ApiErrorItem[];                // selalu ada
  debug?: ApiDebug;                      // hanya development
}

// Server Action: amplop yang sama + dua kunci khusus aksi (transport selalu 200)
export type ActionResult<T> =
  | (ApiSuccess<T> & { invalidated_tags: string[]; redirect_to?: string | null })
  | ApiError;
```

Klien membedakan keduanya dengan satu `switch (res.status)`. Helper tunggal di `src/lib/api/envelope.ts`: `newRequestId()`, `nowIso()` (`dayjs.utc().format('YYYY-MM-DDTHH:mm:ss[Z]')`), `buildSuccess(msg, data, { code, pagination })`, `buildError(errorCode, { errors, debug })`, `buildPagination(...)`. Tidak ada kode lain yang boleh merakit objek amplop (aturan lint `simlab/no-manual-envelope`).

### 3.5 Objek `debug` (hanya development)

| Aturan | Ketentuan |
| --- | --- |
| Kapan hadir | Hanya bila `APP_ENV === 'development'` **dan** `API_DEBUG === 'true'`. Tidak ada cara mengaktifkannya dari permintaan (bukan header, bukan query) |
| Pengaman | Validasi env (Zod) menolak boot bila `API_DEBUG=true` pada `APP_ENV` selain `development`; di staging dan produksi `debug` **tidak pernah** dikirim, termasuk pada 5xx |
| Isi | `exception`: nama kelas error (`ZodError`, `PrismaClientKnownRequestError`, `AppError`); `file`: berkas sumber relatif terhadap akar repo (frame teratas di `src/`); `line`: nomor baris; `stack_trace`: teks stack maksimum 20 frame |
| Dilarang | Nilai `env`, secret, parameter SQL, isi body/cookie. Jalur berkas dinormalisasi relatif (tanpa direktori home) |
| Tes | T-59: build produksi tidak pernah mengeluarkan `debug` walau `API_DEBUG=true` dan `X-Debug: 1` dikirim |

### 3.6 Hasil Server Action

Transport Server Action selalu HTTP 200 (framework); makna ada pada `status`, `code`, dan `error_code`, dengan bentuk identik dengan REST. Contoh sukses dan gagal ada di 13.5 dan 13.6. Isi `data` ditentukan oleh `output` pada `x-server-actions` (DTO, `{ id }`, atau `null`). Aksi yang membuat sumber daya baru memakai `code: 201`; lainnya `200` (Lampiran D).

### 3.7 Yang tidak memakai amplop

| Jalur | Bentuk | Alasan |
| --- | --- | --- |
| `304 Not Modified` | Tanpa isi | Aturan HTTP; klien memakai cache |
| `307` (berkas besar, unduhan dokumen) | Tanpa isi, `Location` | Pengalihan |
| `GET /files/{object_id}`, `GET /assets/{asset_id}/qr`, ekspor CSV/XLSX sinkron | Biner/stream | Isi adalah berkas, bukan JSON. **Galatnya** tetap beramplop error |
| `GET /events` (SSE) | `text/event-stream` | Aliran peristiwa; `data:` berisi JSON `snake_case` |
| `/api/auth/*` (Better Auth) | **Bentuk bawaan** library (camelCase, mis. `{ user, token }`; galat `{ code, message }`) | Klien resmi `authClient` membaca bentuk ini apa adanya; membungkusnya mematahkan klien dan fitur plugin (ADR-29) |

Galat Better Auth dibawa ke UI dalam bentuk `ApiError` lewat `fromAuthError()` (SDD 10.2): `code` bawaan dipetakan ke `error_code` katalog (`INVALID_EMAIL_OR_PASSWORD` → `ERR_INVALID_CREDENTIALS`); hook kebijakan SIMLAB melempar `APIError` dengan `code` yang **sudah** berupa `error_code` katalog (mis. `ERR_TWO_FACTOR_REQUIRED`, `ERR_HARD_DELETE_FORBIDDEN`), sehingga pemetaannya satu-ke-satu [VERIFIKASI bentuk body `APIError` pada versi terpasang]. Dengan begitu kode UI hanya mengenal satu bentuk galat.

### 3.8 Contoh bentuk

Sukses (daftar berpaginasi):

```json
{
  "status": "success",
  "code": 200,
  "message": "Data aset berhasil diambil.",
  "request_id": "req-9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "timestamp": "2026-11-04T07:57:00Z",
  "data": [
    {
      "id": "018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01",
      "asset_code": "TKJ1-PC-0007",
      "name": "PC Desktop",
      "condition": "BAIK",
      "status": "TERSEDIA",
      "created_at": "2026-11-04T02:00:00Z"
    }
  ],
  "pagination": {
    "current_page": 1,
    "per_page": 10,
    "total_items": 142,
    "total_pages": 15,
    "links": {
      "previous": null,
      "next": "https://simlab.example.sch.id/api/v1/assets?condition=BAIK&page=2&per_page=10&sort=-created_at"
    }
  }
}
```

Sukses (detail, tanpa `pagination`):

```json
{ "status": "success", "code": 200, "message": "Detail aset berhasil diambil.",
  "request_id": "req-3d1f0c7a-5e42-4b8a-9c11-0a7e6d5b4c32", "timestamp": "2026-11-04T07:58:10Z",
  "data": { "id": "018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01", "asset_code": "TKJ1-PC-0007", "name": "PC Desktop", "condition": "BAIK", "created_at": "2026-11-04T02:00:00Z" } }
```

Gagal validasi (422):

```json
{
  "status": "error",
  "code": 422,
  "message": "Proses gagal karena kesalahan input atau validasi.",
  "error_code": "ERR_VALIDATION_FAILED",
  "request_id": "req-7c2da4a1-1b2c-4d4e-8f6a-7b8c9d0e1f2a",
  "timestamp": "2026-11-04T07:57:05Z",
  "errors": [
    { "field": "email", "rule": "email_format", "message": "Format alamat email tidak valid." },
    { "field": "new_password", "rule": "min_length", "message": "Kata sandi minimal harus terdiri dari 12 karakter." }
  ]
}
```

Pada development, objek `debug` ditambahkan di akhir (13.6). Contoh lain (409, 429, 202, hasil Server Action) ada di Bagian 13.

### 3.9 Aturan

1. Server tidak pernah mengembalikan baris database mentah; selalu **DTO** yang dibuat oleh fungsi pemeta eksplisit per DTO (`toAssetDto(row)`), dengan nama kunci `snake_case` ditulis satu per satu (kolom sensitif seperti hash password, secret 2FA, token tidak pernah masuk DTO). Tidak ada konverter kunci generik: konverter akan merusak peta yang kuncinya berupa data (`by_condition` dengan kunci enum, JSON `before_data`/`after_data`, `permissions`). JSON bebas diteruskan apa adanya, dan penulisnya (service audit) memakai `snake_case` sejak ditulis.
2. `message` berasal dari registri (sukses: Lampiran D; error: katalog Bagian 5.1), **bukan** dari `error.message` pengecualian. Pesan 5xx generik; detail hanya di Sentry/log (dicari lewat `request_id`).
3. 404 untuk "tidak ada" **dan** "di luar lab scope" (tidak boleh dibedakan, termasuk `message`).
4. Respons error tidak membawa `ETag` dan memakai `Cache-Control: no-store`.
5. 304 tidak memiliki isi dan tidak diberi `Content-Length`/`Content-Type`.
6. `request_id` dan `timestamp` dibuat **per respons**; keduanya tidak ikut dalam ETag, kunci cache Redis, maupun hash isi (dokumen 06, Bagian 4 dan 6).
7. `status`, `code`, `message`, `request_id`, `timestamp`, `data` selalu ada pada sukses; `status`, `code`, `message`, `error_code`, `request_id`, `timestamp`, `errors` selalu ada pada error. Kunci opsional hanya `pagination`, `debug`, `errors[].context`, dan dua kunci khusus aksi.
8. Tes kontrak T-60 memvalidasi setiap respons nyata terhadap skema OpenAPI **dan** memeriksa bahwa semua kunci pada seluruh respons `snake_case` (kecuali peta data).

---

## 4. Katalog status HTTP

Penggunaan mengikuti RFC 9110. **2xx** sukses, **3xx** pengalihan atau validasi cache, **4xx** kesalahan di sisi klien, **5xx** kesalahan di sisi server.

| Kode | Nama | Kapan dipakai di SIMLAB | `error_code` contoh | Boleh diulang otomatis? | Amplop? |
| --- | --- | --- | --- | --- | --- |
| 200 | OK | GET berhasil dengan isi; mutasi biasa (hasil Server Action); status job; health | — | Ya (GET) | Ya |
| 201 | Created | Sumber daya baru dibuat (laporan publik, aksi `create*`/`invite`/`comment`) | — | Hanya dengan `Idempotency-Key` | Ya |
| 202 | Accepted | Ekspor XLSX besar diterima, diproses di worker (`Location` ke status job) | — | Tidak; polling `Location` | Ya |
| 204 | No Content | **Tidak dipakai** (setiap respons JSON membawa amplop; operasi tanpa muatan memakai 200 dengan `data: null`) | — | — | — |
| 206 | Partial Content | Berkas besar dengan `Range` [OPSIONAL] | — | Ya | Tidak (biner) |
| 302 | Found | Verifikasi magic link → halaman aktivasi (Better Auth) | — | Tidak | Tidak |
| 304 | Not Modified | ETag cocok (`If-None-Match`): tanpa isi, klien memakai cache | — | Bagian dari alur normal | Tidak (tanpa isi) |
| 307 | Temporary Redirect | Berkas besar atau unduhan dokumen ke presigned URL | — | Browser mengikuti otomatis | Tidak (tanpa isi) |
| 400 | Bad Request | Sintaks permintaan rusak (JSON tidak dapat di-parse, pengodean URL salah) | ERR_BAD_REQUEST | Tidak | Ya |
| 401 | Unauthorized | Sesi tidak ada atau kedaluwarsa | ERR_SESSION_INVALID | Tidak; arahkan ke login | Ya |
| 403 | Forbidden | Permission kurang, 2FA wajib belum aktif, akun terlindungi, origin salah | ERR_FORBIDDEN, ERR_TWO_FACTOR_REQUIRED | Tidak | Ya |
| 404 | Not Found | Tidak ada **atau di luar lab scope** (sama, agar tidak membocorkan keberadaan) | ERR_NOT_FOUND | Tidak | Ya |
| 405 | Method Not Allowed | Metode tidak didukung (header `Allow`) | ERR_METHOD_NOT_ALLOWED | Tidak | Ya |
| 409 | Conflict | Bentrok jadwal, kode duplikat, stok, transisi status tidak sah, `Idempotency-Key` dipakai ulang | ERR_SCHEDULE_OVERLAP | Tidak | Ya |
| 412 | Precondition Failed | Aturan bisnis tidak terpenuhi (jam operasional, dependensi lab, lead time) | ERR_LAB_HAS_DEPENDENCIES | Tidak | Ya |
| 413 | Content Too Large | Berkas/body terlalu besar, kuota penyimpanan, impor > 2.000 baris | ERR_QUOTA_EXCEEDED | Tidak | Ya |
| 415 | Unsupported Media Type | Tipe berkas tidak diizinkan atau magic bytes tidak cocok | ERR_MIME_NOT_ALLOWED | Tidak | Ya |
| 422 | Unprocessable Content | Validasi gagal: tipe, format, panjang, rentang, field/parameter tidak dikenal, kebijakan kata sandi, teks konfirmasi | ERR_VALIDATION_FAILED | Tidak | Ya |
| 429 | Too Many Requests | Rate limit (`Retry-After`) | ERR_RATE_LIMITED | Ya, setelah `Retry-After` | Ya |
| 500 | Internal Server Error | Error tak terduga; pesan generik, detail di Sentry | ERR_INTERNAL_SERVER_ERROR | GET: ya (maks 2 kali); mutasi: tidak | Ya |
| 503 | Service Unavailable | Dependensi down, server shutdown, health check gagal (`Retry-After`) | ERR_DEPENDENCY_DOWN | Ya, dengan jeda | Ya |
| 504 | Gateway Timeout | Deadline handler terlampaui | ERR_DEADLINE_EXCEEDED | GET: ya; mutasi: periksa hasil dulu atau pakai `Idempotency-Key` | Ya |

Pemilihan antara kode yang mirip:

| Situasi | Pakai | Bukan |
| --- | --- | --- |
| Belum login / sesi habis | **401** `ERR_SESSION_INVALID` | 403 |
| Login gagal (kredensial salah, kode 2FA salah, token tidak valid) | **401** (`ERR_INVALID_CREDENTIALS`, `ERR_TWO_FACTOR_INVALID`, `ERR_TOKEN_INVALID`) | 400, 403 |
| Login tetapi tidak berhak (permission, 2FA wajib, akun terlindungi) | **403** | 401 |
| Sumber daya di luar lab scope | **404** | 403 (agar keberadaan tidak bocor) |
| Sintaks rusak (JSON tidak dapat di-parse, pengodean URL salah) | **400** `ERR_BAD_REQUEST` | 422 |
| Sintaks benar tetapi isi/nilai tidak valid (tipe, format, panjang, rentang, field tak dikenal, kata sandi lemah, konfirmasi salah) | **422** `ERR_VALIDATION_FAILED` dan kode turunannya | 400 |
| Bentrok dengan keadaan saat ini (jadwal, duplikat, transisi status, stok) | **409** | 400 |
| Aturan bisnis tidak terpenuhi (jam operasional, dependensi lab) | **412** | 409 |
| Terlalu besar/kuota | **413** | 400 |
| Rate limit | **429** + `Retry-After` | 403 |
| Dependensi down / shutdown | **503** + `Retry-After` | 500 |
| Deadline handler lewat | **504** | 500 |
| Server Action (apa pun hasilnya) | **200** pada transport; `status: "error"` dan `code` semantik untuk gagal | — |

Aturan 400 vs 422: 400 hanya bila server **tidak dapat membaca** permintaan; 422 bila permintaan terbaca tetapi nilainya salah. Pemisahan ini mengikuti format acuan (`code: 422`, `ERR_VALIDATION_FAILED`) dan membuat `errors[]` selalu bermakna pada 422.

---

## 5. Katalog `error_code` dan vocabulary `rule`

### 5.1 Katalog `error_code`

`error_code` bersifat **stabil** (tidak diganti nama antarversi), berpola `ERR_` + `UPPER_SNAKE_CASE`, dan dipetakan ke **satu** status HTTP (`code`) dan **satu** pesan bawaan (`message`). Klien bercabang pada `error_code` (mis. `ERR_TWO_FACTOR_REQUIRED` mengarahkan ke setup 2FA, `ERR_QUOTA_EXCEEDED` menampilkan pesan kuota), tidak pernah pada teks `message`. Kolom *Sumber*: **SDD** = sudah ada sebelum v1.6; **[USULAN]** = ditambahkan sejak v1.6 dan dapat diubah sebelum implementasi. Sumber tunggal di kode: `src/config/error-codes.ts` (objek `ERROR_CODES` berisi `http` dan `message`), dipakai server, klien, dan generator OpenAPI.

| `error_code` | HTTP (`code`) | Pesan bawaan (`message`) | Arti | Sumber |
| --- | --- | --- | --- | --- |
| `ERR_BAD_REQUEST` | 400 | Permintaan tidak dapat dibaca atau formatnya salah. | Sintaks permintaan rusak: JSON tidak dapat di-parse, pengodean URL salah, atau body kosong padahal wajib | [USULAN] |
| `ERR_INVALID_CREDENTIALS` | 401 | Email atau kata sandi salah. | Login gagal (kredensial salah, akun nonaktif, atau akun dihapus; sengaja satu pesan generik) | [USULAN] |
| `ERR_SESSION_INVALID` | 401 | Sesi Anda berakhir. Silakan masuk kembali. | Sesi tidak ada, tidak valid, atau kedaluwarsa | [USULAN] |
| `ERR_TOKEN_INVALID` | 401 | Tautan atau token tidak valid atau sudah kedaluwarsa. | Token magic link, reset kata sandi, atau verifikasi tidak valid/kedaluwarsa | [USULAN] |
| `ERR_TWO_FACTOR_INVALID` | 401 | Kode verifikasi salah atau sudah kedaluwarsa. | Kode TOTP atau backup code salah | [USULAN] |
| `ERR_ADMIN_ENDPOINT_FORBIDDEN` | 403 | Endpoint ini hanya untuk Creator Web. | Endpoint `/api/auth/admin/*` hanya untuk Creator Web | SDD |
| `ERR_FORBIDDEN` | 403 | Anda tidak memiliki izin untuk melakukan aksi ini. | Tidak memiliki permission untuk aksi ini | [USULAN] |
| `ERR_HARD_DELETE_FORBIDDEN` | 403 | Penghapusan permanen pengguna tidak diizinkan. | Hapus permanen user diblokir (ADR-21) | SDD |
| `ERR_PROTECTED_ACCOUNT` | 403 | Akun ini dilindungi dan tidak dapat diubah. | Akun Creator Web tidak dapat diubah oleh aksi ini | SDD |
| `ERR_SELF_ACTION_FORBIDDEN` | 403 | Aksi ini tidak dapat dilakukan pada akun Anda sendiri. | Aksi tidak boleh atas diri sendiri (hapus, ubah role) | [USULAN] |
| `ERR_TWO_FACTOR_REQUIRED` | 403 | Aktifkan autentikasi dua faktor untuk melanjutkan. | Peran mewajibkan 2FA tetapi belum aktif | SDD |
| `ERR_ASSET_OUT_OF_SCOPE` | 404 | Aset tidak ditemukan. | Aset di luar lab scope (pesan sengaja sama dengan tidak ada) | [USULAN] |
| `ERR_LAB_NOT_FOUND` | 404 | Lab tidak ditemukan. | Lab tujuan tidak ada atau di luar scope | [USULAN] |
| `ERR_NOT_FOUND` | 404 | Data tidak ditemukan. | Tidak ada atau di luar lab scope (keduanya dijawab sama) | [USULAN] |
| `ERR_OBJECT_NOT_FOUND` | 404 | Berkas tidak ditemukan. | Objek unggahan tidak ada atau bukan milik pemanggil | [USULAN] |
| `ERR_METHOD_NOT_ALLOWED` | 405 | Metode HTTP tidak didukung untuk jalur ini. | Metode HTTP tidak didukung (header `Allow`) | [USULAN] |
| `ERR_ASSET_CODE_TAKEN` | 409 | Kode aset sudah dipakai. | Kode aset sudah dipakai | [USULAN] |
| `ERR_ASSET_NOT_AVAILABLE` | 409 | Aset tidak tersedia untuk dipinjam. | Aset tidak berstatus TERSEDIA | [USULAN] |
| `ERR_ASSET_ON_LOAN` | 409 | Aset sedang dipinjam. | Aset sedang dipinjam | [USULAN] |
| `ERR_EMAIL_TAKEN` | 409 | Alamat email sudah terdaftar. | Email sudah terdaftar; `errors[0].context.is_deleted = true` bila milik akun yang sudah dihapus (UI mengarahkan ke pemulihan) | [USULAN] |
| `ERR_FOLDER_NAME_TAKEN` | 409 | Nama folder sudah ada pada folder induk yang sama. | Nama folder sudah ada pada induk yang sama | [USULAN] |
| `ERR_IDEMPOTENCY_KEY_REUSED` | 409 | Kunci idempotensi sudah dipakai untuk permintaan lain. | `Idempotency-Key` dipakai ulang dengan isi berbeda, atau permintaan yang sama masih berjalan | [USULAN] |
| `ERR_INVALID_TRANSITION` | 409 | Status saat ini tidak mengizinkan perubahan tersebut. | Status saat ini tidak mengizinkan transisi | [USULAN] |
| `ERR_INVITE_NOT_PENDING` | 409 | Undangan tidak lagi menunggu aktivasi. | Undangan tidak lagi menunggu aktivasi | [USULAN] |
| `ERR_LAB_CODE_TAKEN` | 409 | Kode lab sudah dipakai. | Kode lab sudah dipakai | [USULAN] |
| `ERR_SCHEDULE_OVERLAP` | 409 | Slot waktu bentrok dengan jadwal lain. | Slot waktu bentrok dengan jadwal lain (`errors[].context` memuat jadwal yang bentrok) | SDD |
| `ERR_STOCK_INSUFFICIENT` | 409 | Stok aset tidak mencukupi. | Stok aset tidak mencukupi | SDD |
| `ERR_USER_NOT_DELETED` | 409 | Pengguna tidak berstatus dihapus. | Pengguna tidak berstatus DIHAPUS | [USULAN] |
| `ERR_CATEGORY_IN_USE` | 412 | Kategori masih dipakai oleh aset. | Kategori masih dipakai aset | [USULAN] |
| `ERR_DURATION_EXCEEDED` | 412 | Durasi melebihi batas yang diizinkan. | Durasi melebihi batas pengaturan | [USULAN] |
| `ERR_FOLDER_NOT_EMPTY` | 412 | Folder tidak kosong. | Folder tidak kosong | [USULAN] |
| `ERR_LAB_HAS_DEPENDENCIES` | 412 | Lab masih memiliki aset, peminjaman, atau laporan aktif. | Lab masih punya peminjaman/laporan aktif atau aset | [USULAN] |
| `ERR_LEAD_TIME_VIOLATION` | 412 | Pengajuan kurang dari batas waktu minimum. | Kurang dari lead time minimum | [USULAN] |
| `ERR_OUTSIDE_OPERATING_HOURS` | 412 | Waktu berada di luar jam operasional lab (07.00–17.00 WIB). | Di luar jam operasional (07.00–17.00 WIB) | [USULAN] |
| `ERR_RECURRENCE_TOO_LONG` | 412 | Jumlah sesi berulang melebihi batas. | Seri jadwal melebihi batas jumlah sesi | [USULAN] |
| `ERR_ROLE_NOT_ASSIGNABLE` | 412 | Peran ini tidak dapat diberikan melalui undangan. | Role tidak dapat diberikan lewat undangan (mis. `creator_web`) | [USULAN] |
| `ERR_USER_OUT_OF_LAB_SCOPE` | 412 | Pengguna tidak memiliki akses ke lab ini. | Pengguna yang ditugaskan tidak memiliki lab scope pada lab ini | [USULAN] |
| `ERR_FILE_TOO_LARGE` | 413 | Ukuran berkas melebihi batas. | Ukuran berkas melebihi batas per berkas | [USULAN] |
| `ERR_IMPORT_TOO_LARGE` | 413 | Berkas impor melebihi 2.000 baris. | Impor melebihi 2.000 baris | [USULAN] |
| `ERR_QUOTA_EXCEEDED` | 413 | Kuota penyimpanan tidak mencukupi. | Kuota penyimpanan total terlampaui | SDD |
| `ERR_MIME_MISMATCH` | 415 | Isi berkas tidak sesuai dengan tipenya. | Magic bytes tidak cocok dengan ekstensi/MIME | [USULAN] |
| `ERR_MIME_NOT_ALLOWED` | 415 | Tipe berkas tidak diizinkan. | Tipe berkas di luar whitelist | [USULAN] |
| `ERR_CONFIRM_MISMATCH` | 422 | Teks konfirmasi tidak cocok. | Teks konfirmasi (kode lab/email) tidak cocok | [USULAN] |
| `ERR_LAB_REQUIRED` | 422 | Peran ini memerlukan minimal satu lab. | Peran Staf/Kepala Lab memerlukan minimal satu lab (bila kebijakan mengharuskan) | [USULAN] |
| `ERR_PASSWORD_POLICY` | 422 | Kata sandi tidak memenuhi kebijakan keamanan. | Password tidak memenuhi kebijakan (≥ 12 karakter) | [USULAN] |
| `ERR_PASSWORD_PWNED` | 422 | Kata sandi ditemukan dalam kebocoran data. Gunakan kata sandi lain. | Password ditemukan di kebocoran data (HIBP) | [USULAN] |
| `ERR_SETTING_INVALID` | 422 | Nilai pengaturan tidak valid. | Nilai pengaturan tidak valid untuk kunci tersebut | [USULAN] |
| `ERR_SETTING_UNKNOWN` | 422 | Kunci pengaturan tidak dikenal. | Kunci pengaturan tidak dikenal | [USULAN] |
| `ERR_VALIDATION_FAILED` | 422 | Proses gagal karena kesalahan input atau validasi. | Validasi Zod gagal (tipe, format, panjang, rentang, field tak dikenal); `errors[]` terisi per field | [USULAN] |
| `ERR_RATE_LIMITED` | 429 | Terlalu banyak permintaan. Coba lagi nanti. | Rate limit terlampaui (`Retry-After` dan `errors[].context.retry_after_seconds`) | [USULAN] |
| `ERR_INTERNAL_SERVER_ERROR` | 500 | Terjadi kesalahan pada server. Tim kami telah diberi tahu. | Error tak terduga; detail hanya di Sentry/log | [USULAN] |
| `ERR_DEPENDENCY_DOWN` | 503 | Layanan sementara tidak tersedia. | Database/Redis/penyimpanan tidak tersedia, atau server sedang shutdown | [USULAN] |
| `ERR_DEADLINE_EXCEEDED` | 504 | Permintaan memakan waktu terlalu lama. | Deadline handler terlampaui | [USULAN] |

### 5.2 Aturan pemakaian

1. Melempar galat bisnis = `throw new AppError('ERR_SCHEDULE_OVERLAP', { errors: [...] })`. Status dan `message` **diambil dari katalog**; pemanggil tidak boleh menimpanya.
2. Rincian per field masuk ke `errors[]` (pesan spesifik, `rule`, `context` bila perlu). Galat non-field cukup `errors: []`.
3. Pesan klien: UI memakai `message` server bila ada, dan `ERROR_CODES[error_code].message` sebagai cadangan (mis. pada galat Better Auth yang dipetakan lewat `fromAuthError()`).
4. `error_code` baru wajib masuk katalog, OpenAPI (regenerasi), dan tes T-62 sebelum dipakai.
5. Perubahan dari v1.6: `appCode` → `error_code` dengan awalan `ERR_` (`INTERNAL` menjadi `ERR_INTERNAL_SERVER_ERROR`); kategori `code` lama (`BAD_REQUEST`, `CONFLICT`, dan seterusnya) dihapus karena `code` kini berarti status HTTP; enam kode berstatus 400 (`ERR_VALIDATION_FAILED`, `ERR_CONFIRM_MISMATCH`, `ERR_LAB_REQUIRED`, `ERR_PASSWORD_POLICY`, `ERR_PASSWORD_PWNED`, `ERR_SETTING_UNKNOWN`, `ERR_SETTING_INVALID`) kini **422**; ditambah `ERR_BAD_REQUEST` (400) dan tiga kode autentikasi (`ERR_INVALID_CREDENTIALS`, `ERR_TWO_FACTOR_INVALID`, `ERR_TOKEN_INVALID`).

### 5.3 Vocabulary `rule`

`rule` menjelaskan **aturan yang dilanggar** pada satu field; nilainya `snake_case` dari daftar tertutup berikut (sumber: `src/config/validation-rules.ts`). Pemeta `zodIssueToErrorItems(issue, input)` (mengembalikan daftar item) menurunkannya dari isu Zod 4 (`invalid_type`, `too_small`, `too_big`, `invalid_format`, `invalid_value`, `unrecognized_keys`, `invalid_union`, `custom`); pemetaan lengkapnya terverifikasi pada Zod 4.0.0 (Bagian 5.3.1). Aturan hasil `refine` menyebut namanya lewat `params: { rule: '…' }`.

| `rule` | Arti | Berasal dari |
| --- | --- | --- |
| `required` | Field wajib diisi (nilai hilang atau string kosong setelah dipangkas) | invalid_type (input undefined) atau too_small string minimum 1 |
| `invalid_type` | Tipe data salah (mis. teks pada field angka) | invalid_type |
| `min_length` | Teks atau larik lebih pendek dari batas minimum | too_small (origin string/array) |
| `max_length` | Teks atau larik lebih panjang dari batas maksimum | too_big (origin string/array) |
| `min_value` | Angka lebih kecil dari batas minimum | too_small (origin number/int) |
| `max_value` | Angka lebih besar dari batas maksimum | too_big (origin number/int) |
| `email_format` | Format alamat email tidak valid | invalid_format (format email) |
| `uuid_format` | Format UUID tidak valid | invalid_format (format uuid) |
| `datetime_format` | Format tanggal-waktu ISO 8601 UTC tidak valid | invalid_format (format datetime) |
| `date_format` | Format tanggal (YYYY-MM-DD) tidak valid | invalid_format (format date) |
| `url_format` | Format URL tidak valid | invalid_format (format url) |
| `regex_format` | Nilai tidak cocok dengan pola yang diwajibkan | invalid_format (format regex) |
| `invalid_option` | Nilai di luar daftar yang diizinkan (enum/literal) | invalid_value |
| `unknown_field` | Properti atau parameter tidak dikenal (`strict()`) | unrecognized_keys |
| `duplicate_value` | Parameter query muncul lebih dari sekali | pemeriksaan parser query |
| `invalid_input` | Tidak cocok dengan salah satu bentuk yang diizinkan | invalid_union |
| `end_after_start` | Waktu selesai harus setelah waktu mulai | custom (refine) |
| `range_too_long` | Rentang waktu melebihi batas endpoint (31 atau 62 hari) | custom (refine) |
| `max_offset` | Halaman terlalu dalam (`page × per_page` melebihi 50.000); persempit dengan filter | custom (refine) |
| `class_required` | Kelas wajib diisi bila jenis peminjam MURID | custom (refine) |
| `confirm_mismatch` | Teks konfirmasi tidak cocok | custom (refine) |
| `password_policy` | Kata sandi tidak memenuhi kebijakan (panjang minimum, bukan kata sandi umum) | custom (refine) atau Better Auth |
| `password_pwned` | Kata sandi ditemukan dalam daftar kebocoran | service HIBP |
| `lab_required` | Minimal satu lab harus dipilih untuk peran ini | custom (refine) |
| `setting_unknown` | Kunci pengaturan tidak dikenal | service pengaturan |
| `setting_invalid` | Nilai pengaturan tidak sesuai skema kuncinya | service pengaturan |
| `already_taken` | Nilai unik sudah dipakai (email, kode lab, kode aset, nama folder) | service domain (409) |
| `outside_operating_hours` | Waktu di luar jam operasional lab (07.00–17.00 WIB) | service peminjaman/jadwal (412) |
| `schedule_overlap` | Bentrok dengan jadwal lain; `context` memuat jadwal yang bentrok | service jadwal (409) |
| `rate_limited` | Batas laju terlampaui; `context.retry_after_seconds` | rate limiter (429) |
| `dependency_down` | Dependensi tidak sehat; `field` = nama dependensi | health check (503) |

Pesan `errors[].message` ditulis per kombinasi `rule` dan field di `src/config/validation-messages.ts` (Bahasa Indonesia, mis. `min_length` pada `new_password` → "Kata sandi minimal harus terdiri dari 12 karakter."), bukan dari teks bawaan Zod. Field yang tidak ada di registri memakai pesan generik per `rule`.

### 5.3.1 Pemetaan isu Zod 4 ke `rule` (terverifikasi)

Diuji pada 7 November 2026 dengan `zod/v4` dari paket `zod@3.25.76` (inti Zod **4.0.0**): 38 kasus, semuanya sesuai (setiap isu menghasilkan `rule` dari 31 kata di atas dan `field` `snake_case`). Rilis 4.x yang lebih baru **belum diuji** karena registri npm tidak terjangkau dari lingkungan penyusunan; jalankan ulang tes T-63 setiap kali `zod` dinaikkan.

| Kode isu Zod | Kondisi | `rule` |
| --- | --- | --- |
| `invalid_type` | nilai di `path` pada input asli `undefined` (field tidak dikirim) | `required` |
| `invalid_type` | selain itu, termasuk `null`, `expected: "int"` (bilangan pecahan), dan `NaN` hasil `z.coerce.number()` | `invalid_type` |
| `too_small` | `origin: "string"` dan `minimum: 1` | `required` |
| `too_small` | `origin` `string`, `array`, atau `set` | `min_length` |
| `too_small` | `origin` `number`, `int`, `bigint`, atau `date` (juga `positive()`: `minimum: 0`, tidak inklusif) | `min_value` |
| `too_big` | `origin` `string`, `array`, atau `set` | `max_length` |
| `too_big` | `origin` `number`, `int`, `bigint`, atau `date` | `max_value` |
| `invalid_format` | `format`: `email`, `uuid`, `datetime`, `date`, `url` | `email_format`, `uuid_format`, `datetime_format`, `date_format`, `url_format` |
| `invalid_format` | format lain (`regex`, `starts_with`, dan seterusnya) | `regex_format` |
| `invalid_value` | `z.enum` dan `z.literal` | `invalid_option` |
| `unrecognized_keys` | `z.strictObject`: satu item **per kunci** di `keys`, `field` = path induk + kunci | `unknown_field` |
| `invalid_union` | `z.union` dan `z.discriminatedUnion` (field = path ke diskriminator) | `invalid_input` |
| `custom` | `issue.params.rule` bila ada di kosakata; selain itu `invalid_input` | nilai `params.rule` |
| lainnya | `not_multiple_of`, `invalid_key`, `invalid_element` | `invalid_input` (pengaman; belum dipakai DTO mana pun) |

Temuan pengujian yang menentukan rancangan pemeta:

1. Isu Zod 4 **tidak** membawa `received`, dan `input` hanya ada bila `reportInput: true`. Pemeta menelusuri objek input asli lewat `issue.path` untuk membedakan `required` dari `invalid_type`. `reportInput` **tidak** diaktifkan karena akan memasukkan nilai mentah (termasuk kata sandi) ke objek galat yang dapat masuk log atau Sentry.
2. Pada `unrecognized_keys`, `path` menunjuk ke objek induk dan kunci tak dikenal ada di `keys`; karena itu pemeta mengembalikan **daftar** item.
3. `z.number().int()` atau `z.int()` pada `1.5` berkode `invalid_type` (`expected: "int"`), bukan `too_small` atau `invalid_format`; `rule` tetap `invalid_type` dan kalimat "harus bilangan bulat" dibedakan lewat `validation-messages.ts` per field.
4. `z.iso.datetime()` bawaan hanya menerima akhiran `Z` dan menolak `+07:00`, sejalan dengan aturan UTC pada `datetime_format`.
5. `params: { rule }` terbaca pada isu `custom` yang dibuat lewat `refine`, `superRefine`, dan `check`. `rule` di luar kosakata jatuh ke `invalid_input` dan membuat T-63 gagal.
6. Satu field dapat menghasilkan beberapa isu (mis. `min_length` dan `regex_format`); semuanya dikirim apa adanya.
7. API yang dipakai: `error.issues` (bukan `error.errors`) dan `z.strictObject()` untuk kode baru (`.strict()` masih berfungsi pada 4.0).

Implementasi acuan (`src/lib/api/zod-issues.ts`). Cuplikan ini dijalankan apa adanya terhadap 38 kasus tersebut dan lulus `tsc --strict`; `VALIDATION_RULES` adalah `ReadonlySet` dari 31 `rule`:

```ts
import { VALIDATION_RULES, type ValidationRule } from '@/config/validation-rules'

type IssueLike = {
  code: string
  path: PropertyKey[]
  origin?: string
  minimum?: number | bigint
  inclusive?: boolean
  format?: string
  keys?: string[]
  params?: Record<string, unknown>
}
export type ErrorItem = { field: string | null; rule: ValidationRule }

const FORMAT_RULES: Record<string, ValidationRule> = {
  email: 'email_format', uuid: 'uuid_format', datetime: 'datetime_format',
  date: 'date_format', url: 'url_format',
}
const SIZED = new Set(['string', 'array', 'set'])
const NUMERIC = new Set(['number', 'int', 'bigint', 'date'])

const getIn = (input: unknown, path: PropertyKey[]) =>
  path.reduce<unknown>((acc, k) => (acc == null ? undefined : (acc as Record<PropertyKey, unknown>)[k]), input)
const toField = (path: PropertyKey[]) => (path.length ? path.map(String).join('.') : null)

export function zodIssueToErrorItems(issue: IssueLike, input: unknown): ErrorItem[] {
  const field = toField(issue.path)
  const item = (rule: ValidationRule, f: string | null = field): ErrorItem => ({ field: f, rule })
  switch (issue.code) {
    case 'invalid_type':
      return [item(getIn(input, issue.path) === undefined ? 'required' : 'invalid_type')]
    case 'too_small':
      if (issue.origin === 'string' && Number(issue.minimum) === 1 && issue.inclusive) return [item('required')]
      return [item(SIZED.has(issue.origin ?? '') ? 'min_length' : NUMERIC.has(issue.origin ?? '') ? 'min_value' : 'invalid_input')]
    case 'too_big':
      return [item(SIZED.has(issue.origin ?? '') ? 'max_length' : NUMERIC.has(issue.origin ?? '') ? 'max_value' : 'invalid_input')]
    case 'invalid_format':
      return [item(FORMAT_RULES[issue.format ?? ''] ?? 'regex_format')]
    case 'invalid_value':
      return [item('invalid_option')]
    case 'unrecognized_keys':
      return (issue.keys ?? []).map((k) => item('unknown_field', field ? `${field}.${k}` : k))
    case 'custom': {
      const rule = issue.params?.rule
      return [item(typeof rule === 'string' && VALIDATION_RULES.has(rule as ValidationRule) ? (rule as ValidationRule) : 'invalid_input')]
    }
    default: // invalid_union, not_multiple_of, invalid_key, invalid_element
      return [item('invalid_input')]
  }
}
```

---

## 6. Header standar

### 6.1 Request

| Header | Wajib | Keterangan |
| --- | --- | --- |
| `Cookie` | Ya (non-publik) | Kuki sesi `__Secure-simlab.session_token` (HTTPS) atau `simlab.session_token` (lokal HTTP) [VERIFIKASI `advanced.cookiePrefix`]; kuki cache sesi `…session_data`; kuki 2FA sementara `…two_factor` |
| `Origin` | Ya (non-GET) | Harus sama dengan `APP_URL` |
| `If-None-Match` | Tidak | ETag dari respons sebelumnya; cocok → 304 (dokumen 06) |
| `X-Request-Id` | Tidak | `[A-Za-z0-9_-]{8,64}`; bila kosong/invalid, server membuat `req_…` |
| `Idempotency-Key` | Pada form publik; opsional lain | 8–64 karakter; berlaku 24 jam |
| `Accept` | Tidak | `application/json` |
| `Accept-Encoding` | Otomatis | Kompresi oleh Caddy |
| `Range` | Tidak | Berkas besar [OPSIONAL] |
| `Upstash-Signature` | Hanya `POST /jobs/{name}` | Driver antrean HTTP [OPSIONAL] |
| `Authorization: Bearer` | Hanya `GET /health/details` | Token internal |

### 6.2 Response

| Header | Kapan | Keterangan |
| --- | --- | --- |
| `ETag` | GET JSON dapat di-cache, berkas | Validator lemah (`W/"…"`) |
| `Cache-Control` | Selalu | `private, no-cache` / `private, max-age=86400, immutable` / `no-store` |
| `Vary` | GET pribadi | `Cookie, Accept-Encoding` |
| `X-Request-Id` | Selalu | Sama dengan `request_id` pada isi respons (format `req-<UUID v4>`); klien boleh mengirimnya, dipakai bila formatnya valid, selain itu diganti nilai baru |
| `Server-Timing` | GET | `app;dur=…, db;dur=…, cache;desc="HIT\|MISS\|BYPASS"` |
| `X-Cache` | GET JSON | `HIT`, `MISS`, `STALE`, `BYPASS` |
| `RateLimit-Limit`, `RateLimit-Remaining`, `RateLimit-Reset` | Endpoint dibatasi | Sisa kuota jendela berjalan |
| `Retry-After` | 429, 503, 202 | Detik |
| `Location` | 201, 202, 3xx | URL sumber daya/status/tujuan |
| `Content-Disposition` | Berkas, ekspor | `inline` untuk gambar; `attachment; filename*=UTF-8''…` lainnya |
| `X-Content-Type-Options` | Selalu | `nosniff` |
| `Content-Security-Policy`, `Strict-Transport-Security`, `Referrer-Policy`, `Permissions-Policy`, `X-Frame-Options` | Semua halaman | Dari `next.config.ts`/`proxy.ts` (SDD 11.2) |
| `Clear-Site-Data` | Respons `sign-out` | `"cache", "storage"` [VERIFIKASI dukungan browser] |
| `Allow` | 405 | Metode yang diizinkan |
| `Deprecation`, `Sunset` | Endpoint yang akan dihapus | Bagian 12 |

### 6.3 Kuki

| Kuki | Isi | Atribut |
| --- | --- | --- |
| `__Secure-simlab.session_token` | Token sesi Better Auth | `HttpOnly; Secure; SameSite=Lax; Path=/`; 7 hari, diperbarui 1×/hari |
| `__Secure-simlab.session_data` | Cache sesi 60 detik (cookie cache) | idem |
| `__Secure-simlab.two_factor` | Penanda verifikasi 2FA yang menunggu | Berumur pendek |

Tidak ada kuki yang dibaca JavaScript. Tidak ada token di `localStorage`.

---

## 7. Paginasi, urutan, filter, pencarian

### 7.1 Paginasi halaman

| Aspek | Ketentuan |
| --- | --- |
| Parameter | `page` (bilangan bulat ≥ 1, bawaan 1) dan `per_page` (1–100, bawaan 10). Keduanya opsional |
| Respons | Objek `pagination` di tingkat atas amplop (di samping `data`): `current_page`, `per_page`, `total_items`, `total_pages`, `links.previous`, `links.next` |
| `total_items` | Jumlah baris yang cocok dengan filter **dan** lab scope (`COUNT(*)` eksak; satu query tambahan, dijalankan paralel dengan query data) |
| `total_pages` | `ceil(total_items / per_page)`; `0` bila `total_items` = 0 |
| `links` | URL **absolut** yang dibangun dari `APP_URL` (tidak pernah dari header `Host`/`X-Forwarded-Host`), memuat semua filter dan urutan yang sama, hanya `page` yang berubah; `per_page` selalu disertakan; parameter diurutkan alfabetis agar stabil. `previous` = `null` di halaman 1; `next` = `null` di halaman terakhir |
| Urutan stabil | `ORDER BY <kolom sort>, id` (pemecah seri `id`), agar halaman tidak tumpang tindih |
| Batas kedalaman | `page × per_page` ≤ 50.000 [USULAN]; lebih dalam → **422** `rule: max_offset` (persempit dengan filter atau rentang waktu). Mencegah `OFFSET` yang mahal |
| Daftar kosong | 200, `data: []`, `total_items: 0`, `total_pages: 0`, `previous` dan `next` `null` |
| Halaman di luar rentang | 200, `data: []`; `previous` menunjuk halaman terakhir (bila `total_pages` > 0), `next` `null`. Bukan 404 |
| Nilai tidak valid | `page` < 1, `per_page` > 100, atau bukan bilangan bulat → 422 (`min_value`, `max_value`, `invalid_type`) |
| Daftar kecil | Tanpa paginasi dan **tanpa** kunci `pagination` (`labs`, `asset-categories`, `schedules` per rentang, `settings`): seluruh isi dalam `data` |
| Folder dokumen | `GET /documents`: `data` = `{ folder, breadcrumbs, folders, documents }`; paginasi berlaku pada `documents`, `folders` utuh; `pagination` tetap di tingkat atas |
| Riwayat aktivitas | `GET /audit-logs` memakai jendela bawaan **30 hari terakhir** bila `from` kosong, agar `COUNT(*)` hanya menyentuh partisi bulan yang relevan [USULAN] |
| Cache | `page` dan `per_page` bagian dari query kanonik (kunci ETag dan Redis); tag invalidasi sama untuk semua halaman. Entri cache menyimpan `data` + `pagination` (bukan seluruh amplop) |
| Klien | `useQuery` dengan `queryKey` memuat `page` dan `per_page`, `placeholderData: keepPreviousData`; halaman berikutnya di-prefetch bila `links.next` ada; `page` dan `per_page` disinkronkan ke URL (nuqs); komponen tabel memakai `total_pages` |

Konsekuensi yang diterima (ADR-30): baris yang ditambahkan atau dihapus saat pengguna berpindah halaman dapat menggeser isi halaman (duplikat atau terlewat) dan `COUNT(*)` menambah satu query per daftar; di skala sekolah ini (ribuan baris) biayanya kecil dan dikendalikan oleh batas kedalaman, jendela bawaan riwayat aktivitas, dan indeks `(kolom sort, id)`. Bila riwayat aktivitas melampaui ±1 juta baris, tinjau kembali (risiko R-A16).

### 7.2 Urutan, filter, pencarian

| Aspek | Ketentuan |
| --- | --- |
| Urutan | `?sort=kolom` (naik) atau `?sort=-kolom` (turun), nama kolom `snake_case` (`-created_at`); hanya **kolom whitelist** per endpoint (tertulis pada `x-sortable-columns`); satu kolom + `id` sebagai pemecah seri; kolom di luar whitelist → 422 `invalid_option` |
| Filter | Parameter terpisah per field (`status`, `condition`, `lab_id`, `category_id`); enum divalidasi; tidak ada ekspresi bebas |
| Rentang waktu | `from` (inklusif) dan `to` (eksklusif), ISO 8601 UTC; batas maksimum per endpoint (ketersediaan 31 hari, jadwal 62 hari) → 422 `range_too_long` bila lebih |
| Pencarian | `q` 2–100 karakter; nama aset memakai `pg_trgm`; karakter khusus di-escape |
| Lab | `lab_id` opsional; kosong = semua lab **dalam lab scope**; lab di luar scope = 404 |
| Arsip | `archived=false` (bawaan) atau `true` pada peminjaman |
| State URL | Filter/urutan/halaman pada UI disinkronkan ke URL (nuqs) dan dipetakan satu-satu ke parameter di atas |

---

## 8. Timeout untuk semua aksi

### 8.1 Prinsip

1. **Setiap operasi I/O memiliki batas waktu**; tidak ada `await` tanpa batas (database, Redis, storage, SMTP, HTTP keluar, job).
2. **Hierarki**: batas klien > deadline handler > timeout dependensi. Dependensi menyerah **sebelum** handler, dan handler menyerah **sebelum** klien, supaya galat selalu terkendali dan bermakna (`ERR_DEADLINE_EXCEEDED`) alih-alih pemutusan koneksi.
3. Timeout dipilih per **kelas operasi**, bukan per endpoint; operasi baru memilih kelas yang ada (Bagian 8.3).
4. **Retry hanya untuk operasi aman**: GET boleh diulang otomatis (maks 2); mutasi tidak pernah diulang otomatis kecuali memakai `Idempotency-Key`.
5. Timeout bukan pengganti rate limit atau anggaran query; ia pagar terakhir.

### 8.2 Timeout per lapisan

| Lapisan | Pengaturan | Nilai [USULAN] | Catatan |
| --- | --- | --- | --- |
| Browser `fetch` | `AbortSignal.timeout(clientMs)` digabung dengan sinyal TanStack (`AbortSignal.any`) | Per kelas (Bagian 8.3) | Galat `TimeoutError` dipetakan ke `ERR_DEADLINE_EXCEEDED` di klien |
| Caddy | `servers { timeouts { read_header 10s read_body 120s idle 120s } }`; `reverse_proxy { transport http { dial_timeout 5s response_header_timeout 60s } }`; rute `/api/v1/exports/*` dan `/files/*` memakai `response_header_timeout 150s`; `/api/v1/events` memakai `flush_interval -1` | seperti kiri | `write` tidak dibatasi agar streaming tidak terputus [VERIFIKASI sintaks Caddy] |
| Node HTTP (server Next.js) | `keepAliveTimeout` 65 s, `headersTimeout` 66 s, `requestTimeout` 120 s | seperti kiri | `keepAliveTimeout` > idle Caddy agar tidak ada race 502; pengaturan lewat variabel/opsi server standalone [VERIFIKASI] |
| **Handler (deadline)** | `withDeadline(ctx, ms)`: `AbortController` + `Promise.race`; menghasilkan 504 / `ERR_DEADLINE_EXCEEDED` | Per kelas (Bagian 8.3) | Sinyal diteruskan ke fetch keluar, Redis, dan storage |
| PostgreSQL (pool) | `statement_timeout` 10 s (default koneksi), `lock_timeout` 5 s, `idle_in_transaction_session_timeout` 20 s; `connectionTimeoutMillis` 3 s | seperti kiri | Opsi koneksi di adapter pool Prisma [VERIFIKASI] |
| PostgreSQL (transaksi) | `SET LOCAL statement_timeout` = deadline kelas − 3 s; Prisma interaktif `maxWait` 3 s dan `timeout` = deadline kelas − 1 s | Q_HEAVY 9 s, M_STD 12 s, M_HEAVY 42 s | Database menyerah lebih dulu daripada handler |
| Redis (cache dan inti) | `connectTimeout` 2 s; `commandTimeout` 300 ms (cache) / 1 s (inti); `maxRetriesPerRequest` 1 | seperti kiri | **Jangan** set `commandTimeout` pada koneksi worker BullMQ (perintah blocking) [VERIFIKASI] |
| Storage S3 (SeaweedFS) | `connectionTimeout` 2 s; `requestTimeout` 15 s (HEAD, DELETE, presign tidak butuh jaringan); unggah multipart oleh worker 120 s per bagian | seperti kiri | Unggah pengguna langsung ke storage (presigned POST), bukan lewat app |
| SMTP (Nodemailer) | `connectionTimeout` 10 s, `greetingTimeout` 10 s, `socketTimeout` 30 s | seperti kiri | Dijalankan job `send-email` (batas job 45 s) |
| HaveIBeenPwned | 2 s; gagal ⇒ lewati pemeriksaan (fail-open, dicatat) | seperti kiri | Kebijakan password panjang ≥ 12 tetap berlaku |
| Captcha (Turnstile) | 3 s; gagal ⇒ **tolak** dengan 503 (fail-closed) | seperti kiri | Form publik tidak boleh terbuka tanpa captcha |
| Job BullMQ | Pembungkus `withJobTimeout(ms)` per job (BullMQ tidak memiliki opsi timeout per job bawaan [VERIFIKASI]); `lockDuration` 30 s (diperbarui otomatis) | Bagian 8.4 | Gagal timeout ⇒ retry dengan backoff |
| Shutdown | `stop_grace_period` 30 s; baca `08_CONCURRENCY.md` Bagian 9 | 30 s | Permintaan berjalan diberi waktu selesai |

### 8.3 Kelas timeout

| Kelas | Abort klien (ms) | Deadline server (ms) | Dipakai untuk |
| --- | --- | --- | --- |
| `Q_FAST` | 8.000 | 5.000 | Detail, pencarian ringan, ketersediaan |
| `Q_LIST` | 10.000 | 8.000 | Daftar dengan filter dan paginasi |
| `Q_HEAVY` | 15.000 | 12.000 | Agregat dashboard, riwayat metrik, pencarian dokumen, riwayat aktivitas |
| `M_STD` | 20.000 | 15.000 | Mutasi biasa (Server Action): buat, ubah, setujui, batalkan |
| `M_HEAVY` | 60.000 | 45.000 | Mutasi besar: impor massal, jadwal berulang (seri) |
| `AUTH` | 15.000 | 10.000 | Login, verifikasi 2FA, reset password (hash Argon2id + HIBP) |
| `SIGN` | 10.000 | 8.000 | Penandatanganan unggahan dan pengalihan unduhan |
| `FILE` | 120.000 | 120.000 | Streaming berkas lewat rute berkas (idle 30 detik) |
| `EXPORT` | 150.000 | 120.000 | Ekspor CSV/XLSX sinkron (stream) |
| `PUBLIC` | 30.000 | 20.000 | Form publik tanpa sesi (captcha 3 detik) |
| `HEALTH` | 3.000 | 2.000 | Health check |
| `STREAM` | tanpa batas | tanpa batas | Koneksi panjang (SSE); tanpa deadline, ada heartbeat |

Nilai **Abort klien** adalah batas di browser (`AbortSignal.timeout`); **Deadline server** di handler. Selisihnya memberi ruang bagi jaringan dan serialisasi agar galat yang sampai ke pengguna selalu dari server (504 dengan `request_id`), bukan pemutusan klien yang membingungkan. `STREAM` dan `FILE` tidak memiliki deadline total: `FILE` memakai batas **idle** 30 detik antar-chunk, `STREAM` memakai heartbeat.

Pembacaan di luar transaksi tidak dapat memakai `SET LOCAL`, sehingga mengandalkan default koneksi 10 detik: query yang lebih lambat daripada deadline kelasnya tetap dihentikan database paling lambat pada 10 detik (handler sudah menjawab 504 lebih dulu). Batas `statement_timeout` transaksi per kelas (deadline − 3 detik): `Q_FAST` 2 s, `Q_LIST` 5 s, `Q_HEAVY` 9 s, `M_STD` 12 s, `M_HEAVY` 42 s, `AUTH` 7 s, `SIGN` 5 s, `PUBLIC` 17 s.

### 8.4 Timeout per operasi

Seluruh operasi (29 GET, 49 Server Action, 10 rute khusus, 22 endpoint Better Auth, dan 11 job) beserta kelasnya ada di **Lampiran A**. Ringkas per kelas:

| Kelas | Isi |
| --- | --- |
| `Q_FAST` | Detail (`*.get`), referensi (`labs`, kategori, pengaturan), `me`, ketersediaan, QR, monitor saat ini, penggunaan storage, `archive-check`, status job ekspor |
| `Q_LIST` | Daftar berpaginasi (aset, peminjaman, laporan, dokumen, pengguna), jadwal rentang, riwayat aset |
| `Q_HEAVY` | `dashboard.summary`, `monitoring.history`, `documents.search`, `audit.list` |
| `M_STD` | Semua mutasi biasa (buat, ubah, setujui, tolak, batalkan, tandai selesai, hapus, pulihkan, serah terima, pengembalian, laporan, pengaturan) |
| `M_HEAVY` | `assets.importPreview/importCommit`, `schedules.create/update/cancel` (seri) |
| `AUTH` | Login, verifikasi 2FA, reset password, set password awal, magic link |
| `SIGN` | `storage.initUpload`, `storage.confirmUpload`, unduhan dokumen |
| `FILE` | `GET /files/{objectId}` |
| `EXPORT` | `GET /exports/{kind}` |
| `PUBLIC` | Form laporan publik dan cek status |
| `HEALTH` | `/health`, `/health/details` |
| `STREAM` | `/events` (opsional) |

### 8.5 Perilaku saat timeout

| Sisi | Perilaku |
| --- | --- |
| Handler GET | 504 `ERR_DEADLINE_EXCEEDED`, `Retry-After` tidak diberikan; klien boleh mengulang (maks 2 kali, jeda 500 ms lalu 1,5 detik, dengan *jitter*) |
| Server Action | Hasil `status: "error"`, `code: 504`, `error_code: ERR_DEADLINE_EXCEEDED`. **Pekerjaan dapat terus berjalan** (pembatalan bersifat kooperatif); transaksi dibatalkan oleh `statement_timeout`/`timeout` Prisma, sehingga tidak ada commit parsial. Efek samping (email, job) dikirim **setelah commit**, jadi timeout sebelum commit tidak mengirim apa pun. UI menampilkan "Permintaan terlalu lama" dan menawarkan **cek ulang** (muat ulang data) sebelum mengulang; aksi idempoten (`Idempotency-Key`) boleh diulang langsung |
| Klien (abort) | `TimeoutError` → toast Bahasa Indonesia dengan tombol coba lagi; data cache lama tetap tampil (kelas yang mengizinkan) |
| Job | Dibatalkan lewat `AbortSignal`, dicatat, retry dengan backoff eksponensial (maks 5) lalu dead-letter + Sentry |

---

## 9. Idempotensi, rate limit, dan percobaan ulang

### 9.1 Idempotensi

| Jalur | Mekanisme |
| --- | --- |
| Server Action | Field `idempotency_key` pada `bookings.create`, `loans.create`, `assets.importCommit`, `users.resendInvite` |
| Form publik | Header `Idempotency-Key` |
| Perilaku | Disimpan di Redis inti `idem:{key}` 24 jam bersama hash isi dan hasil (`code`, `message`, `data`; **tanpa** `request_id` dan `timestamp`). Kunci sama + isi sama ⇒ hasil semula (tanpa efek ganda) dengan `request_id` dan `timestamp` **baru**; kunci sama + isi beda ⇒ **409** `ERR_IDEMPOTENCY_KEY_REUSED`; permintaan serupa yang masih berjalan ⇒ 409 `ERR_IDEMPOTENCY_KEY_REUSED` dengan `errors[0].context.in_progress = true` |
| Klien | Membuat kunci (UUID) saat form dibuka dan memakainya ulang pada coba-lagi; kunci baru hanya setelah sukses atau perubahan isi |

### 9.2 Rate limit

| Kebijakan | Kunci | Batas [USULAN] | Status | Header |
| --- | --- | --- | --- | --- |
| `/sign-in/email` | IP | 5 / 15 menit | 429 | `Retry-After` |
| `/request-password-reset` | IP | 3 / jam | 429 | idem |
| `/two-factor/verify-*` | IP | 5 / 5 menit | 429 | idem |
| `/magic-link/verify` | IP | 10 / jam | 429 | idem |
| API umum (login) | pengguna | 300 / menit | 429 | `RateLimit-*`, `Retry-After` |
| `invite-resend` | email target | 5 / hari | `status: "error"`, `ERR_RATE_LIMITED` | `errors[0].context.retry_after_seconds` |
| `public-report` | hash IP | 5 / jam | 429 | idem |
| `public-status` | hash IP | 30 / jam | 429 | idem |
| `upload-init` | pengguna | 60 / jam | `ERR_RATE_LIMITED` | `errors[0].context.retry_after_seconds` |
| `export` | pengguna | 10 / jam | 429 | idem |

Mekanisme dan fallback tidak berubah dari SDD 11.6 (Better Auth `rateLimit` untuk jalur auth; `rate-limiter-flexible` untuk jalur lain).

### 9.3 Percobaan ulang di klien

| Kondisi | GET | Mutasi |
| --- | --- | --- |
| Galat jaringan, 502, 503, 504 | Ulang maks 2×, jeda 500 ms lalu 1.500 ms + jitter; hormati `Retry-After` | Tidak; kecuali memakai kunci idempoten |
| 429 | Tunggu `Retry-After`, lalu 1× | Tidak |
| 4xx lain | Tidak | Tidak |
| 401 | Arahkan ke login (tanpa ulang) | Sama |

---

## 10. Kerangka `defineRoute` dan `runAction`

### 10.1 `defineRoute` (satu pintu semua Route Handler REST)

```ts
// src/lib/api/define-route.ts (kontrak)
export const GET = defineRoute({
  id: 'assets.list',                                  // kunci registri: OpenAPI, cache, timeout, anggaran query
  method: 'GET',
  query: assetListQuerySchema,                        // Zod strict
  permission: ['asset', 'read'],
  cache: { class: 'LISTP', tags: ({ actor, query }) => tagsForAssets(actor, query.lab_id) },
  timeout: 'Q_LIST',
  message: 'Data aset berhasil diambil.',             // pesan sukses tetap (Lampiran D)
  handler: ({ actor, query, signal }) => assetQueries.list(actor, query, { signal }),   // hanya memanggil service; mengembalikan { data, total_items? } (total_items hanya daftar berpaginasi)
});
```

Urutan eksekusi (satu implementasi, diuji sekali):

```text
request_id → deadline(kelas) → rate limit kunci IP (hanya rute publik, sebelum sesi) → getActor (401) → 2FA policy
→ assertPermission (403) → rate limit kunci pengguna (API umum) → validasi Zod strict (422)
→ resolusi lab scope (404 bila lab_id di luar scope)
→ [cache] ETag/If-None-Match (304) → cache Redis (menyimpan data + pagination) → handler → DTO → buildSuccess (message, request_id, timestamp baru; pagination dari page, per_page, total_items)
→ header (ETag, Cache-Control, Vary, Server-Timing, X-Cache, RateLimit-*) → log + metrik
Kesalahan: AppError → buildError(error_code, errors) dengan status dari katalog; tak terduga → 500 ERR_INTERNAL_SERVER_ERROR generik + Sentry (debug hanya development)
```

Registri `defineRoute` + `runAction` adalah **sumber** `09_openapi.json` (Bagian 11).

### 10.2 `runAction` (diperbarui v1.6; amplop v1.7)

```text
request_id → deadline(M_STD|M_HEAVY|SIGN|AUTH)
→ getActor → assertTwoFactorPolicy → assertPermission → Zod strict → lab scope
→ rate limit (kunci pengguna atau email target, bila ada) → idempotensi (bila ada kunci) → service (transaksi: SET LOCAL statement_timeout, mutasi, audit)
→ commit → invalidateTags(invalidates(actor,data), 'action')     ← sebelum hasil dikembalikan (dokumen 06, Bagian 8)
→ enqueue email/job (setelah commit) → ActionResult = buildSuccess(message, data, { code: 200|201 }) + invalidated_tags
Kesalahan: AppError → buildError (transport 200, `code` semantik); deadline → ERR_DEADLINE_EXCEEDED; tak terduga → ERR_INTERNAL_SERVER_ERROR + Sentry
```

Opsi `runAction` ditambah `timeout: 'M_STD' | 'M_HEAVY' | 'SIGN' | 'AUTH'` (bawaan `M_STD`), `rateLimit?`, dan `idempotent?`. Pemeriksaan guard tetap satu implementasi (`services/access/guards.ts`).

---

## 11. OpenAPI (`09_openapi.json`)

### 11.1 Isi berkas

| Bagian | Isi |
| --- | --- |
| Versi dan format | **OpenAPI 3.1.0**, **JSON** (JSON Schema 2020-12 penuh) |
| `info`, `servers`, `tags` | Deskripsi konvensi, server produksi (`https://{host}`) dan lokal, 20 tag |
| `paths` | **61 operasi**: 29 GET baca + 10 rute khusus (berkas, unduh, ekspor, status job ekspor, SSE, dua form publik, penerima job, dua health check) + 22 endpoint Better Auth |
| Parameter | `in: query` (filter, paginasi, urutan), `in: path` (ID), `in: header` (`If-None-Match`, `X-Request-Id`, `Idempotency-Key`, `Origin`, `Range`), `in: cookie` (kuki sesi pada `/me`, kuki 2FA pada verifikasi 2FA) |
| Respons | Header (`ETag`, `Cache-Control`, `Vary`, `X-Request-Id`, `Server-Timing`, `X-Cache`, `RateLimit-*`, `Retry-After`, `Location`), status 2xx/3xx/4xx/5xx dengan contoh, `304` bersama |
| `components.schemas` | DTO per ERD (`snake_case`, kolom nullable eksplisit), amplop sukses bertipe (`Res*`, `ResList*`), `SuccessEnvelope`, `ActionSuccess`, `ErrorEnvelope`, `ErrorItem`, `DebugInfo`, `Pagination`, `PaginationLinks`, `RequestId`, `Timestamp`, `ErrorCode`, enum |
| `components.securitySchemes` | `sessionCookie` (apiKey in cookie), `internalToken` (bearer), `queueSignature` (header) |
| `x-server-actions` | 49 Server Action: fungsi, berkas, input (JSON Schema), output, permission, audit, tag yang diinvalidasi, timeout, rate limit, idempoten, `success` (kode dan pesan), `error_codes` yang mungkin |
| `x-conventions` | Kelas timeout, kelas cache, timeout job |
| Ekstensi per operasi | `x-permission`, `x-cache`, `x-timeout`, `x-query-budget`, `x-sortable-columns`, `x-rate-limit`, `x-logical-id`, `x-optional`, `x-response-format` (`native-better-auth`), `x-native-format` (skema Better Auth) |

### 11.2 Alur pembuatan

```mermaid
flowchart LR
  Z["Skema Zod di lib/validations"] --> G["scripts/gen-openapi.ts"]
  R["Registri defineRoute dan runAction"] --> G
  T["config/timeouts.ts dan config/cache.ts"] --> G
  G --> J["docs/openapi.json"]
  J --> L["Lint: Redocly atau Spectral"]
  J --> D["CI: regenerasi lalu bandingkan (drift = gagal)"]
  J --> C["Tes kontrak: respons nyata divalidasi terhadap skema"]
```

| Langkah | Ketentuan |
| --- | --- |
| Sumber kebenaran | Skema Zod + registri; **bukan** penulisan tangan. DTO dan amplop dibangkitkan dari skema yang sama dengan validasi runtime |
| Konversi | `z.toJSONSchema` bawaan Zod 4 (terverifikasi pada Zod 4.0.0: `$schema` 2020-12, `additionalProperties: false` untuk `z.strictObject`, `minLength`, `enum`, dan pola `date-time` hanya `Z`) + perakit sendiri; alternatif `@asteasolutions/zod-to-openapi` [VERIFIKASI kompatibilitas versi Zod; tidak dapat diuji di lingkungan penyusunan] |
| Lint | Redocly CLI atau Spectral dengan aturan: operationId unik, semua operasi punya `x-timeout` dan respons 401/403/429/500, tidak ada `$ref` rusak, contoh valid terhadap skema; aturan tambahan v1.7: semua nama properti dan parameter `snake_case` (kecuali skema `x-native-format`), setiap respons JSON 2xx memakai skema amplop (`Res*`), setiap respons error memakai `ErrorEnvelope`, operasi berparameter `page`/`per_page` wajib memuat `pagination` |
| CI (drift) | `pnpm openapi:gen && git diff --exit-code docs/openapi.json` |
| Tes kontrak | Tes integrasi memvalidasi respons nyata (`Ajv` 2020-12) terhadap skema operasi |
| Penyajian | Berkas statis di repo (`docs/openapi.json`); **tidak** disajikan di produksi. Pratinjau lokal dengan Scalar/Swagger UI (dev saja) [OPSIONAL] |
| Pemeriksa yang dipakai saat penyusunan | Berkas `09_openapi.json` pada paket ini diperiksa dengan pemeriksa struktur buatan sendiri (semua `$ref` valid, skema valid terhadap meta-schema 2020-12, contoh cocok skema, parameter path lengkap, operationId unik; **tambahan v1.7**: bentuk dan urutan kunci amplop, pola `request_id` dan `timestamp`, `code` sama dengan status respons, `error_code` dan `message` sama dengan katalog, `total_pages` = ceil(`total_items`/`per_page`), nama `snake_case`); **validator resmi (Redocly dan Spectral) belum dijalankan**: registri paket (npm, PyPI, JSR, GitHub) ditolak kebijakan jaringan lingkungan penyusunan. Sebagai pengganti, berkas ini diperiksa dengan pemeriksa tambahan yang meniru **sebagian** aturan `spectral:oas` dan `recommended` Redocly (0 error, 5 peringatan yang diterima; lihat di bawah tabel). Jalankan `npx @redocly/cli lint 09_openapi.json` dan `npx @stoplight/spectral-cli lint 09_openapi.json` (ruleset `extends: ["spectral:oas"]`) pada mesin yang dapat mengunduh paket [VERIFIKASI] |

**Peringatan yang diterima** (hasil pemeriksa setara; bukan keluaran Redocly atau Spectral asli):

| Aturan setara | Lokasi | Alasan diterima |
| --- | --- | --- |
| `no-ambiguous-paths` (Redocly) | `/bookings/availability` dengan `/bookings/{booking_id}`; `/documents/search` dengan `/documents/{document_id}` | OpenAPI 3.1 mengutamakan path konkret di atas path bertemplat; mengganti nama path akan mengubah dokumen 03, 05, 06, dan 07 tanpa manfaat fungsional |
| `operation-4xx-response` (Redocly) | `GET /health` | Health publik tanpa input; hanya 200 dan 503 |
| `info-license` (Spectral dan Redocly) | `info` | Sistem internal sekolah; lisensi belum diputuskan pemilik produk |
| `contact-properties` (Spectral) | `info.contact` | Belum ada URL kontak resmi; tidak diisi dengan nilai karangan |

### 11.3 Mengapa Server Action tidak ada di `paths`

`paths` menjelaskan kontrak HTTP yang stabil. Server Action memakai identifier internal yang berubah antar-build dan header khusus Next.js; mendokumentasikannya sebagai `POST /…` akan menyesatkan dan mengundang pemanggilan langsung. Ekstensi `x-server-actions` tetap memberi pengembang frontend, QA, dan auditor daftar lengkap input, permission, audit, tag, dan timeout setiap mutasi.

---

## 12. Versioning dan kompatibilitas

| Aspek | Ketentuan |
| --- | --- |
| Versi | `/api/v1`; versi di path. Versi dokumen OpenAPI (`info.version` 1.7.0) mengikuti versi paket |
| Perubahan **kompatibel** (tanpa naik versi) | Menambah properti respons, parameter query opsional, nilai enum baru (klien wajib mengabaikan nilai tak dikenal), endpoint baru, kode `error_code` baru, nilai `rule` baru |
| Perubahan **tidak kompatibel** | Menghapus/mengganti nama properti, mengubah tipe, memperketat validasi yang sudah ada, mengubah arti status → `/api/v2` berdampingan |
| Penghentian | `Deprecation: true` dan `Sunset: <tanggal>` pada respons; masa transisi minimal 2 bulan [USULAN] |
| Peralihan v1.6 → v1.7 | v1.7 mengganti amplop (`ok`/`meta` → `status`/`code`/`request_id`), paginasi kursor → halaman, nama `camelCase` → `snake_case`, dan `appCode` → `error_code`. Karena v1.6 belum diimplementasikan dan tidak ada konsumen di luar UI sendiri, perubahan ini **tidak** membuka `/api/v2`; aturan kompatibilitas di atas berlaku sejak v1.7 |
| Deploy dan cache | `BUILD_ID` pada ETag memaksa validasi ulang setelah deploy; entri IndexedDB berversi |
| Skew protection | Klien lama yang memanggil Server Action baru ditangani Next.js [VERIFIKASI skew protection]; GET `/api/v1` bersifat kompatibel mundur dalam satu versi |

---

## 13. Contoh lengkap

Semua contoh memakai format yang sama dengan Bagian 3: `status`, `code`, `message`, `request_id`, `timestamp`, lalu `data` (sukses) atau `error_code` dan `errors` (galat). Nilai `request_id` dan `timestamp` dihasilkan server pada setiap respons; contoh di bawah hanya ilustrasi.

### 13.1 GET dengan ETag dan paginasi

```http
GET /api/v1/assets?lab_id=018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01&condition=BAIK&sort=-created_at&page=1&per_page=10 HTTP/1.1
Host: simlab.example.sch.id
Cookie: __Secure-simlab.session_token=…
Accept: application/json
X-Request-Id: req-9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d
```

```http
HTTP/1.1 200 OK
Content-Type: application/json; charset=utf-8
ETag: W/"3f9c1a7e5b2d4c60a1e8d2"
Cache-Control: private, no-cache
Vary: Cookie, Accept-Encoding
X-Request-Id: req-9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d
X-Cache: HIT
Server-Timing: cache;desc="HIT";dur=1.4, db;dur=0, app;dur=6.2
RateLimit-Limit: 300
RateLimit-Remaining: 297
RateLimit-Reset: 41
```

```json
{
  "status": "success",
  "code": 200,
  "message": "Data aset berhasil diambil.",
  "request_id": "req-9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "timestamp": "2026-11-05T07:57:00Z",
  "data": [
    {
      "id": "018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01",
      "asset_code": "TKJ1-PC-0007",
      "name": "PC Desktop",
      "condition": "BAIK",
      "status": "TERSEDIA",
      "created_at": "2026-11-02T01:00:00Z"
    }
  ],
  "pagination": {
    "current_page": 1,
    "per_page": 10,
    "total_items": 142,
    "total_pages": 15,
    "links": {
      "previous": null,
      "next": "https://simlab.example.sch.id/api/v1/assets?condition=BAIK&lab_id=018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01&page=2&per_page=10&sort=-created_at"
    }
  }
}
```

Contoh memperpendek objek `data` (hanya beberapa field) agar mudah dibaca; bentuk lengkap ada pada skema `Asset` di dokumen 09. Pada `links.next`, parameter query diurutkan alfabet (kanonik) dan memakai `APP_URL` sebagai basis.

Permintaan berikutnya (validator cocok ⇒ tanpa isi):

```http
GET /api/v1/assets?lab_id=018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01&condition=BAIK&sort=-created_at&page=1&per_page=10 HTTP/1.1
Cookie: __Secure-simlab.session_token=…
If-None-Match: W/"3f9c1a7e5b2d4c60a1e8d2"
```

```http
HTTP/1.1 304 Not Modified
ETag: W/"3f9c1a7e5b2d4c60a1e8d2"
Cache-Control: private, no-cache
Vary: Cookie, Accept-Encoding
X-Request-Id: req-4c0e7a52-8f1d-4b6a-9e3c-2d5f7a9b1c3e
Server-Timing: cache;desc="ETAG";dur=0.9, app;dur=2.1
```

Respons 304 **tidak** memakai amplop dan tidak berisi isi (Bagian 3.7). `ETag` dihitung dari data dan paginasi saja, tidak dari `request_id`, `timestamp`, atau `message`, sehingga tetap sama antar permintaan.

### 13.2 Galat validasi (422)

```json
{
  "status": "error",
  "code": 422,
  "message": "Proses gagal karena kesalahan input atau validasi.",
  "error_code": "ERR_VALIDATION_FAILED",
  "request_id": "req-7c2da4a1-1b2c-4d4e-8f6a-7b8c9d0e1f2a",
  "timestamp": "2026-11-05T07:57:05Z",
  "errors": [
    { "field": "per_page", "rule": "max_value", "message": "Nilai per_page maksimal 100." },
    { "field": "sort", "rule": "invalid_option", "message": "Kolom urutan tidak diizinkan." }
  ]
}
```

Contoh ini berasal dari `GET /api/v1/assets?per_page=500&sort=harga`. Nilai `rule` berasal dari kosakata tertutup (Bagian 5.3), `message` per field dari `validation-messages.ts`, dan `field` memakai jalur `snake_case` (mis. `items.0.quantity`).

### 13.3 Galat bentrok jadwal (hasil Server Action)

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

Hasil Server Action dikirim dengan transport HTTP 200; `code` pada isi tetap bermakna (409) dan menentukan perilaku klien. Pada aksi sukses, hasil memuat tambahan `invalidated_tags` dan `redirect_to` (Bagian 3.3).

### 13.4 Rate limit (REST)

```http
HTTP/1.1 429 Too Many Requests
Content-Type: application/json; charset=utf-8
Cache-Control: no-store
Retry-After: 41
RateLimit-Limit: 300
RateLimit-Remaining: 0
RateLimit-Reset: 41
```

```json
{
  "status": "error",
  "code": 429,
  "message": "Terlalu banyak permintaan. Coba lagi nanti.",
  "error_code": "ERR_RATE_LIMITED",
  "request_id": "req-5a8d2e7f-3b4c-4d1e-9f0a-6b7c8d9e0f1a",
  "timestamp": "2026-11-05T08:03:40Z",
  "errors": [
    { "field": null, "rule": "rate_limited", "message": "Terlalu banyak permintaan. Coba lagi nanti.", "context": { "retry_after_seconds": 41 } }
  ]
}
```

### 13.5 Ekspor besar (202)

```http
GET /api/v1/exports/assets?format=xlsx&lab_id=018f3b2e-7c1a-7d3e-9a41-5b6c7d8e9f01 HTTP/1.1

HTTP/1.1 202 Accepted
Location: /api/v1/exports/jobs/exp_01J9Z3
Retry-After: 3
```

```json
{
  "status": "success",
  "code": 202,
  "message": "Ekspor diterima dan sedang diproses.",
  "request_id": "req-9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "timestamp": "2026-11-05T08:05:00Z",
  "data": { "job_id": "exp_01J9Z3", "status": "QUEUED", "object_id": null, "download_url": null, "expires_at": null, "failure_code": null }
}
```

Nilai `data.status` (`QUEUED`, `RUNNING`, `DONE`, `FAILED`) adalah status pekerjaan, berbeda dari `status` amplop (`success`/`error`). Kegagalan pekerjaan dicatat pada `failure_code`, bukan `error_code`, karena pekerjaan yang gagal tetap dibaca lewat respons sukses (200).

### 13.6 Galat tak terduga di development (dengan `debug`)

```json
{
  "status": "error",
  "code": 500,
  "message": "Terjadi kesalahan pada server. Tim kami telah diberi tahu.",
  "error_code": "ERR_INTERNAL_SERVER_ERROR",
  "request_id": "req-0d3e6a1b-7c2f-4e5a-8b9c-1d2e3f4a5b6c",
  "timestamp": "2026-11-05T08:07:21Z",
  "errors": [],
  "debug": {
    "exception": "PrismaClientKnownRequestError",
    "file": "src/services/assets/asset-queries.ts",
    "line": 87,
    "stack_trace": "Hanya tampil pada lingkungan development..."
  }
}
```

Blok `debug` hanya ada bila `APP_ENV=development` **dan** `API_DEBUG=true`; pada staging dan produksi blok ini tidak pernah dikirim (T-59).

---

## 14. Daftar periksa menambah endpoint atau aksi

| No. | Pemeriksaan |
| --- | --- |
| 1 | Operasi baca ⇒ `defineRoute` pada `GET /api/v1/...`; mutasi UI ⇒ Server Action lewat `runAction`; bukan sebaliknya |
| 2 | Skema Zod `z.strictObject()` untuk input (kunci `snake_case`); DTO untuk output lewat fungsi pemeta eksplisit (kunci `snake_case`, tanpa kolom sensitif) |
| 3 | Pilih **kelas timeout** dan **kelas cache** (Bagian 8.3, dokumen 06 Bagian 9); jangan membuat nilai baru tanpa alasan |
| 4 | GET: daftarkan tag dependensi, anggaran query (+1 untuk `COUNT(*)` pada daftar berpaginasi), kolom urut whitelist, dan `message` sukses |
| 5 | Aksi: daftarkan `invalidates` (tag), permission, audit, rate limit, idempoten bila dapat diulang, serta `code` dan `message` sukses (201 untuk pembuatan) |
| 6 | Semua kemungkinan `error_code` dan `rule` didaftarkan pada katalog (Bagian 5); pesan validasi per field ditulis di `validation-messages.ts` |
| 7 | Regenerasi `docs/openapi.json` dan lulus lint dan drift check |
| 8 | Tes: otorisasi lintas lab, 304 (GET), anggaran query, timeout, error utama, dan tes kontrak amplop (T-60) |
| 9 | Tidak ada kode blocking di jalur permintaan (`08_CONCURRENCY.md` Bagian 8) |
| 10 | Dokumen: tambahkan ke Lampiran SDD 7.5 hanya bila perilaku bisnis baru; tabel di dokumen ini dibangkitkan dari registri |

---

## Lampiran A — Peta timeout per operasi

**Pembacaan (REST GET `/api/v1`)**

| Operasi | Kelas | Abort klien (ms) | Deadline server (ms) |
| --- | --- | --- | --- |
| `GET /api/v1/me` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/users` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/users/{user_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/labs` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/labs/{lab_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/labs/{lab_id}/archive-check` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/asset-categories` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/assets` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/assets/{asset_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/assets/{asset_id}/history` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/assets/{asset_id}/qr` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/bookings` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/bookings/{booking_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/bookings/availability` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/schedules` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/loans` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/loans/{loan_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/documents` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/documents/{document_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/documents/search` | `Q_HEAVY` | 15.000 | 12.000 |
| `GET /api/v1/storage/usage` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/reports` | `Q_LIST` | 10.000 | 8.000 |
| `GET /api/v1/reports/{report_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/audit-logs` | `Q_HEAVY` | 15.000 | 12.000 |
| `GET /api/v1/audit-logs/{audit_log_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/dashboard/summary` | `Q_HEAVY` | 15.000 | 12.000 |
| `GET /api/v1/monitoring/current` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/monitoring/history` | `Q_HEAVY` | 15.000 | 12.000 |
| `GET /api/v1/settings` | `Q_FAST` | 8.000 | 5.000 |

**Mutasi (Server Action)**

| Operasi | Kelas | Abort klien (ms) | Deadline server (ms) |
| --- | --- | --- | --- |
| `users.invite` (`inviteUser`) | `M_STD` | 20.000 | 15.000 |
| `users.resendInvite` (`resendInvite`) | `M_STD` | 20.000 | 15.000 |
| `users.assignLabs` (`assignLabs`) | `M_STD` | 20.000 | 15.000 |
| `users.reset2fa` (`resetUser2fa`) | `M_STD` | 20.000 | 15.000 |
| `users.delete` (`deleteUser`) | `M_STD` | 20.000 | 15.000 |
| `users.restore` (`restoreUser`) | `M_STD` | 20.000 | 15.000 |
| `profile.setInitialPassword` (`setInitialPassword`) | `AUTH` | 15.000 | 10.000 |
| `labs.create` (`createLab`) | `M_STD` | 20.000 | 15.000 |
| `labs.update` (`updateLab`) | `M_STD` | 20.000 | 15.000 |
| `labs.archive` (`archiveLab`) | `M_STD` | 20.000 | 15.000 |
| `labs.delete` (`deleteLab`) | `M_STD` | 20.000 | 15.000 |
| `assets.create` (`createAsset`) | `M_STD` | 20.000 | 15.000 |
| `assets.update` (`updateAsset`) | `M_STD` | 20.000 | 15.000 |
| `assets.move` (`moveAsset`) | `M_STD` | 20.000 | 15.000 |
| `assets.delete` (`deleteAsset`) | `M_STD` | 20.000 | 15.000 |
| `assets.importPreview` (`previewAssetImport`) | `M_HEAVY` | 60.000 | 45.000 |
| `assets.importCommit` (`commitAssetImport`) | `M_HEAVY` | 60.000 | 45.000 |
| `assetCategories.manage` (`manageAssetCategory`) | `M_STD` | 20.000 | 15.000 |
| `bookings.create` (`createBooking`) | `M_STD` | 20.000 | 15.000 |
| `bookings.update` (`updateBooking`) | `M_STD` | 20.000 | 15.000 |
| `bookings.approve` (`approveBooking`) | `M_STD` | 20.000 | 15.000 |
| `bookings.reject` (`rejectBooking`) | `M_STD` | 20.000 | 15.000 |
| `bookings.cancel` (`cancelBooking`) | `M_STD` | 20.000 | 15.000 |
| `bookings.complete` (`completeBooking`) | `M_STD` | 20.000 | 15.000 |
| `schedules.create` (`createSchedule`) | `M_HEAVY` | 60.000 | 45.000 |
| `schedules.update` (`updateSchedule`) | `M_HEAVY` | 60.000 | 45.000 |
| `schedules.cancel` (`cancelSchedule`) | `M_HEAVY` | 60.000 | 45.000 |
| `loans.create` (`createLoan`) | `M_STD` | 20.000 | 15.000 |
| `loans.update` (`updateLoan`) | `M_STD` | 20.000 | 15.000 |
| `loans.approve` (`approveLoan`) | `M_STD` | 20.000 | 15.000 |
| `loans.reject` (`rejectLoan`) | `M_STD` | 20.000 | 15.000 |
| `loans.release` (`releaseLoan`) | `M_STD` | 20.000 | 15.000 |
| `loans.return` (`returnLoan`) | `M_STD` | 20.000 | 15.000 |
| `loans.cancel` (`cancelLoan`) | `M_STD` | 20.000 | 15.000 |
| `documents.createFolder` (`createFolder`) | `M_STD` | 20.000 | 15.000 |
| `documents.renameFolder` (`renameFolder`) | `M_STD` | 20.000 | 15.000 |
| `documents.deleteFolder` (`deleteFolder`) | `M_STD` | 20.000 | 15.000 |
| `storage.initUpload` (`initUpload`) | `SIGN` | 10.000 | 8.000 |
| `storage.confirmUpload` (`confirmUpload`) | `SIGN` | 10.000 | 8.000 |
| `documents.update` (`updateDocument`) | `M_STD` | 20.000 | 15.000 |
| `documents.move` (`moveDocument`) | `M_STD` | 20.000 | 15.000 |
| `documents.delete` (`deleteDocument`) | `M_STD` | 20.000 | 15.000 |
| `documents.restore` (`restoreDocument`) | `M_STD` | 20.000 | 15.000 |
| `reports.verify` (`verifyReport`) | `M_STD` | 20.000 | 15.000 |
| `reports.changeStatus` (`changeReportStatus`) | `M_STD` | 20.000 | 15.000 |
| `reports.assign` (`assignReport`) | `M_STD` | 20.000 | 15.000 |
| `reports.comment` (`commentReport`) | `M_STD` | 20.000 | 15.000 |
| `reports.delete` (`deleteReport`) | `M_STD` | 20.000 | 15.000 |
| `settings.update` (`updateSetting`) | `M_STD` | 20.000 | 15.000 |

**Route Handler khusus**

| Operasi | Kelas | Abort klien (ms) | Deadline server (ms) |
| --- | --- | --- | --- |
| `GET /api/v1/documents/{document_id}/download` | `SIGN` | 10.000 | 8.000 |
| `GET /api/v1/events` | `STREAM` | tanpa batas | tanpa batas |
| `GET /api/v1/exports/jobs/{job_id}` | `Q_FAST` | 8.000 | 5.000 |
| `GET /api/v1/exports/{kind}` | `EXPORT` | 150.000 | 120.000 |
| `GET /api/v1/files/{object_id}` | `FILE` | 120.000 | 120.000 |
| `GET /api/v1/health` | `HEALTH` | 3.000 | 2.000 |
| `GET /api/v1/health/details` | `HEALTH` | 3.000 | 2.000 |
| `POST /api/v1/jobs/{name}` | `M_STD` | 20.000 | 15.000 |
| `POST /api/v1/public/reports` | `PUBLIC` | 30.000 | 20.000 |
| `POST /api/v1/public/reports/status` | `PUBLIC` | 30.000 | 20.000 |

**Autentikasi (Better Auth)**

| Operasi | Kelas | Abort klien (ms) | Deadline server (ms) |
| --- | --- | --- | --- |
| `POST /api/auth/admin/ban-user` | `AUTH` | 15.000 | 10.000 |
| `GET /api/auth/admin/list-users` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/admin/remove-user` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/admin/revoke-user-sessions` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/admin/set-role` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/admin/unban-user` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/change-password` | `AUTH` | 15.000 | 10.000 |
| `GET /api/auth/get-session` | `AUTH` | 15.000 | 10.000 |
| `GET /api/auth/list-sessions` | `AUTH` | 15.000 | 10.000 |
| `GET /api/auth/magic-link/verify` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/request-password-reset` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/reset-password` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/revoke-other-sessions` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/revoke-session` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/sign-in/email` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/sign-out` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/two-factor/disable` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/two-factor/enable` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/two-factor/generate-backup-codes` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/two-factor/verify-backup-code` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/two-factor/verify-totp` | `AUTH` | 15.000 | 10.000 |
| `POST /api/auth/update-user` | `AUTH` | 15.000 | 10.000 |

**Job worker**

| Job | Antrean | Batas waktu job (ms) | Keterangan |
| --- | --- | --- | --- |
| `send-email` | `mail` | 45.000 | SMTP + render; backoff eksponensial, maks 5 percobaan |
| `collect-server-metrics` | `system` | 20.000 | Baca metrik host |
| `loan-reminders` | `mail` | 120.000 | H-1 dan keterlambatan |
| `booking-expire-pending` | `system` | 60.000 | Batalkan pengajuan yang lewat |
| `booking-status-advance` | `system` | 60.000 | DISETUJUI, BERLANGSUNG, SELESAI |
| `schedule-extend-horizon` | `system` | 300.000 | Perpanjang horizon sesi berulang |
| `cleanup-expired` | `system` | 600.000 | Bersihkan sesi/verifikasi, objek PENDING, trash |
| `storage-usage-check` | `system` | 60.000 | Hitung pemakaian dan peringatan 80% |
| `audit-partition-maintenance` | `system` | 120.000 | Partisi bulanan |
| `db-backup-verify` | `system` | 60.000 | Cek berkas backup |
| `export-large` | `heavy` | 600.000 | Ekspor besar di thread pekerja; hasil ke storage (purpose EXPORT, 24 jam) |

## Lampiran B — Indeks endpoint

**Route Handler `/api/v1`**

| Metode | Path | Tag | Permission | Cache | Timeout | Ringkasan |
| --- | --- | --- | --- | --- | --- | --- |
| GET | `/api/v1/asset-categories` | Assets | `asset:read` | `REF` | `Q_FAST` | Daftar kategori aset |
| GET | `/api/v1/assets` | Assets | `asset:read` | `LISTP` | `Q_LIST` | Daftar aset |
| GET | `/api/v1/assets/{asset_id}` | Assets | `asset:read` | `DETAIL` | `Q_FAST` | Detail aset |
| GET | `/api/v1/assets/{asset_id}/history` | Assets | `asset:read` | `DETAIL` | `Q_LIST` | Riwayat aset |
| GET | `/api/v1/assets/{asset_id}/qr` | Assets | `asset:read` | `FILE_IMM` | `Q_FAST` | Gambar QR aset |
| GET | `/api/v1/audit-logs` | Audit | `audit:read-all \| audit:read-own` | `AUDIT` | `Q_HEAVY` | Riwayat aktivitas |
| GET | `/api/v1/audit-logs/{audit_log_id}` | Audit | `audit:read-all \| audit:read-own` | `AUDIT` | `Q_FAST` | Detail satu log |
| GET | `/api/v1/bookings` | Bookings | `booking:read` | `LIST` | `Q_LIST` | Daftar peminjaman lab |
| GET | `/api/v1/bookings/availability` | Bookings | `schedule:read` | `AGG` | `Q_FAST` | Ketersediaan lab pada rentang waktu |
| GET | `/api/v1/bookings/{booking_id}` | Bookings | `booking:read` | `DETAIL` | `Q_FAST` | Detail peminjaman lab |
| GET | `/api/v1/dashboard/summary` | Dashboard | `dashboard:view` | `AGG` | `Q_HEAVY` | Ringkasan dashboard per lab |
| GET | `/api/v1/documents` | Documents | `document:read` | `LIST` | `Q_LIST` | Isi folder dokumen |
| GET | `/api/v1/documents/search` | Documents | `document:read` | `LIST` | `Q_HEAVY` | Cari dokumen |
| GET | `/api/v1/documents/{document_id}` | Documents | `document:read` | `DETAIL` | `Q_FAST` | Detail dokumen |
| GET | `/api/v1/documents/{document_id}/download` | Documents | `document:read` | `NONE` | `SIGN` | Unduh dokumen lewat URL bertanda tangan |
| GET | `/api/v1/events` | Realtime | `sesi` | `NONE` | `STREAM` | Aliran SSE invalidasi cache [OPSIONAL] |
| GET | `/api/v1/exports/jobs/{job_id}` | Exports | `pemilik job` | `NONE` | `Q_FAST` | Status job ekspor besar |
| GET | `/api/v1/exports/{kind}` | Exports | `asset:export \| audit:export \| loan:read \| schedule:read` | `NONE` | `EXPORT` | Ekspor CSV/XLSX |
| GET | `/api/v1/files/{object_id}` | Files | `sesuai purpose berkas` | `FILE_IMM` | `FILE` | Berkas (gambar, pratinjau dokumen) ber-ETag |
| GET | `/api/v1/health` | System | `publik` | `NONE` | `HEALTH` | Health check ringkas |
| GET | `/api/v1/health/details` | System | `token internal` | `NONE` | `HEALTH` | Health check rinci (internal) |
| POST | `/api/v1/jobs/{name}` | System | `signature antrean` | `NONE` | `M_STD` | Penerima job (hanya driver antrean HTTP) |
| GET | `/api/v1/labs` | Labs | `lab:read` | `REF` | `Q_FAST` | Daftar lab sesuai lab scope |
| GET | `/api/v1/labs/{lab_id}` | Labs | `lab:read` | `REF` | `Q_FAST` | Detail lab |
| GET | `/api/v1/labs/{lab_id}/archive-check` | Labs | `lab:archive` | `NONE` | `Q_FAST` | Periksa dependensi sebelum mengarsipkan lab |
| GET | `/api/v1/loans` | Loans | `loan:read` | `LIST` | `Q_LIST` | Daftar peminjaman alat |
| GET | `/api/v1/loans/{loan_id}` | Loans | `loan:read` | `DETAIL` | `Q_FAST` | Detail peminjaman alat |
| GET | `/api/v1/me` | Me | `sesi` | `ME` | `Q_FAST` | Profil sesi, permission, dan lab scope |
| GET | `/api/v1/monitoring/current` | Monitoring | `dashboard:view-server` | `LIVE` | `Q_FAST` | Metrik server terbaru |
| GET | `/api/v1/monitoring/history` | Monitoring | `dashboard:view-server` | `AGG` | `Q_HEAVY` | Riwayat metrik server |
| POST | `/api/v1/public/reports` | Public | `publik + captcha` | `NONE` | `PUBLIC` | Kirim laporan kerusakan atau kehilangan (publik) |
| POST | `/api/v1/public/reports/status` | Public | `publik + statusToken` | `NONE` | `PUBLIC` | Cek status tiket laporan (publik) |
| GET | `/api/v1/reports` | Reports | `report:read` | `LIST` | `Q_LIST` | Daftar laporan kerusakan dan kehilangan |
| GET | `/api/v1/reports/{report_id}` | Reports | `report:read` | `DETAIL` | `Q_FAST` | Detail laporan |
| GET | `/api/v1/schedules` | Schedules | `schedule:read` | `LIST` | `Q_LIST` | Jadwal lab pada rentang waktu |
| GET | `/api/v1/settings` | Settings | `sesi` | `REF` | `Q_FAST` | Pengaturan sistem yang boleh dilihat peran ini |
| GET | `/api/v1/storage/usage` | Storage | `storage:view-usage` | `AGG` | `Q_FAST` | Pemakaian penyimpanan |
| GET | `/api/v1/users` | Users | `user:list` | `SENS` | `Q_LIST` | Daftar pengguna (hanya Creator Web) |
| GET | `/api/v1/users/{user_id}` | Users | `user:get` | `SENS` | `Q_FAST` | Detail pengguna (hanya Creator Web) |

**Better Auth `/api/auth`**

| Metode | Path | Ringkasan | Batas laju | Timeout |
| --- | --- | --- | --- | --- |
| POST | `/api/auth/admin/ban-user` | Nonaktifkan pengguna (hanya Creator Web) | — | `AUTH` |
| GET | `/api/auth/admin/list-users` | Daftar pengguna (admin plugin; hanya Creator Web) | — | `AUTH` |
| POST | `/api/auth/admin/remove-user` | DIBLOKIR: hapus permanen pengguna | — | `AUTH` |
| POST | `/api/auth/admin/revoke-user-sessions` | Cabut semua sesi pengguna (hanya Creator Web) | — | `AUTH` |
| POST | `/api/auth/admin/set-role` | Ubah role (hanya Creator Web; bukan diri sendiri) | — | `AUTH` |
| POST | `/api/auth/admin/unban-user` | Aktifkan pengguna (hanya Creator Web) | — | `AUTH` |
| POST | `/api/auth/change-password` | Ganti password sendiri | — | `AUTH` |
| GET | `/api/auth/get-session` | Ambil sesi saat ini | — | `AUTH` |
| GET | `/api/auth/list-sessions` | Daftar sesi aktif sendiri | — | `AUTH` |
| GET | `/api/auth/magic-link/verify` | Verifikasi magic link (aktivasi akun / pemulihan) | 10 / jam / IP | `AUTH` |
| POST | `/api/auth/request-password-reset` | Minta tautan reset password | 3 / jam / IP | `AUTH` |
| POST | `/api/auth/reset-password` | Setel password baru dengan token | — | `AUTH` |
| POST | `/api/auth/revoke-other-sessions` | Cabut semua sesi lain | — | `AUTH` |
| POST | `/api/auth/revoke-session` | Cabut satu sesi | — | `AUTH` |
| POST | `/api/auth/sign-in/email` | Login email dan password | 5 / 15 menit / IP | `AUTH` |
| POST | `/api/auth/sign-out` | Logout | — | `AUTH` |
| POST | `/api/auth/two-factor/disable` | Matikan 2FA | — | `AUTH` |
| POST | `/api/auth/two-factor/enable` | Mulai aktivasi 2FA | — | `AUTH` |
| POST | `/api/auth/two-factor/generate-backup-codes` | Buat ulang backup code | — | `AUTH` |
| POST | `/api/auth/two-factor/verify-backup-code` | Verifikasi backup code | 5 / 5 menit / IP | `AUTH` |
| POST | `/api/auth/two-factor/verify-totp` | Verifikasi kode TOTP | 5 / 5 menit / IP | `AUTH` |
| POST | `/api/auth/update-user` | Ubah profil sendiri | — | `AUTH` |

## Lampiran C — Katalog Server Action

| ID logis | Fungsi | Berkas (`src/actions/`) | Permission | Audit | Timeout | Rate limit | Idempoten |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `users.invite` | `inviteUser` | `user-actions.ts` | `user:create` | `user.invite` | `M_STD` | general | — |
| `users.resendInvite` | `resendInvite` | `user-actions.ts` | `user:create` | `user.invite_resend` | `M_STD` | invite-resend | ya |
| `users.assignLabs` | `assignLabs` | `user-actions.ts` | `lab_assignment:manage` | `user.lab_assign` | `M_STD` | umum | — |
| `users.reset2fa` | `resetUser2fa` | `user-actions.ts` | `user_security:reset-2fa` | `user.2fa_reset` | `M_STD` | umum | — |
| `users.delete` | `deleteUser` | `user-actions.ts` | `user:delete` | `user.delete` | `M_STD` | umum | — |
| `users.restore` | `restoreUser` | `user-actions.ts` | `user:restore` | `user.restore, user.recovery_link_sent` | `M_STD` | umum | — |
| `profile.setInitialPassword` | `setInitialPassword` | `profile-actions.ts` | `profile:update-own` | `auth.password_set` | `AUTH` | umum | — |
| `labs.create` | `createLab` | `lab-actions.ts` | `lab:create` | `lab.create` | `M_STD` | umum | — |
| `labs.update` | `updateLab` | `lab-actions.ts` | `lab:update` | `lab.update` | `M_STD` | umum | — |
| `labs.archive` | `archiveLab` | `lab-actions.ts` | `lab:archive` | `lab.archive` | `M_STD` | umum | — |
| `labs.delete` | `deleteLab` | `lab-actions.ts` | `lab:delete` | `lab.delete` | `M_STD` | umum | — |
| `assets.create` | `createAsset` | `asset-actions.ts` | `asset:create` | `asset.create` | `M_STD` | umum | — |
| `assets.update` | `updateAsset` | `asset-actions.ts` | `asset:update` | `asset.update` | `M_STD` | umum | — |
| `assets.move` | `moveAsset` | `asset-actions.ts` | `asset:move` | `asset.move` | `M_STD` | umum | — |
| `assets.delete` | `deleteAsset` | `asset-actions.ts` | `asset:delete` | `asset.delete` | `M_STD` | umum | — |
| `assets.importPreview` | `previewAssetImport` | `asset-actions.ts` | `asset:import` | `—` | `M_HEAVY` | umum | — |
| `assets.importCommit` | `commitAssetImport` | `asset-actions.ts` | `asset:import` | `asset.import` | `M_HEAVY` | umum | ya |
| `assetCategories.manage` | `manageAssetCategory` | `category-actions.ts` | `category:manage` | `category.create \| category.update \| category.delete` | `M_STD` | umum | — |
| `bookings.create` | `createBooking` | `booking-actions.ts` | `booking:create-on-behalf (+ booking:approve bila approve_immediately)` | `booking.create (+ booking.approve)` | `M_STD` | umum | ya |
| `bookings.update` | `updateBooking` | `booking-actions.ts` | `booking:update` | `booking.update` | `M_STD` | umum | — |
| `bookings.approve` | `approveBooking` | `booking-actions.ts` | `booking:approve` | `booking.approve` | `M_STD` | umum | — |
| `bookings.reject` | `rejectBooking` | `booking-actions.ts` | `booking:approve` | `booking.reject` | `M_STD` | umum | — |
| `bookings.cancel` | `cancelBooking` | `booking-actions.ts` | `booking:cancel` | `booking.cancel` | `M_STD` | umum | — |
| `bookings.complete` | `completeBooking` | `booking-actions.ts` | `booking:complete` | `booking.complete` | `M_STD` | umum | — |
| `schedules.create` | `createSchedule` | `schedule-actions.ts` | `schedule:manage` | `schedule.create` | `M_HEAVY` | umum | — |
| `schedules.update` | `updateSchedule` | `schedule-actions.ts` | `schedule:manage` | `schedule.update` | `M_HEAVY` | umum | — |
| `schedules.cancel` | `cancelSchedule` | `schedule-actions.ts` | `schedule:manage` | `schedule.cancel` | `M_HEAVY` | umum | — |
| `loans.create` | `createLoan` | `loan-actions.ts` | `loan:create-on-behalf (+ loan:approve bila approve_immediately)` | `loan.create (+ loan.approve)` | `M_STD` | umum | ya |
| `loans.update` | `updateLoan` | `loan-actions.ts` | `loan:update` | `loan.update` | `M_STD` | umum | — |
| `loans.approve` | `approveLoan` | `loan-actions.ts` | `loan:approve` | `loan.approve` | `M_STD` | umum | — |
| `loans.reject` | `rejectLoan` | `loan-actions.ts` | `loan:approve` | `loan.reject` | `M_STD` | umum | — |
| `loans.release` | `releaseLoan` | `loan-actions.ts` | `loan:release` | `loan.release` | `M_STD` | umum | — |
| `loans.return` | `returnLoan` | `loan-actions.ts` | `loan:return` | `loan.return` | `M_STD` | umum | — |
| `loans.cancel` | `cancelLoan` | `loan-actions.ts` | `loan:cancel` | `loan.cancel` | `M_STD` | umum | — |
| `documents.createFolder` | `createFolder` | `document-actions.ts` | `document:upload` | `folder.create` | `M_STD` | umum | — |
| `documents.renameFolder` | `renameFolder` | `document-actions.ts` | `document:update` | `folder.rename` | `M_STD` | umum | — |
| `documents.deleteFolder` | `deleteFolder` | `document-actions.ts` | `document:delete` | `folder.delete` | `M_STD` | umum | — |
| `storage.initUpload` | `initUpload` | `storage-actions.ts` | `document:upload` | `— (gagal kuota dicatat FAILED)` | `SIGN` | upload-init | — |
| `storage.confirmUpload` | `confirmUpload` | `storage-actions.ts` | `document:upload` | `document.upload` | `SIGN` | umum | — |
| `documents.update` | `updateDocument` | `document-actions.ts` | `document:update` | `document.update` | `M_STD` | umum | — |
| `documents.move` | `moveDocument` | `document-actions.ts` | `document:update` | `document.update` | `M_STD` | umum | — |
| `documents.delete` | `deleteDocument` | `document-actions.ts` | `document:delete` | `document.delete` | `M_STD` | umum | — |
| `documents.restore` | `restoreDocument` | `document-actions.ts` | `document:restore` | `document.restore` | `M_STD` | umum | — |
| `reports.verify` | `verifyReport` | `report-actions.ts` | `report:update` | `report.verify` | `M_STD` | umum | — |
| `reports.changeStatus` | `changeReportStatus` | `report-actions.ts` | `report:update` | `report.status` | `M_STD` | umum | — |
| `reports.assign` | `assignReport` | `report-actions.ts` | `report:assign` | `report.assign` | `M_STD` | umum | — |
| `reports.comment` | `commentReport` | `report-actions.ts` | `report:update` | `report.comment` | `M_STD` | umum | — |
| `reports.delete` | `deleteReport` | `report-actions.ts` | `report:delete` | `report.delete` | `M_STD` | umum | — |
| `settings.update` | `updateSetting` | `settings-actions.ts` | `settings:update-system \| settings:update-operational` | `settings.update` | `M_STD` | umum | — |

## Lampiran D — Kode dan pesan sukses per operasi

Pesan sukses bersifat **tetap** per operasi (bukan teks dinamis) dan menjadi satu-satunya sumber `message` pada respons sukses; nilai yang sama dipakai pada contoh OpenAPI. Kode `201` dipakai bila sumber daya baru dibuat; `202` bila pekerjaan diterima untuk diproses nanti. Operasi yang menjawab dengan berkas atau aliran (`GET /files/{object_id}`, `GET /assets/{asset_id}/qr`, ekspor sinkron, SSE) dan jalur `/api/auth/*` **tidak** memakai amplop sehingga tidak tercantum di sini (Bagian 3.7).

| Operasi | Jalur | `code` sukses | `message` sukses |
| --- | --- | --- | --- |
| `profile.get` | REST `GET /api/v1/me` | 200 | Profil sesi berhasil diambil. |
| `users.list` | REST `GET /api/v1/users` | 200 | Data pengguna berhasil diambil. |
| `users.get` | REST `GET /api/v1/users/{user_id}` | 200 | Detail pengguna berhasil diambil. |
| `labs.list` | REST `GET /api/v1/labs` | 200 | Data lab berhasil diambil. |
| `labs.get` | REST `GET /api/v1/labs/{lab_id}` | 200 | Detail lab berhasil diambil. |
| `labs.checkArchive` | REST `GET /api/v1/labs/{lab_id}/archive-check` | 200 | Pemeriksaan arsip lab berhasil diambil. |
| `assetCategories.list` | REST `GET /api/v1/asset-categories` | 200 | Data kategori aset berhasil diambil. |
| `assets.list` | REST `GET /api/v1/assets` | 200 | Data aset berhasil diambil. |
| `assets.get` | REST `GET /api/v1/assets/{asset_id}` | 200 | Detail aset berhasil diambil. |
| `assets.history` | REST `GET /api/v1/assets/{asset_id}/history` | 200 | Riwayat aset berhasil diambil. |
| `bookings.list` | REST `GET /api/v1/bookings` | 200 | Data peminjaman lab berhasil diambil. |
| `bookings.get` | REST `GET /api/v1/bookings/{booking_id}` | 200 | Detail peminjaman lab berhasil diambil. |
| `bookings.availability` | REST `GET /api/v1/bookings/availability` | 200 | Ketersediaan lab berhasil diambil. |
| `schedules.range` | REST `GET /api/v1/schedules` | 200 | Jadwal lab berhasil diambil. |
| `loans.list` | REST `GET /api/v1/loans` | 200 | Data peminjaman alat berhasil diambil. |
| `loans.get` | REST `GET /api/v1/loans/{loan_id}` | 200 | Detail peminjaman alat berhasil diambil. |
| `documents.listFolder` | REST `GET /api/v1/documents` | 200 | Isi folder dokumen berhasil diambil. |
| `documents.get` | REST `GET /api/v1/documents/{document_id}` | 200 | Detail dokumen berhasil diambil. |
| `documents.search` | REST `GET /api/v1/documents/search` | 200 | Hasil pencarian dokumen berhasil diambil. |
| `storage.usage` | REST `GET /api/v1/storage/usage` | 200 | Pemakaian penyimpanan berhasil diambil. |
| `reports.list` | REST `GET /api/v1/reports` | 200 | Data laporan berhasil diambil. |
| `reports.get` | REST `GET /api/v1/reports/{report_id}` | 200 | Detail laporan berhasil diambil. |
| `audit.list` | REST `GET /api/v1/audit-logs` | 200 | Riwayat aktivitas berhasil diambil. |
| `audit.get` | REST `GET /api/v1/audit-logs/{audit_log_id}` | 200 | Detail aktivitas berhasil diambil. |
| `dashboard.summary` | REST `GET /api/v1/dashboard/summary` | 200 | Ringkasan dashboard berhasil diambil. |
| `monitoring.current` | REST `GET /api/v1/monitoring/current` | 200 | Metrik server berhasil diambil. |
| `monitoring.history` | REST `GET /api/v1/monitoring/history` | 200 | Riwayat metrik server berhasil diambil. |
| `settings.get` | REST `GET /api/v1/settings` | 200 | Pengaturan berhasil diambil. |
| `exports.get` | REST `GET /api/v1/exports/{kind}` | 202 | Ekspor diterima dan sedang diproses. |
| `exports.job` | REST `GET /api/v1/exports/jobs/{job_id}` | 200 | Status ekspor berhasil diambil. |
| `public.reports.create` | REST `POST /api/v1/public/reports` | 201 | Laporan berhasil dikirim. |
| `public.reports.status` | REST `POST /api/v1/public/reports/status` | 200 | Status laporan berhasil diambil. |
| `jobs.receive` | REST `POST /api/v1/jobs/{name}` | 200 | Job berhasil diproses. |
| `health.get` | REST `GET /api/v1/health` | 200 | Layanan sehat. |
| `health.details` | REST `GET /api/v1/health/details` | 200 | Detail kesehatan layanan berhasil diambil. |
| `users.invite` | Server Action `inviteUser` | 201 | Undangan pengguna berhasil dikirim. |
| `users.resendInvite` | Server Action `resendInvite` | 200 | Undangan berhasil dikirim ulang. |
| `users.assignLabs` | Server Action `assignLabs` | 200 | Penugasan lab pengguna berhasil diperbarui. |
| `users.reset2fa` | Server Action `resetUser2fa` | 200 | Autentikasi dua faktor pengguna berhasil direset. |
| `users.delete` | Server Action `deleteUser` | 200 | Pengguna berhasil dihapus. |
| `users.restore` | Server Action `restoreUser` | 200 | Pengguna berhasil dipulihkan. |
| `profile.setInitialPassword` | Server Action `setInitialPassword` | 200 | Kata sandi berhasil disimpan. |
| `labs.create` | Server Action `createLab` | 201 | Lab berhasil ditambahkan. |
| `labs.update` | Server Action `updateLab` | 200 | Data lab berhasil diperbarui. |
| `labs.archive` | Server Action `archiveLab` | 200 | Lab berhasil diarsipkan. |
| `labs.delete` | Server Action `deleteLab` | 200 | Lab berhasil dihapus. |
| `assets.create` | Server Action `createAsset` | 201 | Aset berhasil ditambahkan. |
| `assets.update` | Server Action `updateAsset` | 200 | Data aset berhasil diperbarui. |
| `assets.move` | Server Action `moveAsset` | 200 | Aset berhasil dipindahkan. |
| `assets.delete` | Server Action `deleteAsset` | 200 | Aset berhasil dihapus. |
| `assets.importPreview` | Server Action `previewAssetImport` | 200 | Pratinjau impor aset berhasil dibuat. |
| `assets.importCommit` | Server Action `commitAssetImport` | 201 | Impor aset berhasil disimpan. |
| `assetCategories.manage` | Server Action `manageAssetCategory` | 200 | Kategori aset berhasil disimpan. |
| `bookings.create` | Server Action `createBooking` | 201 | Pengajuan peminjaman lab berhasil dibuat. |
| `bookings.update` | Server Action `updateBooking` | 200 | Peminjaman lab berhasil diperbarui. |
| `bookings.approve` | Server Action `approveBooking` | 200 | Peminjaman lab berhasil disetujui. |
| `bookings.reject` | Server Action `rejectBooking` | 200 | Peminjaman lab berhasil ditolak. |
| `bookings.cancel` | Server Action `cancelBooking` | 200 | Peminjaman lab berhasil dibatalkan. |
| `bookings.complete` | Server Action `completeBooking` | 200 | Peminjaman lab berhasil ditandai selesai. |
| `schedules.create` | Server Action `createSchedule` | 201 | Jadwal lab berhasil dibuat. |
| `schedules.update` | Server Action `updateSchedule` | 200 | Jadwal lab berhasil diperbarui. |
| `schedules.cancel` | Server Action `cancelSchedule` | 200 | Jadwal lab berhasil dibatalkan. |
| `loans.create` | Server Action `createLoan` | 201 | Pengajuan peminjaman alat berhasil dibuat. |
| `loans.update` | Server Action `updateLoan` | 200 | Peminjaman alat berhasil diperbarui. |
| `loans.approve` | Server Action `approveLoan` | 200 | Peminjaman alat berhasil disetujui. |
| `loans.reject` | Server Action `rejectLoan` | 200 | Peminjaman alat berhasil ditolak. |
| `loans.release` | Server Action `releaseLoan` | 200 | Alat berhasil diserahkan kepada peminjam. |
| `loans.return` | Server Action `returnLoan` | 200 | Pengembalian alat berhasil dicatat. |
| `loans.cancel` | Server Action `cancelLoan` | 200 | Peminjaman alat berhasil dibatalkan. |
| `documents.createFolder` | Server Action `createFolder` | 201 | Folder berhasil dibuat. |
| `documents.renameFolder` | Server Action `renameFolder` | 200 | Nama folder berhasil diubah. |
| `documents.deleteFolder` | Server Action `deleteFolder` | 200 | Folder berhasil dihapus. |
| `storage.initUpload` | Server Action `initUpload` | 200 | Izin unggah berhasil dibuat. |
| `storage.confirmUpload` | Server Action `confirmUpload` | 200 | Unggahan berhasil dikonfirmasi. |
| `documents.update` | Server Action `updateDocument` | 200 | Dokumen berhasil diperbarui. |
| `documents.move` | Server Action `moveDocument` | 200 | Dokumen berhasil dipindahkan. |
| `documents.delete` | Server Action `deleteDocument` | 200 | Dokumen berhasil dihapus. |
| `documents.restore` | Server Action `restoreDocument` | 200 | Dokumen berhasil dipulihkan. |
| `reports.verify` | Server Action `verifyReport` | 200 | Laporan berhasil diverifikasi. |
| `reports.changeStatus` | Server Action `changeReportStatus` | 200 | Status laporan berhasil diperbarui. |
| `reports.assign` | Server Action `assignReport` | 200 | Penanggung jawab laporan berhasil ditetapkan. |
| `reports.comment` | Server Action `commentReport` | 201 | Komentar berhasil ditambahkan. |
| `reports.delete` | Server Action `deleteReport` | 200 | Laporan berhasil dihapus. |
| `settings.update` | Server Action `updateSetting` | 200 | Pengaturan berhasil disimpan. |
