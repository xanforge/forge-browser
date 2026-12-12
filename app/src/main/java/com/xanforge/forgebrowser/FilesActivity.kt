package com.xanforge.forgebrowser

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.xanforge.forgebrowser.core.FileCategories
import com.xanforge.forgebrowser.core.FileCategory
import com.xanforge.forgebrowser.core.FileEntry
import com.xanforge.forgebrowser.core.FileKind
import com.xanforge.forgebrowser.core.FileKinds
import com.xanforge.forgebrowser.core.FileSort
import com.xanforge.forgebrowser.core.FileSorting
import com.xanforge.forgebrowser.core.JunkClean
import com.xanforge.forgebrowser.core.JunkKind
import com.xanforge.forgebrowser.core.ScannedFile
import com.xanforge.forgebrowser.core.UiDesign
import com.xanforge.forgebrowser.core.formatBytes
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Phone file manager (v0.3.6): asks for media access, scans the phone
 * via MediaStore (photos/videos/music/documents/downloads/apps/zips/
 * WhatsApp/Instagram with counts + sizes), junk-clean picker
 * (cache/large/old/duplicates/tiny — tick, confirm, delete), plus the
 * original Forge downloads + SAF picked folder list.
 * Nothing is deleted without ticking it and confirming.
 */
class FilesActivity : Activity() {

    private data class Row(val entry: FileEntry, val localFile: File?, val docUri: Uri?)
    private data class PhoneFile(val scanned: ScannedFile, val uri: Uri)

    private var rows: List<Row> = emptyList()
    private var phoneFiles: List<PhoneFile> = emptyList()
    private var sort: FileSort = FileSort.NEWEST
    private var scanning = false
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
        val headerScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.15f,
            )
            addView(headerBox)
        }
        root.addView(headerScroll)
        listView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
            setBackgroundColor(Ui.bg(settings.theme))
            divider = null
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            rows.getOrNull(position)?.let { showActions(it) }
        }
        root.addView(listView)
        setContentView(root)
        render()
        if (hasMediaPermission()) scanPhone()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    // ---------- Permissions ----------

    private fun neededPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun hasMediaPermission(): Boolean =
        neededPermissions().any {
            checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestMediaAccess() {
        requestPermissions(neededPermissions(), REQUEST_MEDIA)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_MEDIA) return
        if (hasMediaPermission()) {
            Toast.makeText(this, "Access granted — scanning your phone…",
                Toast.LENGTH_SHORT).show()
            scanPhone()
        } else {
            Toast.makeText(
                this,
                "No access yet. Tap Allow access and choose Allow to scan photos, videos and music.",
                Toast.LENGTH_LONG,
            ).show()
            render()
        }
    }

    // ---------- Phone scan (MediaStore) ----------

    private fun scanPhone() {
        if (scanning) return
        scanning = true
        render()
        Thread {
            val found = mutableListOf<PhoneFile>()
            val collections = mutableListOf<Uri>()
            if (Build.VERSION.SDK_INT >= 29) {
                collections += MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                collections += MediaStore.Files.getContentUri("external")
            }
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.DATA,
            )
            for (collection in collections) {
                try {
                    contentResolver.query(
                        collection, projection, null, null,
                        MediaStore.Files.FileColumns.DATE_MODIFIED + " DESC",
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(projection[0])
                        val nameCol = cursor.getColumnIndexOrThrow(projection[1])
                        val sizeCol = cursor.getColumnIndexOrThrow(projection[2])
                        val modCol = cursor.getColumnIndexOrThrow(projection[3])
                        val mimeCol = cursor.getColumnIndex(projection[4])
                        val dataCol = cursor.getColumnIndex(projection[5])
                        var count = 0
                        while (cursor.moveToNext() && count < 20000) {
                            val name = cursor.getString(nameCol) ?: continue
                            val size = if (cursor.isNull(sizeCol)) 0L
                                else cursor.getLong(sizeCol)
                            if (size <= 0L) continue
                            val path = if (dataCol >= 0) {
                                cursor.getString(dataCol) ?: name
                            } else name
                            found += PhoneFile(
                                ScannedFile(
                                    name = name,
                                    path = path,
                                    sizeBytes = size,
                                    modifiedMs = cursor.getLong(modCol) * 1000L,
                                    mimeType = if (mimeCol >= 0) {
                                        cursor.getString(mimeCol)
                                    } else null,
                                ),
                                ContentUris.withAppendedId(
                                    collection, cursor.getLong(idCol),
                                ),
                            )
                            count++
                        }
                    }
                } catch (t: Throwable) {
                    // One collection failing must not kill the scan.
                }
            }
            // Forge downloads + common folders not always in MediaStore.
            val extraDirs = listOfNotNull(
                DownloadEngine.downloadDirFor(this),
                Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS,
                ),
            )
            for (dir in extraDirs) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && found.none { it.scanned.path == file.absolutePath }) {
                        found += PhoneFile(
                            ScannedFile(file.name, file.absolutePath,
                                file.length(), file.lastModified()),
                            Uri.fromFile(file),
                        )
                    }
                }
            }
            runOnUiThread {
                phoneFiles = found
                scanning = false
                render()
            }
        }.start()
    }

    private fun cacheBytes(): Long =
        runCatching {
            cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)

    // ---------- UI ----------

    private fun render() {
        val settings = Prefs.settings(this)
        val theme = settings.theme
        headerBox.removeAllViews()
        headerBox.setPadding(Ui.dp(this, 16), Ui.dp(this, 10),
            Ui.dp(this, 16), Ui.dp(this, 6))
        headerBox.addView(TextView(this).apply {
            text = "📁 File manager"
            textSize = 24f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Ui.text(theme))
        })

        if (!hasMediaPermission()) {
            headerBox.addView(Ui.emptyState(this, "files", theme,
                cta = "Allow file & media access") { requestMediaAccess() })
            headerBox.addView(Ui.smallLabel(
                this,
                "Forge asks Android for photos, videos and music access so it " +
                    "can count and clean your files. Nothing is deleted without " +
                    "you ticking it and confirming.",
                theme,
            ))
        } else {
            val total = phoneFiles.sumOf { it.scanned.sizeBytes }
            headerBox.addView(Ui.smallLabel(
                this,
                if (scanning) "Scanning your phone…"
                else "${phoneFiles.size} files · ${formatBytes(total)} scanned",
                theme,
            ))
            headerBox.addView(Ui.button(this, "↻ Rescan phone", theme) { scanPhone() })

            // Category grid with counts + sizes.
            headerBox.addView(Ui.sectionHeader(this, "Categories", theme))
            val stats = FileCategories.stats(phoneFiles.map { it.scanned })
            val grid = GridLayout(this).apply { columnCount = 3 }
            for (stat in stats) {
                grid.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = Ui.pressable(this@FilesActivity, theme,
                        UiDesign.RADIUS_TILE)
                    setPadding(6, Ui.dp(this@FilesActivity, 14), 6,
                        Ui.dp(this@FilesActivity, 10))
                    layoutParams = GridLayout.LayoutParams().apply {
                        width = 0
                        columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                        setMargins(Ui.dp(this@FilesActivity, 4),
                            Ui.dp(this@FilesActivity, 4),
                            Ui.dp(this@FilesActivity, 4),
                            Ui.dp(this@FilesActivity, 4))
                    }
                    addView(TextView(this@FilesActivity).apply {
                        text = stat.category.icon; textSize = 24f
                        gravity = Gravity.CENTER
                    })
                    addView(TextView(this@FilesActivity).apply {
                        text = stat.category.label; textSize = 12.5f
                        gravity = Gravity.CENTER; maxLines = 1
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(Ui.text(theme))
                        setPadding(0, Ui.dp(this@FilesActivity, 5), 0, 0)
                    })
                    addView(TextView(this@FilesActivity).apply {
                        text = "${stat.count} · ${formatBytes(stat.totalBytes)}"
                        textSize = 11f; gravity = Gravity.CENTER
                        setTextColor(Ui.muted(theme))
                    })
                    Ui.addPressScale(this)
                    setOnClickListener { showCategory(stat.category) }
                })
            }
            headerBox.addView(grid)

            // Junk clean list.
            headerBox.addView(Ui.sectionHeader(this, "🧹 Clean junk", theme))
            val scanned = phoneFiles.map { it.scanned }
            val now = System.currentTimeMillis()
            val junkRows = JunkKind.entries.map { kind ->
                val size = if (kind == JunkKind.CACHE) cacheBytes()
                    else JunkClean.totalBytes(
                        JunkClean.candidates(scanned, kind, now),
                    )
                val count = if (kind == JunkKind.CACHE) -1
                    else JunkClean.candidates(scanned, kind, now).size
                Triple(kind, count, size)
            }
            val junkCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Ui.card(this@FilesActivity, theme, UiDesign.RADIUS_CARD)
                setPadding(Ui.dp(this@FilesActivity, 6), Ui.dp(this@FilesActivity, 6),
                    Ui.dp(this@FilesActivity, 6), Ui.dp(this@FilesActivity, 6))
            }
            junkRows.forEachIndexed { i, (kind, count, size) ->
                if (i > 0) junkCard.addView(Ui.divider(this, theme))
                junkCard.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(Ui.dp(this@FilesActivity, 10),
                        Ui.dp(this@FilesActivity, 12),
                        Ui.dp(this@FilesActivity, 10),
                        Ui.dp(this@FilesActivity, 12))
                    addView(TextView(this@FilesActivity).apply {
                        text = kind.icon; textSize = 19f; gravity = Gravity.CENTER
                        background = Ui.rounded(this@FilesActivity,
                            Ui.emberSoft(theme), UiDesign.RADIUS_CHIP)
                        layoutParams = LinearLayout.LayoutParams(
                            Ui.dp(this@FilesActivity, 40),
                            Ui.dp(this@FilesActivity, 40),
                        ).apply { rightMargin = Ui.dp(this@FilesActivity, 12) }
                    })
                    addView(TextView(this@FilesActivity).apply {
                        text = kind.label; textSize = 15f
                        setTextColor(Ui.text(theme))
                        layoutParams = LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
                        )
                    })
                    addView(TextView(this@FilesActivity).apply {
                        text = if (count >= 0) {
                            "$count · ${formatBytes(size)}"
                        } else formatBytes(size)
                        textSize = 12.5f; setTextColor(Ui.muted(theme))
                    })
                    addView(TextView(this@FilesActivity).apply {
                        text = " ›"; textSize = 20f; setTextColor(Ui.muted(theme))
                    })
                    Ui.addPressScale(this)
                    setOnClickListener { showJunkPicker(kind) }
                })
            }
            headerBox.addView(junkCard)
        }

        // Original Forge downloads + picked folder.
        headerBox.addView(Ui.sectionHeader(this, "Forge downloads & picked folder", theme))
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(Ui.button(this, "↕ Sort: ${sort.name.lowercase()}", theme) {
            val options = arrayOf("Newest", "Oldest", "Name", "Size")
            AlertDialog.Builder(this)
                .setTitle("Sort by")
                .setItems(options) { _, which ->
                    sort = FileSort.entries[which]; render()
                }.show()
        })
        btnRow.addView(Ui.button(this, "📂 Pick folder", theme) { pickFolder() })
        btnRow.addView(Ui.button(this, "↻ Refresh", theme) { render() })
        headerBox.addView(btnRow)

        val found = mutableListOf<Row>()
        DownloadEngine.downloadDirFor(this).listFiles()?.forEach { file ->
            if (file.isFile) {
                found += Row(
                    FileEntry(file.name, file.length(), file.lastModified()),
                    file, null,
                )
            }
        }
        Prefs.filesTreeUri(this)?.let { found += readTree(Uri.parse(it)) }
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
                UiDesign.emptyState("files")
                    .let { listOf("${it.icon}  ${it.title}\n\n${it.body}") }
            } else {
                rows.map {
                    "${FileKinds.iconFor(it.entry.kind)} ${it.entry.name}\n" +
                        "${formatBytes(it.entry.sizeBytes)} · " +
                        fmt.format(Date(it.entry.modifiedMs)) +
                        if (it.docUri != null) " · picked folder" else ""
                }
            },
        )
        adapter.notifyDataSetChanged()
    }

    private fun showCategory(category: FileCategory) {
        val inCat = FileCategories.inCategory(
            phoneFiles.map { it.scanned }, category,
        )
        val byPath = phoneFiles.associateBy { it.scanned.path }
        showFilePicker(
            title = "${category.icon} ${category.label}",
            subtitle = "${inCat.size} files · " +
                formatBytes(inCat.sumOf { it.sizeBytes }),
            files = inCat.mapNotNull { byPath[it.path] },
            deleteLabel = "Delete ticked",
        )
    }

    private fun showJunkPicker(kind: JunkKind) {
        if (kind == JunkKind.CACHE) {
            AlertDialog.Builder(this)
                .setTitle("🗂 Clear Forge cache?")
                .setMessage(
                    "Frees ${formatBytes(cacheBytes())}. Pages and thumbnails " +
                        "reload slower once. Downloads and history are kept.",
                )
                .setPositiveButton("Clear cache") { _, _ ->
                    runCatching { cacheDir.deleteRecursively() }
                    Toast.makeText(this, "Cache cleared", Toast.LENGTH_SHORT).show()
                    render()
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        val candidates = JunkClean.candidates(
            phoneFiles.map { it.scanned }, kind, System.currentTimeMillis(),
        )
        val byPath = phoneFiles.associateBy { it.scanned.path }
        showFilePicker(
            title = "${kind.icon} ${kind.label}",
            subtitle = "${candidates.size} files · " +
                formatBytes(JunkClean.totalBytes(candidates)) +
                " — tick what to delete",
            files = candidates.mapNotNull { byPath[it.path] },
            deleteLabel = "Delete ticked",
            preTickAll = true,
        )
    }

    /** Checkbox picker: tick files, see total, confirm before deleting. */
    private fun showFilePicker(
        title: String,
        subtitle: String,
        files: List<PhoneFile>,
        deleteLabel: String,
        preTickAll: Boolean = false,
    ) {
        val theme = Prefs.settings(this).theme
        if (files.isEmpty()) {
            Toast.makeText(this, "Nothing here — all clean 🎉",
                Toast.LENGTH_SHORT).show()
            return
        }
        val ticked = if (preTickAll) files.toMutableSet() else mutableSetOf()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@FilesActivity, 16), Ui.dp(this@FilesActivity, 8),
                Ui.dp(this@FilesActivity, 16), Ui.dp(this@FilesActivity, 4))
        }
        column.addView(Ui.smallLabel(this, subtitle, theme))
        val summary = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Ui.ORANGE)
            background = Ui.rounded(this@FilesActivity, Ui.emberSoft(theme),
                UiDesign.RADIUS_CHIP)
            setPadding(Ui.dp(this@FilesActivity, 12), Ui.dp(this@FilesActivity, 9),
                Ui.dp(this@FilesActivity, 12), Ui.dp(this@FilesActivity, 9))
        }
        fun refresh() {
            summary.text = "${ticked.size} ticked · " +
                formatBytes(ticked.sumOf { it.scanned.sizeBytes }) + " to free"
        }
        var renderPickerRows: () -> Unit = {}
        val selectRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        selectRow.addView(Ui.button(this, "Tick all", theme) {
            ticked.clear(); ticked += files; refresh(); renderPickerRows()
        })
        selectRow.addView(Ui.button(this, "Untick all", theme) {
            ticked.clear(); refresh(); renderPickerRows()
        })
        column.addView(selectRow)
        val rowsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(rowsBox)
        column.addView(summary)

        renderPickerRows = {
            rowsBox.removeAllViews()
            for (file in files.take(300)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = Ui.card(this@FilesActivity, theme,
                        UiDesign.RADIUS_CHIP)
                    setPadding(Ui.dp(this@FilesActivity, 8),
                        Ui.dp(this@FilesActivity, 8),
                        Ui.dp(this@FilesActivity, 12),
                        Ui.dp(this@FilesActivity, 8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { bottomMargin = Ui.dp(this@FilesActivity, 6) }
                }
                val check = CheckBox(this).apply {
                    isChecked = file in ticked
                    buttonTintList =
                        android.content.res.ColorStateList.valueOf(Ui.ORANGE)
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) ticked += file else ticked -= file
                        refresh()
                    }
                }
                row.addView(check)
                row.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
                    )
                    addView(TextView(this@FilesActivity).apply {
                        text = "${FileKinds.iconFor(
                            FileKinds.kindOf(file.scanned.name, file.scanned.mimeType),
                        )} ${file.scanned.name}"
                        textSize = 14f; maxLines = 2
                        setTextColor(Ui.text(theme))
                    })
                    addView(TextView(this@FilesActivity).apply {
                        text = "${formatBytes(file.scanned.sizeBytes)} · " +
                            file.scanned.path
                        textSize = 11f; maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                        setTextColor(Ui.muted(theme))
                    })
                })
                row.setOnClickListener { check.isChecked = !check.isChecked }
                rowsBox.addView(row)
            }
            if (files.size > 300) {
                rowsBox.addView(Ui.smallLabel(
                    this, "Showing first 300 of ${files.size} (largest first).", theme,
                ))
            }
        }
        renderPickerRows()
        refresh()

        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(ScrollView(this).apply { addView(column) })
            .setPositiveButton(deleteLabel, null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (ticked.isEmpty()) {
                    Toast.makeText(this, "Tick at least one file first",
                        Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val bytes = ticked.sumOf { it.scanned.sizeBytes }
                AlertDialog.Builder(this)
                    .setTitle("Delete ${ticked.size} files?")
                    .setMessage(
                        "Frees ${formatBytes(bytes)}. This permanently deletes " +
                            "the ticked files from your phone.",
                    )
                    .setPositiveButton("Delete") { _, _ ->
                        deletePhoneFiles(ticked.toList())
                        dialog.dismiss()
                    }
                    .setNegativeButton("Keep files", null)
                    .show()
            }
        }
        dialog.show()
    }

    private fun deletePhoneFiles(files: List<PhoneFile>) {
        // Android 11+: system delete confirmation for other apps' media.
        if (Build.VERSION.SDK_INT >= 30) {
            val uris = files.map { it.uri }.filter {
                it.scheme == "content"
            }
            if (uris.isNotEmpty()) {
                try {
                    val pending = MediaStore.createDeleteRequest(
                        contentResolver, uris,
                    )
                    startIntentSenderForResult(
                        pending.intentSender, REQUEST_DELETE, null, 0, 0, 0,
                    )
                    // Direct files below still handled after system prompt.
                } catch (t: Throwable) {
                    // Fall through to direct delete attempt.
                }
            }
        }
        var deleted = 0
        var freed = 0L
        for (file in files) {
            val ok = try {
                when {
                    file.uri.scheme == "file" ->
                        File(file.scanned.path).delete()
                    Build.VERSION.SDK_INT < 30 ->
                        contentResolver.delete(file.uri, null, null) > 0
                    else -> false // handled by system request above
                }
            } catch (t: Throwable) {
                false
            }
            if (ok) { deleted++; freed += file.scanned.sizeBytes }
        }
        if (deleted > 0) {
            Toast.makeText(
                this, "Deleted $deleted files · freed ${formatBytes(freed)}",
                Toast.LENGTH_LONG,
            ).show()
        }
        scanPhone()
    }

    // ---------- SAF picked folder (original) ----------

    private fun readTree(treeUri: Uri): List<Row> {
        val out = mutableListOf<Row>()
        try {
            val treeDocId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri =
                android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri, treeDocId,
                )
            val projection = arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_SIZE,
                android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (c.getString(4) ==
                        android.provider.DocumentsContract.Document.MIME_TYPE_DIR
                    ) continue
                    out += Row(
                        FileEntry(
                            name,
                            if (!c.isNull(2)) c.getLong(2) else 0L,
                            if (!c.isNull(3)) c.getLong(3) else 0L,
                        ),
                        null,
                        android.provider.DocumentsContract
                            .buildDocumentUriUsingTree(treeUri, c.getString(0)),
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
        if (requestCode == REQUEST_DELETE) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "Deleted ✓ Rescanning…", Toast.LENGTH_SHORT).show()
            }
            scanPhone()
            return
        }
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
        val isMedia = row.entry.kind == FileKind.VIDEO ||
            row.entry.kind == FileKind.AUDIO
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
                    Toast.makeText(
                        this,
                        if (file.renameTo(dest)) "Renamed to $newName"
                        else "Rename failed",
                        Toast.LENGTH_SHORT,
                    ).show()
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
        private const val REQUEST_MEDIA = 43
        private const val REQUEST_DELETE = 44
    }
}
