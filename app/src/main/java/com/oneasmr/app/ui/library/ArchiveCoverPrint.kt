package com.oneasmr.app.ui.library

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import coil3.size.Size as RequestSize
import coil3.transform.Transformation
import kotlin.random.Random

/** A two-ink sleeve print for an absent cover or a literal single-colour swatch. */
internal class ArchiveCoverPrint(code: String) : Transformation() {
    override val cacheKey = "archive-sleeve-v1:$code"

    private val seed = Random(code.hashCode())
    private val defaultHue = listOf(159f, 205f, 17f, 224f, 46f, 267f).random(seed)
    private val curves = run {
        val crest = 0.22f + seed.nextFloat() * 0.22f
        val fold = 0.43f + seed.nextFloat() * 0.22f
        List(64) { line ->
            val t = line / 63f
            Path().apply {
                moveTo(-100f, 100f + 385f * t)
                cubicTo(80f, -120f + 425f * t, 205f, 670f - 460f * t, 512f * fold, 275f - 125f * t)
                cubicTo(372f, -210f + 365f * t, 458f, 512f * crest + 365f * t, 570f, 50f + 405f * t)
            }
        }
    }

    val placeholder: Painter = object : Painter() {
        override val intrinsicSize = Size.Unspecified
        override fun DrawScope.onDraw() {
            drawIntoCanvas { print(it.nativeCanvas, size.width, size.height, defaultHue) }
        }
    }

    override suspend fun transform(input: Bitmap, size: RequestSize): Bitmap {
        val color = solidColor(input) ?: return input
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        val hue = if (hsv[1] > 0.12f && Color.alpha(color) > 0) hsv[0] else defaultHue
        return Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).also {
            print(Canvas(it), 512f, 512f, hue)
        }
    }

    // Only replace an exact swatch. Even a small signature or an off-centre drawing is artwork.
    private fun solidColor(bitmap: Bitmap): Int? {
        val color = bitmap.getPixel(0, 0)
        if (bitmap.getPixel(bitmap.width / 2, bitmap.height / 2) != color) return null
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
            if (row.any { it != color }) return null
        }
        return color
    }

    private fun print(canvas: Canvas, width: Float, height: Float, hue: Float) {
        val save = canvas.save()
        canvas.scale(width / 512f, height / 512f)
        canvas.clipRect(0f, 0f, 512f, 512f)
        val ink = Color.HSVToColor(floatArrayOf(hue, 0.48f, 0.27f))
        val mid = Color.HSVToColor(floatArrayOf((hue + 12f) % 360f, 0.39f, 0.51f))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 512f, 470f, mid, ink, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 512f, 512f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.0f
        paint.shader = LinearGradient(
            18f, 315f, 488f, 116f,
            intArrayOf(0xFFE4E0C6.toInt(), 0xFFA9BBB0.toInt(), 0xFFF2D2A2.toInt()),
            null, Shader.TileMode.CLAMP,
        )
        for (curve in curves) canvas.drawPath(curve, paint)
        canvas.restoreToCount(save)
    }
}
