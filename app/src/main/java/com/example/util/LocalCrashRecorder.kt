package com.example.util

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashReportSummary(
    val exceptionSummary: String,
    val timestampText: String,
    val appVersionText: String,
    val androidVersionText: String,
    val fullReport: String
)

object LocalCrashRecorder {
    private const val CRASH_DIR_NAME = "crash"
    private const val CRASH_FILE_NAME = "last_crash.txt"

    @Volatile
    private var installed = false
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    fun crashFile(context: Context): File {
        val dir = File(context.filesDir, CRASH_DIR_NAME)
        return File(dir, CRASH_FILE_NAME)
    }

    @Synchronized
    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext ?: context
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                writeCrashReport(
                    file = crashFile(appContext),
                    threadName = thread.name,
                    throwable = throwable,
                    breadcrumbs = StartupBreadcrumbs.snapshotLines()
                )
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
        installed = true
        StartupBreadcrumbs.record("LocalCrashRecorder.installed")
    }

    fun writeCrashReport(
        file: File,
        threadName: String,
        throwable: Throwable,
        breadcrumbs: List<String> = StartupBreadcrumbs.snapshotLines(),
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val report = formatCrashReport(
            threadName = threadName,
            throwable = throwable,
            breadcrumbs = breadcrumbs,
            timestampMs = timestampMs
        )
        file.writeText(report, Charsets.UTF_8)
    }

    fun formatCrashReport(
        threadName: String,
        throwable: Throwable,
        breadcrumbs: List<String>,
        timestampMs: Long = System.currentTimeMillis(),
        appVersion: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        androidVersion: String = "Android ${Build.VERSION.RELEASE ?: "unknown"} (API ${Build.VERSION.SDK_INT}) - ${Build.MANUFACTURER ?: ""} ${Build.MODEL ?: ""}".trim()
    ): String {
        val timestampText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
            .format(Date(timestampMs))
        val stackWriter = StringWriter()
        throwable.printStackTrace(PrintWriter(stackWriter))
        val headline = buildString {
            append(throwable::class.java.name)
            val msg = throwable.message?.trim()
            if (!msg.isNullOrEmpty()) {
                append(": ").append(msg)
            }
        }

        return buildString {
            appendLine("=== SIMLAB CRASH REPORT ===")
            appendLine("Summary: $headline")
            appendLine("Timestamp: $timestampText")
            appendLine("AppVersion: $appVersion")
            appendLine("Package: ${BuildConfig.APPLICATION_ID}")
            appendLine("AndroidVersion: $androidVersion")
            appendLine("Thread: $threadName")
            appendLine()
            appendLine("--- Stack Trace ---")
            appendLine(stackWriter.toString().trimEnd())
            appendLine()
            appendLine("--- Startup Breadcrumbs (last ${breadcrumbs.size}) ---")
            if (breadcrumbs.isEmpty()) {
                appendLine("(none)")
            } else {
                breadcrumbs.forEach { appendLine(it) }
            }
        }
    }

    fun readLastCrash(context: Context): CrashReportSummary? {
        return runCatching {
            val file = crashFile(context)
            if (!file.exists()) return null
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) return null
            parseCrashSummary(text)
        }.getOrNull()
    }

    internal fun parseCrashSummary(fullReport: String): CrashReportSummary {
        val lines = fullReport.lineSequence().toList()
        fun findField(prefix: String): String =
            lines.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.trim().orEmpty()

        val summary = findField("Summary:").ifBlank {
            lines.firstOrNull { it.isNotBlank() && !it.startsWith("===") } ?: "Unexpected fatal error"
        }
        val timestamp = findField("Timestamp:")
        val appVersion = findField("AppVersion:")
        val androidVersion = findField("AndroidVersion:")
        return CrashReportSummary(
            exceptionSummary = summary,
            timestampText = timestamp,
            appVersionText = appVersion,
            androidVersionText = androidVersion,
            fullReport = fullReport
        )
    }

    fun clearLastCrash(context: Context): Boolean {
        return runCatching {
            val file = crashFile(context)
            if (file.exists()) file.delete() else true
        }.getOrDefault(false)
    }

    internal fun isDatabaseMovedOrReadOnlyReport(reportText: String): Boolean {
        if (reportText.isBlank()) return false
        return reportText.contains("SQLITE_READONLY_DBMOVED", ignoreCase = true) ||
            reportText.contains("SQLiteReadOnlyDatabaseException", ignoreCase = true)
    }

    internal fun findDatabaseMovedCrashStamp(context: Context): Long? {
        return runCatching {
            val file = crashFile(context)
            if (!file.exists()) return null
            val stamp = file.lastModified()
            if (stamp <= 0L) return null
            val text = file.readText(Charsets.UTF_8)
            if (isDatabaseMovedOrReadOnlyReport(text)) stamp else null
        }.getOrNull()
    }
}
