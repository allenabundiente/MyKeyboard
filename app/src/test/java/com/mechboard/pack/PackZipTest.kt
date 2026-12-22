package com.mechboard.pack

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackZipTest {

    private fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun ok(result: ZipResult): Map<String, ByteArray> {
        assertTrue("expected Ok but got $result", result is ZipResult.Ok)
        return (result as ZipResult.Ok).files
    }

    private fun error(result: ZipResult): String {
        assertTrue("expected Error but got $result", result is ZipResult.Error)
        return (result as ZipResult.Error).message
    }

    @Test
    fun safeEntryNamesOnly() {
        assertTrue(PackZip.isSafeEntryName("pack.json"))
        assertTrue(PackZip.isSafeEntryName("sounds/alpha.wav"))
        assertTrue(PackZip.isSafeEntryName("sounds/"))
        assertFalse(PackZip.isSafeEntryName("../pack.json"))
        assertFalse(PackZip.isSafeEntryName("sounds/../../x.wav"))
        assertFalse(PackZip.isSafeEntryName("/etc/passwd"))
        assertFalse(PackZip.isSafeEntryName("sounds\\alpha.wav"))
        assertFalse(PackZip.isSafeEntryName("C:/pack.json"))
        assertFalse(PackZip.isSafeEntryName("sounds//alpha.wav"))
        assertFalse(PackZip.isSafeEntryName("./pack.json"))
        assertFalse(PackZip.isSafeEntryName(""))
        assertFalse(PackZip.isSafeEntryName("a".repeat(PackZip.MAX_NAME_LENGTH + 1)))
    }

    @Test
    fun validZipKeepsKnownFilesAndIgnoresUnknownSafeOnes() {
        val result = PackZip.read(
            zip(
                listOf(
                    "pack.json" to """{"id":"p1"}""".toByteArray(),
                    "theme.json" to "{}".toByteArray(),
                    "sounds.json" to "{}".toByteArray(),
                    "sounds/alpha.wav" to byteArrayOf(1, 2, 3),
                    "readme.txt" to "ignored".toByteArray(),
                    "sounds/" to ByteArray(0)
                )
            )
        )
        val files = ok(result)
        assertEquals(setOf("pack.json", "theme.json", "sounds.json", "sounds/alpha.wav"), files.keys)
        assertEquals(3, files["sounds/alpha.wav"]!!.size)
    }

    @Test
    fun unsafePathsRejectTheWholeZip() {
        for (bad in listOf("../evil.txt", "sounds/../../evil.wav", "/abs/pack.json", "sounds\\x.wav", "C:/x")) {
            val result = PackZip.read(
                zip(listOf("pack.json" to "{}".toByteArray(), bad to "x".toByteArray()))
            )
            assertTrue("path $bad must fail", result is ZipResult.Error)
        }
        // Unsafe path is rejected even when the entry type is unknown.
        val unknownBad = PackZip.read(
            zip(listOf("pack.json" to "{}".toByteArray(), "../note.txt" to "x".toByteArray()))
        )
        assertTrue(unknownBad is ZipResult.Error)
    }

    @Test
    fun missingPackJsonIsRejected() {
        val result = PackZip.read(zip(listOf("theme.json" to "{}".toByteArray())))
        assertTrue(error(result).contains("pack.json"))
        assertTrue(PackZip.read(ByteArray(0)) is ZipResult.Error)
        assertTrue(PackZip.read("not a zip".toByteArray()) is ZipResult.Error)
    }

    @Test
    fun entryAndTotalLimitsAreEnforced() {
        val tooMany = zip((1..5).map { "f$it.txt" to "x".toByteArray() })
        val many = PackZip.read(tooMany, ZipLimits(maxEntries = 4))
        assertTrue(error(many).contains("too many files"))

        val big = zip(listOf("pack.json" to ByteArray(1000)))
        val smallLimit = PackZip.read(big, ZipLimits(maxEntryBytes = 100))
        assertTrue(error(smallLimit).contains("too big"))

        val total = zip(
            listOf(
                "pack.json" to ByteArray(80),
                "sounds/a.wav" to ByteArray(80)
            )
        )
        val totalLimit = PackZip.read(total, ZipLimits(maxEntryBytes = 100, maxTotalBytes = 120))
        assertTrue(error(totalLimit).contains("too much data"))

        val zipSizeLimit = PackZip.read(big, ZipLimits(maxZipBytes = 10))
        assertTrue(zipSizeLimit is ZipResult.Error)
    }

    @Test
    fun defaultLimitsMatchTheDocumentedValues() {
        assertEquals(4 * 1024 * 1024, PackZip.MAX_ZIP_BYTES)
        assertEquals(64, PackZip.MAX_ENTRIES)
        assertEquals(512 * 1024, PackZip.MAX_ENTRY_BYTES)
        assertEquals(2 * 1024 * 1024, PackZip.MAX_TOTAL_BYTES)
    }
}
