package com.savestate.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** A file or folder found in a folder that the user gave access to. */
data class SafEntry(
    val uri: Uri,
    val name: String,
    val isFolder: Boolean,
    val size: Long,
    val lastModified: Long
)

/**
 * File operations through SAF that throw when they fail. DocumentFile hides the errors:
 * a folder that cannot be listed looks like an empty one, and a new file can get another
 * name ("file0" becomes "file0.bin").
 */
class SafDocuments(private val resolver: ContentResolver) {

    fun children(folder: Uri): List<SafEntry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(
            folder, DocumentsContract.getDocumentId(folder)
        )
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED
        )
        val cursor = resolver.query(uri, columns, null, null, null)
            ?: throw IOException("The folder cannot be listed")
        return cursor.use {
            val entries = ArrayList<SafEntry>()
            while (it.moveToNext()) {
                entries += SafEntry(
                    uri = DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(0)),
                    name = it.getString(1).orEmpty(),
                    isFolder = it.getString(2) == Document.MIME_TYPE_DIR,
                    size = it.getLong(3),
                    lastModified = it.getLong(4)
                )
            }
            entries
        }
    }

    fun read(file: Uri): InputStream =
        resolver.openInputStream(file) ?: throw IOException("The file cannot be opened")

    /** Replaces the whole content of [file]. */
    fun write(file: Uri, source: File) {
        val output = resolver.openOutputStream(file, "wt")
            ?: throw IOException("The file cannot be written")
        output.use { out ->
            source.inputStream().use { it.copyTo(out) }
            // Without this Android writes later: a phone that turns off meanwhile has an empty file.
            // Not every provider can do it: some give a pipe and not a file.
            runCatching { (out as? FileOutputStream)?.fd?.sync() }
        }
    }

    fun createFile(folder: Uri, name: String): Uri = create(folder, "application/octet-stream", name)

    fun createFolder(folder: Uri, name: String): Uri = create(folder, Document.MIME_TYPE_DIR, name)

    fun rename(document: Uri, name: String): Uri {
        // null means that the address of the document did not change
        val renamed = DocumentsContract.renameDocument(resolver, document, name) ?: document
        val realName = nameOf(renamed)
        if (realName != name) throw IOException("\"$name\" was stored as \"$realName\"")
        return renamed
    }

    fun delete(document: Uri) {
        if (!DocumentsContract.deleteDocument(resolver, document)) {
            throw IOException("The file cannot be deleted")
        }
    }

    /** Creates a document and makes sure that it has exactly the requested name. */
    private fun create(folder: Uri, mimeType: String, name: String): Uri {
        val created = DocumentsContract.createDocument(resolver, folder, mimeType, name)
            ?: throw IOException("\"$name\" cannot be created")
        if (nameOf(created) == name) return created
        return try {
            rename(created, name)
        } catch (e: Exception) {
            // It is new and empty: remove it instead of leaving a file with a wrong name.
            runCatching { delete(created) }
            throw IOException("\"$name\" cannot be created with this name", e)
        }
    }

    private fun nameOf(document: Uri): String? =
        resolver.query(document, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    companion object {
        /** The folder that the user has picked, from the address of one below it. */
        fun pickedFolderOf(document: Uri): Uri? =
            if (!DocumentsContract.isTreeUri(document)) null
            else DocumentsContract.buildDocumentUriUsingTree(document, DocumentsContract.getTreeDocumentId(document))

        /**
         * Path of a document below [folderId], null when the ids do not tell it. They are free
         * texts, but they are paths for the storage of Android ("primary:PSP/SAVEDATA") and for
         * all the emulators that have an own provider ("root/GC").
         */
        fun pathBelow(folderId: String, documentId: String): String? {
            val start = if (folderId.endsWith(":") || folderId.endsWith("/")) folderId else "$folderId/"
            if (!documentId.startsWith(start)) return null
            val path = documentId.removePrefix(start)
            return path.takeIf { it.split('/').none { part -> part.isEmpty() || part == "." || part == ".." } }
        }
    }
}

/**
 * A save folder reached through SAF.
 *
 * @param below path of the save folder below [root], when it may be missing: then it has no
 *        files, and it is made when the first one is written
 */
class SafSaveFolder(
    private val documents: SafDocuments,
    private val root: Uri,
    private val below: String = ""
) : SaveFolder {

    // Folder path -> what it contains by name. Asking Android each time is very slow.
    private val listings = HashMap<String, MutableMap<String, SafEntry>>()

    override fun listFiles(subfolders: Boolean): List<SaveFile> {
        val found = ArrayList<SaveFile>()
        fun visit(folderPath: String, folder: Uri) {
            for (entry in entriesOf(folderPath, folder).values) {
                val path = join(folderPath, entry.name)
                if (!entry.isFolder) found += SaveFile(path, entry.size)
                else if (subfolders) visit(path, entry.uri)
            }
        }
        folderFor(below, create = false)?.let { visit(below, it) }
        return if (below.isEmpty()) found else found.map { it.copy(path = it.path.removePrefix("$below/")) }
    }

    override fun open(path: String): InputStream {
        val entry = find(join(below, path)) ?: throw IOException("\"$path\" does not exist")
        return documents.read(entry.uri)
    }

    override fun write(path: String, source: File) = writeFromRoot(join(below, path), source)

    private fun writeFromRoot(path: String, source: File) {
        val name = path.substringAfterLast('/')
        val folderPath = path.substringBeforeLast('/', "")
        val folder = folderFor(folderPath, create = true)!!
        val entries = entriesOf(folderPath, folder)
        val existing = entries[name]
        if (existing != null && existing.isFolder) throw IOException("\"$path\" is a folder")
        val file = existing?.uri ?: documents.createFile(folder, name)
        entries[name] = SafEntry(file, name, isFolder = false, size = source.length(), lastModified = 0)
        documents.write(file, source)
    }

    override fun delete(path: String) {
        val fullPath = join(below, path)
        // For Android a folder is a document too: it would be deleted with all that it contains.
        val entry = find(fullPath)?.takeIf { !it.isFolder } ?: return
        documents.delete(entry.uri)
        listings[fullPath.substringBeforeLast('/', "")]?.remove(entry.name)
    }

    private fun find(path: String): SafEntry? {
        val folderPath = path.substringBeforeLast('/', "")
        val folder = folderFor(folderPath, create = false) ?: return null
        return entriesOf(folderPath, folder)[path.substringAfterLast('/')]
    }

    private fun folderFor(folderPath: String, create: Boolean): Uri? {
        if (folderPath.isEmpty()) return root
        val name = folderPath.substringAfterLast('/')
        val parentPath = folderPath.substringBeforeLast('/', "")
        val parent = folderFor(parentPath, create) ?: return null
        val entries = entriesOf(parentPath, parent)
        val existing = entries[name]
        if (existing != null) {
            return if (existing.isFolder) existing.uri else throw IOException("\"$folderPath\" is not a folder")
        }
        if (!create) return null
        val created = documents.createFolder(parent, name)
        entries[name] = SafEntry(created, name, isFolder = true, size = 0, lastModified = 0)
        return created
    }

    private fun entriesOf(folderPath: String, folder: Uri): MutableMap<String, SafEntry> =
        listings.getOrPut(folderPath) {
            documents.children(folder).associateByTo(LinkedHashMap()) { it.name }
        }

    private fun join(folderPath: String, name: String) =
        if (folderPath.isEmpty()) name else "$folderPath/$name"
}
