package com.oneasmr.app.ui.library

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.ColorUtils
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Precision
import coil3.toBitmap
import com.oneasmr.app.data.local.WorkListItem
import com.oneasmr.app.data.repository.CoverStore
import com.oneasmr.app.data.repository.CoverType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Weighted dominant colour of a cover in HSL (hue in degrees), before any shelf styling. */
@Immutable
internal data class ArchiveTone(val hue: Float, val saturation: Float, val lightness: Float)

// Stands in until the cover has been sampled.
private val NeutralTone = ArchiveTone(0f, 0f, 0.42f)

/** Book cloth: the cover's hue, held back so a loud cover still reads as a spine. */
internal fun ArchiveTone?.cloth(night: Boolean, missing: Boolean): Color {
    val tone = this ?: NeutralTone
    val lightness = tone.lightness.coerceIn(0.26f, 0.6f) * if (night) 0.78f else 1f
    return Color.hsl(tone.hue, if (missing) 0f else minOf(tone.saturation, 0.5f), lightness)
}

/** Stage glow behind the selected book. */
internal fun ArchiveTone?.ambient(night: Boolean, missing: Boolean): Color {
    val tone = this ?: NeutralTone
    return Color.hsl(tone.hue, if (missing) 0f else minOf(tone.saturation, 0.55f), if (night) 0.32f else 0.72f)
}

internal fun clothLettering(cloth: Color): Color {
    val lightness = (maxOf(cloth.red, cloth.green, cloth.blue) + minOf(cloth.red, cloth.green, cloth.blue)) / 2f
    return if (lightness > 0.52f) Color(0xFF2C322F) else Color(0xFFF2F1E8)
}

/** Samples each work's cover once; [cached] lets a revisited spine start in its own colour. */
internal object ArchiveTones {
    private class Entry(val source: String, val tone: ArchiveTone)

    private const val SAMPLE_PX = 28
    private val cache = LruCache<String, Entry>(256)

    // Lets the stage glow pick up a tone that its book has just sampled.
    private val revision = mutableIntStateOf(0)

    fun cached(rjCode: String): ArchiveTone? = cache.get(rjCode)?.tone

    fun observe(rjCode: String): ArchiveTone? {
        revision.intValue
        return cached(rjCode)
    }

    suspend fun sample(context: Context, rjCode: String, model: Any?): ArchiveTone {
        // A cover found after scraping must replace the tone taken from the placeholder print.
        val source = model.toString()
        cache.get(rjCode)?.takeIf { it.source == source }?.let { return it.tone }
        val tone = withContext(Dispatchers.Default) { dominantTone(decode(context, rjCode, model)) }
        cache.put(rjCode, Entry(source, tone))
        revision.intValue++
        return tone
    }

    private suspend fun decode(context: Context, rjCode: String, model: Any?): Bitmap {
        val print = ArchiveCoverPrint(rjCode)
        val image = model?.let {
            val request = ImageRequest.Builder(context)
                .data(it)
                .size(SAMPLE_PX)
                .precision(Precision.EXACT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                // A swatch cover becomes the same print the cover face shows.
                .transformations(print)
                .build()
            (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image
        }
        var bitmap = image?.toBitmap() ?: return printBitmap(print)
        if (bitmap.config == Bitmap.Config.HARDWARE) bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        if (bitmap.width > SAMPLE_PX * 2 || bitmap.height > SAMPLE_PX * 2) {
            bitmap = Bitmap.createScaledBitmap(bitmap, SAMPLE_PX, SAMPLE_PX, true)
        }
        return bitmap
    }

    // Missing or unreadable covers show the print, so the spine takes its colour from the print too.
    private fun printBitmap(print: ArchiveCoverPrint): Bitmap {
        val image = ImageBitmap(SAMPLE_PX, SAMPLE_PX)
        CanvasDrawScope().draw(
            Density(1f), LayoutDirection.Ltr, Canvas(image), Size(SAMPLE_PX.toFloat(), SAMPLE_PX.toFloat()),
        ) {
            with(print.placeholder) { draw(size) }
        }
        return image.asAndroidBitmap()
    }

    private fun dominantTone(bitmap: Bitmap): ArchiveTone {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var red = 0f
        var green = 0f
        var blue = 0f
        var total = 0f
        for (pixel in pixels) {
            val r = pixel shr 16 and 0xFF
            val g = pixel shr 8 and 0xFF
            val b = pixel and 0xFF
            val max = maxOf(r, g, b)
            val s = if (max == 0) 0f else (max - minOf(r, g, b)) / max.toFloat()
            val v = max / 255f
            // Favour saturated mid-tones so a pale or near-black background does not decide the colour.
            val weight = (0.05f + s * s * (if (v > 0.18f) 1f else 0.15f) * (if (v < 0.96f) 1f else 0.3f)) *
                ((pixel ushr 24) / 255f)
            red += r * weight
            green += g * weight
            blue += b * weight
            total += weight
        }
        if (total <= 0f) return NeutralTone
        val hsl = FloatArray(3)
        ColorUtils.RGBToHSL((red / total).roundToInt(), (green / total).roundToInt(), (blue / total).roundToInt(), hsl)
        return ArchiveTone(hsl[0].coerceIn(0f, 360f), hsl[1], hsl[2])
    }
}

@Composable
internal fun rememberArchiveTone(item: WorkListItem?, coverStore: CoverStore): ArchiveTone? {
    val context = LocalContext.current.applicationContext
    val rjCode = item?.rjCode
    var tone by remember(rjCode) { mutableStateOf(rjCode?.let(ArchiveTones::cached)) }
    LaunchedEffect(rjCode, item?.rootFolderUri, item?.relativeDir) {
        val work = item ?: return@LaunchedEffect
        val model = coverStore.coverModelFor(work.rjCode, CoverType.MAIN, work.rootFolderUri, work.relativeDir)
        tone = ArchiveTones.sample(context, work.rjCode, model)
    }
    return tone
}
