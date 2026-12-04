/*
 * ZENORA — GPL-3.0
 * Parametric-EQ interchange follows the AutoEQ / Metrolist equalizer profile
 * format. The biquad evaluation is a clean-room implementation of the RBJ
 * audio-EQ cookbook. See NOTICE.md.
 */
package com.zenora.music.data.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

enum class AutoEqFilterType { PEAKING, LOW_SHELF, HIGH_SHELF, UNSUPPORTED }

data class AutoEqFilter(
    val type: AutoEqFilterType,
    val frequencyHz: Double,
    val gainDb: Double,
    val q: Double
)

/**
 * A device-independent parametric profile, usually produced by AutoEQ.
 *
 * Android's `Equalizer` only exposes fixed bands, so [gainAt] evaluates the
 * combined biquad response at whatever centre frequency the phone reports.
 * The preamp is folded into every band because the platform effect has no
 * global preamp control; this keeps the shape and avoids adding gain.
 */
data class AutoEqProfile(
    val name: String,
    val preampDb: Double,
    val filters: List<AutoEqFilter>
) {

    fun gainAt(frequencyHz: Double): Double {
        if (frequencyHz <= 0.0) return preampDb
        val filterGain = filters.sumOf { filter ->
            if (filter.type == AutoEqFilterType.UNSUPPORTED) 0.0
            else biquadResponseDb(filter, frequencyHz)
        }
        return preampDb + filterGain
    }

    companion object {
        private val PREAMP = Regex("""^\s*preamp\s*:\s*(-?\d+(?:\.\d+)?)\s*db""", RegexOption.IGNORE_CASE)
        private val FILTER = Regex(
            """^\s*filter\s+\d+\s*:\s*on\s+(\w+)\s+fc\s+(-?\d+(?:\.\d+)?)\s*hz\s+gain\s+(-?\d+(?:\.\d+)?)\s*db(?:\s+q\s+(-?\d+(?:\.\d+)?))?""",
            RegexOption.IGNORE_CASE
        )

        fun parse(text: String, fallbackName: String): AutoEqProfile {
            var preamp = 0.0
            val filters = mutableListOf<AutoEqFilter>()
            text.lineSequence().forEach { line ->
                PREAMP.find(line)?.let { match ->
                    preamp = match.groupValues[1].toDoubleOrNull() ?: preamp
                    return@forEach
                }
                val match = FILTER.find(line) ?: return@forEach
                val type = when (match.groupValues[1].uppercase()) {
                    "PK", "PEAK", "PEAKING" -> AutoEqFilterType.PEAKING
                    "LS", "LSC", "LOWSHELF" -> AutoEqFilterType.LOW_SHELF
                    "HS", "HSC", "HIGHSHELF" -> AutoEqFilterType.HIGH_SHELF
                    else -> AutoEqFilterType.UNSUPPORTED
                }
                val frequency = match.groupValues[2].toDoubleOrNull() ?: return@forEach
                val gain = match.groupValues[3].toDoubleOrNull() ?: return@forEach
                val q = match.groupValues[4].toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.707
                filters += AutoEqFilter(type, frequency, gain, q)
            }
            return AutoEqProfile(
                name = fallbackName.ifBlank { "AutoEQ profile" },
                preampDb = preamp.coerceIn(-60.0, 24.0),
                filters = filters.take(64)
            )
        }

        /** Smallest sensible profile; used to reject arbitrary text files. */
        fun isUsable(profile: AutoEqProfile): Boolean =
            profile.filters.any { it.type != AutoEqFilterType.UNSUPPORTED }
    }
}

private const val SAMPLE_RATE = 48_000.0

/**
 * Magnitude response in dB of one RBJ biquad at [frequencyHz]. Shelves use a
 * slope of 1 (the common AutoEQ `LSC`/`HSC` behaviour); Q is honoured for
 * peaking filters.
 */
internal fun biquadResponseDb(filter: AutoEqFilter, frequencyHz: Double): Double {
    val f0 = filter.frequencyHz.coerceIn(1.0, SAMPLE_RATE / 2.0 - 1.0)
    val w0 = 2.0 * PI * f0 / SAMPLE_RATE
    val cosW0 = cos(w0)
    val sinW0 = sin(w0)
    val a = Math.pow(10.0, filter.gainDb / 40.0)

    var b0: Double
    var b1: Double
    var b2: Double
    var a0: Double
    var a1: Double
    var a2: Double

    when (filter.type) {
        AutoEqFilterType.PEAKING -> {
            val alpha = sinW0 / (2.0 * filter.q.coerceAtLeast(0.01))
            b0 = 1.0 + alpha * a
            b1 = -2.0 * cosW0
            b2 = 1.0 - alpha * a
            a0 = 1.0 + alpha / a
            a1 = -2.0 * cosW0
            a2 = 1.0 - alpha / a
        }
        AutoEqFilterType.LOW_SHELF -> {
            val alpha = sinW0 / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
        }
        AutoEqFilterType.HIGH_SHELF -> {
            val alpha = sinW0 / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
        }
        AutoEqFilterType.UNSUPPORTED -> return 0.0
    }

    val w = 2.0 * PI * frequencyHz.coerceIn(1.0, SAMPLE_RATE / 2.0 - 1.0) / SAMPLE_RATE
    val cosW = cos(w)
    val sinW = sin(w)
    val cos2W = cos(2.0 * w)
    val sin2W = sin(2.0 * w)

    val numRe = b0 + b1 * cosW + b2 * cos2W
    val numIm = -(b1 * sinW + b2 * sin2W)
    val denRe = a0 + a1 * cosW + a2 * cos2W
    val denIm = -(a1 * sinW + a2 * sin2W)
    val numerator = numRe * numRe + numIm * numIm
    val denominator = denRe * denRe + denIm * denIm
    if (denominator <= 0.0) return 0.0
    val magnitude = sqrt(numerator / denominator)
    if (magnitude <= 0.0) return -120.0
    return 20.0 * log10(magnitude)
}
