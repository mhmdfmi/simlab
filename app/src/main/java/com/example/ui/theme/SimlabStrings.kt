package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.example.data.model.inventory.AnnouncementPriority
import com.example.data.model.inventory.AnnouncementScope
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.BorrowerType
import com.example.data.model.inventory.ConsumableTxType
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.LabNotification
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceInterval
import com.example.data.model.inventory.MaintenanceScope
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.MaintenanceType
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.shared.PersonnelType
import com.example.util.BookingSortOption
import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.inventory.ShiftPeriod
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.AppLanguage
import com.example.util.AssetSortOption
import com.example.util.DocumentFileTypeFilter
import com.example.util.DocumentSortOption
import com.example.util.OperationalSortOption
import com.example.util.RecordSortOrder

/**
 * Single Source of Truth for bilingual (Indonesian / English) glossary terms,
 * enum labels, common UI labels, and structured validation/error translations.
 *
 * Mandatory Unified Glossary:
 * - Aset <-> Asset / Assets
 * - Ruang Lab <-> Lab Room / Lab Rooms
 * - Peminjaman Alat <-> Equipment Loans
 * - Peminjaman Lab <-> Lab Bookings
 * - Perawatan <-> Maintenance
 * - Bahan Habis Pakai <-> Consumables
 */
object SimlabStrings {

    fun pick(lang: AppLanguage, id: String, en: String): String =
        if (lang == AppLanguage.ENGLISH) en else id

    // --- Unified Glossary Terms ---
    fun asset(lang: AppLanguage): String = pick(lang, "Aset", "Asset")
    fun assets(lang: AppLanguage): String = pick(lang, "Aset", "Assets")
    fun labRoom(lang: AppLanguage): String = pick(lang, "Ruang Lab", "Lab Room")
    fun labRooms(lang: AppLanguage): String = pick(lang, "Ruang Lab", "Lab Rooms")
    fun allLabRooms(lang: AppLanguage): String = pick(lang, "Semua Ruang Lab", "All Lab Rooms")
    fun equipmentLoans(lang: AppLanguage): String = pick(lang, "Peminjaman Alat", "Equipment Loans")
    fun labBookings(lang: AppLanguage): String = pick(lang, "Peminjaman Lab", "Lab Bookings")
    fun maintenance(lang: AppLanguage): String = pick(lang, "Perawatan", "Maintenance")
    fun consumables(lang: AppLanguage): String = pick(lang, "Bahan Habis Pakai", "Consumables")
    fun workstations(lang: AppLanguage): String = pick(lang, "Unit Workstation", "Workstation Units")
    fun shiftLogbook(lang: AppLanguage): String = pick(lang, "Buku Log & Shift Lab", "Lab Daily & Shift Logbook")
    fun assetTimeline360(lang: AppLanguage): String = pick(lang, "Riwayat 360° Aset", "Asset 360° Timeline")
    fun backupRestore(lang: AppLanguage): String = pick(lang, "Backup & Restore Data", "Backup & Restore")
    fun dataHealth(lang: AppLanguage): String = pick(lang, "Pemeriksa Data Health", "Data Health Inspector")
    fun bulkImport(lang: AppLanguage): String = pick(lang, "Import Massal CSV/XLSX", "Bulk CSV/XLSX Import")
    fun globalAnnouncements(lang: AppLanguage): String = pick(lang, "Pengumuman Global", "Global Announcements")
    fun securityAuditRadar(lang: AppLanguage): String = pick(lang, "Radar Keamanan & Audit", "Security & Audit Radar")
    fun procurement(lang: AppLanguage): String = pick(lang, "Pengajuan Alat & Bahan", "Equipment & Supply Requests")

    // --- Common Actions ---
    fun save(lang: AppLanguage): String = pick(lang, "Simpan", "Save")
    fun saving(lang: AppLanguage): String = pick(lang, "Menyimpan...", "Saving...")
    fun cancel(lang: AppLanguage): String = pick(lang, "Batal", "Cancel")
    fun close(lang: AppLanguage): String = pick(lang, "Tutup", "Close")
    fun delete(lang: AppLanguage): String = pick(lang, "Hapus", "Delete")
    fun edit(lang: AppLanguage): String = pick(lang, "Edit", "Edit")
    fun add(lang: AppLanguage): String = pick(lang, "Tambah", "Add")
    fun search(lang: AppLanguage): String = pick(lang, "Cari", "Search")
    fun filter(lang: AppLanguage): String = pick(lang, "Filter", "Filter")
    fun sort(lang: AppLanguage): String = pick(lang, "Urutkan", "Sort")
    fun exportExcel(lang: AppLanguage): String = pick(lang, "Ekspor Excel", "Export Excel")
    fun all(lang: AppLanguage): String = pick(lang, "Semua", "All")
    fun back(lang: AppLanguage): String = pick(lang, "Kembali", "Back")
    fun openMenu(lang: AppLanguage): String = pick(lang, "Buka Menu", "Open Menu")
    fun settings(lang: AppLanguage): String = pick(lang, "Pengaturan", "Settings")
    fun notifications(lang: AppLanguage): String = pick(lang, "Pusat Notifikasi", "Notification Center")
    fun noData(lang: AppLanguage): String = pick(lang, "Belum ada data", "No data available")
    fun scanQr(lang: AppLanguage): String = pick(lang, "Pindai QR", "Scan QR")
    fun focusTable(lang: AppLanguage): String = pick(lang, "Tabel Fokus", "Focus Table")
    fun refresh(lang: AppLanguage): String = pick(lang, "Muat Ulang", "Refresh")
    fun confirm(lang: AppLanguage): String = pick(lang, "Konfirmasi", "Confirm")
    fun approve(lang: AppLanguage): String = pick(lang, "Setujui", "Approve")
    fun reject(lang: AppLanguage): String = pick(lang, "Tolak", "Reject")
    fun reset(lang: AppLanguage): String = pick(lang, "Reset", "Reset")
    fun unitCount(count: Int, lang: AppLanguage): String =
        pick(lang, "$count unit", if (count == 1) "$count unit" else "$count units")

    // --- Common Error & Validation Translator ---
    fun localizeMessage(raw: String?, lang: AppLanguage, fallbackId: String = "Terjadi kesalahan.", fallbackEn: String = "An unexpected error occurred."): String {
        val msg = raw?.trim().orEmpty()
        if (msg.isBlank()) return pick(lang, fallbackId, fallbackEn)
        if (lang == AppLanguage.INDONESIAN) return msg

        val exactMap = mapOf(
            "Total stok tidak boleh negatif." to "Total stock cannot be negative.",
            "Rincian jumlah kondisi aset tidak boleh negatif." to "Asset condition breakdown counts cannot be negative.",
            "PIN harus berupa 4 hingga 6 digit angka." to "PIN must be 4 to 6 digits.",
            "Hanya Creator Web Permanen yang dapat mengelola data ini." to "Only Permanent Creator Web can manage this data.",
            "Akses ditolak." to "Access denied.",
            "Sesi perangkat ini telah diakhiri dari perangkat lain." to "This device session was terminated from another device.",
            "Permintaan akses tidak ditemukan atau telah dibatalkan." to "Access request not found or has been cancelled.",
            "Akses disetujui! Memuat aplikasi..." to "Access approved! Loading application...",
            "Masih menunggu persetujuan Creator Web." to "Still waiting for Creator Web approval.",
            "Kode aset wajib diisi." to "Asset code is required.",
            "Nama aset wajib diisi." to "Asset name is required.",
            "Asset ID tidak boleh kosong" to "Asset ID cannot be empty.",
            "Data aset tidak ditemukan." to "Asset data not found.",
            "Ruang Lab wajib dipilih." to "Lab Room must be selected.",
            "Laboratorium wajib dipilih." to "Lab Room must be selected.",
            "Asset ID wajib diisi." to "Asset ID is required.",
            "Asset ID tidak valid." to "Asset ID is invalid.",
            "Label unit workstation wajib diisi (misal PC-01)." to "Workstation unit label is required (e.g., PC-01).",
            "Jumlah generate unit harus antara 1 hingga 60 unit." to "Unit generation count must be between 1 and 60.",
            "ID unit workstation tidak valid." to "Workstation unit ID is invalid.",
            "Kode bahan wajib diisi." to "Consumable code is required.",
            "Nama bahan wajib diisi." to "Consumable name is required.",
            "Stok tidak boleh negatif." to "Stock cannot be negative.",
            "Batas minimum stok tidak boleh negatif." to "Minimum stock threshold cannot be negative.",
            "ID bahan tidak valid." to "Consumable ID is invalid.",
            "Jumlah transaksi harus lebih dari 0." to "Transaction quantity must be greater than 0.",
            "Keterangan sumber/pemakaian wajib diisi." to "Source or usage purpose is required.",
            "Bahan habis pakai tidak ditemukan." to "Consumable item not found.",
            "Tanggal log wajib diisi." to "Log date is required.",
            "Catatan ringkasan shift wajib diisi." to "Shift summary notes are required.",
            "ID log shift tidak valid." to "Shift log ID is invalid.",
            "Judul pengumuman wajib diisi." to "Announcement title is required.",
            "Isi pesan pengumuman wajib diisi." to "Announcement message is required.",
            "Judul tugas maintenance wajib diisi." to "Maintenance task title is required.",
            "Tanggal jadwal maintenance wajib ditentukan." to "Maintenance schedule date must be set.",
            "Pilih aset target maintenance terlebih dahulu." to "Please select a target asset for maintenance first.",
            "Pilih minimal 1 label unit / PC untuk maintenance per-unit." to "Select at least 1 unit / PC label for per-unit maintenance.",
            "ID tugas maintenance tidak valid." to "Maintenance task ID is invalid.",
            "Judul tugas wajib diisi." to "Task title is required.",
            "ID tugas tidak valid." to "Task ID is invalid.",
            "Jadwal maintenance tidak ditemukan." to "Maintenance schedule not found.",
            "Tugas maintenance tidak ditemukan." to "Maintenance task not found.",
            "Tugas maintenance ini sudah ditandai selesai." to "This maintenance task is already marked completed.",
            "Deskripsi kerusakan wajib diisi." to "Damage description is required.",
            "ID laporan tidak valid." to "Report ID is invalid.",
            "Laporan kerusakan tidak ditemukan." to "Damage report not found.",
            "Judul sesi opname wajib diisi." to "Stock opname session title is required.",
            "Identitas petugas tidak valid." to "Staff identity is invalid.",
            "ID sesi opname tidak valid." to "Stock opname session ID is invalid.",
            "ID aset item opname tidak valid." to "Stock opname item asset ID is invalid.",
            "Jumlah fisik tidak boleh negatif." to "Physical counts cannot be negative.",
            "Sesi opname tidak ditemukan." to "Stock opname session not found.",
            "Sesi stock opname tidak ditemukan." to "Stock opname session not found.",
            "Sesi opname sudah difinalisasi dan bersifat permanen." to "Stock opname session is finalized and locked.",
            "Sesi opname ini sudah difinalisasi sebelumnya." to "This stock opname session has already been finalized.",
            "Sesi opname sudah difinalisasi oleh petugas lain." to "Stock opname session was already finalized by another staff member.",
            "Item aset opname tidak ditemukan." to "Stock opname asset item not found.",
            "ID sesi tidak valid." to "Session ID is invalid.",
            "Sesi opname yang sudah difinalisasi tidak dapat dihapus." to "Finalized stock opname sessions cannot be deleted.",
            "Daftar alat yang dipinjam tidak boleh kosong." to "Borrowed equipment list cannot be empty.",
            "Nama peminjam wajib diisi." to "Borrower name is required.",
            "Jumlah alat yang dipinjam harus minimal 1." to "Quantity per borrowed equipment must be at least 1.",
            "ID peminjaman tidak valid." to "Loan ID is invalid.",
            "Daftar alat tidak boleh kosong." to "Equipment list cannot be empty.",
            "Jumlah alat harus minimal 1." to "Equipment quantity must be at least 1.",
            "Data peminjaman tidak ditemukan." to "Equipment loan record not found.",
            "Sesi peminjaman aktif tidak dapat dihapus sebelum alat dikembalikan terlebih dahulu." to "Active loan session cannot be deleted before all equipment is returned.",
            "Peminjaman ini sudah berstatus dikembalikan." to "This loan has already been marked as returned.",
            "Kode laboratorium tidak valid." to "Lab Room code is invalid.",
            "Nama laboratorium wajib diisi." to "Lab Room name is required.",
            "Kapasitas laboratorium harus lebih dari 0." to "Lab Room capacity must be greater than 0.",
            "Kode laboratorium wajib diisi." to "Lab Room code is required.",
            "Berkas JSON cadangan tidak dapat dibaca / kosong." to "Backup JSON file is unreadable or empty.",
            "File JSON bukan berkas cadangan SIMLAB yang valid." to "JSON file is not a valid SIMLAB backup bundle.",
            "Hanya Creator Web Permanen yang dapat menjalankan restore data global." to "Only Permanent Creator Web can execute global data restore.",
            "Tidak dapat membuka berkas tujuan." to "Cannot open destination file.",
            "Tidak dapat membaca berkas JSON." to "Cannot read JSON file.",
            "Gagal menulis template CSV." to "Failed to write CSV template.",
            "Gagal menulis template XLSX." to "Failed to write XLSX template.",
            "Tidak dapat membuka berkas import." to "Cannot open import file.",
            "Aset inventaris wajib dipilih." to "Inventory asset must be selected.",
            "Aset inventaris tidak ditemukan." to "Inventory asset not found.",
            "Kondisi laporan kerusakan harus Rusak Ringan, Rusak Berat, atau Hilang." to "Reported damage condition must be Minor Damage, Heavy Damage, or Lost.",
            "Jumlah unit terdampak harus minimal 1." to "Affected unit quantity must be at least 1.",
            "Jumlah kondisi pengembalian tidak boleh negatif." to "Return condition quantities cannot be negative.",
            "Akun belum aktif untuk membuat pengajuan." to "Your account is not active to create a request.",
            "Dokumen pengajuan tidak ditemukan." to "Procurement request document not found.",
            "Pengajuan tidak ditemukan." to "Procurement request not found.",
            "Hanya pembuat pengajuan yang dapat mengubah dokumen ini." to "Only the requester can edit this document.",
            "Ruang Lab pengajuan tidak dapat diubah setelah dibuat." to "Lab Room cannot be changed after the request is created.",
            "Pengajuan hanya dapat diubah saat berstatus Draft atau Perlu Revisi." to "Requests can only be edited while in Draft or Revision Requested status.",
            "ID pengajuan tidak valid." to "Procurement request ID is invalid.",
            "Creator Web tidak menyetujui tahap Kepala Lab atau Kaprog." to "Creator Web cannot approve Lab Head or Program Head stages.",
            "Keputusan tahap tidak valid." to "Approval stage decision is invalid.",
            "Peran Anda tidak memiliki wewenang persetujuan pengajuan." to "Your role is not authorized to approve procurement requests.",
            "Tahap persetujuan tidak sesuai dengan peran Anda." to "Approval stage does not match your role.",
            "Catatan penolakan atau permintaan revisi minimal 5 karakter." to "Rejection or revision note must be at least 5 characters.",
            "Pengajuan bukan berstatus Menunggu Persetujuan." to "Request is not awaiting approval.",
            "Tahap ini sudah diputuskan sebelumnya." to "This stage has already been decided.",
            "Hanya Creator Web Permanen yang dapat melakukan penyaringan akhir." to "Only Permanent Creator Web can perform final screening.",
            "Hanya pengajuan berstatus Disetujui yang dapat disaring Creator." to "Only Approved requests can be screened by Creator.",
            "Pengajuan tidak memiliki item." to "Request has no items.",
            "Hanya pembuat pengajuan yang dapat membatalkan." to "Only the requester can cancel this request.",
            "Pengajuan yang sudah disetujui/disaring tidak dapat dibatalkan." to "Approved or screened requests cannot be cancelled.",
            "Pengajuan hanya dapat dihapus oleh Creator Web atau pembuat saat masih Draft." to "Requests can only be deleted by Creator Web or the creator while still Draft.",
            "Judul pengajuan harus 3-120 karakter." to "Request title must be 3-120 characters.",
            "Alasan pengajuan maksimal 1000 karakter." to "Request reason must be at most 1000 characters.",
            "Pengajuan harus berisi 1-30 item." to "Request must contain 1-30 items.",
            "Nama item wajib diisi (maks 120 karakter)." to "Item name is required (max 120 characters).",
            "Jenis item harus Alat atau Bahan." to "Item type must be Equipment or Supply.",
            "Jumlah item harus antara 1 dan 100.000." to "Item quantity must be between 1 and 100,000.",
            "Satuan item wajib diisi." to "Item unit is required.",
            "Estimasi harga tidak boleh negatif." to "Estimated price cannot be negative.",
            "Data pengajuan belum valid." to "Procurement request input is invalid."
        )
        exactMap[msg]?.let { return it }

        return msg
            .replace("Total rincian kondisi (", "Condition breakdown total (")
            .replace(") harus sama dengan Total Stok (", ") must equal Total Stock (")
            .replace("Stok tersedia harus berada di antara 0 dan ", "Available stock must be between 0 and ")
            .replace("Versi skema cadangan (", "Backup schema version (")
            .replace(") tidak didukung.", ") is not supported.")
            .replace("Stok siap pakai (", "Usable stock (")
            .replace(" unit) lebih kecil dari yang sedang dipinjam (", " units) is lower than currently borrowed (")
            .replace(" unit).", " units).")
            .replace("Total stok tidak boleh kurang dari jumlah yang sedang dipinjam (", "Total stock cannot be lower than currently borrowed (")
            .replace("Unit workstation tidak dapat dihapus karena ", "Workstation unit cannot be deleted because ")
            .replace(" unit aset '", " units of asset '")
            .replace("' sedang dipinjam.", "' are currently borrowed.")
            .replace(" masih memiliki ", " still has ")
            .replace(" unit workstation terdaftar di ", " registered workstation units in ")
            .replace(". Hapus unit workstation terlebih dahulu sebelum memindahkan Ruang Lab.", ". Delete workstation units first before moving the Lab Room.")
            .replace(" laporan kerusakan aktif di ", " open damage report(s) in ")
            .replace(". Selesaikan atau tolak laporan terlebih dahulu sebelum memindahkan Ruang Lab.", ". Resolve or reject open reports first before moving the Lab Room.")
            .replace(" belum memiliki data inventaris untuk dilakukan stock opname.", " has no inventory data for stock opname.")
            .replace(" sedang dipinjam ", " is currently borrowed for ")
            .replace(", melebihi stok siap pakai fisik (", ", exceeding physical usable stock (")
            .replace(" tidak dapat dihapus karena masih memiliki ", " cannot be deleted because it still has ")
            .replace(" sesi peminjaman aktif (", " active loan sessions (")
            .replace(" laporan kerusakan aktif.", " open damage reports.")
            .replace(" aset inventaris terdaftar.", " registered inventory assets.")
            .replace(" jadwal/peminjaman ruang aktif.", " active lab bookings/schedules.")
            .replace(" peminjaman alat aktif.", " active equipment loans.")
            .replace(" laporan kerusakan belum selesai.", " unresolved damage reports.")
            .replace(" tidak memiliki unit siap pakai (rusak berat/hilang seluruhnya).", " has no usable units (all heavy damage/lost).")
            .replace(" berstatus Afkir/Nonaktif dan tidak dapat dipinjam.", " is decommissioned and cannot be borrowed.")
            .replace(" berstatus ", " has status ")
            .replace(" tidak memiliki unit siap pakai.", " has no usable units.")
            .replace(" tidak mencukupi (tersedia siap pakai: ", " is insufficient (usable available: ")
            .replace(", diminta: ", ", requested: ")
            .replace(" sudah digunakan oleh aset lain di ", " is already used by another asset in ")
            .replace(" sudah terdaftar di ", " already exists in ")
            .replace(". Gunakan aset yang sudah ada atau tambahkan stoknya.", ". Use the existing asset or increase its stock instead.")
            .replace("Aset dengan nama, merek, dan model yang sama (", "An asset with the same name, brand, and model (")
            .replace("Kode bahan '", "Consumable code '")
            .replace("Nama bahan '", "Consumable name '")
            .replace("' sudah digunakan oleh bahan lain di ", "' is already used by another consumable in ")
            .replace(" memiliki Registri Workstation. Pilih unit / PC yang terdampak.", " has a Workstation Registry. Select the affected unit(s) / PC(s).")
            .replace("Unit workstation '", "Workstation unit '")
            .replace("' tidak ditemukan pada aset '", "' was not found on asset '")
            .replace(" dan tidak dapat dilaporkan sebagai ", " and cannot be reported as ")
            .replace("Jumlah unit (", "Unit quantity (")
            .replace(") melebihi batas yang dapat dilaporkan (", ") exceeds the reportable limit (")
            .replace(" unit) untuk kondisi ", " units) for condition ")
            .replace("Jumlah rincian kondisi pengembalian '", "Return condition breakdown counts for '")
            .replace("' tidak boleh negatif.", "' cannot be negative.")
            .replace("Total rincian kondisi pengembalian '", "Total return condition counts for '")
            .replace(") harus sama dengan jumlah dipinjam (", ") must equal the borrowed quantity (")
            .replace("Aset yang sedang dipinjam (", "Borrowed asset (")
            .replace(" unit) tidak dapat dipindahkan ke lab lain.", " units) cannot be moved to another lab room.")
            .replace("Pemakaian (", "Usage (")
            .replace(") melebihi stok tersedia (", ") exceeds available stock (")
            .replace("Rusak Berat", "Heavy Damage")
            .replace("Rusak Ringan", "Minor Damage")
            .replace("Dipinjam", "Borrowed")
            .replace("Hilang", "Lost")
            .replace("Gagal menyimpan", "Failed to save")
            .replace("Gagal menghapus", "Failed to delete")
            .replace("Gagal memuat", "Failed to load")
            .replace("Gagal memperbarui", "Failed to update")
            .replace("Akses ditolak", "Access denied")
            .replace("tidak boleh kosong", "cannot be empty")
            .replace("tidak valid", "is invalid")
            .replace("melebihi stok tersedia", "exceeds available stock")
            .replace("sudah terdaftar", "already exists")
            .replace("Tidak ditemukan", "Not found")
    }
}

@Composable
@ReadOnlyComposable
fun AssetCondition.localizedName(lang: AppLanguage = LocalAppLanguage.current): String = when (this) {
    AssetCondition.GOOD -> SimlabStrings.pick(lang, "Baik", "Good")
    AssetCondition.MINOR_DAMAGE -> SimlabStrings.pick(lang, "Rusak Ringan", "Minor Damage")
    AssetCondition.HEAVY_DAMAGE -> SimlabStrings.pick(lang, "Rusak Berat", "Heavy Damage")
    AssetCondition.LOST -> SimlabStrings.pick(lang, "Hilang", "Lost")
}

fun AssetCondition.labelFor(lang: AppLanguage): String = when (this) {
    AssetCondition.GOOD -> SimlabStrings.pick(lang, "Baik", "Good")
    AssetCondition.MINOR_DAMAGE -> SimlabStrings.pick(lang, "Rusak Ringan", "Minor Damage")
    AssetCondition.HEAVY_DAMAGE -> SimlabStrings.pick(lang, "Rusak Berat", "Heavy Damage")
    AssetCondition.LOST -> SimlabStrings.pick(lang, "Hilang", "Lost")
}

fun AssetStatus.labelFor(lang: AppLanguage): String = when (this) {
    AssetStatus.AVAILABLE -> SimlabStrings.pick(lang, "Tersedia", "Available")
    AssetStatus.IN_USE -> SimlabStrings.pick(lang, "Sedang Dipakai", "In Use")
    AssetStatus.UNDER_REPAIR -> SimlabStrings.pick(lang, "Dalam Perbaikan", "Under Repair")
    AssetStatus.DISPOSED -> SimlabStrings.pick(lang, "Nonaktif / Afkir", "Decommissioned")
}

fun BorrowerType.labelFor(lang: AppLanguage): String = when (this) {
    BorrowerType.TEACHER -> SimlabStrings.pick(lang, "Guru", "Teacher")
    BorrowerType.STUDENT -> SimlabStrings.pick(lang, "Siswa", "Student")
}

fun BookingStatus.labelFor(lang: AppLanguage): String = when (this) {
    BookingStatus.PENDING -> SimlabStrings.pick(lang, "Menunggu", "Pending")
    BookingStatus.APPROVED -> SimlabStrings.pick(lang, "Disetujui / Aktif", "Approved / Active")
    BookingStatus.REJECTED -> SimlabStrings.pick(lang, "Ditolak", "Rejected")
    BookingStatus.COMPLETED -> SimlabStrings.pick(lang, "Selesai", "Completed")
    BookingStatus.CANCELLED -> SimlabStrings.pick(lang, "Dibatalkan", "Cancelled")
}

fun LoanStatus.labelFor(lang: AppLanguage): String = when (this) {
    LoanStatus.BORROWED -> SimlabStrings.pick(lang, "Dipinjam", "Borrowed")
    LoanStatus.RETURNED -> SimlabStrings.pick(lang, "Dikembalikan", "Returned")
    LoanStatus.OVERDUE -> SimlabStrings.pick(lang, "Terlambat", "Overdue")
    LoanStatus.PARTIALLY_RETURNED -> SimlabStrings.pick(lang, "Sebagian Kembali", "Partially Returned")
}

fun DamageSeverity.labelFor(lang: AppLanguage): String = when (this) {
    DamageSeverity.LOW -> SimlabStrings.pick(lang, "Ringan", "Low")
    DamageSeverity.MEDIUM -> SimlabStrings.pick(lang, "Sedang", "Medium")
    DamageSeverity.HIGH -> SimlabStrings.pick(lang, "Berat", "High")
    DamageSeverity.CRITICAL -> SimlabStrings.pick(lang, "Kritis / Bahaya", "Critical")
}

fun DamageReportStatus.labelFor(lang: AppLanguage): String = when (this) {
    DamageReportStatus.PENDING -> SimlabStrings.pick(lang, "Menunggu", "Pending")
    DamageReportStatus.VERIFIED -> SimlabStrings.pick(lang, "Diverifikasi", "Verified")
    DamageReportStatus.IN_REPAIR -> SimlabStrings.pick(lang, "Dalam Perbaikan", "In Repair")
    DamageReportStatus.RESOLVED -> SimlabStrings.pick(lang, "Selesai", "Resolved")
    DamageReportStatus.REJECTED -> SimlabStrings.pick(lang, "Ditolak", "Rejected")
}

fun MaintenanceScope.labelFor(lang: AppLanguage): String = when (this) {
    MaintenanceScope.ALL_UNITS -> SimlabStrings.pick(lang, "Semua Unit Aset", "All Asset Units")
    MaintenanceScope.SPECIFIC_UNITS -> SimlabStrings.pick(lang, "Unit / PC Tertentu", "Specific Unit / PC")
    MaintenanceScope.LAB_WIDE -> SimlabStrings.pick(lang, "Seluruh Ruang Lab", "Entire Lab Room")
}

fun MaintenanceScope.shortLabelFor(lang: AppLanguage): String = when (this) {
    MaintenanceScope.ALL_UNITS -> SimlabStrings.pick(lang, "Semua Unit", "All Units")
    MaintenanceScope.SPECIFIC_UNITS -> SimlabStrings.pick(lang, "Per Unit/PC", "Per Unit/PC")
    MaintenanceScope.LAB_WIDE -> SimlabStrings.pick(lang, "Seluruh Lab", "Whole Lab")
}

fun MaintenanceStatus.labelFor(lang: AppLanguage): String = when (this) {
    MaintenanceStatus.SCHEDULED -> SimlabStrings.pick(lang, "Terjadwal", "Scheduled")
    MaintenanceStatus.OVERDUE -> SimlabStrings.pick(lang, "Lewat Jadwal", "Overdue")
    MaintenanceStatus.COMPLETED -> SimlabStrings.pick(lang, "Selesai", "Completed")
    MaintenanceStatus.CANCELLED -> SimlabStrings.pick(lang, "Dibatalkan", "Cancelled")
}

fun MaintenanceType.labelFor(lang: AppLanguage): String = when (this) {
    MaintenanceType.PREVENTIVE -> SimlabStrings.pick(lang, "Perawatan Rutin", "Preventive Maintenance")
    MaintenanceType.CALIBRATION -> SimlabStrings.pick(lang, "Kalibrasi Alat", "Calibration")
    MaintenanceType.CLEANING -> SimlabStrings.pick(lang, "Pembersihan & Debu", "Cleaning & Dusting")
    MaintenanceType.REPAIR_CHECK -> SimlabStrings.pick(lang, "Cek Ulang Kerusakan", "Repair Inspection")
}

fun MaintenanceInterval.labelFor(lang: AppLanguage): String = when (this) {
    MaintenanceInterval.ONE_TIME -> SimlabStrings.pick(lang, "Sekali Saja", "One-Time")
    MaintenanceInterval.MONTHLY -> SimlabStrings.pick(lang, "Setiap 30 Hari", "Every 30 Days")
    MaintenanceInterval.QUARTERLY -> SimlabStrings.pick(lang, "Setiap 90 Hari", "Every 90 Days")
    MaintenanceInterval.SEMESTER -> SimlabStrings.pick(lang, "Setiap 180 Hari", "Every 180 Days")
}

fun MaintenanceTask.scopeSummaryFor(lang: AppLanguage): String = when (scope) {
    MaintenanceScope.LAB_WIDE -> SimlabStrings.pick(lang, "Seluruh ${labName.ifBlank { labId }}", "Entire ${labName.ifBlank { labId }}")
    MaintenanceScope.SPECIFIC_UNITS -> {
        val unitsLabel = if (targetUnitLabels.size <= 3) {
            targetUnitLabels.joinToString(", ")
        } else {
            "${targetUnitLabels.take(3).joinToString(", ")} +${targetUnitLabels.size - 3}"
        }
        "${assetName.ifBlank { SimlabStrings.pick(lang, "Unit", "Unit") }} ($unitsLabel)"
    }
    MaintenanceScope.ALL_UNITS -> {
        val defaultName = SimlabStrings.asset(lang)
        val suffix = SimlabStrings.pick(lang, "Semua Unit", "All Units")
        "${assetName.ifBlank { defaultName }} ($suffix)"
    }
}

fun OpnameSessionStatus.labelFor(lang: AppLanguage): String = when (this) {
    OpnameSessionStatus.DRAFT -> SimlabStrings.pick(lang, "Sedang Berjalan", "In Progress")
    OpnameSessionStatus.FINALIZED -> SimlabStrings.pick(lang, "Selesai & Tersinkron", "Finalized & Synced")
}

fun OpnameItemCheckStatus.labelFor(lang: AppLanguage): String = when (this) {
    OpnameItemCheckStatus.PENDING -> SimlabStrings.pick(lang, "Belum Dicek", "Pending")
    OpnameItemCheckStatus.MATCH -> SimlabStrings.pick(lang, "Sesuai", "Matched")
    OpnameItemCheckStatus.ADJUSTED -> SimlabStrings.pick(lang, "Penyesuaian", "Adjusted")
}

fun DocumentCategory.labelFor(lang: AppLanguage): String = when (this) {
    DocumentCategory.SOP -> SimlabStrings.pick(lang, "Standar Operasional Prosedur", "Standard Operating Procedure")
    DocumentCategory.BERITA_ACARA -> SimlabStrings.pick(lang, "Berita Acara", "Official Minutes")
    DocumentCategory.PANDUAN -> SimlabStrings.pick(lang, "Buku Panduan / Modul", "Guidebook / Module")
    DocumentCategory.TATA_TERTIB -> SimlabStrings.pick(lang, "Tata Tertib & Keselamatan", "Rules & Lab Safety")
}

fun DocumentFolder.categoryDisplayLabelFor(lang: AppLanguage): String {
    val norm = DocumentFolder.normalizeCategory(category)
    return if (norm == DocumentFolder.CATEGORY_ALL) {
        SimlabStrings.pick(lang, "Semua Kategori", "All Categories")
    } else {
        DocumentCategory.fromCode(norm).labelFor(lang)
    }
}

fun PersonnelType.labelFor(lang: AppLanguage): String = when (this) {
    PersonnelType.GURU -> SimlabStrings.pick(lang, "Guru", "Teacher")
    PersonnelType.STAFF -> SimlabStrings.pick(lang, "Staf", "Staff")
}

fun SchoolSubject.classScopeLabelFor(lang: AppLanguage): String = when {
    isGeneralSubject -> SimlabStrings.pick(lang, "Umum (${romanScopeBadge()})", "General (${romanScopeBadge()})")
    targetClassNames.isNotEmpty() -> {
        if (targetClassNames.size <= 3) {
            targetClassNames.joinToString(", ")
        } else {
            SimlabStrings.pick(
                lang,
                "${targetClassNames.take(2).joinToString(", ")} +${targetClassNames.size - 2} kelas",
                "${targetClassNames.take(2).joinToString(", ")} +${targetClassNames.size - 2} classes"
            )
        }
    }
    else -> SimlabStrings.pick(lang, "Semua Kelas", "All Classes")
}

fun UserRole.labelFor(lang: AppLanguage): String = when (this) {
    UserRole.CREATOR_WEB -> SimlabStrings.pick(lang, "Creator Web (Super Admin)", "Creator Web (Super Admin)")
    UserRole.KAPROG -> SimlabStrings.pick(lang, "Kaprog (Kepala Program Jurusan)", "Head of Program")
    UserRole.KEPALA_LAB_TIK -> SimlabStrings.pick(lang, "Kepala Lab", "Lab Head")
    UserRole.STAF_LAB -> SimlabStrings.pick(lang, "Staf Laboratorium", "Lab Staff")
}

fun UserRole.shortLabelFor(lang: AppLanguage): String = when (this) {
    UserRole.CREATOR_WEB -> "Creator Web"
    UserRole.KAPROG -> SimlabStrings.pick(lang, "Kaprog", "Program Head")
    UserRole.KEPALA_LAB_TIK -> SimlabStrings.pick(lang, "Kepala Lab", "Lab Head")
    UserRole.STAF_LAB -> SimlabStrings.pick(lang, "Staf Lab", "Lab Staff")
}

fun UserProfile.effectiveRoleShortLabelFor(lang: AppLanguage): String {
    return if (isPendingApproval) SimlabStrings.pick(lang, "Menunggu ACC", "Pending Approval") else userRole.shortLabelFor(lang)
}

fun UserProfile.effectiveMajorLabelFor(lang: AppLanguage): String {
    if (isPermanentCreatorWeb) return SimlabStrings.pick(lang, "Lintas Jurusan (Global)", "Cross-Major (Global)")
    val code = assignedMajorCode.trim().uppercase()
    return if (code.isNotBlank()) code else SimlabStrings.pick(lang, "Belum Diatur", "Unassigned")
}

fun ConsumableTxType.labelFor(lang: AppLanguage): String = when (this) {
    ConsumableTxType.IN -> SimlabStrings.pick(lang, "Stok Masuk (+)", "Restock (+)")
    ConsumableTxType.OUT -> SimlabStrings.pick(lang, "Pemakaian (-)", "Usage (-)")
}

fun ShiftPeriod.labelFor(lang: AppLanguage): String = when (this) {
    ShiftPeriod.MORNING -> SimlabStrings.pick(lang, "Shift Pagi", "Morning Shift")
    ShiftPeriod.AFTERNOON -> SimlabStrings.pick(lang, "Shift Siang", "Afternoon Shift")
    ShiftPeriod.EVENING -> SimlabStrings.pick(lang, "Shift Sore", "Evening Shift")
}

fun AnnouncementPriority.labelFor(lang: AppLanguage): String = when (this) {
    AnnouncementPriority.INFO -> SimlabStrings.pick(lang, "Info", "Info")
    AnnouncementPriority.WARNING -> SimlabStrings.pick(lang, "Peringatan", "Warning")
    AnnouncementPriority.URGENT -> SimlabStrings.pick(lang, "Mendesak", "Urgent")
}

fun AnnouncementScope.labelFor(lang: AppLanguage): String = when (this) {
    AnnouncementScope.ALL -> SimlabStrings.pick(lang, "Semua Pengguna", "All Users")
    AnnouncementScope.MAJOR -> SimlabStrings.pick(lang, "Jurusan Tertentu", "Specific Major")
    AnnouncementScope.LAB -> SimlabStrings.pick(lang, "Ruang Lab Tertentu", "Specific Lab Room")
}

fun RecordSortOrder.labelFor(lang: AppLanguage): String = when (this) {
    RecordSortOrder.NEWEST -> SimlabStrings.pick(lang, "Terbaru", "Newest")
    RecordSortOrder.OLDEST -> SimlabStrings.pick(lang, "Terlama", "Oldest")
}

fun AssetSortOption.labelFor(lang: AppLanguage): String = when (this) {
    AssetSortOption.NEWEST -> SimlabStrings.pick(lang, "Terbaru", "Newest")
    AssetSortOption.OLDEST -> SimlabStrings.pick(lang, "Terlama", "Oldest")
    AssetSortOption.NAME_ASC -> SimlabStrings.pick(lang, "Nama A–Z", "Name A–Z")
    AssetSortOption.CODE_ASC -> SimlabStrings.pick(lang, "Kode Aset", "Asset Code")
    AssetSortOption.AVAILABLE_DESC -> SimlabStrings.pick(lang, "Tersedia Terbanyak", "Most Available")
    AssetSortOption.AVAILABLE_ASC -> SimlabStrings.pick(lang, "Tersedia Tersedikit", "Least Available")
    AssetSortOption.HEAVY_DAMAGE_DESC -> SimlabStrings.pick(lang, "Rusak Berat Terbanyak", "Most Heavy Damage")
    AssetSortOption.MINOR_DAMAGE_DESC -> SimlabStrings.pick(lang, "Rusak Ringan Terbanyak", "Most Minor Damage")
    AssetSortOption.NONACTIVE_DESC -> SimlabStrings.pick(lang, "Nonaktif / Hilang Terbanyak", "Most Non-Active / Lost")
}

fun OperationalSortOption.labelFor(lang: AppLanguage): String = when (this) {
    OperationalSortOption.NEWEST -> SimlabStrings.pick(lang, "Terbaru", "Newest")
    OperationalSortOption.OLDEST -> SimlabStrings.pick(lang, "Terlama", "Oldest")
    OperationalSortOption.URGENT_FIRST -> SimlabStrings.pick(lang, "Prioritas / Mendesak", "Priority / Urgent")
    OperationalSortOption.NAME_ASC -> SimlabStrings.pick(lang, "Nama / Subjek A–Z", "Name / Subject A–Z")
    OperationalSortOption.LAB_ASC -> SimlabStrings.pick(lang, "Ruang Lab A–Z", "Lab Room A–Z")
}

fun BookingSortOption.labelFor(lang: AppLanguage): String = when (this) {
    BookingSortOption.NEWEST -> SimlabStrings.pick(lang, "Terbaru", "Newest")
    BookingSortOption.OLDEST -> SimlabStrings.pick(lang, "Terlama", "Oldest")
    BookingSortOption.URGENT_FIRST -> SimlabStrings.pick(lang, "Prioritas / Mendesak", "Priority / Urgent")
    BookingSortOption.NAME_ASC -> SimlabStrings.pick(lang, "Nama / Subjek A–Z", "Name / Subject A–Z")
    BookingSortOption.LAB_ASC -> SimlabStrings.pick(lang, "Ruang Lab A–Z", "Lab Room A–Z")
    BookingSortOption.LAB_DESC -> SimlabStrings.pick(lang, "Ruang Lab Z–A", "Lab Room Z–A")
}

fun DocumentSortOption.labelFor(lang: AppLanguage): String = when (this) {
    DocumentSortOption.NEWEST -> SimlabStrings.pick(lang, "Terbaru", "Newest")
    DocumentSortOption.OLDEST -> SimlabStrings.pick(lang, "Terlama", "Oldest")
    DocumentSortOption.NAME_ASC -> SimlabStrings.pick(lang, "Nama A–Z", "Name A–Z")
    DocumentSortOption.SIZE_DESC -> SimlabStrings.pick(lang, "Ukuran Terbesar", "Largest Size")
}

fun DocumentFileTypeFilter.labelFor(lang: AppLanguage): String = when (this) {
    DocumentFileTypeFilter.ALL -> SimlabStrings.pick(lang, "Semua Tipe", "All Types")
    DocumentFileTypeFilter.PDF -> "PDF"
    DocumentFileTypeFilter.IMAGE -> SimlabStrings.pick(lang, "Gambar", "Images")
    DocumentFileTypeFilter.OFFICE -> SimlabStrings.pick(lang, "Dokumen Kantor", "Office Docs")
    DocumentFileTypeFilter.OTHER -> SimlabStrings.pick(lang, "Lainnya", "Other")
}

fun com.example.domain.analytics.AnalyticsPeriod.labelFor(lang: AppLanguage): String = when (this) {
    com.example.domain.analytics.AnalyticsPeriod.WEEK_7D -> SimlabStrings.pick(lang, "7 Hari", "7 Days")
    com.example.domain.analytics.AnalyticsPeriod.MONTH_30D -> SimlabStrings.pick(lang, "30 Hari", "30 Days")
    com.example.domain.analytics.AnalyticsPeriod.ALL_TIME -> SimlabStrings.pick(lang, "Semua Waktu", "All Time")
}

fun localizeConditionString(raw: String, lang: AppLanguage): String {
    val trimmed = raw.trim()
    if (trimmed.uppercase().startsWith("MIXED (")) {
        val inner = trimmed.removePrefix("MIXED (").removePrefix("mixed (").removeSuffix(")")
        return if (lang == AppLanguage.ENGLISH) {
            val formatted = inner
                .replace("G:", "Good:")
                .replace("M:", "Minor:")
                .replace("H:", "Heavy:")
                .replace("L:", "Lost:")
            "Mixed ($formatted)"
        } else {
            val formatted = inner
                .replace("G:", "Baik:")
                .replace("M:", "R.Ringan:")
                .replace("H:", "R.Berat:")
                .replace("L:", "Hilang:")
            "Campuran ($formatted)"
        }
    }
    if (lang == AppLanguage.INDONESIAN) return raw
    return when (trimmed.uppercase()) {
        "GOOD", "BAIK" -> "Good"
        "MINOR_DAMAGE", "RUSAK RINGAN" -> "Minor Damage"
        "HEAVY_DAMAGE", "RUSAK BERAT" -> "Heavy Damage"
        "LOST", "HILANG" -> "Lost"
        else -> raw
    }
}

fun localizeWeekdayShortLabel(raw: String, lang: AppLanguage): String {
    if (lang == AppLanguage.INDONESIAN) return raw
    return when (raw.trim()) {
        "Sen", "Senin" -> "Mon"
        "Sel", "Selasa" -> "Tue"
        "Rab", "Rabu" -> "Wed"
        "Kam", "Kamis" -> "Thu"
        "Jum", "Jumat" -> "Fri"
        "Sab", "Sabtu" -> "Sat"
        "Min", "Minggu" -> "Sun"
        else -> raw
    }
}

fun localizeDayName(raw: String, lang: AppLanguage): String {
    if (lang == AppLanguage.INDONESIAN) return raw
    return when (raw.trim().lowercase()) {
        "senin", "monday" -> "Monday"
        "selasa", "tuesday" -> "Tuesday"
        "rabu", "wednesday" -> "Wednesday"
        "kamis", "thursday" -> "Thursday"
        "jumat", "friday" -> "Friday"
        "sabtu", "saturday" -> "Saturday"
        "minggu", "sunday" -> "Sunday"
        else -> raw
    }
}

fun formatDateForLanguage(isoDate: String, lang: AppLanguage): String {
    return try {
        val parsed = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { isLenient = false }.parse(isoDate.trim())
            ?: return isoDate
        val locale = if (lang == AppLanguage.ENGLISH) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("id-ID")
        java.text.SimpleDateFormat("dd MMM yyyy", locale).format(parsed)
    } catch (_: Exception) {
        isoDate
    }
}

fun formatShortDateForLanguage(isoDate: String, lang: AppLanguage): String {
    return try {
        val parsed = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { isLenient = false }.parse(isoDate.trim())
            ?: return isoDate
        val locale = if (lang == AppLanguage.ENGLISH) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("id-ID")
        java.text.SimpleDateFormat("dd MMM", locale).format(parsed)
    } catch (_: Exception) {
        isoDate
    }
}

fun monthTitleForLanguage(year: Int, monthZeroBased: Int, lang: AppLanguage): String {
    val cal = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.YEAR, year)
        set(java.util.Calendar.MONTH, monthZeroBased)
        set(java.util.Calendar.DAY_OF_MONTH, 1)
    }
    val locale = if (lang == AppLanguage.ENGLISH) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("id-ID")
    val raw = java.text.SimpleDateFormat("MMMM yyyy", locale).format(cal.time)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

fun localizeScheduleAdjustment(raw: String, lang: AppLanguage): String {
    val msg = raw.trim()
    if (msg.isBlank() || lang == AppLanguage.INDONESIAN) return msg
    return msg
        .replace("Hari ", "Day ")
        .replace(" di luar hari operasional sekolah.", " is outside school operating days.")
        .replace("Di luar jam operasional sekolah", "Outside school operating hours")
        .replace("Digantikan sehari penuh oleh kegiatan", "Replaced all day by activity")
        .replace("Waktu KBM habis digunakan oleh:", "Class hours fully used by:")
        .replace("Waktu KBM disesuaikan otomatis (asal", "Class hours automatically adjusted (from")
        .replace(", dikurangi ", ", minus ")
        .replace("Waktu disesuaikan mengikuti jam operasional sekolah", "Time adjusted to school operating hours")
}

fun LabNotification.actionLabelFor(lang: AppLanguage): String = when (action.uppercase()) {
    LabNotification.ACTION_CREATE -> SimlabStrings.pick(lang, "Tambah", "Added")
    LabNotification.ACTION_DELETE -> SimlabStrings.pick(lang, "Hapus", "Deleted")
    else -> SimlabStrings.pick(lang, "Ubah", "Updated")
}

fun audienceBadgeLabelFromCode(code: String, lang: AppLanguage): String? =
    when (code.trim().uppercase()) {
        LabNotification.AUDIENCE_APPROVAL -> SimlabStrings.pick(lang, "Approval", "Approval")
        LabNotification.AUDIENCE_APPROVAL_OPTIONAL -> SimlabStrings.pick(lang, "Approval (Opsional)", "Approval (Optional)")
        LabNotification.AUDIENCE_FILTER -> SimlabStrings.pick(lang, "Filter", "Filter")
        LabNotification.AUDIENCE_INFO -> SimlabStrings.pick(lang, "Info", "Info")
        else -> null
    }

fun LabNotification.audienceBadgeLabelFor(lang: AppLanguage): String? =
    audienceBadgeLabelFromCode(audienceRole, lang)

fun LabNotification.entityLabelFor(lang: AppLanguage): String = when (entityType.uppercase()) {
    "ASSET" -> SimlabStrings.assets(lang)
    "LAB_BOOKING" -> SimlabStrings.labBookings(lang)
    "EQUIPMENT_LOAN" -> SimlabStrings.equipmentLoans(lang)
    "DAMAGE_REPORT" -> SimlabStrings.pick(lang, "Laporan Kerusakan", "Damage Report")
    "DOCUMENT" -> SimlabStrings.pick(lang, "Dokumen", "Document")
    "DOCUMENT_FOLDER" -> SimlabStrings.pick(lang, "Folder", "Folder")
    "DOCUMENT_POLICY" -> SimlabStrings.pick(lang, "Kebijakan Dokumen", "Document Policy")
    "LAB" -> SimlabStrings.labRoom(lang)
    "USER" -> SimlabStrings.pick(lang, "Akun Pengguna", "User Account")
    "MAINTENANCE_TASK" -> SimlabStrings.maintenance(lang)
    "STOCK_OPNAME" -> SimlabStrings.pick(lang, "Stok Opname", "Stock Opname")
    "WORKSTATION" -> SimlabStrings.workstations(lang)
    "CONSUMABLE" -> SimlabStrings.consumables(lang)
    "LAB_SHIFT_LOG" -> SimlabStrings.shiftLogbook(lang)
    "GLOBAL_ANNOUNCEMENT" -> SimlabStrings.globalAnnouncements(lang)
    "PROCUREMENT_REQUEST" -> SimlabStrings.procurement(lang)
    "REPORT" -> SimlabStrings.pick(lang, "Cetak Laporan", "Official Report")
    else -> SimlabStrings.pick(lang, "Data Lab", "Lab Data")
}

fun LabNotification.actorRoleLabelFor(lang: AppLanguage): String =
    UserRole.fromCode(actorRole).shortLabelFor(lang)

fun semesterLabelFor(semester: String, lang: AppLanguage): String = when (semester.trim().lowercase()) {
    "ganjil", "odd" -> SimlabStrings.pick(lang, "Semester Ganjil", "Odd Semester")
    "genap", "even" -> SimlabStrings.pick(lang, "Semester Genap", "Even Semester")
    else -> SimlabStrings.pick(lang, "Semester $semester", "$semester Semester")
}

fun timezoneLabelFor(tzId: String, defaultLabel: String, lang: AppLanguage): String {
    if (lang == AppLanguage.INDONESIAN) return defaultLabel
    return when (tzId) {
        "Asia/Makassar" -> "WITA — Central Indonesia Time (UTC+8)"
        "Asia/Jayapura" -> "WIT — Eastern Indonesia Time (UTC+9)"
        "Asia/Jakarta" -> "WIB — Western Indonesia Time (UTC+7)"
        else -> defaultLabel
    }
}

fun ProcurementItemType.labelFor(lang: AppLanguage): String = when (this) {
    ProcurementItemType.EQUIPMENT -> SimlabStrings.pick(lang, "Alat", "Equipment")
    ProcurementItemType.SUPPLY -> SimlabStrings.pick(lang, "Bahan", "Supply")
}

fun ProcurementPriority.labelFor(lang: AppLanguage): String = when (this) {
    ProcurementPriority.LOW -> SimlabStrings.pick(lang, "Rendah", "Low")
    ProcurementPriority.NORMAL -> SimlabStrings.pick(lang, "Normal", "Normal")
    ProcurementPriority.HIGH -> SimlabStrings.pick(lang, "Tinggi", "High")
    ProcurementPriority.URGENT -> SimlabStrings.pick(lang, "Mendesak", "Urgent")
}

fun ProcurementStatus.labelFor(lang: AppLanguage): String = when (this) {
    ProcurementStatus.DRAFT -> SimlabStrings.pick(lang, "Draft", "Draft")
    ProcurementStatus.SUBMITTED -> SimlabStrings.pick(lang, "Menunggu ACC", "Submitted")
    ProcurementStatus.REVISION_REQUESTED -> SimlabStrings.pick(lang, "Perlu Revisi", "Revision Needed")
    ProcurementStatus.REJECTED -> SimlabStrings.pick(lang, "Ditolak", "Rejected")
    ProcurementStatus.CANCELLED -> SimlabStrings.pick(lang, "Dibatalkan", "Cancelled")
    ProcurementStatus.APPROVED -> SimlabStrings.pick(lang, "Disetujui", "Approved")
    ProcurementStatus.SCREENED -> SimlabStrings.pick(lang, "Disaring Creator", "Screened")
}

fun ProcurementStageState.labelFor(lang: AppLanguage): String = when (this) {
    ProcurementStageState.PENDING -> SimlabStrings.pick(lang, "Menunggu", "Pending")
    ProcurementStageState.APPROVED -> SimlabStrings.pick(lang, "Disetujui", "Approved")
    ProcurementStageState.REJECTED -> SimlabStrings.pick(lang, "Ditolak", "Rejected")
    ProcurementStageState.REVISION -> SimlabStrings.pick(lang, "Revisi", "Revision")
    ProcurementStageState.SKIPPED -> SimlabStrings.pick(lang, "Dilewati Kebijakan", "Skipped by Policy")
    ProcurementStageState.AUTO_PASSED_24H -> SimlabStrings.pick(lang, "Lolos Otomatis 24 Jam", "Auto-Passed (24h)")
}

fun ProcurementDecision.labelFor(lang: AppLanguage): String = when (this) {
    ProcurementDecision.ACCEPTED -> SimlabStrings.pick(lang, "Diterima", "Accepted")
    ProcurementDecision.REJECTED -> SimlabStrings.pick(lang, "Ditolak", "Rejected")
}

fun ProcurementApprovalMode.labelFor(lang: AppLanguage): String = when (this) {
    ProcurementApprovalMode.REQUIRED_BOTH -> SimlabStrings.pick(
        lang,
        "Wajib Kepala Lab & Kaprog",
        "Require Lab Head & Program Head"
    )
    ProcurementApprovalMode.EITHER_ONE -> SimlabStrings.pick(
        lang,
        "Salah Satu (Kepala Lab / Kaprog)",
        "Either Lab Head or Program Head"
    )
    ProcurementApprovalMode.NONE -> SimlabStrings.pick(
        lang,
        "Tanpa Persetujuan (Langsung Final)",
        "No Approval (Direct Final)"
    )
}

fun ProcurementApprovalMode.shortLabelFor(lang: AppLanguage): String = when (this) {
    ProcurementApprovalMode.REQUIRED_BOTH -> SimlabStrings.pick(lang, "Wajib Keduanya", "Require Both")
    ProcurementApprovalMode.EITHER_ONE -> SimlabStrings.pick(lang, "Salah Satu", "Either One")
    ProcurementApprovalMode.NONE -> SimlabStrings.pick(lang, "Tanpa Persetujuan", "No Approval")
}




