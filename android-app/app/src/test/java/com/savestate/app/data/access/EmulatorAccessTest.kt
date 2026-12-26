package com.savestate.app.data.access

import com.savestate.app.data.access.EmulatorAccess.AccessList
import com.savestate.app.data.access.EmulatorAccess.READ_WRITE
import com.savestate.app.data.access.EmulatorAccess.READ_WRITE_ENTER
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class EmulatorAccessTest {

    private val app = 10461
    private val shell = 2000
    private val extDataRw = 1078

    private fun rights(uid: Int, gid: Int, mode: String) = FileRights(uid, gid, mode.toInt(8))

    /** Entries as (type, rights, id), in the format of the kernel. */
    private fun list(vararg entries: Triple<Int, Int, Int>) = AccessList.Known(
        ByteBuffer.allocate(4 + entries.size * 8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(2)
            for ((type, rights, id) in entries) putShort(type.toShort()).putShort(rights.toShort()).putInt(id)
        }.array()
    )

    /** The list that Android gives to what is created in Android/data/<app>. */
    private fun androidList(app: Int, limit: Int) = list(
        Triple(1, 6, -1), Triple(4, 7, -1), Triple(8, 7, app), Triple(16, limit, -1), Triple(32, 0, -1)
    )

    @Test
    fun aFileOfShellIsOpenToTheEmulatorThroughTheList() {
        val file = rights(shell, extDataRw, "100660")
        assertTrue(EmulatorAccess.canUse(app, file, androidList(app, 6), READ_WRITE))
        // Made for another app, or cut by the limit.
        assertFalse(EmulatorAccess.canUse(app, file, androidList(10999, 6), READ_WRITE))
        assertFalse(EmulatorAccess.canUse(app, file, androidList(app, 4), READ_WRITE))
        assertFalse(EmulatorAccess.canUse(app, file, androidList(app, 6), READ_WRITE_ENTER))
    }

    @Test
    fun aFileOfShellWithoutAListIsClosed() {
        assertFalse(EmulatorAccess.canUse(app, rights(shell, extDataRw, "100660"), AccessList.None, READ_WRITE))
        assertFalse(EmulatorAccess.canUse(app, rights(0, 0, "100600"), AccessList.Hidden, READ_WRITE))
        assertTrue(EmulatorAccess.canUse(app, rights(shell, shell, "100666"), AccessList.None, READ_WRITE))
    }

    @Test
    fun aFileOfTheEmulatorIsOpen() {
        for (list in listOf(AccessList.None, AccessList.Hidden, androidList(app, 0))) {
            assertTrue(EmulatorAccess.canUse(app, rights(app, app, "100600"), list, READ_WRITE))
            assertFalse(EmulatorAccess.canUse(app, rights(app, app, "100400"), list, READ_WRITE))
        }
    }

    @Test
    fun whenTheListIsHiddenTheGroupOfTheStorageIsNeeded() {
        assertTrue(EmulatorAccess.canUse(app, rights(10065, extDataRw, "100660"), AccessList.Hidden, READ_WRITE))
        assertFalse(EmulatorAccess.canUse(app, rights(10065, extDataRw, "100600"), AccessList.Hidden, READ_WRITE))
        assertFalse(EmulatorAccess.canUse(app, rights(shell, shell, "100660"), AccessList.Hidden, READ_WRITE))
    }

    @Test
    fun anUnreadableListIsNotTrusted() {
        val file = rights(shell, extDataRw, "100660")
        assertFalse(EmulatorAccess.canUse(app, file, AccessList.Known(byteArrayOf()), READ_WRITE))
        assertFalse(EmulatorAccess.canUse(app, file, AccessList.Known(byteArrayOf(9, 0, 0, 0)), READ_WRITE))
    }

    @Test
    fun appsAndSystemUsers() {
        assertTrue(EmulatorAccess.isApp(app) && EmulatorAccess.isApp(1_010_461))
        assertFalse(EmulatorAccess.isApp(0) || EmulatorAccess.isApp(shell) || EmulatorAccess.isApp(1023))
    }

    /** From Android 11, what FAT and exFAT cards have is all of root, with the group media_rw. */
    @Test
    fun onACardTheNameOfTheFolderDecides() {
        val folder = rights(0, 1023, "40770")
        assertTrue(EmulatorAccess.isByName(folder))
        assertTrue(EmulatorAccess.canUseByName(folder, rights(0, 1023, "100770"), READ_WRITE))
        assertTrue(EmulatorAccess.canUseByName(folder, folder, READ_WRITE_ENTER))
        assertFalse(EmulatorAccess.canUseByName(folder, rights(shell, 1023, "100770"), READ_WRITE))
        assertFalse(EmulatorAccess.canUseByName(folder, rights(0, 0, "100770"), READ_WRITE))
        assertFalse(EmulatorAccess.canUseByName(folder, rights(0, 1023, "100700"), READ_WRITE))
        // Up to Android 10 the folder is of the emulator also there. The others are of nobody.
        for (other in listOf(rights(app, 1023, "40771"), rights(0, 0, "40755"))) assertFalse(EmulatorAccess.isByName(other))
    }
}
