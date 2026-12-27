package com.savestate.app.data

import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Size and checksum of some content: two equal ones mean the same content. */
data class Fingerprint(val size: Long, val crc: Long)

fun fingerprintOf(stream: InputStream): Fingerprint = stream.use { copyAndCheck(it) { _, _ -> } }

/** Reads [input] to the end, gives every piece to [consume] and returns what was read. */
private inline fun copyAndCheck(input: InputStream, consume: (ByteArray, Int) -> Unit): Fingerprint {
    val crc = CRC32()
    val buffer = ByteArray(64 * 1024)
    var size = 0L
    while (true) {
        val count = input.read(buffer)
        if (count == -1) return Fingerprint(size, crc.value)
        crc.update(buffer, 0, count)
        size += count
        consume(buffer, count)
    }
}

/** What the start of a backup says about it, read without opening the whole file. */
data class ArchiveHeader(val manifest: String?, val hasSaves: Boolean)

/** Writes, checks and reads the ZIP file of a backup. No Android types here. */
object BackupArchive {

    const val MANIFEST_PATH = "savestate/manifest.json"

    /**
     * Writes [files] into [target]. One file that cannot be read completely makes the
     * whole backup fail: an incomplete backup is worse than a clear error.
     *
     * @param wrapper folder inside the ZIP that holds the files, "" for none
     * @return every entry with the size and checksum of what was read from the save folder
     */
    fun write(
        target: File,
        manifest: String,
        folder: SaveFolder,
        files: List<SaveFile>,
        wrapper: String,
        compressionLevel: Int,
        onBytes: (Long) -> Unit = {}
    ): Map<String, Fingerprint> {
        if (files.isEmpty()) throw BackupProblem("There are no save files to back up.")

        val written = LinkedHashMap<String, Fingerprint>()
        ZipOutputStream(BufferedOutputStream(target.outputStream())).use { zip ->
            zip.setLevel(compressionLevel)
            zip.putNextEntry(ZipEntry(MANIFEST_PATH))
            zip.write(manifest.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            for (file in files) {
                val name = if (wrapper.isEmpty()) file.path else "$wrapper/${file.path}"
                val input = try {
                    folder.open(file.path)
                } catch (e: Exception) {
                    throw cannotRead(file, e)
                }
                zip.putNextEntry(ZipEntry(name))
                val read = input.use {
                    copyAndCheck(ReadGuard(it, file)) { buffer, count ->
                        zip.write(buffer, 0, count)
                        onBytes(count.toLong())
                    }
                }
                zip.closeEntry()

                // Some storage providers do not tell the size and answer 0.
                if (file.size > 0 && read.size != file.size) {
                    throw BackupProblem(
                        "\"${file.path}\" changed while it was being read, so no backup was made.\n" +
                            "Close the emulator and try again."
                    )
                }
                written[name] = read
            }
        }
        return written
    }

    /**
     * Refuses a backup where every file is empty, as after a phone that turned off while it was
     * writing: with the rotation of the old backups it would take the place of a good one.
     */
    fun checkHasContent(written: Map<String, Fingerprint>) {
        if (written.values.any { it.size > 0 }) return
        throw BackupProblem(
            "All the files of this save are empty, so no backup was made.\n" +
                "Your older backups were not changed: you can restore one of them."
        )
    }

    /** Reads [archive] back and compares it with what [write] returned. */
    fun verify(archive: File, expected: Map<String, Fingerprint>) {
        val found = ZipFile(archive).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name != MANIFEST_PATH }
                .associate { it.name to fingerprintOf(zip.getInputStream(it)) }
        }
        if (found != expected) {
            throw BackupProblem("The backup file is damaged or incomplete, so it was discarded.")
        }
    }

    /** Reads the manifest and looks for a first save file, then stops. */
    fun readHeader(stream: InputStream): ArchiveHeader {
        ZipInputStream(stream.buffered()).use { zip ->
            var manifest: String? = null
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == MANIFEST_PATH) {
                    manifest = zip.readBytes().toString(Charsets.UTF_8)
                } else if (!entry.isDirectory) {
                    return ArchiveHeader(manifest, hasSaves = true)
                }
                entry = zip.nextEntry
            }
            return ArchiveHeader(manifest, hasSaves = false)
        }
    }

    /** A problem that already has its explanation, like a lost connection, stays as it is. */
    private fun cannotRead(file: SaveFile, cause: Exception) = cause as? BackupProblem ?: BackupProblem(
        "\"${file.path}\" could not be read, so no backup was made.\n" +
            "Close the emulator and try again.",
        cause
    )

    /** Tells a read error of the save file apart from a write error of the ZIP. */
    private class ReadGuard(private val input: InputStream, private val file: SaveFile) : InputStream() {
        override fun read(): Int = guarded { input.read() }
        override fun read(b: ByteArray, off: Int, len: Int): Int = guarded { input.read(b, off, len) }

        private inline fun guarded(read: () -> Int): Int =
            try { read() } catch (e: Exception) { throw cannotRead(file, e) }
    }
}
