package com.savestate.app.data.emulators

import com.savestate.app.data.BackupArchive
import com.savestate.app.data.BackupProblem
import com.savestate.app.data.SaveRestorer
import com.savestate.app.data.SaveSelection
import com.savestate.app.data.TestFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

/** Some emulators keep the saves next to the ROMs: a ROM is never copied, changed or deleted. */
class RomFolderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val emulators = listOf("melonDS", "WatermelonDS")

    private fun backup(folder: TestFolder, selection: SaveSelection?): File {
        val files = folder.listFiles(selection?.searchesSubfolders ?: true).filter { selection?.includes(it.path) ?: true }
        val zip = temp.newFile()
        BackupArchive.verify(zip, BackupArchive.write(zip, "{}", folder, files, "Games", 6))
        return zip
    }

    private fun restore(backup: File, folder: TestFolder, selection: SaveSelection) = ZipFile(backup).use { zip ->
        val plan = SaveRestorer.plan(zip.entries().toList(), selection, "Games") { false }
        val files = SaveRestorer.extract(zip, plan, temp.newFolder())
        SaveRestorer.replaceFiles(folder, files, folder.files.keys.toList(), File(temp.root, "safety"), "{}")
        plan.leftOut
    }

    @Test
    fun noRomIsASaveFile() {
        for (emulator in emulators) {
            val selection = SaveSelection("Zelda", emulator)
            for (rom in listOf("nds", "NDS", "dsi", "ids", "zip", "7z", "gba", "app", "rar", "bin")) {
                assertFalse("$emulator $rom", selection.includes("Zelda.$rom"))
            }
            for (save in listOf("Zelda.sav", "Zelda.ml0", "Zelda.ml8")) assertTrue(save, selection.includes(save))
        }
        assertFalse(SaveSelection("Zelda", "melonDS").includes("Zelda.srm"))
        assertTrue(SaveSelection("Zelda", "WatermelonDS").includes("Zelda.srm"))
    }

    /** Every emulator that can be pointed at a folder of ROMs, with every kind of ROM. */
    @Test
    fun noEmulatorTakesTheRoms() {
        val roms = listOf(
            "nds", "dsi", "gba", "mb", "gb", "gbc", "dmg", "nes", "fds", "unf", "nsf", "sfc", "smc", "swc", "bs", "st", "md", "smd",
            "gen", "sms", "bin", "iso", "cue", "chd", "ccd", "toc", "m3u", "img", "sub", "pce", "sgx", "ws", "wsc", "ngp", "ngc",
            "ngpc", "npc", "lnx", "lyx", "o", "a26", "rom", "mx1", "mx2", "col", "dsk", "d64", "g64", "t64", "tap", "prg", "crt",
            "zip", "7z", "rar", "gno", "ips", "ups", "bps"
        )
        val entries = Emulators.all.filter { it.scanner is RomFolderScanner }
        assertEquals(2 + EmuExEmulators.entries.size, entries.size)
        for (entry in entries) {
            val selection = SaveSelection("Zelda", entry.type.displayName)
            val scanner = entry.scanner as RomFolderScanner
            for (rom in roms + roms.map { it.uppercase() }) {
                assertFalse("${entry.type} $rom", selection.includes("Zelda.$rom"))
                assertEquals("${entry.type} $rom", null, scanner.gameOf("Zelda.$rom"))
            }
        }
    }

    @Test
    fun aBackupHasNoRomAndARestoreKeepsThem() {
        for (emulator in emulators) {
            val selection = SaveSelection("Zelda", emulator)
            val before = mapOf(
                "Zelda.nds" to "rom", "Zelda.zip" to "packed rom", "Zelda.sav" to "save", "Zelda.ml0" to "state",
                "Mario.nds" to "another rom", "Mario.sav" to "another save"
            )
            val games = TestFolder(*before.toList().toTypedArray())
            val zip = backup(games, selection)
            assertEquals(
                setOf("Games/Zelda.sav", "Games/Zelda.ml0", BackupArchive.MANIFEST_PATH),
                ZipFile(zip).use { file -> file.entries().toList().map { it.name }.toSet() }
            )

            games.files["Zelda.sav"] = "changed".toByteArray()
            games.files.remove("Zelda.ml0")
            games.files["Zelda.ml3"] = "newer state".toByteArray()
            assertEquals(emptyList<String>(), restore(zip, games, selection))
            assertEquals(before + ("Zelda.ml3" to "newer state"), games.texts())
        }
    }

    /** A backup made by hand, or by an older app, can have ROMs: they are not written over the real ones. */
    @Test
    fun aRomInABackupIsNotRestored() {
        for (emulator in emulators) {
            val selection = SaveSelection("Zelda", emulator)
            val zip = backup(TestFolder("Zelda.nds" to "bad rom", "Zelda.sav" to "save"), null)
            val games = TestFolder("Zelda.nds" to "rom", "Zelda.sav" to "changed")
            assertEquals(listOf("Zelda.nds"), restore(zip, games, selection))
            assertEquals(mapOf("Zelda.nds" to "rom", "Zelda.sav" to "save"), games.texts())

            val onlyRom = backup(TestFolder("Zelda.nds" to "bad rom"), null)
            assertThrows(BackupProblem::class.java) { restore(onlyRom, games, selection) }
            assertEquals("rom", games.texts()["Zelda.nds"])
        }
    }
}
