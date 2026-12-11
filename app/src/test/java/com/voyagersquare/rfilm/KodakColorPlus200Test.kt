package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenixII200
import com.voyagersquare.rfilm.film.KodakColorPlus200
import com.voyagersquare.rfilm.film.KodakEktar100
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KodakColorPlus200Test {

    @Test
    fun profileIsRegisteredAndLockedToDxIso200() {
        val profile = FilmCatalog.byId("kodak_colorplus_200")
        assertEquals("kodak_colorplus_200", profile.id)
        assertEquals("CPLUS 200", profile.code)
        assertEquals("KODAK COLORPLUS 200", profile.displayName)
        assertEquals("COLORPLUS200", profile.fileTag)
        assertTrue(profile.isColor)
        assertEquals(200, profile.nominalIso)
        assertEquals(listOf(200), profile.allowedIsoOptions())
        assertEquals(10, FilmCatalog.all.size)
    }

    @Test
    fun dyeMatrixRowsAreNormalizedToUnity() {
        val m = KodakColorPlus200.Profile.colorMatrix
        assertEquals(9, m.size)
        for (row in 0..2) {
            val sum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2]
            assertEquals("Row $row must preserve neutral greys", 1.0f, sum, 0.001f)
        }
    }

    @Test
    fun colorPlusModelsWarmGoldenYellowsJuicyRedsMutedBluesAndSubtleGreenishShadows() {
        val cp = KodakColorPlus200.Profile
        val phx2 = HarmanPhoenixII200.Profile

        // Warm golden-butter yellows & creamy vintage warm print highlights
        assertTrue(cp.warmYellowShift >= 0.25f)
        assertTrue(cp.paperTintR > cp.paperTintG)
        assertTrue(cp.paperTintG > cp.paperTintB)

        // Juicy warm reds vs softened, muted vintage blues (unlike Phoenix II's electric cobalt blues)
        assertTrue(cp.channelGammaR < 1.0f)
        assertTrue(cp.channelGammaB > phx2.channelGammaB)
        assertTrue(cp.colorMatrix[8] < 1.0f)
        assertTrue(cp.cyanSkyBias > phx2.cyanSkyBias)

        // Subtle greenish-warm tint in dark shadows measured across 15 reference scans
        assertTrue(cp.shadowTintG > cp.shadowTintR)
        assertTrue(cp.shadowTintG > cp.shadowTintB)
    }

    @Test
    fun colorPlusHasFineMediumIso200GrainAndForgivingContrast() {
        val cp = KodakColorPlus200.Profile
        val phx2 = HarmanPhoenixII200.Profile
        val ektar = KodakEktar100.Profile

        // Finer than Phoenix II, more classic 35mm texture than ultra-fine Ektar 100
        assertTrue(cp.grainDensityCells > phx2.grainDensityCells)
        assertTrue(cp.grainStrength < phx2.grainStrength)
        assertTrue(cp.grainStrength > ektar.grainStrength)

        // Gentle-to-moderate vintage contrast with forgiving highlight latitude
        assertTrue(cp.contrast < phx2.contrast)
        assertTrue(cp.shoulderRollOff > phx2.shoulderRollOff)
    }
}
