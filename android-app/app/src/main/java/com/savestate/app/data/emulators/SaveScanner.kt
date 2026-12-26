package com.savestate.app.data.emulators

import com.savestate.app.data.model.DetectedGame

/**
 * Finds the saves of one emulator.
 *
 * The folder can be the main one of the emulator, one of the folders inside it, or a wrong
 * one: a scanner recognizes what it gets from the content more than from the name, and
 * returns nothing when it recognizes nothing.
 */
fun interface SaveScanner {
    fun scan(folder: ScanFolder): List<DetectedGame>
}

/** Added to the name of a save that contains more games: restoring it changes all of them. */
internal const val SHARED = "shared by all games"

/**
 * For folders with an unknown content: the user has picked it, so offer it as it is.
 * Not when it has other folders: they can be anything, also the games themselves.
 */
internal fun ScanFolder.asUnknownSave(): List<DetectedGame> =
    if (files.isEmpty() || folders.isNotEmpty()) emptyList()
    else listOf(asSave(name.ifEmpty { "folder" }, "Whole folder \"$name\""))
