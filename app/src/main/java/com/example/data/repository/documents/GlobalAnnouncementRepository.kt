package com.example.data.repository.documents

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.AnnouncementPriority
import com.example.data.model.inventory.AnnouncementScope
import com.example.data.model.inventory.GlobalAnnouncement
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider

class GlobalAnnouncementRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection("global_announcements")

    /**
     * For regular active users: Firestore Rules allow reading docs where isActive == true.
     */
    fun observeActiveAnnouncements(): Flow<List<GlobalAnnouncement>> {
        return collection.whereEqualTo("isActive", true).snapshots()
            .map { snap ->
                snap.toObjects(GlobalAnnouncement::class.java)
                    .distinctBy { it.id }
                    .sortedWith(
                        compareByDescending<GlobalAnnouncement> { it.isPinned }
                            .thenByDescending { it.priority == AnnouncementPriority.URGENT.code }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    )
            }
            .catch { error ->
                Log.w("AnnouncementRepo", "Failed observing active announcements: ${error.message}")
                emit(emptyList())
            }
    }

    /**
     * For Permanent Creator Web: observes both active & inactive announcements.
     */
    fun observeAllAnnouncements(): Flow<List<GlobalAnnouncement>> {
        return collection.snapshots()
            .map { snap ->
                snap.toObjects(GlobalAnnouncement::class.java)
                    .distinctBy { it.id }
                    .sortedWith(
                        compareByDescending<GlobalAnnouncement> { it.isActive }
                            .thenByDescending { it.isPinned }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    )
            }
            .catch { error ->
                Log.w("AnnouncementRepo", "Failed observing all announcements: ${error.message}")
                emit(emptyList())
            }
    }

    suspend fun saveAnnouncement(item: GlobalAnnouncement): Result<String> {
        return try {
            require(item.title.trim().isNotBlank()) { "Judul pengumuman wajib diisi." }
            require(item.message.trim().isNotBlank()) { "Isi pesan pengumuman wajib diisi." }

            val normalized = item.copy(
                title = item.title.trim(),
                message = item.message.trim(),
                priority = AnnouncementPriority.fromCode(item.priority).code,
                targetScope = AnnouncementScope.fromCode(item.targetScope).code,
                targetId = item.targetId.trim(),
                targetLabel = item.targetLabel.trim()
            )
            if (normalized.id.isBlank()) {
                val ref = collection.document()
                ref.set(normalized.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp())).await()
                Result.success(ref.id)
            } else {
                val updates = normalized.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp()).toMutableMap()
                updates.remove("createdAt")
                collection.document(normalized.id).set(updates, SetOptions.merge()).await()
                Result.success(normalized.id)
            }
        } catch (e: Exception) {
            Log.e("AnnouncementRepo", "Failed saving announcement", e)
            Result.failure(e)
        }
    }

    suspend fun toggleActive(id: String, active: Boolean): Result<Unit> {
        return try {
            require(id.isNotBlank())
            collection.document(id).update(
                mapOf(
                    "isActive" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AnnouncementRepo", "Failed toggling announcement active state", e)
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(id: String): Result<Unit> {
        return try {
            require(id.isNotBlank())
            collection.document(id).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AnnouncementRepo", "Failed deleting announcement", e)
            Result.failure(e)
        }
    }
}
