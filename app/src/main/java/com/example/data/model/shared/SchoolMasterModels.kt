package com.example.data.model.shared

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class SchoolMajor(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val description: String = "",
    val logoBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SchoolClassLetter(
    @DocumentId val id: String = "",
    val letter: String = "",
    val order: Int = 1,
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        val LETTER_REGEX = Regex("^[A-Z0-9]{1,5}$")

        fun normalize(raw: String): String = raw.trim().uppercase().replace(" ", "")

        fun defaultOrderFor(letter: String): Int {
            val norm = normalize(letter)
            return if (norm.length == 1 && norm[0] in 'A'..'Z') {
                (norm[0] - 'A') + 1
            } else {
                100
            }
        }
    }
}

@IgnoreExtraProperties
data class SchoolClass(
    @DocumentId val id: String = "",
    val name: String = "",
    val gradeLevel: String = "X",
    val majorId: String = "",
    val majorCode: String = "",
    val section: String = "A",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        val GRADE_LEVELS = listOf("X", "XI", "XII")
        val DEFAULT_SECTIONS = listOf("A", "B", "C")
        val SECTIONS = DEFAULT_SECTIONS

        fun gradeOrder(grade: String): Int = when (grade.trim().uppercase()) {
            "X" -> 1
            "XI" -> 2
            "XII" -> 3
            else -> 99
        }

        fun formatClassName(gradeLevel: String, majorCode: String, section: String): String {
            return "${gradeLevel.trim().uppercase()} ${majorCode.trim().uppercase()} ${section.trim().uppercase()}"
        }

        fun isValidStandardFormat(
            gradeLevel: String,
            majorCode: String,
            section: String,
            allowedSections: Collection<String> = DEFAULT_SECTIONS
        ): Boolean {
            val normSection = section.trim().uppercase()
            return gradeLevel.trim().uppercase() in GRADE_LEVELS &&
                majorCode.trim().isNotBlank() &&
                normSection in allowedSections.map { it.trim().uppercase() }
        }
    }
}

@IgnoreExtraProperties
data class SchoolSubjectCode(
    @DocumentId val id: String = "",
    val code: String = "",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SchoolSubject(
    @DocumentId val id: String = "",
    val subjectCodeId: String = "",
    val code: String = "",
    val name: String = "",
    val description: String = "",
    @get:PropertyName("isGeneralSubject") @field:PropertyName("isGeneralSubject")
    val isGeneralSubject: Boolean = false,
    val targetGradeLevels: List<String> = emptyList(),
    val targetClassIds: List<String> = emptyList(),
    val targetClassNames: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun orderedGradeLevels(): List<String> {
        return targetGradeLevels
            .map { it.trim().uppercase() }
            .filter { it in SchoolClass.GRADE_LEVELS }
            .distinct()
            .sortedBy { SchoolClass.gradeOrder(it) }
    }

    fun romanScopeBadge(): String {
        val ordered = orderedGradeLevels()
        return when {
            ordered.size == 3 -> "X-XII"
            ordered.isNotEmpty() -> ordered.joinToString(", ")
            else -> "X-XII"
        }
    }

    fun classScopeLabel(): String {
        return when {
            isGeneralSubject -> "Umum (${romanScopeBadge()})"
            targetClassNames.isNotEmpty() -> {
                if (targetClassNames.size <= 3) {
                    targetClassNames.joinToString(", ")
                } else {
                    "${targetClassNames.take(2).joinToString(", ")} +${targetClassNames.size - 2} kelas"
                }
            }
            else -> "Semua Kelas"
        }
    }

    fun normalizedScopeKey(): String {
        return if (isGeneralSubject) {
            "GENERAL:${orderedGradeLevels().ifEmpty { SchoolClass.GRADE_LEVELS }.joinToString(",")}"
        } else {
            "CLASSES:${targetClassIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted().joinToString(",")}"
        }
    }

    fun appliesToClass(selectedClass: SchoolClass?, rawClassName: String): Boolean {
        if (selectedClass != null) {
            return if (isGeneralSubject) {
                val grades = orderedGradeLevels()
                grades.isEmpty() || selectedClass.gradeLevel.trim().uppercase() in grades
            } else if (targetClassIds.isNotEmpty() || targetClassNames.isNotEmpty()) {
                selectedClass.id in targetClassIds ||
                    targetClassNames.any { it.trim().equals(selectedClass.name.trim(), ignoreCase = true) }
            } else {
                true
            }
        }

        val cleanedRaw = rawClassName.trim().uppercase()
        if (cleanedRaw.isBlank()) return true

        val tokens = cleanedRaw.split(Regex("\\s+")).filter { it.isNotBlank() }
        val parsedGrade = tokens.firstOrNull { it in SchoolClass.GRADE_LEVELS }
        return if (isGeneralSubject) {
            val grades = orderedGradeLevels()
            if (parsedGrade == null || grades.isEmpty()) true else parsedGrade in grades
        } else if (targetClassNames.isNotEmpty()) {
            targetClassNames.any { clsName ->
                val upperCls = clsName.trim().uppercase()
                upperCls == cleanedRaw ||
                    (tokens.size >= 2 && tokens.all { tok -> upperCls.split(" ").contains(tok) })
            }
        } else {
            true
        }
    }
}

enum class PersonnelType(val code: String, val displayName: String) {
    GURU("GURU", "Guru"),
    STAFF("STAFF", "Staff");

    companion object {
        fun fromCode(code: String?): PersonnelType =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: GURU
    }
}

@IgnoreExtraProperties
data class SchoolPersonnel(
    @DocumentId val id: String = "",
    val type: String = PersonnelType.GURU.code,
    val name: String = "",
    val nip: String = "",
    val subjectIds: List<String> = emptyList(),
    val subjectNames: List<String> = emptyList(),
    val homeroomClassId: String = "",
    val homeroomClassName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val personnelType: PersonnelType
        get() = PersonnelType.fromCode(type)

    val isTeacher: Boolean
        get() = personnelType == PersonnelType.GURU

    val isStaff: Boolean
        get() = personnelType == PersonnelType.STAFF
}
