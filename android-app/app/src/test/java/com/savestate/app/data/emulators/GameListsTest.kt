package com.savestate.app.data.emulators

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The lists of names that come with the app. Many ids of the PSP list once had the name of
 * another game, so the save states of one game were shown as those of another. The names are
 * the ones of the Redump database.
 */
class GameListsTest {

    private val psp = JSONObject(File("src/main/assets/psp_game_database.json").readText())

    @Test
    fun pspIdsHaveTheNameOfTheirGame() {
        val names = mapOf(
            "ULUS10041" to "Grand Theft Auto: Liberty City Stories",
            "UCUS98612" to "Wipeout Pure",
            "UCUS98662" to "LocoRoco",
            "UCUS98744" to "LittleBigPlanet",
            "ULUS10290" to "Metal Gear Solid: Portable Ops Plus",
            "ULUS10297" to "Final Fantasy Tactics: The War of the Lions",
            "ULUS10336" to "Crisis Core: Final Fantasy VII",
            "ULUS10437" to "Dissidia Final Fantasy",
            "ULUS10505" to "Kingdom Hearts: Birth by Sleep"
        )
        assertEquals(names, names.mapValues { psp.optString(it.key) })
    }
}
