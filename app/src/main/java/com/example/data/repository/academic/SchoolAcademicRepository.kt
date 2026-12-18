package com.example.data.repository.academic

import android.content.Context
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolClassLetter
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.shared.SchoolSubjectCode
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import com.example.data.repository.shared.FirestoreProvider

/**
 * Facade repository akademik sekolah yang mendelegasikan operasi ke sub-repository terfokus
 * (<200 baris) tanpa business logic campuran.
 */
class SchoolAcademicRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val majorClassRepo = AcademicMajorClassRepository(db)
    private val subjectRepo = AcademicSubjectRepository(db)

    companion object {
        val DEFAULT_MAJORS = listOf(
            SchoolMajor(id = "major_tkj", code = "TKJ", name = "Teknik Komputer dan Jaringan", description = "Kompetensi keahlian jaringan komputer, server, & infrastruktur TIK"),
            SchoolMajor(id = "major_tkr", code = "TKR", name = "Teknik Kendaraan Ringan", description = "Kompetensi keahlian otomotif & pemeliharaan kendaraan ringan"),
            SchoolMajor(id = "major_toi", code = "TOI", name = "Teknik Otomasi Industri", description = "Kompetensi keahlian sistem kontrol otomatis & kelistrikan industri"),
            SchoolMajor(id = "major_animasi", code = "ANIMASI", name = "Animasi", description = "Kompetensi keahlian desain visual, pemodelan 3D, dan produksi animasi")
        )

        val DEFAULT_CLASS_LETTERS = listOf(
            SchoolClassLetter(id = "A", letter = "A", order = 1, description = "Paralel / Rombel A"),
            SchoolClassLetter(id = "B", letter = "B", order = 2, description = "Paralel / Rombel B"),
            SchoolClassLetter(id = "C", letter = "C", order = 3, description = "Paralel / Rombel C")
        )

        fun sortMajors(items: List<SchoolMajor>): List<SchoolMajor> {
            val preferred = listOf("TKJ", "TKR", "TOI", "ANIMASI")
            return items.sortedWith(
                compareBy<SchoolMajor>(
                    { major -> preferred.indexOf(major.code.trim().uppercase()).let { if (it >= 0) it else preferred.size } },
                    { it.code.trim().uppercase() }
                )
            )
        }

        fun sortClassLetters(items: List<SchoolClassLetter>): List<SchoolClassLetter> =
            items.sortedWith(compareBy<SchoolClassLetter>({ it.order }, { it.letter.trim().uppercase() }))

        fun sortClasses(items: List<SchoolClass>): List<SchoolClass> {
            return items.sortedWith(
                compareBy<SchoolClass>(
                    { SchoolClass.gradeOrder(it.gradeLevel) },
                    { it.majorCode.trim().uppercase() },
                    { SchoolClassLetter.defaultOrderFor(it.section) },
                    { it.section.trim().uppercase() },
                    { it.name.trim().uppercase() }
                )
            )
        }

        fun sortSubjectCodes(items: List<SchoolSubjectCode>): List<SchoolSubjectCode> =
            items.sortedWith(compareBy<SchoolSubjectCode>({ it.code.trim().uppercase() }, { it.description.trim().lowercase() }))

        fun sortSubjects(items: List<SchoolSubject>): List<SchoolSubject> =
            items.sortedWith(compareBy<SchoolSubject>({ it.name.trim().lowercase() }, { it.code.trim().uppercase() }, { it.classScopeLabel().lowercase() }))
    }

    // Majors
    fun observeMajors(): Flow<List<SchoolMajor>> = majorClassRepo.observeMajors()
    suspend fun getMajorsOnce(): List<SchoolMajor> = majorClassRepo.getMajorsOnce()
    suspend fun addMajor(code: String, name: String, description: String, logoBase64: String = ""): Result<String> =
        majorClassRepo.addMajor(code, name, description, logoBase64)
    suspend fun updateMajor(majorId: String, code: String, name: String, description: String, logoBase64: String? = null): Result<Unit> =
        majorClassRepo.updateMajor(majorId, code, name, description, logoBase64)
    suspend fun deleteMajor(majorId: String): Result<Unit> = majorClassRepo.deleteMajor(majorId)

    // Class Letters
    fun observeClassLetters(): Flow<List<SchoolClassLetter>> = majorClassRepo.observeClassLetters()
    suspend fun getClassLettersOnce(): List<SchoolClassLetter> = majorClassRepo.getClassLettersOnce()
    suspend fun addClassLetter(letter: String, order: Int? = null, description: String = ""): Result<String> = majorClassRepo.addClassLetter(letter, order, description)
    suspend fun updateClassLetter(letterId: String, order: Int, description: String): Result<Unit> = majorClassRepo.updateClassLetter(letterId, order, description)
    suspend fun deleteClassLetter(letterId: String): Result<Unit> = majorClassRepo.deleteClassLetter(letterId)

    // Classes
    fun observeClasses(): Flow<List<SchoolClass>> = majorClassRepo.observeClasses()
    suspend fun getClassesOnce(): List<SchoolClass> = majorClassRepo.getClassesOnce()
    suspend fun addClass(gradeLevel: String, majorId: String, section: String): Result<String> = majorClassRepo.addClass(gradeLevel, majorId, section)
    suspend fun updateClass(classId: String, gradeLevel: String, majorId: String, section: String): Result<Unit> = majorClassRepo.updateClass(classId, gradeLevel, majorId, section)
    suspend fun deleteClass(classId: String): Result<Unit> = majorClassRepo.deleteClass(classId)
    suspend fun generateStandardClassesForMajor(majorId: String): Result<Int> = majorClassRepo.generateStandardClassesForMajor(majorId)

    // Subject Codes
    fun observeSubjectCodes(): Flow<List<SchoolSubjectCode>> = subjectRepo.observeSubjectCodes()
    suspend fun getSubjectCodesOnce(): List<SchoolSubjectCode> = subjectRepo.getSubjectCodesOnce()
    suspend fun addSubjectCode(code: String, description: String): Result<String> = subjectRepo.addSubjectCode(code, description)
    suspend fun updateSubjectCode(subjectCodeId: String, code: String, description: String): Result<Unit> = subjectRepo.updateSubjectCode(subjectCodeId, code, description)
    suspend fun deleteSubjectCode(subjectCodeId: String): Result<Unit> = subjectRepo.deleteSubjectCode(subjectCodeId)

    // Subjects
    fun observeSubjects(): Flow<List<SchoolSubject>> = subjectRepo.observeSubjects()
    suspend fun getSubjectsOnce(): List<SchoolSubject> = subjectRepo.getSubjectsOnce()
    suspend fun addSubject(
        subjectCodeId: String,
        name: String,
        description: String = "",
        isGeneralSubject: Boolean,
        targetGradeLevels: List<String>,
        targetClassIds: List<String>
    ): Result<String> = subjectRepo.addSubject(subjectCodeId, name, description, isGeneralSubject, targetGradeLevels, targetClassIds)

    suspend fun updateSubject(
        subjectId: String,
        subjectCodeId: String,
        name: String,
        description: String = "",
        isGeneralSubject: Boolean,
        targetGradeLevels: List<String>,
        targetClassIds: List<String>
    ): Result<Unit> = subjectRepo.updateSubject(subjectId, subjectCodeId, name, description, isGeneralSubject, targetGradeLevels, targetClassIds)

    suspend fun deleteSubject(subjectId: String): Result<Unit> = subjectRepo.deleteSubject(subjectId)

    // Seeding
    suspend fun seedInitialMajorsAndClassesIfEmpty(): Result<Unit> = AcademicSeedHelper.seedInitialMajorsAndClassesIfEmpty(db)
}
