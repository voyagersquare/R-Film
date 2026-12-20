package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.AgfaVista200
import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.KodakEktar100
import com.voyagersquare.rfilm.film.SantaColor100
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SantaColor100Test {

    private val santa = SantaColor100.Profile
    private val ektar = KodakEktar100.Profile
    private val vista = AgfaVista200.Profile

    @Test
    fun santacolor100IsRegisteredAsFixedIso100AerialColorNegative() {
        assertEquals(16, FilmCatalog.all.size)
        assertEquals(santa.id, FilmCatalog.byId(SantaColor100.ID).id)
        assertEquals("SANTA 100", santa.code)
        assertEquals("SANTACOLOR 100", santa.displayName)
        assertEquals("SANTACOLOR100", santa.fileTag)
        assertTrue(santa.isColor)
        assertEquals(100, santa.nominalIso)
        assertEquals(listOf(100), santa.allowedIsoOptions())
        assertEquals(100, santa.ratedAtIso(400).nominalIso)
    }

    @Test
    fun santacolorHasLongerContrastCurveLowerSaturationThanEktarAndFinerGrainThanIso200Stocks() {
        // Official SantaColor 100 spec: less saturated & longer contrast curve than Kodak Ektar 100
        assertTrue(santa.saturation < ektar.saturation)
        assertTrue(santa.contrast < ektar.contrast)
        assertTrue(santa.shoulderRollOff > ektar.shoulderRollOff)

        // Elevated red sensitivity & clear-base warm halation glow vs Ektar's tight neutral anti-halation
        assertTrue(santa.channelGammaR < ektar.channelGammaR)
        assertTrue(santa.bloomStrength > ektar.bloomStrength)
        assertTrue(santa.halationTintR > santa.halationTintB)

        // Very fine aerial-mapping grain: significantly finer than ISO 200 consumer stocks
        assertTrue(santa.grainStrength < vista.grainStrength)
        assertTrue(santa.grainDensityCells > vista.grainDensityCells)
    }

    @Test
    fun santacolorToneCurveAndExifMetadataAreCalibrated() {
        val midGrey = santa.evaluateToneCurve(0.18f)
        val highlight = santa.evaluateToneCurve(0.90f)
        assertTrue("Expected open midtone (0.46..0.58), got $midGrey", midGrey in 0.46f..0.58f)
        assertTrue(highlight > midGrey && highlight <= santa.whitePoint)

        val tags = FilmExifMetadata.buildFilmTags(
            profile = santa,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("SANTACOLOR 100 (ISO 100)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("SANTACOLOR 100"))
    }
}
