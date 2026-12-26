package com.savestate.app.data.emulators

import android.annotation.SuppressLint
import com.savestate.app.data.SaveSelection.Companion.COMMON_ENDINGS
import com.savestate.app.data.model.Emulator

/** The list of the supported emulators: the only place to change to add one. */
@SuppressLint("SdCardPath") // These are folders of other apps.
object Emulators {

    private const val STORAGE = "/storage/emulated/0"

    /** The folder that Android makes for the installed version of the emulator. */
    private const val APP_FILES = "$STORAGE/Android/data/{package}/files"

    private const val CHOSEN_IN_THE_EMULATOR = "It is the folder that you chose when you opened the emulator for the first time."

    // SramProvider.kt and FileSystemSaveStatesRepository.kt of melonDS. .ml0 is the quick state.
    private val melonDs = RomFolderScanner(listOf("\\.sav"), listOf("\\.ml[0-8]"), RomFolderScanner.DS)
    // Its copy WatermelonDS has an option to write .srm in place of .sav.
    private val watermelonDs = RomFolderScanner(listOf("\\.sav", "\\.srm"), listOf("\\.ml[0-8]"), RomFolderScanner.DS)

    // For melonDS and WatermelonDS, which keep the saves in the same way.
    private const val DS_FOLDER = "the folder with your DS games"
    private const val DS_HINT = "The saves are next to the games, unless you turned off \"Save next to ROM file\" in the " +
        "Settings, Save Files: then select the folder that you chose there. Only the saves are copied, never the games. " +
        "If other emulators use the same folder, a \".sav\" file can also be of one of them."

    private const val XBOX_HINT = "Close the emulator before a restore. A save belongs to one Xbox profile: after a new " +
        "installation, a new profile does not see the saves of the old one. Save states are not copied."

    // For Peanuts Native and Banana Native, which make their files so that other apps can only read them.
    private const val SAVES_FOLDER_HINT = "The saves are copied there. Close the game before a backup or a restore.\n" +
        "Without this folder, Shizuku and Shevery can only make backups."

    val all: List<EmulatorEntry> = listOf(
        EmulatorEntry(
            type = Emulator.PPSSPP,
            packages = listOf(
                "org.ppsspp.ppsspp",
                "org.ppsspp.ppssppgold",
                "org.ppsspp.ppsspplegacy",
                "org.ppsspp.ppssppvr"
            ),
            scanner = PpssppScanner,
            folderToPick = "PSP",
            pickHint = "It has the saves (SAVEDATA) and the save states (PPSSPP_STATE).",
            usualFolders = listOf("$STORAGE/PSP"),
            // The user chooses the folder in PPSSPP: a normal one, or this one.
            protectedFolders = listOf("$APP_FILES/PSP"),
            endings = COMMON_ENDINGS + PpssppScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.RETROARCH,
            packages = listOf("com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32", "com.retroarch.quest"),
            scanner = RetroArchScanner,
            folderToPick = "RetroArch",
            pickHint = "Select the folder with \"saves\" and \"states\", or one of the two. " +
                "RetroArch shows where they are in Settings, Directory.",
            usualFolders = listOf("$STORAGE/RetroArch", "$STORAGE/Android/media/{package}/RetroArch"),
            // The version of the Play Store uses the RetroArch folder inside this one.
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".documents", "$APP_FILES/RetroArch"),
            sortsInSubfolders = true
        ),
        EmulatorEntry(
            type = Emulator.DOLPHIN,
            packages = listOf("org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.debug"),
            scanner = DolphinScanner,
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".user", "root")
        ),
        // Dolphin MMJR and MMJR2, two old copies of Dolphin with one package name.
        EmulatorEntry(
            type = Emulator.DOLPHIN,
            packages = listOf("org.dolphinemu.mmjr"),
            scanner = DolphinScanner,
            folderToPick = "mmjr-revamp",
            usualFolders = listOf("$STORAGE/mmjr-revamp")
        ),
        EmulatorEntry(
            type = Emulator.CEMU,
            packages = listOf("info.cemu.cemu", "info.cemu.cemu.debug"),
            scanner = CemuScanner,
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".provider", "root")
        ),
        // WatermelonU, a copy of Cemu for Android that can also keep its saves in another folder.
        // Its provider does not know that folder, and goes on showing the old saves.
        EmulatorEntry(
            type = Emulator.CEMU,
            packages = listOf("info.cemu.cemu.watermelonu"),
            scanner = CemuScanner,
            pickHint = "If you chose a custom folder in WatermelonU (its Settings, Data storage), select that one " +
                "instead: here there are only old saves. Close WatermelonU before a restore.",
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".provider", "root")
        ),
        EmulatorEntry(
            type = Emulator.DUCKSTATION,
            packages = listOf("com.github.stenzek.duckstation"),
            scanner = DuckStationScanner,
            protectedFolders = listOf(APP_FILES),
            endings = COMMON_ENDINGS + DuckStationScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.M64PLUS_FZ,
            packages = listOf(
                "org.mupen64plusae.v3.fzurita",
                "org.mupen64plusae.v3.fzurita.pro",
                "org.mupen64plusae.v3.alpha"
            ),
            scanner = M64PlusScanner,
            folderToPick = "the folder with \"GameData\"",
            pickHint = "Only when M64Plus FZ keeps its data in external storage (its Settings, Data). " +
                "Otherwise the saves are in its private folder, which only root can open.",
            usualFolders = listOf("$STORAGE/M64Plus", "$STORAGE/M64Plus FZ"),
            protectedFolders = listOf(APP_FILES, "/data/data/{package}/files"),
            endings = COMMON_ENDINGS + M64PlusScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.CITRA,
            packages = listOf("org.citra.citra_emu", "org.citra.citra_emu.canary"),
            scanner = ThreeDsScanner,
            folderToPick = "citra-emu",
            pickHint = "The folder with \"sdmc\" and \"states\". $CHOSEN_IN_THE_EMULATOR",
            usualFolders = listOf("$STORAGE/citra-emu"),
            endings = COMMON_ENDINGS + ThreeDsScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.AZAHAR,
            // GitHub and Play Store
            packages = listOf(
                "org.azahar_emu.azahar",
                "org.azahar_emu.azahar.debug",
                "io.github.lime3ds.android",
                "io.github.lime3ds.android.debug"
            ),
            scanner = ThreeDsScanner,
            folderToPick = "the folder with \"sdmc\" and \"states\"",
            pickHint = CHOSEN_IN_THE_EMULATOR,
            endings = COMMON_ENDINGS + ThreeDsScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.DRASTIC,
            packages = listOf("com.dsemu.drastic"),
            scanner = DraSticScanner,
            folderToPick = "DraStic",
            pickHint = "It has the saves (backup) and the save states (savestates).",
            usualFolders = listOf("$STORAGE/DraStic"),
            endings = COMMON_ENDINGS + DraSticScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.MELONDS,
            packages = listOf(
                "me.magnum.melonds",
                "me.magnum.melonds.dev",
                "me.magnum.melonds.nightly",
                "me.magnum.melonds.nightly.dev"
            ),
            scanner = melonDs,
            folderToPick = DS_FOLDER,
            pickHint = DS_HINT,
            // Only for a game opened from another app, or with the save states set to "internal".
            protectedFolders = listOf("$APP_FILES/saves", "$APP_FILES/savestates"),
            endings = melonDs.endings
        ),
        EmulatorEntry(
            type = Emulator.WATERMELONDS,
            // GitHub, Play Store, and the test versions
            packages = listOf(
                "me.magnum.melondualds",
                "me.magnum.melondualds.playstore",
                "me.magnum.melondualds.nightly",
                "me.magnum.melondualds.dev"
            ),
            scanner = watermelonDs,
            folderToPick = DS_FOLDER,
            pickHint = DS_HINT,
            protectedFolders = listOf("$APP_FILES/saves", "$APP_FILES/savestates"),
            endings = watermelonDs.endings
        ),
        EmulatorEntry(
            type = Emulator.FLYCAST,
            packages = listOf("com.flycast.emulator", "com.reicast.emulator"),
            scanner = FlycastScanner,
            protectedFolders = listOf(APP_FILES),
            endings = FlycastScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.LEMUROID,
            packages = listOf("com.swordfish.lemuroid", "com.swordfish.lemuroid.debug"),
            scanner = LemuroidScanner,
            protectedFolders = listOf(APP_FILES),
            endings = LemuroidScanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.PIZZA_BOY,
            // Game Boy Advance, then Game Boy and Game Boy Color
            packages = listOf(
                "it.dbtecno.pizzaboygba",
                "it.dbtecno.pizzaboygbapro",
                "it.dbtecno.pizzaboy",
                "it.dbtecno.pizzaboypro"
            ),
            scanner = PizzaBoyScanner,
            protectedFolders = listOf(APP_FILES),
            endings = PizzaBoyScanner.ENDINGS
        ),
        // Also AetherSX2: they have the same package name, so they can only be one entry.
        EmulatorEntry(
            type = Emulator.NETHERSX2,
            packages = listOf("xyz.aethersx2.android", "xyz.aethersx2.tturnip"),
            scanner = Ps2Scanner,
            protectedFolders = listOf(APP_FILES),
            endings = COMMON_ENDINGS + Ps2Scanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.ARMSX2,
            // Play Store, GitHub, and the daily builds
            packages = listOf("come.nanodata.armsx2", "com.armsx2", "com.armsx2.nightly"),
            scanner = Ps2Scanner,
            folderToPick = "the folder with \"memcards\" and \"sstates\"",
            pickHint = "Only when you chose \"Custom folder\" as App Data Folder in the setup of ARMSX2. " +
                "The version of the Play Store cannot do it: its saves are always in Android/data.",
            // The third choice in ARMSX2 is the same folder on an SD card: SaveFinder looks there too.
            protectedFolders = listOf(APP_FILES),
            endings = COMMON_ENDINGS + Ps2Scanner.ENDINGS
        ),
        EmulatorEntry(
            type = Emulator.APS3E,
            packages = listOf("aenu.aps3e", "aenu.aps3e.premium"),
            scanner = Ps3Scanner,
            protectedFolders = listOf("$APP_FILES/aps3e"),
            provider = OwnProvider(".provider", "root")
        ),
        EmulatorEntry(
            type = Emulator.ARMSX3,
            // GitHub and Play Store
            packages = listOf("com.armsx3", "com.armsx3.play"),
            scanner = Ps3Scanner,
            folderToPick = "the folder with \"config\"",
            pickHint = "Only when you chose \"Custom folder\" as App Data Folder in the setup of ARMSX3. " +
                "The version of the Play Store cannot do it: its saves are always in Android/data.",
            // The version of the Play Store has an own provider, but not here: the id of its main
            // folder is an empty text, which Android cannot put in an address, so the folder
            // cannot be opened.
            protectedFolders = listOf(APP_FILES)
        ),
        EmulatorEntry(
            type = Emulator.VITA3K,
            packages = listOf("org.vita3k.emulator", "org.vita3k.emulator.debug"),
            scanner = Vita3kScanner,
            folderToPick = "the folder with \"ux0\"",
            pickHint = "Only when you changed the Emulated System Storage Folder in Vita3K. " +
                "Otherwise the saves are in Android/data.",
            protectedFolders = listOf(APP_FILES)
        ),
        EmulatorEntry(
            type = Emulator.YUZU,
            packages = listOf("org.yuzu.yuzu_emu", "org.yuzu.yuzu_emu.ea"),
            scanner = SwitchScanner,
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".user", "root")
        ),
        EmulatorEntry(
            type = Emulator.CITRON,
            packages = listOf("org.citron.citron_emu", "org.citron.citron_emu.ea"),
            scanner = SwitchScanner,
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".user", "root")
        ),
        EmulatorEntry(
            type = Emulator.EDEN,
            packages = listOf(
                "dev.eden.eden_emulator",
                "dev.eden.eden_emulator.nightly",
                "dev.eden.eden_nightly",
                "dev.legacy.eden_emulator",
                "dev.legacy.eden_emulator.nightly",
                "com.miHoYo.Yuanshen"
            ),
            scanner = SwitchScanner,
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".user", "root"),
            // Genshin Impact: Eden "Optimized" uses its name to get more speed on some phones.
            onlyWithProvider = setOf("com.miHoYo.Yuanshen")
        ),
        EmulatorEntry(
            type = Emulator.KENJI_NX,
            packages = listOf("org.kenjinx.android", "com.garena.game.codm"),
            scanner = KenjiNxScanner,
            pickHint = "Close Kenji-NX before a restore. After you install it again, start the game there once before " +
                "the restore, so that it makes the save folder of the game.",
            protectedFolders = listOf(APP_FILES),
            provider = OwnProvider(".providers", "root"),
            // Call of Duty Mobile: the "optimized" version uses its name.
            onlyWithProvider = setOf("com.garena.game.codm"),
            savedFiles = KenjiNxScanner.SAVED_FILES
        ),
        EmulatorEntry(
            type = Emulator.PEANUTS_NATIVE,
            packages = listOf("dev.nxnative.android.peanuts"),
            scanner = PeanutsScanner,
            folderToPick = "the \"Saves\" folder set in Peanuts Native",
            pickHint = "Not set yet? In Peanuts Native open Settings, Library, Add folder, Saves, and pick an empty folder. " +
                SAVES_FOLDER_HINT,
            // The name that Peanuts Native suggests.
            usualFolders = listOf("$STORAGE/Switch saves"),
            protectedFolders = listOf("$APP_FILES/saves"),
            parts = PeanutsScanner.PARTS,
            asksForFolder = true
        ),
        EmulatorEntry(
            type = Emulator.BANANA_NATIVE,
            // From version 0.4.0, and before it
            packages = listOf("dev.bananative.app", "dev.bananative.android"),
            scanner = PeanutsScanner,
            folderToPick = "the \"Saves folder\" set in Banana Native",
            pickHint = "Not set yet? In Banana Native 0.4.0 or newer open Settings, System, Folders, Saves folder, and pick an empty " +
                "folder. $SAVES_FOLDER_HINT",
            protectedFolders = listOf("$APP_FILES/saves"),
            parts = PeanutsScanner.PARTS,
            asksForFolder = true
        ),
        // XenDroid and its copy Xendroid+ (.fork), which have the same folders.
        EmulatorEntry(
            type = Emulator.XENDROID,
            packages = listOf("xendroid.compose.fork", "xendroid.compose", "xendroid.compose.debug"),
            scanner = Xbox360Scanner,
            pickHint = XBOX_HINT,
            protectedFolders = listOf("$APP_FILES/compose"),
            provider = OwnProvider(".DocumentsProvider", "root"),
            savedFiles = Xbox360Scanner.SAVED_FILES
        ),
        EmulatorEntry(
            type = Emulator.AX360E,
            packages = listOf("aenu.ax360e.free", "aenu.ax360e"),
            scanner = Xbox360Scanner,
            pickHint = XBOX_HINT,
            protectedFolders = listOf("$APP_FILES/ax360e"),
            provider = OwnProvider(".DocumentsProvider", "root"),
            savedFiles = Xbox360Scanner.SAVED_FILES
        )
    ) + EmuExEmulators.entries

    /**
     * How the files of an emulator are named, for the name written in a profile. null for the
     * ones that are not in the list any more (mGBA): their profiles still work.
     */
    fun named(displayName: String): EmulatorEntry? = all.firstOrNull { it.type.displayName == displayName }
}
