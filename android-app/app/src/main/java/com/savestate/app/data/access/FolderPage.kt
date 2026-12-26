package com.savestate.app.data.access

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

data class FolderEntry(val name: String, val isFolder: Boolean, val size: Long)

/**
 * A part of the content of a folder, small enough for one call between two processes
 * (Android refuses calls of about 1 MB).
 *
 * @property complete false when more entries follow: ask again after the last name
 */
class FolderPage(val entries: List<FolderEntry>, val complete: Boolean) {

    companion object {
        const val MAX_BYTES = 128 * 1024

        /**
         * @param names names of the whole folder, in any order
         * @param describe details of a name, null to leave it out
         */
        fun encode(
            names: Collection<String>,
            after: String,
            maxBytes: Int = MAX_BYTES,
            describe: (String) -> FolderEntry?
        ): ByteArray {
            val content = ByteArrayOutputStream()
            val output = DataOutputStream(content)
            for (name in names.filter { it > after }.sorted()) {
                if (content.size() >= maxBytes) {
                    output.writeByte(MORE)
                    return content.toByteArray()
                }
                val entry = describe(name) ?: continue
                output.writeByte(if (entry.isFolder) FOLDER else FILE)
                output.writeUTF(entry.name)
                output.writeLong(entry.size)
            }
            output.writeByte(END)
            return content.toByteArray()
        }

        fun decode(bytes: ByteArray): FolderPage {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            val entries = ArrayList<FolderEntry>()
            while (true) {
                val type = input.readByte().toInt()
                if (type == END || type == MORE) return FolderPage(entries, complete = type == END)
                entries += FolderEntry(input.readUTF(), type == FOLDER, input.readLong())
            }
        }

        private const val END = 0
        private const val MORE = 1
        private const val FILE = 2
        private const val FOLDER = 3
    }
}
