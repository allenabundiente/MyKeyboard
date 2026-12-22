package com.mechboard.pack

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

data class ZipLimits(
    val maxZipBytes: Int = PackZip.MAX_ZIP_BYTES,
    val maxEntries: Int = PackZip.MAX_ENTRIES,
    val maxEntryBytes: Int = PackZip.MAX_ENTRY_BYTES,
    val maxTotalBytes: Int = PackZip.MAX_TOTAL_BYTES
)

sealed interface ZipResult {
    data class Ok(val files: Map<String, ByteArray>) : ZipResult
    data class Error(val message: String) : ZipResult
}

/**
 * Reads a pack zip with hard limits. Unsafe paths (absolute paths, "..", backslashes,
 * drive letters) reject the whole zip. Only known pack entries are kept.
 * Pure JVM code, so zip safety is unit-tested without Android.
 */
object PackZip {
    const val MAX_ZIP_BYTES = 4 * 1024 * 1024
    const val MAX_ENTRIES = 64
    const val MAX_ENTRY_BYTES = 512 * 1024
    const val MAX_TOTAL_BYTES = 2 * 1024 * 1024
    const val MAX_NAME_LENGTH = 100

    private val ALLOWED_JSON = setOf(PackParser.PACK_FILE, PackParser.THEME_FILE, PackParser.SOUNDS_FILE)

    /** True when the entry name stays inside the pack folder. */
    fun isSafeEntryName(name: String): Boolean {
        if (name.isEmpty() || name.length > MAX_NAME_LENGTH) return false
        if (name.startsWith("/") || name.contains('\\') || name.contains('\u0000')) return false
        if (name.contains(':')) return false
        val trimmed = if (name.endsWith("/")) name.dropLast(1) else name
        if (trimmed.isEmpty()) return false
        for (part in trimmed.split('/')) {
            if (part.isEmpty() || part == "." || part == "..") return false
        }
        return true
    }

    private fun isAllowedEntry(name: String): Boolean =
        name in ALLOWED_JSON || PackParser.isSafeSoundPath(name)

    fun read(zipBytes: ByteArray, limits: ZipLimits = ZipLimits()): ZipResult {
        if (zipBytes.isEmpty()) return ZipResult.Error("The file is empty")
        if (zipBytes.size > limits.maxZipBytes) return ZipResult.Error("Pack file is too big (max 4 MB)")
        val files = LinkedHashMap<String, ByteArray>()
        var entryCount = 0
        var totalBytes = 0
        val buffer = ByteArray(8 * 1024)
        try {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    if (entryCount > limits.maxEntries) return ZipResult.Error("Pack has too many files (max ${limits.maxEntries})")
                    val name = entry.name
                    if (!isSafeEntryName(name)) return ZipResult.Error("Pack contains an unsafe file path")
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    if (!isAllowedEntry(name)) {
                        zip.closeEntry()
                        continue
                    }
                    val out = ByteArrayOutputStream()
                    var entryBytes = 0
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        entryBytes += read
                        totalBytes += read
                        if (entryBytes > limits.maxEntryBytes) return ZipResult.Error("A file in the pack is too big")
                        if (totalBytes > limits.maxTotalBytes) return ZipResult.Error("The pack unpacks to too much data (max 2 MB)")
                        out.write(buffer, 0, read)
                    }
                    if (files.containsKey(name)) return ZipResult.Error("Pack has a duplicate file: $name")
                    files[name] = out.toByteArray()
                    zip.closeEntry()
                }
            }
        } catch (_: ZipException) {
            return ZipResult.Error("The file is not a valid zip")
        } catch (_: Exception) {
            return ZipResult.Error("The zip file could not be read")
        }
        if (!files.containsKey(PackParser.PACK_FILE)) return ZipResult.Error("Pack has no pack.json")
        return ZipResult.Ok(files)
    }
}
