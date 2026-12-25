package com.example.data.model.documents

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.model.shared.Lab

@Immutable
@IgnoreExtraProperties
data class LabNotification(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val action: String = ACTION_UPDATE,
    val entityType: String = "",
    val entityId: String = "",
    val entityTitle: String = "",
    val summary: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val topicKey: String = "",
    val targetKeys: List<String> = emptyList(),
    val targetUserIds: List<String> = emptyList(),
    val audienceRole: String = "",
    val procurementEvent: String = "",
    val procurementEventKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val readBy: Map<String, Long> = emptyMap(),
    val firstReadAtMs: Long = 0L
) {
    fun readAtMsForUser(
        userId: String,
        localReadTimestamps: Map<String, Long> = emptyMap(),
        markAllReadBeforeMs: Long = 0L
    ): Long? {
        val localTs = if (id.isNotBlank()) localReadTimestamps[id] ?: 0L else 0L
        if (localTs > 0L) return localTs
        val remoteTs = if (userId.isNotBlank()) readBy[userId] ?: 0L else 0L
        if (remoteTs > 0L) return remoteTs
        val createdMs = createdAt?.toDate()?.time
        if (markAllReadBeforeMs > 0L && createdMs != null && createdMs <= markAllReadBeforeMs) {
            return markAllReadBeforeMs
        }
        return null
    }

    fun isReadForUser(
        userId: String,
        localReadTimestamps: Map<String, Long> = emptyMap(),
        localReadIds: Set<String> = emptySet(),
        markAllReadBeforeMs: Long = 0L
    ): Boolean {
        if (readAtMsForUser(userId, localReadTimestamps, markAllReadBeforeMs) != null) return true
        return id.isNotBlank() && id in localReadIds
    }

    fun isExpiredAfterRead(
        userId: String,
        localReadTimestamps: Map<String, Long> = emptyMap(),
        markAllReadBeforeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        retentionMs: Long = READ_RETENTION_MS
    ): Boolean {
        val readAtMs = readAtMsForUser(userId, localReadTimestamps, markAllReadBeforeMs) ?: return false
        return (nowMs - readAtMs) >= retentionMs
    }

    val actionLabel: String
        get() = when (action.uppercase()) {
            ACTION_CREATE -> "Tambah"
            ACTION_DELETE -> "Hapus"
            else -> "Ubah"
        }

    val entityLabel: String
        get() = when (entityType.uppercase()) {
            "ASSET" -> "Inventaris"
            "LAB_BOOKING" -> "Jadwal Lab"
            "EQUIPMENT_LOAN" -> "Peminjaman"
            "DAMAGE_REPORT" -> "Laporan"
            "DOCUMENT" -> "Dokumen"
            "DOCUMENT_FOLDER" -> "Folder"
            "DOCUMENT_POLICY" -> "Kebijakan Dokumen"
            "LAB" -> "Ruangan Lab"
            "USER" -> "Akun Pengguna"
            "MAINTENANCE_TASK" -> "Maintenance Unit"
            "STOCK_OPNAME" -> "Opname Stok"
            "PROCUREMENT_REQUEST" -> "Pengajuan Alat & Bahan"
            "REPORT" -> "Cetak Laporan"
            else -> "Data Lab"
        }

    val actorRoleLabel: String
        get() = UserRole.fromCode(actorRole).shortName

    companion object {
        const val ACTION_CREATE = "CREATE"
        const val ACTION_UPDATE = "UPDATE"
        const val ACTION_DELETE = "DELETE"
        const val AUDIENCE_APPROVAL = "APPROVAL"
        const val AUDIENCE_APPROVAL_OPTIONAL = "APPROVAL_OPTIONAL"
        const val AUDIENCE_INFO = "INFO"
        const val AUDIENCE_FILTER = "FILTER"
        const val CREATOR_GLOBAL_TOPIC = "SIMLAB_ALL_CREATOR"
        const val READ_RETENTION_MS = 24L * 60L * 60L * 1000L

        private val VALID_FCM_TOPIC_REGEX = Regex("^[a-zA-Z0-9-_.~%]{1,900}$")

        fun sanitizeTopicSegment(raw: String?): String {
            return raw.orEmpty()
                .trim()
                .uppercase()
                .replace(Regex("[^A-Z0-9]+"), "_")
                .trim('_')
        }

        fun buildFcmTopic(labCode: String, departmentCode: String): String {
            val cleanLab = sanitizeTopicSegment(labCode).ifBlank { "UMUM" }
            val cleanDept = sanitizeTopicSegment(departmentCode).ifBlank { "UMUM" }
            return "LAB_${cleanLab}_$cleanDept"
        }

        fun buildPersonalUserTopic(userId: String): String? {
            val cleanUid = userId.trim()
            if (cleanUid.isBlank() || cleanUid.contains("@") || cleanUid.contains("/")) return null
            val topic = "USER_$cleanUid"
            return topic.takeIf { VALID_FCM_TOPIC_REGEX.matches(it) }
        }

        fun normalizeMutationAction(rawAction: String): String? {
            val upper = rawAction.trim().uppercase()
            if (upper.isBlank()) return null
            if (
                upper == "LOGIN" ||
                upper == "LOGOUT" ||
                upper.startsWith("SYSTEM_") ||
                upper.startsWith("CLEANUP_") ||
                upper.startsWith("BACKFILL_") ||
                upper.startsWith("SEED_")
            ) {
                return null
            }
            return when {
                upper.startsWith("CREATE") ||
                    upper.startsWith("ADD") ||
                    upper.startsWith("UPLOAD") -> ACTION_CREATE
                upper.startsWith("DELETE") ||
                    upper.startsWith("REMOVE") ||
                    upper.startsWith("CLEAR") -> ACTION_DELETE
                upper.startsWith("UPDATE") ||
                    upper.startsWith("EDIT") ||
                    upper.startsWith("SWAP") ||
                    upper.startsWith("RETURN") ||
                    upper.startsWith("APPROVE") ||
                    upper.startsWith("REJECT") ||
                    upper.startsWith("COMPLETE") ||
                    upper.startsWith("LOAN") ||
                    upper.startsWith("TOGGLE") ||
                    upper.startsWith("BAN") ||
                    upper.startsWith("UNBAN") ||
                    upper.startsWith("ASSIGN") ||
                    upper.startsWith("MOVE") -> ACTION_UPDATE
                else -> null
            }
        }

        fun buildUserFcmTopics(
            user: UserProfile?,
            labs: List<Lab> = emptyList()
        ): Set<String> {
            if (user == null || user.banned) return emptySet()
            val topics = linkedSetOf<String>()
            buildPersonalUserTopic(user.id)?.let { topics.add(it) }

            if (user.isPermanentCreatorWeb) {
                topics.add(CREATOR_GLOBAL_TOPIC)
                return topics
            }

            val userMajorDept = sanitizeTopicSegment(user.assignedMajorCode)
                .ifBlank { sanitizeTopicSegment(user.assignedMajorId.removePrefix("major_")) }
            val labByCode = labs.associateBy { it.code.trim().uppercase() }
            val assignedLabs = user.assignedLabIds
                .map { sanitizeTopicSegment(it) }
                .filter { it.isNotBlank() && it != "ALL" && it != "GLOBAL" }
                .distinct()
                .take(16)

            assignedLabs.forEach { labCode ->
                val lab = labByCode[labCode]
                val labDept = sanitizeTopicSegment(lab?.effectiveMajorCode())
                    .ifBlank { sanitizeTopicSegment(lab?.effectiveMajorId()?.removePrefix("major_")) }
                val isSharedLab = lab == null ||
                    lab.isSharedRoom ||
                    lab.effectiveMajorId().equals(Lab.SHARED_MAJOR_ID, ignoreCase = true) ||
                    labDept == "UMUM"

                val primaryDept = when {
                    userMajorDept.isNotBlank() && userMajorDept != "ALL" -> userMajorDept
                    labDept.isNotBlank() && labDept != "UMUM" -> labDept
                    else -> "UMUM"
                }
                topics.add(buildFcmTopic(labCode, primaryDept))
                if (isSharedLab && primaryDept != "UMUM") {
                    topics.add(buildFcmTopic(labCode, "UMUM"))
                }
            }
            return topics
        }

        fun buildUserFirestoreTargetKeys(
            user: UserProfile?,
            labs: List<Lab> = emptyList()
        ): List<String> = buildUserFcmTopics(user, labs).toList()

        fun resolveTargetTopicAndKeys(
            labCode: String,
            lab: Lab?,
            actorMajorCode: String,
            actorMajorId: String,
            entityType: String = "",
            targetUserIds: List<String> = emptyList()
        ): Pair<String, List<String>> {
            val cleanLab = sanitizeTopicSegment(labCode)
            val personalTopics = targetUserIds.mapNotNull { buildPersonalUserTopic(it) }

            if (
                entityType.equals("USER", ignoreCase = true) &&
                (cleanLab.isBlank() || cleanLab == "ALL" || cleanLab == "GLOBAL")
            ) {
                val primaryTopic = personalTopics.firstOrNull() ?: CREATOR_GLOBAL_TOPIC
                val targetKeys = (personalTopics + CREATOR_GLOBAL_TOPIC).distinct().take(16)
                return primaryTopic to targetKeys
            }

            val labDept = sanitizeTopicSegment(lab?.effectiveMajorCode())
                .ifBlank { sanitizeTopicSegment(lab?.effectiveMajorId()?.removePrefix("major_")) }
            val actorDept = sanitizeTopicSegment(actorMajorCode)
                .ifBlank { sanitizeTopicSegment(actorMajorId.removePrefix("major_")) }

            val isSharedLab = lab?.isSharedRoom == true ||
                lab?.effectiveMajorId().equals(Lab.SHARED_MAJOR_ID, ignoreCase = true) == true ||
                labDept == "UMUM"

            val resolvedDept = when {
                isSharedLab -> "UMUM"
                labDept.isNotBlank() && labDept != "ALL" -> labDept
                actorDept.isNotBlank() && actorDept != "UMUM" && actorDept != "ALL" -> actorDept
                else -> "UMUM"
            }

            val primaryTopic = buildFcmTopic(cleanLab, resolvedDept)
            val targetKeys = (listOf(primaryTopic, CREATOR_GLOBAL_TOPIC) + personalTopics)
                .distinct()
                .take(16)
            return primaryTopic to targetKeys
        }
    }
}
