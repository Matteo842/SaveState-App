package com.savestate.app.data.access

import com.savestate.app.data.SaveFile
import java.io.File
import java.io.InputStream

/**
 * Files that this app cannot open with its own rights, like the ones in Android/data.
 * The scanners and [PrivilegedSaveFolder] use only this interface, so they do not know
 * whether the work is done by root or by Shizuku, Shevery and similar apps.
 *
 * All functions are slow: call them from a background thread.
 */
interface PrivilegedFiles {
    fun directoryExists(path: String): Boolean

    /** Names of the folders inside [dirPath] (non-recursive). */
    fun listDirectories(dirPath: String): List<String>

    /** Names of the files inside [dirPath] (non-recursive). */
    fun listFileNames(dirPath: String): List<String>

    /** Number of files inside [dirPath] (non-recursive). */
    fun countFiles(dirPath: String): Int

    /** Epoch milliseconds, 0 when it is not known. */
    fun getLastModified(path: String): Long

    /**
     * Every file below [dirPath] with its size; the paths are relative to [dirPath].
     * A folder that does not exist has no files.
     *
     * @throws java.io.IOException if the folder, or a part of it, cannot be listed
     */
    fun listFilesWithSize(dirPath: String, subfolders: Boolean): List<SaveFile>

    /** @param workDir folder of this app for a temporary copy, when one is needed */
    fun open(path: String, workDir: File): InputStream

    /**
     * Throws when it is already known that one of [paths] cannot be written. Passing this
     * check does not promise that writing works.
     */
    fun checkWritable(paths: List<String>) {}

    /**
     * Writes the content of [source], a file of this app, into [destPath], and creates the
     * missing folders. The emulator must be able to open the result, or this throws.
     */
    fun writeFile(source: File, destPath: String)

    /** Does nothing when the file does not exist. */
    fun deleteFile(path: String)
}
