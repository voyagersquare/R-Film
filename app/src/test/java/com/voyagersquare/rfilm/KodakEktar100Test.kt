package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.KodakEktar100
import com.voyagersquare.rfilm.film.LomoChromeMetropolis
import com.voyagersquare.rfilm.film.LomographyPotsdamKino100
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KodakEktar100Test {

    private val ektar = KodakEktar100.Profile
    private val phoenix = HarmanPhoenix200.Profile
    private val metropolis = LomoChromeMetropolis.Profile
    private val potsdam = LomographyPotsdamKino100.Profile

    @Test
    fun ektarIsRegisteredAsFixedIso100ColorNegative() {
        assertEquals(ektar.id, FilmCatalog.byId("kodak_ektar_100").id)
        assertTrue(ektar.isColor)
        assertEquals(100, ektar.nominalIso)
        assertEquals(listOf(100), ektar.allowedIsoOptions())
        assertEquals(100, ektar.ratedAtIso(400).nominalIso)
    }

    @Test
    fun ektarHasFinestTGrainAndHighestAcutanceAndSaturationInCatalog() {
        // World's finest grain color negative (PGI 25): finer & subtler than every other film
        assertTrue(ektar.grainStrength < potsdam.grainStrength)
        assertTrue(ektar.grainStrength < phoenix.grainStrength)
        assertTrue(ektar.grainDensityCells > potsdam.grainDensityCells)
        assertTrue(ektar.grainDensityCells > phoenix.grainDensityCells)
        assertTrue(ektar.grainClumpMix < phoenix.grainClumpMix)
        assertTrue(ektar.colorGrainChroma < phoenix.colorGrainChroma)

        // Highest DIR-coupler sharpness & ultra-vivid saturation
        assertTrue(ektar.acutance > phoenix.acutance)
        assertTrue(ektar.acutance > metropolis.acutance)
        assertTrue(ektar.saturation > phoenix.saturation)
        assertTrue(ektar.bloomStrength < phoenix.bloomStrength * 0.3f)
    }

    @Test
    fun ektarDyeMatrixPreservesNeutralGreysAndToneCurveHitsZoneV() {
        val m = ektar.colorMatrix
        for (row in 0 until 3) {
            val rowSum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2]
            assertEquals(1.0f, rowSum, 0.001f)
        }

        // Cool slate-blue shadow bias + vibrant turquoise-cyan sky boost
        assertTrue(ektar.shadowTintB > ektar.shadowTintR)
        assertTrue(ektar.cyanSkyBias >= 0.20f)

        val black = ektar.evaluateToneCurve(0.0f)
        val midGrey = ektar.evaluateToneCurve(0.18f)
        val highlight = ektar.evaluateToneCurve(0.95f)
        assertEquals(ektar.blackFloor, black, 0.002f)
        assertTrue("Expected Zone V mid-grey near 0.45..0.56, got $midGrey", midGrey in 0.45f..0.56f)
        assertTrue(highlight > midGrey && highlight <= ektar.whitePoint)
    }
}
