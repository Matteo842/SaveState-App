package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame
import java.nio.charset.Charset
import java.text.Normalizer

/**
 * The PlayStation 2 emulators made from PCSX2: ARMSX2, and AetherSX2 with its changed copy
 * NetherSX2.
 *
 *   memcards/mcd001.ps2, mcd002.ps2     cards for all the games. Also .mc2 .bin .mcd .mcr
 *   memcards/<serial>.ps2               card of one game (ARMSX2, "Per-Game Memory Cards").
 *                                       <serial>.ps2x next to it has saves not yet written into it
 *   memcards/<any name>/                a card can also be a folder: see [savesIn]
 *   sstates/<serial> (<crc>).01.p2s     also .resume, and only in ARMSX2 .autosave and
 *                                       .autosave.2 to .autosave.5. The older state of a slot
 *                                       is kept as .p2s.backup. The picture is inside the state
 *
 * Names from the source of ARMSX2 3.0.6: VMManager.cpp, Autosave.h, MemoryCardFile.cpp and
 * MemoryCardFolder.cpp. The Android app of AetherSX2 is not open source; PCSX2 of its time has
 * the same names. ARMSX2 keeps its own copies of the cards in memcard-backups: not needed here.
 */
object Ps2Scanner : SaveScanner {

    private const val STATE_ENDING = "\\.(\\d{2}|resume|autosave(\\.\\d)?)\\.p2s(\\.backup)?"
    private val STATE = Regex("^(.+)$STATE_ENDING$")
    private val CARD_FILE = Regex("^.+\\.(ps2|mc2|bin|mcd|mcr|conquestcard)$", RegexOption.IGNORE_CASE)
    private val CARD_OF_GAME = Regex("^([A-Z]{4}-\\d{5})\\.ps2x?$", RegexOption.IGNORE_CASE)

    /** The file that makes a folder a memory card. Its name does not have to end with ".ps2". */
    private const val SUPERBLOCK = "_pcsx2_superblock"

    /** The files that the emulator adds to a folder card, and "_pcsx2_deleted_<save>". */
    private const val OWN_FILES = "_pcsx2_"

    /** Settings of the console, not of a game: "BADATA-SYSTEM", "BWNETCNF". */
    private val CONSOLE_SETTINGS = listOf("DATA-SYSTEM", "BWNETCNF")

    val ENDINGS = listOf(STATE_ENDING)

    /** "SLUS-20062 (5E115FB6).01.p2s" -> "SLUS-20062 (5E115FB6)" */
    fun getStateGameId(fileName: String): String? = STATE.matchEntire(fileName)?.groupValues?.get(1)

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        if (isFolderCard(folder)) {
            val card = folder.asSave(folder.name, "PS2 memory card ${folder.name}, $SHARED", folder.countAllFiles())
            return listOf(card) + savesIn(folder)
        }
        val cards = folder.folder("memcards")
        val states = folder.folder("sstates")
        if (cards != null || states != null) return cards?.let(::cardsIn).orEmpty() + states?.let(::statesIn).orEmpty()
        return (cardsIn(folder) + statesIn(folder)).ifEmpty { folder.asUnknownSave() }
    }

    private fun cardsIn(folder: ScanFolder): List<DetectedGame> {
        // Elsewhere a ".bin" is more likely a game than a card.
        fun isCard(name: String) =
            if (folder.isNamed("memcards")) CARD_FILE.matches(name) else name.endsWith(".ps2", ignoreCase = true)

        val folderCards = folder.folders.filter(::isFolderCard)
        val cards = folder.files.map { it.name }.filter(::isCard) +
            folder.folders.filter { it in folderCards || it.name.endsWith(".ps2", ignoreCase = true) }.map { it.name }
        if (cards.isEmpty()) return emptyList()

        val all = folder.asSave("memcards", "PS2 memory cards, $SHARED (${cards.sorted().joinToString(", ")})", cards.size)
        val ofOneGame = folder.filesByGame { CARD_OF_GAME.matchEntire(it)?.groupValues?.get(1) }
            .map { (game, files) -> folder.asSaveOf(game, files, game, "$game (Memory Card)") }
        return listOf(all) + ofOneGame + folderCards.flatMap(::savesIn)
    }

    private fun isFolderCard(folder: ScanFolder) = folder.files.any { it.name == SUPERBLOCK }

    /**
     * The saves of a folder card, one folder for each: "BASLUS-20062GTA30". A game can have more
     * than one, as on a real card, where each of them can also be copied alone.
     *
     * Each can be saved and restored by itself. Everything about it is inside its folder: the
     * order and the dates of its files (_pcsx2_index) and their attributes (_pcsx2_meta...). The
     * superblock has only the format of the card, and the emulator makes the table of the used
     * space again from the folders each time that it opens the card. So no other save changes.
     *
     * But the card itself has to be there: without its superblock the emulator does not use it.
     */
    private fun savesIn(card: ScanFolder): List<DetectedGame> = card.folders
        .filter { save -> !save.name.startsWith(OWN_FILES) && CONSOLE_SETTINGS.none { it in save.name } }
        .filter { it.files.isNotEmpty() }
        .map { save ->
            val place = "${save.name} in ${card.name}"
            save.asSave(save.name, titleOf(save)?.let { "$it ($place)" } ?: place)
        }

    private fun titleOf(save: ScanFolder): String? =
        save.files.firstOrNull { it.name == "icon.sys" }?.let { titleIn(save.read(it.name)) }

    /**
     * The title that the console shows for a save. In icon.sys it is at 0xC0, up to 68 bytes in
     * Shift-JIS, usually with wide letters. The number at 6 tells where its second line starts.
     */
    internal fun titleIn(icon: ByteArray): String? {
        if (icon.size < TITLE_END || String(icon, 0, 4, Charsets.US_ASCII) != "PS2D") return null
        val title = icon.copyOfRange(TITLE_START, TITLE_END).takeWhile { it != 0.toByte() }.toByteArray()
        val secondLine = ((icon[6].toInt() and 0xFF) or ((icon[7].toInt() and 0xFF) shl 8)).coerceAtMost(title.size)
        val shiftJis = Charset.forName("Shift_JIS")
        val lines = String(title, 0, secondLine, shiftJis) + " " +
            String(title, secondLine, title.size - secondLine, shiftJis)
        return Normalizer.normalize(lines, Normalizer.Form.NFKC).replace(Regex("\\s+"), " ").trim().ifEmpty { null }
    }

    private const val TITLE_START = 0xC0
    private const val TITLE_END = TITLE_START + 68

    private fun statesIn(folder: ScanFolder) = folder.filesByGame(::getStateGameId).map { (game, files) ->
        folder.asSaveOf(game, files, game, "$game (Save States)")
    }
}
