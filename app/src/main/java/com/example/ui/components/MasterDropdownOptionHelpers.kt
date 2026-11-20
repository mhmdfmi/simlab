package com.example.ui.components

import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel

fun buildPersonnelDropdownOptions(schoolPersonnel: List<SchoolPersonnel>): List<DropdownOptionItem> {
    return schoolPersonnel.map { person ->
        val sub = if (person.isTeacher) {
            val mapel = person.subjectNames.joinToString(", ")
            if (person.homeroomClassName.isNotBlank()) "Guru • Wali ${person.homeroomClassName}" else "Guru • $mapel"
        } else {
            "Staff"
        }
        DropdownOptionItem(value = person.name, label = person.name, subtitle = sub)
    }
}

fun buildClassMajorDropdownOptions(
    schoolClasses: List<SchoolClass>,
    schoolMajors: List<SchoolMajor>
): List<DropdownOptionItem> {
    return schoolClasses.map { cls ->
        DropdownOptionItem(
            value = cls.name,
            label = cls.name,
            subtitle = "Kelas • Jurusan ${cls.majorCode}"
        )
    } + schoolMajors.map { major ->
        DropdownOptionItem(
            value = "Jurusan ${major.code}",
            label = "Jurusan ${major.code} (${major.name})",
            subtitle = "Semua Kelas Jurusan ${major.code}"
        )
    }
}
