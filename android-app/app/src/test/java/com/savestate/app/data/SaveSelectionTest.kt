package com.savestate.app.data

import com.savestate.app.data.emulators.DolphinScanner
import com.savestate.app.data.emulators.DraSticScanner
import com.savestate.app.data.emulators.DuckStationScanner
import com.savestate.app.data.emulators.M64PlusScanner
import com.savestate.app.data.emulators.Ps2Scanner
import com.savestate.app.data.emulators.RetroArchScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveSelectionTest {

    private fun accepts(emulator: String, prefix: String, vararg files: String) =
        files.forEach { assertTrue("$prefix must take $it", SaveSelection(prefix, emulator).includes(it)) }

    private fun refuses(emulator: String, prefix: String, vararg files: String) =
        files.forEach { assertFalse("$prefix must not take $it", SaveSelection(prefix, emulator).includes(it)) }

    @Test
    fun duckStation() {
        accepts("DuckStation", "SLUS-00594", "SLUS-00594_1.sav", "SLUS-00594_10.sav", "SLUS-00594_resume.sav")
        refuses("DuckStation", "SLUS-00594", "SLUS-005941_1.sav", "SLUS-00595_1.sav", "savestate_1.sav")
    }

    @Test
    fun netherSx2() {
        val game = "SLUS-20946 (ABCD1234)"
        accepts("NetherSX2", game, "$game.01.p2s", "$game.10.p2s", "$game.resume.p2s")
        refuses("NetherSX2", game, "SLUS-20946 (ABCD1235).01.p2s", "SLUS-20946.01.p2s")
        refuses("NetherSX2", "SLUS-20946", "$game.01.p2s")
    }

    @Test
    fun dolphin() {
        accepts("Dolphin", "GALE01", "GALE01.s01", "GALE01.s10", "GALE01.s01.dtm")
        refuses("Dolphin", "GALE01", "GALE011.s01", "GALE02.s01")
    }

    @Test
    fun retroArch() {
        accepts(
            "RetroArch", "Mario",
            "Mario.srm", "Mario.rtc", "Mario.state", "Mario.state1", "Mario.state12", "Mario.state.auto",
            "Mario.state.png", "Mario.state1.png", "Mario.state.auto.png", "Mario.1.mcr"
        )
        refuses(
            "RetroArch", "Mario",
            "Mario Kart.srm", "Mario Kart.state1", "Mario_1.sav", "Mario.Kart.srm", "Mario", "mario.srm"
        )
    }

    @Test
    fun aDotInTheNameOfAnotherGameIsNotAnExtension() {
        refuses("RetroArch", "Super Mario Bros", "Super Mario Bros. 3.srm", "Super Mario Bros. 3.state")
        refuses("RetroArch", "Dr", "Dr. Mario (USA).srm")
        accepts("RetroArch", "Super Mario Bros. 3", "Super Mario Bros. 3.srm")
        accepts("RetroArch", "Game v1.1", "Game v1.1.srm")
        refuses("RetroArch", "Game v1", "Game v1.1.srm")
    }

    @Test
    fun retroArchSubfolders() {
        val selection = SaveSelection("Mario", "RetroArch")
        assertTrue(selection.searchesSubfolders)
        accepts("RetroArch", "Mario", "Snes9x/Mario.srm", "SNES/Snes9x/Mario.state.auto")
        refuses("RetroArch", "Mario", "Snes9x/Mario Kart.srm", ".trash/Mario.srm", "Mario.srm/other.txt")
    }

    @Test
    fun otherEmulatorsUseOnlyTheirFolder() {
        assertFalse(SaveSelection("GALE01", "Dolphin").searchesSubfolders)
        refuses("Dolphin", "GALE01", "old copies/GALE01.s01")
    }

    @Test
    fun draStic() {
        accepts("DraStic", "Pokemon", "Pokemon.dsv", "Pokemon.dss", "Pokemon.ds0", "Pokemon.dst")
        refuses("DraStic", "Pokemon", "Pokemon Black.dsv", "Pokemon Black.ds0")
    }

    @Test
    fun m64PlusFz() {
        val game = "Dr. Mario 64 (U) [!]"
        accepts("M64Plus FZ", game, "$game.sra", "$game.eep", "$game.st0", "$game.fzs", "$game.fzs.bak")
        refuses("M64Plus FZ", "Dr", "$game.sra")
    }

    @Test
    fun withoutPrefixTheWholeFolderBelongsToTheProfile() {
        val selection = SaveSelection(null, "PPSSPP")
        assertTrue(selection.searchesSubfolders)
        assertTrue(selection.includes("DATA.BIN"))
        assertTrue(selection.includes("sub/.hidden/file0"))
    }

    /** What a scanner finds and calls "game X" must be what the backup of X takes. */
    @Test
    fun agreesWithTheScanners() {
        fun check(emulator: String, file: String, game: String?) {
            assertTrue("$file is not recognized by the scanner", game != null)
            accepts(emulator, game!!, file)
        }
        check("DuckStation", "SLUS-00594_1.sav", DuckStationScanner.getStateGameId("SLUS-00594_1.sav"))
        check("Dolphin", "GALE01.s01", DolphinScanner.getStateGameId("GALE01.s01"))
        "SLUS-20946 (ABCD1234).01.p2s".let { check("NetherSX2", it, Ps2Scanner.getStateGameId(it)) }
        for (file in listOf("Zelda.dsv", "Zelda.dss", "Zelda.ds2", "Zelda.dst")) {
            check("DraStic", file, DraSticScanner.romBaseName(file))
        }
        for (file in listOf("Zelda.sra", "Zelda.mpk", "Zelda.st3", "Zelda.fzs")) {
            check("M64Plus FZ", file, M64PlusScanner.romBaseName(file))
        }
        for (file in listOf("Zelda.srm", "Super Mario Bros. 3.srm", "Zelda.1.mcr", "Zelda.state.auto")) {
            check("RetroArch", file, RetroArchScanner.getSaveBaseName(file))
        }
        for (file in listOf("Zelda.state", "Zelda.state1", "Zelda.state.auto", "Zelda.state.png")) {
            check("RetroArch", file, RetroArchScanner.getStateBaseName(file))
        }
        assertEquals("Zelda", RetroArchScanner.getStateBaseName("Zelda.state1"))
    }
}
