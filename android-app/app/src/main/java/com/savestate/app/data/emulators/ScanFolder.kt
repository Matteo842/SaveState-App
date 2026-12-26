package com.savestate.app.data.emulators

import android.net.Uri
import com.savestate.app.data.SafDocuments
import com.savestate.app.data.SafEntry
import com.savestate.app.data.access.PrivilegedFiles
import com.savestate.app.data.model.DetectedGame
import java.io.File

/** @property lastModified epoch milliseconds, 0 when it is not known */
class ScanFile(val name: String, val lastModified: Long = 0)

/**
 * A folder as the scanners see it. They do not know whether it is reached through SAF, root,
 * Shizuku, or is a fake one of a unit test, so each emulator needs only one scanner.
 *
 * Hidden files and folders are left out. Everything is read when it is asked for, and only
 * once: call it from a background thread.
 *
 * @property name can be empty or different from the real one: the main folder that an
 *           emulator offers through its own DocumentsProvider has the name of the app
 * @property address what a profile stores as its save path: a content:// address or a path
 * @property parent null for the folder where the scan starts
 */
abstract class ScanFolder(val name: String, val address: String, val parent: ScanFolder?) {

    protected abstract fun readFiles(): List<ScanFile>
    protected abstract fun readFolders(): List<ScanFolder>
    protected abstract fun readLastModified(): Long

    /** The whole content of a small file that is directly in this folder. */
    abstract fun read(fileName: String): ByteArray

    val files: List<ScanFile> by lazy { readFiles().filterNot { it.name.startsWith(".") } }
    val folders: List<ScanFolder> by lazy { readFolders().filterNot { it.name.startsWith(".") } }
    val lastModified: Long by lazy { readLastModified() }

    fun isNamed(vararg names: String): Boolean = names.any { it.equals(name, ignoreCase = true) }

    /** The folder with this name, one level below; upper and lower case are the same. */
    open fun folder(name: String): ScanFolder? = folders.firstOrNull { it.isNamed(name) }

    /** "GameData/x" in the form of names: folder("GameData")?.folder("x") */
    fun below(vararg names: String): ScanFolder? =
        names.fold<String, ScanFolder?>(this) { folder, name -> folder?.folder(name) }

    /** Number of files here and in the folders below. */
    fun countAllFiles(levels: Int = 8): Int =
        files.size + if (levels == 0) 0 else folders.sumOf { it.countAllFiles(levels - 1) }

    /** The files by game: [gameOf] tells to which game a file belongs, null for none. */
    fun filesByGame(gameOf: (String) -> String?): Map<String, List<ScanFile>> {
        val games = LinkedHashMap<String, MutableList<ScanFile>>()
        for (file in files) gameOf(file.name)?.let { games.getOrPut(it) { ArrayList() } += file }
        return games
    }

    /** A save made of this whole folder. */
    fun asSave(id: String, name: String, saveCount: Int = files.size) = DetectedGame(
        gameId = id,
        gameName = name,
        savePath = address,
        parentPath = parent?.address ?: address,
        saveCount = saveCount,
        lastModified = newestBelow()
    )

    /**
     * A save made of the files of one game, in a folder that has the files of many games.
     * [prefix] is what the names of [files] have in common: SaveSelection finds them with it.
     */
    fun asSaveOf(prefix: String, files: List<ScanFile>, id: String, name: String) = DetectedGame(
        gameId = id,
        gameName = name,
        savePath = address,
        parentPath = parent?.address ?: address,
        saveCount = files.size,
        lastModified = newest(files),
        gameFilePrefix = prefix
    )

    private fun newestBelow(): Long =
        if (files.isNotEmpty()) newest(files) else folders.maxOfOrNull { it.newestBelow() } ?: lastModified

    private fun newest(files: List<ScanFile>): Long =
        files.maxOfOrNull { it.lastModified }?.takeIf { it > 0 } ?: lastModified
}

/** A folder that the user has picked, or one below it. */
class SafScanFolder(
    private val documents: SafDocuments,
    private val uri: Uri,
    name: String,
    private val modified: Long,
    parent: ScanFolder? = null
) : ScanFolder(name, uri.toString(), parent) {

    private val entries: List<SafEntry> by lazy { documents.children(uri) }

    override fun readFiles() = entries.filter { !it.isFolder }.map { ScanFile(it.name, it.lastModified) }

    override fun readFolders() = entries.filter { it.isFolder }
        .map { SafScanFolder(documents, it.uri, it.name, it.lastModified, this) }

    override fun readLastModified() = modified

    override fun read(fileName: String): ByteArray =
        documents.read(entries.first { it.name == fileName }.uri).use { it.readBytes() }
}

/**
 * A folder in a protected place.
 *
 * @param workDir folder of this app for temporary copies
 */
class ProtectedScanFolder(
    private val access: PrivilegedFiles,
    private val path: String,
    private val workDir: File,
    parent: ScanFolder? = null
) : ScanFolder(path.substringAfterLast('/'), path, parent) {

    override fun readFiles() = access.listFileNames(path).map { ScanFile(it) }

    override fun readFolders() = access.listDirectories(path).map { child(it) }

    /** Asks only for this one: with root, listing the folders is slow. */
    override fun folder(name: String): ScanFolder? =
        if (access.directoryExists("$path/$name")) child(name) else null

    override fun readLastModified() = access.getLastModified(path)

    override fun read(fileName: String): ByteArray =
        access.open("$path/$fileName", workDir).use { it.readBytes() }

    private fun child(name: String) = ProtectedScanFolder(access, "$path/$name", workDir, this)
}
