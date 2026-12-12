package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.xanforge.forgebrowser.core.ReaderText

/** Clean reading view (Titanium-style reader mode). */
class ReaderActivity : Activity() {

    private var fontSize = 18f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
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
        })
        controls.addView(Ui.button(this, "A＋", settings.theme) {
            fontSize = (fontSize + 2f).coerceAtMost(30f)
            bodyView.textSize = fontSize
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
        column.addView(controls)
        column.addView(bodyView)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.bg(settings.theme))
            addView(column)
        })
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_URL = "url"
    }
}
