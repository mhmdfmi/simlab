package com.example.data.repository.documents

import android.util.Log
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Helper database untuk inisialisasi folder baseline, kebijakan upload,
 * dan migrasi field legacy folderId dokumen.
 */
object DocumentFolderSeedHelper {

    suspend fun seedDefaultFoldersAndPolicyIfEmpty(
        db: FirebaseFirestore,
        actorId: String,
        actorName: String
    ) {
        val foldersCollection = db.collection("document_folders")
        val policyDoc = db.collection("system_config").document("document_policy")
        val appStateDoc = db.collection("system_config").document("app_state")

        try {
            val stateSnap = try {
                appStateDoc.get(Source.SERVER).await()
            } catch (_: Exception) {
                null
            }

            val policySnap = try {
                policyDoc.get(Source.SERVER).await()
            } catch (_: Exception) {
                null
            }
            if (policySnap != null && !policySnap.exists()) {
                policyDoc.set(
                    mapOf(
                        "allowedExtensions" to DocumentUploadPolicy.DEFAULT_ALLOWED_EXTENSIONS,
                        "maxFileSizeMb" to DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB,
                        "updatedBy" to actorId,
                        "updatedByName" to actorName.ifBlank { "Creator Web" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }

            if (stateSnap?.getBoolean("isDocFoldersSeeded") != true) {
                val existingFolders = try {
                    foldersCollection.limit(1).get(Source.SERVER).await()
                } catch (_: Exception) {
                    null
                }
                if (existingFolders != null && existingFolders.isEmpty) {
                    val defaults = listOf(
                        Triple(
                            "folder_sop_umum",
                            "SOP & Tata Tertib",
                            Pair(
                                "Folder dokumen standar operasional prosedur & tata tertib lab bersama",
                                listOf("creator_web", "kaprog", "kepala_lab_tik", "staf_lab")
                            )
                        ),
                        Triple(
                            "folder_pengelola_lab",
                            "Arsip Pengelola Lab",
                            Pair(
                                "Dokumen administrasi berita acara & panduan untuk Kaprog dan Kepala Lab",
                                listOf("creator_web", "kaprog", "kepala_lab_tik")
                            )
                        ),
                        Triple(
                            "folder_creator_khusus",
                            "Dokumen Rahasia Creator",
                            Pair(
                                "Folder khusus arsip sensitif yang hanya dapat dibuka Creator Web",
                                listOf("creator_web")
                            )
                        )
                    )
                    val batch = db.batch()
                    for ((id, name, meta) in defaults) {
                        val (desc, roles) = meta
                        batch.set(
                            foldersCollection.document(id),
                            mapOf(
                                "name" to name,
                                "description" to desc,
                                "labId" to "ALL",
                                "majorId" to Lab.SHARED_MAJOR_ID,
                                "majorCode" to Lab.SHARED_MAJOR_CODE,
                                "scopeType" to LabBooking.SCOPE_SHARED_GLOBAL,
                                "category" to DocumentFolder.CATEGORY_ALL,
                                "parentFolderId" to "",
                                "parentFolderName" to "",
                                "allowedRoles" to roles,
                                "allowedUserIds" to emptyList<String>(),
                                "accessKeys" to DocumentFolder.buildAccessKeys(
                                    labId = "ALL",
                                    allowedRoles = roles,
                                    allowedUserIds = emptyList(),
                                    createdBy = actorId,
                                    majorId = Lab.SHARED_MAJOR_ID,
                                    scopeType = LabBooking.SCOPE_SHARED_GLOBAL
                                ),
                                "isSystemDefault" to true,
                                "createdBy" to actorId,
                                "createdByName" to actorName.ifBlank { "Creator Web" },
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
                runCatching {
                    appStateDoc.set(
                        mapOf(
                            "isDocFoldersSeeded" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }
        } catch (e: Exception) {
            Log.e("DocFolderSeedHelper", "Gagal inisialisasi folder & kebijakan dokumen", e)
        }
    }

    suspend fun migrateLegacyDocumentsFolderField(db: FirebaseFirestore) {
        val docsCollection = db.collection("documents")
        try {
            val allDocs = docsCollection.get().await().documents
            val missingFolderDocs = allDocs.filter { it.get("folderId") == null }
            if (missingFolderDocs.isEmpty()) return

            for (chunk in missingFolderDocs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { snap ->
                    batch.set(
                        snap.reference,
                        mapOf("folderId" to "", "folderName" to ""),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
            Log.d("DocFolderSeedHelper", "Migrasi field folderId selesai untuk ${missingFolderDocs.size} dokumen.")
        } catch (e: Exception) {
            Log.w("DocFolderSeedHelper", "Migrasi field folderId dilewati: ${e.message}")
        }
    }
}
