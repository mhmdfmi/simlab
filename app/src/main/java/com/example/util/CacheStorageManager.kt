package com.example.util

import android.content.Context
import android.os.Environment
import com.example.BuildConfig
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.CloudSyncStatus
import com.example.ui.theme.SimlabStrings
import java.io.File

data class StorageBucketInfo(
    val id: String,
    val titleId: String,
    val titleEn: String,
    val descriptionId: String,
    val descriptionEn: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val isClearable: Boolean = true
) {
    fun localizedTitle(lang: AppLanguage): String = SimlabStrings.pick(lang, titleId, titleEn)
    fun localizedDescription(lang: AppLanguage): String = SimlabStrings.pick(lang, descriptionId, descriptionEn)
}

data class StorageScanSummary(
    val buckets: List<StorageBucketInfo> = emptyList(),
    val protectedOfflineDataBytes: Long = 0L,
    val scannedAtMs: Long = System.currentTimeMillis()
) {
    val totalClearableBytes: Long
        get() = buckets.filter { it.isClearable }.sumOf { it.sizeBytes }
}

/**
 * Inspects and selectively clears disposable local caches defined in `res/xml/file_paths.xml`
 * without touching Firestore's persistent offline write queue or user preferences.
 */
object CacheStorageManager {

    const val BUCKET_REPORTS = "reports"
    const val BUCKET_QR_LABELS = "qr_labels"
    const val BUCKET_CAMERA_DOCS = "camera_docs"
    const val BUCKET_APK_UPDATE = "apk_updates"

    fun scan(context: Context): StorageScanSummary {
        val appCtx = context.applicationContext
        val cacheReportsDir = File(appCtx.cacheDir, "reports")
        val filesReportsDir = File(appCtx.filesDir, "reports")
        val qrLabelsDir = File(appCtx.cacheDir, "qr_labels")
        val cameraDir = File(appCtx.cacheDir, "camera")
        val documentsDir = File(appCtx.cacheDir, "documents")
        val downloadsDir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val updateApkFile = downloadsDir?.let { File(it, AppUpdater.UPDATE_APK_FILE_NAME) }
        val updateApkPart = downloadsDir?.let { File(it, "${AppUpdater.UPDATE_APK_FILE_NAME}.part") }

        val (reportBytes, reportCount) = sumMetrics(cacheReportsDir, filesReportsDir)
        val (qrBytes, qrCount) = sumMetrics(qrLabelsDir)
        val (camDocBytes, camDocCount) = sumMetrics(cameraDir, documentsDir)
        val (apkBytes, apkCount) = sumMetrics(updateApkFile, updateApkPart)

        // Protected offline store (DataStore + SQLite/Firestore) measured read-only for transparency
        val datastoreDir = File(appCtx.filesDir, "datastore")
        val dbDir = appCtx.getDatabasePath("firestore").parentFile
        val (protectedBytes, _) = sumMetrics(datastoreDir, dbDir)

        val buckets = listOf(
            StorageBucketInfo(
                id = BUCKET_REPORTS,
                titleId = "Cache Laporan & Ekspor PDF/CSV",
                titleEn = "Report & PDF/CSV Export Cache",
                descriptionId = "Berkas hasil ekspor laporan sementara di folder cache & files/reports.",
                descriptionEn = "Temporary exported report files stored in cache & files/reports.",
                sizeBytes = reportBytes,
                fileCount = reportCount
            ),
            StorageBucketInfo(
                id = BUCKET_QR_LABELS,
                titleId = "Cache Label QR",
                titleEn = "QR Label Render Cache",
                descriptionId = "Gambar label QR sementara sebelum pencetakan PDF.",
                descriptionEn = "Temporary QR label images generated prior to PDF printing.",
                sizeBytes = qrBytes,
                fileCount = qrCount
            ),
            StorageBucketInfo(
                id = BUCKET_CAMERA_DOCS,
                titleId = "Cache Foto Bukti & Pratinjau Dokumen",
                titleEn = "Photo Proof & Document Preview Cache",
                descriptionId = "Berkas kamera sementara dan pratinjau SOP PDF yang pernah dibuka.",
                descriptionEn = "Temporary camera files and previously opened SOP PDF previews.",
                sizeBytes = camDocBytes,
                fileCount = camDocCount
            ),
            StorageBucketInfo(
                id = BUCKET_APK_UPDATE,
                titleId = "Installer Pembaruan APK",
                titleEn = "APK Update Installer",
                descriptionId = "Berkas unduhan installer simlab-update.apk yang sudah tidak terpakai.",
                descriptionEn = "Downloaded simlab-update.apk installer package.",
                sizeBytes = apkBytes,
                fileCount = apkCount
            )
        )

        return StorageScanSummary(
            buckets = buckets,
            protectedOfflineDataBytes = protectedBytes,
            scannedAtMs = System.currentTimeMillis()
        )
    }

    fun clearBucket(context: Context, bucketId: String): Long {
        val appCtx = context.applicationContext
        return when (bucketId) {
            BUCKET_REPORTS -> deleteContents(File(appCtx.cacheDir, "reports")) +
                deleteContents(File(appCtx.filesDir, "reports"))
            BUCKET_QR_LABELS -> deleteContents(File(appCtx.cacheDir, "qr_labels"))
            BUCKET_CAMERA_DOCS -> deleteContents(File(appCtx.cacheDir, "camera")) +
                deleteContents(File(appCtx.cacheDir, "documents"))
            BUCKET_APK_UPDATE -> {
                val downloadsDir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                if (downloadsDir != null) {
                    deleteFileOnly(File(downloadsDir, AppUpdater.UPDATE_APK_FILE_NAME)) +
                        deleteFileOnly(File(downloadsDir, "${AppUpdater.UPDATE_APK_FILE_NAME}.part"))
                } else {
                    0L
                }
            }
            else -> 0L
        }
    }

    fun clearAllDisposableCaches(context: Context): Long {
        return listOf(
            BUCKET_REPORTS,
            BUCKET_QR_LABELS,
            BUCKET_CAMERA_DOCS,
            BUCKET_APK_UPDATE
        ).sumOf { clearBucket(context, it) }
    }

    /**
     * Clears sensitive temporary session files (document previews, camera captures,
     * pending uploads, and exported reports) on sign-out or extended PIN lock,
     * without touching persistent DataStore preferences (`filesDir/datastore`).
     */
    fun clearSessionTemporaryCaches(context: Context): Long {
        val appCtx = context.applicationContext
        return clearSessionTemporaryCaches(appCtx.cacheDir, appCtx.filesDir)
    }

    fun clearSessionTemporaryCaches(cacheDir: File, filesDir: File): Long {
        val cacheTargets = listOf(
            File(cacheDir, "documents"),
            File(cacheDir, "camera"),
            File(cacheDir, "pending_uploads"),
            File(cacheDir, "reports")
        )
        val fileTargets = listOf(
            File(filesDir, "reports")
        )
        return (cacheTargets + fileTargets).sumOf { deleteContents(it) }
    }

    fun buildDiagnosticsText(
        summary: StorageScanSummary,
        cloudStatus: CloudSyncStatus,
        language: AppLanguage
    ): String {
        val stateLabel = cloudStatus.state.name
        val totalClearable = AppUpdater.formatByteSize(summary.totalClearableBytes)
        val offlineDb = AppUpdater.formatByteSize(summary.protectedOfflineDataBytes)
        return buildString {
            appendLine("=== SIMLAB Storage & Cloud Sync Diagnostics ===")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
            appendLine("Network Online: ${cloudStatus.isNetworkOnline}")
            appendLine("Cloud Sync State: $stateLabel")
            appendLine("Serving From Cache: ${cloudStatus.isServingFromCache}")
            appendLine("Pending Writes: ${cloudStatus.hasPendingWrites} (queued=${cloudStatus.pendingWriteCountEstimate})")
            appendLine("Last Server Sync Ms: ${cloudStatus.lastServerSyncAtMs}")
            appendLine("Auth Retry Halted: ${cloudStatus.heartbeatAuthHalted}")
            if (cloudStatus.errorCode.isNotBlank() || cloudStatus.errorCategory.name != "NONE") {
                appendLine("Error Category: ${cloudStatus.errorCategory.name}")
                appendLine("Error Code: ${cloudStatus.errorCode.ifBlank { "UNKNOWN" }}")
                if (cloudStatus.errorSourceKey.isNotBlank()) {
                    appendLine("Error Source: ${cloudStatus.errorSourceKey}")
                }
                if (cloudStatus.errorOperation.isNotBlank()) {
                    appendLine("Error Operation: ${cloudStatus.errorOperation}")
                }
                if (cloudStatus.errorDocumentPath.isNotBlank()) {
                    appendLine("Error Document Path: ${cloudStatus.errorDocumentPath}")
                }
            }
            if (cloudStatus.lastError.isNotBlank()) {
                appendLine("Last Sync Error: ${cloudStatus.lastError}")
            }
            appendLine("Protected Offline DB & Prefs: $offlineDb")
            appendLine("Clearable Cache Total: $totalClearable")
            summary.buckets.forEach { bucket ->
                appendLine("- ${bucket.localizedTitle(language)}: ${AppUpdater.formatByteSize(bucket.sizeBytes)} (${bucket.fileCount} files)")
            }
        }
    }

    private fun sumMetrics(vararg targets: File?): Pair<Long, Int> {
        var bytes = 0L
        var count = 0
        targets.filterNotNull().forEach { root ->
            val (b, c) = measureFileTree(root)
            bytes += b
            count += c
        }
        return bytes to count
    }

    private fun measureFileTree(file: File): Pair<Long, Int> {
        if (!file.exists()) return 0L to 0
        if (file.isFile) return file.length() to 1
        var bytes = 0L
        var count = 0
        file.listFiles()?.forEach { child ->
            val (b, c) = measureFileTree(child)
            bytes += b
            count += c
        }
        return bytes to count
    }

    private fun deleteContents(dir: File): Long {
        if (!dir.exists()) return 0L
        var freed = 0L
        dir.listFiles()?.forEach { child ->
            freed += if (child.isDirectory) {
                deleteRecursive(child)
            } else {
                deleteFileOnly(child)
            }
        }
        return freed
    }

    private fun deleteRecursive(file: File): Long {
        if (!file.exists()) return 0L
        var freed = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                freed += deleteRecursive(child)
            }
        } else {
            freed += file.length()
        }
        runCatching { file.delete() }
        return freed
    }

    private fun deleteFileOnly(file: File): Long {
        if (!file.exists() || !file.isFile) return 0L
        val len = file.length()
        return if (runCatching { file.delete() }.getOrDefault(false)) len else 0L
    }
}
