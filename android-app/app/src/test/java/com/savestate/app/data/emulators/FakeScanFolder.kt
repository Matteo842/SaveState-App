package com.savestate.app.data.emulators

/**
 * A folder tree made of the paths of its files, for the tests of the scanners.
 *
 * @param contents paths of the files that a scanner reads, with their content
 */
class FakeScanFolder private constructor(
    name: String,
    private val path: String,
    private val paths: List<String>,
    private val contents: Map<String, ByteArray>,
    parent: ScanFolder?
) : ScanFolder(name, path, parent) {

    constructor(name: String, vararg paths: String, contents: Map<String, ByteArray> = emptyMap()) :
        this(name, "/$name", paths.map { "/$name/$it" }, contents.mapKeys { "/$name/${it.key}" }, null)

    private val below = (paths + contents.keys).filter { it.startsWith("$path/") }.map { it.removePrefix("$path/") }

    override fun readFiles() = below.filter { it.isNotEmpty() && '/' !in it }.distinct().map { ScanFile(it, 1) }

    /** A path that ends with "/" is an empty folder. */
    override fun readFolders() = below.filter { '/' in it }.map { it.substringBefore('/') }.distinct()
        .map { FakeScanFolder(it, "$path/$it", paths, contents, this) }

    override fun readLastModified() = 1L

    override fun read(fileName: String): ByteArray = contents.getValue("$path/$fileName")

    /** Every file below this folder, with its path from here. */
    fun allFiles(): List<String> = below.filter { !it.endsWith("/") }

    fun at(address: String): FakeScanFolder = FakeScanFolder(address.substringAfterLast('/'), address, paths, contents, null)
}
