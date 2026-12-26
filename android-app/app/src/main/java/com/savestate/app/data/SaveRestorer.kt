package com.savestate.app.data

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** One file of the backup and the place where it goes, relative to the save folder. */
data class PlannedFile(val entry: ZipEntry, val path: String)

/**
 * @property files files of this profile
 * @property leftOut files of other games found in the backup: they are not restored
 */
data class RestorePlan(val files: List<PlannedFile>, val leftOut: List<String>)

/** A file of the backup, already extracted and checked. */
data class ExtractedFile(val path: String, val file: File, val content: Fingerprint)

/**
 * The restore failed after the first change to the save folder.
 * @property savesPutBack false when some old saves could not be put back: the safety
 *           copy is then still in its folder
 */
class RestoreInterrupted(val savesPutBack: Boolean, cause: Throwable) :
    Exception(cause.message, cause)

/**
 * Restore in three steps: [plan] and [extract] check the whole backup without touching
 * the saves, then [replaceFiles] writes. No Android types here.
 */
object SaveRestorer {

    /** Name of the file that marks a safety copy as complete. */
    const val SAFETY_MANIFEST = "manifest.json"
    const val SAFETY_FILES = "files"

    /**
     * Decides what goes where, and refuses a backup with unsafe names.
     *
     * @param wrapper folder of the ZIP that holds the files, as written in the manifest.
     *        null for backups made up to version 0.9.11, which do not say it: there
     *        [isWrapper] tells whether the only top folder is a wrapper or a real folder
     */
    fun plan(
        entries: List<ZipEntry>,
        selection: SaveSelection,
        wrapper: String?,
        isWrapper: (String) -> Boolean
    ): RestorePlan {
        val fileEntries = entries.filter { !it.isDirectory && it.name != BackupArchive.MANIFEST_PATH }
        if (fileEntries.isEmpty()) {
            throw BackupProblem("This backup contains no save files. Your current saves were not changed.")
        }
        fileEntries.forEach { checkName(it.name) }

        val folderToStrip = wrapper ?: singleTopFolder(fileEntries)?.takeIf(isWrapper) ?: ""
        val planned = fileEntries.map { entry ->
            val path = if (folderToStrip.isEmpty()) entry.name else entry.name.removePrefix("$folderToStrip/")
            PlannedFile(entry, path)
        }
        if (planned.distinctBy { it.path }.size != planned.size) {
            throw BackupProblem("This backup contains the same file twice, so it was not restored.")
        }

        val (ours, others) = planned.partition { selection.includes(it.path) }
        if (ours.isEmpty()) {
            throw BackupProblem(
                "This backup contains no files of this game. Your current saves were not changed."
            )
        }
        return RestorePlan(ours, others.map { it.path })
    }

    /** Refuses names that could leave the save folder. "Game..srm" is a normal name. */
    private fun checkName(name: String) {
        val parts = name.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." } || name.any { it == '\\' || it == '\u0000' }) {
            throw BackupProblem(
                "This backup contains an unsafe file name (\"$name\"), so it was not restored."
            )
        }
    }

    /** The folder that holds every file, or null when the files have no folder in common. */
    private fun singleTopFolder(files: List<ZipEntry>): String? {
        if (files.any { '/' !in it.name }) return null
        return files.map { it.name.substringBefore('/') }.distinct().singleOrNull()
    }

    /**
     * Gives to each file the name it already has in the save folder, when only this differs:
     * - upper and lower case: they are the same file in the shared storage of Android;
     * - ".bin" at the end ([alsoBin], only for backups made up to version 0.9.11): old
     *   Android versions added it to files without extension (Eden's "file0"), and the
     *   backup then recorded "file0.bin".
     */
    fun matchExistingNames(
        plan: RestorePlan,
        existing: Collection<String>,
        alsoBin: Boolean
    ): RestorePlan {
        val inBackup = plan.files.mapTo(HashSet()) { it.path }
        val onDisk = existing.toSet()
        val renamed = plan.files.map { file ->
            if (file.path in onDisk) return@map file
            val sameName = onDisk.singleOrNull { it.equals(file.path, ignoreCase = true) }
            val withoutBin = file.path.removeSuffix(".bin").takeIf {
                alsoBin && it != file.path && '.' !in it.substringAfterLast('/') && it in onDisk
            }
            val target = (sameName ?: withoutBin)?.takeIf { it !in inBackup }
            if (target == null) file else file.copy(path = target)
        }
        // Two files must never end up with the same name.
        val unique = renamed.distinctBy { it.path }.size == renamed.size
        return if (unique) plan.copy(files = renamed) else plan
    }

    /** Extracts the files of [plan] into [targetDir] and checks size and checksum of each one. */
    fun extract(zip: ZipFile, plan: RestorePlan, targetDir: File): List<ExtractedFile> =
        plan.files.map { (entry, path) ->
            val target = File(targetDir, path)
            target.parentFile?.mkdirs()
            val content = try {
                zip.getInputStream(entry).use { input ->
                    target.outputStream().use { input.copyTo(it) }
                }
                fingerprintOf(target.inputStream())
            } catch (e: java.util.zip.ZipException) {
                throw damaged(entry.name, e)
            } catch (e: java.io.EOFException) {
                throw damaged(entry.name, e)
            }
            if (content != Fingerprint(entry.size, entry.crc)) throw damaged(entry.name, null)
            ExtractedFile(path, target, content)
        }

    private fun damaged(name: String, cause: Exception?) = BackupProblem(
        "This backup is damaged (\"$name\"), so it was not restored. Your current saves were not changed.",
        cause
    )

    /**
     * Puts [files] into [folder]. Files that the backup does not contain are left alone.
     *
     * Before the first change, every file that will be replaced is copied to [safetyDir].
     * If something then fails, the old files are put back and [RestoreInterrupted] is
     * thrown. Any other exception means that nothing was changed.
     *
     * [safetyDir] is removed at the end, unless some old saves could not be put back.
     * If the app is killed in the middle it stays too, and [SAFETY_MANIFEST] in it means
     * that the copy is complete.
     */
    fun replaceFiles(
        folder: SaveFolder,
        files: List<ExtractedFile>,
        existing: Collection<String>,
        safetyDir: File,
        safetyManifest: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ) {
        folder.checkWritable(files.map { it.path })
        val existingPaths = existing.toSet()
        val oldCopies = HashMap<String, File>()
        try {
            for (file in files.filter { it.path in existingPaths }) {
                val copy = File(File(safetyDir, SAFETY_FILES), file.path)
                copy.parentFile?.mkdirs()
                folder.open(file.path).use { input -> copy.outputStream().use { input.copyTo(it) } }
                oldCopies[file.path] = copy
            }
            safetyDir.mkdirs()
            File(safetyDir, SAFETY_MANIFEST).writeText(safetyManifest)
        } catch (e: Exception) {
            safetyDir.deleteRecursively()
            // A lost connection already has its explanation.
            if (e is BackupProblem) throw BackupProblem("${e.message}\nNothing was restored.", e)
            throw BackupProblem(
                "A safety copy of your current saves could not be made, so nothing was restored.\n" +
                    "Close the emulator, check the free space and try again.",
                e
            )
        }

        val touched = ArrayList<String>()
        try {
            files.forEachIndexed { index, file ->
                touched += file.path
                writeAndCheck(folder, file.path, file.file, file.content)
                onProgress(index + 1, files.size)
            }
        } catch (e: Exception) {
            val allBack = touched.reversed().map { putBack(folder, it, oldCopies[it]) }.all { it }
            if (allBack) safetyDir.deleteRecursively()
            throw RestoreInterrupted(allBack, e)
        }
        safetyDir.deleteRecursively()
    }

    private fun writeAndCheck(folder: SaveFolder, path: String, source: File, content: Fingerprint) {
        folder.write(path, source)
        if (fingerprintOf(folder.open(path)) != content) {
            throw BackupProblem("\"$path\" was not written correctly. Check the free space.")
        }
    }

    /** Puts one old file back, or removes the new one when there was none. */
    private fun putBack(folder: SaveFolder, path: String, oldCopy: File?): Boolean = try {
        if (oldCopy == null) {
            folder.delete(path)
        } else {
            writeAndCheck(folder, path, oldCopy, fingerprintOf(oldCopy.inputStream()))
        }
        true
    } catch (e: Exception) {
        false
    }
}
