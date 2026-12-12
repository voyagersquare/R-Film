package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.HarmanPhoenixII200
import com.voyagersquare.rfilm.film.KodakEktar100
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HarmanPhoenixII200Test {

    @Test
    fun profileIsRegisteredAndLockedToDxIso200() {
        val profile = FilmCatalog.byId("harman_phoenix_ii_200")
        assertEquals("harman_phoenix_ii_200", profile.id)
        assertEquals("PHX II", profile.code)
        assertEquals("HARMAN PHOENIX II", profile.displayName)
        assertEquals("PHOENIXII200", profile.fileTag)
        assertTrue(profile.isColor)
        assertEquals(200, profile.nominalIso)
        assertEquals(listOf(200), profile.allowedIsoOptions())
        assertEquals(11, FilmCatalog.all.size)
    }

    @Test
    fun dyeMatrixRowsAreNormalizedToUnity() {
        val m = HarmanPhoenixII200.Profile.colorMatrix
        assertEquals(9, m.size)
        for (row in 0..2) {
            val sum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2]
            assertEquals("Row $row must preserve neutral greys", 1.0f, sum, 0.001f)
        }
    }

    @Test
    fun phoenixIIImprovesGrainContrastAndLatitudeOverGen1WhileKeepingAnalogGrit() {
        val gen1 = HarmanPhoenix200.Profile
        val gen2 = HarmanPhoenixII200.Profile
        val ektar = KodakEktar100.Profile

        // Finer & tighter 35mm grain than Gen 1, yet clearly grittier than ultra-fine Ektar 100
        assertTrue(gen2.grainDensityCells > gen1.grainDensityCells)
        assertTrue(gen2.grainStrength < gen1.grainStrength)
        assertTrue(gen2.grainClumpMix < gen1.grainClumpMix)
        assertTrue(gen2.colorGrainChroma < gen1.colorGrainChroma)
        assertTrue(gen2.grainStrength > ektar.grainStrength * 1.8f)

        // More balanced contrast & wider highlight/shadow latitude than Gen 1
        assertTrue(gen2.contrast < gen1.contrast)
        assertTrue(gen2.shoulderRollOff > gen1.shoulderRollOff)
        assertTrue(gen2.toeStrength < gen1.toeStrength)
    }

    @Test
    fun phoenixIIExhibitsSubtleYellowAmberHalationAndCobaltPurpleMasklessSignature() {
        val gen1 = HarmanPhoenix200.Profile
        val gen2 = HarmanPhoenixII200.Profile

        // Subtle warm golden-yellow halation (higher G/R ratio & calmer intensity than Gen 1 red-orange)
        assertTrue(gen2.halationTintG > gen1.halationTintG)
        assertTrue(gen2.bloomStrength < gen1.bloomStrength)
        assertTrue(gen2.bloomStrength > 0.20f)

        // Cleaner maskless purple-base highlights & electric cobalt blues (vs Gen 1 yellow/cyan cast)
        assertTrue(gen2.paperTintB > gen1.paperTintB)
        assertTrue(gen2.cyanSkyBias < gen1.cyanSkyBias)
        assertTrue(gen2.channelGammaB < gen1.channelGammaB)
        assertTrue(gen2.shadowTintB > gen2.shadowTintR)
    }
}
