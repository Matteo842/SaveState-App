package com.savestate.app.ui.components

import com.savestate.app.data.model.GameProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

class BackupTextsTest {

    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0): Date =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, minute, second) }.time

    private val now = at(12, 10, 0).time

    @Test
    fun `an age has the words of the desktop`() {
        assertEquals("just now", ageText(at(12, 9, 59, 30), now))
        assertEquals("1 minute ago", ageText(at(12, 9, 59), now))
        assertEquals("59 minutes ago", ageText(at(12, 9, 0, 1), now))
        assertEquals("1 hour ago", ageText(at(12, 9, 0), now))
        assertEquals("2 hours ago", ageText(at(12, 8, 0), now))
        assertEquals("23 hours ago", ageText(at(11, 11, 0), now))
        assertEquals("yesterday", ageText(at(11, 9, 0), now))
        assertEquals("2 days ago", ageText(at(10, 23, 0), now))
    }

    @Test
    fun `an old backup and one of the future have a date`() {
        val format = DateFormat.getDateInstance(DateFormat.MEDIUM)
        val old = Date(now - 40L * 24 * 3600 * 1000)
        assertEquals(format.format(old), ageText(old, now))
        assertEquals(format.format(at(13, 10, 0)), ageText(at(13, 10, 0), now))
        // The clock on the screen can be a little late
        assertEquals("just now", ageText(at(12, 10, 1), now))
    }

    @Test
    fun `the last backup of a profile`() {
        val profile = GameProfile("a", "A", "PPSSPP", "/a")
        assertNull(profile.lastBackupAge(now))
        assertEquals("2 hours ago", profile.copy(backupCount = 1, lastBackup = "2026-12-12 08:00").lastBackupAge(now))
        assertEquals("x", profile.copy(backupCount = 1, lastBackup = "x").lastBackupAge(now))
    }

    @Test
    fun `how many backups`() {
        assertEquals(listOf("No backups", "1 backup", "5 backups"), listOf(0, 1, 5).map(::countText))
    }
}
