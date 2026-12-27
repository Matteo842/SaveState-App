package com.savestate.app.data.access

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import androidx.annotation.Keep
import java.io.File
import java.io.FileDescriptor
import kotlin.system.exitProcess

/**
 * The part of the app that Shizuku, Shevery and similar apps start in a process of their
 * own, with the rights of the "shell" user (or of root). It only does the file work of
 * [ISaveFileService] and has no Context. Started by name: keep this class and its
 * constructor out of R8 (see proguard-rules.pro).
 */
@Keep
class SaveFileService : ISaveFileService.Stub() {

    init {
        // The rights given below must not be reduced: in a folder with an access list they
        // are also the limit of what the emulator can do.
        Os.umask(0)
    }

    override fun destroy() {
        exitProcess(0)
    }

    override fun list(folder: String, after: String): ByteArray = answer("list", folder) {
        val status = statOrNull(folder)
        if (status == null || !OsConstants.S_ISDIR(status.st_mode)) {
            return@answer FolderPage.encode(emptyList(), after) { null }
        }
        val names = File(folder).list() ?: throw IllegalStateException("cannot list \"$folder\"")
        FolderPage.encode(names.asList(), after) { name ->
            val entry = try {
                Os.lstat("$folder/$name")
            } catch (e: ErrnoException) {
                // Deleted in the meantime.
                if (e.errno == OsConstants.ENOENT) null else throw e
            }
            when {
                entry == null -> null
                OsConstants.S_ISDIR(entry.st_mode) -> FolderEntry(name, isFolder = true, size = 0)
                OsConstants.S_ISREG(entry.st_mode) -> FolderEntry(name, isFolder = false, size = entry.st_size)
                else -> null
            }
        }
    }

    override fun isFolder(path: String): Boolean = answer("open", path) {
        statOrNull(path)?.let { OsConstants.S_ISDIR(it.st_mode) } ?: false
    }

    override fun lastModified(path: String): Long = answer("open", path) {
        (statOrNull(path)?.st_mtime ?: 0) * 1000
    }

    override fun read(path: String, offset: Long, count: Int): ByteArray = answer("read", path) {
        withFile(path, OsConstants.O_RDONLY) { file ->
            val buffer = ByteArray(count.coerceIn(0, MAX_PIECE))
            var filled = 0
            while (filled < buffer.size) {
                val read = Os.pread(file, buffer, filled, buffer.size - filled, offset + filled)
                if (read <= 0) break
                filled += read
            }
            if (filled == buffer.size) buffer else buffer.copyOf(filled)
        }
    }

    override fun firstNotWritable(paths: Array<String>): String? = paths.firstOrNull { path ->
        answer("open", path) {
            // A new file needs a folder that accepts it: the first one that already exists.
            val existing = generateSequence(File(path)) { it.parentFile }.first { statOrNull(it.path) != null }
            val needed = if (existing.path == path) OsConstants.W_OK else OsConstants.W_OK or OsConstants.X_OK
            try {
                !Os.access(existing.path, needed)
            } catch (e: ErrnoException) {
                true
            }
        }
    }

    override fun beginWrite(path: String) = answer("write", path) {
        val existing = statOrNull(path)
        if (existing != null) {
            // In place: the file keeps its owner, so the emulator can open it as before.
            check(OsConstants.S_ISREG(existing.st_mode)) { "\"$path\" is not a file" }
            withFile(path, OsConstants.O_WRONLY or OsConstants.O_TRUNC) { }
            return@answer
        }

        val appFolder = appFolderOf(path)
        val missingFolders = generateSequence(File(path).parentFile) { it.parentFile }
            .takeWhile { statOrNull(it.path) == null }
            .toList()
            .asReversed()
        val created = ArrayList<File>()
        try {
            for (folder in missingFolders) {
                Os.mkdir(folder.path, FOLDER_RIGHTS)
                created += folder
                giveToEmulator(folder.path, appFolder, FOLDER_RIGHTS, EmulatorAccess.READ_WRITE_ENTER)
            }
            withFile(path, OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_EXCL) { }
            created += File(path)
            giveToEmulator(path, appFolder, FILE_RIGHTS, EmulatorAccess.READ_WRITE)
        } catch (e: Exception) {
            created.asReversed().forEach { it.delete() }
            throw e
        }
    }

    override fun write(path: String, offset: Long, content: ByteArray) = answer("write", path) {
        withFile(path, OsConstants.O_WRONLY) { file ->
            var done = 0
            while (done < content.size) {
                done += Os.pwrite(file, content, done, content.size - done, offset + done)
            }
            // Without this Android writes later: a phone that turns off meanwhile has an empty save.
            Os.fsync(file)
        }
    }

    override fun deleteFile(path: String) = answer("delete", path) {
        try {
            if (!OsConstants.S_ISDIR(Os.lstat(path).st_mode)) Os.remove(path)
        } catch (e: ErrnoException) {
            if (e.errno != OsConstants.ENOENT && e.errno != OsConstants.ENOTDIR) throw e
        }
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    /** Rights of the folder of the app where [path] is, null for places that are of no app. */
    private fun appFolderOf(path: String): FileRights? {
        val folder = AccessRules.appFolder(path) ?: return null
        val rights = statOrNull(folder)?.let(::rightsOf)
            ?: throw IllegalStateException("the folder of the emulator does not exist: install and open the emulator first")
        check(EmulatorAccess.isApp(rights.uid) || AccessRules.cardOf(path) != null && EmulatorAccess.isByName(rights)) {
            "the folder \"$folder\" does not belong to an installed app"
        }
        return rights
    }

    private fun rightsOf(status: StructStat) = FileRights(status.st_uid, status.st_gid, status.st_mode)

    /**
     * Makes sure that the emulator can use something just created here. As root this gives
     * it away, like RootAccessHelper does; "shell" cannot, and relies on the access list of
     * the folder. In both cases the result is checked, and this throws if it is not enough.
     *
     * @param appFolder what [appFolderOf] gives: its owner is the emulator, except on some cards
     */
    private fun giveToEmulator(path: String, appFolder: FileRights?, rights: Int, needed: Int) {
        if (appFolder == null) return
        if (!EmulatorAccess.isApp(appFolder.uid)) {
            check(EmulatorAccess.canUseByName(appFolder, rightsOf(Os.stat(path)), needed)) { NOT_USABLE }
            return
        }
        val app = appFolder.uid
        if (Os.getuid() == 0) {
            // Some storage systems refuse these changes and set the owner by themselves.
            runCatching { Os.chown(path, app, app) }
            runCatching { Os.chmod(path, rights) }
            runCatching { ProcessBuilder("restorecon", "-F", path).start().waitFor() }
        }
        check(EmulatorAccess.canUse(app, rightsOf(Os.stat(path)), accessListOf(path), needed)) { NOT_USABLE }
    }

    /**
     * Newer kernels tell that a file in the shared storage has a list, but not what is in it:
     * asking for the content gives "no data" there, so that answer alone proves nothing.
     */
    private fun accessListOf(path: String): EmulatorAccess.AccessList {
        val content = try {
            Os.getxattr(path, ACCESS_LIST)
        } catch (e: ErrnoException) {
            null
        }
        if (content != null && content.isNotEmpty()) return EmulatorAccess.AccessList.Known(content)
        val hasNone = try {
            ACCESS_LIST !in Os.listxattr(path)
        } catch (e: ErrnoException) {
            false
        }
        return if (hasNone) EmulatorAccess.AccessList.None else EmulatorAccess.AccessList.Hidden
    }

    /** null when there is nothing at [path]. Throws when the system does not let us look. */
    private fun statOrNull(path: String): StructStat? = try {
        Os.stat(path)
    } catch (e: ErrnoException) {
        if (e.errno == OsConstants.ENOENT || e.errno == OsConstants.ENOTDIR) null else throw e
    }

    private inline fun <T> withFile(path: String, flags: Int, use: (FileDescriptor) -> T): T {
        val file = Os.open(path, flags, FILE_RIGHTS)
        val result = try {
            use(file)
        } catch (e: Throwable) {
            runCatching { Os.close(file) }
            throw e
        }
        // Closing can report a write that did not reach the storage.
        Os.close(file)
        return result
    }

    /**
     * Only a few kinds of exception can cross to the other process: every problem becomes
     * an IllegalStateException with a readable reason.
     */
    private inline fun <T> answer(action: String, path: String, work: () -> T): T {
        try {
            check(AccessRules.isSavePlace(path)) { "\"$path\" is not a place for saves" }
            return work()
        } catch (e: ErrnoException) {
            val reason = when (e.errno) {
                OsConstants.EACCES, OsConstants.EPERM -> "permission denied"
                OsConstants.ENOSPC, OsConstants.EDQUOT -> "the storage is full"
                OsConstants.ENOENT -> "it does not exist"
                else -> Os.strerror(e.errno)
            }
            throw IllegalStateException("cannot $action \"$path\": $reason")
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException("cannot $action \"$path\": ${e.message}")
        }
    }

    companion object {
        /** Biggest piece of a file in one call. */
        const val MAX_PIECE = 256 * 1024

        private const val NOT_USABLE = "the emulator would not be able to open it, so it was not created"
        private const val ACCESS_LIST = "system.posix_acl_access"
        private val FOLDER_RIGHTS = "770".toInt(8)
        private val FILE_RIGHTS = "660".toInt(8)
    }
}
