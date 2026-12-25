package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.FujichromeVelvia50
import com.voyagersquare.rfilm.film.KodakEktar100
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FujichromeVelvia50Test {

    private val velvia = FujichromeVelvia50.Profile
    private val ektar = KodakEktar100.Profile

    @Test
    fun velvia50IsRegisteredAsFixedIso50ColorReversalSlideStock() {
        assertEquals(19, FilmCatalog.all.size)
        assertEquals(velvia.id, FilmCatalog.byId(FujichromeVelvia50.ID).id)
        assertEquals("VELVIA 50", velvia.code)
        assertEquals("FUJICHROME VELVIA 50", velvia.displayName)
        assertEquals("VELVIA50", velvia.fileTag)
        assertTrue(velvia.isColor)
        assertEquals(50, velvia.nominalIso)
        assertEquals(listOf(50), velvia.allowedIsoOptions())
        // Fixed ISO 50 box-speed lock ignores other ISO requests
        assertEquals(50, velvia.ratedAtIso(400).nominalIso)
    }

    @Test
    fun velvia50HasNarrowerSlideLatitudeDeeperDmaxHigherSaturationAndFinerRms9GrainThanEktar100() {
        // E-6 reversal slide has tighter ~5-stop latitude: steeper contrast, deeper Dmax blacks, faster highlight snap
        assertTrue(velvia.contrast > ektar.contrast)
        assertTrue(velvia.toeStrength > ektar.toeStrength)
        assertTrue(velvia.blackFloor < ektar.blackFloor)
        assertTrue(velvia.shoulderRollOff < ektar.shoulderRollOff)

        // World-class saturation & ultra-fine RMS 9 transparency grain + 160 lp/mm resolving acutance
        assertTrue(velvia.saturation > ektar.saturation)
        assertTrue(velvia.grainStrength < ektar.grainStrength)
        assertTrue(velvia.grainDensityCells > ektar.grainDensityCells)
        assertTrue(velvia.acutance > ektar.acutance)
        assertTrue(velvia.bloomStrength < ektar.bloomStrength)
    }

    @Test
    fun velvia50DyeMatrixPreservesNeutralGraysWhileDeliveringCrispSlideCurve() {
        // Each row of the inter-image dye matrix must sum to 1.00 for fine neutral gray reproduction
        for (row in 0..2) {
            val rowSum = velvia.colorMatrix[row * 3] +
                velvia.colorMatrix[row * 3 + 1] +
                velvia.colorMatrix[row * 3 + 2]
            assertEquals("Dye matrix row $row must sum to 1.0 for neutral grays", 1.0f, rowSum, 0.001f)
        }

        // Slide tone curve: deep Dmax black, sculpted midtones, rapid highlight clip
        assertEquals(velvia.blackFloor, velvia.evaluateToneCurve(0.0f), 0.001f)
        val deepShadow = velvia.evaluateToneCurve(0.03f)
        val midGrey = velvia.evaluateToneCurve(0.18f)
        val brightHighlight = velvia.evaluateToneCurve(0.82f)
        assertTrue("Expected deep slide shadow (< 0.12), got $deepShadow", deepShadow < 0.12f)
        assertTrue("Expected balanced mid-tone (0.42..0.52), got $midGrey", midGrey in 0.42f..0.52f)
        assertTrue("Expected crisp slide highlight clip (> 0.97), got $brightHighlight", brightHighlight > 0.97f)
    }

    @Test
    fun velvia50ExifMetadataRecordsFilmNameAndIso50InPureAscii() {
        val tags = FilmExifMetadata.buildFilmTags(
            profile = velvia,
            equivalent35mm = 23,
            aperture = 1.67f,
            fromRaw = true,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("FUJICHROME VELVIA 50 (ISO 50)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("FUJICHROME VELVIA 50"))
    }
}
