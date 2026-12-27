package com.savestate.app.data

import android.util.Log
import com.savestate.app.data.access.AccessRules
import com.savestate.app.data.access.PrivilegedFiles
import com.topjohnwu.superuser.Shell
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Provides root-privileged file access via libsu for emulators that store
 * saves in protected Android/data/ paths (Dolphin, DuckStation, etc.).
 *
 * All operations run shell commands through `su` and should be called
 * from a background thread.
 */
class RootAccessHelper : PrivilegedFiles {

    companion object {
        private const val TAG = "RootAccessHelper"
    }

    /**
     * Metadata for a file or directory discovered via root shell.
     */
    data class FileInfo(
        val name: String,
        val isDirectory: Boolean,
        val size: Long = 0,
        val lastModified: Long = 0
    )

    /**
     * Check whether the device has root and the user has granted access.
     * Safe to call from any thread; the first call may trigger the
     * Magisk/SuperSU grant dialog.
     */
    fun isRootAvailable(): Boolean {
        return try {
            val result = Shell.cmd("id").exec()
            val isRoot = result.isSuccess && result.out.any { it.contains("uid=0") }
            Log.d(TAG, "Root check: $isRoot (out=${result.out})")
            isRoot
        } catch (e: Exception) {
            Log.e(TAG, "Root check failed: ${e.message}", e)
            false
        }
    }

    /**
     * Test if a directory exists at [path].
     */
    override fun directoryExists(path: String): Boolean {
        val result = Shell.cmd("[ -d '${escapePath(path)}' ] && echo YES").exec()
        return result.isSuccess && result.out.any { it.trim() == "YES" }
    }

    /**
     * List immediate children of [dirPath].
     * Returns empty list if the directory does not exist or is not readable.
     */
    fun listFiles(dirPath: String): List<FileInfo> {
        val escaped = escapePath(dirPath)
        val result = Shell.cmd(
            "ls -la '$escaped' 2>/dev/null"
        ).exec()

        if (!result.isSuccess) {
            Log.w(TAG, "listFiles failed for $dirPath (code=${result.code})")
            return emptyList()
        }

        return parseLsOutput(result.out)
    }

    /**
     * List only directory names inside [dirPath] (non-recursive).
     */
    override fun listDirectories(dirPath: String): List<String> {
        val escaped = escapePath(dirPath)
        val result = Shell.cmd(
            "ls -1 '$escaped' 2>/dev/null"
        ).exec()

        if (!result.isSuccess) return emptyList()

        val dirs = mutableListOf<String>()
        for (name in result.out) {
            val trimmed = name.trim()
            if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") continue
            if (directoryExists("$dirPath/$trimmed")) {
                dirs.add(trimmed)
            }
        }
        return dirs
    }

    /**
     * List only file names inside [dirPath] (non-recursive).
     */
    override fun listFileNames(dirPath: String): List<String> {
        val escaped = escapePath(dirPath)
        val result = Shell.cmd(
            "find '$escaped' -maxdepth 1 -type f -printf '%f\\n' 2>/dev/null"
        ).exec()

        if (!result.isSuccess) {
            // Fallback for devices without GNU find -printf
            val fallback = Shell.cmd(
                "ls -1 '$escaped' 2>/dev/null"
            ).exec()
            if (!fallback.isSuccess) return emptyList()
            return fallback.out
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "." && it != ".." }
                .filter { !directoryExists("$dirPath/$it") }
        }

        return result.out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Count files in a directory (non-recursive).
     */
    override fun countFiles(dirPath: String): Int {
        val escaped = escapePath(dirPath)
        val result = Shell.cmd(
            "find '$escaped' -maxdepth 1 -type f 2>/dev/null | wc -l"
        ).exec()
        return result.out.firstOrNull()?.trim()?.toIntOrNull() ?: 0
    }

    /**
     * List every file below [dirPath] with its size; the paths are relative to [dirPath].
     * A folder that does not exist has no files.
     *
     * @throws IOException if the folder, or a part of it, cannot be listed
     */
    override fun listFilesWithSize(dirPath: String, subfolders: Boolean): List<SaveFile> {
        if (!directoryExists(dirPath)) return emptyList()
        val depth = if (subfolders) "" else "-maxdepth 1"
        val lines = run(
            "( cd '${escapePath(dirPath)}' && find . $depth -type f -exec stat -c '%s %n' {} + )",
            "cannot list '$dirPath'"
        )
        // Each line is "<size> ./<path>"
        return lines.filter { it.isNotEmpty() }.map { line ->
            val size = line.substringBefore(" ./").toLongOrNull()
                ?: throw IOException("cannot list '$dirPath': $line")
            SaveFile(line.substringAfter(" ./"), size)
        }
    }

    /** Reads the file through a copy in [workDir], deleted when the stream is closed. */
    override fun open(path: String, workDir: File): InputStream {
        workDir.mkdirs()
        val copy = File.createTempFile("root", null, workDir)
        try {
            copyToAppFile(path, copy)
            return object : FileInputStream(copy) {
                override fun close() {
                    super.close()
                    copy.delete()
                }
            }
        } catch (e: Exception) {
            copy.delete()
            throw e
        }
    }

    /**
     * Copy the content of a protected file into [dest], a file of this app.
     *
     * The app creates [dest] and root only fills it, so it always belongs to the app.
     * A copy made with `cp -a` keeps the owner, the permissions and the SELinux label of
     * the emulator, and then this app may not be able to open it.
     */
    fun copyToAppFile(sourcePath: String, dest: File) {
        dest.parentFile?.mkdirs()
        dest.outputStream().close()
        run(
            "cat '${escapePath(sourcePath)}' > '${escapePath(dest.absolutePath)}'",
            "cannot read '$sourcePath'"
        )
    }

    /**
     * Write the content of [source], a file of this app, into the protected file
     * [destPath], then fix ownership and SELinux context so the emulator can read its
     * own save. Only this file and the folders created for it are changed.
     *
     * Permission strategy:
     *  1. Resolve numeric UID/GID by walking UP the path tree to avoid issues
     *     with symbolic name resolution on different Android versions.
     *  2. Use Eden's exact native values: 0770 for directories, 0660 for files.
     *  3. Run `restorecon -F` to fix SELinux labels.
     */
    override fun writeFile(source: File, destPath: String) {
        val dst = escapePath(destPath)
        val parent = destPath.substringBeforeLast('/')

        // Resolve owner BEFORE writing.
        // We prefer numeric uid:gid (e.g. "10123:10123") because symbolic
        // names like "u0_a123" may not be resolvable in all shell environments.
        // Fallback chain:
        //   1. Numeric uid:gid from ancestor directory walk
        //   2. Symbolic owner from ancestor directory walk
        //   3. Package UID from `dumpsys package <pkg>` (when all ancestors are root-owned)
        val owner = findAppOwnerNumeric(destPath) ?: findAppOwner(destPath) ?: getPackageUidFromPath(destPath)
        if (owner == null) Log.w(TAG, "writeFile: no owner found for '$destPath' – skipping chown")

        // The emulator may have deleted its folder when the user cleared the saves there.
        val newFolders = generateSequence(parent) { it.substringBeforeLast('/', "") }
            .takeWhile { it.isNotEmpty() && !directoryExists(it) }
            .toList()
        // The card was taken out: root would make the folders in the memory of the phone.
        if (AccessRules.cardOf(destPath) in newFolders) throw IOException("Root: the SD card is not in the device")
        if (newFolders.isNotEmpty()) run("mkdir -p '${escapePath(parent)}'", "cannot create '$parent'")

        run("cat '${escapePath(source.absolutePath)}' > '$dst'", "cannot write '$destPath'")
        // Without this Android writes later: a phone that turns off meanwhile has an empty save.
        Shell.cmd("fsync '$dst' 2>/dev/null || sync").exec()

        newFolders.forEach { giveToApp(it, owner, "770") }
        giveToApp(destPath, owner, "660")
    }

    /** Owner, permissions and SELinux label of one file or folder. Failures are not fatal. */
    private fun giveToApp(path: String, owner: String?, mode: String) {
        val escaped = escapePath(path)
        if (owner != null && !Shell.cmd("chown '$owner' '$escaped' 2>/dev/null").exec().isSuccess) {
            Log.w(TAG, "chown failed (non-fatal): $path")
        }
        Shell.cmd("chmod $mode '$escaped' 2>/dev/null").exec()
        // restorecon is a no-op on non-SELinux devices, so safe to always run.
        Shell.cmd("restorecon -F '$escaped' 2>/dev/null").exec()
    }

    /** Delete one file. Does nothing when it does not exist. */
    override fun deleteFile(path: String) {
        run("[ -d '${escapePath(path)}' ] || rm -f '${escapePath(path)}'", "cannot delete '$path'")
    }

    /** Run a command and return its output, or throw with [problem] when it fails. */
    private fun run(command: String, problem: String): List<String> {
        val result = Shell.cmd(command).exec()
        if (!result.isSuccess) throw IOException("Root: $problem ${result.err.joinToString(" ")}".trim())
        return result.out
    }

    /**
     * Walk UP the ancestor chain of [path] until we find a directory that is
     * NOT owned by root. Returns the owner as a **numeric** "uid:gid" string
     * (e.g. "10123:10123") which is more reliably usable in `chown` across
     * all Android shell environments.
     *
     * Example walk for an Eden save:
     *   /…/Android/data/dev.eden.eden_emulator/files/nand/user/save/<space>/<acct>/<title>/
     *   → <title>  root (just created)
     *   → …        root (just created)
     *   → files    uid=10123 gid=10123  ← FOUND ✓
     *
     * Returns "uid:gid" string, or null if no non-root ancestor is found.
     */
    private fun findAppOwnerNumeric(path: String): String? {
        var current = path
        repeat(15) {
            val escaped = escapePath(current)
            // stat -c '%u:%g' returns numeric uid:gid (e.g. "10123:10123")
            val result = Shell.cmd("stat -c '%u:%g' '$escaped' 2>/dev/null").exec()
            val owner = result.out.firstOrNull()?.trim()
            if (!owner.isNullOrBlank() && !owner.startsWith("0:") && owner != "0:0") {
                Log.d(TAG, "findAppOwnerNumeric: found '$owner' at '$current'")
                return owner
            }
            val parent = current.substringBeforeLast("/")
            if (parent.isEmpty() || parent == current) return null
            current = parent
        }
        return null
    }

    /**
     * Walk UP the ancestor chain of [path] until we find a directory that is
     * NOT owned by root. Returns symbolic "user:group" string as fallback when
     * numeric resolution is unavailable.
     *
     * Returns "user:group" string, or null if no non-root ancestor exists.
     */
    private fun findAppOwner(path: String): String? {
        var current = path
        repeat(15) {
            val escaped = escapePath(current)
            val result = Shell.cmd("stat -c '%U:%G' '$escaped' 2>/dev/null").exec()
            val owner = result.out.firstOrNull()?.trim()
            if (!owner.isNullOrBlank() && !owner.startsWith("root")) {
                Log.d(TAG, "findAppOwner: found '$owner' at '$current'")
                return owner
            }
            val parent = current.substringBeforeLast("/")
            if (parent.isEmpty() || parent == current) return null
            current = parent
        }
        return null
    }

    /**
     * Get the last-modified timestamp (epoch millis) for a path.
     */
    override fun getLastModified(path: String): Long {
        val escaped = escapePath(path)
        val result = Shell.cmd("stat -c %Y '$escaped' 2>/dev/null").exec()
        val seconds = result.out.firstOrNull()?.trim()?.toLongOrNull() ?: return 0L
        return seconds * 1000L
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    /**
     * Last-resort UID resolution: extract the package name from a path of the
     * form `.../Android/data/<package>/...` and query the system package
     * manager for its installed UID.
     *
     * This is needed when the entire NAND directory tree was created by root
     * (all ancestors are uid=0) so [findAppOwnerNumeric] / [findAppOwner]
     * return null.
     *
     * Returns "uid:uid" string (e.g. "10123:10123") or null on failure.
     */
    private fun getPackageUidFromPath(path: String): String? {
        val pkg = extractPackageName(path) ?: return null
        // `dumpsys package <pkg>` outputs a line like: "    userId=10123"
        val result = Shell.cmd("dumpsys package '$pkg' 2>/dev/null | grep 'userId='").exec()
        val line = result.out.firstOrNull { it.contains("userId=") } ?: return null
        val uid = line.substringAfter("userId=").trim().split(Regex("\\s+")).firstOrNull() ?: return null
        if (uid.toLongOrNull() == null) return null
        Log.d(TAG, "getPackageUidFromPath: pkg='$pkg' uid=$uid")
        return "$uid:$uid"
    }

    /**
     * Extracts an Android package name from a path that contains
     * `/Android/data/<package>/` (case-insensitive).
     *
     * Returns null if the path does not match the expected pattern.
     */
    private fun extractPackageName(path: String): String? {
        val regex = Regex("/Android/data/([^/]+)/", RegexOption.IGNORE_CASE)
        return regex.find(path)?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }
    }

    /**
     * Escape single quotes in a file path for safe shell interpolation.
     */
    private fun escapePath(path: String): String =
        path.replace("'", "'\\''")

    /**
     * Parse typical `ls -la` output into [FileInfo] entries.
     * Expected format per line:
     *   drwxrwx--x  3 u0_a123 u0_a123  4096 2025-01-15 10:30 Card A
     *   -rw-rw----  1 u0_a123 u0_a123 12345 2025-01-15 10:30 save.gci
     * The first line ("total N") is skipped.
     */
    private fun parseLsOutput(lines: List<String>): List<FileInfo> {
        val results = mutableListOf<FileInfo>()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("total ")) continue

            val isDir = trimmed.startsWith('d')
            // ls -la columns: perms, links, owner, group, size, date, time, name...
            // Name may contain spaces, so we split up to 8 tokens and join the rest.
            val parts = trimmed.split(Regex("\\s+"), limit = 8)
            if (parts.size < 8) continue

            val name = parts[7]
            if (name == "." || name == "..") continue

            val size = parts[4].toLongOrNull() ?: 0L

            results.add(FileInfo(name = name, isDirectory = isDir, size = size))
        }

        return results
    }
}
