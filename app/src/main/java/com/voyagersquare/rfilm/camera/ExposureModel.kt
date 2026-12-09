package com.voyagersquare.rfilm.camera

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

enum class ExposureMode {
    /** Analog Film-ISO Priority (Auto Shutter Speed using Center-Weighted metering + EV Comp). */
    AUTO,
    /** Analog Full Manual (Fixed Film ISO + Manual Shutter Speed + Center-Weighted Light Meter). */
    MANUAL
}

enum class FrameAspect(val label: String, val ratioPortrait: Float, val ratioLandscape: Float) {
    /** Classic 35mm film frame (36x24mm -> 2:3 in portrait, 3:2 in landscape). */
    CLASSIC_35MM("3:2", 2f / 3f, 3f / 2f),
    /** Native smartphone sensor frame (3:4 in portrait, 4:3 in landscape). */
    SENSOR_4_3("4:3", 3f / 4f, 4f / 3f)
}

data class CameraCapabilities(
    val minEvSteps: Int = -6,
    val maxEvSteps: Int = 6,
    val evStepSize: Float = 1f / 3f,
    val isoRange: IntRange = 50..3200,
    val exposureTimeRangeNs: LongRange = 50_000L..500_000_000L,
    val supportsManualExposure: Boolean = true
) {
    fun supportedShutterStopsNs(): List<Long> {
        val filtered = AnalogStops.SHUTTER_STOPS_NS.filter { it in exposureTimeRangeNs }
        return filtered.ifEmpty { listOf(exposureTimeRangeNs.first, exposureTimeRangeNs.last).distinct() }
    }

    fun evToSteps(ev: Float): Int {
        if (evStepSize <= 0f) return 0
        return (ev / evStepSize).roundToInt().coerceIn(minEvSteps, maxEvSteps)
    }

    fun stepsToEv(steps: Int): Float = steps * evStepSize
}

data class LiveTelemetry(
    /** Effective ISO (capped at the loaded film's box ISO, e.g. 400 for Tri-X, 200 for Phoenix). */
    val iso: Int = 400,
    /** Effective shutter speed matching the film-locked ISO. */
    val shutterNs: Long = 4_000_000L,
    /** Raw sensor-metered product (ISO * shutterNs * postRawBoost/100) for exact manual light meter. */
    val meteredExposureProduct: Double = 400.0 * 4_000_000.0,
    val aeLocked: Boolean = false
)

object AnalogStops {
    /**
     * Classic mechanical 35mm shutter speeds plus fast electronic shutter stops
     * (1/8000, 1/16000) needed for fixed ISO 200/400 on bright f/1.67 smartphone lenses.
     */
    val SHUTTER_STOPS_NS: List<Long> = listOf(
        62_500L,        // 1/16000
        125_000L,       // 1/8000
        250_000L,       // 1/4000
        500_000L,       // 1/2000
        1_000_000L,     // 1/1000
        2_000_000L,     // 1/500
        4_000_000L,     // 1/250
        8_000_000L,     // 1/125
        16_666_667L,    // 1/60
        33_333_333L,    // 1/30
        66_666_667L,    // 1/15
        125_000_000L,   // 1/8
        250_000_000L,   // 1/4
        500_000_000L,   // 1/2
        1_000_000_000L  // 1"
    )

    val EV_COMP_STOPS: List<Float> = listOf(
        -2.0f, -1.67f, -1.33f, -1.0f, -0.67f, -0.33f,
        0.0f,
        0.33f, 0.67f, 1.0f, 1.33f, 1.67f, 2.0f
    )

    /**
     * Converts a Center-Weighted metered exposure product (ISO * shutterNs * postRawBoostFactor)
     * into a strictly film-locked (iso, shutterNs) pair:
     * - ISO is locked to the loaded film's nominal box speed (e.g. 400 for Tri-X, 200 for Phoenix)
     *   and NEVER exceeds filmMaxIso.
     * - Only if extreme sunlight hits the sensor's fastest possible shutter does ISO step below
     *   filmMaxIso to prevent clipped highlights.
     */
    fun computeFilmLockedExposure(
        meteredExposureProduct: Double,
        filmMaxIso: Int,
        isoRange: IntRange,
        shutterRangeNs: LongRange,
        maxAutoShutterNs: Long = 500_000_000L
    ): Pair<Int, Long> {
        val targetIso = filmMaxIso.coerceIn(isoRange)
        val safeProduct = meteredExposureProduct.coerceAtLeast(1.0)
        val minShutter = shutterRangeNs.first.coerceAtLeast(1L)
        val maxShutter = minOf(shutterRangeNs.last, maxAutoShutterNs).coerceAtLeast(minShutter)

        val idealShutterNs = (safeProduct / targetIso.toDouble()).toLong()
        if (idealShutterNs < minShutter) {
            val reducedIso = (safeProduct / minShutter.toDouble())
                .roundToInt()
                .coerceIn(isoRange.first, targetIso)
            return reducedIso to minShutter
        }
        return targetIso to idealShutterNs.coerceIn(minShutter, maxShutter)
    }

    fun nearestShutterStop(shutterNs: Long, supported: List<Long>): Long {
        if (supported.isEmpty()) return shutterNs
        return supported.minByOrNull {
            abs(ln(it.toDouble()) - ln(shutterNs.coerceAtLeast(1L).toDouble()))
        } ?: supported.first()
    }

    /**
     * Computes relative EV offset of a manual (iso, shutterNs) pair against a metered exposure product.
     * Positive = brighter (overexposed), Negative = darker (underexposed).
     */
    fun computeRelativeEv(
        manualIso: Int,
        manualShutterNs: Long,
        meteredExposureProduct: Double
    ): Float {
        if (manualIso <= 0 || manualShutterNs <= 0L || meteredExposureProduct <= 0.0) {
            return 0f
        }
        val manualProduct = manualIso.toDouble() * manualShutterNs.toDouble()
        return (ln(manualProduct / meteredExposureProduct) / ln(2.0)).toFloat().coerceIn(-3.0f, 3.0f)
    }

    fun formatShutter(shutterNs: Long): String {
        if (shutterNs <= 0L) return "--"
        val seconds = shutterNs / 1_000_000_000.0
        return if (seconds >= 0.75) {
            val rounded = (seconds * 10.0).roundToInt() / 10.0
            if (rounded == rounded.toInt().toDouble()) "${rounded.toInt()}\"" else "$rounded\""
        } else {
            val denom = (1.0 / seconds).roundToInt().coerceAtLeast(1)
            "1/$denom"
        }
    }

    fun formatEv(ev: Float): String {
        val rounded = (ev * 10f).roundToInt() / 10f
        return when {
            abs(rounded) < 0.05f -> "0.0"
            rounded > 0f -> "+%.1f".format(rounded)
            else -> "%.1f".format(rounded)
        }
    }
}
