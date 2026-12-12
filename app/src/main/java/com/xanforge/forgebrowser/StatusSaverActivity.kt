package com.xanforge.forgebrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import com.xanforge.forgebrowser.core.FileKind
import com.xanforge.forgebrowser.core.FileKinds
import com.xanforge.forgebrowser.core.FileNames
import com.xanforge.forgebrowser.core.StatusFiles
import com.xanforge.forgebrowser.core.StatusItem
import com.xanforge.forgebrowser.core.formatBytes
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * WhatsApp Status Saver (Phoenix-style) via Storage Access Framework:
 * the user picks the .Statuses folder once, Forge persists read access
 * to that folder only. No broad storage permission.
 */
class StatusSaverActivity : Activity() {

    private data class Row(val item: StatusItem, val docUri: Uri)

    private var rows: List<Row> = emptyList()
    private lateinit var listView: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var headerBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        title = "WhatsApp Status Saver"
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

    private fun render() {
        val settings = Prefs.settings(this)
        headerBox.removeAllViews()
        headerBox.addView(Ui.label(this, "💬 WhatsApp Status Saver", settings.theme, 20f))
        val tree = Prefs.statusTreeUri(this)
        if (tree == null) {
            headerBox.addView(Ui.smallLabel(this, StatusFiles.PICKER_GUIDANCE, settings.theme))
            headerBox.addView(Ui.button(this, "📂 Pick .Statuses folder", settings.theme) { pickFolder() })
            adapter.clear()
            adapter.addAll(listOf("💬  Pick your .Statuses folder\n\nForge only reads the folder you choose — no broad storage permission."))
            adapter.notifyDataSetChanged()
            return
        }
        headerBox.addView(Ui.smallLabel(
            this,
            "Statuses you've viewed, newest first. Tap to preview/save. " +
                "Saved copies go to Downloads/ForgeBrowser and survive status expiry.",
            settings.theme,
        ))
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(Ui.button(this, "↻ Refresh", settings.theme) { render() })
        btnRow.addView(Ui.button(this, "📂 Change folder", settings.theme) { pickFolder() })
        headerBox.addView(btnRow)
        loadStatuses(Uri.parse(tree))
    }

    private fun pickFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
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
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        Prefs.saveStatusTreeUri(this, uri.toString())
        render()
    }

    private fun loadStatuses(treeUri: Uri) {
        Thread {
            val found = mutableListOf<Row>()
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
                    val idIdx = cursor.getColumnIndexOrThrow(projection[0])
                    val nameIdx = cursor.getColumnIndexOrThrow(projection[1])
                    val sizeIdx = cursor.getColumnIndex(projection[2])
                    val modIdx = cursor.getColumnIndex(projection[3])
                    val mimeIdx = cursor.getColumnIndex(projection[4])
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameIdx) ?: continue
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            cursor.getLong(sizeIdx)
                        } else 0L
                        val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            cursor.getLong(modIdx)
                        } else 0L
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                        if (!StatusFiles.isStatusMedia(name, maxOf(size, 1L))) continue
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(
                            treeUri, cursor.getString(idIdx),
                        )
                        found += Row(
                            StatusItem(name, size, modified, FileKinds.kindOf(name, mime)),
                            docUri,
                        )
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this,
                        "Couldn't read that folder (${e.message}). Pick the .Statuses folder again.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            val sortedNames = StatusFiles.filterAndSort(found.map { it.item })
                .map { it.name }
            val sorted = found.sortedBy { sortedNames.indexOf(it.item.name) }
            runOnUiThread {
                rows = sorted
                val fmt = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
                adapter.clear()
                adapter.addAll(
                    if (sorted.isEmpty()) {
                        com.xanforge.forgebrowser.core.UiDesign.emptyState("status")
                        .let { listOf("${it.icon}  ${it.title}\n\n${it.body}") }
                    } else {
                        sorted.map {
                            "${FileKinds.iconFor(it.item.kind)} ${it.item.name}\n" +
                                "${formatBytes(it.item.sizeBytes)} · ${fmt.format(Date(it.item.modifiedMs))}"
                        }
                    },
                )
                adapter.notifyDataSetChanged()
            }
        }.start()
    }

    private fun showActions(row: Row) {
        val actions = arrayOf("👁 Preview", "⬇ Save to Downloads/ForgeBrowser", "↗ Share")
        AlertDialog.Builder(this)
            .setTitle(row.item.name)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> preview(row)
                    1 -> saveCopy(row)
                    2 -> share(row)
                }
            }
            .show()
    }

    private fun preview(row: Row) {
        if (row.item.kind == FileKind.VIDEO) {
            startActivity(
                Intent(this, PlayerActivity::class.java)
                    .putExtra(PlayerActivity.EXTRA_URI, row.docUri.toString())
                    .putExtra(PlayerActivity.EXTRA_FILE, row.item.name)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
            return
        }
        val image = ImageView(this).apply {
            adjustViewBounds = true
            setImageURI(row.docUri)
        }
        AlertDialog.Builder(this)
            .setTitle(row.item.name)
            .setView(image)
            .setPositiveButton("⬇ Save") { _, _ -> saveCopy(row) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun saveCopy(row: Row) {
        Thread {
            try {
                val dir = DownloadEngine.downloadDirFor(this)
                val name = FileNames.unique(
                    "status-" + row.item.name,
                    dir.list()?.toList().orEmpty(),
                )
                val outFile = File(dir, name)
                val input = contentResolver.openInputStream(row.docUri)
                    ?: throw IllegalStateException("Could not open status file")
                input.use { ins ->
                    FileOutputStream(outFile).use { out -> ins.copyTo(out) }
                }
                runOnUiThread {
                    Toast.makeText(this, "Saved $name", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun share(row: Row) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = FileKinds.mimeFor(row.item.name)
            putExtra(Intent.EXTRA_STREAM, row.docUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share status"))
    }

    companion object {
        private const val REQUEST_TREE = 41
    }
}
