package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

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
    @ServerTimestamp val createdAt: Timestamp? = null
) {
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
            "LAB" -> "Ruangan Lab"
            else -> "Data Lab"
        }

    val actorRoleLabel: String
        get() = UserRole.fromCode(actorRole).shortName

    companion object {
        const val ACTION_CREATE = "CREATE"
        const val ACTION_UPDATE = "UPDATE"
        const val ACTION_DELETE = "DELETE"
        const val CREATOR_GLOBAL_TOPIC = "SIMLAB_ALL_CREATOR"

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

        fun normalizeMutationAction(rawAction: String): String? {
            val upper = rawAction.trim().uppercase()
            if (upper.isBlank()) return null
            if (
                upper == "LOGIN" ||
                upper == "LOGOUT" ||
                upper.startsWith("SYSTEM_") ||
                upper.startsWith("CLEANUP_") ||
                upper.startsWith("BACKFILL_")
            ) {
                return null
            }
            return when {
                upper.startsWith("CREATE") || upper.startsWith("ADD") -> ACTION_CREATE
                upper.startsWith("DELETE") || upper.startsWith("REMOVE") -> ACTION_DELETE
                upper.startsWith("UPDATE") ||
                    upper.startsWith("EDIT") ||
                    upper.startsWith("SWAP") ||
                    upper.startsWith("RETURN") ||
                    upper.startsWith("APPROVE") ||
                    upper.startsWith("REJECT") ||
                    upper.startsWith("MOVE") -> ACTION_UPDATE
                else -> null
            }
        }

        fun buildUserFcmTopics(
            user: UserProfile?,
            labs: List<Lab> = emptyList()
        ): Set<String> {
            if (user == null || user.banned) return emptySet()
            if (user.isPermanentCreatorWeb) {
                return setOf(CREATOR_GLOBAL_TOPIC)
            }
            val userMajorDept = sanitizeTopicSegment(user.assignedMajorCode)
                .ifBlank { sanitizeTopicSegment(user.assignedMajorId.removePrefix("major_")) }
            val labByCode = labs.associateBy { it.code.trim().uppercase() }
            val assignedLabs = user.assignedLabIds
                .map { sanitizeTopicSegment(it) }
                .filter { it.isNotBlank() && it != "ALL" && it != "GLOBAL" }
                .distinct()
                .take(16)

            val topics = linkedSetOf<String>()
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
            actorMajorId: String
        ): Pair<String, List<String>> {
            val cleanLab = sanitizeTopicSegment(labCode)
            val labDept = sanitizeTopicSegment(lab?.effectiveMajorCode())
                .ifBlank { sanitizeTopicSegment(lab?.effectiveMajorId()?.removePrefix("major_")) }
            val actorDept = sanitizeTopicSegment(actorMajorCode)
                .ifBlank { sanitizeTopicSegment(actorMajorId.removePrefix("major_")) }

            val resolvedDept = when {
                labDept.isNotBlank() && labDept != "UMUM" && labDept != "ALL" -> labDept
                actorDept.isNotBlank() && actorDept != "UMUM" && actorDept != "ALL" -> actorDept
                else -> "UMUM"
            }
            val primaryTopic = buildFcmTopic(cleanLab, resolvedDept)
            val targetKeys = listOf(primaryTopic, CREATOR_GLOBAL_TOPIC).distinct()
            return primaryTopic to targetKeys
        }
    }
}
