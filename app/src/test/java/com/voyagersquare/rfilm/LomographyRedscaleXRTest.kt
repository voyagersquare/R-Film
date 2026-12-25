package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.LomographyRedscaleXR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LomographyRedscaleXRTest {

    @Test
    fun profileIsRegisteredWithXrIsoRange50To200() {
        val profile = FilmCatalog.byId(LomographyRedscaleXR.ID)
        assertEquals(LomographyRedscaleXR.ID, profile.id)
        assertEquals("REDSCALE", profile.code)
        assertEquals("LOMO REDSCALE XR", profile.displayName)
        assertEquals("REDSCALEXR", profile.fileTag)
        assertTrue(profile.isColor)
        assertEquals(100, profile.nominalIso)
        assertEquals(listOf(50, 100, 200), profile.allowedIsoOptions())
        assertEquals(19, FilmCatalog.all.size)
    }

    @Test
    fun higherIso200ProducesStrongerRedOrangeShiftAndCoarserHeavierGrain() {
        val iso50 = LomographyRedscaleXR.Profile.ratedAtIso(50)
        val iso100 = LomographyRedscaleXR.Profile.ratedAtIso(100)
        val iso200 = LomographyRedscaleXR.Profile.ratedAtIso(200)

        // Heavier, coarser grain as ISO rises from 50 -> 100 -> 200
        assertTrue(iso200.grainStrength > iso100.grainStrength)
        assertTrue(iso100.grainStrength > iso50.grainStrength)
        assertTrue(iso200.grainDensityCells < iso100.grainDensityCells)
        assertTrue(iso100.grainDensityCells < iso50.grainDensityCells)

        // Stronger red-orange dominance & suppressed blue layer at ISO 200
        assertTrue(iso200.colorMatrix[0] > iso100.colorMatrix[0])
        assertTrue(iso200.colorMatrix[8] < iso100.colorMatrix[8])
        assertTrue(iso200.paperTintB < iso100.paperTintB)
        assertTrue(iso200.shadowTintR > iso200.shadowTintB)
        assertTrue(iso200.bloomStrength > iso50.bloomStrength)
    }

    @Test
    fun lowerIso50OpensDetailAndRevealsCoolTealBlueShadowAndSkyBreakthrough() {
        val iso50 = LomographyRedscaleXR.Profile.ratedAtIso(50)
        val iso200 = LomographyRedscaleXR.Profile.ratedAtIso(200)

        // Cooler turquoise/blue-green shadow breakthrough & stronger blue transmission at ISO 50
        assertTrue(iso50.shadowTintB > iso50.shadowTintG)
        assertTrue(iso50.shadowTintG > iso50.shadowTintR)
        assertTrue(iso50.colorMatrix[8] > iso200.colorMatrix[8] * 4f)
        assertTrue(iso50.cyanSkyBias > iso200.cyanSkyBias)

        // Brighter, wider highlight/shadow latitude at ISO 50
        assertTrue(iso50.exposureScale > iso200.exposureScale)
        assertTrue(iso50.shoulderRollOff > iso200.shoulderRollOff)
        assertTrue(iso50.contrast < iso200.contrast)
    }

    @Test
    fun redscaleIso100And200DeliverDeepScarletCrimsonWithoutYellowWashout() {
        val iso100 = LomographyRedscaleXR.Profile.ratedAtIso(100)
        val iso200 = LomographyRedscaleXR.Profile.ratedAtIso(200)

        // Green & blue layers stay strongly suppressed so skies glow molten orange-red rather than pale yellow
        assertTrue(iso100.paperTintG < 0.80f)
        assertTrue(iso100.paperTintB < 0.28f)
        assertTrue(iso200.paperTintG < iso100.paperTintG)
        assertTrue(iso200.channelGammaG > 1.30f)
        assertTrue(iso100.channelGammaG > 1.20f)
        // Red row sum vastly exceeds green row sum on both ISO 100 & ISO 200
        val rSum100 = iso100.colorMatrix[0] + iso100.colorMatrix[1] + iso100.colorMatrix[2]
        val gSum100 = iso100.colorMatrix[3] + iso100.colorMatrix[4] + iso100.colorMatrix[5]
        assertTrue("Expected R/G linear sensitivity ratio > 2.4, got ${rSum100 / gSum100}", rSum100 / gSum100 > 2.4f)
    }
}
