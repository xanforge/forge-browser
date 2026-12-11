package com.xanforge.forgebrowser

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.xanforge.forgebrowser.core.FileKinds
import java.io.File
import java.io.FileNotFoundException

/**
 * Minimal file-sharing provider (FileProvider equivalent without
 * AndroidX): serves files from the Forge downloads folder via
 * content:// URIs with per-intent grants, so downloaded files can be
 * opened/shared without broad storage permissions.
 */
class FileShareProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    private fun fileFor(uri: Uri): File {
        val ctx = context ?: throw FileNotFoundException("No context")
        val name = uri.lastPathSegment ?: throw FileNotFoundException("No file")
        // Only bare filenames inside the downloads dir — no traversal.
        val safe = File(name).name
        val dir = DownloadEngine.downloadDirFor(ctx)
        val file = File(dir, safe)
        if (!file.exists()) throw FileNotFoundException(safe)
        return file
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = fileFor(uri)
        val m = if (mode.contains("w")) {
            ParcelFileDescriptor.MODE_READ_WRITE
        } else {
            ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, m)
    }

    override fun getType(uri: Uri): String =
        FileKinds.mimeFor(uri.lastPathSegment ?: "")

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val file = runCatching { fileFor(uri) }.getOrNull()
        val cursor = MatrixCursor(
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        )
        if (file != null) cursor.addRow(arrayOf(file.name, file.length()))
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val AUTHORITY = "com.xanforge.forgebrowser.files"

        fun uriFor(fileName: String): Uri =
            Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(File(fileName).name)
                .build()

        /** Intent to open a downloaded file in an external app. */
        fun openIntent(context: Context, fileName: String): android.content.Intent {
            val uri = uriFor(fileName)
            return android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, FileKinds.mimeFor(fileName))
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        fun shareIntent(fileName: String): android.content.Intent {
            val uri = uriFor(fileName)
            return android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = FileKinds.mimeFor(fileName)
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
