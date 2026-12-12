package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.LomographyPeacockXPro200
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LomographyPeacockXPro200Test {

    @Test
    fun profileIsRegisteredAndLockedToIso200() {
        val profile = FilmCatalog.byId("lomography_peacock_xpro_200")
        assertEquals("lomography_peacock_xpro_200", profile.id)
        assertEquals("PEACOCK", profile.code)
        assertEquals("LOMO PEACOCK X-PRO 200", profile.displayName)
        assertEquals("PEACOCK200", profile.fileTag)
        assertTrue(profile.isColor)
        assertEquals(200, profile.nominalIso)
        assertEquals(listOf(200), profile.allowedIsoOptions())
        assertEquals(11, FilmCatalog.all.size)
    }

    @Test
    fun dyeMatrixRowsAreNormalizedToUnity() {
        val m = LomographyPeacockXPro200.Profile.colorMatrix
        assertEquals(9, m.size)
        for (row in 0..2) {
            val sum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2]
            assertEquals("Row $row must preserve neutral balance", 1.0f, sum, 0.001f)
        }
    }

    @Test
    fun peacock110FormatHasCoarserHeavierChromaticGrainThan35mmStocks() {
        val peacock = LomographyPeacockXPro200.Profile
        val phoenix35mm = HarmanPhoenix200.Profile

        // 110 pocket negative enlargement produces larger crystals & bolder chromatic grain than 35mm
        assertTrue(peacock.grainDensityCells < phoenix35mm.grainDensityCells)
        assertTrue(peacock.grainStrength > phoenix35mm.grainStrength)
        assertTrue(peacock.grainClumpMix > phoenix35mm.grainClumpMix)
        assertTrue(peacock.colorGrainChroma > phoenix35mm.colorGrainChroma)
    }

    @Test
    fun peacockModelsElectricTurquoiseSkiesEmeraldShadowsAndSteepXProContrast() {
        val peacock = LomographyPeacockXPro200.Profile

        assertTrue(peacock.cyanSkyBias >= 0.40f)
        assertTrue(peacock.shadowTintG > peacock.shadowTintB)
        assertTrue(peacock.shadowTintB > peacock.shadowTintR)
        assertTrue(peacock.contrast >= 1.48f)
        assertTrue(peacock.saturation >= 1.30f)
    }
}
