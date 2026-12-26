package com.savestate.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileOutputStream
import java.io.IOException
import java.io.SyncFailedException

/** The backup folder chosen by the user. Two objects with the same address are equal. */
data class SafDataFolder(private val resolver: ContentResolver, private val tree: Uri) : DataFolder {

    private val documents = SafDocuments(resolver)
    private val root =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    override fun read(name: String): ByteArray? {
        val file = find(name) ?: return null
        return documents.read(file).use { it.readBytes() }
    }

    override fun write(name: String, content: ByteArray) {
        val file = find(name) ?: documents.createFile(root, name)
        val descriptor = resolver.openFileDescriptor(file, "wt")
            ?: throw IOException("\"$name\" cannot be written")
        descriptor.use {
            FileOutputStream(it.fileDescriptor).write(content)
            // The battery can run out at any moment: do not leave the content in the cache of the system.
            try {
                it.fileDescriptor.sync()
            } catch (e: SyncFailedException) {
                // Not all the storage apps can do it. The content is read back anyway.
            }
        }
    }

    private fun find(name: String): Uri? {
        val entries = try {
            if (!exists()) throw FolderUnreachable()
            documents.children(root)
        } catch (e: FolderUnreachable) {
            throw e
        } catch (e: Exception) {
            throw FolderUnreachable(e)
        }
        return entries.find { it.name == name && !it.isFolder }?.uri
    }

    /** Asked before listing: some Android versions show a folder that is not there as empty. */
    private fun exists(): Boolean {
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        return resolver.query(root, columns, null, null, null)?.use { it.moveToFirst() } ?: false
    }
}
