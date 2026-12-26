package com.savestate.app.data.emulators

import com.savestate.app.data.model.Emulator

/**
 * Snes9x EX+ and the ".emu" series by Robert Broglia: one app for each console, all built in the
 * same way. The saves are next to the ROMs, or in a folder chosen by the user, or in the
 * "App Folder", which is Android/data/<package>/files/EmuEx/<console>/saves.
 *
 * The extensions are of each app, from stateFilename and loadBackupMemory in its Main.cc. The
 * apps with the core of Mednafen can put the MD5 of the game before the extension.
 *
 * An app can have more autosave slots. The main one is a state with a letter in place of the
 * number; the others are in <ROM>/saves/<slot>, with the names "auto" (saves) and "auto-00"
 * (states, with the extensions of stateFilenameExt in its system.ccm).
 *
 * Left out: cheats, settings of one game (.config) and the converted games of NEO.emu (.gno).
 */
object EmuExEmulators {

    private const val MD5 = "(\\.[0-9a-f]{32})?"
    private const val HINT = "The saves are next to the games, unless you changed \"Saves\" in the Options, File Paths, of " +
        "the emulator: then select the folder that you chose there. Only the saves are copied, never the games. If other " +
        "emulators use the same folder, a save can also be of one of them."
    private const val DISK_HINT = " Games on disk keep their saves inside the disk file, which is a game: they are not copied."

    val entries: List<EmulatorEntry> = listOf(
        entry(
            Emulator.SNES9X_EX, "com.explusalpha.Snes9xPlus", "SFC-SNES", RomFolderScanner.SNES,
            saves = listOf("\\.srm", "\\.rtc"), states = listOf("\\.0[0-9a]\\.frz", "-00\\.frz")
        ),
        entry(
            Emulator.GBA_EMU, "com.explusalpha.GbaEmu", "GBA", RomFolderScanner.GBA,
            // "Zelda" and the slot, with nothing between them: "Zelda0.sgm"
            saves = listOf("\\.sav"), states = listOf("[0-9a]\\.sgm", "-00\\.gqs")
        ),
        entry(
            Emulator.GBC_EMU, "com.explusalpha.GbcEmu", "GB", RomFolderScanner.GB,
            saves = listOf("\\.sav", "\\.rtc"), states = listOf("\\.0[0-9a]\\.gqs", "-00\\.sta")
        ),
        entry(
            Emulator.NES_EMU, "com.explusalpha.NesEmu", "FC-NES", RomFolderScanner.NES,
            // .fds.sav: what a game has written on its disk
            saves = listOf("(\\.fds)?\\.sav"), states = listOf("(-00)?\\.fc[0-9s]")
        ),
        entry(
            Emulator.MD_EMU, "com.explusalpha.MdEmu", "MD-Genesis", RomFolderScanner.MD,
            saves = listOf("\\.srm", "\\.brm"), states = listOf("\\.0[0-9a]\\.gp", "-00\\.gp")
        ),
        entry(
            Emulator.PCE_EMU, "com.PceEmu", "PCE-TG16", RomFolderScanner.PCE,
            saves = listOf("$MD5\\.(sav|mg\\d)"), states = listOf("$MD5\\.nc[0-9q]", "-00\\.mca")
        ),
        entry(
            Emulator.SATURN_EMU, "com.explusalpha.SaturnEmu", "Saturn", emptySet(),
            // Memory of the console, of the cartridge, clock, and memory of the arcade games
            saves = listOf("$MD5\\.(bkr|bcr|smpc|seep)"), states = listOf("$MD5\\.nc[0-9q]", "-00\\.mca")
        ),
        entry(
            Emulator.NEO_EMU, "com.explusalpha.NeoEmu", "NeoGeo", emptySet(),
            saves = listOf("\\.nv", "\\.memcard"), states = listOf("\\.0[0-9a]\\.sta", "-00\\.sta")
        ),
        entry(
            Emulator.NGP_EMU, "com.explusalpha.NgpEmu", "NGP", RomFolderScanner.NGP,
            saves = listOf("\\.ngf"), states = listOf("$MD5\\.nc[0-9a]", "-00\\.mca")
        ),
        entry(
            Emulator.SWAN_EMU, "com.explusalpha.SwanEmu", "WS", RomFolderScanner.WS,
            saves = listOf("$MD5\\.sav"), states = listOf("$MD5\\.nc[0-9a]", "-00\\.mca")
        ),
        entry(
            Emulator.LYNX_EMU, "com.explusalpha.LynxEmu", "Lynx", RomFolderScanner.LYNX,
            saves = emptyList(), states = listOf("$MD5\\.nc[0-9a]", "-00\\.mca")
        ),
        entry(
            Emulator.A2600_EMU, "com.explusalpha.A2600Emu", "2600", RomFolderScanner.ATARI_2600,
            // Accessories that remember the scores: the name follows the one of the game directly
            saves = listOf("(savekey|atarivox)_eeprom\\.dat"), states = listOf("\\.0[0-9a]\\.sta", "-00\\.sta")
        ),
        entry(
            Emulator.MSX_EMU, "com.explusalpha.MsxEmu", "MSX", RomFolderScanner.MSX,
            saves = listOf("\\.sram"), states = listOf("\\.0[0-9a]\\.sta", "-00\\.sta"),
            // Memory of the computer
            sharedSaves = setOf("matsushita", "s1985"), hint = HINT + DISK_HINT
        ),
        entry(
            Emulator.C64_EMU, "com.explusalpha.C64Emu", "C64", RomFolderScanner.C64,
            saves = emptyList(),
            states = listOf("(\\.[0-9a]|-00)(\\.(c64sc|c64dtv|c128|scpu64|cbm2|cbm5x0|pet|plus4|vic20))?\\.vsf"),
            hint = HINT + DISK_HINT
        )
    )

    private fun entry(
        type: Emulator, packageName: String, console: String, roms: Set<String>,
        saves: List<String>, states: List<String>, sharedSaves: Set<String> = emptySet(), hint: String = HINT
    ): EmulatorEntry {
        val scanner = RomFolderScanner(saves, states, roms, sharedSaves)
        return EmulatorEntry(
            type = type,
            packages = listOf(packageName),
            scanner = scanner,
            folderToPick = "the folder with your games",
            pickHint = hint,
            protectedFolders = listOf("/storage/emulated/0/Android/data/{package}/files/EmuEx/$console/saves"),
            endings = scanner.endings
        )
    }
}
