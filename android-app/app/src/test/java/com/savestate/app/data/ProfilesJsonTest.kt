package com.savestate.app.data

import com.savestate.app.data.model.GameProfile
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilesJsonTest {

    /** As version 0.9.11 writes it. */
    private val oldFile = """
        [
          {
            "id": "a",
            "name": "Zelda {USA} \"GOTY\"",
            "emulator": "Dolphin",
            "savePath": "content:\/\/tree\/primary%3ASaves",
            "parentPath": "content:\/\/tree\/primary%3A",
            "backupCount": 3,
            "lastBackup": "2026-12-01 10:00",
            "isFavorite": true
          },
          {
            "id": "b",
            "name": "Pokémon",
            "emulator": "RetroArch",
            "savePath": "\/data\/b",
            "backupCount": 0,
            "isFavorite": false,
            "gameFilePrefix": "Pokemon",
            "requiresRoot": true
          },
          { "id": "c", "name": "Mario", "emulator": "Eden", "savePath": "content:\/\/c" }
        ]
    """.trimIndent()

    private fun ids(parsed: ProfilesJson.Parsed) = parsed.entries.map { it.profile.id }

    @Test
    fun readsTheFilesOfTheOldVersion() {
        val parsed = ProfilesJson.parse(oldFile)
        assertTrue(parsed.isHealthy)
        assertEquals(
            GameProfile(
                id = "a", name = "Zelda {USA} \"GOTY\"", emulator = "Dolphin",
                savePath = "content://tree/primary%3ASaves", parentPath = "content://tree/primary%3A",
                backupCount = 3, lastBackup = "2026-12-01 10:00", isFavorite = true
            ),
            parsed.entries[0].profile
        )
        assertEquals("Pokemon", parsed.entries[1].profile.gameFilePrefix)
        assertTrue(parsed.entries[1].profile.requiresRoot)
        assertEquals(null, parsed.entries[2].profile.parentPath)
    }

    @Test
    fun oneDamagedEntryDoesNotTakeTheOthersAway() {
        val parsed = ProfilesJson.parse(
            """[{"id":"a","name":"A","emulator":"E","savePath":"/a"}, {"id":"x"}, 7, null,
               {"id":"b","name":"B","emulator":"E","savePath":"/b"}]"""
        )
        assertFalse(parsed.isHealthy)
        assertEquals(listOf("a", "b"), ids(parsed))
    }

    @Test
    fun aFileCutAnywhereGivesTheProfilesThatAreComplete() {
        val endOfFirst = oldFile.indexOf('}', oldFile.indexOf("isFavorite")) + 1
        for (length in 0 until oldFile.length) {
            val parsed = ProfilesJson.parse(oldFile.take(length))
            assertFalse(parsed.isHealthy)
            if (length >= endOfFirst) assertEquals("a", ids(parsed).first())
        }
        assertEquals(listOf("a", "b"), ids(ProfilesJson.parse(oldFile.dropLast(20))))
    }

    @Test
    fun damageInTheMiddleDoesNotHideWhatFollows() {
        assertEquals(listOf("a", "c"), ids(ProfilesJson.parse(oldFile.replace("\"Pokémon\",", "\"Pok"))))
    }

    @Test
    fun aTextThatIsNotAListIsDamaged() {
        for (text in listOf("", "\u0000\u0000\u0000", "{}", "hello")) {
            assertFalse(text, ProfilesJson.parse(text).isHealthy)
            assertEquals(0, ProfilesJson.parse(text).entries.size)
        }
        assertTrue(ProfilesJson.parse("[]").isHealthy)
    }

    @Test
    fun unknownKeysSurviveAndEmptyValuesAreRemoved() {
        val entry = ProfilesJson.parse(
            """[{"id":"a","name":"A","emulator":"E","savePath":"/a","lastBackup":"x","cloud":{"id":5}}]"""
        ).entries.single()
        val text = ProfilesJson.write(
            listOf(entry.profile.copy(name = "New", lastBackup = null)), mapOf("a" to entry.json)
        )
        val json = JSONArray(text).getJSONObject(0)
        assertEquals("New", json.getString("name"))
        assertEquals(5, json.getJSONObject("cloud").getInt("id"))
        assertFalse(json.has("lastBackup"))
        assertFalse(json.has("requiresRoot"))
    }

    @Test
    fun mergeKeepsEveryIdOnceAndPrefersTheFirstList() {
        fun profile(id: String, name: String) = GameProfile(id, name, "E", "/$id")
        val merged = ProfilesJson.merge(
            listOf(profile("a", "first"), profile("b", "first")),
            listOf(profile("c", "second"), profile("a", "second"))
        )
        assertEquals(listOf("a" to "first", "b" to "first", "c" to "second"), merged.map { it.id to it.name })
    }

    /** Without it, a profile of Kenji-NX could use the folder of another game. */
    @Test
    fun theOwnerOfTheFolderIsKept() {
        val profile = GameProfile("a", "Zelda", "Kenji-NX", "content://x", saveOwner = "01007EF00011E000-1-01")
        val again = ProfilesJson.parse(ProfilesJson.write(listOf(profile), emptyMap())).entries.single()
        assertEquals(profile, again.profile)
        assertFalse(ProfilesJson.write(listOf(profile.copy(saveOwner = null)), mapOf("a" to again.json)).contains("saveOwner"))
    }
}
