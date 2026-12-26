package com.savestate.app.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A folder where the app keeps its own small files (profiles, settings): the backup folder
 * chosen by the user, or the internal storage before that choice.
 *
 * Every function throws when it fails. A folder that cannot be reached is an error: it must
 * never look like an empty folder.
 */
interface DataFolder {
    /** The content of the file, or null when the folder is there and the file is not. */
    fun read(name: String): ByteArray?

    /** Creates the file, or replaces its whole content. */
    fun write(name: String, content: ByteArray)
}

/** The folder is not there: SD card removed, permission revoked, folder deleted. */
class FolderUnreachable(cause: Exception? = null) :
    IOException("The backup folder cannot be reached", cause)

/** A [DataFolder] in the internal storage of the app. */
class FileDataFolder(private val folder: File) : DataFolder {

    override fun read(name: String): ByteArray? =
        File(folder, name).let { if (it.exists()) it.readBytes() else null }

    override fun write(name: String, content: ByteArray) {
        FileOutputStream(File(folder, name)).use {
            it.write(content)
            it.fd.sync()
        }
    }

    fun delete(name: String) {
        Files.deleteIfExists(File(folder, name).toPath())
    }

    /** Renames a file that is not needed any more, so that it is not read again. */
    fun retire(name: String) {
        val file = File(folder, name)
        if (!file.exists()) return
        Files.move(file.toPath(), File(folder, "old-$name").toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
