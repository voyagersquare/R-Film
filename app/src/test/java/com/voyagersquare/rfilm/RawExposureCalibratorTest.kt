package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.camera.AnalogStops
import com.voyagersquare.rfilm.camera.CameraCapabilities
import com.voyagersquare.rfilm.film.RawExposureCalibrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

class RawExposureCalibratorTest {

    private fun buildUniformRggbBuffer(
        width: Int,
        height: Int,
        linearVal: Float,
        black: Int = 64,
        white: Int = 1023
    ): ByteBuffer {
        val rawValue = (black + linearVal * (white - black)).toInt().coerceIn(0, white).toShort()
        val buf = ByteBuffer.allocateDirect(width * height * 2).order(ByteOrder.nativeOrder())
        val sb = buf.asShortBuffer()
        for (i in 0 until width * height) {
            sb.put(rawValue)
        }
        buf.position(0)
        return buf
    }

    private fun buildSplitRggbBuffer(
        width: Int,
        height: Int,
        centerLinear: Float,
        outerLinear: Float,
        black: Int = 64,
        white: Int = 1023
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(width * height * 2).order(ByteOrder.nativeOrder())
        val sb = buf.asShortBuffer()
        for (y in 0 until height) {
            val inCenterY = y in (height / 4) until (3 * height / 4)
            for (x in 0 until width) {
                val inCenterX = x in (width / 4) until (3 * width / 4)
                val lin = if (inCenterX && inCenterY) centerLinear else outerLinear
                val rawValue = (black + lin * (white - black)).toInt().coerceIn(0, white).toShort()
                sb.put(rawValue)
            }
        }
        buf.position(0)
        return buf
    }

    @Test
    fun underexposedIndoorRawAtEvZeroIsCalibratedTo18PercentMiddleGray() {
        // Typical Xiaomi smartphone RAW underexposed to ~0.10 linear (due to ISP DRC headroom)
        val rawBuf = buildUniformRggbBuffer(96, 72, linearVal = 0.10f)
        val gain = RawExposureCalibrator.calibrateRawExposureGain(
            rawPixels = rawBuf,
            width = 96,
            height = 72,
            cfaPattern = 0,
            blackLevel = floatArrayOf(64f, 64f, 64f, 64f),
            whiteLevel = 1023f,
            wbGains = floatArrayOf(1f, 1f, 1f),
            postRawBoost = 1f,
            isManualExposure = false,
            evCompensation = 0.0f
        )

        // Gain lifts 0.10 linear straight onto 0.18 linear Zone V (18% middle gray -> ~1.8x)
        assertEquals(1.80f, gain, 0.08f)
        assertEquals(0, rawBuf.position())
    }

    @Test
    fun fullSensorMeteringWeightsCenterAndEdgesEqually() {
        // Center box is 25% of total area; edges are 75%.
        // Pure full-sensor uniform weighting yields logMean = center^0.25 * outer^0.75.
        val darkCenterBuf = buildSplitRggbBuffer(96, 72, centerLinear = 0.05f, outerLinear = 0.40f)
        val stats = RawExposureCalibrator.measureFullSensorRaw(
            rawPixels = darkCenterBuf,
            width = 96,
            height = 72,
            cfaPattern = 0,
            blackLevel = floatArrayOf(64f, 64f, 64f, 64f),
            whiteLevel = 1023f,
            wbGains = floatArrayOf(1f, 1f, 1f),
            postRawBoost = 1f
        )
        val expectedUniformLogMean = (0.05.pow(0.25) * 0.40.pow(0.75)).toFloat() // ~0.238
        assertEquals(expectedUniformLogMean, stats.fullSensorLogMean, 0.02f)
    }

    @Test
    fun gentleEvStepsAreGradualAndAvoidAbruptJumps() {
        assertEquals(21, AnalogStops.EV_COMP_STOPS.size)
        assertEquals(0.0f, AnalogStops.EV_COMP_STOPS[10], 0.001f)
        assertEquals(0.2f, AnalogStops.EV_COMP_STOPS[11], 0.001f)
        assertEquals(-0.2f, AnalogStops.EV_COMP_STOPS[9], 0.001f)

        val black = floatArrayOf(64f, 64f, 64f, 64f)
        val wb = floatArrayOf(1f, 1f, 1f)
        val rawZero = buildUniformRggbBuffer(96, 72, linearVal = 0.100f)

        val gainZero = RawExposureCalibrator.calibrateRawExposureGain(
            rawZero, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = 0.0f
        )
        val gainSmallPlus = RawExposureCalibrator.calibrateRawExposureGain(
            rawZero, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = 0.2f
        )
        val gainPlusOne = RawExposureCalibrator.calibrateRawExposureGain(
            rawZero, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = 1.0f
        )
        val gainMinusOne = RawExposureCalibrator.calibrateRawExposureGain(
            rawZero, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = -1.0f
        )

        val ratioZeroToSmallPlus = gainSmallPlus / gainZero
        // 0.0 -> +0.2 user EV = +0.12 effective EV -> ~1.087x (gentle < 10% brightness step, never an abrupt jump)
        assertTrue("Expected gentle +0.2 EV step (1.06..1.11), got $ratioZeroToSmallPlus", ratioZeroToSmallPlus in 1.06f..1.11f)
        assertTrue(gainMinusOne < gainZero && gainZero < gainSmallPlus && gainSmallPlus < gainPlusOne)

        // Verify hybrid hardware + sub-step EV split accuracy across both 1/3 EV and 1/6 EV Camera2 HALs
        val capsThird = CameraCapabilities(minEvSteps = -6, maxEvSteps = 6, evStepSize = 1f / 3f)
        val capsSixth = CameraCapabilities(minEvSteps = -12, maxEvSteps = 12, evStepSize = 1f / 6f)
        for (ev in AnalogStops.EV_COMP_STOPS) {
            val expectedEff = AnalogStops.effectiveExposureEv(ev)
            val s3 = capsThird.splitGentleEv(ev)
            val s6 = capsSixth.splitGentleEv(ev)
            assertEquals(expectedEff, s3.hardwareSteps * capsThird.evStepSize + s3.residualEv, 0.001f)
            assertEquals(expectedEff, s6.hardwareSteps * capsSixth.evStepSize + s6.residualEv, 0.001f)
        }
    }

    @Test
    fun backlitHighContrastSceneLiftsShadowsWhileGuardingHighlights() {
        val stats = RawExposureCalibrator.MeteringStats(
            fullSensorLogMean = 0.075f,
            percentile96Linear = 0.62f,
            sampleCount = 1728
        )
        val gain = RawExposureCalibrator.computeAutoGainFromStats(stats, evCompensation = 0.0f)

        // Lifts dark frame strongly (> 1.85x) while keeping sky p96 smoothly inside shoulder (< 1.35)
        assertTrue("Expected meaningful shadow lift, got $gain", gain > 1.85f)
        assertTrue("Expected highlight protection, got p96=${0.62f * gain}", 0.62f * gain < 1.35f)
    }

    @Test
    fun darkNightSceneRemainsBoundedAndManualModeUsesFixedBaseline() {
        val nightStats = RawExposureCalibrator.MeteringStats(
            fullSensorLogMean = 0.015f,
            percentile96Linear = 0.04f,
            sampleCount = 1728
        )
        val nightGain = RawExposureCalibrator.computeAutoGainFromStats(nightStats, evCompensation = 0.0f)
        assertEquals(RawExposureCalibrator.MAX_AUTO_GAIN, nightGain, 0.001f)

        val rawBuf = buildUniformRggbBuffer(64, 64, linearVal = 0.05f)
        val manualGain = RawExposureCalibrator.calibrateRawExposureGain(
            rawBuf, 64, 64, 0, floatArrayOf(64f, 64f, 64f, 64f), 1023f,
            floatArrayOf(1f, 1f, 1f), 1f, isManualExposure = true, evCompensation = 1.0f
        )
        assertEquals(RawExposureCalibrator.MANUAL_RAW_BASELINE_GAIN, manualGain, 0.001f)
    }
}
