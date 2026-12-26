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

    /** The ones after the first are from the games that Peanuts Native and Banana Native know. */
    @Test
    fun switchIdsHaveTheNameOfTheirGame() {
        val games = JSONObject(File("src/main/assets/switch_game_database.json").readText()).getJSONObject("games")
        val names = mapOf(
            "0100F2C0115B6000" to "The Legend of Zelda™: Tears of the Kingdom",
            "01006F8002326000" to "Animal Crossing: New Horizons",
            "0100B04011742000" to "Monster Hunter Rise",
            "0400C3F00006E000" to "Mario Kart World"
        )
        assertEquals(names, names.mapValues { games.optString(it.key) })
        assertEquals(emptyList<String>(), games.keys().asSequence().filterNot { Regex("[0-9A-Fa-f]{16}").matches(it) }.toList())
    }
}
