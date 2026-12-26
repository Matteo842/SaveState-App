package com.savestate.app.data

import com.savestate.app.data.model.GameProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AppStorageTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private var chosen: DataFolder? = null

    /** The app as it is after a start. The work is done at once, in this thread. */
    private fun start() = AppStorage(FileDataFolder(temporary.root), { chosen }, Dispatchers.Unconfined)
        .also { it.sync() }

    private fun profile(id: String, name: String = id, backups: Int = 0) =
        GameProfile(id, name, "PPSSPP", "/$id", backupCount = backups)

    private fun json(vararg profiles: GameProfile) = ProfilesJson.write(profiles.toList(), emptyMap())

    private fun folderWith(vararg profiles: GameProfile) = TestDataFolder("profiles.json" to json(*profiles))

    private fun internal(name: String) = File(temporary.root, name)

    private fun AppStorage.ids() = profiles.value.map { it.id }

    private fun TestDataFolder.ids() =
        ProfilesJson.parse(text("profiles.json")!!).also { assertTrue(it.isHealthy) }.entries.map { it.profile.id }

    private fun AppStorage.moveTo(folder: DataFolder) =
        runBlocking { changeFolder(folder) { chosen = folder } }

    @Test
    fun aNormalStartReadsAndWritesNothing() {
        val folder = folderWith(profile("a"), profile("b"))
        folder.files["settings.json"] = """{"maxBackups":9}""".toByteArray()
        chosen = folder
        val app = start()
        assertEquals(listOf("a", "b"), app.ids())
        assertEquals(9, app.settings.value.getInt("maxBackups"))
        assertEquals(AppStorage.State(isLoaded = true), app.state.value)
        assertNull(app.notice.value)
        assertEquals(0, folder.writes)
    }

    @Test
    fun changesAreFoundAtTheNextStartWithTheUnknownKeys() {
        val folder = TestDataFolder(
            "profiles.json" to """[{"id":"a","name":"A","emulator":"E","savePath":"/a","future":1}]""",
            "settings.json" to """{"maxBackups":9,"future":2}"""
        )
        chosen = folder
        start().apply {
            updateProfiles { list -> list.map { it.copy(isFavorite = true) } + profile("b") }
            updateSettings { it.put("maxBackups", 3) }
        }
        val app = start()
        assertEquals(listOf("a", "b"), app.ids())
        assertTrue(app.profiles.value[0].isFavorite)
        assertEquals(3, app.settings.value.getInt("maxBackups"))
        assertEquals(1, JSONArray(folder.text("profiles.json")).getJSONObject(0).getInt("future"))
        assertEquals(2, JSONObject(folder.text("settings.json")!!).getInt("future"))
    }

    @Test
    fun oneDamagedProfileDoesNotDeleteTheOthers() {
        val damaged = """[{"id":"a","name":"A","emulator":"E","savePath":"/a"},{"id":"b"}]"""
        val folder = TestDataFolder("profiles.json" to damaged)
        chosen = folder
        val app = start()
        assertEquals(listOf("a"), app.ids())
        val copy = folder.files.keys.single { "damaged" in it }
        assertEquals(damaged, folder.text(copy))
        assertTrue(app.notice.value!!.contains(copy))

        app.noticeSeen()
        app.updateProfiles { it + profile("c") }
        val next = start()
        assertEquals(listOf("a", "c"), next.ids())
        assertNull(next.notice.value)
    }

    @Test
    fun theSpareCopyGivesBackEverything() {
        val folder = folderWith(profile("a"), profile("b"))
        chosen = folder
        start().updateProfiles { it + profile("c") }
        folder.files["profiles.json"] = ByteArray(0)
        val app = start()
        assertEquals(setOf("a", "b", "c"), app.ids().toSet())
        assertEquals(setOf("a", "b", "c"), folder.ids().toSet())
        assertTrue(app.notice.value!!.contains("spare copy"))
    }

    @Test
    fun anUnreadableFileWithoutSpareIsKeptAside() {
        val folder = TestDataFolder("profiles.json" to "garbage", "settings.json" to "garbage")
        chosen = folder
        val app = start()
        assertEquals(emptyList<String>(), app.ids())
        assertNotNull(app.notice.value)
        app.updateProfiles { it + profile("new") }
        assertEquals(2, folder.files.count { "damaged" in it.key && String(it.value) == "garbage" })
        assertEquals(listOf("new"), folder.ids())
    }

    @Test
    fun aDamagedFileThatCannotBeCopiedIsNotOverwritten() {
        val inner = TestDataFolder("profiles.json" to """[{"id":"a","name":"A","emulator":"E","savePath":"/a"},{}]""")
        val original = inner.text("profiles.json")
        chosen = object : DataFolder {
            override fun read(name: String) = inner.read(name)
            override fun write(name: String, content: ByteArray) {
                if ("damaged" in name) throw IOException("No space left")
                inner.write(name, content)
            }
        }
        val app = start()
        assertEquals(listOf("a"), app.ids())
        assertTrue(app.state.value.isLoaded)
        assertNotNull(app.state.value.problem)
        assertEquals(original, inner.text("profiles.json"))
    }

    @Test
    fun anUnreachableFolderIsNotAnEmptyOne() {
        val folder = folderWith(profile("a"))
        folder.isReachable = false
        chosen = folder
        val app = start()
        assertFalse(app.state.value.isLoaded)
        assertNotNull(app.state.value.problem)
        app.updateSettings { it.put("darkThemeEnabled", false) }
        app.updateProfiles { it + profile("new") }
        assertEquals(0, temporary.root.list()!!.size)

        folder.isReachable = true
        app.sync()
        assertEquals(AppStorage.State(isLoaded = true), app.state.value)
        assertEquals(listOf("a", "new"), app.ids())
        assertEquals(listOf("a", "new"), folder.ids())
        assertFalse(JSONObject(folder.text("settings.json")!!).getBoolean("darkThemeEnabled"))
    }

    @Test
    fun changesMadeWhileTheFolderIsAwayAreWrittenWhenItReturns() {
        val folder = folderWith(profile("a"), profile("b"))
        chosen = folder
        val app = start()
        folder.isReachable = false
        app.updateProfiles { list -> list.filter { it.id != "a" } }
        assertTrue(app.state.value.isLoaded)
        assertNotNull(app.state.value.problem)
        assertEquals(listOf("b"), app.ids())
        assertEquals(0, temporary.root.list()!!.size)
        folder.isReachable = true
        app.sync()
        assertNull(app.state.value.problem)
        assertEquals(listOf("b"), folder.ids())
    }

    @Test
    fun aNewEmptyFolderReceivesEverything() {
        val old = folderWith(profile("a", backups = 4))
        old.files["settings.json"] = """{"maxBackups":9,"future":1}""".toByteArray()
        chosen = old
        val before = old.text("profiles.json")
        val new = TestDataFolder()
        val change = start().moveTo(new)
        assertEquals(StorageTexts.BACKUPS_STAY, change.warning)
        assertEquals(before, old.text("profiles.json"))

        val app = start()
        assertEquals(listOf("a"), app.ids())
        assertEquals("the backups are in the old folder", 0, app.profiles.value[0].backupCount)
        assertEquals(9, app.settings.value.getInt("maxBackups"))
        assertEquals(1, app.settings.value.getInt("future"))
    }

    @Test
    fun aNewFolderWithProfilesIsMergedById() {
        chosen = folderWith(profile("a", "old"), profile("b"))
        val new = folderWith(profile("a", "new", backups = 2), profile("c"))
        new.files["settings.json"] = """{"maxBackups":2,"compressionLevel":9}""".toByteArray()
        val app = start()
        app.updateSettings { it.put("maxBackups", 7) }
        assertEquals(2, app.moveTo(new).profilesFound)
        for (now in listOf(app, start())) {
            assertEquals(setOf("a", "b", "c"), now.ids().toSet())
            assertEquals(profile("a", "new", backups = 2), now.profiles.value.find { it.id == "a" })
            assertEquals(7, now.settings.value.getInt("maxBackups"))
            assertEquals(9, now.settings.value.getInt("compressionLevel"))
        }
    }

    @Test
    fun aFolderThatCannotBeUsedChangesNothing() {
        val old = folderWith(profile("a"))
        chosen = old
        val app = start()
        for (bad in listOf(TestDataFolder().apply { isReachable = false }, FullFolder())) {
            assertThrows(IOException::class.java) { app.moveTo(bad) }
            assertTrue(chosen === old)
        }
        // The new folder is fine, but the choice cannot be saved
        assertThrows(IOException::class.java) {
            runBlocking { app.changeFolder(TestDataFolder()) { throw IOException() } }
        }
        app.updateProfiles { it + profile("b") }
        assertEquals(listOf("a", "b"), old.ids())
    }

    @Test
    fun selectingTheSameFolderAgainKeepsTheUnsavedChanges() {
        val folder = folderWith(profile("a", "before"))
        chosen = folder
        val app = start()
        folder.isReachable = false
        app.updateProfiles { list -> list.map { it.copy(name = "after") } }
        folder.isReachable = true
        assertNull(app.moveTo(folder).warning)
        assertEquals("after", app.profiles.value.single().name)
        assertEquals("after", start().profiles.value.single().name)
    }

    @Test
    fun theFirstFolderReceivesWhatWasInTheInternalStorage() {
        val app = start()
        assertTrue(app.state.value.isLoaded)
        app.updateProfiles { it + profile("a") }
        assertTrue(internal("profiles.json").exists())
        val folder = folderWith(profile("b"))
        assertNull(app.moveTo(folder).warning)
        assertEquals(listOf("b", "a"), folder.ids())
        // It is not read again, or a deleted profile would come back
        assertFalse(internal("profiles.json").exists())
        app.updateProfiles { list -> list.filter { it.id != "a" } }
        assertEquals(listOf("b"), start().ids())
    }

    @Test
    fun profilesThatTheOldVersionWroteInTwoPlacesComeTogether() {
        internal("profiles.json").writeText(json(profile("a", "stale"), profile("inside")))
        internal("settings.json").writeText("""{"maxBackups":1}""")
        val folder = folderWith(profile("a"))
        folder.files["settings.json"] = """{"maxBackups":9}""".toByteArray()
        chosen = folder
        val app = start()
        assertEquals(listOf("a", "inside"), app.ids())
        assertEquals("a", app.profiles.value[0].name)
        assertEquals(9, app.settings.value.getInt("maxBackups"))
        assertEquals(StorageTexts.leftoversAdded(1), app.notice.value)
        assertEquals(listOf("a", "inside"), folder.ids())
        assertTrue(internal("old-profiles.json").exists())
        assertNull(start().notice.value)
    }

    @Test
    fun resetKeepsTheProfilesUntilTheNextFolder() {
        val old = folderWith(profile("a"))
        chosen = old
        assertTrue(runBlocking { start().leaveFolder { chosen = null } })
        val app = start()
        assertEquals(listOf("a"), app.ids())
        val next = TestDataFolder()
        app.moveTo(next)
        assertEquals(listOf("a"), next.ids())
        assertEquals(listOf("a"), old.ids())
    }

    @Test
    fun resetWithAnUnreachableFolderSaysThatItsProfilesAreNotHere() {
        val old = folderWith(profile("a"))
        old.isReachable = false
        chosen = old
        val app = start()
        assertFalse(runBlocking { app.leaveFolder { chosen = null } })
        assertEquals(AppStorage.State(isLoaded = true), app.state.value)
        old.isReachable = true
        assertEquals(1, app.moveTo(old).profilesFound)
        assertEquals(listOf("a"), app.ids())
    }

    @Test
    fun leavingAnUnreachableFolderForANewOneIsExplained() {
        chosen = folderWith(profile("a")).apply { isReachable = false }
        assertEquals(StorageTexts.OLD_FOLDER_NOT_READ, start().moveTo(TestDataFolder()).warning)
    }

    @Test
    fun killedDuringAnySaveNoProfileIsLost() {
        for (kill in 1..4) {
            val folder = folderWith(profile("a"), profile("b"))
            chosen = folder
            val app = start()
            folder.killAtWrite = kill
            try {
                app.updateProfiles { it + profile("c") }
                app.updateSettings { it.put("maxBackups", 2) }
            } catch (e: TestDataFolder.Killed) {
                // As expected
            }
            folder.killAtWrite = null
            assertTrue("kill at $kill", start().ids().containsAll(listOf("a", "b")))
        }
    }
}
