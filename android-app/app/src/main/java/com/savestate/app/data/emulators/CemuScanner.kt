package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Cemu for Android and WatermelonU (Wii U), below the folder of their data:
 *
 *   mlc01/usr/save/00050000/<8 hex>/user/<account>, user/common    the save
 *                                  /meta/meta.xml, saveinfo.xml    name of the game, dates
 *
 * 00050002 is for the demos. One save has all the accounts of the console: "common" belongs
 * to all of them, so they cannot be restored one by one. There are no save states.
 *
 * Names from iosu_acp.cpp and ActiveSettings.cpp of Cemu for Android 0.5.
 */
object CemuScanner : SaveScanner {

    private val GAMES = arrayOf("00050000", "00050002")
    private val HEX8 = Regex("^[0-9a-fA-F]{8}$")
    private val NAME = Regex("<longname_(\\w+)[^>]*>([^<]*)</longname_")

    override fun scan(folder: ScanFolder): List<DetectedGame> {
        if (folder.isNamed(*GAMES)) return savesIn(folder)
        if (HEX8.matches(folder.name) && folder.folder("user") != null) return listOfNotNull(save(folder))
        val saves = folder.below("mlc01", "usr", "save")
            ?: folder.below("usr", "save")
            ?: folder.folder("save")
            ?: folder
        return GAMES.mapNotNull { saves.folder(it) }.flatMap(::savesIn)
    }

    private fun savesIn(folder: ScanFolder) = folder.folders.filter { HEX8.matches(it.name) }.mapNotNull(::save)

    /** null when the game has made its folders but has not saved yet. */
    private fun save(title: ScanFolder): DetectedGame? {
        val files = title.folder("user")?.countAllFiles()?.takeIf { it > 0 } ?: return null
        return title.asSave(title.name, nameOf(title) ?: title.name, files)
    }

    private fun nameOf(title: ScanFolder): String? {
        val meta = title.folder("meta") ?: return null
        val xml = meta.files.firstOrNull { it.name.equals("meta.xml", ignoreCase = true) } ?: return null
        return nameIn(String(meta.read(xml.name), Charsets.UTF_8))
    }

    /** The English name, or the first one that there is. Long names have more lines. */
    internal fun nameIn(metaXml: String): String? {
        val names = NAME.findAll(metaXml).map { it.groupValues[1] to clean(it.groupValues[2]) }
            .filter { it.second.isNotEmpty() }.toList()
        return (names.firstOrNull { it.first == "en" } ?: names.firstOrNull())?.second
    }

    private fun clean(text: String): String = text
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
        .replace(Regex("&#(1[03]|x[aAdD]);"), " ").replace("&amp;", "&")
        .replace(Regex("\\s+"), " ").trim()
}
