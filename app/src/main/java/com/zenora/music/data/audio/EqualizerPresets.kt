package com.zenora.music.data.audio

import kotlin.math.abs

/** One anchor on a preset's frequency response curve. */
data class EqAnchor(val frequencyHz: Int, val gainDb: Float)

data class EqualizerPreset(
    val name: String,
    val curve: List<EqAnchor>
)

/**
 * Frequency-response presets, adapted from the intent of Metrolist's
 * `EqualizerProfiles` (GPL-3.0) but expressed as anchor points instead of a
 * fixed band count.
 *
 * Android exposes a different number of bands per device (often 5, sometimes
 * 10). The anchors are therefore interpolated onto whatever centre
 * frequencies the live `Equalizer` reports, so the same preset sounds similar
 * on every phone without assuming a band layout.
 */
object EqualizerPresets {

    val all: List<EqualizerPreset> = listOf(
        preset(
            "Flat",
            60 to 0f, 230 to 0f, 910 to 0f, 3_600 to 0f, 14_000 to 0f
        ),
        preset(
            "Bass boost",
            60 to 6f, 230 to 4f, 910 to 0f, 3_600 to -1f, 14_000 to -2f
        ),
        preset(
            "Vocal",
            60 to -2f, 230 to 0f, 910 to 3f, 3_600 to 4f, 14_000 to 1f
        ),
        preset(
            "Rock",
            60 to 4f, 230 to 2f, 910 to -1f, 3_600 to 2f, 14_000 to 4f
        ),
        preset(
            "Pop",
            60 to 1f, 230 to 2f, 910 to 3f, 3_600 to 2f, 14_000 to 1f
        ),
        preset(
            "Jazz",
            60 to 3f, 230 to 1f, 910 to 1f, 3_600 to 2f, 14_000 to 3f
        ),
        preset(
            "Classical",
            60 to 3f, 230 to 2f, 910 to 0f, 3_600 to 1f, 14_000 to 3f
        ),
        preset(
            "Electronic",
            60 to 5f, 230 to 3f, 910 to 0f, 3_600 to 2f, 14_000 to 5f
        ),
        preset(
            "Acoustic",
            60 to 2f, 230 to 2f, 910 to 2f, 3_600 to 3f, 14_000 to 2f
        ),
        preset(
            "Podcast",
            60 to -4f, 230 to -1f, 910 to 3f, 3_600 to 4f, 14_000 to 1f
        )
    )

    fun byName(name: String): EqualizerPreset? =
        all.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /**
     * Gain in millibels for [frequencyHz], clamped to the device range.
     * Frequencies outside the anchors use the nearest endpoint.
     */
    fun levelFor(
        preset: EqualizerPreset,
        frequencyHz: Int,
        minLevel: Short,
        maxLevel: Short
    ): Short {
        val gainDb = interpolate(preset.curve, frequencyHz)
        val millibels = (gainDb * 100f).toInt()
        return millibels.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
    }

    private fun interpolate(curve: List<EqAnchor>, frequencyHz: Int): Float {
        if (curve.isEmpty()) return 0f
        val sorted = curve.sortedBy { it.frequencyHz }
        if (frequencyHz <= sorted.first().frequencyHz) return sorted.first().gainDb
        if (frequencyHz >= sorted.last().frequencyHz) return sorted.last().gainDb
        for (index in 0 until sorted.lastIndex) {
            val left = sorted[index]
            val right = sorted[index + 1]
            if (frequencyHz in left.frequencyHz..right.frequencyHz) {
                val span = (right.frequencyHz - left.frequencyHz).coerceAtLeast(1)
                val ratio = (frequencyHz - left.frequencyHz).toFloat() / span
                return left.gainDb + (right.gainDb - left.gainDb) * ratio
            }
        }
        return sorted.minByOrNull { abs(it.frequencyHz - frequencyHz) }?.gainDb ?: 0f
    }

    private fun preset(name: String, vararg anchors: Pair<Int, Float>) = EqualizerPreset(
        name = name,
        curve = anchors.map { EqAnchor(it.first, it.second) }
    )
}
