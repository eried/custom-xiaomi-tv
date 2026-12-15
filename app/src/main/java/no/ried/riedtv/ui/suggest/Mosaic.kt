package no.ried.riedtv.ui.suggest

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The poster is sampled at 24×36 colours; the mosaic draws it at 4×6, 8×12, 12×18 and 24×36 circles. */
internal const val GRID_W = 24
internal const val GRID_H = 36
internal val MOSAIC_LEVELS = listOf(4 to 6, 8 to 12, 12 to 18, GRID_W to GRID_H)

/** Averages [px] (ARGB, [w]×[h]) into [cols]×[rows] blocks (sizes must divide evenly). */
internal fun averageBlocks(px: IntArray, w: Int, h: Int, cols: Int, rows: Int): IntArray {
    val bw = w / cols; val bh = h / rows
    return IntArray(cols * rows) { i ->
        val cx = i % cols; val cy = i / cols
        var r = 0; var g = 0; var b = 0
        for (y in cy * bh until (cy + 1) * bh) for (x in cx * bw until (cx + 1) * bw) {
            val p = px[y * w + x]; r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
        }
        val n = bw * bh
        (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
    }
}

/** The poster's colours at every mosaic level, coarse to fine. */
internal fun mosaicLevels(grid: IntArray): List<IntArray> = MOSAIC_LEVELS.map { (c, r) -> averageBlocks(grid, GRID_W, GRID_H, c, r) }

/**
 * Loads [url] in the background as 24×36 colours (and warms the full poster in Coil's cache, so the reveal shows it at
 * once). Null if it can't be loaded: the mosaic then stays in its neutral gold.
 */
internal suspend fun posterGrid(ctx: Context, url: String): IntArray? = try {
    val loader = coil.Coil.imageLoader(ctx)
    loader.enqueue(coil.request.ImageRequest.Builder(ctx).data(url).build())
    val result = loader.execute(coil.request.ImageRequest.Builder(ctx).data(url).size(GRID_W * 4, GRID_H * 4).allowHardware(false).build())
    val bmp = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return null
    val small = android.graphics.Bitmap.createScaledBitmap(bmp, GRID_W, GRID_H, true)
    IntArray(GRID_W * GRID_H).also { small.getPixels(it, 0, GRID_W, 0, 0, GRID_W, GRID_H) }
} catch (e: kotlinx.coroutines.CancellationException) { throw e } // the card moved on: stop, don't keep loading
catch (e: Exception) { null }

private val Neutral = Color(0xFF8C7444)

/**
 * "Mosaic focus" (chosen in the second proposals page, as the owner described it): very faint big circles that, in a
 * few shifts, take on the poster's colours; then finer and finer circles until it is the photo. [progress] 0…1 over
 * the spin; [grid] = the poster's colours (null: neutral gold).
 */
@Composable
internal fun Mosaic(progress: () -> Float, grid: IntArray?) {
    val levels = remember(grid) { grid?.let(::mosaicLevels) }
    // Each stage: when it fades in, how strong it gets, and its circle radius (part of a cell) shrinking from → to while
    // it is the newest stage. The first: big, almost invisible circles (the background shows through) that slowly gain
    // strength, find the poster's colours in three steps and shrink; then finer and finer ones.
    data class Stage(val start: Float, val strength: Float, val rFrom: Float, val rTo: Float)
    val stage = remember { listOf(Stage(0f, 0.2f, 1.5f, 0.95f), Stage(0.42f, 0.55f, 0.95f, 0.78f), Stage(0.62f, 0.8f, 0.72f, 0.6f), Stage(0.8f, 1f, 0.56f, 0.54f)) }
    Canvas(Modifier.fillMaxSize()) {
        val p = progress()
        for (s in stage.indices) {
            val st = stage[s]
            val next = stage.getOrNull(s + 1)
            val span = (next?.start ?: 1f) - st.start
            // From fully transparent; each stage is gone completely once the next, finer one has faded in.
            val fadeIn = if (s == 0) smooth(p / 0.42f) else smooth((p - st.start) / 0.14f)
            val fadeOut = if (next == null) 1f else 1f - smooth((p - next.start) / 0.16f)
            val a = st.strength * fadeIn * fadeOut
            if (a <= 0.003f) continue
            // The big circles find their colours in three steps (neutral → ⅓ → ⅔ → true); later ones start true.
            val shift = if (s == 0) ((p - 0.06f) / 0.1f).toInt().coerceIn(0, 3) / 3f else 1f
            val (cols, rows) = MOSAIC_LEVELS[s]
            val cw = size.width / cols; val ch = size.height / rows
            val r = minOf(cw, ch) * (st.rFrom + (st.rTo - st.rFrom) * smooth((p - st.start) / span))
            val colors = levels?.get(s)
            for (y in 0 until rows) for (x in 0 until cols) {
                val c = colors?.let { lerp(Neutral, Color(it[y * cols + x]), shift) } ?: Neutral
                drawCircle(c, r, Offset((x + 0.5f) * cw, (y + 0.5f) * ch), alpha = a)
            }
        }
    }
}

/** 0…1 eased in and out (clamped). */
private fun smooth(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
