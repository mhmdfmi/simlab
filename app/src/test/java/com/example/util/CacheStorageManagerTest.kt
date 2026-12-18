package com.example.util

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.shared.SyncErrorCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CacheStorageManagerTest {

    @Test
    fun `scan and selective clearing removes disposable caches while preserving protected offline stores`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val reportsFile = File(File(context.cacheDir, "reports").apply { mkdirs() }, "laporan.pdf")
        reportsFile.writeBytes(ByteArray(120) { 1 })

        val qrFile = File(File(context.cacheDir, "qr_labels").apply { mkdirs() }, "label.png")
        qrFile.writeBytes(ByteArray(80) { 2 })

        val camFile = File(File(context.cacheDir, "camera").apply { mkdirs() }, "photo.jpg")
        camFile.writeBytes(ByteArray(60) { 3 })

        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.apply { mkdirs() }
        val apkFile = downloadsDir?.let { File(it, AppUpdater.UPDATE_APK_FILE_NAME) }
        apkFile?.writeBytes(ByteArray(200) { 4 })

        val datastoreFile = File(File(context.filesDir, "datastore").apply { mkdirs() }, "simlab_app_prefs.preferences_pb")
        datastoreFile.writeBytes(ByteArray(64) { 9 })

        val firestoreDbFile = context.getDatabasePath("firestore").apply { parentFile?.mkdirs() }
        firestoreDbFile.writeBytes(ByteArray(128) { 8 })

        val summary = CacheStorageManager.scan(context)
        val qrBucket = summary.buckets.first { it.id == CacheStorageManager.BUCKET_QR_LABELS }
        val reportsBucket = summary.buckets.first { it.id == CacheStorageManager.BUCKET_REPORTS }
        assertEquals(80L, qrBucket.sizeBytes)
        assertEquals(120L, reportsBucket.sizeBytes)
        assertTrue(summary.protectedOfflineDataBytes >= 192L)

        val expectedClearable = 120L + 80L + 60L + (if (apkFile != null) 200L else 0L)
        assertEquals(expectedClearable, summary.totalClearableBytes)

        // Clear only QR bucket
        val freedQr = CacheStorageManager.clearBucket(context, CacheStorageManager.BUCKET_QR_LABELS)
        assertEquals(80L, freedQr)
        assertFalse(qrFile.exists())
        assertTrue(reportsFile.exists())

        // Clear remaining disposable caches
        CacheStorageManager.clearAllDisposableCaches(context)
        assertFalse(reportsFile.exists())
        assertFalse(camFile.exists())
        if (apkFile != null) {
            assertFalse(apkFile.exists())
        }

        // Protected DataStore and Firestore SQLite stores must remain intact
        assertTrue(datastoreFile.exists())
        assertTrue(firestoreDbFile.exists())

        val afterScan = CacheStorageManager.scan(context)
        assertEquals(0L, afterScan.totalClearableBytes)
    }

    @Test
    fun `clearSessionTemporaryCaches removes temporary session files while preserving datastore and firestore db`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val docPreview = File(File(context.cacheDir, "documents").apply { mkdirs() }, "preview_doc1_sop.pdf")
        docPreview.writeBytes(ByteArray(150) { 1 })

        val camFile = File(File(context.cacheDir, "camera").apply { mkdirs() }, "capture_1.jpg")
        camFile.writeBytes(ByteArray(90) { 2 })

        val pendingUpload = File(File(context.cacheDir, "pending_uploads").apply { mkdirs() }, "upload_part.bin")
        pendingUpload.writeBytes(ByteArray(110) { 3 })

        val cacheReport = File(File(context.cacheDir, "reports").apply { mkdirs() }, "temp_export.csv")
        cacheReport.writeBytes(ByteArray(70) { 4 })

        val filesReport = File(File(context.filesDir, "reports").apply { mkdirs() }, "report_print.pdf")
        filesReport.writeBytes(ByteArray(130) { 5 })

        val datastoreFile = File(File(context.filesDir, "datastore").apply { mkdirs() }, "simlab_app_prefs.preferences_pb")
        datastoreFile.writeBytes(ByteArray(64) { 9 })

        val firestoreDbFile = context.getDatabasePath("firestore").apply { parentFile?.mkdirs() }
        firestoreDbFile.writeBytes(ByteArray(128) { 8 })

        val freed = CacheStorageManager.clearSessionTemporaryCaches(context)
        assertTrue(freed >= 550L)

        assertFalse(docPreview.exists())
        assertFalse(camFile.exists())
        assertFalse(pendingUpload.exists())
        assertFalse(cacheReport.exists())
        assertFalse(filesReport.exists())

        assertTrue(datastoreFile.exists())
        assertTrue(firestoreDbFile.exists())
    }

    @Test
    fun `buildDiagnosticsText includes structured error code, category, source, operation, path, and auth halt flag`() {
        val summary = StorageScanSummary(
            buckets = emptyList(),
            protectedOfflineDataBytes = 1024L
        )
        val cloudStatus = CloudSyncStatus(
            isNetworkOnline = true,
            isServingFromCache = false,
            lastError = "Missing or insufficient permissions.",
            errorCode = "PERMISSION_DENIED",
            errorCategory = SyncErrorCategory.PERMISSION_DENIED,
            errorOperation = "GET",
            errorDocumentPath = "system_config/app_state",
            errorSourceKey = "CloudSyncWorker",
            heartbeatAuthHalted = true
        )

        val text = CacheStorageManager.buildDiagnosticsText(summary, cloudStatus, AppLanguage.INDONESIAN)
        assertTrue(text.contains("Error Category: PERMISSION_DENIED"))
        assertTrue(text.contains("Error Code: PERMISSION_DENIED"))
        assertTrue(text.contains("Error Source: CloudSyncWorker"))
        assertTrue(text.contains("Error Operation: GET"))
        assertTrue(text.contains("Error Document Path: system_config/app_state"))
        assertTrue(text.contains("Auth Retry Halted: true"))
    }
}
