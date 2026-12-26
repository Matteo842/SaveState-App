package com.savestate.app.data

import com.savestate.app.data.BackupFolders.Owner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class BackupFoldersTest {

    private val me = "1a2b3c4d-0000-4000-8000-000000000001"
    private val other = "9f8e7d6c-0000-4000-8000-000000000002"
    private val deleted = "55555555-0000-4000-8000-000000000003"

    private fun owner(folder: String, manifestId: String? = null, name: String = "Zelda") =
        BackupFolders.ownerOf(folder, name, me, listOf(other)) { manifestId }

    @Test
    fun theFolderOfNewBackupsSurvivesARename() {
        val folder = BackupFolders.folderName("Zelda", me)
        assertEquals("Zelda (id 1a2b3c4d)", folder)
        assertTrue(BackupFolders.isFolderOf(folder, me))
        assertFalse(BackupFolders.isFolderOf(folder, other))
        assertEquals(Owner.THIS_PROFILE, owner(folder, name = "Another name"))
    }

    @Test
    fun twoProfilesWithTheSameNameDoNotShareNewBackups() {
        assertEquals(Owner.OTHER, owner(BackupFolders.folderName("Zelda", other)))
    }

    @Test
    fun oldFoldersAreSharedByNameSoTheManifestDecides() {
        assertEquals(Owner.THIS_PROFILE, owner("Zelda", me))
        assertEquals(Owner.OTHER, owner("Zelda", other))
        // Renamed with version 0.9.11: the folder still has the old name.
        assertEquals(Owner.THIS_PROFILE, owner("Old name", me))
        assertEquals(Owner.OTHER, owner("Old name", null))
    }

    @Test
    fun backupsOfADeletedProfileAreListedButNotOwned() {
        assertEquals(Owner.NOBODY, owner("Zelda", deleted))
        assertEquals(Owner.NOBODY, owner("Zelda", null))
        assertEquals(Owner.NOBODY, owner(BackupFolders.folderName("Zelda", deleted)))
        assertEquals(Owner.OTHER, owner(BackupFolders.folderName("Mario", deleted)))
    }

    @Test
    fun aGameChecksumInTheNameIsNotAnId() {
        assertTrue(BackupFolders.needsManifest("Zelda [1a2b3c4d]"))
        assertTrue(BackupFolders.needsManifest("Zelda (USA)"))
        assertFalse(BackupFolders.needsManifest(BackupFolders.folderName("Zelda (USA)", me)))
    }

    @Test
    fun oldFolderNamesAreStillComputedTheSameWay() {
        assertEquals("Ratchet _ Clank_ 2", BackupFolders.legacyFolderName(" Ratchet / Clank: 2. "))
        assertEquals("profile_backup", BackupFolders.legacyFolderName("..."))
        assertEquals(100, BackupFolders.legacyFolderName("x".repeat(200)).length)
    }

    @Test
    fun longNamesFitInAFileName() {
        val japanese = "ゼルダ".repeat(60)
        val emoji = "🎮".repeat(60)
        for (name in listOf(japanese, emoji, "x" + "🎮".repeat(60))) {
            assertTrue(BackupFolders.folderName(name, me).toByteArray().size <= 255)
            assertTrue((BackupFolders.archiveName(name, Date()) + ".part").toByteArray().size <= 255)
            assertFalse(BackupFolders.folderName(name, me).contains('?'))
        }
        assertEquals(Owner.NOBODY, owner(BackupFolders.folderName(japanese, deleted), name = japanese))
    }

    @Test
    fun theTimeComesFromTheFileName() {
        val time = Date(1_700_000_000_000)
        val name = BackupFolders.archiveName("Zelda", time)
        assertTrue(BackupFolders.isBackupFile(name))
        assertFalse(BackupFolders.isBackupFile("$name.part"))
        assertEquals(time, BackupFolders.backupTime(name, 5))
        assertEquals(time, BackupFolders.backupTime(name.replace(".zip", " (1).zip"), 5))
        assertEquals(Date(5), BackupFolders.backupTime("Backup_mine.zip", 5))
    }

    @Test
    fun rotationKeepsTheNewestOnes() {
        val older = listOf(3L, 1L, 2L)
        fun rotate(max: Int) = BackupFolders.toRotate(older, max) { Date(it) }
        assertEquals(emptyList<Long>(), rotate(-1))
        assertEquals(emptyList<Long>(), rotate(4))
        assertEquals(listOf(1L), rotate(3))
        assertEquals(listOf(3L, 2L, 1L), rotate(1))
        assertEquals(listOf(3L, 2L, 1L), rotate(0))
    }
}
