package com.savestate.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class BackupArchiveTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun write(folder: TestFolder, files: List<SaveFile>, wrapper: String = "", level: Int = 6): File {
        val zip = temp.newFile()
        BackupArchive.verify(zip, BackupArchive.write(zip, "{}", folder, files, wrapper, level))
        return zip
    }

    private fun namesIn(zip: File) = ZipFile(zip).use { file -> file.entries().toList().map { it.name } }

    @Test
    fun keepsSubfoldersAndWrapper() {
        val folder = TestFolder("Snes9x/Mario.srm" to "a", "Mario.state" to "b")
        val files = folder.listFiles(subfolders = true)
        assertEquals(
            listOf("savestate/manifest.json", "Snes9x/Mario.srm", "Mario.state"),
            namesIn(write(folder, files))
        )
        assertEquals(
            listOf("savestate/manifest.json", "SAVES/Snes9x/Mario.srm", "SAVES/Mario.state"),
            namesIn(write(folder, files, wrapper = "SAVES", level = 0))
        )
    }

    @Test
    fun noFilesIsAFailure() {
        assertThrows(BackupProblem::class.java) { write(TestFolder(), emptyList()) }
    }

    @Test
    fun aFileThatCannotBeReadIsAFailure() {
        val folder = TestFolder("a.sav" to "first", "b.sav" to "second")
        folder.failOnOpen = "b.sav"
        val problem = assertThrows(BackupProblem::class.java) { write(folder, folder.listFiles(true)) }
        assertTrue(problem.message!!.contains("\"b.sav\" could not be read"))

        folder.failOnOpen = null
        folder.failWhileReading = "a.sav"
        val second = assertThrows(BackupProblem::class.java) { write(folder, folder.listFiles(true)) }
        assertTrue(second.message!!.contains("\"a.sav\" could not be read"))
    }

    @Test
    fun aFileShorterThanItsSizeIsAFailure() {
        val folder = TestFolder("a.sav" to "short")
        assertThrows(BackupProblem::class.java) { write(folder, listOf(SaveFile("a.sav", 100))) }
        // Size 0 means that the storage provider does not know it.
        write(folder, listOf(SaveFile("a.sav", 0)))
    }

    @Test
    fun emptySaveFilesAreKept() {
        val folder = TestFolder("empty.sav" to "")
        assertTrue("empty.sav" in namesIn(write(folder, folder.listFiles(true))))
    }

    @Test
    fun aSaveWithOnlyEmptyFilesIsRefused() {
        val empty = Fingerprint(0, 0)
        assertThrows(BackupProblem::class.java) {
            BackupArchive.checkHasContent(mapOf("a.sav" to empty, "b.sav" to empty))
        }
        BackupArchive.checkHasContent(mapOf("a.sav" to empty, "b.sav" to Fingerprint(1, 1)))
    }

    @Test
    fun verifyFindsMissingAndDifferentFiles() {
        val folder = TestFolder("a.sav" to "aaaa", "b.sav" to "bbbb")
        val zip = temp.newFile()
        val written = BackupArchive.write(zip, "{}", folder, folder.listFiles(true), "", 0)
        assertThrows(BackupProblem::class.java) {
            BackupArchive.verify(zip, written + ("c.sav" to Fingerprint(1, 1)))
        }
        assertThrows(BackupProblem::class.java) {
            BackupArchive.verify(zip, written + ("a.sav" to Fingerprint(4, 1)))
        }
        // Not compressed, so the content is there as it is: change one letter of it.
        val bytes = zip.readBytes()
        val position = String(bytes, Charsets.ISO_8859_1).indexOf("aaaa")
        bytes[position] = 'x'.code.toByte()
        zip.writeBytes(bytes)
        assertThrows(Exception::class.java) { BackupArchive.verify(zip, written) }
    }

    @Test
    fun headerTellsManifestAndEmptyBackups() {
        val folder = TestFolder("a.sav" to "aaaa")
        val good = temp.newFile()
        BackupArchive.write(good, "{\"profile_id\":\"1\"}", folder, folder.listFiles(true), "", 6)
        assertEquals(ArchiveHeader("{\"profile_id\":\"1\"}", true), BackupArchive.readHeader(good.inputStream()))

        // What version 0.9.11 made for DuckStation: a manifest and, at most, folders.
        val empty = zipOf(temp.newFile(), "savestate/manifest.json" to "{}", "savestates/" to "")
        assertFalse(BackupArchive.readHeader(empty.inputStream()).hasSaves)
    }
}
