package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.KodakColorPlus200
import com.voyagersquare.rfilm.film.KodakPortra800
import com.voyagersquare.rfilm.film.Lucky400
import com.voyagersquare.rfilm.film.LuckyC200
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Lucky400Test {

    private val lucky400 = Lucky400.Profile
    private val lucky200 = LuckyC200.Profile
    private val colorPlus = KodakColorPlus200.Profile
    private val portra800 = KodakPortra800.Profile

    @Test
    fun lucky400IsRegisteredAsFixedIso400ColorNegativeStock() {
        assertEquals(19, FilmCatalog.all.size)
        assertEquals(lucky400.id, FilmCatalog.byId(Lucky400.ID).id)
        assertEquals("LUCKY 400", lucky400.code)
        assertEquals("LUCKY 400", lucky400.displayName)
        assertEquals("LUCKY400", lucky400.fileTag)
        assertTrue(lucky400.isColor)
        assertEquals(400, lucky400.nominalIso)
        assertEquals(listOf(400), lucky400.allowedIsoOptions())
        assertEquals(400, lucky400.ratedAtIso(200).nominalIso)
    }

    @Test
    fun lucky400HasLiftedCobaltNavyShadowsWarmGoldenMidtonesHigherContrastAndCoarserGrainThanLuckyC200() {
        // Noticeably warmer/yellower daylight palette & higher contrast than Lucky C200
        assertTrue(lucky400.warmYellowShift > lucky200.warmYellowShift)
        assertTrue(lucky400.contrast > lucky200.contrast)
        assertTrue(lucky400.contrast > portra800.contrast)
        assertTrue(lucky400.saturation > lucky200.saturation)

        // Visibly lifted, non-black cobalt-navy / slate-indigo shadow floor (B >> G > R)
        assertTrue(lucky400.blackFloor > lucky200.blackFloor)
        assertTrue(lucky400.blackFloor >= 0.04f)
        assertTrue(lucky400.shadowTintB > lucky400.shadowTintG)
        assertTrue(lucky400.shadowTintG > lucky400.shadowTintR)
        assertTrue(lucky400.shadowTintB > lucky200.shadowTintB)

        // Warm golden-amber midtones & highlights preserved despite cool blue shadow floor
        assertTrue(lucky400.midtoneTintR > lucky400.midtoneTintB)
        assertTrue(lucky400.paperTintR > lucky400.paperTintB)

        // Coarser ISO 400 consumer grain than Lucky C200 & ColorPlus 200
        assertTrue(lucky400.grainStrength > lucky200.grainStrength)
        assertTrue(lucky400.grainStrength > colorPlus.grainStrength)
        assertTrue(lucky400.grainDensityCells < lucky200.grainDensityCells)
        assertTrue(lucky400.colorGrainChroma > lucky200.colorGrainChroma)
    }

    @Test
    fun lucky400DyeMatrixIsRowNormalizedAndWritesCleanAsciiExif() {
        for (row in 0..2) {
            val sum = lucky400.colorMatrix[row * 3] +
                lucky400.colorMatrix[row * 3 + 1] +
                lucky400.colorMatrix[row * 3 + 2]
            assertEquals("Lucky 400 dye matrix row $row must sum to 1.0", 1.0f, sum, 0.001f)
        }

        val midGrey = lucky400.evaluateToneCurve(0.18f)
        val highlight = lucky400.evaluateToneCurve(0.85f)
        assertTrue("Expected lively midtone (0.48..0.58), got $midGrey", midGrey in 0.48f..0.58f)
        assertTrue("Expected bright high-contrast highlight (> 0.96), got $highlight", highlight > 0.96f)

        val tags = FilmExifMetadata.buildFilmTags(
            profile = lucky400,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("LUCKY 400 (ISO 400)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("LUCKY 400"))
    }
}
