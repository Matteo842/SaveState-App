package com.savestate.app.data.emulators

import com.savestate.app.data.SaveSelection
import com.savestate.app.data.model.Emulator

/**
 * The folder that an emulator offers to the other apps through its own DocumentsProvider.
 * It is the best way in: the user only has to confirm the folder, and the app can then also
 * create and delete files, which Shizuku cannot do in Android/data.
 *
 * @property authority ending of its address, after the package name
 * @property rootId COLUMN_ROOT_ID in queryRoots of the provider, not the id of the folder itself: with
 *           a wrong one the picker opens somewhere else. "{package}" stands for the package name
 */
class OwnProvider(val authority: String, val rootId: String)

/**
 * Everything that the app knows about one emulator. In all the texts "{package}" stands for
 * the package name of the installed version.
 *
 * To add an emulator: write its scanner, add one of these to [Emulators.all], and a test
 * with a tree of its folders to ScannersTest.
 *
 * @property type its name is written in the profiles, so it can never change
 * @property packages every version that has the same folders. Each installed one is listed
 * @property scanner finds the saves in one of the folders below
 * @property folderToPick folder that the user can normally pick, in words. null when the
 *           saves are in a place that Android does not let the user pick
 * @property pickHint where that folder is chosen in the emulator, or what is in it. With only a
 *           [provider], what the user has to know about it
 * @property usualFolders places to show first when the user picks a folder
 * @property protectedFolders places to scan with root or Shizuku (see AccessRules). The ones in
 *           Android/data are also looked for on the SD cards (see SaveFinder)
 * @property provider the own provider of the emulator, if it has one
 * @property onlyWithProvider packages with a name that is also of another app: they are the
 *           emulator only when they have the [provider]
 * @property endings what follows the name of the game in the name of its files, for the
 *           emulators that keep many games in one folder (see SaveSelection)
 * @property savedFiles paths of the files to save in a save folder that is all of one game, when
 *           there are others that only the emulator can write. null for all of them
 * @property sortsInSubfolders the files of a game can also be in folders below the save folder
 */
class EmulatorEntry(
    val type: Emulator,
    val packages: List<String>,
    val scanner: SaveScanner,
    val folderToPick: String? = null,
    val pickHint: String? = null,
    val usualFolders: List<String> = emptyList(),
    val protectedFolders: List<String> = emptyList(),
    val provider: OwnProvider? = null,
    val onlyWithProvider: Set<String> = emptySet(),
    val endings: List<String> = SaveSelection.COMMON_ENDINGS,
    val sortsInSubfolders: Boolean = false,
    val savedFiles: Regex? = null
) {
    internal val endingPatterns: List<Regex> by lazy { endings.map { Regex(it, RegexOption.IGNORE_CASE) } }

    fun protectedFoldersOf(packageName: String): List<String> =
        protectedFolders.map { it.replace(PACKAGE, packageName) }

    companion object {
        const val PACKAGE = "{package}"
    }
}
