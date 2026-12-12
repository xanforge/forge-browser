package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

/** Screenshot annotation: draw on the shot, save/share the result. */
class AnnotateActivity : Activity() {

    private lateinit var drawView: DrawView
    private var sourceName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        sourceName = intent.getStringExtra(EXTRA_FILE).orEmpty()
        title = "Annotate screenshot"
        val file = File(DownloadEngine.downloadDirFor(this), File(sourceName).name)
        val bitmap = if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        if (bitmap == null) {
            Toast.makeText(this, "Screenshot not found", Toast.LENGTH_LONG).show()
            finish(); return
        }
        val root = Ui.column(this, settings.theme)
        root.addView(Ui.label(this, "✏️ Draw on your screenshot", settings.theme, 20f))
        drawView = DrawView(this, bitmap).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
        }
        root.addView(drawView)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf("🔴" to Color.RED, "🟠" to Color.rgb(255, 122, 0),
            "⚪" to Color.WHITE, "⚫" to Color.BLACK).forEach { (label, color) ->
            controls.addView(Ui.button(this, label, settings.theme) {
                drawView.paintColor = color
            })
        }
        controls.addView(Ui.button(this, "↩ Undo", settings.theme) { drawView.undo() })
        controls.addView(Ui.button(this, "⬇ Save", settings.theme, primary = true) {
            saveAnnotated(share = false)
        })
        controls.addView(Ui.button(this, "↗ Share", settings.theme) {
            saveAnnotated(share = true)
        })
        root.addView(controls)
        setContentView(root)
    }

    private fun saveAnnotated(share: Boolean) {
        val out = drawView.render()
        val name = "forge-annotated-${System.currentTimeMillis()}.png"
        val file = File(DownloadEngine.downloadDirFor(this), name)
        FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Toast.makeText(this, "Saved $name", Toast.LENGTH_LONG).show()
        if (share) {
            startActivity(Intent.createChooser(
                FileShareProvider.shareIntent(name), "Share annotated screenshot"))
        }
    }

    private class DrawView(ctx: Context, private val base: Bitmap) : View(ctx) {
        var paintColor: Int = Color.RED
        private val strokes = mutableListOf<Pair<Path, Int>>()
        private var current: Path? = null
        private val paint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }

        fun undo() {
            if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
            invalidate()
        }

        private fun scaleX() = width.toFloat() / base.width
        private fun scaleY() = height.toFloat() / base.height

        override fun onDraw(canvas: Canvas) {
            canvas.drawBitmap(base, null,
                android.graphics.Rect(0, 0, width, height), null)
            for ((path, color) in strokes) {
                paint.color = color
                canvas.drawPath(path, paint)
            }
            current?.let { paint.color = paintColor; canvas.drawPath(it, paint) }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    current = Path().apply { moveTo(event.x, event.y) }
                }
                MotionEvent.ACTION_MOVE -> current?.lineTo(event.x, event.y)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    current?.let { strokes += it to paintColor }
                    current = null
                }
            }
            invalidate()
            return true
        }

        fun render(): Bitmap {
            val out = base.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(out)
            val sx = 1f / scaleX(); val sy = 1f / scaleY()
            canvas.scale(sx, sy)
            for ((path, color) in strokes) {
                paint.color = color
                canvas.drawPath(path, paint)
            }
            return out
        }
    }

    companion object { const val EXTRA_FILE = "file" }
}
