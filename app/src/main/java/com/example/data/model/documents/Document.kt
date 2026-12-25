package com.example.data.model.documents

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale
import com.example.data.model.access.UserProfile
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.Lab

enum class DocumentCategory(val code: String, val displayName: String) {
    SOP("SOP", "Standar Operasional Prosedur"),
    BERITA_ACARA("BERITA_ACARA", "Berita Acara"),
    PANDUAN("PANDUAN", "Buku Panduan / Modul"),
    TATA_TERTIB("TATA_TERTIB", "Tata Tertib & Keselamatan");

    companion object {
        fun fromCode(code: String?): DocumentCategory =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SOP
    }
}

@Immutable
@IgnoreExtraProperties
data class LabDocument(
    @DocumentId val id: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val scopeType: String = LabBooking.SCOPE_LAB,
    val labScopeKey: String = "",
    val folderId: String = "",
    val folderName: String = "",
    val title: String = "",
    val category: String = DocumentCategory.SOP.code,
    val description: String = "",
    val fileName: String = "dokumen.pdf",
    val fileSize: String = "1.2 MB",
    val mimeType: String = "application/pdf",
    val fileContentBase64: String = "",
    val fileUrl: String = "",
    val chunkCount: Int = 0,
    val hasFileContent: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val uploadedBy: String = "",
    val uploadedByName: String = "",
    val accessKeys: List<String> = emptyList(),
    val reviewDueAtMs: Long = 0L,
    @get:PropertyName("isDummyData") @field:PropertyName("isDummyData")
    val isDummyData: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val documentCategory: DocumentCategory
        get() = DocumentCategory.fromCode(category)

    val fileExtension: String
        get() = DocumentUploadPolicy.extractExtension(fileName)

    fun isReviewOverdue(nowMs: Long = System.currentTimeMillis()): Boolean =
        reviewDueAtMs in 1..nowMs

    fun effectiveLabScopeKey(): String =
        labScopeKey.ifBlank { computeLabScopeKey(labId, majorId, scopeType) }

    fun canUserModify(user: UserProfile?, labs: List<Lab> = emptyList()): Boolean {
        if (user == null || user.banned) return false
        if (user.isPermanentCreatorWeb) return true
        if (uploadedBy.isBlank() || uploadedBy != user.id) return false
        if (labId == "ALL") return false
        val matchedLab = labs.firstOrNull { it.code.equals(labId, ignoreCase = true) }
        return if (matchedLab != null) user.hasLabScope(matchedLab) else user.hasLabScope(labId)
    }

    companion object {
        val DEFAULT_ROOT_ROLES = listOf("creator_web", "kaprog", "kepala_lab_tik", "staf_lab")

        fun computeLabScopeKey(labId: String, majorId: String = "", scopeType: String = ""): String {
            val cleanLab = labId.trim().uppercase()
            if (cleanLab.isBlank() || cleanLab == "ALL") {
                val cleanMajor = majorId.trim()
                val isGlobal = scopeType == LabBooking.SCOPE_SHARED_GLOBAL ||
                    cleanMajor.isBlank() ||
                    cleanMajor.equals(Lab.SHARED_MAJOR_ID, ignoreCase = true) ||
                    cleanMajor.equals("ALL", ignoreCase = true)
                return if (isGlobal) "ALL__SHARED_GLOBAL" else "ALL__$cleanMajor"
            }
            return cleanLab
        }

        fun buildDocAccessKeys(
            labId: String,
            folder: DocumentFolder?,
            uploadedBy: String = "",
            majorId: String = "",
            scopeType: String = ""
        ): List<String> {
            val roles = folder?.allowedRoles?.takeIf { it.isNotEmpty() } ?: DEFAULT_ROOT_ROLES
            val users = buildList {
                if (folder != null) {
                    addAll(folder.allowedUserIds)
                    if (folder.createdBy.isNotBlank() && folder.createdBy != "system-seed") {
                        add(folder.createdBy)
                    }
                }
            }.distinct()
            return DocumentFolder.buildAccessKeys(
                labId = labId,
                allowedRoles = roles,
                allowedUserIds = users,
                createdBy = uploadedBy,
                majorId = majorId,
                scopeType = scopeType
            )
        }
    }
}

@Immutable
@IgnoreExtraProperties
data class DocumentFolder(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val labId: String = "ALL",
    val majorId: String = "",
    val majorCode: String = "",
    val scopeType: String = LabBooking.SCOPE_SHARED_GLOBAL,
    val category: String = CATEGORY_ALL,
    val parentFolderId: String = "",
    val parentFolderName: String = "",
    val allowedRoles: List<String> = listOf("creator_web", "kaprog", "kepala_lab_tik", "staf_lab"),
    val allowedUserIds: List<String> = emptyList(),
    val accessKeys: List<String> = emptyList(),
    val allowExport: Boolean = true,
    @get:PropertyName("isSystemDefault") @field:PropertyName("isSystemDefault")
    val isSystemDefault: Boolean = false,
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun matchesCategory(targetCategory: String?): Boolean {
        if (targetCategory.isNullOrBlank()) return true
        val normFolderCat = category.trim().uppercase().ifBlank { CATEGORY_ALL }
        return normFolderCat == CATEGORY_ALL || normFolderCat.equals(targetCategory.trim(), ignoreCase = true)
    }

    fun categoryDisplayLabel(): String {
        val norm = category.trim().uppercase().ifBlank { CATEGORY_ALL }
        return if (norm == CATEGORY_ALL) "Semua Kategori" else DocumentCategory.fromCode(norm).displayName
    }

    fun effectiveScopeType(): String = when {
        scopeType.isNotBlank() -> scopeType
        labId == "ALL" && majorId.isNotBlank() && majorId != Lab.SHARED_MAJOR_ID -> LabBooking.SCOPE_MAJOR_ALL
        labId == "ALL" -> LabBooking.SCOPE_SHARED_GLOBAL
        else -> LabBooking.SCOPE_LAB
    }

    fun canUserAccess(user: UserProfile?, labs: List<Lab> = emptyList()): Boolean {
        if (user == null || user.banned) return false
        if (user.isPermanentCreatorWeb) return true

        val labMatches = if (labId.isBlank() || labId == "ALL") {
            when (effectiveScopeType()) {
                LabBooking.SCOPE_SHARED_GLOBAL -> true
                LabBooking.SCOPE_MAJOR_ALL -> user.assignedMajorId.isNotBlank() && majorId == user.assignedMajorId
                else -> majorId.isBlank() || majorId == Lab.SHARED_MAJOR_ID || (user.assignedMajorId.isNotBlank() && majorId == user.assignedMajorId)
            }
        } else {
            val matchedLab = labs.firstOrNull { it.code.equals(labId, ignoreCase = true) }
            if (matchedLab != null) {
                user.hasLabScope(matchedLab)
            } else {
                val majorOk = majorId.isBlank() ||
                    majorId == Lab.SHARED_MAJOR_ID ||
                    user.assignedMajorId.isBlank() ||
                    majorId == user.assignedMajorId
                majorOk && user.hasLabScope(labId)
            }
        }
        if (!labMatches) return false

        if (createdBy.isNotBlank() && createdBy == user.id) {
            return true
        }
        val roleAllowed = allowedRoles.any { it.equals(user.role, ignoreCase = true) }
        val userAllowed = allowedUserIds.any { allowed ->
            allowed == user.id || (user.email.isNotBlank() && allowed.equals(user.email.trim(), ignoreCase = true))
        }
        return roleAllowed || userAllowed
    }

    fun canUserModify(user: UserProfile?, labs: List<Lab> = emptyList()): Boolean {
        if (user == null || user.banned) return false
        if (user.isPermanentCreatorWeb) return true
        return !isSystemDefault &&
            createdBy.isNotBlank() &&
            createdBy == user.id &&
            canUserAccess(user, labs)
    }

    companion object {
        const val CATEGORY_ALL = "ALL"

        fun normalizeCategory(raw: String?): String {
            val cleaned = raw?.trim()?.uppercase().orEmpty()
            if (cleaned.isBlank() || cleaned == CATEGORY_ALL) return CATEGORY_ALL
            val matched = DocumentCategory.entries.firstOrNull { it.code.equals(cleaned, ignoreCase = true) }
                ?: throw IllegalArgumentException("Kategori folder tidak valid: $raw")
            return matched.code
        }

        fun buildAccessKeys(
            labId: String,
            allowedRoles: List<String>,
            allowedUserIds: List<String>,
            createdBy: String = "",
            majorId: String = "",
            scopeType: String = ""
        ): List<String> {
            val cleanLab = labId.trim().uppercase().ifBlank { "ALL" }
            val cleanMajor = majorId.trim()
            val resolvedScope = scopeType.ifBlank {
                if (cleanLab == "ALL") {
                    if (cleanMajor.isNotBlank() && cleanMajor != Lab.SHARED_MAJOR_ID) LabBooking.SCOPE_MAJOR_ALL
                    else LabBooking.SCOPE_SHARED_GLOBAL
                } else {
                    LabBooking.SCOPE_LAB
                }
            }
            val scopeSuffix = when {
                cleanLab != "ALL" -> cleanLab
                resolvedScope == LabBooking.SCOPE_MAJOR_ALL && cleanMajor.isNotBlank() && cleanMajor != Lab.SHARED_MAJOR_ID ->
                    "MAJOR:$cleanMajor"
                else -> "ALL"
            }
            val keys = mutableSetOf<String>()
            val roles = (allowedRoles.map { it.trim().lowercase() }.filter { it.isNotBlank() } + "creator_web").distinct()
            for (role in roles) {
                if (scopeSuffix.startsWith("MAJOR:")) {
                    keys.add("MAJOR:$cleanMajor:$role")
                } else {
                    keys.add("ROLE:$role:$scopeSuffix")
                }
            }
            for (uidOrEmail in allowedUserIds) {
                val trimmed = uidOrEmail.trim()
                if (trimmed.isNotBlank()) {
                    val normalized = if (trimmed.contains("@")) trimmed.lowercase() else trimmed
                    keys.add("USER:$normalized:$scopeSuffix")
                }
            }
            val cleanCreator = createdBy.trim()
            if (cleanCreator.isNotBlank() && cleanCreator != "system-seed") {
                keys.add("USER:$cleanCreator:$scopeSuffix")
            }
            return keys.toList()
        }

        fun buildUserAccessQueryKeys(
            user: UserProfile,
            scopedLabCodes: List<String> = emptyList()
        ): List<String> {
            val keys = mutableListOf<String>()
            val role = user.role.trim().lowercase()
            val cleanMajor = user.assignedMajorId.trim()
            val cleanEmail = user.email.trim().lowercase()

            keys.add("ROLE:$role:ALL")
            keys.add("MAJOR:${Lab.SHARED_MAJOR_ID}:$role")
            if (user.id.isNotBlank()) {
                keys.add("USER:${user.id}:ALL")
            }
            if (cleanEmail.isNotBlank()) {
                keys.add("USER:$cleanEmail:ALL")
            }

            if (cleanMajor.isNotBlank() && !cleanMajor.equals("ALL", ignoreCase = true)) {
                keys.add("MAJOR:$cleanMajor:$role")
                if (user.id.isNotBlank()) {
                    keys.add("USER:${user.id}:MAJOR:$cleanMajor")
                }
                if (cleanEmail.isNotBlank()) {
                    keys.add("USER:$cleanEmail:MAJOR:$cleanMajor")
                }
            }

            val assignedSet = user.assignedLabIds
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() && it != "ALL" }
                .distinct()
            val filteredScoped = scopedLabCodes
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() && it != "ALL" && it in assignedSet }
                .distinct()
            val effectiveLabs = (if (filteredScoped.isNotEmpty()) filteredScoped else assignedSet).take(16)
            effectiveLabs.forEach { labCode ->
                keys.add("ROLE:$role:$labCode")
                if (user.id.isNotBlank()) {
                    keys.add("USER:${user.id}:$labCode")
                }
                if (cleanEmail.isNotBlank()) {
                    keys.add("USER:$cleanEmail:$labCode")
                }
            }
            return keys.distinct()
        }
    }
}

data class DocumentUploadPolicy(
    val allowedExtensions: List<String> = DEFAULT_ALLOWED_EXTENSIONS,
    val maxFileSizeMb: Double = SYSTEM_MAX_FILE_SIZE_MB,
    val updatedByName: String = ""
) {
    val clampedMaxFileSizeMb: Double
        get() = maxFileSizeMb.coerceIn(MIN_FILE_SIZE_MB, SYSTEM_MAX_FILE_SIZE_MB)

    val maxFileSizeBytes: Long
        get() = (clampedMaxFileSizeMb * 1024.0 * 1024.0)
            .toLong()
            .coerceIn(100L * 1024L, SYSTEM_MAX_FILE_SIZE_BYTES)

    val maxFileSizeLabel: String
        get() = if (clampedMaxFileSizeMb % 1.0 == 0.0) {
            "${clampedMaxFileSizeMb.toInt()} MB"
        } else {
            String.format(Locale.US, "%.1f MB", clampedMaxFileSizeMb)
        }

    val normalizedExtensions: List<String>
        get() = allowedExtensions
            .mapNotNull { normalizeExtension(it) }
            .distinct()
            .ifEmpty { DEFAULT_ALLOWED_EXTENSIONS }

    val allowedExtensionsSummary: String
        get() = normalizedExtensions.joinToString(", ") { ".${it.uppercase()}" }

    fun isExtensionAllowed(fileName: String): Boolean {
        val ext = extractExtension(fileName)
        if (ext.isBlank()) return false
        return normalizedExtensions.any { it.equals(ext, ignoreCase = true) }
    }

    fun isSizeAllowed(bytes: Long): Boolean {
        return bytes in 1L..maxFileSizeBytes
    }

    companion object {
        const val MIN_FILE_SIZE_MB = 0.5
        const val SYSTEM_MAX_FILE_SIZE_MB = 8.0
        const val SYSTEM_MAX_FILE_SIZE_BYTES = 8L * 1024L * 1024L

        val COMMON_EXTENSIONS = listOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "jpg", "jpeg", "png", "webp", "zip", "rar",
            "json", "xml", "pkt"
        )

        val DEFAULT_ALLOWED_EXTENSIONS = listOf(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "jpg", "jpeg", "png"
        )

        fun normalizeExtension(raw: String): String? {
            val cleaned = raw.trim().removePrefix(".").lowercase()
            if (cleaned.isBlank() || cleaned.length > 15) return null
            if (!cleaned.matches(Regex("^[a-z0-9]+$"))) return null
            return cleaned
        }

        fun extractExtension(fileName: String): String {
            val trimmed = fileName.trim()
            val dotIdx = trimmed.lastIndexOf('.')
            if (dotIdx < 0 || dotIdx == trimmed.length - 1) return ""
            return trimmed.substring(dotIdx + 1).lowercase()
        }
    }
}
