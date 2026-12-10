package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.RawExposureCalibrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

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

    @Test
    fun underexposedIndoorRawAtEvZeroIsCalibratedToZoneV() {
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

        // Gain lifts 0.10 linear straight onto 0.18 linear Zone V (~1.8x)
        assertEquals(1.80f, gain, 0.08f)
        assertEquals(0, rawBuf.position())
    }

    @Test
    fun evSliderStopsProduceMonotonicCalibratedBrightnessWithoutDarkZeroOrWildPlus() {
        // Simulate hardware AE already shifting sensor exposure by -0.67 / 0.0 / +0.67 stops
        val rawMinus = buildUniformRggbBuffer(96, 72, linearVal = 0.063f) // 0.10 * 2^-0.67
        val rawZero = buildUniformRggbBuffer(96, 72, linearVal = 0.100f)
        val rawPlus = buildUniformRggbBuffer(96, 72, linearVal = 0.159f) // 0.10 * 2^+0.67

        val black = floatArrayOf(64f, 64f, 64f, 64f)
        val wb = floatArrayOf(1f, 1f, 1f)

        val gainMinus = RawExposureCalibrator.calibrateRawExposureGain(
            rawMinus, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = -0.67f
        )
        val gainZero = RawExposureCalibrator.calibrateRawExposureGain(
            rawZero, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = 0.0f
        )
        val gainPlus = RawExposureCalibrator.calibrateRawExposureGain(
            rawPlus, 96, 72, 0, black, 1023f, wb, 1f, isManualExposure = false, evCompensation = 0.67f
        )

        val finalMinus = 0.063f * gainMinus
        val finalZero = 0.100f * gainZero
        val finalPlus = 0.159f * gainPlus

        assertEquals(0.113f, finalMinus, 0.015f) // Clean -0.67 EV moody exposure (not pitch black)
        assertEquals(0.180f, finalZero, 0.015f)  // Spot-on Zone V at EV 0.0
        assertEquals(0.286f, finalPlus, 0.025f)  // Clean +0.67 EV bright exposure (not blown out)
        assertTrue(finalMinus < finalZero && finalZero < finalPlus)
    }

    @Test
    fun backlitHighContrastSceneLiftsShadowsWhileGuardingHighlights() {
        val stats = RawExposureCalibrator.MeteringStats(
            centerWeightedLogMean = 0.075f,
            percentile96Linear = 0.62f,
            sampleCount = 1728
        )
        val gain = RawExposureCalibrator.computeAutoGainFromStats(stats, evCompensation = 0.0f)

        // Lifts dark center strongly (> 1.85x) while keeping sky p96 smoothly inside shoulder (< 1.35)
        assertTrue("Expected meaningful shadow lift, got $gain", gain > 1.85f)
        assertTrue("Expected highlight protection, got p96=${0.62f * gain}", 0.62f * gain < 1.35f)
    }

    @Test
    fun darkNightSceneRemainsBoundedAndManualModeUsesFixedBaseline() {
        val nightStats = RawExposureCalibrator.MeteringStats(
            centerWeightedLogMean = 0.015f,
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
