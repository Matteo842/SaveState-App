package com.savestate.app.data

import java.io.IOException

/** A backup folder in memory, which can disappear or stop working in the middle of a write. */
class TestDataFolder(vararg files: Pair<String, String>) : DataFolder {

    val files = HashMap<String, ByteArray>().apply { files.forEach { put(it.first, it.second.toByteArray()) } }
    var isReachable = true
    var writes = 0

    /** The app is killed in the middle of this write: only half of the content arrives. */
    var killAtWrite: Int? = null

    class Killed : Error()

    fun text(name: String) = files[name]?.let { String(it) }

    override fun read(name: String): ByteArray? {
        if (!isReachable) throw FolderUnreachable()
        return files[name]
    }

    override fun write(name: String, content: ByteArray) {
        if (!isReachable) throw FolderUnreachable()
        if (++writes == killAtWrite) {
            files[name] = content.copyOf(content.size / 2)
            throw Killed()
        }
        files[name] = content.copyOf()
    }
}

/** The storage accepts everything and keeps only a part. */
class FullFolder : DataFolder {
    private val files = HashMap<String, ByteArray>()
    override fun read(name: String) = files[name]
    override fun write(name: String, content: ByteArray) {
        files[name] = content.copyOf(content.size / 2)
        if (content.size > 1000) throw IOException("No space left")
    }
}
