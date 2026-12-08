package com.voyagersquare.rfilm.camera

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

enum class ExposureMode {
    AUTO,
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
    val isoRange: IntRange = 100..3200,
    val exposureTimeRangeNs: LongRange = 125_000L..500_000_000L,
    val supportsManualExposure: Boolean = true
) {
    fun supportedIsoStops(): List<Int> {
        val filtered = AnalogStops.ISO_STOPS.filter { it in isoRange }
        return filtered.ifEmpty { listOf(isoRange.first, isoRange.last).distinct() }
    }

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
    val iso: Int = 400,
    val shutterNs: Long = 4_000_000L, // 1/250s
    val aeLocked: Boolean = false
)

object AnalogStops {
    val ISO_STOPS: List<Int> = listOf(50, 100, 200, 400, 800, 1600, 3200, 6400)

    /** Classic mechanical 35mm shutter speeds in nanoseconds. */
    val SHUTTER_STOPS_NS: List<Long> = listOf(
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

    fun nearestIsoStop(iso: Int, supported: List<Int>): Int {
        if (supported.isEmpty()) return iso
        return supported.minByOrNull { abs(ln(it.toDouble()) - ln(iso.coerceAtLeast(1).toDouble())) }
            ?: supported.first()
    }

    fun nearestShutterStop(shutterNs: Long, supported: List<Long>): Long {
        if (supported.isEmpty()) return shutterNs
        return supported.minByOrNull {
            abs(ln(it.toDouble()) - ln(shutterNs.coerceAtLeast(1L).toDouble()))
        } ?: supported.first()
    }

    /**
     * Computes relative EV offset of a manual (iso, shutterNs) pair against a metered baseline.
     * Positive = brighter (overexposed), Negative = darker (underexposed).
     */
    fun computeRelativeEv(
        manualIso: Int,
        manualShutterNs: Long,
        meteredIso: Int,
        meteredShutterNs: Long
    ): Float {
        if (manualIso <= 0 || manualShutterNs <= 0L || meteredIso <= 0 || meteredShutterNs <= 0L) {
            return 0f
        }
        val isoRatio = manualIso.toDouble() / meteredIso.toDouble()
        val shutterRatio = manualShutterNs.toDouble() / meteredShutterNs.toDouble()
        return (ln(isoRatio * shutterRatio) / ln(2.0)).toFloat().coerceIn(-3.0f, 3.0f)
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
