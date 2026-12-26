package com.savestate.app.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameProfileTest {

    private fun profile(id: String, path: String, prefix: String? = null, emulator: String = "RetroArch") =
        GameProfile(id, "Name $id", emulator, path, gameFilePrefix = prefix)

    @Test
    fun twoGamesInTheSameFolderAreDifferent() {
        assertFalse(profile("1", "/saves", "Zelda").savesTheSameAs(profile("2", "/saves", "Mario")))
        assertFalse(profile("1", "/saves", "Zelda").savesTheSameAs(profile("2", "/saves")))
    }

    @Test
    fun twoSaveFoldersOfTheSameGameAreDifferent() {
        val savedata = "/storage/emulated/0/Android/data/org.ppsspp.ppsspp/files/PSP/SAVEDATA"
        val data = profile("1", "$savedata/UCUS98653DATA00", emulator = "PPSSPP")
        assertFalse(data.savesTheSameAs(profile("2", "$savedata/UCUS98653PROFILE00", emulator = "PPSSPP")))
    }

    @Test
    fun theSameSaveIsRecognizedAlsoWithAnotherName() {
        assertTrue(profile("1", "/saves", "Zelda").savesTheSameAs(profile("2", "/saves", "Zelda")))
        assertTrue(profile("1", "/saves/a").savesTheSameAs(profile("2", "/saves/a")))
        assertFalse(profile("1", "/saves/a").savesTheSameAs(profile("2", "/saves/a", emulator = "Eden")))
    }
}
