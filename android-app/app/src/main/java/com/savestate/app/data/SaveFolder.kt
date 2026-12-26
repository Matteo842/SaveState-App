package com.savestate.app.data

import java.io.File
import java.io.IOException
import java.io.InputStream

/** A save file: [path] is relative to the save folder, with "/" between the parts. */
data class SaveFile(val path: String, val size: Long)

/**
 * The folder where an emulator keeps its saves. Backup and restore only use this
 * interface, so the same code works through SAF, through root or Shizuku and in the unit tests.
 * Every function throws when it cannot do its job completely.
 */
interface SaveFolder {
    fun listFiles(subfolders: Boolean): List<SaveFile>
    fun open(path: String): InputStream

    /** Throws when it is already known that one of [paths] cannot be written. Changes nothing. */
    fun checkWritable(paths: List<String>) {}

    /** Creates the file (and its folders), or replaces the content of the existing one. */
    fun write(path: String, source: File)

    /**
     * Does nothing when there is no file with this path. A folder with this name is never
     * deleted: a restore that fails because of it calls this to remove what it has written.
     */
    fun delete(path: String)
}

/**
 * Some of the folders that are directly in [all]. The others can have the saves of many games:
 * they are not even listed, so they cannot slow down or stop the work on this one.
 *
 * @param part gives the folder with this name; one that does not exist has no files
 */
class SomeFolders(
    private val all: SaveFolder,
    private val names: List<String>,
    private val part: (String) -> SaveFolder
) : SaveFolder by all {

    /** Without [subfolders], the files that are directly in the main folder, as always. */
    override fun listFiles(subfolders: Boolean): List<SaveFile> =
        if (!subfolders) all.listFiles(false)
        else names.flatMap { name -> part(name).listFiles(true).map { it.copy(path = "$name/${it.path}") } }
}

/** A failure explained in words that can be shown to the user as they are. */
class BackupProblem(message: String, cause: Throwable? = null) : IOException(message, cause)
