package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.KodakTriX400
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HarmanPhoenix200Test {

    private val phoenix = HarmanPhoenix200.Profile
    private val triX = KodakTriX400.Profile

    @Test
    fun catalogContainsTriX400Phoenix200AndMetropolis() {
        assertEquals(3, FilmCatalog.all.size)
        assertEquals(triX.id, FilmCatalog.byId(triX.id).id)
        assertEquals(phoenix.id, FilmCatalog.byId(phoenix.id).id)
        assertEquals(triX.id, FilmCatalog.byId("unknown").id)
    }

    @Test
    fun phoenixHasSteeperSlideLikeContrastAndCoarserChromaticGrainThanTriX() {
        assertTrue(phoenix.isColor)
        assertEquals(200, phoenix.nominalIso)
        // High experimental contrast (no orange mask / DIR couplers)
        assertTrue(phoenix.contrast > triX.contrast)
        // Stronger, coarser 35mm chromatic dye-cloud grain
        assertTrue(phoenix.grainStrength > triX.grainStrength)
        assertTrue(phoenix.grainDensityCells < triX.grainDensityCells)
        assertTrue(phoenix.colorGrainChroma > 0.25f)
    }

    @Test
    fun phoenixModelsRedOrangeHalationOliveShadowsAndWarmIvoryHighlights() {
        // Red-orange halation (lack of anti-halation layer)
        assertTrue(phoenix.bloomStrength > triX.bloomStrength * 2f)
        assertTrue(phoenix.halationTintR > phoenix.halationTintG)
        assertTrue(phoenix.halationTintG > phoenix.halationTintB)

        // Subtle olive-green shadow cast measured from reference scans
        assertTrue(phoenix.shadowTintG > phoenix.shadowTintR)
        assertTrue(phoenix.shadowTintR > phoenix.shadowTintB)

        // Warm creamy-ivory highlight print tint
        assertTrue(phoenix.paperTintR > phoenix.paperTintG)
        assertTrue(phoenix.paperTintG > phoenix.paperTintB)

        // Monotonic tone curve with deep blacks & glowing highlights
        val black = phoenix.evaluateToneCurve(0.0f)
        val mid = phoenix.evaluateToneCurve(0.18f)
        val hi = phoenix.evaluateToneCurve(0.95f)
        assertTrue(black < 0.02f)
        assertTrue(mid > black && hi > mid && hi <= phoenix.whitePoint)
    }
}
