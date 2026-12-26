package com.savestate.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Makes a ZIP by hand; a name that ends with "/" is a folder. */
fun zipOf(target: File, vararg entries: Pair<String, String>): File {
    ZipOutputStream(target.outputStream()).use { zip ->
        for ((name, text) in entries) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(text.toByteArray())
            zip.closeEntry()
        }
    }
    return target
}

class SaveRestorerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val wholeFolder = SaveSelection(null, "Eden")
    private val mario = SaveSelection("Mario", "RetroArch")

    private fun entries(vararg names: String) = names.map { ZipEntry(it) }

    private fun paths(
        names: List<String>,
        selection: SaveSelection = wholeFolder,
        wrapper: String? = null,
        isWrapper: (String) -> Boolean = { false }
    ) = SaveRestorer.plan(names.map { ZipEntry(it) }, selection, wrapper, isWrapper).files.map { it.path }

    // ── What goes where ─────────────────────────────────────────────────

    @Test
    fun oldBackupsLoseTheirWrapperFolder() {
        assertEquals(
            listOf("PARAM.SFO", "sub/DATA.BIN"),
            paths(listOf("savestate/manifest.json", "ULUS1/", "ULUS1/PARAM.SFO", "ULUS1/sub/DATA.BIN")) { it == "ULUS1" }
        )
        assertEquals(listOf("file0"), paths(listOf("root_backup_temp/file0")) { it == "root_backup_temp" })
    }

    @Test
    fun aRealFolderIsNotTakenForAWrapper() {
        // Only one folder, but not a known wrapper.
        assertEquals(listOf("0/file0"), paths(listOf("0/file0")))
        // A folder called like the wrapper, next to other files.
        assertEquals(listOf("data/a", "b"), paths(listOf("data/a", "b")) { it == "data" })
        // The wrapper is removed once, not twice.
        assertEquals(listOf("0/file0"), paths(listOf("0/0/file0")) { it == "0" })
    }

    @Test
    fun newBackupsSayTheirWrapper() {
        assertEquals(listOf("Snes9x/Mario.srm"), paths(listOf("Snes9x/Mario.srm"), mario, wrapper = "") { true })
        assertEquals(listOf("a"), paths(listOf("SAVES/a"), wrapper = "SAVES"))
    }

    @Test
    fun filesOfOtherGamesAreLeftOut() {
        // Version 0.9.11 put both files in the backup of "Super Mario Bros".
        val plan = SaveRestorer.plan(
            entries("Super Mario Bros.srm", "Super Mario Bros. 3.srm"),
            SaveSelection("Super Mario Bros", "RetroArch"), null
        ) { false }
        assertEquals(listOf("Super Mario Bros.srm"), plan.files.map { it.path })
        assertEquals(listOf("Super Mario Bros. 3.srm"), plan.leftOut)
    }

    @Test
    fun backupsWithNothingToRestoreAreRefused() {
        assertThrows(BackupProblem::class.java) { paths(listOf("savestate/manifest.json", "SAVES/")) }
        assertThrows(BackupProblem::class.java) { paths(listOf("Zelda.srm"), mario) }
    }

    @Test
    fun unsafeNamesAreRefused() {
        for (name in listOf("../evil", "a/../../evil", "/etc/evil", "a//b", "./a", "..\\evil", "..")) {
            assertThrows(name, BackupProblem::class.java) { paths(listOf("good", name)) }
        }
    }

    @Test
    fun twoDotsInsideANameAreFine() {
        val names = listOf("Game..srm", "Wait... What.sav", "..hidden", "a../b")
        assertEquals(names, paths(names))
    }

    @Test
    fun existingNamesAreKept() {
        fun match(inBackup: List<String>, onDisk: List<String>, alsoBin: Boolean = true) =
            SaveRestorer.matchExistingNames(
                SaveRestorer.plan(inBackup.map { ZipEntry(it) }, wholeFolder, "") { false }, onDisk, alsoBin
            ).files.map { it.path }

        assertEquals(listOf("0/file0"), match(listOf("0/file0.bin"), listOf("0/file0")))
        assertEquals(listOf("file0.bin"), match(listOf("file0.bin"), listOf("file0"), alsoBin = false))
        assertEquals(listOf("file0.bin"), match(listOf("file0.bin"), listOf("file0", "file0.bin")))
        assertEquals(listOf("file0.bin", "file0"), match(listOf("file0.bin", "file0"), listOf("file0")))
        assertEquals(listOf("game.srm"), match(listOf("GAME.srm"), listOf("game.srm")))
        assertEquals(listOf("new.sav"), match(listOf("new.sav"), listOf("old.sav")))
    }

    // ── Extraction ──────────────────────────────────────────────────────

    private fun extract(zip: File, selection: SaveSelection = wholeFolder): List<ExtractedFile> =
        ZipFile(zip).use { file ->
            val plan = SaveRestorer.plan(file.entries().toList(), selection, "") { false }
            SaveRestorer.extract(file, plan, temp.newFolder())
        }

    @Test
    fun aDamagedBackupIsRefused() {
        val folder = TestFolder("a.sav" to "aaaa")
        val zip = temp.newFile()
        BackupArchive.write(zip, "{}", folder, folder.listFiles(true), "", 0)
        val bytes = zip.readBytes()
        bytes[String(bytes, Charsets.ISO_8859_1).indexOf("aaaa")] = 'x'.code.toByte()
        zip.writeBytes(bytes)
        assertThrows(BackupProblem::class.java) { extract(zip) }
    }

    // ── Writing ─────────────────────────────────────────────────────────

    private val safetyDir by lazy { File(temp.root, "safety") }

    private fun restore(folder: TestFolder, vararg files: Pair<String, String>) {
        val extracted = extract(zipOf(temp.newFile(), *files))
        SaveRestorer.replaceFiles(folder, extracted, folder.files.keys.toList(), safetyDir, "{}")
    }

    @Test
    fun writesOnlyTheFilesOfTheBackup() {
        val folder = TestFolder("Mario.srm" to "old", "Mario.png" to "picture", "Zelda.srm" to "other game")
        restore(folder, "Mario.srm" to "from backup", "Snes9x/Mario.state" to "new")
        assertEquals(
            mapOf(
                "Mario.srm" to "from backup", "Mario.png" to "picture",
                "Zelda.srm" to "other game", "Snes9x/Mario.state" to "new"
            ),
            folder.texts()
        )
        assertFalse(safetyDir.exists())
    }

    @Test
    fun aFailedWritePutsEverythingBack() {
        val folder = TestFolder("a" to "old a", "b" to "old b", "z" to "untouched")
        val before = folder.texts()
        folder.beforeWrite = { _, number -> if (number == 3) throw IOException("disk full") }
        val problem = assertThrows(RestoreInterrupted::class.java) {
            restore(folder, "a" to "new a", "new" to "new file", "b" to "new b")
        }
        assertTrue(problem.savesPutBack)
        assertEquals("disk full", problem.message)
        assertEquals(before, folder.texts())
        assertFalse(safetyDir.exists())
    }

    @Test
    fun aFolderWithTheNameOfASaveIsLeftThere() {
        val folder = TestFolder("a" to "old a", "taken/keep" to "of the user")
        folder.folders += "taken"
        val before = folder.texts()
        val problem = assertThrows(RestoreInterrupted::class.java) {
            restore(folder, "a" to "new a", "new" to "new file", "taken" to "new save")
        }
        assertTrue(problem.savesPutBack)
        assertEquals(before, folder.texts())
    }

    @Test
    fun aShortWriteIsNoticed() {
        val folder = TestFolder("a" to "old a", "b" to "old b")
        folder.cutShort = "b"
        val problem = assertThrows(RestoreInterrupted::class.java) {
            restore(folder, "a" to "new a", "b" to "new b")
        }
        // "b" cannot be put back either, because every write of it is cut: the copy must stay.
        assertFalse(problem.savesPutBack)
        assertEquals("old a", folder.texts()["a"])
        assertEquals("old b", File(safetyDir, "files/b").readText())
        assertTrue(File(safetyDir, SaveRestorer.SAFETY_MANIFEST).exists())
    }

    @Test
    fun withoutASafetyCopyNothingIsChanged() {
        val folder = TestFolder("a" to "old a", "b" to "old b")
        val before = folder.texts()
        folder.failOnOpen = "b"
        assertThrows(BackupProblem::class.java) { restore(folder, "a" to "new a", "b" to "new b") }
        assertEquals(before, folder.texts())
        assertFalse(safetyDir.exists())
    }

    /** Backup and restore together, with two games in one shared folder. */
    @Test
    fun backupAndRestoreOfOneGameInASharedFolder() {
        val folder = TestFolder(
            "Snes9x/Mario.srm" to "mario 1", "Mario.state1" to "mario 2",
            "Snes9x/Mario Kart.srm" to "kart 1"
        )
        val files = folder.listFiles(true).filter { mario.includes(it.path) }
        val zip = temp.newFile()
        BackupArchive.verify(zip, BackupArchive.write(zip, "{}", folder, files, "", 9))

        folder.files["Snes9x/Mario.srm"] = "lost".toByteArray()
        folder.files.remove("Mario.state1")
        folder.files["Snes9x/Mario Kart.srm"] = "kart 2".toByteArray()
        SaveRestorer.replaceFiles(folder, extract(zip, mario), folder.files.keys.toList(), safetyDir, "{}")

        assertEquals(
            mapOf(
                "Snes9x/Mario.srm" to "mario 1", "Mario.state1" to "mario 2",
                "Snes9x/Mario Kart.srm" to "kart 2"
            ),
            folder.texts()
        )
    }
}
