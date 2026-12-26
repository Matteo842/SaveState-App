package com.savestate.app.data.access

import com.savestate.app.data.SaveFile
import com.savestate.app.data.SaveFolder
import java.io.File
import java.io.InputStream

/** A save folder in a protected place, reached through [files]. */
class PrivilegedSaveFolder(
    private val files: PrivilegedFiles,
    private val folder: String,
    private val workDir: File
) : SaveFolder {

    override fun listFiles(subfolders: Boolean): List<SaveFile> =
        files.listFilesWithSize(folder, subfolders)

    override fun open(path: String): InputStream = files.open("$folder/$path", workDir)

    override fun checkWritable(paths: List<String>) = files.checkWritable(paths.map { "$folder/$it" })

    override fun write(path: String, source: File) = files.writeFile(source, "$folder/$path")

    override fun delete(path: String) = files.deleteFile("$folder/$path")
}
