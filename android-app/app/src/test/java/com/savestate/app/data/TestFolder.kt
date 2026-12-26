package com.savestate.app.data

import java.io.File
import java.io.IOException
import java.io.InputStream

/** A save folder in memory that can be told to fail. */
class TestFolder(vararg files: Pair<String, String>) : SaveFolder {
    val files = LinkedHashMap<String, ByteArray>().apply {
        files.forEach { (path, text) -> put(path, text.toByteArray()) }
    }
    var failOnOpen: String? = null
    var failWhileReading: String? = null

    /** Called before each write: throw here to make it fail. */
    var beforeWrite: (path: String, writeNumber: Int) -> Unit = { _, _ -> }

    /** Writes only half of this file, without any error. */
    var cutShort: String? = null

    /** Folders that have the name of a save file. */
    val folders = HashSet<String>()
    private var writes = 0

    override fun listFiles(subfolders: Boolean): List<SaveFile> =
        files.filterKeys { subfolders || '/' !in it }.map { SaveFile(it.key, it.value.size.toLong()) }

    override fun open(path: String): InputStream {
        if (path == failOnOpen) throw IOException("permission denied")
        val content = files[path] ?: throw IOException("$path does not exist")
        if (path != failWhileReading) return content.inputStream()
        return object : InputStream() {
            private var position = 0
            override fun read(): Int =
                if (position == content.size / 2) throw IOException("I/O error") else content[position++].toInt()
        }
    }

    override fun write(path: String, source: File) {
        beforeWrite(path, ++writes)
        if (path in folders) throw IOException("$path is a folder")
        val content = source.readBytes()
        files[path] = if (path == cutShort) content.copyOf(content.size / 2) else content
    }

    // As SaveFolder says: a folder stays where it is.
    override fun delete(path: String) {
        files.remove(path)
    }

    fun texts(): Map<String, String> = files.mapValues { String(it.value) }
}
