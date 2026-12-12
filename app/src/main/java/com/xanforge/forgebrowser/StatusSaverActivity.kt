package com.xanforge.forgebrowser

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.xanforge.forgebrowser.core.AppTheme
import com.xanforge.forgebrowser.core.FileKind
import com.xanforge.forgebrowser.core.FileKinds
import com.xanforge.forgebrowser.core.FileNames
import com.xanforge.forgebrowser.core.StatusFiles
import com.xanforge.forgebrowser.core.StatusItem
import com.xanforge.forgebrowser.core.StatusPaths
import com.xanforge.forgebrowser.core.UiDesign
import com.xanforge.forgebrowser.core.formatBytes
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * WhatsApp Status Saver — premium grid + auto-locate.
 *
 * Auto-locate flow (no hunting through folders):
 *  1. Direct scan of the known .Statuses paths (works when storage
 *     access allows it — older phones / granted permission).
 *  2. Otherwise the system folder picker opens PRE-OPENED at the
 *     most likely .Statuses folder; the user just taps
 *     "Use this folder" → Allow. Candidates cycle if cancelled.
 *  3. If the user picks a parent folder (WhatsApp / Media …) Forge
 *     descends into it and finds .Statuses by itself.
 * Access is persisted per folder; WhatsApp + Business can both be
 * remembered and their statuses merge into one grid.
 */
class StatusSaverActivity : Activity() {

    private data class Row(val item: StatusItem, val uri: Uri, val source: String)

    private var rows: List<Row> = emptyList()
    private var filter: FileKind? = null // null = all
    private var candidateAttempt = 0
    private var loading = false
    private var firstLoadDone = false

    private lateinit var headerBox: LinearLayout
    private lateinit var grid: GridView
    private lateinit var adapter: GridAdapter
    private val thumbCache = mutableMapOf<String, Bitmap>()
    private val thumbPool = Executors.newFixedThreadPool(3)

    private val theme: AppTheme get() = Prefs.settings(this).theme

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.styleList(this, theme)
        title = "WhatsApp Status Saver"
        val root = Ui.column(this, theme)
        headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@StatusSaverActivity, 16),
                Ui.dp(this@StatusSaverActivity, 14),
                Ui.dp(this@StatusSaverActivity, 16), 0)
        }
        root.addView(headerBox)
        adapter = GridAdapter()
        grid = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = Ui.dp(this@StatusSaverActivity, 8)
            verticalSpacing = Ui.dp(this@StatusSaverActivity, 8)
            setPadding(Ui.dp(this@StatusSaverActivity, 16),
                Ui.dp(this@StatusSaverActivity, 12),
                Ui.dp(this@StatusSaverActivity, 16),
                Ui.dp(this@StatusSaverActivity, 20))
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
            adapter = this@StatusSaverActivity.adapter
            setOnItemClickListener { _, _, pos, _ ->
                visibleRows().getOrNull(pos)?.let { preview(it) }
            }
            setOnItemLongClickListener { _, _, pos, _ ->
                visibleRows().getOrNull(pos)?.let { saveCopy(it) }
                true
            }
        }
        root.addView(grid)
        setContentView(root)
        renderHeader()
        loadAll()
    }

    override fun onResume() {
        super.onResume()
        // New statuses may have been viewed since last open.
        if (firstLoadDone && rows.isNotEmpty()) loadAll()
    }

    override fun onDestroy() {
        thumbPool.shutdownNow()
        super.onDestroy()
    }

    private fun visibleRows(): List<Row> =
        if (filter == null) rows else rows.filter { it.item.kind == filter }

    // ---------- Header / onboarding ----------

    private fun renderHeader() {
        headerBox.removeAllViews()
        // Hero card.
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.emberGradient(this@StatusSaverActivity, 24)
            elevation = Ui.dp(this@StatusSaverActivity, UiDesign.ELEV_RAISED).toFloat()
            setPadding(Ui.dp(this@StatusSaverActivity, 20),
                Ui.dp(this@StatusSaverActivity, 18),
                Ui.dp(this@StatusSaverActivity, 20),
                Ui.dp(this@StatusSaverActivity, 18))
        }
        hero.addView(TextView(this).apply {
            text = "💬  Status Saver"
            textSize = 22f
            typeface = android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        hero.addView(TextView(this).apply {
            text = when {
                loading -> "Finding your statuses…"
                rows.isNotEmpty() ->
                    "${rows.size} statuses · tap to preview, long-press to save"
                firstLoadDone -> "No statuses yet — view some in WhatsApp first"
                else -> "Save viewed WhatsApp statuses before they expire"
            }
            textSize = 13.5f
            setTextColor(Color.argb(230, 255, 255, 255))
            setPadding(0, Ui.dp(this@StatusSaverActivity, 4), 0, 0)
        })
        Ui.fadeIn(hero)
        headerBox.addView(hero)

        if (rows.isEmpty() && firstLoadDone && !loading) {
            headerBox.addView(onboardingCard())
            return
        }
        // Filter chips + actions.
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@StatusSaverActivity, 14), 0, 0)
        }
        listOf<Pair<String, FileKind?>>(
            "All" to null, "🖼 Photos" to FileKind.IMAGE, "🎬 Videos" to FileKind.VIDEO,
        ).forEach { (label, kind) ->
            chipRow.addView(Ui.chip(this, label, theme, selected = filter == kind).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = Ui.dp(this@StatusSaverActivity, 8) }
                setOnClickListener { filter = kind; renderHeader(); adapter.notifyDataSetChanged() }
            })
        }
        chipRow.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        chipRow.addView(Ui.chip(this, "↻", theme).apply {
            contentDescription = "Refresh"
            setOnClickListener { loadAll() }
        })
        headerBox.addView(chipRow)
        headerBox.addView(Ui.smallLabel(
            this,
            "Saved copies go to Downloads/ForgeBrowser and survive status expiry.",
            theme,
        ))
    }

    private fun onboardingCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.card(this@StatusSaverActivity, theme)
            elevation = Ui.dp(this@StatusSaverActivity, UiDesign.ELEV_CARD).toFloat()
            setPadding(Ui.dp(this@StatusSaverActivity, 20),
                Ui.dp(this@StatusSaverActivity, 20),
                Ui.dp(this@StatusSaverActivity, 20),
                Ui.dp(this@StatusSaverActivity, 20))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Ui.dp(this@StatusSaverActivity, 16) }
        }
        card.addView(TextView(this).apply {
            text = "✨  We find the folder for you"
            textSize = 17f
            typeface = android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.BOLD)
            setTextColor(Ui.text(theme))
        })
        card.addView(Ui.smallLabel(
            this,
            "WhatsApp hides viewed statuses in a secret .Statuses folder. " +
                "You don't need to know where it is:\n\n" +
                "1. Tap Auto-locate below\n" +
                "2. Forge opens the picker right at the folder\n" +
                "3. Tap “Use this folder”, then Allow — done, forever",
            theme,
        ))
        card.addView(Ui.button(
            this, "✨  Auto-locate my statuses", theme, primary = true,
        ) { autoLocate() }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Ui.dp(this@StatusSaverActivity, 8) }
        })
        card.addView(Ui.button(this, "📂  Pick folder manually", theme) {
            pickFolder(initial = null)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Ui.dp(this@StatusSaverActivity, 10) }
        })
        Ui.fadeIn(card, 1)
        return card
    }

    // ---------- Auto-locate ----------

    private fun mediaPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private fun autoLocate() {
        val missing = mediaPermissions().filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            // Permission first: with it, the direct scan may just work.
            // SAF pre-opened picker is the fallback either way.
            requestPermissions(missing.toTypedArray(), REQUEST_MEDIA)
            return
        }
        scanDirectThenPicker()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MEDIA) scanDirectThenPicker()
    }

    /** Direct scan first; if that finds nothing, pre-opened SAF picker. */
    private fun scanDirectThenPicker() {
        loading = true; renderHeader()
        Thread {
            val direct = scanDirectCandidates()
            runOnUiThread {
                loading = false
                if (direct.isNotEmpty()) {
                    mergeRows(direct)
                    Toast.makeText(
                        this,
                        "✨ Found ${direct.size} statuses automatically",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    val candidate = StatusPaths.CANDIDATES
                        .getOrNull(candidateAttempt % StatusPaths.CANDIDATES.size)
                    Toast.makeText(
                        this,
                        "Opening ${candidate?.label ?: "WhatsApp"} folder — " +
                            "tap “Use this folder”, then Allow",
                        Toast.LENGTH_LONG,
                    ).show()
                    pickFolder(initial = candidate?.relativePath)
                }
            }
        }.start()
    }

    private fun pickFolder(initial: String?) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
            if (initial != null) {
                // Pre-open the picker AT the .Statuses folder.
                putExtra(
                    DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUri(
                        EXTERNAL_STORAGE_AUTHORITY,
                        StatusPaths.documentId(initial),
                    ),
                )
            }
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_TREE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_TREE) return
        if (resultCode != RESULT_OK || data?.data == null) {
            // Cancelled: next Auto-locate tries the next candidate
            // (e.g. WhatsApp Business if WhatsApp wasn't it).
            candidateAttempt++
            Toast.makeText(
                this,
                "No folder chosen. Tap Auto-locate to try " +
                    (StatusPaths.CANDIDATES
                        .getOrNull(candidateAttempt % StatusPaths.CANDIDATES.size)
                        ?.label ?: "again") + ".",
                Toast.LENGTH_LONG,
            ).show()
            renderHeader()
            return
        }
        val picked = data.data!!
        runCatching {
            contentResolver.takePersistableUriPermission(
                picked, Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        loading = true; renderHeader()
        Thread {
            // Picked a parent? Descend and find .Statuses ourselves.
            val effective = findStatusesTree(picked) ?: picked
            Prefs.saveStatusTreeUri(this, effective.toString())
            val found = scanTree(effective)
            runOnUiThread {
                loading = false
                if (found.isEmpty()) {
                    candidateAttempt++
                    Toast.makeText(
                        this,
                        "That folder had no statuses. View some in WhatsApp, " +
                            "or tap Auto-locate to try another app.",
                        Toast.LENGTH_LONG,
                    ).show()
                    renderHeader(); adapter.notifyDataSetChanged()
                } else {
                    mergeRows(found)
                    Toast.makeText(
                        this, "✨ ${found.size} statuses ready", Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }.start()
    }

    // ---------- Scanning ----------

    private fun loadAll() {
        if (loading) return
        loading = true; renderHeader()
        Thread {
            val found = mutableListOf<Row>()
            found += scanDirectCandidates()
            for (tree in Prefs.statusTreeUris(this)) {
                runCatching { found += scanTree(Uri.parse(tree)) }
            }
            runOnUiThread {
                loading = false
                firstLoadDone = true
                mergeRows(found, replace = true)
            }
        }.start()
    }

    private fun mergeRows(found: List<Row>, replace: Boolean = false) {
        val base = if (replace) emptyList() else rows
        rows = (base + found)
            .distinctBy { it.item.name + ":" + it.item.sizeBytes }
            .sortedByDescending { it.item.modifiedMs }
        firstLoadDone = true
        refreshSavedNames()
        renderHeader()
        adapter.notifyDataSetChanged()
    }

    /** Direct File scan of every known .Statuses path. */
    private fun scanDirectCandidates(): List<Row> {
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        val out = mutableListOf<Row>()
        for (candidate in StatusPaths.CANDIDATES) {
            val dir = File(root, candidate.relativePath)
            val files = runCatching {
                if (dir.isDirectory && dir.canRead()) dir.listFiles() else null
            }.getOrNull() ?: continue
            for (file in files) {
                if (!file.isFile) continue
                if (!StatusFiles.isStatusMedia(file.name, file.length())) continue
                out += Row(
                    StatusItem(file.name, file.length(), file.lastModified(),
                        FileKinds.kindOf(file.name)),
                    Uri.fromFile(file),
                    candidate.label,
                )
            }
        }
        return out
    }

    private data class Child(
        val docId: String, val name: String, val size: Long,
        val modified: Long, val mime: String?,
    )

    private fun childrenOf(treeUri: Uri, parentDocId: String): List<Child> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, parentDocId,
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val out = mutableListOf<Child>()
        contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
            val idI = c.getColumnIndexOrThrow(projection[0])
            val nameI = c.getColumnIndexOrThrow(projection[1])
            val sizeI = c.getColumnIndex(projection[2])
            val modI = c.getColumnIndex(projection[3])
            val mimeI = c.getColumnIndex(projection[4])
            while (c.moveToNext()) {
                val name = c.getString(nameI) ?: continue
                out += Child(
                    c.getString(idI) ?: continue, name,
                    if (sizeI >= 0 && !c.isNull(sizeI)) c.getLong(sizeI) else 0L,
                    if (modI >= 0 && !c.isNull(modI)) c.getLong(modI) else 0L,
                    if (mimeI >= 0) c.getString(mimeI) else null,
                )
            }
        }
        return out
    }

    private fun isDir(child: Child): Boolean =
        child.mime == DocumentsContract.Document.MIME_TYPE_DIR

    /** Find .Statuses at/under a picked tree (depth-capped descent). */
    private fun findStatusesTree(picked: Uri): Uri? {
        val rootDocId = runCatching {
            DocumentsContract.getTreeDocumentId(picked)
        }.getOrNull() ?: return null
        if (StatusPaths.isStatusesFolder(rootDocId)) return picked
        // BFS through likely parents only.
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < 60) {
            val (docId, depth) = queue.removeFirst()
            visited++
            val children = runCatching { childrenOf(picked, docId) }
                .getOrDefault(emptyList())
            for (child in children) {
                if (!isDir(child)) continue
                if (StatusPaths.isStatusesFolder(child.name)) {
                    return DocumentsContract.buildDocumentUriUsingTree(
                        picked, child.docId,
                    )
                }
                if (depth < 4 && StatusPaths.shouldDescend(child.name)) {
                    queue.add(child.docId to depth + 1)
                }
            }
        }
        return null
    }

    private fun scanTree(treeUri: Uri): List<Row> {
        // Saved tree may be a document URI (descended) or a tree URI.
        val effective = if (DocumentsContract.isTreeUri(treeUri)) {
            findStatusesTree(treeUri) ?: treeUri
        } else treeUri
        val docId = runCatching {
            if (DocumentsContract.isTreeUri(effective)) {
                DocumentsContract.getTreeDocumentId(effective)
            } else {
                DocumentsContract.getDocumentId(effective)
            }
        }.getOrNull() ?: return emptyList()
        val label = StatusPaths.labelFor(docId)
        return runCatching { childrenOf(effective, docId) }
            .getOrDefault(emptyList())
            .filter { !isDir(it) && StatusFiles.isStatusMedia(it.name, maxOf(it.size, 1L)) }
            .map { child ->
                Row(
                    StatusItem(child.name, child.size, child.modified,
                        FileKinds.kindOf(child.name, child.mime)),
                    DocumentsContract.buildDocumentUriUsingTree(effective, child.docId),
                    label,
                )
            }
    }

    // ---------- Grid ----------

    private inner class GridAdapter : BaseAdapter() {
        override fun getCount(): Int = visibleRows().size
        override fun getItem(position: Int): Row = visibleRows()[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = visibleRows()[position]
            val cell = FrameLayout(this@StatusSaverActivity).apply {
                background = Ui.card(this@StatusSaverActivity, theme, 18)
                elevation = Ui.dp(this@StatusSaverActivity, UiDesign.ELEV_CARD).toFloat()
                clipToOutline = true
                layoutParams = android.widget.AbsListView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Ui.dp(this@StatusSaverActivity, 150),
                )
            }
            val image = ImageView(this@StatusSaverActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Ui.raised(theme))
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
            cell.addView(image)
            loadThumb(row, image)
            if (row.item.kind == FileKind.VIDEO) {
                cell.addView(badge("▶", Gravity.CENTER, 18f))
            }
            if (isSaved(row)) {
                cell.addView(badge("✓ Saved", Gravity.TOP or Gravity.END, 10.5f))
            }
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            cell.addView(TextView(this@StatusSaverActivity).apply {
                text = "${FileKinds.iconFor(row.item.kind)} ${fmt.format(Date(row.item.modifiedMs))}" +
                    " · ${formatBytes(row.item.sizeBytes)}"
                textSize = 10.5f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.argb(140, 0, 0, 0))
                setPadding(Ui.dp(this@StatusSaverActivity, 8),
                    Ui.dp(this@StatusSaverActivity, 4),
                    Ui.dp(this@StatusSaverActivity, 8),
                    Ui.dp(this@StatusSaverActivity, 4))
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM,
                )
            })
            Ui.addPressScale(cell)
            return cell
        }

        private fun badge(text: String, gravity: Int, size: Float): TextView =
            TextView(this@StatusSaverActivity).apply {
                this.text = text
                textSize = size
                setGravity(Gravity.CENTER)
                setTextColor(Color.WHITE)
                background = Ui.rounded(
                    this@StatusSaverActivity, Color.argb(150, 0, 0, 0),
                    UiDesign.RADIUS_PILL,
                )
                setPadding(Ui.dp(this@StatusSaverActivity, 10),
                    Ui.dp(this@StatusSaverActivity, 4),
                    Ui.dp(this@StatusSaverActivity, 10),
                    Ui.dp(this@StatusSaverActivity, 4))
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, gravity,
                ).apply {
                    val m = Ui.dp(this@StatusSaverActivity, 6)
                    setMargins(m, m, m, m)
                }
            }
    }

    @Volatile private var savedNames: Set<String> = emptySet()

    private fun refreshSavedNames() {
        savedNames = runCatching {
            DownloadEngine.downloadDirFor(this).list()?.toSet().orEmpty()
        }.getOrDefault(emptySet())
    }

    private fun isSaved(row: Row): Boolean =
        ("status-" + row.item.name) in savedNames

    private fun loadThumb(row: Row, image: ImageView) {
        val key = row.uri.toString()
        thumbCache[key]?.let { image.setImageBitmap(it); return }
        image.setImageBitmap(null)
        image.tag = key
        thumbPool.execute {
            val bmp = runCatching { decodeThumb(row) }.getOrNull() ?: return@execute
            synchronized(thumbCache) {
                if (thumbCache.size > 80) thumbCache.clear()
                thumbCache[key] = bmp
            }
            runOnUiThread { if (image.tag == key) image.setImageBitmap(bmp) }
        }
    }

    private fun decodeThumb(row: Row): Bitmap? {
        if (row.item.kind == FileKind.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (row.uri.scheme == "file") {
                    retriever.setDataSource(row.uri.path)
                } else {
                    retriever.setDataSource(this, row.uri)
                }
                val frame = retriever.getFrameAtTime(0) ?: return null
                return Bitmap.createScaledBitmap(frame, 300, 300, true)
            } finally {
                runCatching { retriever.release() }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(row)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 300 &&
            bounds.outHeight / (sample * 2) >= 300) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return openStream(row)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun openStream(row: Row) =
        if (row.uri.scheme == "file") {
            row.uri.path?.let { File(it).inputStream() }
        } else {
            contentResolver.openInputStream(row.uri)
        }

    // ---------- Preview / save / share ----------

    private fun preview(row: Row) {
        if (row.item.kind == FileKind.VIDEO) {
            startActivity(
                Intent(this, PlayerActivity::class.java)
                    .putExtra(PlayerActivity.EXTRA_URI, row.uri.toString())
                    .putExtra(PlayerActivity.EXTRA_FILE, row.item.name)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
            return
        }
        val image = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            maxHeight = Ui.dp(this@StatusSaverActivity, 480)
            setImageURI(row.uri)
        }
        val scroll = ScrollView(this).apply { addView(image) }
        AlertDialog.Builder(this)
            .setTitle("${row.source} · ${formatBytes(row.item.sizeBytes)}")
            .setView(scroll)
            .setPositiveButton("⬇ Save") { _, _ -> saveCopy(row) }
            .setNeutralButton("↗ Share") { _, _ -> share(row) }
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
                val input = openStream(row)
                    ?: throw IllegalStateException("Could not open status file")
                input.use { ins ->
                    FileOutputStream(outFile).use { out -> ins.copyTo(out) }
                }
                runOnUiThread {
                    Toast.makeText(this, "✓ Saved $name", Toast.LENGTH_LONG).show()
                    refreshSavedNames()
                    adapter.notifyDataSetChanged()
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
            putExtra(Intent.EXTRA_STREAM, row.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share status"))
    }

    companion object {
        private const val REQUEST_TREE = 41
        private const val REQUEST_MEDIA = 42
        private const val EXTERNAL_STORAGE_AUTHORITY =
            "com.android.externalstorage.documents"
    }
}
