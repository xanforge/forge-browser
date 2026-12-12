package com.xanforge.forgebrowser

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import java.io.File

/**
 * Built-in player for downloaded/status media (Phoenix-style).
 * VideoView handles video; audio files play through it too.
 */
class PlayerActivity : Activity() {

    private lateinit var videoView: VideoView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Prefs.settings(this)
        Ui.styleList(this, settings.theme)
        val uriString = intent.getStringExtra(EXTRA_URI)
        val fileName = intent.getStringExtra(EXTRA_FILE)
        title = fileName ?: "Player"

        val root = Ui.column(this, settings.theme)
        root.addView(TextView(this).apply {
            text = fileName ?: uriString.orEmpty()
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Ui.text(settings.theme))
            setPadding(16, 16, 16, 8)
        })
        videoView = VideoView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
        }
        root.addView(videoView)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(Ui.button(this, "▶ Play / Pause", settings.theme) {
            if (videoView.isPlaying) videoView.pause() else videoView.start()
        })
        controls.addView(Ui.button(this, "⏪ 10s", settings.theme) {
            videoView.seekTo((videoView.currentPosition - 10_000).coerceAtLeast(0))
        })
        controls.addView(Ui.button(this, "⏩ 10s", settings.theme) {
            videoView.seekTo(videoView.currentPosition + 10_000)
        })
        controls.addView(Ui.button(this, "🎵 Background", settings.theme) {
            val uri = uriString?.let { android.net.Uri.parse(it) }
                ?: fileName?.let {
                    android.net.Uri.fromFile(
                        File(DownloadEngine.downloadDirFor(this), File(it).name))
                }
            if (uri == null) {
                Toast.makeText(this, "Nothing to play", Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(this, MusicService::class.java)
                    .setAction(MusicService.ACTION_PLAY)
                    .putExtra(MusicService.EXTRA_URI, uri.toString())
                    .putExtra(MusicService.EXTRA_TITLE, fileName ?: "Forge Music")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(intent)
                } else startService(intent)
                Toast.makeText(this, "🎵 Playing in background", Toast.LENGTH_SHORT).show()
                finish()
            }
        })
        controls.addView(Ui.button(this, "⛶ Fullscreen", settings.theme) {
            requestedOrientation =
                if (requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
        })
        root.addView(controls)
        setContentView(root)

        val controller = MediaController(this)
        controller.setAnchorView(videoView)
        videoView.setMediaController(controller)
        videoView.setOnErrorListener { _, what, extra ->
            Toast.makeText(
                this,
                "Can't play this file in Forge (error $what/$extra). Try opening it in another player.",
                Toast.LENGTH_LONG,
            ).show()
            true
        }
        when {
            !uriString.isNullOrBlank() -> videoView.setVideoURI(Uri.parse(uriString))
            !fileName.isNullOrBlank() -> {
                val file = File(DownloadEngine.downloadDirFor(this), File(fileName).name)
                if (file.exists()) videoView.setVideoPath(file.absolutePath)
                else Toast.makeText(this, "File not found", Toast.LENGTH_LONG).show()
            }
        }
        videoView.setOnPreparedListener { it.start() }
    }

    override fun onPause() {
        if (::videoView.isInitialized && videoView.isPlaying) videoView.pause()
        super.onPause()
    }

    companion object {
        const val EXTRA_URI = "uri"
        const val EXTRA_FILE = "file"
    }
}
