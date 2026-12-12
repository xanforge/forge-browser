package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import com.xanforge.forgebrowser.core.ReaderText
import com.xanforge.forgebrowser.core.Summarizer

/** Clean reading view (Titanium-style reader mode). */
class ReaderActivity : Activity() {

    private var fontSize = 18f
    private var readerTheme = "sepia" // sepia | dark | light

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        val rp = getSharedPreferences("forge_reader", Context.MODE_PRIVATE)
        fontSize = rp.getFloat("font", 18f)
        readerTheme = rp.getString("theme", "sepia") ?: "sepia"
        val titleText = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        title = "Reader"

        val column = Ui.column(this, settings.theme).apply {
            setPadding(Ui.dp(this@ReaderActivity, 20), Ui.dp(this@ReaderActivity, 16),
                Ui.dp(this@ReaderActivity, 20), Ui.dp(this@ReaderActivity, 32))
        }
        column.addView(TextView(this).apply {
            text = titleText
            textSize = 24f
            setTextColor(Ui.text(settings.theme))
        })
        column.addView(Ui.smallLabel(
            this,
            "${ReaderText.readingMinutes(body)} min read · ${ReaderText.wordCount(body)} words",
            settings.theme,
        ))
        val bodyView = TextView(this).apply {
            text = body
            textSize = fontSize
            setLineSpacing(0f, 1.45f)
            setTextColor(Ui.text(settings.theme))
        }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(Ui.button(this, "A−", settings.theme) {
            fontSize = (fontSize - 2f).coerceAtLeast(13f)
            bodyView.textSize = fontSize
            rp.edit().putFloat("font", fontSize).apply()
        })
        controls.addView(Ui.button(this, "A＋", settings.theme) {
            fontSize = (fontSize + 2f).coerceAtMost(30f)
            bodyView.textSize = fontSize
            rp.edit().putFloat("font", fontSize).apply()
        })
        controls.addView(Ui.button(this, "↗ Share", settings.theme) {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "$titleText\n$url\n\n$body")
                    },
                    "Share article",
                ),
            )
        })
        controls.addView(Ui.button(this, "🎨 Theme", settings.theme) {
            readerTheme = when (readerTheme) {
                "sepia" -> "dark"; "dark" -> "light"; else -> "sepia"
            }
            rp.edit().putString("theme", readerTheme).apply()
            recreate()
        })
        controls.addView(Ui.button(this, "✨ Summary", settings.theme) {
            val points = Summarizer.summarize(body)
            AlertDialog.Builder(this)
                .setTitle("✨ Smart summary (on-device)")
                .setMessage(
                    if (points.isEmpty()) "Not enough text to summarize."
                    else points.joinToString("\n\n") { "• $it" },
                )
                .setPositiveButton("Copy") { _, _ ->
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText(
                        "summary", points.joinToString("\n")))
                }
                .setNegativeButton("Close", null)
                .show()
        })
        // Persist font size choices.
        column.addView(controls)
        column.addView(bodyView)
        val (bgColor, textColor) = when (readerTheme) {
            "sepia" -> Color.rgb(244, 236, 216) to Color.rgb(62, 48, 32)
            "dark" -> Color.rgb(18, 18, 22) to Color.rgb(240, 236, 228)
            else -> Color.WHITE to Color.rgb(29, 26, 23)
        }
        column.setBackgroundColor(bgColor)
        bodyView.setTextColor(textColor)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(bgColor)
            addView(column)
        })
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_URL = "url"
    }
}
