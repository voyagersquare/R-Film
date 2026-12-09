package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.KodakTriX400
import com.voyagersquare.rfilm.film.LomoChromeMetropolis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LomoChromeMetropolisTest {

    private val metropolis = LomoChromeMetropolis.Profile
    private val phoenix = HarmanPhoenix200.Profile
    private val triX = KodakTriX400.Profile

    @Test
    fun metropolisIsRegisteredInCatalogWithFlexibleXrIsoRange() {
        assertEquals(metropolis.id, FilmCatalog.byId("lomochrome_metropolis").id)
        assertTrue(metropolis.isColor)
        assertEquals(listOf(100, 200, 400), metropolis.allowedIsoOptions())
        // Fixed-ISO stocks remain strictly single-ISO
        assertEquals(listOf(400), triX.allowedIsoOptions())
        assertEquals(listOf(200), phoenix.allowedIsoOptions())
    }

    @Test
    fun metropolisHasDesaturatedBleachBypassPaletteWithRedOrangeRetentionAndCoolGreenShadows() {
        // Signature washed-out / desaturated look compared to vibrant Phoenix 200
        assertTrue(metropolis.saturation < 0.60f)
        assertTrue(metropolis.saturation < phoenix.saturation * 0.55f)

        // Selective preservation of red/orange details & skin tones
        assertTrue(metropolis.redOrangePreserve >= 0.70f)

        // Cool greenish-cyan veil in shadows & midtones
        assertTrue(metropolis.shadowTintG > metropolis.shadowTintR)
        assertTrue(metropolis.shadowTintB > metropolis.shadowTintR)
        assertTrue(metropolis.midtoneTintG > metropolis.midtoneTintR)

        // Steep urban contrast S-curve with deep shadows & bright expressive highlights
        assertTrue(metropolis.contrast > triX.contrast)
        val black = metropolis.evaluateToneCurve(0.0f)
        val mid = metropolis.evaluateToneCurve(0.18f)
        val hi = metropolis.evaluateToneCurve(0.95f)
        assertTrue(black < 0.025f)
        assertTrue(mid > black && hi > mid && hi <= metropolis.whitePoint)
    }

    @Test
    fun metropolisGrainScalesWithSelectedXrIsoRating() {
        val iso100 = metropolis.ratedAtIso(100)
        val iso200 = metropolis.ratedAtIso(200)
        val iso400 = metropolis.ratedAtIso(400)

        assertEquals(100, iso100.nominalIso)
        assertEquals(200, iso200.nominalIso)
        assertEquals(400, iso400.nominalIso)

        // Grain becomes progressively stronger and slightly coarser from ISO 100 -> 200 -> 400
        assertTrue(iso100.grainStrength < iso200.grainStrength)
        assertTrue(iso200.grainStrength < iso400.grainStrength)
        assertTrue(iso100.grainDensityCells > iso200.grainDensityCells)
        assertTrue(iso200.grainDensityCells > iso400.grainDensityCells)

        // Fixed-ISO films ignore ISO change attempts
        assertEquals(400, triX.ratedAtIso(100).nominalIso)
        assertEquals(200, phoenix.ratedAtIso(400).nominalIso)
    }
}
