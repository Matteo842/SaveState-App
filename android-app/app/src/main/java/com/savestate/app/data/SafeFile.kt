package com.savestate.app.data

import java.io.IOException
import java.util.zip.CRC32

/**
 * A text file with a spare copy ("profiles.json" and "profiles.json.bak"). The app can be
 * killed at any moment: one of the two is always complete.
 *
 * @param isHealthy tells whether a text is complete and can be used.
 */
class SafeFile(private val name: String, private val isHealthy: (String) -> Boolean) {

    private val spareName = "$name.bak"

    /** Both files of this name, for who has to delete or move them. The spare goes first. */
    val fileNames = listOf(spareName, name)

    /**
     * What was read.
     * @param main null when the file does not exist.
     * @param spare read only when [main] is missing or damaged.
     */
    class Content(val main: String?, val spare: String?, val isHealthy: Boolean)

    fun read(folder: DataFolder): Content {
        val main = folder.read(name)
        if (main != null && isHealthy(main.text())) return Content(main.text(), null, true)
        // Before calling it damaged, make sure that it was not a bad read.
        if (main != null && !main.contentEquals(folder.read(name))) {
            throw IOException("\"$name\" cannot be read")
        }
        return Content(main?.text(), folder.read(spareName)?.text(), false)
    }

    /**
     * Replaces the content. A healthy file is overwritten only after the new content is
     * complete in the other one, and a damaged file only after a copy of it was kept.
     */
    fun write(folder: DataFolder, text: String) {
        keepDamaged(folder)
        val main = folder.read(name)
        val mainIsHealthy = main != null && isHealthy(main.text())
        val order = if (mainIsHealthy) listOf(spareName, name) else listOf(name, spareName)
        for (file in order) writeAndCheck(folder, file, text.toByteArray())
    }

    /**
     * Copies the damaged files, if any, to names like "profiles-damaged-1a2b3c4d.json".
     * The same content always gets the same name, so there is one copy of it.
     * Returns the name of the copy of the main file, or null when that is not damaged.
     */
    fun keepDamaged(folder: DataFolder): String? {
        val main = folder.read(name)
        if (main != null && isHealthy(main.text())) return null
        folder.read(spareName)?.let { if (!isHealthy(it.text())) keep(folder, it) }
        return main?.let { keep(folder, it) }
    }

    private fun keep(folder: DataFolder, content: ByteArray): String {
        val code = "%08x".format(CRC32().apply { update(content) }.value)
        val copy = "${name.substringBeforeLast('.')}-damaged-$code.${name.substringAfterLast('.')}"
        if (!content.contentEquals(folder.read(copy))) writeAndCheck(folder, copy, content)
        return copy
    }

    private fun writeAndCheck(folder: DataFolder, file: String, content: ByteArray) {
        folder.write(file, content)
        if (!content.contentEquals(folder.read(file))) {
            throw IOException("\"$file\" was not written completely")
        }
    }

    private fun ByteArray.text() = String(this, Charsets.UTF_8)
}
