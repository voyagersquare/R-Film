package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.AgfaVista200
import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.KodakEktar100
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgfaVista200Test {

    private val vista = AgfaVista200.Profile
    private val ektar = KodakEktar100.Profile
    private val phoenix = HarmanPhoenix200.Profile

    @Test
    fun vistaIsRegisteredAsFixedIso200ColorNegative() {
        assertEquals(vista.id, FilmCatalog.byId("agfa_vista_200").id)
        assertTrue(vista.isColor)
        assertEquals(200, vista.nominalIso)
        assertEquals(listOf(200), vista.allowedIsoOptions())
        assertEquals(200, vista.ratedAtIso(400).nominalIso)
    }

    @Test
    fun vistaHasGentlerContrastWiderLatitudeAndUniformIso200GrainBetweenEktarAndPhoenix() {
        // Soft-to-moderate forgiving contrast & >9-stop wide highlight shoulder
        assertTrue(vista.contrast < ektar.contrast)
        assertTrue(vista.contrast < phoenix.contrast)
        assertTrue(vista.shoulderRollOff > ektar.shoulderRollOff)
        assertTrue(vista.shoulderRollOff > phoenix.shoulderRollOff)

        // New Super Uniform Fine Grain sits cleanly between ultra-fine Ektar 100 and coarse Phoenix 200
        assertTrue(vista.grainStrength > ektar.grainStrength)
        assertTrue(vista.grainStrength < phoenix.grainStrength)
        assertTrue(vista.grainDensityCells < ektar.grainDensityCells)
        assertTrue(vista.grainDensityCells > phoenix.grainDensityCells)
    }

    @Test
    fun vistaDyeMatrixIsRowNormalizedWithWarmHighlightRollOffAndZoneVMidtones() {
        val m = vista.colorMatrix
        for (row in 0 until 3) {
            val rowSum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2]
            assertEquals(1.0f, rowSum, 0.001f)
        }

        // Warm creamy highlight tint & saturated yet forgiving color response
        assertTrue(vista.paperTintR > vista.paperTintB)
        assertTrue(vista.saturation > 1.10f && vista.saturation < ektar.saturation)

        val black = vista.evaluateToneCurve(0.0f)
        val midGrey = vista.evaluateToneCurve(0.18f)
        val highlight = vista.evaluateToneCurve(0.95f)
        assertEquals(vista.blackFloor, black, 0.002f)
        assertTrue("Expected Zone V mid-grey near 0.48..0.58, got $midGrey", midGrey in 0.48f..0.58f)
        assertTrue(highlight > midGrey && highlight <= vista.whitePoint)
    }
}
