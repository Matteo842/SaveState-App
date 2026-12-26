package com.savestate.app.data.emulators

import com.savestate.app.data.BackupProblem
import com.savestate.app.data.SaveSelection
import com.savestate.app.data.model.DetectedGame
import com.savestate.app.data.model.Emulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Each tree has the names that the source of the emulator uses, except where it says otherwise. */
class ScannersTest {

    private companion object {
        const val MD5 = "0123456789abcdef0123456789abcdef"
    }

    private fun entry(type: Emulator) = Emulators.all.first { it.type == type }

    /** A save as "folder | prefix", with the files that its backup takes. */
    private fun backups(type: Emulator, tree: FakeScanFolder): Map<String, Set<String>> {
        val games = entry(type).scanner.scan(tree)
        val found = games.associate { game ->
            val selection = SaveSelection(game.gameFilePrefix, type.displayName)
            val folder = tree.at(game.savePath)
            val files = folder.allFiles()
                .filter { selection.searchesSubfolders || '/' !in it }
                .filter(selection::includes).toSet()
            assertTrue("${game.gameName}: the scanner finds more files than the backup", files.size >= game.saveCount)
            assertTrue("${game.gameName} has no files", game.saveCount > 0)
            key(game, tree) to files
        }
        assertEquals("two entries for the same files", games.size, found.size)
        return found
    }

    private fun key(game: DetectedGame, tree: FakeScanFolder) =
        listOfNotNull(game.savePath.removePrefix(tree.address).removePrefix("/"), game.gameFilePrefix).joinToString("|")

    private fun names(type: Emulator, tree: FakeScanFolder) = entry(type).scanner.scan(tree).map { it.gameName }.toSet()

    private fun sfo(title: String): ByteArray {
        val key = "TITLE\u0000".toByteArray()
        val value = "$title\u0000".toByteArray()
        val header = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
            .put(byteArrayOf(0, 0x50, 0x53, 0x46)).putInt(0x101).putInt(36).putInt(36 + key.size).putInt(1)
            .putShort(0).putShort(0x204).putInt(value.size).putInt(value.size).putInt(0)
        return ByteArrayOutputStream().apply { write(header.array()); write(key); write(value) }.toByteArray()
    }

    // ── PPSSPP ──────────────────────────────────────────────────────────

    private val psp = FakeScanFolder(
        "PSP",
        "SAVEDATA/UCUS98653DATA00/DATA.BIN", "SAVEDATA/UCUS98653PROFILE00/DATA.BIN",
        "SAVEDATA/ULUS10041/SAVE.BIN", "SAVEDATA/Backup copies/note.txt",
        "PPSSPP_STATE/UCUS98653_1.01_0.ppst", "PPSSPP_STATE/UCUS98653_1.01_0.jpg",
        "PPSSPP_STATE/UCUS98653_1.01_0.undo.ppst", "PPSSPP_STATE/UCUS98653_1.01_0.name.txt",
        "PPSSPP_STATE/UCUS98653_1.01_1.ppst", "PPSSPP_STATE/load_undo.ppst", "SYSTEM/ppsspp.ini",
        contents = mapOf(
            "SAVEDATA/UCUS98653DATA00/PARAM.SFO" to sfo("Syphon Filter"),
            "SAVEDATA/UCUS98653PROFILE00/PARAM.SFO" to sfo("Syphon Filter"),
            "SAVEDATA/HOMEBREW/PARAM.SFO" to sfo("Homebrew")
        )
    )

    @Test
    fun ppssppListsEverySaveFolderAndTheStates() {
        val found = backups(Emulator.PPSSPP, psp)
        assertEquals(
            setOf(
                "SAVEDATA/UCUS98653DATA00", "SAVEDATA/UCUS98653PROFILE00", "SAVEDATA/ULUS10041",
                "SAVEDATA/HOMEBREW", "PPSSPP_STATE|UCUS98653_1.01"
            ),
            found.keys
        )
        assertEquals(5, found.getValue("PPSSPP_STATE|UCUS98653_1.01").size)
        assertEquals(
            setOf(
                "Syphon Filter (DATA00)", "Syphon Filter (PROFILE00)", "ULUS10041", "Homebrew",
                "UCUS98653_1.01 (Save States)"
            ),
            names(Emulator.PPSSPP, psp)
        )
    }

    @Test
    fun ppssppCanBePickedAtEachLevel() {
        val all = entry(Emulator.PPSSPP).scanner.scan(psp).map { it.savePath to it.gameFilePrefix }
        fun scan(folder: ScanFolder) = entry(Emulator.PPSSPP).scanner.scan(folder).map { it.savePath to it.gameFilePrefix }
        assertEquals(all, scan(psp.at("/PSP/SAVEDATA")) + scan(psp.at("/PSP/PPSSPP_STATE")))
        // The folder with "PSP" inside
        val memoryStick = FakeScanFolder("memstick", "PSP/SAVEDATA/ULUS10041/SAVE.BIN", "PSP/PPSSPP_STATE/ULUS10041_1.00_0.ppst")
        assertEquals(2, scan(memoryStick).size)
    }

    // ── RetroArch ───────────────────────────────────────────────────────

    private val retroArch = arrayOf(
        "saves/Snes9x/Zelda.srm", "saves/Zelda.rtc", "saves/GBA/mGBA/Metroid.srm", "saves/Mario.srm",
        "saves/PPSSPP/PSP/SAVEDATA/ULUS10041/PARAM.SFO", "saves/Snes9x/Zelda.png",
        "states/Snes9x/Zelda.state", "states/Snes9x/Zelda.state1", "states/Snes9x/Zelda.state1.png",
        "states/Snes9x/Zelda.state.auto", "states/Snes9x/Zelda.state.auto.png", "config/retroarch.cfg"
    )

    @Test
    fun retroArchFindsTheFilesInTheFoldersOfTheCores() {
        assertEquals(
            mapOf(
                "saves|Zelda" to setOf("Snes9x/Zelda.srm", "Zelda.rtc", "Snes9x/Zelda.png"),
                "saves|Metroid" to setOf("GBA/mGBA/Metroid.srm"),
                "saves|Mario" to setOf("Mario.srm"),
                "states|Zelda" to setOf(
                    "Snes9x/Zelda.state", "Snes9x/Zelda.state1", "Snes9x/Zelda.state1.png",
                    "Snes9x/Zelda.state.auto", "Snes9x/Zelda.state.auto.png"
                )
            ),
            backups(Emulator.RETROARCH, FakeScanFolder("RetroArch", *retroArch))
        )
        // In Android/data the version of the Play Store has one more folder.
        assertEquals(4, backups(Emulator.RETROARCH, FakeScanFolder("files", *retroArch.map { "RetroArch/$it" }.toTypedArray())).size)
    }

    @Test
    fun retroArchWithSavesAndStatesInOneFolder() {
        val tree = FakeScanFolder("my saves", "Zelda.srm", "Zelda.state.auto", "vmu_save_A1.bin")
        assertEquals(setOf("|Zelda", "|vmu_save_A1"), backups(Emulator.RETROARCH, tree).keys)
        assertTrue(names(Emulator.RETROARCH, tree).any { SHARED in it })
    }

    // ── Dolphin ─────────────────────────────────────────────────────────

    private val dolphin = arrayOf(
        "GC/USA/Card A/01-GALE-SuperSmashBros0110290334.gci", "GC/USA/Card A/8P-GMTP-monkey.gci",
        "GC/EUR/Card A/01-GZLP-gczelda.gci", "GC/MemoryCardA.USA.raw", "GC/SRAM.raw", "GC/USA/IPL.bin",
        "Wii/title/00010000/524d4745/data/banner.bin", "Wii/title/00010000/524d4745/content/title.tmd",
        "Wii/title/00010000/52534245/content/title.tmd", "Wii/shared2/sys/SYSCONF",
        "StateSaves/GALE01.s01", "StateSaves/GALE01.s01.dtm", "StateSaves/GALE01.s02", "StateSaves/lastState.sav",
        "Config/Dolphin.ini", "Load/Textures/GALE01/a.png"
    )

    @Test
    fun dolphin() {
        // The name is the one of the app when the folder comes from the provider of Dolphin.
        val tree = FakeScanFolder("Dolphin Emulator", *dolphin)
        assertEquals(
            mapOf(
                "GC|MemoryCardA.USA" to setOf("MemoryCardA.USA.raw"),
                "GC/USA/Card A" to setOf("01-GALE-SuperSmashBros0110290334.gci", "8P-GMTP-monkey.gci"),
                "GC/EUR/Card A" to setOf("01-GZLP-gczelda.gci"),
                "Wii/title/00010000/524d4745/data" to setOf("banner.bin"),
                "StateSaves|GALE01" to setOf("GALE01.s01", "GALE01.s01.dtm", "GALE01.s02")
            ),
            backups(Emulator.DOLPHIN, tree)
        )
        assertEquals(
            setOf(
                "GameCube MemoryCardA.USA, shared by all games", "GameCube USA Card A (GALE, GMTP), shared by all games",
                "GameCube EUR Card A (GZLP)", "Wii - RMGE", "GALE01 (Save States)"
            ),
            names(Emulator.DOLPHIN, tree)
        )
    }

    @Test
    fun dolphinCanBePickedAtEachLevel() {
        val tree = FakeScanFolder("dolphin-emu", *dolphin)
        val levels = mapOf(
            "GC" to 3, "GC/USA" to 1, "GC/USA/Card A" to 1, "StateSaves" to 1, "Wii" to 1, "Wii/title" to 1,
            "Wii/title/00010000" to 1, "Config" to 1, "Load" to 0
        )
        for ((level, count) in levels) {
            assertEquals(level, count, DolphinScanner.scan(tree.at("/dolphin-emu/$level")).size)
        }
    }

    // ── PlayStation ─────────────────────────────────────────────────────

    @Test
    fun duckStation() {
        val tree = FakeScanFolder(
            "files",
            "memcards/shared_card_1.mcd", "memcards/shared_card_2.mcd", "memcards/Ridge Racer (USA)_1.mcd",
            "memcards/SLUS-00594_1.mcd", "savestates/SLUS-00594_1.sav", "savestates/SLUS-00594_resume.sav",
            "savestates/SCUS-94900_resume.sav", "savestates/savestate_1.sav", "savestates/resume.sav", "settings.ini"
        )
        assertEquals(
            mapOf(
                "memcards|shared_card" to setOf("shared_card_1.mcd", "shared_card_2.mcd"),
                "memcards|Ridge Racer (USA)" to setOf("Ridge Racer (USA)_1.mcd"),
                "memcards|SLUS-00594" to setOf("SLUS-00594_1.mcd"),
                "savestates|SLUS-00594" to setOf("SLUS-00594_1.sav", "SLUS-00594_resume.sav"),
                "savestates|SCUS-94900" to setOf("SCUS-94900_resume.sav"),
                "savestates|savestate" to setOf("savestate_1.sav")
            ),
            backups(Emulator.DUCKSTATION, tree)
        )
        assertEquals(2, names(Emulator.DUCKSTATION, tree).count { SHARED in it })
    }

    @Test
    fun netherSx2() {
        val game = "SLUS-20062 (5E115FB6)"
        val tree = FakeScanFolder(
            "files", "memcards/Mcd001.ps2", "memcards/Mcd002.ps2", "sstates/$game.01.p2s", "sstates/$game.resume.p2s",
            "sstates/SLUS-20946 (ABCD1234).resume.p2s", "bios/ps2.bin"
        )
        assertEquals(
            mapOf(
                "memcards" to setOf("Mcd001.ps2", "Mcd002.ps2"),
                "sstates|$game" to setOf("$game.01.p2s", "$game.resume.p2s"),
                "sstates|SLUS-20946 (ABCD1234)" to setOf("SLUS-20946 (ABCD1234).resume.p2s")
            ),
            backups(Emulator.NETHERSX2, tree)
        )
        assertTrue(names(Emulator.NETHERSX2, tree).any { SHARED in it && "Mcd001.ps2" in it })
        // A card can be a folder with files inside.
        assertEquals(1, Ps2Scanner.scan(FakeScanFolder("memcards", "Mcd001.ps2/BASLUS/data")).size)
    }

    private val ps2Game = "SLUS-20062 (5E115FB6)"

    @Test
    fun armsx2WithCardFiles() {
        val tree = FakeScanFolder(
            "files", "memcards/mcd001.ps2", "memcards/mcd002.ps2", "memcards/Old.mc2", "memcards/Old.mc2x",
            "memcards/SLUS-20946.ps2", "memcards/SLUS-20946.ps2x", "memcards/.import.part/x.ps2",
            "memcard-backups/mcd001.ps2/1760000000000-SESSION.zip",
            "bios/ps2.bin", "inis/PCSX2-Android.ini", "covers/SLUS-20062.jpg"
        )
        val all = setOf(
            "mcd001.ps2", "mcd002.ps2", "Old.mc2", "Old.mc2x", "SLUS-20946.ps2", "SLUS-20946.ps2x", ".import.part/x.ps2"
        )
        assertEquals(
            mapOf("memcards" to all, "memcards|SLUS-20946" to setOf("SLUS-20946.ps2", "SLUS-20946.ps2x")),
            backups(Emulator.ARMSX2, tree)
        )
        assertEquals(
            setOf("PS2 memory cards, $SHARED (Old.mc2, SLUS-20946.ps2, mcd001.ps2, mcd002.ps2)", "SLUS-20946 (Memory Card)"),
            names(Emulator.ARMSX2, tree)
        )
        // Outside "memcards" a .bin is not a card.
        assertEquals(emptyList<DetectedGame>(), Ps2Scanner.scan(FakeScanFolder("PS2", "Game.bin", "Other/Game.bin")))
    }

    @Test
    fun armsx2States() {
        val files = listOf(
            "$ps2Game.00.p2s", "$ps2Game.01.p2s", "$ps2Game.01.p2s.backup", "$ps2Game.resume.p2s",
            "$ps2Game.autosave.p2s", "$ps2Game.autosave.2.p2s", "$ps2Game.autosave.5.p2s"
        )
        // Files that are still being written, or set aside for a moment
        val unfinished = listOf("$ps2Game.01.p2s.new", "$ps2Game.autosave.3.p2s.drop", "$ps2Game.autosave.p2s.new.a1b2c3.part")
        // After a crash the backup can be the only file.
        val other = "NM00031 (00000000)"
        val names = files + unfinished + "$other.00.p2s.backup"
        val expected = mapOf("$ps2Game" to files.toSet(), other to setOf("$other.00.p2s.backup"))

        val whole = FakeScanFolder("files", *names.map { "sstates/$it" }.toTypedArray())
        assertEquals(expected.mapKeys { "sstates|${it.key}" }, backups(Emulator.ARMSX2, whole))
        val picked = FakeScanFolder("sstates", *names.toTypedArray())
        assertEquals(expected.mapKeys { "|${it.key}" }, backups(Emulator.ARMSX2, picked))
    }

    private fun iconSys(firstLine: String, secondLine: String): ByteArray {
        val shiftJis = java.nio.charset.Charset.forName("Shift_JIS")
        val first = firstLine.toByteArray(shiftJis)
        return ByteBuffer.allocate(964).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("PS2D".toByteArray()).putShort(0).putShort(first.size.toShort())
            position(0xC0)
            put(first).put(secondLine.toByteArray(shiftJis))
        }.array()
    }

    /** ARMSX2 gives no ".ps2" to the name of a folder card: only the superblock tells what it is. */
    @Test
    fun armsx2WithAFolderCard() {
        val gta = "BASLUS-20062GTA30"
        val tree = FakeScanFolder(
            "files", "memcards/mcd001.ps2",
            "memcards/My card/_pcsx2_superblock",
            "memcards/My card/$gta/_pcsx2_index", "memcards/My card/$gta/_pcsx2_meta/GTA3sf1.b",
            "memcards/My card/$gta/GTA3sf1.b",
            "memcards/My card/BASLUS-20946DATA1/_pcsx2_index", "memcards/My card/BASLUS-20946DATA1/save",
            "memcards/My card/BADATA-SYSTEM/history",
            "memcards/My card/_pcsx2_deleted_BASLUS-20946DATA1/save",
            "memcards/Empty.ps2/_pcsx2_superblock",
            contents = mapOf("memcards/My card/$gta/icon.sys" to iconSys("ＧＴＡ３", "Ｌｉｂｅｒｔｙ　Ｃｉｔｙ"))
        )
        val found = backups(Emulator.ARMSX2, tree)
        val everything = tree.folder("memcards") as FakeScanFolder
        assertEquals(
            mapOf(
                "memcards" to everything.allFiles().toSet(),
                "memcards/My card/$gta" to setOf("_pcsx2_index", "_pcsx2_meta/GTA3sf1.b", "GTA3sf1.b", "icon.sys"),
                "memcards/My card/BASLUS-20946DATA1" to setOf("_pcsx2_index", "save")
            ),
            found
        )
        assertEquals(
            setOf(
                "PS2 memory cards, $SHARED (Empty.ps2, My card, mcd001.ps2)",
                "GTA3 Liberty City ($gta in My card)", "BASLUS-20946DATA1 in My card"
            ),
            names(Emulator.ARMSX2, tree)
        )
        // The user can also pick the card itself.
        val card = tree.at("/files/memcards/My card")
        assertEquals(
            setOf("", gta, "BASLUS-20946DATA1"),
            backups(Emulator.ARMSX2, card).keys
        )
    }

    @Test
    fun ps2TitlesThatCannotBeRead() {
        assertEquals(null, Ps2Scanner.titleIn(ByteArray(964)))
        assertEquals(null, Ps2Scanner.titleIn("PS2D".toByteArray()))
        assertEquals(null, Ps2Scanner.titleIn(iconSys("", "")))
        // A wrong place for the second line
        assertEquals("GTA3", Ps2Scanner.titleIn(iconSys("ＧＴＡ３", "").also { it[7] = 0x7F }))
    }

    // ── Nintendo ────────────────────────────────────────────────────────

    /** DraStic is not open source: these names come from its users. */
    @Test
    fun draSticKeepsSavesAndStatesApart() {
        val tree = FakeScanFolder(
            "DraStic", "backup/Zelda.dsv", "savestates/Zelda_0.dss", "savestates/Zelda_1.dss", "savestates/Zelda.ds2",
            "savestates/Mario.dst", "config/drastic.cfg"
        )
        assertEquals(
            mapOf(
                "backup|Zelda" to setOf("Zelda.dsv"),
                "savestates|Zelda" to setOf("Zelda_0.dss", "Zelda_1.dss", "Zelda.ds2"),
                "savestates|Mario" to setOf("Mario.dst")
            ),
            backups(Emulator.DRASTIC, tree)
        )
        assertEquals(setOf("Zelda", "Zelda (Save States)", "Mario (Save States)"), names(Emulator.DRASTIC, tree))
    }

    @Test
    fun m64PlusHasOneFolderForEachGame() {
        val mario = "SUPER MARIO 64 U 20B854B239203BAF6C961B850A4A51A2"
        val zelda = "5BD1FE107BF8106B2AB6650ABECD54D6"
        val tree = FakeScanFolder(
            "M64Plus",
            "GameData/$mario/SramData/SUPER MARIO 64.eep", "GameData/$mario/SramData/SUPER MARIO 64.mpk",
            "GameData/$mario/SlotSaves/SUPER MARIO 64.st0", "GameData/$mario/AutoSaves/2026-12-24-10-00-00.sav",
            "GameData/$mario/CoreConfig/mupen64plus.cfg", "GameData/$mario/UserSaves/",
            "GameData/$zelda/SramData/THE LEGEND OF ZELDA.sra", "CoreConfig/a.cfg"
        )
        assertEquals(
            mapOf(
                "GameData/$mario/SramData" to setOf("SUPER MARIO 64.eep", "SUPER MARIO 64.mpk"),
                "GameData/$mario/SlotSaves" to setOf("SUPER MARIO 64.st0"),
                "GameData/$mario/AutoSaves" to setOf("2026-12-24-10-00-00.sav"),
                "GameData/$zelda/SramData" to setOf("THE LEGEND OF ZELDA.sra")
            ),
            backups(Emulator.M64PLUS_FZ, tree)
        )
        assertEquals(
            setOf(
                "SUPER MARIO 64 (U) (Saves)", "SUPER MARIO 64 (U) (Save States)", "SUPER MARIO 64 (U) (Auto Saves)",
                "THE LEGEND OF ZELDA (Saves)"
            ),
            names(Emulator.M64PLUS_FZ, tree)
        )
        assertEquals(3, M64PlusScanner.scan(tree.at("/M64Plus/GameData/$mario")).size)
        assertEquals(4, M64PlusScanner.scan(tree.at("/M64Plus/GameData")).size)
    }

    @Test
    fun m64PlusWithAllTheGamesInOneFolder() {
        val tree = FakeScanFolder("GameData", "Zelda-5BD1FE10.sra", "Zelda-5BD1FE10.st0", "Zelda-5BD1FE10.pj1.zip", "Mario.eep")
        assertEquals(
            mapOf(
                "|Zelda-5BD1FE10" to setOf("Zelda-5BD1FE10.sra", "Zelda-5BD1FE10.st0", "Zelda-5BD1FE10.pj1.zip"),
                "|Mario" to setOf("Mario.eep")
            ),
            backups(Emulator.M64PLUS_FZ, tree)
        )
    }

    private val zeros = "0".repeat(32)

    @Test
    fun citraAndAzahar() {
        val card = "sdmc/Nintendo 3DS/$zeros/$zeros"
        val tree = FakeScanFolder(
            "My 3DS",
            "$card/title/00040000/00033500/data/00000001/save00.bin", "$card/title/00040000/00033500/data/00000001/sub/a.bin",
            "$card/title/00040000/0011C400/data/00000001/main", "$card/title/00040000/0011C400/content/00000000.app",
            "$card/title/0004000e/00033500/content/00000000.app", "$card/extdata/00000000/000008A0/user/icon",
            "states/0004000000033500.01.cst", "states/0004000000033500.02.cst",
            "states/0004000000033500.movie0123456789ABCDEF.01.cst", "states/000400000011C400.01.cst",
            "nand/data/$zeros/sysdata/00010017/00000000/config", "log/azahar_log.txt"
        )
        for (type in listOf(Emulator.CITRA, Emulator.AZAHAR)) assertEquals(
            mapOf(
                "$card/title/00040000/00033500" to setOf("data/00000001/save00.bin", "data/00000001/sub/a.bin"),
                // Without the installed game
                "$card/title/00040000/0011C400/data" to setOf("00000001/main"),
                "$card/extdata/00000000/000008A0" to setOf("user/icon"),
                "states|0004000000033500" to setOf(
                    "0004000000033500.01.cst", "0004000000033500.02.cst",
                    "0004000000033500.movie0123456789ABCDEF.01.cst"
                ),
                "states|000400000011C400" to setOf("000400000011C400.01.cst")
            ),
            backups(type, tree)
        )
        val levels = mapOf("sdmc" to 3, "sdmc/Nintendo 3DS" to 3, card to 3, "$card/title" to 2, "$card/title/00040000" to 2, "states" to 2)
        for ((level, count) in levels) assertEquals(level, count, ThreeDsScanner.scan(tree.at("/My 3DS/$level")).size)
        assertTrue("3DS-00033500" in names(Emulator.AZAHAR, tree))
    }

    @Test
    fun switchPrefersTheNewPlaceOfASave() {
        val user = "0123456789abcdef0123456789abcdef"
        val save = "nand/user/save"
        val tree = FakeScanFolder(
            "Eden",
            "$save/account/$user/0100A94014A4C000/0/file0", "$save/0000000000000000/$zeros/0100A94014A4C00E/file0",
            "$save/0000000000000000/$zeros/0100000000010000/save.bin", "$save/device/01006F8002326000/0/main.dat",
            "$save/cache/0100000000010000/tmp", "nand/system/Contents/registered/a.nca", "shader/x.bin"
        )
        for (type in listOf(Emulator.EDEN, Emulator.YUZU, Emulator.CITRON)) assertEquals(
            mapOf(
                "$save/account/$user/0100A94014A4C000" to setOf("0/file0"),
                "$save/device/01006F8002326000" to setOf("0/main.dat"),
                "$save/0000000000000000/$zeros/0100000000010000" to setOf("save.bin")
            ),
            backups(type, tree)
        )
        val levels = mapOf(
            "nand" to 3, "nand/user" to 3, save to 3, "$save/account" to 1, "$save/account/$user" to 1, "$save/device" to 1,
            "$save/0000000000000000" to 2, "$save/0000000000000000/$zeros" to 2, "$save/account/$user/0100A94014A4C000" to 1,
            "shader" to 0
        )
        for ((level, count) in levels) assertEquals(level, count, SwitchScanner.scan(tree.at("/Eden/$level")).size)
    }

    // ── Others ──────────────────────────────────────────────────────────

    private fun metaXml(vararg names: Pair<String, String>) = names.joinToString(
        "\n", "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<menu type=\"complex\" access=\"777\">\n", "\n</menu>"
    ) { (language, name) -> "  <longname_$language type=\"string\" length=\"512\">$name</longname_$language>" }

    @Test
    fun cemu() {
        val zelda = "mlc01/usr/save/00050000/101c9500"
        val tree = FakeScanFolder(
            "Cemu", "settings.xml", "$zelda/user/80000001/0/game_data.sav", "$zelda/user/80000002/0/game_data.sav",
            "$zelda/user/common/option.sav", "$zelda/meta/saveinfo.xml",
            // Started but never saved, a game without a name, and a demo
            "mlc01/usr/save/00050000/10101D00/meta/meta.xml", "mlc01/usr/save/00050000/10101D00/user/common/",
            "mlc01/usr/save/00050000/10110E00/user/80000001/a.dat",
            "mlc01/usr/save/00050002/10111000/user/80000001/a.dat",
            // Installed games, settings of the console
            "mlc01/usr/title/00050000/101c9500/code/app.rpx", "mlc01/usr/save/system/act/80000001/account.dat",
            "mlc01/usr/save/00050010/1004a000/user/common/a.dat",
            contents = mapOf(
                "$zelda/meta/meta.xml" to metaXml("ja" to "ゼルダ", "en" to "The Legend of Zelda&#xA;Breath &amp; Wild\n").toByteArray()
            )
        )
        val expected = mapOf(
            zelda to setOf(
                "user/80000001/0/game_data.sav", "user/80000002/0/game_data.sav", "user/common/option.sav",
                "meta/saveinfo.xml", "meta/meta.xml"
            ),
            "mlc01/usr/save/00050000/10110E00" to setOf("user/80000001/a.dat"),
            "mlc01/usr/save/00050002/10111000" to setOf("user/80000001/a.dat")
        )
        assertEquals(expected, backups(Emulator.CEMU, tree))
        assertEquals(
            setOf("The Legend of Zelda Breath & Wild", "10110E00", "10111000"), names(Emulator.CEMU, tree)
        )
        // Each folder on the way can be picked too.
        for ((folder, saves) in listOf("mlc01" to 3, "mlc01/usr" to 3, "mlc01/usr/save" to 3, "mlc01/usr/save/00050000" to 2, zelda to 1)) {
            assertEquals(folder, saves, CemuScanner.scan(tree.at("/Cemu/$folder")).size)
        }
        assertEquals("ゼルダ", CemuScanner.nameIn(metaXml("en" to "", "ja" to "ゼルダ")))
        assertEquals(null, CemuScanner.nameIn("not a meta.xml"))
    }

    @Test
    fun flycast() {
        val tree = FakeScanFolder(
            "files",
            "data/vmu_save_A1.bin", "data/vmu_save_B2.bin", "data/MK-51035_vmu_save_A1.bin", "data/dc_nvmem.bin", "data/dc_boot.bin",
            "data/mvsc2.zip.nvmem", "data/mvsc2.zip.eeprom", "data/initdv3.zip-p1.card", "data/ikaruga.zip-main.nvmem",
            "data/mvsc2.zip", "data/mvsc2.state", "data/Crazy Taxi (USA).state", "data/Crazy Taxi (USA)_1.state",
            "data/Crazy Taxi (USA)_12.state", "data/Crazy Taxi (USA).state.net", "emu.cfg"
        )
        assertEquals(
            mapOf(
                "data|vmu_save" to setOf("vmu_save_A1.bin", "vmu_save_B2.bin"),
                "data|MK-51035" to setOf("MK-51035_vmu_save_A1.bin"),
                "data|mvsc2.zip" to setOf("mvsc2.zip.nvmem", "mvsc2.zip.eeprom"),
                "data|initdv3.zip" to setOf("initdv3.zip-p1.card"),
                "data|ikaruga.zip" to setOf("ikaruga.zip-main.nvmem"),
                "data|mvsc2" to setOf("mvsc2.state"),
                "data|Crazy Taxi (USA)" to setOf("Crazy Taxi (USA).state", "Crazy Taxi (USA)_1.state", "Crazy Taxi (USA)_12.state")
            ),
            backups(Emulator.FLYCAST, tree)
        )
        assertTrue("Memory cards, shared by all games" in names(Emulator.FLYCAST, tree))
    }

    @Test
    fun lemuroid() {
        val tree = FakeScanFolder(
            "files",
            "saves/Zelda.srm", "saves/Zelda II.srm", "states/snes9x/Zelda.sfc.state", "states/snes9x/Zelda.sfc.state.metadata",
            "states/snes9x/Zelda.sfc.slot1", "states/snes9x/Zelda.sfc.slot1.metadata", "states/mgba/Metroid.gba.slot4",
            "state-previews/snes9x/Zelda.sfc.slot1.jpg", "roms/Zelda.sfc"
        )
        assertEquals(
            mapOf(
                "saves|Zelda" to setOf("Zelda.srm"),
                "saves|Zelda II" to setOf("Zelda II.srm"),
                "states/snes9x|Zelda.sfc" to setOf(
                    "Zelda.sfc.state", "Zelda.sfc.state.metadata", "Zelda.sfc.slot1", "Zelda.sfc.slot1.metadata"
                ),
                "states/mgba|Metroid.gba" to setOf("Metroid.gba.slot4")
            ),
            backups(Emulator.LEMUROID, tree)
        )
    }

    /** Pizza Boy is not open source: these names come from the guide of an app that reads its saves. */
    @Test
    fun pizzaBoy() {
        val tree = FakeScanFolder("files", "pizzaboygba/save/Metroid.sav", "pizzaboygba/save/Zelda.sav", "pizzaboygba/skin/a.png")
        val found = mapOf("pizzaboygba/save|Metroid" to setOf("Metroid.sav"), "pizzaboygba/save|Zelda" to setOf("Zelda.sav"))
        assertEquals(found, backups(Emulator.PIZZA_BOY, tree))
        for (level in listOf("pizzaboygba", "pizzaboygba/save")) {
            assertEquals(level, 2, PizzaBoyScanner.scan(tree.at("/files/$level")).size)
        }
    }

    @Test
    fun vita3k() {
        val saves = "vita/ux0/user/00/savedata"
        val tree = FakeScanFolder(
            "files", "$saves/PCSE00120/data.bin", "$saves/PCSB00001/slot/data.bin", "$saves/PCSB00002/", "vita/ux0/app/PCSB00001/eboot.bin",
            contents = mapOf(
                "vita/ux0/app/PCSE00120/sce_sys/param.sfo" to sfo("Persona 4 Golden"),
                "$saves/PCSB00001/sce_sys/param.sfo" to sfo("Uncharted")
            )
        )
        assertEquals(
            mapOf("$saves/PCSE00120" to setOf("data.bin"), "$saves/PCSB00001" to setOf("slot/data.bin", "sce_sys/param.sfo")),
            backups(Emulator.VITA3K, tree)
        )
        assertEquals(setOf("Persona 4 Golden", "Uncharted"), names(Emulator.VITA3K, tree))
        for (level in listOf("vita", "vita/ux0", "vita/ux0/user", "vita/ux0/user/00", saves)) {
            assertEquals(level, 2, Vita3kScanner.scan(tree.at("/files/$level")).size)
        }
    }

    // ── aPS3e, ARMSX3 ───────────────────────────────────────────────────

    private val ps3User = "config/dev_hdd0/home/00000001"
    private val ps3 = FakeScanFolder(
        "files",
        "$ps3User/savedata/BLUS30443-SAVE00/DATA.BIN", "$ps3User/savedata/BLUS30443-SAVE00/sub/MORE.BIN",
        "$ps3User/savedata/BLES00001-SAVE00/DATA.BIN", // no PARAM.SFO
        "$ps3User/savedata/.working_BLUS30443-SAVE00/PARAM.SFO",
        "$ps3User/trophy/NPWR00001_00/TROPUSR.DAT", "$ps3User/exdata/game.rap", "$ps3User/localusername",
        "config/dev_hdd0/game/BLUS30443/PARAM.SFO", "config/dev_hdd0/home/backup/savedata/BLUS30443/PARAM.SFO",
        "config/savestates/BLUS30443/BLUS30443_1.SAVESTAT.zst",
        contents = mapOf(
            "$ps3User/savedata/BLUS30443-SAVE00/PARAM.SFO" to sfo("Demon's\nSouls"),
            "$ps3User/savedata/BLUS30443-SYS/PARAM.SFO" to sfo("Demon's Souls"),
            "$ps3User/savedata/BCES00509_GAME/PARAM.SFO" to sfo("Uncharted 2"),
            "$ps3User/savedata/NPUB30001AUTO/PARAM.SFO" to "broken".toByteArray()
        )
    )

    @Test
    fun ps3() {
        val saves = "$ps3User/savedata"
        val expected = mapOf(
            "$saves/BLUS30443-SAVE00" to setOf("PARAM.SFO", "DATA.BIN", "sub/MORE.BIN"),
            "$saves/BLUS30443-SYS" to setOf("PARAM.SFO"),
            "$saves/BCES00509_GAME" to setOf("PARAM.SFO"),
            "$saves/NPUB30001AUTO" to setOf("PARAM.SFO")
        )
        for (type in listOf(Emulator.APS3E, Emulator.ARMSX3)) {
            assertEquals(expected, backups(type, ps3))
            assertEquals(setOf("Demon's Souls (SAVE00)", "Demon's Souls (SYS)", "Uncharted 2", "NPUB30001"), names(type, ps3))
        }
        for (level in listOf("config", "config/dev_hdd0", "config/dev_hdd0/home", ps3User, saves)) {
            assertEquals(level, 4, Ps3Scanner.scan(ps3.at("/files/$level")).size)
        }
    }

    @Test
    fun ps3UsersAndRegions() {
        val home = "config/dev_hdd0/home"
        val tree = FakeScanFolder(
            "files",
            contents = mapOf(
                "$home/00000001/savedata/BLUS30443-SAVE00/PARAM.SFO" to sfo("Demon's Souls"),
                "$home/00000001/savedata/BLES00932-SAVE00/PARAM.SFO" to sfo("Demon's Souls"),
                "$home/00000002/savedata/BLUS30443-SAVE00/PARAM.SFO" to sfo("Demon's Souls")
            )
        )
        assertEquals(
            setOf(
                "Demon's Souls (BLUS30443-SAVE00) (user 00000001)", "Demon's Souls (BLES00932-SAVE00) (user 00000001)",
                "Demon's Souls (user 00000002)"
            ),
            names(Emulator.ARMSX3, tree)
        )
        assertEquals("a PSP folder", emptyList<DetectedGame>(), Ps3Scanner.scan(psp))
        assertEquals("a PSP folder", emptyList<DetectedGame>(), Ps3Scanner.scan(psp.at("/PSP/SAVEDATA")))
    }

    // ── melonDS, WatermelonDS ───────────────────────────────────────────

    private val dsGames = FakeScanFolder(
        "Games",
        "Zelda.nds", "Zelda.sav", "Zelda.ml0", "Zelda.ml8", "Zelda.ml9", "Zelda.dsv", "Zelda.png", "Zelda.sav.bak",
        "Zelda II.nds", "Zelda II.sav", "Mario v1.2.zip", "Mario v1.2.ml1", "New game.nds", "Metroid.gba", "Metroid.sav",
        "Both.gba", "Both.nds", "Both.sav", "Kirby.srm", "Pokemon/Pearl.nds", "Pokemon/Pearl.sav", "Pokemon/Old/Pearl.sav", "bios7.bin"
    )

    @Test
    fun melonDs() {
        val saves = mapOf(
            "|Zelda" to setOf("Zelda.sav", "Zelda.ml0", "Zelda.ml8"),
            "|Zelda II" to setOf("Zelda II.sav"),
            "|Mario v1.2" to setOf("Mario v1.2.ml1"),
            "|Both" to setOf("Both.sav"),
            "Pokemon|Pearl" to setOf("Pearl.sav"),
            "Pokemon/Old|Pearl" to setOf("Pearl.sav")
        )
        assertEquals(saves, backups(Emulator.MELONDS, dsGames))
        assertEquals(saves + ("|Kirby" to setOf("Kirby.srm")), backups(Emulator.WATERMELONDS, dsGames))
        assertEquals(
            setOf("Zelda", "Zelda II", "Mario v1.2 (Save States)", "Both", "Pearl (Pokemon)", "Pearl (Old)"),
            names(Emulator.MELONDS, dsGames)
        )
    }

    // ── Snes9x EX+ and the .emu series ──────────────────────────────────

    /** The saves of one game in each app, with the names that its Main.cc writes. */
    private val emuEx = mapOf(
        Emulator.SNES9X_EX to listOf("Game.srm", "Game.rtc", "Game.00.frz", "Game.0A.frz"),
        Emulator.GBA_EMU to listOf("Game.sav", "Game0.sgm", "Gamea.sgm"),
        Emulator.GBC_EMU to listOf("Game.sav", "Game.rtc", "Game.09.gqs", "Game.0A.gqs"),
        Emulator.NES_EMU to listOf("Game.sav", "Game.fds.sav", "Game.fc0", "Game.fcs"),
        Emulator.MD_EMU to listOf("Game.srm", "Game.brm", "Game.01.gp", "Game.0a.gp"),
        Emulator.PCE_EMU to listOf("Game.$MD5.sav", "Game.sav", "Game.mg0", "Game.$MD5.nc0", "Game.ncq"),
        Emulator.SATURN_EMU to listOf("Game.$MD5.bkr", "Game.$MD5.smpc", "Game.bcr", "Game.seep", "Game.$MD5.ncq"),
        Emulator.NEO_EMU to listOf("Game.nv", "Game.memcard", "Game.03.sta", "Game.0A.sta"),
        Emulator.NGP_EMU to listOf("Game.ngf", "Game.$MD5.nc1", "Game.nca"),
        Emulator.SWAN_EMU to listOf("Game.$MD5.sav", "Game.sav", "Game.$MD5.nca"),
        Emulator.LYNX_EMU to listOf("Game.$MD5.nc5", "Game.nca"),
        Emulator.A2600_EMU to listOf("Gamesavekey_eeprom.dat", "Game.00.sta", "Game.0a.sta"),
        Emulator.MSX_EMU to listOf("Game.sram", "Game.00.sta", "Game.0A.sta"),
        Emulator.C64_EMU to listOf("Game.0.vsf", "Game.a.c64sc.vsf")
    )

    @Test
    fun emuExSeries() {
        assertEquals(EmuExEmulators.entries.map { it.type }.toSet(), emuEx.keys)
        val others = listOf("Game.zip", "Game.config", "Game.gno", "Game.cht", "Game.png", "Game 2.zip", "memcard")
        for ((type, files) in emuEx) {
            val tree = FakeScanFolder("Games", *(files + others).toTypedArray())
            assertEquals(type.name, mapOf("|Game" to files.toSet()), backups(type, tree))
        }
    }

    @Test
    fun emuExSlots() {
        val gba = FakeScanFolder(
            "Games", "Zelda.gba", "Zelda.sav", "Zelda/saves/Second/auto.sav", "Zelda/saves/Second/auto-00.gqs",
            "Zelda/saves/Third/auto-00.gqs", "Pearl.nds", "Pearl.sav", "Metroid1.sgm", "Metroid 20.sgm"
        )
        assertEquals(
            mapOf(
                "|Zelda" to setOf("Zelda.sav"), "|Metroid" to setOf("Metroid1.sgm"), "|Metroid 2" to setOf("Metroid 20.sgm"),
                "Zelda/saves/Second|auto" to setOf("auto.sav", "auto-00.gqs"), "Zelda/saves/Third|auto" to setOf("auto-00.gqs")
            ),
            backups(Emulator.GBA_EMU, gba)
        )
        assertEquals(
            setOf("Zelda", "Zelda (slot Second)", "Zelda (slot Third)", "Metroid (Save States)", "Metroid 2 (Save States)"),
            names(Emulator.GBA_EMU, gba)
        )
        assertEquals(
            setOf("S1985, shared by all games", "Aleste"),
            names(Emulator.MSX_EMU, FakeScanFolder("saves", "S1985.sram", "Aleste.sram"))
        )
    }

    // ── Kenji-NX ────────────────────────────────────────────────────────

    /** An ExtraData0 of LibHac: game, user and type of a save. */
    private fun extraData(game: Long, user: Long = 1, type: Int = 1): ByteArray =
        ByteBuffer.allocate(0x200).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(game).putLong(user).putLong(0).putLong(0).put(type.toByte()).array()

    private val zelda = 0x01007EF00011E000
    private val mario = 0x0100000000010000

    private fun kenji(vararg folders: Pair<Int, ByteArray>, names: Map<Int, String> = emptyMap()): FakeScanFolder {
        fun path(number: Int) = "bis/user/save/%016x".format(number)
        return FakeScanFolder(
            "Kenji-NX", *folders.flatMap { listOf("${path(it.first)}/0/save.dat", "${path(it.first)}/1/save.dat") }.toTypedArray(),
            "bis/system/save/8000000000000000/0/imkvdb.arc", "bis/user/save/titleid_map.ndjson", "games/x/gui/metadata.json",
            contents = folders.associate { "${path(it.first)}/ExtraData0" to it.second } +
                names.map { (number, text) -> "${path(number)}/TITLEID.txt" to text.toByteArray() }
        )
    }

    @Test
    fun kenjiNx() {
        val tree = kenji(
            1 to extraData(zelda), 2 to extraData(mario), 3 to extraData(mario, user = 2), 4 to extraData(zelda, type = 5), 10 to ByteArray(0x200),
            // The second one is in the folder of another game.
            names = mapOf(1 to "01007ef00011e000\nZelda", 2 to "01007ef00011e000\nZelda")
        )
        val saves = "bis/user/save/"
        assertEquals(
            listOf(1, 2, 3, 10).associate { saves + "%016x".format(it) to setOf("0/save.dat", "1/save.dat") },
            backups(Emulator.KENJI_NX, tree)
        )
        assertEquals(
            setOf(
                "Zelda", "0100000000010000 (save 2)", "0100000000010000 (save 3)",
                "Unknown game, save a (open Kenji-NX once, then search again)"
            ),
            names(Emulator.KENJI_NX, tree)
        )
        for (level in listOf("bis", "bis/user", "bis/user/save")) assertEquals(level, 4, KenjiNxScanner.scan(tree.at("/Kenji-NX/$level")).size)
        assertEquals("not started yet", 0, KenjiNxScanner.scan(FakeScanFolder("save", "0000000000000001/ExtraData0", "0000000000000001/0/")).size)
    }

    /** After a new installation the numbers are given again, in another order. */
    @Test
    fun kenjiNxNeverUsesTheFolderOfAnotherGame() {
        val scanner = KenjiNxScanner
        fun folders(tree: FakeScanFolder) = tree.at("/Kenji-NX/bis/user/save").folders
        val before = kenji(1 to extraData(zelda), 2 to extraData(mario), 3 to extraData(mario, user = 2))
        val profile = SaveOwner.fromText(scanner.scan(before).first { it.savePath.endsWith("2") }.saveOwner)!!
        assertEquals(SaveOwner("0100000000010000", 1, "01000000000000000000000000000000"), profile)
        fun found(tree: FakeScanFolder) =
            scanner.findFolder(profile, folders(tree).find { it.name.endsWith("2") }) { folders(tree) }.name.trimStart('0')

        assertEquals("2", found(before))
        assertEquals("the numbers have changed", "1", found(kenji(1 to extraData(mario), 2 to extraData(zelda))))
        for (tree in listOf(
            kenji(1 to extraData(zelda), 2 to extraData(zelda, user = 2)), // the game was not started yet
            kenji(2 to extraData(mario, user = 2)), kenji(2 to extraData(mario, type = 3)), // another user, the console
            kenji(2 to ByteArray(0x200)), kenji()
        )) assertThrows(BackupProblem::class.java) { found(tree) }
        assertThrows(BackupProblem::class.java) { scanner.findFolder(null, folders(before)[0]) { folders(before) } }

        scanner.checkBackup(profile, profile)
        scanner.checkBackup(profile.copy(user = "another"), profile)
        for (other in listOf(null, profile.copy(game = "01007EF00011E000"), profile.copy(type = 3))) {
            assertThrows(BackupProblem::class.java) { scanner.checkBackup(other, profile) }
        }
    }

    // ── Xbox 360 ────────────────────────────────────────────────────────

    /** The list of the played games of a profile, with an entry that is not a game before them. */
    private fun gpd(games: Map<Int, String>): ByteArray {
        val entries = listOf(3 to ByteArray(24)) + games.map { (id, name) ->
            4 to ByteBuffer.allocate(0x28).putInt(id).array() + "$name\u0000".toByteArray(Charsets.UTF_16BE)
        }
        val file = ByteBuffer.allocate(24 + 8 * 18 + 2 * 8 + entries.sumOf { it.second.size })
        file.put("XDBF".toByteArray()).putInt(0x10000).putInt(8).putInt(entries.size).putInt(2).putInt(1)
        var offset = 0
        for ((section, data) in entries) {
            file.putShort(section.toShort()).putLong(1).putInt(offset).putInt(data.size)
            offset += data.size
        }
        file.position(24 + 8 * 18 + 2 * 8)
        entries.forEach { file.put(it.second) }
        return file.array()
    }

    @Test
    fun xbox360() {
        val me = "E0300000AAAAAAAA"
        val other = "E0300000BBBBBBBB"
        val nobody = "0000000000000000"
        val halo = "4D5307E6"
        val tree = FakeScanFolder(
            "Xendroid", "config.toml", "savestates/$halo/slot_0.xsav",
            "content/$me/$halo/00000001/Campaign/save.bin", "content/$me/$halo/00000001/Map/map.bin",
            "content/$me/$halo/Headers/00000001/Campaign.header", "content/$me/$halo/Headers/00000002/Pack.header",
            "content/$me/$halo/00000002/Pack/data.bin",
            "content/$me/584111F7/00000001/", "content/$me/FFFE07D1/00000001/x/y",
            "content/$other/$halo/00000001/Campaign/save.bin",
            "content/$nobody/$halo/000B0000/update/default.xexp", "content/$nobody/415607D1/00000001/All/save.bin",
            "mu/Content/$me/$halo/00000001/Copy/save.bin",
            contents = mapOf("content/$me/FFFE07D1/00010000/$me/FFFE07D1.gpd" to gpd(mapOf(0x4D5307E6 to "Halo 3")))
        )
        for (type in listOf(Emulator.XENDROID, Emulator.AX360E)) {
            assertEquals(
                mapOf(
                    "content/$me/$halo" to setOf(
                        "00000001/Campaign/save.bin", "00000001/Map/map.bin", "Headers/00000001/Campaign.header"
                    ),
                    "content/$other/$halo" to setOf("00000001/Campaign/save.bin"),
                    "content/$nobody/415607D1" to setOf("00000001/All/save.bin"),
                    "mu/Content/$me/$halo" to setOf("00000001/Copy/save.bin")
                ),
                backups(type, tree)
            )
        }
        assertEquals(
            setOf(
                "Halo 3 (profile $me)", "Halo 3 (profile $other)", "415607D1 (no profile)",
                "Halo 3 (profile $me, memory unit)"
            ),
            names(Emulator.XENDROID, tree)
        )
        assertEquals("the content folder", 3, Xbox360Scanner.scan(tree.at("/Xendroid/content")).size)
        assertEquals("one profile", listOf("Halo 3"), Xbox360Scanner.scan(tree.at("/Xendroid/content/$me")).map { it.gameName })
    }

    @Test
    fun xbox360WithADamagedListOfGames() {
        val me = "E0300000AAAAAAAA"
        val whole = gpd(mapOf(0x4D5307E6 to "Halo 3"))
        for (damaged in listOf(ByteArray(0), ByteArray(40), whole.copyOf(60), whole.copyOf(whole.size - 20))) {
            val tree = FakeScanFolder(
                "content", "$me/4D5307E6/00000001/Campaign/save.bin",
                contents = mapOf("$me/FFFE07D1/00010000/$me/FFFE07D1.gpd" to damaged)
            )
            assertEquals(setOf("4D5307E6"), names(Emulator.AX360E, tree))
        }
    }

    // ── All ─────────────────────────────────────────────────────────────

    /** "Nothing found" is better than a wrong save: a backup of a folder of ROMs or photos. */
    @Test
    fun aWrongFolderGivesNothing() {
        val wrong = FakeScanFolder("Download", "photo.jpg", "Zelda.nds", "Holidays/photo.jpg", "Documents/letter.pdf")
        for (emulator in Emulators.all.filter { it.type != Emulator.RETROARCH }) {
            assertEquals(emulator.type.name, emptyList<DetectedGame>(), emulator.scanner.scan(wrong))
        }
    }

    @Test
    fun anEmptyFolderGivesNothing() {
        for (emulator in Emulators.all) assertEquals(emptyList<DetectedGame>(), emulator.scanner.scan(FakeScanFolder("empty")))
    }
}
