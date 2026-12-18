package com.example.data.repository.academic

import android.util.Log
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolClassLetter
import com.example.data.model.shared.SchoolMajor
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

object AcademicSeedHelper {

    suspend fun seedInitialMajorsAndClassesIfEmpty(db: FirebaseFirestore): Result<Unit> {
        val majorsCollection = db.collection("school_majors")
        val classLettersCollection = db.collection("school_class_letters")
        val classesCollection = db.collection("school_classes")
        val appStateDoc = db.collection("system_config").document("app_state")

        return try {
            val stateSnap = runCatching { appStateDoc.get(Source.SERVER).await() }.getOrNull()
            val alreadySeededLetters = stateSnap?.getBoolean("isLettersSeeded") == true
            val alreadySeededMajors = stateSnap?.getBoolean("isMajorsSeeded") == true
            val alreadySeededClasses = stateSnap?.getBoolean("isClassesSeeded") == true
            if (alreadySeededLetters && alreadySeededMajors && alreadySeededClasses) {
                return Result.success(Unit)
            }

            if (!alreadySeededLetters) {
                val existingLetters = classLettersCollection.limit(1).get(Source.SERVER).await()
                if (existingLetters.isEmpty) {
                    val batch = db.batch()
                    for (letter in SchoolAcademicRepository.DEFAULT_CLASS_LETTERS) {
                        batch.set(
                            classLettersCollection.document(letter.id),
                            mapOf(
                                "letter" to letter.letter,
                                "order" to letter.order,
                                "description" to letter.description,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            }

            if (!alreadySeededMajors) {
                val existingMajors = majorsCollection.limit(1).get(Source.SERVER).await()
                if (existingMajors.isEmpty) {
                    val batch = db.batch()
                    for (major in SchoolAcademicRepository.DEFAULT_MAJORS) {
                        batch.set(
                            majorsCollection.document(major.id),
                            mapOf(
                                "code" to major.code,
                                "name" to major.name,
                                "description" to major.description,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            }

            if (!alreadySeededClasses) {
                val existingClasses = classesCollection.limit(1).get(Source.SERVER).await()
                if (existingClasses.isEmpty) {
                    val majors = majorsCollection.get(Source.SERVER).await().toObjects(SchoolMajor::class.java)
                    val letters = SchoolAcademicRepository.sortClassLetters(
                        classLettersCollection.get(Source.SERVER).await().toObjects(SchoolClassLetter::class.java)
                    ).map { SchoolClassLetter.normalize(it.letter) }.ifEmpty { SchoolClass.DEFAULT_SECTIONS }
                    val batch = db.batch()
                    for (major in majors) {
                        for (grade in SchoolClass.GRADE_LEVELS) {
                            for (section in letters) {
                                val className = SchoolClass.formatClassName(grade, major.code, section)
                                val docId = "cls_${grade.lowercase()}_${major.code.lowercase()}_${section.lowercase()}"
                                batch.set(
                                    classesCollection.document(docId),
                                    mapOf(
                                        "name" to className,
                                        "gradeLevel" to grade,
                                        "majorId" to major.id,
                                        "majorCode" to major.code.trim().uppercase(),
                                        "section" to section,
                                        "createdAt" to FieldValue.serverTimestamp(),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }
                    }
                    batch.commit().await()
                }
            }

            appStateDoc.set(
                mapOf(
                    "isLettersSeeded" to true,
                    "isMajorsSeeded" to true,
                    "isClassesSeeded" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicSeedHelper", "Gagal inisialisasi awal jurusan, letter, dan kelas", e)
            Result.failure(e)
        }
    }
}
