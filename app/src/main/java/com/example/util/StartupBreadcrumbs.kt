package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StartupBreadcrumbs {
    private const val MAX_LINES = 50
    private val lock = Any()
    private val buffer = ArrayDeque<String>(MAX_LINES)

    fun record(event: String) {
        val cleanEvent = event.trim().replace("\n", " ").take(240)
        if (cleanEvent.isEmpty()) return
        val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$timestamp | $cleanEvent"
        synchronized(lock) {
            if (buffer.size >= MAX_LINES) {
                buffer.removeFirst()
            }
            buffer.addLast(line)
        }
    }

    fun snapshotLines(): List<String> = synchronized(lock) {
        buffer.toList()
    }

    fun snapshotText(): String = snapshotLines().joinToString("\n")

    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
    }
}
