package com.voyagersquare.rfilm.film

import com.voyagersquare.rfilm.camera.AnalogStops
import java.nio.ByteBuffer
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Full-Sensor Average (18% Middle Gray / Zone V) 16-bit linear Bayer RAW exposure calibrator.
 *
 * Why this is needed on modern smartphone RAW sensors (e.g. Xiaomi 17T Pro Light Fusion 950):
 * - Smartphone camera AE intentionally underexposes linear RAW by ~0.5 to 1.2 EV (varying with
 *   scene dynamic range) so the ISP can apply dynamic range compression (DRC) and tone mapping
 *   to the YUV live viewfinder and JPEG output.
 * - Without baseline/full-sensor RAW calibration, linear RAW_SENSOR photos come out ~0.8-1.1 EV
 *   darker than the live viewfinder at EV 0.0 and vary inconsistently across lighting conditions.
 *
 * Behavior:
 * - In AUTO mode: measures uniform full-sensor log-luminance across 100% of the active frame
 *   (equal weight for every sample across the whole sensor), aligns the frame average to standard
 *   photographic 18% middle gray (Zone V = 0.18 linear) shifted by the gentle EV compensation,
 *   and applies a highlight safety guard (96th percentile) + physical headroom bounds [0.70, 2.50].
 * - In MANUAL mode: applies a fixed DNG-style baseline gain (1.55x / +0.63 EV) without scene
 *   auto-leveling so manual shutter speed changes remain strictly linear and optical.
 */
object RawExposureCalibrator {

    /** Standard photographic Zone V (18% linear mid-grey). */
    const val TARGET_ZONE_V_LINEAR: Float = 0.18f

    /** Fixed DNG-style BaselineExposure gain for MANUAL mode (+0.63 EV). */
    const val MANUAL_RAW_BASELINE_GAIN: Float = 1.55f

    /** Physical bounds for AUTO RAW DRC headroom compensation (-0.51 EV to +1.32 EV). */
    const val MIN_AUTO_GAIN: Float = 0.70f
    const val MAX_AUTO_GAIN: Float = 2.50f

    private const val SAMPLE_COLS = 48
    private const val SAMPLE_ROWS = 36

    data class MeteringStats(
        val fullSensorLogMean: Float,
        val percentile96Linear: Float,
        val sampleCount: Int
    )

    fun calibrateRawExposureGain(
        rawPixels: ByteBuffer,
        width: Int,
        height: Int,
        cfaPattern: Int,
        blackLevel: FloatArray,
        whiteLevel: Float,
        wbGains: FloatArray,
        postRawBoost: Float,
        digitalZoomRatio: Float = 1.0f,
        isManualExposure: Boolean = false,
        evCompensation: Float = 0.0f
    ): Float {
        if (isManualExposure) {
            return MANUAL_RAW_BASELINE_GAIN
        }
        val stats = measureFullSensorRaw(
            rawPixels = rawPixels,
            width = width,
            height = height,
            cfaPattern = cfaPattern,
            blackLevel = blackLevel,
            whiteLevel = whiteLevel,
            wbGains = wbGains,
            postRawBoost = postRawBoost,
            digitalZoomRatio = digitalZoomRatio
        )
        return computeAutoGainFromStats(stats, evCompensation)
    }

    fun computeAutoGainFromStats(stats: MeteringStats, evCompensation: Float): Float {
        if (stats.sampleCount <= 0 || stats.fullSensorLogMean <= 0.0001f) {
            return MANUAL_RAW_BASELINE_GAIN
        }

        val effectiveEv = AnalogStops.effectiveExposureEv(evCompensation)
        val targetLinear = TARGET_ZONE_V_LINEAR * 2.0.pow(effectiveEv.toDouble()).toFloat()
        val desiredGain = targetLinear / stats.fullSensorLogMean.coerceAtLeast(0.012f)

        // Highlight guard: protects sky/specular detail at EV <= 0 while still allowing intentional
        // high-key brightening when the user slides EV into positive stops (e.g. snow/white wall).
        val highlightCeiling = 1.18f * 2.0.pow(max(0.0, effectiveEv * 0.65)).toFloat()
        val maxSafeHighlightGain = if (stats.percentile96Linear > 0.05f) {
            (highlightCeiling / stats.percentile96Linear).coerceAtLeast(MIN_AUTO_GAIN)
        } else {
            MAX_AUTO_GAIN
        }

        // Allow soft blending near the highlight cap so backlit subjects still get lifted cleanly
        // into the film's analog shoulder roll-off without clipping flat scenes.
        val guardedGain = if (desiredGain > maxSafeHighlightGain) {
            maxSafeHighlightGain + (desiredGain - maxSafeHighlightGain) * 0.25f
        } else {
            desiredGain
        }

        return guardedGain.coerceIn(MIN_AUTO_GAIN, MAX_AUTO_GAIN)
    }

    fun measureFullSensorRaw(
        rawPixels: ByteBuffer,
        width: Int,
        height: Int,
        cfaPattern: Int,
        blackLevel: FloatArray,
        whiteLevel: Float,
        wbGains: FloatArray,
        postRawBoost: Float,
        digitalZoomRatio: Float = 1.0f
    ): MeteringStats {
        if (width < 4 || height < 4 || rawPixels.capacity() < width * height * 2) {
            return MeteringStats(TARGET_ZONE_V_LINEAR, 0.5f, 0)
        }

        val zoom = digitalZoomRatio.coerceAtLeast(1.0f)
        val cropW = (width / zoom).roundToInt().coerceIn(4, width)
        val cropH = (height / zoom).roundToInt().coerceIn(4, height)
        val startX = ((width - cropW) / 2) and 0x7FFFFFFE // Align to even Bayer boundary
        val startY = ((height - cropH) / 2) and 0x7FFFFFFE
        val endX = (startX + cropW - 2).coerceAtLeast(startX)
        val endY = (startY + cropH - 2).coerceAtLeast(startY)

        val b0 = blackLevel.getOrElse(0) { 0f }
        val b1 = blackLevel.getOrElse(1) { 0f }
        val b2 = blackLevel.getOrElse(2) { 0f }
        val b3 = blackLevel.getOrElse(3) { 0f }
        val d0 = (whiteLevel - b0).coerceAtLeast(1f)
        val d1 = (whiteLevel - b1).coerceAtLeast(1f)
        val d2 = (whiteLevel - b2).coerceAtLeast(1f)
        val d3 = (whiteLevel - b3).coerceAtLeast(1f)

        val wbR = wbGains.getOrElse(0) { 1f } * postRawBoost
        val wbG = wbGains.getOrElse(1) { 1f } * postRawBoost
        val wbB = wbGains.getOrElse(2) { 1f } * postRawBoost

        val samples = FloatArray(SAMPLE_COLS * SAMPLE_ROWS)
        var count = 0
        var weightedLogSum = 0.0
        var weightTotal = 0.0

        val savedPos = rawPixels.position()
        try {
            val shortBuf = rawPixels.duplicate().order(rawPixels.order()).apply { position(0) }.asShortBuffer()
            val spanX = (endX - startX).coerceAtLeast(2)
            val spanY = (endY - startY).coerceAtLeast(2)

            for (row in 0 until SAMPLE_ROWS) {
                val v = (row + 0.5f) / SAMPLE_ROWS.toFloat()
                val py = (startY + (v * spanY).toInt()) and 0x7FFFFFFE
                val row0 = py * width
                val row1 = (py + 1) * width
                val dy = (v - 0.5f) * 2.0f

                for (col in 0 until SAMPLE_COLS) {
                    val u = (col + 0.5f) / SAMPLE_COLS.toFloat()
                    val px = (startX + (u * spanX).toInt()) and 0x7FFFFFFE

                    val s00 = ((shortBuf.get(row0 + px).toInt() and 0xFFFF) - b0).coerceAtLeast(0f) / d0
                    val s01 = ((shortBuf.get(row0 + px + 1).toInt() and 0xFFFF) - b1).coerceAtLeast(0f) / d1
                    val s10 = ((shortBuf.get(row1 + px).toInt() and 0xFFFF) - b2).coerceAtLeast(0f) / d2
                    val s11 = ((shortBuf.get(row1 + px + 1).toInt() and 0xFFFF) - b3).coerceAtLeast(0f) / d3

                    // Map 2x2 Bayer quad according to CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT
                    val r: Float
                    val g: Float
                    val b: Float
                    when (cfaPattern) {
                        0 -> { // RGGB
                            r = s00; g = 0.5f * (s01 + s10); b = s11
                        }
                        1 -> { // GRBG
                            r = s01; g = 0.5f * (s00 + s11); b = s10
                        }
                        2 -> { // GBRG
                            r = s10; g = 0.5f * (s00 + s11); b = s01
                        }
                        else -> { // BGGR (3)
                            r = s11; g = 0.5f * (s01 + s10); b = s00
                        }
                    }

                    val lum = (r * wbR * 0.2126f + g * wbG * 0.7152f + b * wbB * 0.0722f)
                        .coerceAtLeast(0.0f)

                    // Uniform full-sensor averaging (every zone across 100% of frame weighted equally)
                    weightedLogSum += ln(max(lum.toDouble(), 0.0025))
                    weightTotal += 1.0
                    samples[count++] = lum
                }
            }
        } finally {
            rawPixels.position(savedPos)
        }

        if (count == 0 || weightTotal <= 0.0) {
            return MeteringStats(TARGET_ZONE_V_LINEAR, 0.5f, 0)
        }

        val logMean = exp(weightedLogSum / weightTotal).toFloat()
        samples.sort(0, count)
        val p96Index = ((count - 1) * 0.96f).roundToInt().coerceIn(0, count - 1)
        return MeteringStats(
            fullSensorLogMean = logMean,
            percentile96Linear = samples[p96Index],
            sampleCount = count
        )
    }
}
