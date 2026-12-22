package com.mechboard.pack

import android.content.Context
import java.io.File

/** Stores imported packs in app-private storage. Packs are data only and never executed. */
class PackRepository(context: Context) {
    private val appContext = context.applicationContext
    // Device-protected storage makes active packs work on the Direct Boot lock screen.
    private val storageContext = try {
        appContext.createDeviceProtectedStorageContext()
    } catch (_: Exception) {
        appContext
    }
    private val root = File(storageContext.filesDir, "packs")
    private val idPattern = Regex("^[a-z0-9_]{1,32}$")

    data class ActivePack(val pack: PackInfo, val soundDir: File?)

    sealed interface ImportOutcome {
        data class Ok(val pack: PackInfo) : ImportOutcome
        data class Error(val message: String) : ImportOutcome
    }

    /** Checks a zip, then saves it as packs/<pack id>/. Returns an error message when invalid. */
    fun importZip(zipBytes: ByteArray): ImportOutcome {
        val read = when (val zr = PackZip.read(zipBytes)) {
            is ZipResult.Error -> return ImportOutcome.Error(zr.message)
            is ZipResult.Ok -> zr.files
        }
        val pack = when (val pr = PackParser.parse(read)) {
            is PackResult.Error -> return ImportOutcome.Error(pr.message)
            is PackResult.Ok -> pr.pack
        }
        if (!idPattern.matches(pack.id)) return ImportOutcome.Error("Invalid pack id")
        return try {
            val target = File(root, pack.id)
            if (target.exists()) target.deleteRecursively()
            if (!target.mkdirs()) return ImportOutcome.Error("Could not save the pack")
            for ((name, bytes) in read) {
                if (!PackZip.isSafeEntryName(name)) return ImportOutcome.Error("Unsafe pack path")
                if (!(name in setOf(PackParser.PACK_FILE, PackParser.THEME_FILE, PackParser.SOUNDS_FILE) ||
                        PackParser.isSafeSoundPath(name))
                ) continue
                val file = File(target, name)
                val canonicalRoot = target.canonicalFile
                val canonicalFile = file.canonicalFile
                if (!canonicalFile.path.startsWith(canonicalRoot.path + File.separator)) {
                    return ImportOutcome.Error("Unsafe pack path")
                }
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
            ImportOutcome.Ok(pack)
        } catch (_: Exception) {
            ImportOutcome.Error("Could not save the pack")
        }
    }

    /** Loads and validates the active pack from disk. Returns null on any problem. */
    fun loadActive(activeId: String?): ActivePack? {
        if (activeId == null || !idPattern.matches(activeId)) return null
        return try {
            val dir = File(root, activeId)
            if (!dir.isDirectory) return null
            val files = LinkedHashMap<String, ByteArray>()
            for (jsonName in listOf(PackParser.PACK_FILE, PackParser.THEME_FILE, PackParser.SOUNDS_FILE)) {
                val f = File(dir, jsonName)
                if (f.isFile) files[jsonName] = readCapped(f) ?: return null
            }
            val soundsDir = File(dir, "sounds")
            if (soundsDir.isDirectory) {
                var count = 0
                soundsDir.listFiles()?.forEach { f ->
                    if (!f.isFile) return@forEach
                    count++
                    if (count > 16) return null
                    val name = "sounds/" + f.name
                    if (!PackParser.isSafeSoundPath(name)) return null
                    val bytes = readCapped(f) ?: return null
                    files[name] = bytes
                }
            }
            val parsed = when (val pr = PackParser.parse(files)) {
                is PackResult.Error -> return null
                is PackResult.Ok -> pr.pack
            }
            if (parsed.id != activeId) return null
            ActivePack(parsed, if (parsed.sounds.isNotEmpty()) dir else null)
        } catch (_: Exception) {
            null
        }
    }

    fun installedIds(): List<String> {
        val dirs = root.listFiles() ?: return emptyList()
        return dirs.filter { it.isDirectory && idPattern.matches(it.name) }.map { it.name }.sorted()
    }

    private fun readCapped(file: File): ByteArray? {
        val length = file.length()
        if (length < 0 || length > PackZip.MAX_ENTRY_BYTES) return null
        return file.readBytes()
    }
}
