package com.savestate.app.data

import android.content.SharedPreferences
import com.savestate.app.data.model.DetectedGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveFolderMemoryTest {

    private val prefs = TestPreferences()
    private val allowed = mutableSetOf(CARD, PHONE)
    private val memory = SaveFolderMemory(prefs) { it in allowed }
    private val game = DetectedGame(gameId = "ULUS10041", gameName = "God of War", savePath = "$PHONE/ULUS10041")

    /** A scan that must not be done: there is no folder to scan. */
    private val noScan: (String) -> List<DetectedGame> = { throw AssertionError("Scanned $it") }

    @Test
    fun `nothing is known before the first pick`() {
        assertNull(memory.folderOf(PPSSPP))
        assertTrue(memory.gamesOf(PPSSPP, noScan).isEmpty())
    }

    @Test
    fun `the picked folder is scanned the next time, also after a restart`() {
        memory.remember(PPSSPP, PHONE)
        val restarted = SaveFolderMemory(prefs) { it in allowed }
        val scanned = mutableListOf<String>()
        assertEquals(listOf(game), restarted.gamesOf(PPSSPP) { scanned += it; listOf(game) })
        assertEquals(listOf(PHONE), scanned)
    }

    @Test
    fun `each installed version has its own folder and the last pick wins`() {
        memory.remember(PPSSPP, PHONE)
        assertNull(memory.folderOf(PPSSPP_GOLD))
        memory.remember(PPSSPP_GOLD, PHONE)
        memory.remember(PPSSPP, CARD)
        assertEquals(CARD, memory.folderOf(PPSSPP))
        assertEquals(PHONE, memory.folderOf(PPSSPP_GOLD))
    }

    @Test
    fun `without the permission the user is asked and nothing is scanned`() {
        memory.remember(PPSSPP, PHONE)
        allowed -= PHONE
        assertNull(memory.folderOf(PPSSPP))
        assertTrue(memory.gamesOf(PPSSPP, noScan).isEmpty())
    }

    @Test
    fun `a folder that is gone asks the user, and works again when it is back`() {
        memory.remember(PPSSPP, CARD)
        assertTrue(memory.gamesOf(PPSSPP) { throw BackupProblem("Android does not open it.") }.isEmpty())
        // The permission can be revoked between the check and the scan
        assertTrue(memory.gamesOf(PPSSPP) { throw SecurityException() }.isEmpty())
        assertEquals(listOf(game), memory.gamesOf(PPSSPP) { listOf(game) })
    }

    private companion object {
        const val PPSSPP = "org.ppsspp.ppsspp"
        const val PPSSPP_GOLD = "org.ppsspp.ppssppgold"
        const val PHONE = "content://com.android.externalstorage.documents/tree/primary%3APSP"
        const val CARD = "content://com.android.externalstorage.documents/tree/1234-5678%3APSP"
    }
}

/** Preferences in memory, with only what [SaveFolderMemory] uses. */
private class TestPreferences : SharedPreferences {
    private val values = HashMap<String, String?>()

    override fun getString(key: String, defValue: String?) = values[key] ?: defValue
    override fun contains(key: String) = key in values
    override fun getAll(): Map<String, *> = values
    override fun getStringSet(key: String, defValues: Set<String>?) = throw UnsupportedOperationException()
    override fun getInt(key: String, defValue: Int) = throw UnsupportedOperationException()
    override fun getLong(key: String, defValue: Long) = throw UnsupportedOperationException()
    override fun getFloat(key: String, defValue: Float) = throw UnsupportedOperationException()
    override fun getBoolean(key: String, defValue: Boolean) = throw UnsupportedOperationException()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit

    override fun edit() = object : SharedPreferences.Editor {
        private val changes = HashMap<String, String?>()
        override fun putString(key: String, value: String?) = apply { changes[key] = value }
        override fun putStringSet(key: String, value: Set<String>?) = throw UnsupportedOperationException()
        override fun putInt(key: String, value: Int) = throw UnsupportedOperationException()
        override fun putLong(key: String, value: Long) = throw UnsupportedOperationException()
        override fun putFloat(key: String, value: Float) = throw UnsupportedOperationException()
        override fun putBoolean(key: String, value: Boolean) = throw UnsupportedOperationException()
        override fun remove(key: String) = throw UnsupportedOperationException()
        override fun clear() = throw UnsupportedOperationException()
        override fun commit(): Boolean {
            values.putAll(changes)
            return true
        }
        override fun apply() {
            commit()
        }
    }
}
