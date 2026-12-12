package com.xanforge.forgebrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import com.xanforge.forgebrowser.core.FileEntry
import com.xanforge.forgebrowser.core.FileKind
import com.xanforge.forgebrowser.core.FileKinds
import com.xanforge.forgebrowser.core.FileSort
import com.xanforge.forgebrowser.core.FileSorting
import com.xanforge.forgebrowser.core.formatBytes
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Scoped file manager (Phoenix-style): Forge downloads folder plus a
 * user-picked folder via SAF. Open/share/delete/rename/sort — no broad
 * storage permission.
 */
class FilesActivity : Activity() {

    private data class Row(
        val entry: FileEntry,
        val localFile: File?,
        val docUri: Uri?,
    )

    private var rows: List<Row> = emptyList()
    private var sort: FileSort = FileSort.NEWEST
    private lateinit var listView: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var headerBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DownloadEngine.init(this)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        title = "Files"
        val root = Ui.column(this, settings.theme)
        headerBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(headerBox)
        listView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Ui.bg(settings.theme))
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            rows.getOrNull(position)?.let { showActions(it) }
        }
        root.addView(listView)
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val settings = Prefs.settings(this)
        headerBox.removeAllViews()
        headerBox.addView(Ui.label(this, "📁 Files", settings.theme, 20f))
        headerBox.addView(Ui.smallLabel(
            this,
            "Forge downloads + a folder you pick. Sort: ${sort.name.lowercase()}",
            settings.theme,
        ))
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(Ui.button(this, "↕ Sort", settings.theme) {
            val options = arrayOf("Newest", "Oldest", "Name", "Size")
            AlertDialog.Builder(this)
                .setTitle("Sort by")
                .setItems(options) { _, which ->
                    sort = FileSort.entries[which]
                    render()
                }
                .show()
        })
        btnRow.addView(Ui.button(this, "📂 Pick folder", settings.theme) { pickFolder() })
        btnRow.addView(Ui.button(this, "↻ Refresh", settings.theme) { render() })
        headerBox.addView(btnRow)

        val found = mutableListOf<Row>()
        val dir = DownloadEngine.downloadDirFor(this)
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                found += Row(
                    FileEntry(file.name, file.length(), file.lastModified()),
                    file, null,
                )
            }
        }
        Prefs.filesTreeUri(this)?.let { tree ->
            found += readTree(Uri.parse(tree))
        }
        val sortedEntries = FileSorting.sort(found.map { it.entry }, sort)
        rows = found.sortedBy { row ->
            sortedEntries.indexOfFirst {
                it.name == row.entry.name && it.modifiedMs == row.entry.modifiedMs
            }
        }
        val fmt = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
        adapter.clear()
        adapter.addAll(
            if (rows.isEmpty()) {
                com.xanforge.forgebrowser.core.UiDesign.emptyState("files")
                .let { listOf("${it.icon}  ${it.title}\n\n${it.body}") }
            } else {
                rows.map {
                    "${FileKinds.iconFor(it.entry.kind)} ${it.entry.name}\n" +
                        "${formatBytes(it.entry.sizeBytes)} · ${fmt.format(Date(it.entry.modifiedMs))}" +
                        if (it.docUri != null) " · picked folder" else ""
                }
            },
        )
        adapter.notifyDataSetChanged()
    }

    private fun readTree(treeUri: Uri): List<Row> {
        val out = mutableListOf<Row>()
        try {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri, treeDocId,
            )
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(4)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val size = if (!cursor.isNull(2)) cursor.getLong(2) else 0L
                    val modified = if (!cursor.isNull(3)) cursor.getLong(3) else 0L
                    out += Row(
                        FileEntry(name, size, modified),
                        null,
                        DocumentsContract.buildDocumentUriUsingTree(
                            treeUri, cursor.getString(0),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            // Picked folder gone/revoked: downloads still show.
        }
        return out
    }

    private fun pickFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_TREE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_TREE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        Prefs.saveFilesTreeUri(this, uri.toString())
        render()
    }

    private fun showActions(row: Row) {
        val isMedia = row.entry.kind == FileKind.VIDEO || row.entry.kind == FileKind.AUDIO
        val actions = mutableListOf<String>()
        if (isMedia) actions += "▶ Play in Forge"
        actions += "↗ Open with…"
        actions += "↗ Share"
        if (row.localFile != null) {
            actions += "✏ Rename"
            actions += "🗑 Delete"
        }
        AlertDialog.Builder(this)
            .setTitle(row.entry.name)
            .setItems(actions.toTypedArray()) { _, which ->
                when (actions[which]) {
                    "▶ Play in Forge" -> play(row)
                    "↗ Open with…" -> openExternal(row)
                    "↗ Share" -> share(row)
                    "✏ Rename" -> rename(row)
                    "🗑 Delete" -> delete(row)
                }
            }
            .show()
    }

    private fun play(row: Row) {
        val intent = Intent(this, PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_FILE, row.entry.name)
        if (row.docUri != null) {
            intent.putExtra(PlayerActivity.EXTRA_URI, row.docUri.toString())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(intent)
    }

    private fun uriFor(row: Row): Uri =
        row.docUri ?: FileShareProvider.uriFor(row.entry.name)

    private fun openExternal(row: Row) {
        try {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uriFor(row), FileKinds.mimeFor(row.entry.name))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    "Open with",
                ),
            )
        } catch (e: Exception) {
            Toast.makeText(this, "No app can open this file", Toast.LENGTH_LONG).show()
        }
    }

    private fun share(row: Row) {
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = FileKinds.mimeFor(row.entry.name)
                    putExtra(Intent.EXTRA_STREAM, uriFor(row))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share file",
            ),
        )
    }

    private fun rename(row: Row) {
        val file = row.localFile ?: return
        val input = EditText(this).apply { setText(file.name) }
        AlertDialog.Builder(this)
            .setTitle("Rename")
            .setView(input)
            .setPositiveButton("Rename") { _, _ ->
                val newName = File(input.text.toString()).name
                if (newName.isNotBlank()) {
                    val dest = File(file.parentFile, newName)
                    if (file.renameTo(dest)) {
                        Toast.makeText(this, "Renamed to $newName", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Rename failed", Toast.LENGTH_SHORT).show()
                    }
                    render()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun delete(row: Row) {
        val file = row.localFile ?: return
        AlertDialog.Builder(this)
            .setTitle("Delete ${row.entry.name}?")
            .setMessage("This permanently deletes the file.")
            .setPositiveButton("Delete") { _, _ ->
                if (file.delete()) {
                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                }
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    companion object {
        private const val REQUEST_TREE = 42
    }
}
