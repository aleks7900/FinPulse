package md.alexlab.finpulse.domain.engine

import kotlin.math.max
import kotlin.math.min

/**
 * Finds the brand colour of an app icon: the most prominent saturated hue.
 *
 * Works on raw ARGB pixels so it runs in plain JVM tests. White, black, grey and transparent
 * pixels are ignored, since icon backgrounds and outlines are usually neutral.
 */
object BrandColorExtractor {

    private const val HUE_BINS = 36
    private const val MIN_SATURATION = 0.25f
    private const val MIN_VALUE = 0.2f

    /** @return an opaque ARGB colour, or null when the icon has no clear colour (e.g. black and white). */
    fun dominantColor(pixels: IntArray): Int? {
        val weight = DoubleArray(HUE_BINS)
        val red = DoubleArray(HUE_BINS)
        val green = DoubleArray(HUE_BINS)
        val blue = DoubleArray(HUE_BINS)
        var opaque = 0

        for (p in pixels) {
            if ((p ushr 24) < 128) continue
            opaque++
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val hi = max(r, max(g, b))
            val lo = min(r, min(g, b))
            val value = hi / 255f
            val saturation = if (hi == 0) 0f else (hi - lo) / hi.toFloat()
            if (saturation < MIN_SATURATION || value < MIN_VALUE) continue

            val bin = (hue(r, g, b, hi, lo) / (360f / HUE_BINS)).toInt().coerceIn(0, HUE_BINS - 1)
            // Vivid, bright pixels count more than dull ones.
            val w = (saturation * value).toDouble()
            weight[bin] += w
            red[bin] += r * w
            green[bin] += g * w
            blue[bin] += b * w
        }
        if (opaque == 0) return null

        // Strongest window of three neighbouring hue bins, so a gradient isn't split in two.
        var bestCenter = -1
        var bestWeight = 0.0
        for (i in 0 until HUE_BINS) {
            val windowWeight = (-1..1).sumOf { weight[(i + it + HUE_BINS) % HUE_BINS] }
            if (windowWeight > bestWeight) {
                bestWeight = windowWeight
                bestCenter = i
            }
        }
        // Ignore a few stray coloured pixels in an otherwise neutral icon.
        if (bestCenter < 0 || bestWeight < opaque * 0.03) return null

        val bins = (-1..1).map { (bestCenter + it + HUE_BINS) % HUE_BINS }
        val r = (bins.sumOf { red[it] } / bestWeight).toInt().coerceIn(0, 255)
        val g = (bins.sumOf { green[it] } / bestWeight).toInt().coerceIn(0, 255)
        val b = (bins.sumOf { blue[it] } / bestWeight).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun hue(r: Int, g: Int, b: Int, hi: Int, lo: Int): Float {
        val delta = (hi - lo).toFloat()
        if (delta == 0f) return 0f
        val h = when (hi) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return if (h < 0f) h + 360f else h
    }
}
