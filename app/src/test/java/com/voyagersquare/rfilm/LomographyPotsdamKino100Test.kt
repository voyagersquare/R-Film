package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.KodakTriX400
import com.voyagersquare.rfilm.film.LomographyPotsdamKino100
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LomographyPotsdamKino100Test {

    private val potsdam = LomographyPotsdamKino100.Profile
    private val triX = KodakTriX400.Profile

    @Test
    fun potsdamIsRegisteredAsFixedIso100MonochromeCineStock() {
        assertEquals(potsdam.id, FilmCatalog.byId("lomography_potsdam_kino_100").id)
        assertFalse(potsdam.isColor)
        assertEquals(100, potsdam.nominalIso)
        assertEquals(listOf(100), potsdam.allowedIsoOptions())
        // Strict ISO 100 lock ignores variable ISO attempts
        assertEquals(100, potsdam.ratedAtIso(400).nominalIso)
    }

    @Test
    fun potsdamHasFinerGrainStrongerContrastDeeperDmaxAndHigherAcutanceThanTriX400() {
        // ORWO UN54 RMS 12 vs Tri-X 400 RMS 17 -> finer, tighter, less clumpy grain
        assertTrue(potsdam.grainStrength < triX.grainStrength)
        assertTrue(potsdam.grainDensityCells > triX.grainDensityCells)
        assertTrue(potsdam.grainClumpMix < triX.grainClumpMix)

        // Stronger cinema contrast, deeper Dmax blacks, wider highlight shoulder & higher MTF acutance
        assertTrue(potsdam.contrast > triX.contrast)
        assertTrue(potsdam.blackFloor < triX.blackFloor)
        assertTrue(potsdam.shoulderRollOff > triX.shoulderRollOff)
        assertTrue(potsdam.acutance > triX.acutance)
    }

    @Test
    fun potsdamSpectralBalanceAndToneCurveProduceZoneVMidtones() {
        val spectralSum = potsdam.spectralRed + potsdam.spectralGreen + potsdam.spectralBlue
        assertEquals(1.0f, spectralSum, 0.0001f)
        // Deeper sunlit blue skies and smoother luminous skin tones than Tri-X 400
        assertTrue(potsdam.spectralBlue < triX.spectralBlue)
        assertTrue(potsdam.spectralRed > triX.spectralRed)

        val black = potsdam.evaluateToneCurve(0.0f)
        val midGrey = potsdam.evaluateToneCurve(0.18f)
        val highlight = potsdam.evaluateToneCurve(0.95f)
        assertEquals(potsdam.blackFloor, black, 0.002f)
        assertTrue("Expected Zone V mid-grey near 0.45..0.56, got $midGrey", midGrey in 0.45f..0.56f)
        assertTrue(highlight > midGrey && highlight <= potsdam.whitePoint)
    }
}
