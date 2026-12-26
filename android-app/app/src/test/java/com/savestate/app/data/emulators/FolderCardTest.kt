package com.savestate.app.data.emulators

import com.savestate.app.data.BackupArchive
import com.savestate.app.data.SaveRestorer
import com.savestate.app.data.SaveSelection
import com.savestate.app.data.TestFolder
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

/** Backup and restore of a PlayStation 2 memory card that is a folder (ARMSX2, NetherSX2). */
class FolderCardTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val selection = SaveSelection(null, "ARMSX2")

    private fun backup(folder: TestFolder, wrapper: String): File {
        val files = folder.listFiles(selection.searchesSubfolders).filter { selection.includes(it.path) }
        val zip = temp.newFile()
        BackupArchive.verify(zip, BackupArchive.write(zip, "{}", folder, files, wrapper, 6))
        return zip
    }

    private fun restore(backup: File, folder: TestFolder, wrapper: String) = ZipFile(backup).use { zip ->
        val plan = SaveRestorer.plan(zip.entries().toList(), selection, wrapper) { false }
        val files = SaveRestorer.extract(zip, plan, temp.newFolder())
        SaveRestorer.replaceFiles(folder, files, folder.files.keys.toList(), File(temp.root, "safety"), "{}")
    }

    /** A new card has an empty superblock: a file of 0 bytes that must not be lost. */
    @Test
    fun allTheCards() {
        val before = mapOf(
            "mcd001.ps2" to "card file",
            "New card/_pcsx2_superblock" to "",
            "My card/_pcsx2_superblock" to "format",
            "My card/BASLUS-20062GTA30/_pcsx2_index" to "order",
            "My card/BASLUS-20062GTA30/_pcsx2_meta/GTA3sf1.b" to "attributes",
            "My card/BASLUS-20062GTA30/GTA3sf1.b" to "save"
        )
        val cards = TestFolder(*before.toList().toTypedArray())
        val zip = backup(cards, "memcards")

        cards.files["My card/BASLUS-20062GTA30/GTA3sf1.b"] = "changed".toByteArray()
        cards.files.remove("New card/_pcsx2_superblock")
        restore(zip, cards, "memcards")
        assertEquals(before, cards.texts())

        // The same after everything was deleted
        val empty = TestFolder()
        restore(zip, empty, "memcards")
        assertEquals(before, empty.texts())
    }

    /** One save alone comes back with its index, so the order of its files is right again. */
    @Test
    fun oneSave() {
        val before = mapOf("_pcsx2_index" to "order", "_pcsx2_meta/GTA3sf1.b" to "attributes", "GTA3sf1.b" to "save")
        val save = TestFolder(*before.toList().toTypedArray())
        val zip = backup(save, "BASLUS-20062GTA30")
        save.files["_pcsx2_index"] = "another order".toByteArray()
        save.files["GTA3sf1.b"] = "changed".toByteArray()
        restore(zip, save, "BASLUS-20062GTA30")
        assertEquals(before, save.texts())
    }
}
