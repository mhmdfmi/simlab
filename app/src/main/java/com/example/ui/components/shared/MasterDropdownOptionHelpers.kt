package com.example.ui.components.shared

import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings

fun buildPersonnelDropdownOptions(
    schoolPersonnel: List<SchoolPersonnel>,
    lang: AppLanguage = AppLanguage.INDONESIAN
): List<DropdownOptionItem> {
    return schoolPersonnel.map { person ->
        val sub = if (person.isTeacher) {
            val mapel = person.subjectNames.joinToString(", ")
            val teacherLabel = SimlabStrings.pick(lang, "Guru", "Teacher")
            if (person.homeroomClassName.isNotBlank()) {
                val homeroom = SimlabStrings.pick(lang, "Wali", "Homeroom")
                "$teacherLabel • $homeroom ${person.homeroomClassName}"
            } else {
                "$teacherLabel • $mapel"
            }
        } else {
            SimlabStrings.pick(lang, "Staf", "Staff")
        }
        DropdownOptionItem(value = person.name, label = person.name, subtitle = sub)
    }
}

fun buildClassMajorDropdownOptions(
    schoolClasses: List<SchoolClass>,
    schoolMajors: List<SchoolMajor>,
    lang: AppLanguage = AppLanguage.INDONESIAN
): List<DropdownOptionItem> {
    val classLabel = SimlabStrings.pick(lang, "Kelas", "Class")
    val majorLabel = SimlabStrings.pick(lang, "Jurusan", "Major")
    val allClassesMajor = SimlabStrings.pick(lang, "Semua Kelas Jurusan", "All Classes in Major")
    return schoolClasses.map { cls ->
        DropdownOptionItem(
            value = cls.name,
            label = cls.name,
            subtitle = "$classLabel • $majorLabel ${cls.majorCode}"
        )
    } + schoolMajors.map { major ->
        DropdownOptionItem(
            value = "Jurusan ${major.code}",
            label = "$majorLabel ${major.code} (${major.name})",
            subtitle = "$allClassesMajor ${major.code}"
        )
    }
}
