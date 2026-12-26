package com.savestate.app.data

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract

/** What to show to the user for a picked folder: its path, when it is in the shared storage. */
fun displayPathOf(folder: Uri): String {
    val documentId = runCatching { DocumentsContract.getTreeDocumentId(folder) }.getOrNull().orEmpty()
    return if (documentId.startsWith("primary:")) {
        "${Environment.getExternalStorageDirectory().absolutePath}/${documentId.removePrefix("primary:")}"
    } else {
        folder.lastPathSegment ?: "Selected Folder"
    }
}
