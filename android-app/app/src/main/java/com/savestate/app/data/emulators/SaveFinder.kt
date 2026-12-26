package com.savestate.app.data.emulators

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.savestate.app.data.BackupProblem
import com.savestate.app.data.SafDocuments
import com.savestate.app.data.access.AccessRules
import com.savestate.app.data.access.PrivilegedFiles
import com.savestate.app.data.access.ProtectedAccess
import com.savestate.app.data.access.StorageCards
import com.savestate.app.data.model.DetectedGame
import com.savestate.app.data.model.EmulatorInfo
import java.io.File

/**
 * Looks for the saves of an installed emulator. The scans throw, with a message for the user,
 * when a folder cannot be opened: "nothing found" must mean that there is nothing.
 */
class SaveFinder(private val context: Context, private val protectedAccess: ProtectedAccess) {

    private val documents = SafDocuments(context.contentResolver)
    private val cards = StorageCards(context)

    /** Scans a folder that the user has picked. Call it from a background thread. */
    fun scanPicked(emulator: EmulatorInfo, tree: Uri): List<DetectedGame> {
        val document = DocumentFile.fromTreeUri(context, tree)?.takeIf { it.isDirectory }
            ?: throw BackupProblem("Android does not open it.")
        val folder = SafScanFolder(documents, document.uri, document.name.orEmpty(), document.lastModified())
        return emulator.entry.scanner.scan(folder)
    }

    /**
     * Scans the protected folders of the emulator, through Shizuku, Shevery or root: in the
     * phone, and the same ones on each SD card, where some emulators can keep their data.
     */
    fun scanProtected(emulator: EmulatorInfo): List<DetectedGame> {
        val (private, shared) = emulator.protectedFolders.partition { AccessRules.needsRoot(it) }
        val games = if (shared.isEmpty()) emptyList()
            else protectedAccess.filesFor(shared.first()).let { files ->
                val onCards = cards.mounted().flatMap { card -> shared.mapNotNull { AccessRules.onCard(it, card) } }
                scanAll(emulator, files, shared) +
                    scanAll(emulator, files, onCards).map { it.copy(gameName = "${it.gameName} (SD card)") }
            }
        if (private.isEmpty()) return games
        return games + try {
            scanAll(emulator, protectedAccess.filesFor(private.first()), private)
        } catch (e: BackupProblem) {
            // Without root only a part can be seen: say it, unless there is something to show.
            if (games.isEmpty()) throw e else emptyList()
        }
    }

    private fun scanAll(emulator: EmulatorInfo, files: PrivilegedFiles, paths: List<String>) =
        paths.filter { files.directoryExists(it) }.flatMap {
            emulator.entry.scanner.scan(ProtectedScanFolder(files, it, File(context.cacheDir, "scan")))
        }

    /** Where the folder picker of Android should start, null when there is no good place. */
    fun startOfPicker(emulator: EmulatorInfo): Uri? {
        val entry = emulator.entry
        val usual = entry.usualFolders.map { it.replace(EmulatorEntry.PACKAGE, emulator.packageName) }
            .firstOrNull { File(it).isDirectory }
        if (usual != null) return inSharedStorage(usual)
        if (entry.provider != null && emulator.providerAuthority != null) {
            return DocumentsContract.buildRootUri(
                emulator.providerAuthority,
                entry.provider.rootId.replace(EmulatorEntry.PACKAGE, emulator.packageName)
            )
        }
        // Up to Android 10 these folders can be picked too.
        return emulator.protectedFolders.firstOrNull { !AccessRules.needsRoot(it) }
            ?.takeIf { entry.folderToPick == null }?.let(::inSharedStorage)
    }

    private fun inSharedStorage(path: String): Uri = DocumentsContract.buildDocumentUri(
        "com.android.externalstorage.documents", "primary:" + path.removePrefix("/storage/emulated/0/")
    )
}
