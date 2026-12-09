# PROMPT AI STUDIO — v3.4.3: CRUD Staf Lab (9 modul) + Menu Pengajuan Alat/Bahan

> Basis kode: zip v9 (versionCode 17 / versionName 3.4.2, 8 Des 2026 20:07).
> Semua nomor baris di bawah diambil dari v9 dan sudah dicocokkan dengan `grep`.
> Jika baris sudah bergeser, cari dengan nama simbolnya, jangan menebak.
> Catatan jujur: perubahan di prompt ini belum pernah dikompilasi atau dijalankan oleh penulisnya. Semua sketsa rules dan Kotlin di bawah HARUS diuji di emulator dan CI sebelum dianggap benar.

Kerjakan dua bagian, berurutan:

- **Bagian A** — Staf Lab bisa CRUD penuh di 9 modul: 7 modul operasional + Opname Stok + Perawatan (client + rules).
- **Bagian B** — Menu baru **Pengajuan Alat & Bahan** dengan persetujuan wajib Kepala Lab dan Kaprog, lalu penyaringan oleh Creator Web.

Pemilik sudah menegaskan: *"sisanya biarkan seperti sekarang."* Jadi semua yang tidak disebut di dokumen ini **tidak boleh berubah**.

---

## 0. Keputusan pemilik (final) dan asumsi kerja

Alasan pemilik: Staf Lab adalah pekerja lapangan yang menggantikan Kepala Lab/Kaprog, dan bertugas di administrasi lab, membantu pengelolaan alat dan laporan.

| # | Keputusan | Sumber |
|---|---|---|
| D1 | Staf Lab punya CRUD penuh di: Inventaris (+ unit workstation), Consumables/BHP, Lab Booking, Equipment Loans, Jadwal & KBM Ruang Lab, Buku Log Shift, Laporan Kerusakan | Pemilik |
| D2 | Menu baru "Pengajuan Alat & Bahan", bertahap. WAJIB disetujui Kaprog DAN Kepala Lab. Lalu Creator Web menyaring semua yang sudah disetujui | Pemilik |
| D3 | Staf, Kepala Lab, Kaprog, Creator boleh membuat pengajuan | Pemilik |
| D4 | Selain itu tetap: Analitik tetap tersembunyi untuk Staf; Dokumen tetap seperti v9; audit Staf tetap "hanya milik sendiri" | Pemilik |
| D5 | Staf Lab juga CRUD penuh di menu **Opname Stok** dan **Perawatan (Maintenance)**, sehingga kedua menu itu tampil kembali untuk Staf (tambahan 9 Des 2026 13:37) | Pemilik |

Asumsi yang saya pakai. Jangan ubah tanpa konfirmasi pemilik:

- **A1.** "CRUD" di D1 mencakup aksi turunannya: setujui/tolak/kembalikan/verifikasi di modul-modul itu. Satu-satunya pagar yang dipertahankan: pinjaman alat hanya boleh dihapus bila status `RETURNED` (aturan v9 yang sudah ada).
- **A2.** "Lab Schedule and Classes" = layar Jadwal & KBM Ruang Lab (`ScheduleScreen`), termasuk booking `KBM_TETAP` dan kolom kelas (`borrowerClass`). Koleksi master `school_classes` / `school_class_letters` / layar "Kelas & Jurusan" TETAP khusus Creator. Jangan disentuh.
- **A3.** Staf boleh mengubah/menghapus log shift milik orang lain. Risikonya akuntabilitas, jadi tiap aksi itu WAJIB masuk audit trail (lihat A6).
- **A4.** `consumable_logs` adalah ledger mutasi stok. Update tetap terlarang dan delete tetap hanya admin. Menghapus item BHP tidak menghapus log (`ConsumableRepository.deleteConsumable`, baris 245-248, tidak cascade), jadi CRUD Staf tidak butuh perubahan di sana.
- **A5.** Persetujuan Pengajuan berjalan PARALEL: Kepala Lab dan Kaprog boleh menyetujui dalam urutan apa saja. Keduanya wajib `APPROVED` sebelum Creator bisa menyaring. Satu penolakan = pengajuan `REJECTED`.
- **A6.** Jika pengaju sendiri berperan Kepala Lab (atau Kaprog), tahap miliknya otomatis `APPROVED` saat diajukan (ditandai `byUid` = dirinya). Tahap yang lain tetap harus disetujui orang lain. Creator yang mengajukan TIDAK mendapat persetujuan otomatis apa pun.
- **A7.** Staf TIDAK boleh menyetujui Pengajuan. Creator TIDAK boleh melewati persetujuan Kepala Lab/Kaprog (tidak ada bypass bila sebuah lab tidak punya approver; pengajuan menunggu).
- **A8.** Bila sebuah lab punya lebih dari satu Kepala Lab atau Kaprog, siapa pun yang punya scope lab itu boleh menyetujui tahap tersebut (yang pertama menentukan).
- **A9.** CRUD Opname Stok = membuat sesi, mengisi/memeriksa item, finalisasi, dan menghapus sesi serta item yang masih `DRAFT`. Sesi `FINALIZED` tetap immutable untuk SEMUA peran (update dan delete ditolak); itu aturan integritas v9 dan TIDAK diubah. Finalisasi sudah diizinkan untuk Staf di rules live (tes `firestore.test.js` baris ~561), dan finalisasi dapat menyesuaikan stok aset, jadi harus tercatat di audit.
- **A10.** CRUD Perawatan = membuat, mengubah, menyelesaikan, dan menghapus tugas perawatan di lab dalam scope Staf. Analitik TIDAK ikut dibuka.

---

## 1. Larangan keras (berlaku untuk seluruh pekerjaan)

1. JANGAN hapus atau ubah `app/proguard-rules.pro` baris 18-23 (`-keep class * extends androidx.room.RoomDatabase { <init>(); }` dan `-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }`). Itu perbaikan force close v3.4.x. Blanket `-keep class com.example.** { *; }` juga jangan disentuh. Karena itu kelas model baru di `com.example.data.model` aman dari R8.
2. JANGAN ubah `scripts/ci-smoke-release.sh`, langkah KVM udev di `ci-release.yml`, atau langkah rules-test di CI (baris ~285-291).
3. JANGAN ubah `canAdminLab`, `MultiMajorScopePolicy.canUserApproveInLab`, atau `UserProfile.canAdminLab`. Dokumen, Analitik, dan Audit masih memakainya (Opname dan Perawatan pindah ke helper baru, A1). Tambahkan helper baru, jangan melonggarkan yang lama.
4. JANGAN ubah `DELETE_DOCUMENT`, `UPLOAD_DOCUMENT`, `isPersonalAuditOnly`, `VIEW_LAB_AUDIT`, `EXPORT_AUDIT_LOGS`, `VIEW_ANALYTICS`. `STAF_HIDDEN_DESTINATIONS` hanya boleh berkurang menjadi `ANALYTICS` (D5). `SimlabAppShell.kt:580` (`canScheduleMaintenance`) tidak perlu diedit; perilakunya ikut A1 sehingga Staf bisa menjadwalkan perawatan dari QR quick action (disengaja).
5. JANGAN menambah library pihak ketiga. Teks UI lewat `SimlabStrings.pick(lang, id, en)`. Hormati `LocalReduceMotion`.
6. Perubahan rules ke arah LONGGAR dan koleksi BARU aman dideploy kapan saja (klien lama tidak terdampak). JANGAN mengetatkan rules apa pun yang sudah live di rilis ini.
7. Naikkan versi ke `versionCode = 18`, `versionName = "3.4.3"` di `app/build.gradle.kts` baris 20-21.

---

## BAGIAN A — Pulihkan CRUD Staf Lab

### A1. Helper baru `canOperateLab` (client)

Di `app/src/main/java/com/example/domain/AccessPolicy.kt` tambahkan:

```kotlin
private val OPERATOR_ROLES = setOf(
    UserRole.STAF_LAB, UserRole.KEPALA_LAB_TIK, UserRole.KAPROG, UserRole.CREATOR_WEB
)

/** Operator lab = siapa pun yang boleh CRUD di 9 modul operasional (termasuk Opname dan Perawatan) pada lab dalam scope-nya. */
fun canOperateLab(userProfile: UserProfile?, lab: Lab?): Boolean {
    if (userProfile == null || !userProfile.isActiveApproved || lab == null) return false
    if (userProfile.isPermanentCreatorWeb) return true
    return userProfile.userRole in OPERATOR_ROLES && userProfile.hasLabScope(lab)
}

fun canOperateLab(userProfile: UserProfile?, labId: String, labs: List<Lab> = emptyList()): Boolean {
    if (userProfile == null || !userProfile.isActiveApproved) return false
    if (userProfile.isPermanentCreatorWeb) return true
    val clean = labId.trim()
    if (clean.isBlank() || clean.equals("ALL", true) || clean.equals("GLOBAL", true)) return false
    val matched = labs.firstOrNull { it.code.equals(clean, ignoreCase = true) }
    val inScope = if (matched != null) userProfile.hasLabScope(matched) else userProfile.hasLabScope(clean)
    return userProfile.userRole in OPERATOR_ROLES && inScope
}
```

Lalu di `canAct(...)` ubah HANYA baris berikut:

```kotlin
// sebelum:
AccessAction.APPROVE_BOOKING, APPROVE_LOAN, APPROVE_DAMAGE_REPORT, DELETE_ASSET, DELETE_DOCUMENT -> isLabAdmin
AccessAction.MANAGE_ASSETS -> isCreator || (userProfile.userRole != UserRole.STAF_LAB && inLabScope)

// sesudah:
AccessAction.APPROVE_BOOKING, APPROVE_LOAN, APPROVE_DAMAGE_REPORT,
AccessAction.DELETE_ASSET, AccessAction.MANAGE_ASSETS ->
    isCreator || (userProfile.userRole in OPERATOR_ROLES && inLabScope)
AccessAction.DELETE_DOCUMENT -> isLabAdmin   // tidak berubah
```

Untuk Opname Stok dan Perawatan (D5), pisahkan `VIEW_ANALYTICS` dari dua aksi manage:

```kotlin
// sebelum:
AccessAction.VIEW_ANALYTICS, AccessAction.MANAGE_STOCK_OPNAME, AccessAction.MANAGE_MAINTENANCE ->
    isCreator || (userProfile.userRole != UserRole.STAF_LAB && inLabScope)

// sesudah:
AccessAction.VIEW_ANALYTICS ->
    isCreator || (userProfile.userRole != UserRole.STAF_LAB && inLabScope)   // tidak berubah
AccessAction.MANAGE_STOCK_OPNAME, AccessAction.MANAGE_MAINTENANCE ->
    isCreator || (userProfile.userRole in OPERATOR_ROLES && inLabScope)
```

Dan kecilkan daftar tersembunyi, sehingga menu Opname Stok dan Perawatan tampil lagi untuk Staf:

```kotlin
private val STAF_HIDDEN_DESTINATIONS = setOf(SimlabNavDestination.ANALYTICS)
```

(`inLabScope` sudah ada di fungsi itu dan sudah menangani `ALL`/`GLOBAL` = false, lab di luar scope = false.)

### A2. Titik UI yang harus memakai `canOperateLab`

Ganti HANYA gating pada 9 modul ini. Pertahankan guard `isReadOnlyMaintenance` yang sudah ada.

| Modul | File:baris (v9) | Sekarang | Jadi |
|---|---|---|---|
| Inventaris | `ui/screens/InventoryScreen.kt:354`, `:699`, `:700` | `AccessPolicy.canAct(MANAGE_ASSETS / DELETE_ASSET, ...)` | otomatis benar setelah A1; cukup verifikasi, tanpa edit |
| Inventaris | `ui/components/InventoryDataTable.kt:156-157` | sama | otomatis benar setelah A1 |
| Workstation | `ui/components/InventoryDialogHost.kt:251` (`canDeleteWs`) | `MultiMajorScopePolicy.canUserApproveInLab(...)` / `canAdminLab` | `AccessPolicy.canOperateLab(userProfile, matchedLab)` atau versi `labId` |
| BHP | `ui/screens/ConsumablesScreen.kt:368` | `userProfile?.canAdminLab(item.labId) == true` | `AccessPolicy.canOperateLab(userProfile, item.labId, labs)` |
| Lab Booking | `ui/components/LabBookingTable.kt:95-112` (`canUserActOnBooking`, `canUserAdminBooking`; isi di :109, :111; dipakai :179) | `canUserApproveInLab` / `canAdminLab` | `canOperateLab` |
| Lab Booking | `ui/components/LabBookingCards.kt:85` | menerima hasil lambda | cek sendiri; kemungkinan tidak perlu edit |
| Lab Booking | `ui/components/LabBookingDetailAndCreateDialogs.kt:435`, `:474` (auto-approve saat buat) | `canAdminLab(selectedLabCode)` | `canOperateLab` supaya booking Staf juga langsung `APPROVED` seperti admin |
| Jadwal/KBM | `ui/components/ScheduleTabContent.kt:21-38` (isi :35, :37; dipakai :120, :155) | `canUserApproveInLab` / `canAdminLab` | `canOperateLab` |
| Jadwal/KBM | `ui/components/AddEditScheduleDialog.kt:74-75` (`canAdminMasterKbm`, dipakai :79-80 dan :176) | `isPermanentCreatorWeb \|\| labs.any { canUserApproveInLab }` | `isPermanentCreatorWeb \|\| labs.any { canOperateLab(userProfile, it) }` supaya Staf bisa membuat/mengubah/menghapus KBM tetap |
| Jadwal/KBM | `ui/screens/ScheduleScreen.kt:121` (`adminLabs`) | `scopedLabs.filter { canUserApproveInLab }` | `scopedLabs.filter { canOperateLab }` |
| Pinjam Alat | `ui/components/EquipmentLoanTable.kt:94-110` (isi :106, :108; `canUserActOnLoan`, `canUserDeleteLoan`; dipakai :177) | `canUserApproveInLab` / `canAdminLab` | `canOperateLab`. PERTAHANKAN syarat hapus hanya bila status `RETURNED` |
| Pinjam Alat | `ui/components/EquipmentLoanCards.kt:71` | lambda | cek sendiri |
| Laporan Kerusakan | `ui/components/DamageReportCards.kt:161`, `ui/screens/DamageReportScreen.kt:413` | `AccessPolicy.canAct(APPROVE_DAMAGE_REPORT ...)` | otomatis benar setelah A1; verifikasi |
| Laporan Kerusakan | `ui/components/DamageReportDialogHost.kt:110` (`canAdmin`) | `canUserApproveInLab` / `canAdminLab` | `canOperateLab` |
| Log Shift | `ui/screens/LabShiftLogScreen.kt:308` (`canModify`) dan `:314` | `canAdminLab(log.labId) \|\| log.createdBy == me` | `canOperateLab(userProfile, log.labId, labs) \|\| log.createdBy == me`; blok di :314 juga `canOperateLab` |
| Opname Stok | `ui/screens/StockOpnameScreen.kt:123-127` (`canAdminOpname`) dan `:357` (`canDeleteDraft`, per sesi) | `canAdminOpname \|\| canAdminLab(session.labId)` | `AccessPolicy.canOperateLab(userProfile, session.labId, labs)`; hapus `canAdminOpname` bila tak terpakai lagi. `canOperate` (baris 122) sudah mengizinkan membuat/memeriksa/finalisasi, tidak diubah |
| Perawatan | `ui/screens/MaintenanceScreen.kt:116-119` (`canDelete`), `:392` dan `:609` (tabel, level daftar), `:411` (kartu, per tugas) | hanya Creator/Kaprog/Kepala Lab | kartu: `canOperateLab(userProfile, task.labId, labs)`. Tabel (`MaintenanceComponents.kt:611`, `:730`): jadikan `canDelete` lambda per tugas bila mudah; bila tidak, `canDelete = !isReadOnlyMaintenance && AccessPolicy.canAct(AccessAction.MANAGE_MAINTENANCE, userProfile)` sudah cukup karena daftar sudah difilter ke scope lab dan rules tetap menegakkan |
| Navigasi dan pintasan | `STAF_HIDDEN_DESTINATIONS` (A1) | ANALYTICS, STOCK_OPNAME, MAINTENANCE | hanya ANALYTICS. Drawer (`SimlabShellChrome.kt:319`), kartu Dashboard (`DashboardScreen.kt:275-276`, `:476`, `:487`), tombol pengingat (`DashboardWidgets.kt:359`), start page (`SimlabAppShell.kt:305-312`), `PreferencesSettingsScreen.kt:93`, dan guard router (`SimlabNavRouter.kt:122`) semuanya lewat `canSee`, jadi otomatis kembali; cukup verifikasi |
| Panduan peran | `ui/screens/AboutAndGuidesScreen.kt:377-381` (poin peran Staf) | menyebut Staf hanya mencatat log, membuat laporan, melihat riwayat perawatan | perbarui teks sesuai hak baru (CRUD 9 modul termasuk Opname dan Perawatan; Analitik tidak). Tambahkan satu poin "Pengajuan Alat & Bahan" untuk keempat peran |

Setelah mengedit, jalankan `grep -rn "canAdminLab\|canUserApproveInLab" app/src/main/java` dan buat daftar pemakai yang MASIH ada. Itu harus hanya Dokumen, Analitik, Audit, dan logika di luar 9 modul. Sertakan daftar itu di laporan akhir.

### A3. Rules `firestore.rules` (live) — hanya MELONGGARKAN untuk Staf

Tambahkan dua helper di dekat `userHasAdminRole` (baris ~136):

```
function isUserOperator(u) {
  return isUserRecordActiveApproved(u) &&
    u.get('role', '') in ['staf_lab', 'kepala_lab_tik', 'kaprog', 'creator_web'];
}
function userCanOperateLab(u, labId) { return isUserOperator(u) && userLabAllowed(u, labId); }
function canOperateLab(labId) {
  return isPermanentCreatorEmail() || (
    !isNonPermMaintenanceReadOnly() && userExists() &&
    userCanOperateLab(callerUserData(), labId)
  );
}
```

Perubahan per koleksi (baris di v9):

| Koleksi | Baris | Perubahan |
|---|---|---|
| `assets` | 816-827 | `allow delete`: cabang kedua jadi `!isMaintenanceReadOnly() && canOperateLab(resource.data.get('labId',''))`. Create/update sudah memakai scope, tidak diubah. Cabang hapus dummy/seed Creator tetap |
| `lab_bookings` | fungsi 877-946, match 949 | `canNonPermCreateBooking`: `userHasAdminRole(u)` → `isUserOperator(u)`. `canNonPermUpdateBooking`: hapus cabang khusus Staf (`borrowerClass`-saja) dan ubah `userHasAdminRole(u) \|\| nonKbm` → `isUserOperator(u)`. `canNonPermDeleteBooking`: `userHasAdminRole(u) \|\| (staf ... createdBy ...)` → `isUserOperator(u)` (Staf boleh hapus KBM dan booking milik orang lain) |
| `equipment_loans` | 978 | `allow delete`: `canAdminLab(...) && status == 'RETURNED'` → `canOperateLab(...) && status == 'RETURNED'` |
| `damage_reports` | 1025 | `allow delete`: cabang kedua `canCallerWriteScopedLab(labId, true, reportedBy)` → `canOperateLab(resource.data.get('labId',''))` |
| `asset_workstations` | 1912 | `allow delete`: `canCallerWriteScopedLab(labId, true, createdBy)` → `canOperateLab(resource.data.get('labId',''))` |
| `consumables` | 1962 | `allow delete`: `canAdminLab(...)` → `canOperateLab(...)` (tetap `isValidId` dan `!isMaintenanceReadOnly()`) |
| `consumable_logs` | 2010 | TIDAK diubah (lihat A4) |
| `lab_shift_logs` | 2053 | `allow update` dan `allow delete`: `canCallerWriteScopedLab(labId, true, createdBy)` → `canOperateLab(resource.data.get('labId',''))`. Pertahankan validasi `labId`/`createdBy` tak berubah pada update |
| `stock_opname_sessions` | 1822-1835 (delete di 1833-1835) | `allow delete`: `canCallerWriteScopedLab(labId, true, createdBy)` → `canOperateLab(resource.data.get('labId',''))`; tetap syarat `status == 'DRAFT'`. Create/update sudah mengizinkan Staf, tidak diubah |
| `stock_opname_sessions/{id}/items` | fungsi `canDeleteOpnameItemWithParent` 1817-1820; match `items` 1837-1850 | `p.get('status','') == 'DRAFT' && canOperateLab(p.get('labId',''))` (sebelumnya hanya admin atau pembuat sesi) |
| `maintenance_tasks` | 1872-1882 (delete di 1880-1881) | `allow delete`: `canCallerWriteScopedLab(labId, true, createdBy)` → `canOperateLab(resource.data.get('labId',''))`. Create/update sudah mengizinkan Staf |
| `school_classes`, `school_class_letters` | 654-681 | TIDAK diubah (A2) |

Sesi opname `FINALIZED` tetap immutable: `allow update` dan `allow delete` pada sesi serta item hanya berlaku bila sesi `DRAFT`. JANGAN dilonggarkan untuk peran mana pun.

Perilaku yang HARUS tetap: mode maintenance read-only memblokir non-Creator; lab di luar scope ditolak; `labId == 'ALL'` pada operasi tulis tetap ditolak; user `pending`/banned ditolak.

### A4. Rekonsiliasi `firestore.rules.next` (draf Fase B milik saya)

Draf itu mengetatkan Staf dan sekarang bertentangan dengan keputusan pemilik. Hapus pengetatan Staf, tetapi PERTAHANKAN yang lain (klaim `sysadmin`, `isSysadmin()`, validator lain):

- `isUserStaf(u)` di baris 95 → ganti menjadi `isUserOperator(u)` (definisi sama dengan A3) dan sesuaikan semua pemakainya.
- Baris 829 (`canNonPermUpdateAsset`): hapus cabang Staf yang membatasi ke field kondisi/stok. Ganti jadi satu cabang: `isUserOperator(u) && canNonPermUpdateScopedLab(u, oldLab, newLab)`.
- `assets` create di `.next` (sekitar baris 856, sekarang `canAdminLab`) → `canOperateLab`.
- Baris 1023 (`canNonPermUpdateLoan`): hapus cabang Staf; operator memakai cabang yang sama dengan admin.
- Baris 1135 (`canNonPermUpdateDamageReport`): hapus cabang Staf (hanya PENDING miliknya); operator memakai cabang admin. Hapus juga syarat `status == 'PENDING'` / `actionTaken == ''` pada create damage report bila itu mencegah Staf membuat laporan dengan status lain; cek terhadap `DamageReportRepository` (baris ~105-184 dan ~276-333, transaksi yang mengubah `assets` dari klien pelapor) supaya tidak memblokir alur v9.
- Booking di `.next` (baris ~941, ~966): samakan dengan A3.
- Workstation (`.next` ~2107) dan koleksi lain: samakan dengan A3.
- Opname dan Perawatan di `.next` tidak punya cabang Staf (identik dengan live); terapkan perubahan delete yang sama seperti A3 (`canDeleteOpnameItemWithParent`, delete sesi `DRAFT`, delete `maintenance_tasks`).
- Ubah komentar judul seperti "S-02: Staf hanya bisa lapor PENDING..." menjadi menjelaskan keputusan baru.

### A5. Audit trail aksi Staf (mitigasi A3)

Pastikan setiap create/update/delete/approve di 9 modul memanggil `auditRepository.logActivity(...)`. Gunakan `grep -rn "logActivity" app/src/main/java/com/example/ui/components app/src/main/java/com/example/ui/screens` untuk mencari jalur yang belum mencatat (terutama delete di workstation, BHP, log shift, KBM, sesi opname, dan tugas perawatan). Tambahkan bila ada yang kosong. Finalisasi opname yang menyesuaikan stok aset wajib tercatat (`StockOpnameRepository.kt:411` sudah menulis `entityType = "STOCK_OPNAME"`; verifikasi). Khusus saat peran non-admin mengubah atau menghapus rekaman milik orang lain (log shift, booking, laporan, sesi opname, tugas perawatan), isi `details` dengan "dilakukan oleh <nama> (<peran>) pada rekaman milik <nama pemilik>". Aturan audit_logs mensyaratkan `actorId == auth.uid`, `actorRole == peran sendiri`, dan `labId` dalam scope atau ALL/GLOBAL. Jangan ubah itu.

### A6. Tes untuk Bagian A

1. `app/src/test/java/com/example/domain/AccessPolicyTest.kt` fungsi di baris ~105-144: balik menjadi `assertTrue`: baris 114-115 (`canSee(STOCK_OPNAME, staf)` dan `canSee(MAINTENANCE, staf)`), dan baris 137-143 untuk Staf di `"TKJ1"`: `MANAGE_STOCK_OPNAME`, `MANAGE_MAINTENANCE`, `APPROVE_BOOKING`, `APPROVE_LOAN`, `APPROVE_DAMAGE_REPORT`, `MANAGE_ASSETS`, `DELETE_ASSET`. Tambahkan `assertFalse` untuk lab lain (`"TKR1"`) dan `"ALL"`. Yang TETAP `assertFalse` untuk Staf: `canSee(ANALYTICS)` (baris 113), `VIEW_ANALYTICS` (baris 136), `DELETE_DOCUMENT`, `VIEW_LAB_AUDIT`, `EXPORT_AUDIT_LOGS`. Ubah nama tes agar tidak lagi berbunyi "restricted". Tambahkan tes `canOperateLab` untuk 4 peran, pending, banned, lab di luar scope.
2. `app/src/test/java/com/example/data/repository/SimlabRulesAndIntegrityRuleTest.kt` baris ~673-699: blok "Staf CANNOT edit KBM_TETAP subject/lessonHour" akan GAGAL setelah rules longgar. Ubah menjadi: `assertTrue(fullKbmEditRes.isSuccess)` dan hapus assert `PERMISSION_DENIED`. Cari asersi Staf-ditolak lain yang menyangkut 9 modul dengan `grep -n "Staf.*CANNOT" ...` (dan cari pemakaian `stockOpnameRepository`/`maintenanceRepository` oleh Staf di file itu) lalu balik hanya yang menyangkut 9 modul. Asersi tentang kategori, kebijakan dokumen, logo, jam operasional, audit lintas lab TETAP.
3. `firestore.test.js`:
   - Tambah tes baru "v3.4.3 Staf CRUD (live rules)": Staf scoped BISA create/update/delete `assets`, `consumables`, `asset_workstations`, `lab_shift_logs` (milik orang lain), `lab_bookings` (termasuk `KBM_TETAP` dan milik orang lain), `damage_reports`, `equipment_loans` (delete hanya bila `RETURNED`); Staf TIDAK bisa delete loan non-`RETURNED`; TIDAK bisa menulis `school_classes`; TIDAK bisa menghapus `consumable_logs`; TIDAK bisa menyentuh lab lain; ditolak saat maintenance read-only. Tambahkan juga: Staf BISA menghapus sesi opname `DRAFT` beserta item-nya walau dibuat orang lain; Staf TIDAK bisa menghapus atau mengubah sesi `FINALIZED` maupun item-nya; Staf BISA menghapus `maintenance_tasks` milik orang lain di lab-nya dan TIDAK bisa di lab lain. Tes yang sudah ada ("Stock Opname: staf scoped..." baris ~561 dan "Maintenance Tasks: ..." baris ~635) harus tetap hijau.
   - Tes di `describe("FASE B Hardened Rules (firestore.rules.next)")` (mulai baris ~1346) yang menegaskan pembatasan Staf harus dibalik sesuai A4. Tes `v3.4 Rules Compatibility` (baris ~1267) harus tetap hijau.
4. Semua tes di atas wajib hijau di CI (`node --test firestore.test.js` dan `SimlabRulesAndIntegrityRuleTest`).

---

## BAGIAN B — Menu "Pengajuan Alat & Bahan"

### B1. Alur dan tahapan

Pengaju (Staf, Kepala Lab, Kaprog, Creator) membuat pengajuan untuk SATU lab, berisi 1-30 baris item (alat atau bahan).

```
DRAFT ──Ajukan──> SUBMITTED ──(Kepala Lab: APPROVED)──┐
   ^                  │       ──(Kaprog:    APPROVED)──┴──> APPROVED ──Creator saring──> SCREENED
   │                  ├─ salah satu REJECTED ──────────────> REJECTED   (final)
   │                  ├─ salah satu REVISION ──────────────> REVISION_REQUESTED
   └──── pengaju ubah + ajukan ulang (approval di-reset) <───────┘
Pengaju boleh membatalkan selama belum APPROVED ──> CANCELLED (final)
```

Tahap yang tampil di stepper: **Diajukan → Kepala Lab → Kaprog → Disetujui → Disaring Creator**.

Aturan:
- Tahap Kepala Lab dan Kaprog berjalan paralel (A5). Status induk diturunkan dari kedua tahap:
  `REJECTED` bila ada yang `REJECTED`; selain itu `REVISION_REQUESTED` bila ada yang `REVISION`; selain itu `APPROVED` bila keduanya `APPROVED`; selain itu `SUBMITTED`.
- Menolak dan meminta revisi WAJIB menyertakan catatan (minimal 5 karakter).
- Ajukan ulang setelah revisi mereset kedua tahap ke `PENDING` (kecuali tahap otomatis milik pengaju, A6) dan menaikkan `revisionCount`.
- Penyaringan Creator hanya untuk status `APPROVED`. Creator memberi keputusan PER ITEM (`ACCEPTED`/`REJECTED` + catatan), lalu status induk menjadi `SCREENED`. Creator tidak boleh mengubah isi item maupun approval.

### B2. Model data — koleksi `procurement_requests`

File baru `app/src/main/java/com/example/data/model/ProcurementRequest.kt`. Ikuti konvensi `EquipmentLoan.kt`: `@IgnoreExtraProperties`, `@DocumentId val id`, `@ServerTimestamp` untuk `createdAt`/`updatedAt`, `Timestamp` Firestore, default value di semua properti. Timestamp di dalam map/list (mis. `at`) memakai `Timestamp.now()` karena `@ServerTimestamp` hanya bekerja di field level atas.

```kotlin
data class ProcurementItem(
    val name: String = "",
    val itemType: String = "EQUIPMENT",   // EQUIPMENT | SUPPLY
    val category: String = "",
    val quantity: Int = 1,                 // 1..100000
    val unit: String = "unit",
    val estUnitPrice: Long = 0L,           // rupiah, 0 = tidak diisi
    val specification: String = ""
)
data class ProcurementStage(
    val state: String = "PENDING",         // PENDING | APPROVED | REJECTED | REVISION
    val byUid: String = "", val byName: String = "", val byRole: String = "",
    val at: Timestamp? = null, val note: String = ""
)
data class ProcurementItemDecision(val decision: String = "", val note: String = "") // ACCEPTED | REJECTED
data class ProcurementTimelineEntry(
    val action: String = "", val byUid: String = "", val byName: String = "",
    val byRole: String = "", val at: Timestamp? = null, val note: String = ""
)
@IgnoreExtraProperties
data class ProcurementRequest(
    @DocumentId val id: String = "",
    val requestNo: String = "",            // mis. PGJ-20261209-K7Q2 (tanggal + 4 char acak; JANGAN pakai counter)
    val labId: String = "", val labName: String = "",
    val majorId: String = "", val majorCode: String = "",
    val title: String = "", val reason: String = "",
    val priority: String = "NORMAL",       // LOW | NORMAL | HIGH | URGENT
    val neededBy: Timestamp? = null,
    val items: List<ProcurementItem> = emptyList(),
    val status: String = "DRAFT",
    val approvals: Map<String, ProcurementStage> = mapOf("kepalaLab" to ProcurementStage(), "kaprog" to ProcurementStage()),
    val itemDecisions: Map<String, ProcurementItemDecision> = emptyMap(),  // kunci = indeks item "0","1",...
    val creatorReview: ProcurementStage = ProcurementStage(state = ""),     // diisi saat disaring
    val timeline: List<ProcurementTimelineEntry> = emptyList(),             // maks 60
    val revisionCount: Int = 0,
    val createdBy: String = "", val createdByName: String = "", val createdByRole: String = "",
    val submittedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
```

Alasan `itemDecisions` terpisah dari `items`: rules tidak bisa membandingkan isi list per elemen, tetapi bisa memastikan `newData.items == oldData.items` sehingga Creator tidak bisa mengubah isi pengajuan.

Logika murni (tanpa Firebase) ditaruh di `app/src/main/java/com/example/domain/ProcurementWorkflow.kt`, supaya bisa diuji unit dan jadi satu-satunya sumber kebenaran client:
`expectedStatus(approvals)`, `initialApprovals(creatorRole, uid, name)` (A6), `canApprove(user, request, stage)`, `canEdit(user, request)`, `canCancel(user, request)`, `canScreen(user, request)`, `stageForRole(role)` (`kepala_lab_tik`→`kepalaLab`, `kaprog`→`kaprog`, selain itu null).

### B3. Rules — koleksi baru (tambahkan ke `firestore.rules` dan `firestore.rules.next`)

Ini SKETSA. Finalkan, rapikan precedence `&&`/`||` dengan tanda kurung, dan uji di emulator. Fungsi bernama sama jangan bentrok dengan yang sudah ada. Di `firestore.rules` pakai `isPermEmail(callerEmail())` untuk Creator; di `.next` pakai `isSysadmin()`.

```
function procStageOf(role) { return role == 'kepala_lab_tik' ? 'kepalaLab' : 'kaprog'; }

function procExpectedStatus(ap) {
  let k = ap.kepalaLab.state; let g = ap.kaprog.state;
  return (k == 'REJECTED' || g == 'REJECTED') ? 'REJECTED'
       : (k == 'REVISION' || g == 'REVISION') ? 'REVISION_REQUESTED'
       : (k == 'APPROVED' && g == 'APPROVED') ? 'APPROVED'
       : 'SUBMITTED';
}

function isValidProcurement(d) {
  return d.get('labId', null) is string && d.labId.size() >= 1 && d.labId.size() <= 30 && d.labId != 'ALL' &&
    d.get('requestNo', null) is string && d.requestNo.size() >= 6 && d.requestNo.size() <= 40 &&
    d.get('title', null) is string && d.title.size() >= 3 && d.title.size() <= 120 &&
    d.get('reason', '') is string && d.get('reason', '').size() <= 1000 &&
    d.get('priority', 'NORMAL') in ['LOW','NORMAL','HIGH','URGENT'] &&
    d.get('status', '') in ['DRAFT','SUBMITTED','REVISION_REQUESTED','REJECTED','CANCELLED','APPROVED','SCREENED'] &&
    d.get('items', null) is list && d.items.size() >= 1 && d.items.size() <= 30 &&
    d.get('approvals', null) is map && d.approvals.keys().hasOnly(['kepalaLab','kaprog']) &&
    d.get('timeline', []) is list && d.get('timeline', []).size() <= 60 &&
    d.get('createdBy', null) is string &&
    d.get('createdByRole', null) is string;
}
```

Aturan tiap operasi (semua non-Creator juga butuh `!isNonPermMaintenanceReadOnly()` dan `isUserRecordActiveApproved`):

- **read**: `hasLabScope(resource.data.labId)` (Creator lolos lewat helper itu; list Creator tanpa filter lab diizinkan).
- **create**: `isValidProcurement`, `createdBy == request.auth.uid`, `status in ['DRAFT','SUBMITTED']`, `canCallerWriteScopedLab(labId, false, '')`, dan `approvals` "fresh": kedua tahap `PENDING`, KECUALI tahap yang cocok dengan peran pembuat boleh `APPROVED` bila `byUid == request.auth.uid` dan peran pembuat memang `kepala_lab_tik`/`kaprog` (A6). Bila `status == 'SUBMITTED'` maka `status == procExpectedStatus(approvals)` dan `submittedAt` terisi. `itemDecisions` kosong, `creatorReview.state == ''`.
- **update oleh pengaju** (`resource.data.createdBy == auth.uid`, `labId`/`createdBy`/`requestNo` tidak berubah, `userLabAllowed`):
  (a) edit/ajukan: `resource.status in ['DRAFT','REVISION_REQUESTED']` → `status in ['DRAFT','SUBMITTED']` dengan approvals "fresh" seperti create;
  (b) batal: `resource.status in ['DRAFT','SUBMITTED','REVISION_REQUESTED']` → `'CANCELLED'`, hanya `affectedKeys().hasOnly(['status','updatedAt','timeline'])`.
- **update oleh approver** (`role in ['kepala_lab_tik','kaprog']`, `userLabAllowed(u, resource.labId)`): `resource.status == 'SUBMITTED'`, tahap milik perannya `PENDING` sebelumnya dan `state in ['APPROVED','REJECTED','REVISION']` sesudahnya dengan `byUid == auth.uid`; tahap lawan TIDAK berubah (`request.resource.data.approvals[other] == resource.data.approvals[other]`); `status == procExpectedStatus(request.resource.data.approvals)`; `affectedKeys().hasOnly(['approvals','status','updatedAt','timeline'])`. Staf TIDAK punya jalur ini.
- **update oleh Creator** (penyaringan): `resource.status == 'APPROVED'` → `'SCREENED'`; `request.resource.data.approvals == resource.data.approvals`; `request.resource.data.items == resource.data.items`; `creatorReview.byUid == auth.uid`; `affectedKeys().hasOnly(['itemDecisions','status','creatorReview','updatedAt','timeline'])`.
- **delete**: Creator (`isPermEmail`/`isSysadmin`), atau pengaju selama `status == 'DRAFT'`.

Batasan yang perlu dicatat: rules tidak bisa memvalidasi isi tiap elemen `items`, jadi batas `quantity`/`name` ditegakkan di client dan lewat `ProcurementWorkflow`. Jangan menambahkan loop palsu di rules.

Indeks (`firestore.indexes.json`, ikuti format entri yang ada):
- `procurement_requests`: `labId ASC, createdAt DESC`
- `procurement_requests`: `status ASC, updatedAt DESC` (antrean Creator)
- `procurement_requests`: `createdBy ASC, createdAt DESC`

### B4. Repository

`app/src/main/java/com/example/data/repository/ProcurementRepository.kt`, didaftarkan di `SimlabRepositories.kt`, dengan pola yang sama seperti `LoanRepository`:
- `observeByLabs(labIds)` (pakai pola query per-lab dan `limit` yang dipakai repository lain; JANGAN membuat listener tanpa `limit`), `observeAwaitingScreening()` dan `observeScreened()` (khusus Creator, query `status == ...`).
- `saveDraft`, `submit`, `resubmit`, `cancel`, `delete`.
- `decide(requestId, stage, decision, note)` untuk Kepala Lab/Kaprog. WAJIB memakai `db.runTransaction`: baca dokumen terbaru, validasi lewat `ProcurementWorkflow`, lalu tulis dengan dotted path (`approvals.kepalaLab`, `status`, `timeline`, `updatedAt`) supaya dua approver yang menyetujui bersamaan tidak saling menimpa. Status induk dihitung dari data hasil baca di dalam transaksi.
- `screen(requestId, decisions, note)` untuk Creator.
- Gunakan `FirestoreProvider.requireOnlineForAtomicTransaction(...)` seperti di `LoanRepository.createLoan` (baris ~104) untuk operasi transaksional.
- Setiap aksi memanggil `auditRepository.logActivity` (B6).

### B5. Navigasi dan akses

1. `SimlabNavigation.kt`: tambah destinasi setelah `REPORTS`, sebelum `STOCK_OPNAME`:
   `PROCUREMENT("procurement", "Pengajuan Alat & Bahan", "Equipment & Supply Requests", "Pengajuan", "Requests", Icons.Default.ShoppingCart, false, false, true)`
   (`requiresCreatorWeb = false`, bukan bottom nav, ada di drawer). JANGAN masukkan ke `STAF_HIDDEN_DESTINATIONS`; keempat peran harus bisa melihatnya.
2. `SimlabNavRouter.kt`: tambah cabang `PROCUREMENT -> ProcurementScreen(...)` (ikuti cara `LOAN` di baris ~284). Di blok `onNavigateEntity` (baris ~749-765) tambah `"PROCUREMENT_REQUEST" -> SimlabNavDestination.PROCUREMENT`.
3. Perbarui semua tempat yang menghitung/mengenumerasi destinasi: `SimlabShellChrome.kt` (drawer), `SimlabAppShell.kt`, `PreferencesSettingsScreen.kt`, dan tes yang menghitung jumlah destinasi. Cari dengan `grep -rn "SimlabNavDestination.REPORTS" app/src` dan cermati semua yang menyebut REPORTS.
4. Tambahkan `AccessAction.SUBMIT_PROCUREMENT`, `AccessAction.APPROVE_PROCUREMENT`, `AccessAction.SCREEN_PROCUREMENT` di `AccessPolicy.kt`:
   `SUBMIT_PROCUREMENT` → peran operator dengan scope lab (atau Creator); `APPROVE_PROCUREMENT` → `KEPALA_LAB_TIK`/`KAPROG` dengan scope lab (Creator TIDAK, A7); `SCREEN_PROCUREMENT` → `isPermanentCreatorWeb`.

### B6. UI

File baru: `ui/screens/ProcurementScreen.kt` (+ komponen di `ui/components/Procurement*.kt`). Pakai `LazyColumn` dengan `key = request.id` (bukan indeks). Pakai `collectAsStateWithLifecycle`. Tambahkan `testTag` pada elemen utama.

**Tab (tampil menurut peran):**
- **Pengajuan** (semua peran): daftar pengajuan lab dalam scope, filter chip status dan prioritas, tombol "Buat Pengajuan".
- **Perlu Persetujuan** (Kepala Lab dan Kaprog saja): pengajuan `SUBMITTED` yang tahap miliknya masih `PENDING`; tampilkan badge jumlah.
- **Antrean Creator** (hanya `isPermanentCreatorWeb`): pengajuan `APPROVED` (menunggu penyaringan) dan `SCREENED`. Filter: lab, jurusan, prioritas, jenis item (alat/bahan), rentang tanggal, pencarian teks. Header ringkasan: jumlah pengajuan dan total estimasi biaya hasil filter. Aksi: dialog "Saring" per pengajuan (per item Terima/Tolak + catatan) dan aksi massal "Terima semua item" untuk pengajuan terpilih. Ekspor hasil filter memakai helper ekspor/bagikan yang SUDAH ada di proyek (cari `exportCsv`, `ShareCompat`, atau helper ekspor audit/inventaris); bila tidak ada helper yang layak, lewati ekspor dan laporkan, jangan tambah library.

**Detail pengajuan:** stepper 5 tahap dengan chip status per tahap (Menunggu/Disetujui/Ditolak/Revisi), nama, waktu, catatan; daftar item; linimasa; tombol aksi menurut peran dan status (Ajukan, Ubah, Batal, Setujui, Minta Revisi, Tolak, Saring). Tolak dan Minta Revisi membuka dialog catatan wajib.

**Form buat/ubah:** pilih lab (hanya lab dalam scope), judul, alasan, prioritas, tanggal dibutuhkan, editor item (tambah/hapus, Alat/Bahan, nama, kategori, jumlah, satuan, estimasi harga opsional, spesifikasi). Tombol "Simpan Draft" dan "Ajukan". Validasi sama dengan rules (1-30 item, jumlah 1-100000, judul 3-120 karakter).

### B7. Audit dan notifikasi

`entityType = "PROCUREMENT_REQUEST"`, `labId` = lab pengajuan (agar fan-out topik lab dan topik Creator berjalan lewat `LabNotificationRepository.publishFromAudit`). Gunakan awalan aksi yang dikenali `LabNotification.normalizeMutationAction` (baris 83):
`CREATE_PROCUREMENT_REQUEST` (saat diajukan), `UPDATE_PROCUREMENT_REQUEST` (ajukan ulang/ubah), `APPROVE_PROCUREMENT_REQUEST`, `REJECT_PROCUREMENT_REQUEST`, `UPDATE_PROCUREMENT_REVISION_REQUESTED`, `UPDATE_PROCUREMENT_CANCELLED`, `APPROVE_PROCUREMENT_SCREENING`, `DELETE_PROCUREMENT_REQUEST`. Simpan draft TIDAK dicatat.

Tempat yang menyebut tipe entitas harus ditambah (cari dengan `grep -rn '"EQUIPMENT_LOAN"' app/src/main`):
- `ui/theme/SimlabStrings.kt:632` (label entitas)
- `data/model/LabNotification.kt:39` (label kategori)
- `worker/SimlabFirebaseMessagingService.kt:152` (gating preferensi: petakan ke preferensi umum yang sudah ada; JANGAN menambah layar preferensi baru)
- `ui/screens/NotificationCenterScreen.kt:240` (navigasi saat notifikasi diketuk)
- `ui/navigation/SimlabNavRouter.kt:755` (sudah di B5)

Rules `lab_notifications` dan `audit_logs` tidak mewhitelist `entityType` (hanya batas panjang), jadi tidak perlu perubahan di sana.

### B8. Tes untuk Bagian B

1. `ProcurementWorkflowTest` (unit, tanpa Firebase): `expectedStatus` untuk semua kombinasi tahap; `initialApprovals` untuk tiap peran pembuat (A6); Staf tidak bisa `canApprove`; Creator tidak bisa `canApprove`; Kepala Lab hanya bisa tahap `kepalaLab`; `canScreen` hanya Creator dan hanya status `APPROVED`; `canCancel` ditolak setelah `APPROVED`.
2. `AccessPolicyTest`: aksi `SUBMIT_/APPROVE_/SCREEN_PROCUREMENT` per peran; `canSee(PROCUREMENT, staf)` = true.
3. `firestore.test.js`, tes baru "Procurement requests" untuk `firestore.rules` dan `.next`: (a) Staf/Kepala/Kaprog/Creator bisa membuat; (b) Staf tidak bisa menyetujui, menolak, atau menyaring; (c) Kepala Lab hanya bisa menulis `approvals.kepalaLab`, bukan `kaprog`; (d) status induk salah (mis. `APPROVED` saat baru satu tahap) ditolak; (e) Creator tidak bisa menyaring selain dari status `APPROVED`, tidak bisa mengubah `approvals` atau `items`; (f) pengaju tidak bisa mengubah setelah `SUBMITTED` kecuali batal; (g) lintas lab ditolak; (h) maintenance read-only memblokir non-Creator; (i) hapus hanya Creator atau pengaju saat `DRAFT`.
4. Tes Compose render: tambahkan satu tes sederhana untuk `ProcurementScreen` mengikuti pola `ScreensComposeRenderTest` (daftar kosong dan daftar berisi). Jika terlalu berat, laporkan alasannya.

---

## 2. Urutan kerja

1. Bagian A: helper → `AccessPolicy` → titik UI → rules live → rekonsiliasi `.next` → audit → tes. Jalankan tes unit dan rules dulu sebelum lanjut.
2. Bagian B: model + `ProcurementWorkflow` + tesnya → rules + indeks + tesnya → repository → navigasi + akses → UI → audit/notifikasi.
3. Versi 3.4.3, `RELEASE_NOTES.md`, `docs/ROLLOUT_RULES.md`, `firebase-blueprint.json` (tambahkan koleksi `procurement_requests`). Cari tempat lain yang mendaftar koleksi dengan `grep -rln "equipment_loans" --exclude-dir=node_modules .`; tambahkan `procurement_requests` HANYA di daftar yang memang mengenumerasi semua koleksi (backup/health). Jika ragu, jangan tambah dan laporkan.

**Urutan rilis (tuliskan di `docs/ROLLOUT_RULES.md`):**
1. Deploy `firestore.rules` + `firestore.indexes.json` LEBIH DULU (hanya melonggarkan + koleksi baru, aman untuk klien 3.4.2). Tunggu indeks `READY`.
2. Baru rilis APK 3.4.3. Jika urutannya dibalik, layar Pengajuan akan permission-denied dan Staf masih gagal menghapus.
3. `firestore.rules.next` tetap draf, TIDAK dideploy di rilis ini.

---

## 3. Laporan akhir (wajib, jujur)

Sertakan:
1. Daftar file yang diubah dan ditambah.
2. Hasil nyata tiap tes (lulus/gagal/tidak dijalankan beserta alasannya). Jangan menulis "lulus" untuk yang tidak dijalankan.
3. Daftar pemakai `canAdminLab`/`canUserApproveInLab` yang MASIH ada (A2) dan konfirmasi bahwa Analitik, Dokumen, dan audit lintas lab tidak berubah perilakunya untuk Staf, sedangkan Opname dan Perawatan kini CRUD sesuai D5 (sesi `FINALIZED` tetap immutable).
4. Jalur audit yang ditambahkan (A5).
5. Hal yang tidak dikerjakan atau diragukan (mis. ekspor Creator bila tidak ada helper, tes Compose).
6. Konfirmasi bahwa `app/proguard-rules.pro` baris 18-23 dan `scripts/ci-smoke-release.sh` tidak berubah.
