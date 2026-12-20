package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.KodakColorPlus200
import com.voyagersquare.rfilm.film.KodakEktachromeE100VS
import com.voyagersquare.rfilm.film.KodakEktar100
import com.voyagersquare.rfilm.film.KodakPortra800
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KodakPortra800Test {

    private val portra800 = KodakPortra800.Profile
    private val colorPlus200 = KodakColorPlus200.Profile
    private val ektar100 = KodakEktar100.Profile
    private val e100vs = KodakEktachromeE100VS.Profile

    @Test
    fun portra800IsRegisteredAsFixedIso800ProfessionalColorNegative() {
        assertEquals(16, FilmCatalog.all.size)
        assertEquals(portra800.id, FilmCatalog.byId(KodakPortra800.ID).id)
        assertEquals("PORTRA 800", portra800.code)
        assertEquals("KODAK PORTRA 800", portra800.displayName)
        assertEquals("PORTRA800", portra800.fileTag)
        assertTrue(portra800.isColor)
        assertEquals(800, portra800.nominalIso)
        assertEquals(listOf(800), portra800.allowedIsoOptions())
        assertEquals(800, portra800.ratedAtIso(200).nominalIso)
    }

    @Test
    fun portra800HasLowerContrastSofterWarmerShadowsWiderShoulderAndCoarserIso800TGrain() {
        // Lower contrast & gentler saturation than Ektar 100 / ColorPlus 200 / E100VS
        assertTrue(portra800.contrast < colorPlus200.contrast)
        assertTrue(portra800.contrast < ektar100.contrast)
        assertTrue(portra800.contrast < e100vs.contrast)
        assertTrue(portra800.saturation < colorPlus200.saturation)
        assertTrue(portra800.saturation < ektar100.saturation)

        // Softer, more open shadows & silkier highlight roll-off than Ektar 100
        assertTrue(portra800.toeStrength < ektar100.toeStrength)
        assertTrue(portra800.blackFloor > ektar100.blackFloor)
        assertTrue(portra800.shoulderRollOff > ektar100.shoulderRollOff)
        assertTrue(portra800.evaluateToneCurve(0.02f) > ektar100.evaluateToneCurve(0.02f))

        // Warm shadow undertone (R > G > B)
        assertTrue(portra800.shadowTintR > portra800.shadowTintG)
        assertTrue(portra800.shadowTintG > portra800.shadowTintB)

        // ISO 800 T-GRAIN (PGI 48): clearly more pronounced than ISO 100 Ektar & ISO 200 ColorPlus
        assertTrue(portra800.grainStrength > colorPlus200.grainStrength)
        assertTrue(portra800.grainStrength > ektar100.grainStrength)
        assertTrue(portra800.grainDensityCells < colorPlus200.grainDensityCells)
        assertTrue(portra800.colorGrainChroma > ektar100.colorGrainChroma)
    }

    @Test
    fun portra800DyeMatrixIsRowNormalizedAndWritesCleanAsciiExif() {
        for (row in 0..2) {
            val sum = portra800.colorMatrix[row * 3] +
                portra800.colorMatrix[row * 3 + 1] +
                portra800.colorMatrix[row * 3 + 2]
            assertEquals("Portra 800 dye matrix row $row must sum to 1.0", 1.0f, sum, 0.001f)
        }

        val midGrey = portra800.evaluateToneCurve(0.18f)
        val brightHighlight = portra800.evaluateToneCurve(0.80f)
        assertTrue("Expected open portrait midtone (0.48..0.56), got $midGrey", midGrey in 0.48f..0.56f)
        assertTrue("Expected silky unclipped highlight (< 0.975), got $brightHighlight", brightHighlight < 0.975f)

        val tags = FilmExifMetadata.buildFilmTags(
            profile = portra800,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("KODAK PORTRA 800 (ISO 800)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("KODAK PORTRA 800"))
    }
}
