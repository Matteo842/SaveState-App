package com.savestate.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.savestate.app.BuildConfig
import com.savestate.app.data.access.PrivilegedSaveFolder
import com.savestate.app.data.access.ProtectedAccess
import com.savestate.app.data.access.StorageCards
import com.savestate.app.data.emulators.Emulators
import com.savestate.app.data.emulators.NumberedFolders
import com.savestate.app.data.emulators.ProtectedScanFolder
import com.savestate.app.data.emulators.SafScanFolder
import com.savestate.app.data.emulators.SaveOwner
import com.savestate.app.data.emulators.ScanFolder
import com.savestate.app.data.model.GameProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Manages backup and restore operations for game save profiles.
 * Reaches the saves through SAF (Storage Access Framework) or, for the profiles in
 * protected folders, through [ProtectedAccess]. The work itself is in small parts without Android types:
 * [SaveSelection], [BackupArchive], [SaveRestorer] and [BackupFolders].
 */
class BackupManager(
    private val context: Context,
    private val settingsManager: SettingsManager,
    private val protectedAccess: ProtectedAccess
) {
    companion object {
        private const val TAG = "BackupManager"
        private const val LEGACY_ROOT_WRAPPER = "root_backup_temp"
    }

    private val documents = SafDocuments(context.contentResolver)
    private val cards = StorageCards(context)

    // Backup and restore share the temporary folder: one at a time.
    private val operationLock = Mutex()

    // Temporary files of the running operation, always deleted at the end.
    private val workDir = File(context.cacheDir, "savestate_work")

    // Copies of the saves that a restore is replacing. Not in the cache: Android can empty
    // the cache at any time, and these can be the only copy.
    private val safetyRoot = File(context.filesDir, "restore_safety")

    // What the old backups contain, by address: reading it again each time is slow.
    private val headerCache = ConcurrentHashMap<String, ArchiveHeader>()

    /**
     * Result of a backup operation
     */
    data class BackupResult(
        val success: Boolean,
        val message: String,
        val backupPath: String? = null,
        val deletedOldBackups: Int = 0
    )

    /**
     * Result of a restore operation
     */
    data class RestoreResult(
        val success: Boolean,
        val message: String
    )

    /**
     * Performs a backup for the given profile.
     *
     * Old backups are deleted only after the new one was written and read back.
     *
     * @param profile The game profile to backup
     * @param maxBackups Maximum number of backups to keep (-1 for unlimited)
     * @param maxSourceSizeMB Maximum source size in MB (0 = unlimited)
     * @param compressionLevel ZIP compression level (0 = none, 6 = standard, 9 = maximum)
     * @param onProgress Optional callback for progress updates (bytesWritten, totalBytes)
     * @return BackupResult with success status and details
     */
    suspend fun performBackup(
        profile: GameProfile,
        maxBackups: Int = 3,
        maxSourceSizeMB: Int = 0,
        compressionLevel: Int = Deflater.DEFAULT_COMPRESSION,
        onProgress: ((Long, Long) -> Unit)? = null
    ): BackupResult = exclusively {
        Log.i(TAG, "Starting backup for profile: '${profile.name}'")
        try {
            // 1. Find the files of this profile
            val source = openSaveFolder(profile)
            val selection = SaveSelection(profile.gameFilePrefix, profile.emulator)
            val files = source.folder.listFiles(selection.searchesSubfolders)
                .filter { selection.includes(it.path) }
            if (files.isEmpty()) {
                throw BackupProblem(
                    "No save files were found for this profile, so no backup was made.\n" +
                        "Check that the game has saved at least once."
                )
            }
            Log.i(TAG, "Found ${files.size} files to back up")

            // 1b. Check source size against limit
            val sourceSize = files.sumOf { it.size }
            if (maxSourceSizeMB > 0 && sourceSize > maxSourceSizeMB.toLong() * 1024L * 1024L) {
                val sizeMB = String.format("%.1f", sourceSize / (1024.0 * 1024.0))
                throw BackupProblem(
                    "Source size (${sizeMB} MB) exceeds the maximum allowed (${maxSourceSizeMB} MB).\n" +
                        "You can increase this limit in Settings."
                )
            }

            // 2. Get backup directory from settings (SAF)
            val backupBase = findBackupBase() ?: throw BackupProblem(
                "Backup folder not configured.\nPlease select a backup folder in Settings."
            )
            storeInterruptedRestores(backupBase)

            // 3. Create the ZIP in the temporary folder and read it back
            val tempZip = File(workDir, "backup.zip")
            // A whole folder is stored inside a folder with its name, as always.
            // Single files and protected folders are stored without it.
            val wrapper = if (profile.gameFilePrefix == null) source.name else ""
            var bytesWritten = 0L
            val written = BackupArchive.write(
                tempZip, buildManifest(profile, wrapper), source.folder, files, wrapper, compressionLevel
            ) { bytes ->
                bytesWritten += bytes
                onProgress?.invoke(bytesWritten, sourceSize)
            }
            BackupArchive.checkHasContent(written)
            BackupArchive.verify(tempZip, written)

            // 4. Copy it to the backup folder
            val newBackup = storeArchive(backupBase, profile.name, profile.id, tempZip)
            val archiveSizeFormatted = formatSize(tempZip.length())
            Log.i(TAG, "Backup archive stored: $newBackup ($archiveSizeFormatted)")

            // 5. Manage old backups (rotation)
            val deletedCount = deleteOldBackups(backupBase, profile, newBackup, maxBackups)

            val compressionLabel = when (compressionLevel) {
                0 -> "None"
                9 -> "Maximum"
                else -> "Standard"
            }
            val message = buildString {
                append("Backup completed! ($archiveSizeFormatted, $compressionLabel)")
                if (deletedCount > 0) {
                    append("\nDeleted $deletedCount old backup(s).")
                }
            }

            BackupResult(
                success = true,
                message = message,
                backupPath = newBackup.toString(),
                deletedOldBackups = deletedCount
            )
        } catch (e: BackupProblem) {
            Log.e(TAG, "Backup not done: ${e.message}", e)
            BackupResult(success = false, message = e.message!!)
        } catch (e: SecurityException) {
            Log.e(TAG, "Security error during backup: ${e.message}", e)
            BackupResult(
                success = false,
                message = "Permission denied: Cannot access save files.\nPlease re-select the save folder."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error during backup: ${e.message}", e)
            BackupResult(
                success = false,
                message = "Backup failed: ${e.message}"
            )
        }
    }

    /**
     * Lists available backups for a profile.
     *
     * @param profile The profile to list backups for
     * @param allProfiles Every existing profile: the backups of the others are left out
     * @return List of backup files sorted by date (newest first)
     */
    suspend fun listBackups(
        profile: GameProfile,
        allProfiles: List<GameProfile>
    ): List<BackupInfo> = withContext(Dispatchers.IO) {
        try {
            val backupBase = findBackupBase() ?: return@withContext emptyList()
            // Not while a restore is running: its safety copy is still in use.
            if (operationLock.tryLock()) {
                try {
                    storeInterruptedRestores(backupBase)
                } finally {
                    operationLock.unlock()
                }
            }
            findBackups(backupBase, profile, allProfiles)
                .map { it.info }
                .sortedByDescending { it.createdAt }
        } catch (e: Exception) {
            Log.e(TAG, "Error listing backups: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * Gets backup count and last backup date for a profile.
     * Empty backups made by old versions do not count.
     */
    suspend fun getBackupStats(profile: GameProfile, allProfiles: List<GameProfile>): Pair<Int, Date?> {
        val backups = listBackups(profile, allProfiles).filter { !it.isEmpty }
        return Pair(backups.size, backups.firstOrNull()?.createdAt)
    }

    /**
     * Performs a restore from a backup archive.
     *
     * The backup is extracted and checked before any save is touched. If writing fails,
     * the previous saves are put back.
     *
     * @param profile The game profile to restore
     * @param backupInfo The backup to restore from
     * @param onProgress Optional callback for progress updates (filesRestored, totalFiles)
     * @return RestoreResult with success status and details
     */
    suspend fun performRestore(
        profile: GameProfile,
        backupInfo: BackupInfo,
        onProgress: ((Int, Int) -> Unit)? = null
    ): RestoreResult = exclusively {
        Log.i(TAG, "Starting restore for profile: '${profile.name}' from: ${backupInfo.fileName}")
        try {
            findBackupBase()?.let { storeInterruptedRestores(it) }

            // 1. Copy the backup to the temporary folder
            val tempZip = File(workDir, "restore.zip")
            try {
                documents.read(Uri.parse(backupInfo.filePath)).use { input ->
                    tempZip.outputStream().use { input.copyTo(it) }
                }
            } catch (e: Exception) {
                throw BackupProblem("Backup file not accessible: ${e.message}", e)
            }

            // 2. Check it, extract it and check every file
            val target = openSaveFolder(profile, canBeMissing = true)
            val selection = SaveSelection(profile.gameFilePrefix, profile.emulator)
            val existing = target.folder.listFiles(selection.searchesSubfolders).map { it.path }
            val (extracted, leftOut) = try {
                ZipFile(tempZip).use { zip ->
                    val manifest = zip.getEntry(BackupArchive.MANIFEST_PATH)?.let { entry ->
                        parseManifest(zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) })
                    }
                    numberedFoldersOf(profile)?.checkBackup(
                        SaveOwner.fromText(manifest?.optString("save_owner")), SaveOwner.fromText(profile.saveOwner)
                    )
                    val wrapper = manifest?.takeIf { it.has("wrapper_folder") }?.getString("wrapper_folder")
                    val plan = SaveRestorer.matchExistingNames(
                        SaveRestorer.plan(zip.entries().toList(), selection, wrapper) { folder ->
                            isLegacyWrapper(folder, profile, target.name, manifest)
                        },
                        existing,
                        alsoBin = wrapper == null
                    )
                    plan.leftOut.forEach { Log.w(TAG, "Not restored, it belongs to another game: $it") }
                    SaveRestorer.extract(zip, plan, File(workDir, "extracted")) to plan.leftOut.size
                }
            } catch (e: ZipException) {
                throw BackupProblem(
                    "This backup is damaged, so it was not restored. Your current saves were not changed.", e
                )
            }
            Log.i(TAG, "Backup checked: ${extracted.size} files to restore")

            // 3. Replace the files, keeping a safety copy until the end
            try {
                SaveRestorer.replaceFiles(
                    folder = target.folder,
                    files = extracted,
                    existing = existing,
                    safetyDir = File(safetyRoot, System.currentTimeMillis().toString()),
                    safetyManifest = buildManifest(profile, wrapper = ""),
                    onProgress = { done, total -> onProgress?.invoke(done, total) }
                )
            } catch (e: RestoreInterrupted) {
                Log.e(TAG, "Restore interrupted: ${e.message}", e)
                throw BackupProblem(explainInterruptedRestore(e), e)
            }

            Log.i(TAG, "Restore completed: ${extracted.size} files")
            RestoreResult(
                success = true,
                message = buildString {
                    append("Restore completed successfully!\n")
                    append("${extracted.size} file(s) restored from:\n'${backupInfo.fileName}'")
                    if (leftOut > 0) append("\n$leftOut file(s) of other games were left out.")
                }
            )
        } catch (e: BackupProblem) {
            Log.e(TAG, "Restore not done: ${e.message}", e)
            RestoreResult(success = false, message = e.message!!)
        } catch (e: SecurityException) {
            Log.e(TAG, "Security error during restore: ${e.message}", e)
            RestoreResult(
                success = false,
                message = "Permission denied: Cannot write to save folder.\nPlease re-select the save folder."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error during restore: ${e.message}", e)
            RestoreResult(
                success = false,
                message = "Restore failed: ${e.message}\nYour current saves were not changed."
            )
        }
    }

    /**
     * Deletes a backup file.
     */
    fun deleteBackup(backupInfo: BackupInfo): Boolean {
        return try {
            val uri = Uri.parse(backupInfo.filePath)
            val docFile = DocumentFile.fromSingleUri(context, uri)
            val deleted = docFile?.delete() ?: false
            Log.d(TAG, "Deleted backup ${backupInfo.fileName}: $deleted")
            deleted
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting backup: ${e.message}", e)
            false
        }
    }

    // ── Save folder ─────────────────────────────────────────────────────

    /** @property name name of the folder on the device, "" for protected folders */
    private class OpenedFolder(val folder: SaveFolder, val name: String)

    /**
     * @param canBeMissing for a restore: the emulator deletes the folder of a game together with
     *        its saves, so a missing one is made again when the first file is written. Protected
     *        folders always work like this, and there a missing folder has no files.
     */
    private fun openSaveFolder(profile: GameProfile, canBeMissing: Boolean = false): OpenedFolder {
        if (profile.requiresRoot) cards.checkInDevice(profile.savePath)
        val numbered = numberedFoldersOf(profile)
            ?: return openFolder(profile, canBeMissing).also { checkFinished(profile, it.folder) }
        // Only the emulator can make these folders: a missing one is never made here.
        val folder = numbered.findFolder(SaveOwner.fromText(profile.saveOwner), scanFolder(profile, profile.savePath)) {
            profile.parentPath?.let { scanFolder(profile, it) }?.folders.orEmpty()
        }
        return openFolder(profile.copy(savePath = folder.address), canBeMissing = false)
    }

    private fun checkFinished(profile: GameProfile, folder: SaveFolder) {
        val selection = SaveSelection(profile.gameFilePrefix, profile.emulator)
        if (selection.folderNames == null || !selection.isUnfinished(folder.listFiles(false).map { it.path })) return
        throw BackupProblem(
            "${profile.emulator} has not finished writing this save, so nothing was done.\n" +
                "If the game is running, close it. If not, start it there once so that it can finish, close it and try again."
        )
    }

    /** @param open gives the folder with this path below the save folder, "" for the save folder itself */
    private fun foldersOf(profile: GameProfile, open: (String) -> SaveFolder): SaveFolder {
        val names = SaveSelection(profile.gameFilePrefix, profile.emulator).folderNames ?: return open("")
        return SomeFolders(open(""), names, open)
    }

    private fun numberedFoldersOf(profile: GameProfile): NumberedFolders? =
        Emulators.named(profile.emulator)?.scanner as? NumberedFolders

    /** null when the folder is missing. */
    private fun scanFolder(profile: GameProfile, address: String): ScanFolder? {
        if (profile.requiresRoot) {
            val files = protectedAccess.filesFor(address)
            return if (files.directoryExists(address)) ProtectedScanFolder(files, address, File(workDir, "protected")) else null
        }
        val folder = DocumentFile.fromTreeUri(context, Uri.parse(address))?.takeIf { it.isDirectory } ?: return null
        return SafScanFolder(documents, folder.uri, folder.name.orEmpty(), folder.lastModified())
    }

    private fun openFolder(profile: GameProfile, canBeMissing: Boolean): OpenedFolder {
        if (profile.requiresRoot) {
            val files = protectedAccess.filesFor(profile.savePath)
            val folder = foldersOf(profile) { below ->
                PrivilegedSaveFolder(files, "${profile.savePath}/$below".trimEnd('/'), File(workDir, "protected"))
            }
            return OpenedFolder(folder, name = "")
        }

        val sourceUri = Uri.parse(profile.savePath)
        var document = DocumentFile.fromTreeUri(context, sourceUri)

        // Fallback: if tree URI fails, try navigating from parent path
        if ((document == null || !document.exists()) && profile.parentPath != null) {
            Log.w(TAG, "fromTreeUri failed for savePath, trying via parentPath")
            document = DocumentFile.fromTreeUri(context, Uri.parse(profile.parentPath))
                ?.takeIf { it.exists() }
                ?.findFile(lastFolderIn(profile.savePath))
        }

        if (document == null || !document.isDirectory) {
            cards.checkInDevice(profile.savePath)
            if (canBeMissing) missingSaveFolder(profile, sourceUri)?.let { return it }
            throw BackupProblem(
                "The save folder cannot be opened.\n" +
                    "It may have been moved or deleted, or the permission was removed."
            )
        }
        val name = document.name ?: lastFolderIn(profile.savePath)
        return OpenedFolder(foldersOf(profile) { SafSaveFolder(documents, document.uri, it) }, name)
    }

    /** The place where the missing folder has to be, null when nothing of it can be opened. */
    private fun missingSaveFolder(profile: GameProfile, saveFolder: Uri): OpenedFolder? {
        val name = lastFolderIn(profile.savePath)
        val picked = SafDocuments.pickedFolderOf(saveFolder)?.takeIf { DocumentsContract.isDocumentUri(context, saveFolder) }
        val fromPicked = picked?.let {
            SafDocuments.pathBelow(DocumentsContract.getDocumentId(it), DocumentsContract.getDocumentId(saveFolder))
        }
        val (existing, path) = when {
            fromPicked != null -> picked to fromPicked
            profile.parentPath != null && profile.parentPath != profile.savePath ->
                Uri.parse(profile.parentPath) to name
            else -> return null
        }
        val folder = DocumentFile.fromTreeUri(context, existing)?.takeIf { it.isDirectory } ?: return null
        Log.w(TAG, "The save folder is missing: \"$path\" will be made again")
        return OpenedFolder(foldersOf(profile) { SafSaveFolder(documents, folder.uri, "$path/$it".trimEnd('/')) }, name)
    }

    /** "content://.../primary%3APSP%2FSAVEDATA" or "/data/.../SAVEDATA" -> "SAVEDATA" */
    private fun lastFolderIn(savePath: String): String =
        Uri.parse(savePath).lastPathSegment.orEmpty().substringAfterLast('/').substringAfterLast(':')

    // ── Backup folder ───────────────────────────────────────────────────

    private class FoundBackup(val uri: Uri, val info: BackupInfo, val owner: BackupFolders.Owner)

    private fun findBackupBase(): Uri? =
        settingsManager.getBackupDocumentFile()?.takeIf { it.exists() }?.uri

    /** The backups that [profile] can see: its own ones and the ones without an owner. */
    private fun findBackups(
        backupBase: Uri,
        profile: GameProfile,
        allProfiles: List<GameProfile>
    ): List<FoundBackup> {
        val otherIds = allProfiles.map { it.id }.filter { it != profile.id }
        val found = ArrayList<FoundBackup>()

        for (folder in documents.children(backupBase).filter { it.isFolder }) {
            val readManifests = BackupFolders.needsManifest(folder.name)
            fun ownerOf(header: ArchiveHeader?) = BackupFolders.ownerOf(
                folder.name, profile.name, profile.id, otherIds
            ) { header?.manifest?.let(::parseManifest)?.optString("profile_id")?.ifEmpty { null } }

            if (!readManifests && ownerOf(null) == BackupFolders.Owner.OTHER) continue
            val files = try {
                documents.children(folder.uri)
            } catch (e: Exception) {
                Log.w(TAG, "Folder '${folder.name}' cannot be listed: ${e.message}")
                continue
            }
            for (file in files.filter { !it.isFolder && BackupFolders.isBackupFile(it.name) }) {
                val header = if (readManifests) readHeader(file) else null
                val owner = ownerOf(header)
                if (owner == BackupFolders.Owner.OTHER) continue
                val info = BackupInfo(
                    fileName = file.name,
                    filePath = file.uri.toString(),
                    createdAt = BackupFolders.backupTime(file.name, file.lastModified),
                    sizeBytes = file.size,
                    isEmpty = header != null && !header.hasSaves
                )
                found += FoundBackup(file.uri, info, owner)
            }
        }
        return found
    }

    /** null when the backup cannot be read. */
    private fun readHeader(file: SafEntry): ArchiveHeader? {
        val key = "${file.uri} ${file.size} ${file.lastModified}"
        headerCache[key]?.let { return it }
        return try {
            BackupArchive.readHeader(documents.read(file.uri)).also { headerCache[key] = it }
        } catch (e: Exception) {
            Log.w(TAG, "Backup '${file.name}' cannot be read: ${e.message}")
            null
        }
    }

    /**
     * Copies a finished ZIP to the folder of the profile and compares the copy with the
     * original. Until then the file is called ".part", so a copy cut in the middle is
     * never listed as a backup.
     */
    private fun storeArchive(backupBase: Uri, profileName: String, profileId: String, archive: File): Uri {
        try {
            val folder = documents.children(backupBase)
                .firstOrNull { it.isFolder && BackupFolders.isFolderOf(it.name, profileId) }?.uri
                ?: documents.createFolder(backupBase, BackupFolders.folderName(profileName, profileId))

            val present = documents.children(folder)
            present.filter { it.name.startsWith("Backup_") && it.name.endsWith(".zip.part") }
                .forEach { runCatching { documents.delete(it.uri) } }

            // The name has the time in it: when it is already taken, use the next second.
            val name = generateSequence(System.currentTimeMillis()) { it + 1000 }
                .map { BackupFolders.archiveName(profileName, Date(it)) }
                .first { candidate -> present.none { it.name == candidate } }

            val part = writeChecked(folder, "$name.part", archive)
            return try {
                documents.rename(part, name)
            } catch (e: Exception) {
                // Some storage providers cannot rename.
                Log.w(TAG, "Cannot rename '$name.part', writing '$name' directly: ${e.message}")
                runCatching { documents.delete(part) }
                writeChecked(folder, name, archive)
            }
        } catch (e: Exception) {
            throw BackupProblem(
                "The backup could not be written to the backup folder, so it was discarded.\n" +
                    "Your older backups were not touched. Check the free space and the folder in Settings.",
                e
            )
        }
    }

    private fun writeChecked(folder: Uri, name: String, archive: File): Uri {
        val file = documents.createFile(folder, name)
        try {
            documents.write(file, archive)
            if (fingerprintOf(documents.read(file)) != fingerprintOf(archive.inputStream())) {
                throw IOException("The copy of the backup is not identical")
            }
            return file
        } catch (e: Exception) {
            runCatching { documents.delete(file) }
            throw e
        }
    }

    /**
     * Deletes the oldest backups of this profile over [maxBackups]. Backups of other
     * profiles, without an owner or empty are not counted and not deleted.
     * A problem here does not make the new backup fail.
     */
    private fun deleteOldBackups(
        backupBase: Uri,
        profile: GameProfile,
        newBackup: Uri,
        maxBackups: Int
    ): Int = try {
        val newId = DocumentsContract.getDocumentId(newBackup)
        val older = findBackups(backupBase, profile, listOf(profile)).filter {
            it.owner == BackupFolders.Owner.THIS_PROFILE && !it.info.isEmpty &&
                DocumentsContract.getDocumentId(it.uri) != newId
        }
        BackupFolders.toRotate(older, maxBackups) { it.info.createdAt }.count { old ->
            try {
                documents.delete(old.uri)
                Log.d(TAG, "Deleted old backup: ${old.info.fileName}")
                true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete old backup: ${old.info.fileName}: ${e.message}")
                false
            }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Old backups cannot be checked: ${e.message}")
        0
    }

    // ── Interrupted restores ────────────────────────────────────────────

    /**
     * A safety copy is still there only when the app was closed during a restore, or when
     * the old saves could not be put back. It becomes a normal backup of its profile, so
     * the user finds it in the list.
     */
    private fun storeInterruptedRestores(backupBase: Uri) {
        for (dir in safetyRoot.listFiles().orEmpty()) {
            val manifestFile = File(dir, SaveRestorer.SAFETY_MANIFEST)
            val copies = File(dir, SaveRestorer.SAFETY_FILES)
            val files = copies.walkTopDown().filter { it.isFile }
                .map { SaveFile(it.relativeTo(copies).invariantSeparatorsPath, it.length()) }
                .toList()
            // Without manifest the restore stopped before changing any save.
            if (!manifestFile.exists() || files.isEmpty()) {
                dir.deleteRecursively()
                continue
            }
            try {
                val text = manifestFile.readText()
                val manifest = JSONObject(text)
                val zip = File(context.cacheDir, "interrupted_restore.zip")
                try {
                    val written = BackupArchive.write(
                        zip, text, LocalCopies(copies), files, wrapper = "", Deflater.DEFAULT_COMPRESSION
                    )
                    BackupArchive.verify(zip, written)
                    storeArchive(
                        backupBase, manifest.getString("profile_name"), manifest.getString("profile_id"), zip
                    )
                } finally {
                    zip.delete()
                }
                dir.deleteRecursively()
                Log.i(TAG, "The saves of an interrupted restore are now a backup")
            } catch (e: Exception) {
                Log.e(TAG, "The saves of an interrupted restore cannot be stored yet: ${e.message}", e)
            }
        }
    }

    /** Only read, to turn a safety copy into a backup. */
    private class LocalCopies(private val dir: File) : SaveFolder {
        override fun listFiles(subfolders: Boolean) = throw UnsupportedOperationException()
        override fun open(path: String) = File(dir, path).inputStream()
        override fun write(path: String, source: File) = throw UnsupportedOperationException()
        override fun delete(path: String) = throw UnsupportedOperationException()
    }

    private fun explainInterruptedRestore(problem: RestoreInterrupted): String {
        val reason = "Restore failed: ${problem.message}"
        if (problem.savesPutBack) return "$reason\nYour previous saves were put back."
        findBackupBase()?.let { storeInterruptedRestores(it) }
        val stored = safetyRoot.listFiles().isNullOrEmpty()
        return "$reason\nSome previous saves could not be put back. " + if (stored) {
            "They were stored as the newest backup of this profile: restore it from the list."
        } else {
            "The app keeps a copy and will add it to the backups of this profile as soon as it can."
        }
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    /** Runs [block] in the background, never together with another backup or restore. */
    private suspend fun <T> exclusively(block: () -> T): T = withContext(Dispatchers.IO) {
        operationLock.withLock {
            deleteTemporaryFiles()
            workDir.mkdirs()
            try {
                block()
            } finally {
                workDir.deleteRecursively()
            }
        }
    }

    /** Also removes what the versions up to 0.9.11 left in the cache. */
    private fun deleteTemporaryFiles() {
        workDir.deleteRecursively()
        context.cacheDir.listFiles().orEmpty()
            .filter {
                it.name in setOf(LEGACY_ROOT_WRAPPER, "root_restore_temp", "restore_temp.zip") ||
                    BackupFolders.isBackupFile(it.name)
            }
            .forEach { it.deleteRecursively() }
    }

    /**
     * Describes the backup inside the ZIP. "wrapper_folder" is new after version 0.9.11:
     * it is the folder of the ZIP that holds the files, "" for none.
     */
    private fun buildManifest(profile: GameProfile, wrapper: String): String =
        JSONObject().apply {
            put("schema", 1)
            put("app_version", BuildConfig.VERSION_NAME)
            put("created_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
            put("profile_name", profile.name)
            put("profile_id", profile.id)
            put("emulator", profile.emulator)
            put("save_path", profile.savePath)
            profile.saveOwner?.let { put("save_owner", it) }
            put("platform", "android")
            put("wrapper_folder", wrapper)
        }.toString(2)

    private fun parseManifest(text: String): JSONObject? = try {
        JSONObject(text)
    } catch (e: Exception) {
        Log.w(TAG, "Manifest not readable: ${e.message}")
        null
    }

    /**
     * Backups made up to version 0.9.11 do not say whether their only top folder is just
     * a wrapper. It is one when it has the name of the save folder or of the profile, when
     * it is the old temporary folder of root backups, and always when the backup was made
     * through SAF.
     */
    private fun isLegacyWrapper(
        folder: String,
        profile: GameProfile,
        saveFolderName: String,
        manifest: JSONObject?
    ): Boolean {
        val oldSavePath = manifest?.optString("save_path").orEmpty()
        return folder == LEGACY_ROOT_WRAPPER ||
            folder == saveFolderName ||
            folder == lastFolderIn(profile.savePath) ||
            folder == lastFolderIn(oldSavePath) ||
            folder == BackupFolders.legacyFolderName(profile.name) ||
            oldSavePath.startsWith("content://")
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> String.format("%.2f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

/**
 * Information about a backup file.
 *
 * @property isEmpty true for a backup without any save file: versions up to 0.9.11 made
 *           them for some emulators and said "completed"
 */
data class BackupInfo(
    val fileName: String,
    val filePath: String,
    val createdAt: Date,
    val sizeBytes: Long,
    val isEmpty: Boolean = false
) {
    /**
     * Formatted size string (e.g., "1.5 MB")
     */
    val formattedSize: String
        get() {
            val kb = sizeBytes / 1024.0
            val mb = kb / 1024.0
            
            return when {
                mb >= 1.0 -> String.format("%.2f MB", mb)
                kb >= 1.0 -> String.format("%.2f KB", kb)
                else -> "$sizeBytes B"
            }
        }
    
    /**
     * Formatted date string.
     */
    val formattedDate: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(createdAt)
}
