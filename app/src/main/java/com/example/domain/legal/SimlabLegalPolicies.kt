package com.example.domain.legal

import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.shared.AppLanguage

enum class LegalDocumentTab(val titleId: String, val titleEn: String) {
    TERMS("Syarat & Ketentuan", "Terms & Conditions"),
    PRIVACY("Kebijakan Privasi", "Privacy Policy"),
    COPYRIGHT("Hak Cipta", "Copyright"),
    SECURITY("Keamanan & Audit", "Security & Audit");

    fun label(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) titleEn else titleId
}

data class LegalSection(
    val number: String,
    val titleId: String,
    val titleEn: String,
    val bodyId: String,
    val bodyEn: String
) {
    fun title(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) titleEn else titleId

    fun body(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) bodyEn else bodyId
}

/**
 * Dynamic institution metadata injected into legal documents.
 * When fields are blank, legal text automatically uses neutral/general wording
 * applicable to any school, campus, or organization.
 */
data class LegalInstitutionInfo(
    val appTitle: String = SystemGeneralInfo.DEFAULT_APP_TITLE,
    val institutionName: String = "",
    val institutionCode: String = "",
    val address: String = "",
    val city: String = "",
    val contactEmail: String = "",
    val contactPhone: String = ""
) {
    val resolvedAppTitle: String
        get() = appTitle.trim().ifBlank { SystemGeneralInfo.DEFAULT_APP_TITLE }

    val hasInstitutionName: Boolean
        get() = institutionName.trim().isNotBlank()

    val resolvedInstitutionId: String
        get() = institutionName.trim().ifBlank { "institusi/organisasi pengelola" }

    val resolvedInstitutionEn: String
        get() = institutionName.trim().ifBlank { "the operating institution" }

    val formattedInstitutionWithCode: String
        get() {
            val cleanName = institutionName.trim()
            val cleanCode = institutionCode.trim()
            return when {
                cleanName.isBlank() -> ""
                cleanCode.isNotBlank() -> "$cleanName (NPSN/ID: $cleanCode)"
                else -> cleanName
            }
        }

    val formattedFullAddress: String
        get() = listOf(address.trim(), city.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")

    val formattedContactId: String
        get() = listOfNotNull(
            contactEmail.trim().takeIf { it.isNotBlank() }?.let { "Email: $it" },
            contactPhone.trim().takeIf { it.isNotBlank() }?.let { "Telp: $it" }
        ).joinToString(" • ")

    val formattedContactEn: String
        get() = listOfNotNull(
            contactEmail.trim().takeIf { it.isNotBlank() }?.let { "Email: $it" },
            contactPhone.trim().takeIf { it.isNotBlank() }?.let { "Phone: $it" }
        ).joinToString(" • ")

    companion object {
        fun fromGeneralInfo(info: SystemGeneralInfo?): LegalInstitutionInfo {
            if (info == null) return LegalInstitutionInfo()
            return LegalInstitutionInfo(
                appTitle = info.appTitle,
                institutionName = info.schoolName,
                institutionCode = info.npsn,
                address = info.schoolAddress,
                city = info.city,
                contactEmail = info.schoolEmail,
                contactPhone = info.schoolPhone
            )
        }
    }
}

object SimlabLegalPolicies {

    /**
     * Increment [CURRENT_LEGAL_VERSION] whenever material changes are made to
     * Terms & Conditions or Privacy Policy so all users must re-consent.
     */
    const val CURRENT_LEGAL_VERSION: Int = 1
    const val TERMS_VERSION: String = "1.0"
    const val PRIVACY_VERSION: String = "1.0"
    const val EFFECTIVE_DATE_ID: String = "25 Desember 2026"
    const val EFFECTIVE_DATE_EN: String = "December 25, 2026"

    const val DEVELOPER_NAME: String = "Muhamad Fahmi"
    const val DEVELOPER_ROLE: String = "Fullstack Developer"
    const val DEVELOPER_GITHUB_URL: String = "https://github.com/mhmdfmi"
    const val COPYRIGHT_YEAR: String = "2026"
    const val COPYRIGHT_LINE_ID: String =
        "© $COPYRIGHT_YEAR $DEVELOPER_NAME — $DEVELOPER_ROLE. Hak cipta dilindungi undang-undang."
    const val COPYRIGHT_LINE_EN: String =
        "© $COPYRIGHT_YEAR $DEVELOPER_NAME — $DEVELOPER_ROLE. All rights reserved."

    fun effectiveDate(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) EFFECTIVE_DATE_EN else EFFECTIVE_DATE_ID

    fun copyrightLine(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) COPYRIGHT_LINE_EN else COPYRIGHT_LINE_ID

    private fun scopeClauseId(info: LegalInstitutionInfo): String {
        val app = info.resolvedAppTitle
        if (!info.hasInstitutionName) {
            return "Sistem Informasi Manajemen Laboratorium ($app) adalah aplikasi operasional internal yang dapat digunakan oleh sekolah, lembaga pendidikan, atau organisasi pengelola laboratorium. Dengan masuk, mengakses, atau menggunakan aplikasi ini, setiap pengguna menyatakan telah membaca, memahami, dan menyetujui seluruh Syarat & Ketentuan ini."
        }
        val instLabel = info.formattedInstitutionWithCode
        val addrPart = info.formattedFullAddress.takeIf { it.isNotBlank() }?.let { ", beralamat di $it" }.orEmpty()
        return "Sistem Informasi Manajemen Laboratorium ($app) adalah aplikasi operasional internal untuk lingkungan $instLabel$addrPart. Dengan masuk, mengakses, atau menggunakan aplikasi ini, setiap pengguna menyatakan telah membaca, memahami, dan menyetujui seluruh Syarat & Ketentuan ini."
    }

    private fun scopeClauseEn(info: LegalInstitutionInfo): String {
        val app = info.resolvedAppTitle
        if (!info.hasInstitutionName) {
            return "Laboratory Management Information System ($app) is an internal operational application for schools, educational institutions, or organizations managing laboratory facilities. By signing in, accessing, or using this app, each user confirms they have read, understood, and agreed to these Terms & Conditions."
        }
        val instLabel = info.formattedInstitutionWithCode
        val addrPart = info.formattedFullAddress.takeIf { it.isNotBlank() }?.let { ", located at $it" }.orEmpty()
        return "Laboratory Management Information System ($app) is an internal operational application for $instLabel$addrPart. By signing in, accessing, or using this app, each user confirms they have read, understood, and agreed to these Terms & Conditions."
    }

    private fun termsSections(info: LegalInstitutionInfo): List<LegalSection> {
        val app = info.resolvedAppTitle
        val instId = info.resolvedInstitutionId
        val instEn = info.resolvedInstitutionEn
        val governingPlaceId = if (info.hasInstitutionName) "di lingkungan $instId" else "di lingkungan $instId terkait"
        val governingPlaceEn = if (info.hasInstitutionName) "within $instEn" else "within the relevant organization"

        return listOf(
            LegalSection(
                number = "1",
                titleId = "Ruang Lingkup & Penerimaan Ketentuan",
                titleEn = "Scope & Acceptance of Terms",
                bodyId = scopeClauseId(info),
                bodyEn = scopeClauseEn(info)
            ),
            LegalSection(
                number = "2",
                titleId = "Kelayakan Akun & Hak Akses Berbasis Peran",
                titleEn = "Account Eligibility & Role-Based Access",
                bodyId = "Akses aplikasi terbatas hanya untuk pengguna yang terdaftar dan disetujui oleh administrator $instId melalui Google Sign-In terverifikasi. Hak akses dibagi sesuai peran (Creator Web, Kaprog, Kepala Lab, dan Staf Lab) serta ruang lingkup unit/laboratorium yang ditugaskan. Akun bersifat pribadi dan dilarang dipindahtangankan atau dipinjamkan kepada pihak lain.",
                bodyEn = "Access is strictly limited to authorized personnel verified via Google Sign-In and approved by administrators of $instEn. Permissions follow role-based scoping (Creator Web, Head of Program, Head of Lab, and Lab Staff) and assigned units/labs. Accounts are personal and may not be shared or transferred."
            ),
            LegalSection(
                number = "3",
                titleId = "Kewajiban Operasional Laboratorium",
                titleEn = "Laboratory Operational Obligations",
                bodyId = "Pengguna wajib mencatat data inventaris aset, bahan habis pakai, peminjaman alat, peminjaman ruang lab, jadwal penggunaan, laporan kerusakan, stok opname, serta pengajuan pengadaan secara jujur, akurat, dan tepat waktu sesuai tata tertib laboratorium $instId. Setiap perubahan data tercatat permanen dalam jejak audit.",
                bodyEn = "Users must record asset inventory, consumables, equipment loans, lab bookings, schedules, damage reports, stock opname, and procurement requests honestly, accurately, and promptly in accordance with laboratory regulations at $instEn. All modifications are logged permanently in the audit trail."
            ),
            LegalSection(
                number = "4",
                titleId = "Larangan Penggunaan & Pelanggaran Keamanan",
                titleEn = "Prohibited Conduct & Security Violations",
                bodyId = "Pengguna dilarang: (a) memalsukan laporan, kode verifikasi dokumen, atau label QR; (b) mencoba mengakses data di luar ruang lingkup unit/lab yang diizinkan; (c) menyebarkan data institusi atau data pribadi pihak lain tanpa izin tertulis; (d) melakukan rekayasa balik (reverse engineering), modifikasi ilegal, atau perusakan sistem sesuai ketentuan UU Informasi dan Transaksi Elektronik (UU No. 11/2008 jo. UU No. 1/2024).",
                bodyEn = "Users are prohibited from: (a) forging reports, document verification codes, or QR labels; (b) attempting to access data outside assigned units/labs; (c) sharing institutional or personal data externally without written permission; (d) reverse engineering, tampering with, or disrupting the system under Indonesian Electronic Information and Transactions Law (Law No. 11/2008 as amended by Law No. 1/2024)."
            ),
            LegalSection(
                number = "5",
                titleId = "Penangguhan, Pencabutan Akses & Pembaruan Ketentuan",
                titleEn = "Suspension, Revocation & Updates",
                bodyId = "Administrator berhak menangguhkan sementara atau mencabut akses secara permanen (ban) apabila terjadi pelanggaran tata tertib, mutasi/berakhirnya masa tugas, atau indikasi gangguan keamanan. Apabila versi Syarat & Ketentuan ini diperbarui, seluruh pengguna wajib membaca dan menyetujui kembali versi terbaru sebelum melanjutkan penggunaan $app.",
                bodyEn = "Administrators may suspend or permanently revoke (ban) access for policy violations, reassignment/end of duty, or security risks. Whenever a new version of these Terms is published, all users must review and re-consent before continuing to use $app."
            ),
            LegalSection(
                number = "6",
                titleId = "Batasan Tanggung Jawab & Hukum yang Berlaku",
                titleEn = "Limitation of Liability & Governing Law",
                bodyId = "Aplikasi disediakan sebagaimana adanya untuk mendukung kegiatan pendidikan dan administrasi laboratorium. Pengembang dan $instId tidak bertanggung jawab atas gangguan akibat koneksi internet pengguna, kerusakan perangkat pribadi, atau kelalaian pengguna dalam menjaga keamanan PIN/perangkat. Syarat & Ketentuan ini tunduk pada hukum Republik Indonesia dan sengketa diselesaikan terlebih dahulu secara musyawarah $governingPlaceId.",
                bodyEn = "This app is provided as-is to support educational and laboratory administration activities. Neither the developer nor $instEn is liable for issues caused by user internet disruptions, personal device failures, or negligence in securing PINs/devices. These Terms are governed by the laws of the Republic of Indonesia and disputes shall first be resolved amicably $governingPlaceEn."
            )
        )
    }

    private fun privacySections(info: LegalInstitutionInfo): List<LegalSection> {
        val app = info.resolvedAppTitle
        val instId = info.resolvedInstitutionId
        val instEn = info.resolvedInstitutionEn
        val contactSuffixId = info.formattedContactId.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val contactSuffixEn = info.formattedContactEn.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()

        return listOf(
            LegalSection(
                number = "1",
                titleId = "Komitmen & Dasar Hukum",
                titleEn = "Commitment & Legal Basis",
                bodyId = "Kebijakan Privasi ini disusun sesuai dengan Undang-Undang Nomor 27 Tahun 2022 tentang Pelindungan Data Pribadi (UU PDP) Republik Indonesia. Kami berkomitmen menjaga kerahasiaan, keutuhan, dan ketersediaan data pribadi pengguna $app di lingkungan $instId.",
                bodyEn = "This Privacy Policy complies with Indonesian Law No. 27 of 2022 on Personal Data Protection (UU PDP). We are committed to safeguarding the confidentiality, integrity, and availability of personal data processed by $app for $instEn."
            ),
            LegalSection(
                number = "2",
                titleId = "Data yang Dikumpulkan",
                titleEn = "Data We Collect",
                bodyId = "Aplikasi memproses data terbatas yang relevan dengan operasional laboratorium: (a) identitas akun Google (UID, email terverifikasi, nama tampilan); (b) profil administratif opsional (jabatan, NIP/NIM, nomor WhatsApp, alamat, foto profil); (c) data transaksi & jejak audit (inventaris, peminjaman, booking, laporan, persetujuan dokumen & legal); (d) metadata keamanan sesi (nama perangkat, versi OS/aplikasi, waktu login terakhir); serta (e) token push notifikasi (FCM).",
                bodyEn = "The app processes limited data strictly necessary for lab operations: (a) Google account identity (UID, verified email, display name); (b) optional administrative profile (position, ID number, phone/WhatsApp, address, avatar); (c) operational & audit records (inventory, loans, bookings, reports, legal acceptance timestamps); (d) session security metadata (device model, OS/app version, last login time); and (e) push notification tokens (FCM)."
            ),
            LegalSection(
                number = "3",
                titleId = "Tujuan Pemrosesan & Izin Perangkat",
                titleEn = "Purpose of Processing & Device Permissions",
                bodyId = "Data digunakan semata-mata untuk autentikasi, pengendalian hak akses berbasis peran, pengelolaan operasional laboratorium, pengiriman notifikasi kerja, pencetakan dokumen resmi, dan audit keamanan internal. Izin kamera hanya digunakan saat memindai QR atau mengambil foto bukti kondisi aset. Aplikasi tidak menjual, menyewakan, atau membagikan data untuk iklan pihak ketiga.",
                bodyEn = "Data is used strictly for authentication, role-based access control, lab operations, work notifications, official report generation, and internal security auditing. Camera permission is used exclusively for QR scanning or capturing asset proof photos. Data is never sold, rented, or shared for third-party advertising."
            ),
            LegalSection(
                number = "4",
                titleId = "Penyimpanan, Cache Lokal & Keamanan",
                titleEn = "Storage, Local Cache & Security",
                bodyId = "Data utama disimpan secara terenkripsi dalam transmisi (TLS) dan penyimpanan cloud Google Firebase Firestore dengan aturan keamanan ketat (zero-trust security rules). Salinan cache profil ringan disimpan di ruang privat aplikasi pada perangkat untuk mempercepat pembukaan awal serta mendukung kerja offline, dan dibersihkan otomatis saat pengguna keluar (Sign Out). Perlindungan tambahan tersedia melalui PIN 6 digit (hash PBKDF2 bersalt) dan kunci biometrik.",
                bodyEn = "Primary data is transmitted over TLS and stored securely in Google Firebase Firestore protected by strict zero-trust security rules. A lightweight local profile cache is kept in private app storage to enable instant startup and offline resilience, and is cleared upon Sign Out. Optional 6-digit PIN (salted PBKDF2 hash) and biometric locks add device-level protection."
            ),
            LegalSection(
                number = "5",
                titleId = "Retensi Data & Hak Subjek Data",
                titleEn = "Data Retention & Data Subject Rights",
                bodyId = "Sesuai UU PDP, pengguna berhak mengakses, memperbarui profil pribadi, mengetahui tujuan pemrosesan, serta mengajukan permohonan koreksi atau penghapusan akun kepada administrator $instId. Catatan audit operasional dan bukti transaksi laboratorium dapat dipertahankan selama periode retensi arsip institusi untuk keperluan akuntabilitas dan pemeriksaan.",
                bodyEn = "Under UU PDP, users have the right to access, update their profile, know processing purposes, and request account correction or deletion through administrators of $instEn. Operational audit logs and transaction records may be retained during the institution's archival period for accountability and compliance."
            ),
            LegalSection(
                number = "6",
                titleId = "Persetujuan & Kontak Pengelola Data",
                titleEn = "Consent & Data Controller Contact",
                bodyId = "Bukti persetujuan Kebijakan Privasi (versi dan waktu persetujuan) dicatat pada akun Firestore dan cache perangkat. Untuk pertanyaan privasi, permintaan koreksi data, atau laporan insiden keamanan, hubungi administrator laboratorium $instId$contactSuffixId atau pengembang melalui halaman GitHub resmi di bagian Hak Cipta.",
                bodyEn = "Your Privacy Policy acceptance (version and timestamp) is recorded on your Firestore user profile and local device cache. For privacy inquiries, data correction requests, or security reports, contact lab administrators of $instEn$contactSuffixEn or the developer via the official GitHub profile listed in Copyright."
            )
        )
    }

    private fun copyrightSections(info: LegalInstitutionInfo): List<LegalSection> {
        val app = info.resolvedAppTitle
        val instUsageId = if (info.hasInstitutionName) {
            "Penggunaan aplikasi $app diizinkan untuk mendukung kegiatan operasional, administrasi inventaris, dan tata kelola laboratorium di ${info.formattedInstitutionWithCode}."
        } else {
            "Penggunaan aplikasi $app diizinkan untuk mendukung kegiatan operasional, administrasi inventaris, dan tata kelola laboratorium di institusi pengguna."
        }
        val instUsageEn = if (info.hasInstitutionName) {
            "Use of $app is authorized for educational, inventory administration, and laboratory governance operations at ${info.formattedInstitutionWithCode}."
        } else {
            "Use of $app is authorized for educational, inventory administration, and laboratory governance operations within the operating institution."
        }
        val instBrandId = info.resolvedInstitutionId
        val instBrandEn = info.resolvedInstitutionEn

        return listOf(
            LegalSection(
                number = "1",
                titleId = "Kepemilikan Hak Cipta Aplikasi",
                titleEn = "Application Copyright Ownership",
                bodyId = "Seluruh kode sumber, arsitektur perangkat lunak, desain antarmuka pengguna (UI/UX), sistem pelabelan QR, logika alur kerja, dan dokumentasi teknis aplikasi $app dilindungi berdasarkan Undang-Undang Nomor 28 Tahun 2014 tentang Hak Cipta Republik Indonesia. Hak cipta sepenuhnya dimiliki oleh $DEVELOPER_NAME ($DEVELOPER_ROLE) — GitHub: $DEVELOPER_GITHUB_URL.",
                bodyEn = "All source code, software architecture, UI/UX designs, QR labeling engine, workflow logic, and technical documentation of $app are protected under Indonesian Copyright Law (Law No. 28 of 2014). Copyright is owned solely by $DEVELOPER_NAME ($DEVELOPER_ROLE) — GitHub: $DEVELOPER_GITHUB_URL."
            ),
            LegalSection(
                number = "2",
                titleId = "Lisensi Penggunaan Operasional",
                titleEn = "Operational Usage Notice",
                bodyId = "$instUsageId Penggandaan, distribusi ulang, penjualan, atau penghapusan atribusi pengembang tanpa izin tertulis dari pemegang hak cipta dilarang keras.",
                bodyEn = "$instUsageEn Unauthorized copying, redistribution, resale, or removal of developer attribution without written permission from the copyright holder is strictly prohibited."
            ),
            LegalSection(
                number = "3",
                titleId = "Logo & Identitas Institusi",
                titleEn = "Institutional Logo & Identity",
                bodyId = "Nama, lambang/logo resmi, dan dokumen kelembagaan milik $instBrandId yang dikonfigurasi melalui Informasi Umum tetap menjadi milik sah masing-masing institusi dan digunakan di dalam aplikasi semata-mata untuk identitas layanan internal dan pelaporan resmi.",
                bodyEn = "The name, official emblem/logo, and institutional documents of $instBrandEn configured under General Information remain the sole property of their respective institution and are displayed strictly for internal service identification and official reporting."
            ),
            LegalSection(
                number = "4",
                titleId = "Atribusi Pustaka Sumber Terbuka",
                titleEn = "Open-Source Software Attributions",
                bodyId = "$app memanfaatkan pustaka resmi dan sumber terbuka sesuai lisensi masing-masing: Android Jetpack & Compose (Apache 2.0), Material Design 3 (Apache 2.0), Google Firebase & Credential Manager (Apache 2.0), ZXing QR Code (Apache 2.0), Google ML Kit Barcode Scanning, Apache POI (Apache 2.0), serta Google Fonts (SIL Open Font License 1.1).",
                bodyEn = "$app incorporates official and open-source libraries under their respective licenses: Android Jetpack & Compose (Apache 2.0), Material Design 3 (Apache 2.0), Google Firebase & Credential Manager (Apache 2.0), ZXing QR Code (Apache 2.0), Google ML Kit Barcode Scanning, Apache POI (Apache 2.0), and Google Fonts (SIL Open Font License 1.1)."
            )
        )
    }

    private fun securitySections(info: LegalInstitutionInfo): List<LegalSection> {
        val app = info.resolvedAppTitle
        return listOf(
            LegalSection(
                number = "1",
                titleId = "Validasi Zero-Trust & Isolasi Data",
                titleEn = "Zero-Trust Validation & Data Isolation",
                bodyId = "Walaupun aplikasi menggunakan cache profil lokal agar startup cepat dan efisien, seluruh operasi baca/tulis sensitif tetap diverifikasi oleh server melalui token autentikasi Firebase dan aturan keamanan Firestore (firestore.rules). Setiap pengguna terisolasi sesuai unit dan ruang lab masing-masing.",
                bodyEn = "Although the app uses a local profile cache for instant and efficient startup, all sensitive read/write operations are strictly verified server-side via Firebase Auth tokens and Firestore security rules. Every user is isolated to their assigned units and lab rooms."
            ),
            LegalSection(
                number = "2",
                titleId = "Jejak Audit Permanen",
                titleEn = "Immutable Audit Trail",
                bodyId = "Aktivitas penting seperti login, logout, perubahan inventaris, persetujuan peminjaman, penghapusan dokumen, dan perubahan hak akses dicatat dalam log audit beserta identitas pelaku dan waktu server. Log audit tidak dapat dimodifikasi atau dihapus secara manual oleh pengguna biasa.",
                bodyEn = "Key actions such as sign-in, sign-out, inventory changes, loan approvals, document deletions, and permission updates are recorded in audit logs with actor identity and server timestamps. Audit logs cannot be altered or deleted by standard users."
            ),
            LegalSection(
                number = "3",
                titleId = "Keamanan Perangkat & Pembaruan Wajib",
                titleEn = "Device Security & Mandatory Updates",
                bodyId = "Pengguna disarankan mengaktifkan kunci PIN 6 digit dan/atau biometrik melalui menu Pengaturan → Keamanan. Sistem verifikasi integritas APK dan kebijakan versi minimum membantu memastikan seluruh pengguna memakai rilis resmi $app yang aman.",
                bodyEn = "Users are encouraged to enable the 6-digit PIN lock and/or biometrics under Settings → Security. APK signing integrity checks and minimum version policies help ensure everyone runs an official, secure $app release."
            )
        )
    }

    fun sectionsFor(
        tab: LegalDocumentTab,
        institution: LegalInstitutionInfo = LegalInstitutionInfo()
    ): List<LegalSection> = when (tab) {
        LegalDocumentTab.TERMS -> termsSections(institution)
        LegalDocumentTab.PRIVACY -> privacySections(institution)
        LegalDocumentTab.COPYRIGHT -> copyrightSections(institution)
        LegalDocumentTab.SECURITY -> securitySections(institution)
    }
}
