package com.xanforge.forgebrowser

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import com.xanforge.forgebrowser.core.Brand
import com.xanforge.forgebrowser.core.BrandMark
import kotlin.math.min

/**
 * Quick-access tile logo: recognisable brand marks drawn in code
 * (canvas paths + brand colours). No downloaded trademark images.
 * Users asked why tiles were plain orange letters — now X looks
 * like X, YouTube like YouTube, etc.
 */
class BrandLogoView(
    context: Context,
    private val url: String,
    private val title: String,
) : View(context) {

    private val brand: Brand = BrandMark.forUrl(url, title)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    init {
        contentDescription = title.ifBlank { url }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = min(width, height).toFloat()
        if (s <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val r = s / 2f
        fun circle(color: Int) {
            fill.color = color
            canvas.drawCircle(cx, cy, r, fill)
        }
        fun rounded(color: Int, radiusFrac: Float = 0.24f) {
            fill.color = color
            canvas.drawRoundRect(
                RectF(cx - r, cy - r, cx + r, cy + r), s * radiusFrac, s * radiusFrac, fill,
            )
        }
        fun glyphText(
            glyph: String, color: Int, sizeFrac: Float,
            typeface: Typeface = Typeface.DEFAULT_BOLD, dyFrac: Float = 0.36f,
        ) {
            textPaint.color = color
            textPaint.textSize = s * sizeFrac
            textPaint.typeface = typeface
            canvas.drawText(glyph, cx, cy + s * dyFrac, textPaint)
        }

        when (brand) {
            Brand.X -> {
                rounded(Color.BLACK)
                // Bold X: two tapered strokes.
                stroke.color = Color.WHITE
                stroke.strokeWidth = s * 0.13f
                val d = s * 0.21f
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, stroke)
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, stroke)
            }
            Brand.FACEBOOK -> {
                circle(Color.rgb(24, 119, 242))
                glyphText(
                    "f", Color.WHITE, 0.78f,
                    Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), 0.34f,
                )
            }
            Brand.YOUTUBE -> {
                rounded(Color.rgb(255, 0, 0), 0.28f)
                fill.color = Color.WHITE
                val path = Path().apply {
                    moveTo(cx - s * 0.13f, cy - s * 0.18f)
                    lineTo(cx - s * 0.13f, cy + s * 0.18f)
                    lineTo(cx + s * 0.20f, cy)
                    close()
                }
                canvas.drawPath(path, fill)
            }
            Brand.TIKTOK -> {
                rounded(Color.BLACK)
                // Musical note with cyan/red chromatic offset.
                fun note(color: Int, dx: Float, dy: Float) {
                    stroke.color = color
                    stroke.strokeWidth = s * 0.085f
                    val stemX = cx + s * 0.10f + dx
                    canvas.drawLine(stemX, cy - s * 0.26f + dy, stemX, cy + s * 0.14f + dy, stroke)
                    canvas.drawArc(
                        RectF(
                            stemX - s * 0.02f, cy - s * 0.30f + dy,
                            stemX + s * 0.22f, cy - s * 0.04f + dy,
                        ),
                        -90f, 110f, false, stroke,
                    )
                    fill.color = color
                    canvas.drawCircle(cx - s * 0.04f + dx, cy + s * 0.17f + dy, s * 0.13f, fill)
                }
                note(Color.rgb(37, 244, 238), -s * 0.035f, -s * 0.02f)
                note(Color.rgb(254, 44, 85), s * 0.035f, s * 0.02f)
                note(Color.WHITE, 0f, 0f)
            }
            Brand.INSTAGRAM -> {
                fill.shader = LinearGradient(
                    cx - r, cy + r, cx + r, cy - r,
                    intArrayOf(
                        Color.rgb(252, 175, 69), Color.rgb(245, 96, 64),
                        Color.rgb(221, 42, 123), Color.rgb(129, 52, 175),
                        Color.rgb(81, 91, 212),
                    ),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(
                    RectF(cx - r, cy - r, cx + r, cy + r), s * 0.26f, s * 0.26f, fill,
                )
                fill.shader = null
                stroke.color = Color.WHITE
                stroke.strokeWidth = s * 0.055f
                val inset = s * 0.24f
                canvas.drawRoundRect(
                    RectF(cx - inset, cy - inset, cx + inset, cy + inset),
                    s * 0.13f, s * 0.13f, stroke,
                )
                canvas.drawCircle(cx, cy, s * 0.13f, stroke)
                fill.color = Color.WHITE
                canvas.drawCircle(cx + s * 0.16f, cy - s * 0.16f, s * 0.035f, fill)
            }
            Brand.WHATSAPP -> {
                circle(Color.rgb(37, 211, 102))
                // Speech bubble with tail + handset dot pattern simplified.
                stroke.color = Color.WHITE
                stroke.strokeWidth = s * 0.07f
                canvas.drawArc(
                    RectF(cx - s * 0.26f, cy - s * 0.28f, cx + s * 0.26f, cy + s * 0.24f),
                    35f, 300f, false, stroke,
                )
                fill.color = Color.WHITE
                val tail = Path().apply {
                    moveTo(cx - s * 0.20f, cy + s * 0.16f)
                    lineTo(cx - s * 0.28f, cy + s * 0.32f)
                    lineTo(cx - s * 0.04f, cy + s * 0.24f)
                    close()
                }
                canvas.drawPath(tail, fill)
                // Phone handset: thick arc.
                stroke.strokeWidth = s * 0.09f
                canvas.drawArc(
                    RectF(cx - s * 0.15f, cy - s * 0.17f, cx + s * 0.15f, cy + s * 0.13f),
                    130f, 190f, false, stroke,
                )
            }
            Brand.GOOGLE -> {
                circle(Color.WHITE)
                stroke.strokeWidth = s * 0.11f
                val box = RectF(cx - s * 0.24f, cy - s * 0.24f, cx + s * 0.24f, cy + s * 0.24f)
                stroke.color = Color.rgb(234, 67, 53) // red top
                canvas.drawArc(box, 200f, 110f, false, stroke)
                stroke.color = Color.rgb(251, 188, 5) // yellow left
                canvas.drawArc(box, 140f, 65f, false, stroke)
                stroke.color = Color.rgb(52, 168, 83) // green bottom
                canvas.drawArc(box, 35f, 110f, false, stroke)
                stroke.color = Color.rgb(66, 133, 244) // blue right + bar
                canvas.drawArc(box, -45f, 85f, false, stroke)
                canvas.drawLine(cx, cy, cx + s * 0.26f, cy, stroke)
            }
            Brand.DUCKDUCKGO -> {
                circle(Color.rgb(222, 88, 51))
                fill.color = Color.WHITE
                canvas.drawCircle(cx - s * 0.03f, cy - s * 0.05f, s * 0.20f, fill) // head
                fill.color = Color.rgb(245, 166, 35)
                canvas.drawOval(
                    RectF(cx + s * 0.08f, cy - s * 0.10f, cx + s * 0.34f, cy + s * 0.04f), fill,
                ) // beak
                fill.color = Color.rgb(51, 51, 51)
                canvas.drawCircle(cx + s * 0.03f, cy - s * 0.12f, s * 0.035f, fill) // eye
                fill.color = Color.WHITE
                canvas.drawOval(
                    RectF(cx - s * 0.28f, cy + s * 0.10f, cx + s * 0.22f, cy + s * 0.34f), fill,
                ) // body
            }
            Brand.WIKIPEDIA -> {
                circle(Color.rgb(238, 238, 238))
                glyphText(
                    "W", Color.rgb(51, 51, 51), 0.62f,
                    Typeface.create(Typeface.SERIF, Typeface.BOLD), 0.24f,
                )
            }
            Brand.BBC -> {
                rounded(Color.rgb(184, 0, 0), 0.18f)
                glyphText("BBC", Color.WHITE, 0.34f, Typeface.DEFAULT_BOLD, 0.13f)
            }
            Brand.TELEGRAM -> {
                circle(Color.rgb(42, 171, 238))
                fill.color = Color.WHITE
                val plane = Path().apply {
                    moveTo(cx - s * 0.30f, cy + s * 0.02f)
                    lineTo(cx + s * 0.32f, cy - s * 0.24f)
                    lineTo(cx + s * 0.18f, cy + s * 0.30f)
                    lineTo(cx + s * 0.02f, cy + s * 0.12f)
                    lineTo(cx - s * 0.10f, cy + s * 0.26f)
                    lineTo(cx - s * 0.10f, cy + s * 0.08f)
                    close()
                }
                canvas.drawPath(plane, fill)
            }
            Brand.REDDIT -> {
                circle(Color.rgb(255, 69, 0))
                fill.color = Color.WHITE
                canvas.drawOval(
                    RectF(cx - s * 0.28f, cy - s * 0.14f, cx + s * 0.28f, cy + s * 0.28f), fill,
                )
                stroke.color = Color.WHITE
                stroke.strokeWidth = s * 0.05f
                canvas.drawLine(cx + s * 0.05f, cy - s * 0.14f, cx + s * 0.24f, cy - s * 0.30f, stroke)
                canvas.drawCircle(cx + s * 0.28f, cy - s * 0.32f, s * 0.06f, fill)
                fill.color = Color.rgb(255, 69, 0)
                canvas.drawCircle(cx - s * 0.12f, cy + s * 0.05f, s * 0.045f, fill)
                canvas.drawCircle(cx + s * 0.12f, cy + s * 0.05f, s * 0.045f, fill)
                stroke.color = Color.rgb(255, 69, 0)
                stroke.strokeWidth = s * 0.04f
                canvas.drawArc(
                    RectF(cx - s * 0.13f, cy + s * 0.02f, cx + s * 0.13f, cy + s * 0.20f),
                    20f, 140f, false, stroke,
                )
            }
            Brand.LINKEDIN -> {
                rounded(Color.rgb(10, 102, 194), 0.20f)
                glyphText("in", Color.WHITE, 0.52f, Typeface.DEFAULT_BOLD, 0.19f)
            }
            Brand.SPOTIFY -> {
                circle(Color.rgb(30, 215, 96))
                stroke.color = Color.BLACK
                stroke.strokeWidth = s * 0.07f
                for (i in 0..2) {
                    val inset = s * (0.10f + i * 0.11f)
                    canvas.drawArc(
                        RectF(cx - s * 0.30f + inset * 0.4f, cy - s * 0.34f + inset,
                            cx + s * 0.34f - inset * 0.4f, cy + s * 0.30f + inset),
                        205f, 130f, false, stroke,
                    )
                }
            }
            Brand.NETFLIX -> {
                rounded(Color.BLACK, 0.18f)
                glyphText("N", Color.rgb(229, 9, 20), 0.72f, Typeface.DEFAULT_BOLD, 0.27f)
            }
            Brand.GITHUB -> {
                circle(Color.rgb(36, 41, 47))
                fill.color = Color.WHITE
                canvas.drawCircle(cx, cy + s * 0.03f, s * 0.24f, fill) // head
                val earL = Path().apply {
                    moveTo(cx - s * 0.22f, cy - s * 0.10f)
                    lineTo(cx - s * 0.26f, cy - s * 0.34f)
                    lineTo(cx - s * 0.05f, cy - s * 0.20f)
                    close()
                }
                val earR = Path().apply {
                    moveTo(cx + s * 0.22f, cy - s * 0.10f)
                    lineTo(cx + s * 0.26f, cy - s * 0.34f)
                    lineTo(cx + s * 0.05f, cy - s * 0.20f)
                    close()
                }
                canvas.drawPath(earL, fill)
                canvas.drawPath(earR, fill)
            }
            Brand.AMAZON -> {
                rounded(Color.rgb(35, 47, 62), 0.20f)
                glyphText("a", Color.WHITE, 0.62f, Typeface.DEFAULT_BOLD, 0.16f)
                stroke.color = Color.rgb(255, 153, 0)
                stroke.strokeWidth = s * 0.06f
                canvas.drawArc(
                    RectF(cx - s * 0.26f, cy - s * 0.02f, cx + s * 0.26f, cy + s * 0.38f),
                    15f, 130f, false, stroke,
                )
            }
            Brand.GENERIC -> {
                circle(BrandMark.genericColor(url))
                glyphText(BrandMark.fallbackLetter(url, title), Color.WHITE, 0.52f)
            }
        }
    }
}
