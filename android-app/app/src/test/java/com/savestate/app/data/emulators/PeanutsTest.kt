package com.savestate.app.data.emulators

import com.savestate.app.data.SaveRestorer
import com.savestate.app.data.SaveSelection
import com.savestate.app.data.SomeFolders
import com.savestate.app.data.TestFolder
import com.savestate.app.data.ExtractedFile
import com.savestate.app.data.SaveFolder
import com.savestate.app.data.fingerprintOf
import com.savestate.app.data.model.Emulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Peanuts Native and Banana Native. The names are the ones in SaveStore, UserSaveDirs and plat_android.c. */
class PeanutsTest {

    private companion object {
        const val KART = "0100152000022000"
        const val ZELDA = "0100F2C0115B6000"
        const val ANNA = "1a2b3c4d5e6f708192a3b4c5d6e7f809"
        const val BOB = "ffffffff00000000ffffffff00000000"
        val WORK = listOf(".work", ".new", ".re", ".restore", ".old")
        val BOTH = listOf(Emulator.PEANUTS_NATIVE, Emulator.BANANA_NATIVE)
    }

    @get:Rule
    val temp = TemporaryFolder()

    private val saves = FakeScanFolder(
        "Switch saves",
        "$KART/userdata.dat", "$KART/sub/photo.bin", "${KART}_device/userdata.dat",
        "${KART}_user_$ANNA/userdata.dat", "${KART}_user_$BOB/userdata.dat",
        "$ZELDA/slot_00/progress.sav",
        // Working files of the emulator
        *WORK.flatMap { listOf("$KART$it/userdata.dat", "${KART}_device$it/userdata.dat", "${KART}_user_$ANNA$it/userdata.dat") }.toTypedArray(),
        "$KART.lock", "$KART.restore-set", ".$KART.copying/userdata.dat", ".$KART.migrate/main/userdata.dat",
        // Not saves
        "${KART}_user_short/x", "notes/readme.txt", ".stfolder/x", "0100000000010000/", "0100000000010000_device/"
    )

    private fun prefixes(folder: ScanFolder) = PeanutsScanner.scan(folder).associate { it.gameFilePrefix to it.gameName }

    /** The files that a backup takes, for each profile. */
    private fun backups(folder: FakeScanFolder, emulator: Emulator) = PeanutsScanner.scan(folder).associate { game ->
        assertEquals("the profile is on the folder of all the saves", folder.address, game.savePath)
        val selection = SaveSelection(game.gameFilePrefix, emulator.displayName)
        val files = folder.allFiles().filter(selection::includes).toSet()
        assertEquals(game.saveCount, files.size)
        game.gameFilePrefix to files
    }

    @Test
    fun aSaveIsWholeAndOfOneUserOnly() {
        for (emulator in BOTH) assertEquals(
            mapOf(
                KART to setOf("$KART/userdata.dat", "$KART/sub/photo.bin", "${KART}_device/userdata.dat"),
                "${KART}_user_$ANNA" to setOf("${KART}_user_$ANNA/userdata.dat"),
                "${KART}_user_$BOB" to setOf("${KART}_user_$BOB/userdata.dat"),
                ZELDA to setOf("$ZELDA/slot_00/progress.sav")
            ),
            backups(saves, emulator)
        )
    }

    @Test
    fun theNameSaysWhoseSaveItIs() {
        assertEquals(
            mapOf(
                KART to "$KART (first user and device save)",
                "${KART}_user_$ANNA" to "$KART (user 1a2b3c4d)",
                "${KART}_user_$BOB" to "$KART (user ffffffff)",
                ZELDA to ZELDA
            ),
            prefixes(saves)
        )
        fun names(vararg paths: String) = prefixes(FakeScanFolder("s", *paths)).values.toSet()
        assertEquals(setOf(KART), names("$KART/a", "${KART}_device/a"))
        assertEquals(setOf("$KART (device save)"), names("$KART/", "${KART}_device/a"))
        assertEquals(setOf("$KART (first user)", "$KART (user 1a2b3c4d)"), names("$KART/a", "${KART}_user_$ANNA/a"))
        assertEquals(setOf("$KART (user 1a2b3c4d)"), names("${KART}_user_$ANNA/a"))
    }

    /** From the folder of one game the others next to it cannot be reached, so the save could be only a part. */
    @Test
    fun onlyTheFolderOfAllTheSavesIsGood() {
        assertEquals(emptyMap<String, String>(), prefixes(saves.at("/Switch saves/$KART")))
        assertEquals(emptyMap<String, String>(), prefixes(FakeScanFolder("empty")))
    }

    /** The folders of the games and of the builds have the same names as the ones of the saves. */
    @Test
    fun gamesAndBuildsAreNotSaves() {
        val library = FakeScanFolder(
            "Switch", "$KART/pack.tsv", "$KART/shaders/v-1/lib", "$ZELDA/pack/pack.tsv", "0100000000010000/game.nsp",
            "0100000000020000/base/exefs/main", "0100000000030000/direct/nsp-direct.tsv", "0100000000040000/Game.NUP"
        )
        assertEquals(emptyMap<String, String>(), prefixes(library))
    }

    @Test
    fun filesOfTheEmulatorStayOut() {
        for (emulator in BOTH) {
            val selection = SaveSelection(KART, emulator.displayName)
            for (file in WORK.map { "$KART$it/a" } + listOf(
                "$KART.lock", "$KART.pend1", KART, "a", "$ZELDA/a", "$KART/.dm-keep", "$KART/sub/.dm-old-a", "$KART/.DmCase",
                "${KART}_user_$ANNA/a", "${KART}_device.work/a", ".$KART.copying/a"
            )) assertFalse(file, selection.includes(file))
            // A game can also have hidden files.
            for (file in listOf("$KART/a", "$KART/.a", "$KART/b/c.pend1", "${KART}_device/a")) assertTrue(file, selection.includes(file))
        }
    }

    /** At the next start of the game the emulator would go on, over what was restored. */
    @Test
    fun aSaveThatIsBeingReplacedIsLeftAlone() {
        val first = SaveSelection(KART, "Peanuts Native")
        val anna = SaveSelection("${KART}_user_$ANNA", "Peanuts Native")
        for (file in listOf("$KART.pend1", "$KART.pend2", "$KART.restore-set", "${KART}_device.pend1")) {
            assertTrue(file, first.isUnfinished(listOf("$KART.lock", file)))
            assertFalse(file, anna.isUnfinished(listOf(file)))
        }
        assertTrue(anna.isUnfinished(listOf("${KART}_user_$ANNA.pend2")))
        // Only the working copy, which the emulator makes again from the save.
        assertFalse(first.isUnfinished(listOf("$KART.lock", "$KART.work.pend1", "$ZELDA.pend1", "${KART}_user_$ANNA.pend1")))
        assertFalse(SaveSelection("Mario", "RetroArch").isUnfinished(listOf("Mario.pend1")))
        assertNull(SaveSelection("Mario", "RetroArch").folderNames)
    }

    /** The other games are not even opened: one that cannot be read must not stop this one. */
    @Test
    fun aRestoreChangesOnlyItsOwnFolders() {
        val content = saves.allFiles().associateWith { "new $it" }
        val disk = TestFolder(*content.toList().toTypedArray())
        val opened = ArrayList<String>()
        fun part(name: String) = object : SaveFolder by disk {
            override fun listFiles(subfolders: Boolean) = disk.listFiles(true).filter { it.path.startsWith("$name/") }
                .map { it.copy(path = it.path.removePrefix("$name/")) }.also { opened += name }
        }
        val selection = SaveSelection(KART, "Peanuts Native")
        val folder = SomeFolders(disk, selection.folderNames!!, ::part)
        val mine = folder.listFiles(true).map { it.path }.filter(selection::includes)
        assertEquals(setOf("$KART/userdata.dat", "$KART/sub/photo.bin", "${KART}_device/userdata.dat"), mine.toSet())
        assertEquals(listOf(KART, "${KART}_device"), opened)
        assertTrue(folder.listFiles(false).any { it.path == "$KART.restore-set" })

        val backup = mine.map { path ->
            val file = temp.newFile().apply { writeText(content.getValue(path)) }
            ExtractedFile(path, file, fingerprintOf(file.inputStream()))
        }
        // The first user goes on playing, and a file is lost.
        disk.files["$KART/userdata.dat"] = "broken".toByteArray()
        disk.files.remove("${KART}_device/userdata.dat")
        disk.beforeWrite = { path, _ -> if (path !in mine) throw IOException("$path is of someone else") }
        SaveRestorer.replaceFiles(folder, backup, folder.listFiles(true).map { it.path }, File(temp.root, "safety"), "{}")
        assertEquals(content, disk.texts())
    }

    @Test
    fun theTwoEmulatorsAreApart() {
        val (peanuts, banana) = BOTH.map { Emulators.named(it.displayName)!! }
        assertEquals(listOf("dev.nxnative.android.peanuts"), peanuts.packages)
        assertEquals(listOf("dev.bananative.app", "dev.bananative.android"), banana.packages)
        assertEquals(
            listOf("/storage/emulated/0/Android/data/dev.nxnative.android.peanuts/files/saves"),
            peanuts.protectedFoldersOf(peanuts.packages.single())
        )
        // Android/data can have only old copies: the user has to choose.
        for (entry in listOf(peanuts, banana)) assertTrue(entry.asksForFolder && entry.folderToPick != null && entry.pickHint != null)
    }
}
