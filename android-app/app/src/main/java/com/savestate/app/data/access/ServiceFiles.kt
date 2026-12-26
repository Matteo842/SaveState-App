package com.savestate.app.data.access

import android.os.RemoteException
import com.savestate.app.data.BackupProblem
import com.savestate.app.data.SaveFile
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * File work through [ISaveFileService].
 *
 * Every function throws when the service stops in the middle: nothing is ever reported as
 * done without its answer.
 *
 * @param name app that runs the service, to use in messages
 * @param connect gives a working service, or throws a [BackupProblem] with the reason. It is
 *        called for every step, so the work goes on if the service was started again
 */
class ServiceFiles(
    private val name: () -> String,
    private val connect: () -> ISaveFileService
) : PrivilegedFiles {

    override fun directoryExists(path: String): Boolean = ask { it.isFolder(path) }

    override fun listDirectories(dirPath: String): List<String> =
        entries(dirPath).filter { it.isFolder }.map { it.name }

    override fun listFileNames(dirPath: String): List<String> =
        entries(dirPath).filter { !it.isFolder }.map { it.name }

    override fun countFiles(dirPath: String): Int = entries(dirPath).count { !it.isFolder }

    override fun getLastModified(path: String): Long = ask { it.lastModified(path) }

    override fun listFilesWithSize(dirPath: String, subfolders: Boolean): List<SaveFile> {
        val found = ArrayList<SaveFile>()
        val waiting = ArrayDeque(listOf(""))
        while (waiting.isNotEmpty()) {
            val below = waiting.removeFirst()
            for (entry in entries("$dirPath/$below".trimEnd('/'))) {
                val path = if (below.isEmpty()) entry.name else "$below/${entry.name}"
                if (!entry.isFolder) found += SaveFile(path, entry.size) else if (subfolders) waiting += path
            }
        }
        return found
    }

    private fun entries(dirPath: String): List<FolderEntry> {
        val all = ArrayList<FolderEntry>()
        var after = ""
        while (true) {
            val page = FolderPage.decode(ask { it.list(dirPath, after) })
            all += page.entries
            if (page.complete) return all
            after = page.entries.lastOrNull()?.name ?: throw IOException("cannot list \"$dirPath\"")
        }
    }

    /** Reads the file while it goes: no copy is needed. */
    override fun open(path: String, workDir: File): InputStream {
        // Now, and not at the first read: a file that cannot be opened must fail here.
        val first = ask { it.read(path, 0, SaveFileService.MAX_PIECE) }
        return object : InputStream() {
            private var piece = first
            private var position = 0
            private var offset = first.size.toLong()

            private fun atEnd(): Boolean {
                if (position == piece.size && piece.isNotEmpty()) {
                    piece = ask { it.read(path, offset, SaveFileService.MAX_PIECE) }
                    offset += piece.size
                    position = 0
                }
                return piece.isEmpty()
            }

            override fun read(): Int = if (atEnd()) -1 else piece[position++].toInt() and 0xFF

            override fun read(target: ByteArray, start: Int, length: Int): Int {
                if (length == 0) return 0
                if (atEnd()) return -1
                val count = minOf(length, piece.size - position)
                piece.copyInto(target, start, position, position + count)
                position += count
                return count
            }
        }
    }

    override fun checkWritable(paths: List<String>) {
        for (some in paths.chunked(MAX_PATHS)) {
            val path = ask { it.firstNotWritable(some.toTypedArray()) } ?: continue
            val name = path.substringAfterLast('/')
            if (name in listFileNames(path.substringBeforeLast('/'))) throw BackupProblem(
                "\"$name\" cannot be changed: the emulator lets other apps only read it. " +
                    "Your current saves were not changed.\n" +
                    "From here this save can be backed up, but not restored without root. If the emulator can keep its " +
                    "saves in a folder that you choose, use that one and add the game again from there."
            )
            throw BackupProblem(
                "\"$name\" cannot be written: the folder of the emulator accepts " +
                    "changes only to files that are already there. Your current saves were not changed.\n" +
                    "Start the game, save once so that the emulator makes its files, close it and restore again."
            )
        }
    }

    override fun writeFile(source: File, destPath: String) {
        ask { it.beginWrite(destPath) }
        source.inputStream().use { input ->
            val buffer = ByteArray(SaveFileService.MAX_PIECE)
            var offset = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                val piece = buffer.copyOf(count)
                ask { it.write(destPath, offset, piece) }
                offset += count
            }
        }
    }

    override fun deleteFile(path: String) = ask { it.deleteFile(path) }

    private fun <T> ask(question: (ISaveFileService) -> T): T {
        val service = connect()
        try {
            return question(service)
        } catch (e: RemoteException) {
            throw BackupProblem(AccessRules.connectionLost(name()), e)
        } catch (e: SecurityException) {
            throw BackupProblem(AccessRules.notAllowed(name()), e)
        } catch (e: IllegalStateException) {
            throw IOException(e.message, e)
        }
    }

    private companion object {
        /** So that one call never gets near the size limit of Android. */
        const val MAX_PATHS = 200
    }
}
