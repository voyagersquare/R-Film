package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.camera.AnalogStops
import com.voyagersquare.rfilm.film.RawColorScience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExposureAndColorScienceTest {

    @Test
    fun shutterAndEvFormattersMatchAnalogNotation() {
        assertEquals("1/16000", AnalogStops.formatShutter(62_500L))
        assertEquals("1/4000", AnalogStops.formatShutter(250_000L))
        assertEquals("1/250", AnalogStops.formatShutter(4_000_000L))
        assertEquals("1/60", AnalogStops.formatShutter(16_666_667L))
        assertEquals("1\"", AnalogStops.formatShutter(1_000_000_000L))

        assertEquals("0.0", AnalogStops.formatEv(0.0f))
        assertEquals("+1.0", AnalogStops.formatEv(1.0f))
        assertEquals("-0.7", AnalogStops.formatEv(-0.67f))
    }

    @Test
    fun filmLockedExposureStrictlyRespectsTriX400AndPhoenix200IsoLimits() {
        val isoRange = 50..6400
        val shutterRange = 25_000L..1_000_000_000L

        // Overcast daylight: sensor metered ISO 50 @ 1/125s (8ms) -> product = 400_000_000
        val overcastProduct = 50.0 * 8_000_000.0
        val (triXIso, triXShutter) = AnalogStops.computeFilmLockedExposure(
            meteredExposureProduct = overcastProduct,
            filmMaxIso = 400,
            isoRange = isoRange,
            shutterRangeNs = shutterRange
        )
        assertEquals(400, triXIso)
        assertEquals(1_000_000L, triXShutter) // 1/1000s at ISO 400

        val (phxIso, phxShutter) = AnalogStops.computeFilmLockedExposure(
            meteredExposureProduct = overcastProduct,
            filmMaxIso = 200,
            isoRange = isoRange,
            shutterRangeNs = shutterRange
        )
        assertEquals(200, phxIso)
        assertEquals(2_000_000L, phxShutter) // 1/500s at ISO 200

        // Dim indoor scene (sensor would have wanted ISO 1600 @ 1/30s): ISO MUST NOT exceed film speed!
        val dimProduct = 1600.0 * 33_333_333.0
        val (dimPhxIso, dimPhxShutter) = AnalogStops.computeFilmLockedExposure(
            meteredExposureProduct = dimProduct,
            filmMaxIso = 200,
            isoRange = isoRange,
            shutterRangeNs = shutterRange
        )
        assertEquals(200, dimPhxIso)
        assertTrue(dimPhxShutter > 200_000_000L) // Longer shutter instead of boosting ISO above 200

        // Extreme blinding sun hitting minimum shutter -> steps ISO down below filmMaxIso to save highlights
        val extremeSunProduct = 100.0 * 25_000.0
        val (sunIso, sunShutter) = AnalogStops.computeFilmLockedExposure(
            meteredExposureProduct = extremeSunProduct,
            filmMaxIso = 400,
            isoRange = isoRange,
            shutterRangeNs = shutterRange
        )
        assertTrue(sunIso <= 400)
        assertEquals(100, sunIso)
        assertEquals(25_000L, sunShutter)
    }

    @Test
    fun relativeEvLightMeterComputesExactStops() {
        val baseline = 400.0 * 4_000_000.0
        // Same exposure -> 0 EV
        assertEquals(0.0f, AnalogStops.computeRelativeEv(400, 4_000_000L, baseline), 0.01f)
        // Doubling shutter time -> +1 EV
        assertEquals(1.0f, AnalogStops.computeRelativeEv(400, 8_000_000L, baseline), 0.01f)
        // Halving shutter time -> -1 EV
        assertEquals(-1.0f, AnalogStops.computeRelativeEv(400, 2_000_000L, baseline), 0.01f)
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
        assertEquals(1.0f, camToSrgb[0] + camToSrgb[1] + camToSrgb[2], 0.001f)
        assertEquals(1.0f, camToSrgb[3] + camToSrgb[4] + camToSrgb[5], 0.001f)
        assertEquals(1.0f, camToSrgb[6] + camToSrgb[7] + camToSrgb[8], 0.001f)
    }

    @Test
    fun centerCropScaleConverts4x3SensorTo35mmFrameWithoutDistortion() {
        val (sx, sy) = RawColorScience.computeCenterCropScale(3000, 4000, 2f / 3f)
        assertEquals(8f / 9f, sx, 0.001f)
        assertEquals(1.0f, sy, 0.001f)
    }
}
