package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.camera.AnalogStops
import com.voyagersquare.rfilm.film.RawColorScience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ExposureAndColorScienceTest {

    @Test
    fun shutterAndEvFormattersMatchAnalogNotation() {
        assertEquals("1/4000", AnalogStops.formatShutter(250_000L))
        assertEquals("1/250", AnalogStops.formatShutter(4_000_000L))
        assertEquals("1/60", AnalogStops.formatShutter(16_666_667L))
        assertEquals("1\"", AnalogStops.formatShutter(1_000_000_000L))

        assertEquals("0.0", AnalogStops.formatEv(0.0f))
        assertEquals("+1.0", AnalogStops.formatEv(1.0f))
        assertEquals("-0.7", AnalogStops.formatEv(-0.67f))
    }

    @Test
    fun relativeEvLightMeterComputesExactStops() {
        // Same exposure -> 0 EV
        assertEquals(0.0f, AnalogStops.computeRelativeEv(400, 4_000_000L, 400, 4_000_000L), 0.01f)
        // Doubling ISO -> +1 EV
        assertEquals(1.0f, AnalogStops.computeRelativeEv(800, 4_000_000L, 400, 4_000_000L), 0.01f)
        // Halving shutter time -> -1 EV
        assertEquals(-1.0f, AnalogStops.computeRelativeEv(400, 2_000_000L, 400, 4_000_000L), 0.01f)
        // Reciprocal pair (ISO x2, shutter /2) -> 0 EV
        assertEquals(0.0f, AnalogStops.computeRelativeEv(800, 2_000_000L, 400, 4_000_000L), 0.01f)
    }

    @Test
    fun rawColorSciencePreservesNeutralWhiteAndInvertsCleanly() {
        val gains = RawColorScience.wbGainsFromNeutralPoint(0.5f, 1.0f, 0.8f)
        assertEquals(2.0f, gains[0], 0.001f)
        assertEquals(1.0f, gains[1], 0.001f)
        assertEquals(1.25f, gains[2], 0.001f)

        val inv = RawColorScience.invert3x3(RawColorScience.XYZ_D65_TO_LINEAR_SRGB)
        assertNotNull(inv)
        val prod = RawColorScience.multiply3x3(RawColorScience.XYZ_D65_TO_LINEAR_SRGB, inv!!)
        assertEquals(1.0f, prod[0], 0.001f)
        assertEquals(0.0f, prod[1], 0.001f)
        assertEquals(1.0f, prod[4], 0.001f)
        assertEquals(1.0f, prod[8], 0.001f)

        val camToSrgb = RawColorScience.buildCameraToLinearSrgb(
            forwardMatrixD50 = RawColorScience.IDENTITY_3X3,
            colorTransform = null
        )
        // Row sums must equal 1.0 so neutral white (1,1,1) maps to (1,1,1)
        assertEquals(1.0f, camToSrgb[0] + camToSrgb[1] + camToSrgb[2], 0.001f)
        assertEquals(1.0f, camToSrgb[3] + camToSrgb[4] + camToSrgb[5], 0.001f)
        assertEquals(1.0f, camToSrgb[6] + camToSrgb[7] + camToSrgb[8], 0.001f)
    }

    @Test
    fun centerCropScaleConverts4x3SensorTo35mmFrameWithoutDistortion() {
        // Portrait 3:4 (3000x4000) cropped to portrait 2:3 (0.6667): source is wider -> crop X
        val (sx, sy) = RawColorScience.computeCenterCropScale(3000, 4000, 2f / 3f)
        assertEquals(8f / 9f, sx, 0.001f)
        assertEquals(1.0f, sy, 0.001f)
    }
}
