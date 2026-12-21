package com.example.data.repository.shared

import com.example.util.DocumentFileTransferHelper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FirestoreAndStorageEfficiencyTest {

    @Test
    fun ttlCache_tracksFreshnessAndInvalidationAccurately() {
        FirestoreTtlCache.clearAll()
        val key = "test:static_policy"
        val t0 = 1_000_000L

        assertFalse(FirestoreTtlCache.isFresh(key, ttlMs = 60_000L, nowMs = t0))
        FirestoreTtlCache.markFetched(key, nowMs = t0)
        assertTrue(FirestoreTtlCache.isFresh(key, ttlMs = 60_000L, nowMs = t0 + 30_000L))
        assertFalse(FirestoreTtlCache.isFresh(key, ttlMs = 60_000L, nowMs = t0 + 60_000L))

        FirestoreTtlCache.invalidate(key)
        assertFalse(FirestoreTtlCache.isFresh(key, ttlMs = 60_000L, nowMs = t0 + 5_000L))
        FirestoreTtlCache.clearAll()
    }

    @Test
    fun gzipAdaptiveCompression_shrinksRepetitiveContentAndRoundTrips() {
        val repetitive = ("SIMLAB SMK Muhammadiyah 2 Cileungsi SOP Lab TKJ 2026\n").repeat(200)
            .toByteArray(Charsets.UTF_8)
        val compressed = DocumentFileTransferHelper.compressBytesIfSmaller(repetitive)
        assertTrue(compressed.size < repetitive.size / 4)
        assertTrue(DocumentFileTransferHelper.hasGzipMagicHeader(compressed))

        val restored = DocumentFileTransferHelper.decompressBytesIfGzip(compressed)
        assertArrayEquals(repetitive, restored)
    }

    @Test
    fun gzipAdaptiveCompression_keepsLegacyAndIncompressibleBytesIntact() {
        val randomBytes = ByteArray(1024).also { Random(42L).nextBytes(it) }
        val result = DocumentFileTransferHelper.compressBytesIfSmaller(randomBytes)
        assertEquals(randomBytes.size, result.size)
        assertArrayEquals(randomBytes, result)

        val plainLegacy = "Dokumen legacy tanpa kompresi".toByteArray(Charsets.UTF_8)
        assertFalse(DocumentFileTransferHelper.hasGzipMagicHeader(plainLegacy))
        assertArrayEquals(plainLegacy, DocumentFileTransferHelper.decompressBytesIfGzip(plainLegacy))

        val fakeGzip = byteArrayOf(0x1F.toByte(), 0x8B.toByte(), 0x00, 0x01, 0x02)
        assertArrayEquals(fakeGzip, DocumentFileTransferHelper.decompressBytesIfGzip(fakeGzip))
        assertArrayEquals(
            fakeGzip,
            DocumentFileTransferHelper.decompressBytesIfGzip(fakeGzip, isAlreadyGzipFilename = true)
        )
    }
}
