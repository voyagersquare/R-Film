package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.FujichromeVelvia50
import com.voyagersquare.rfilm.film.KodakColorPlus200
import com.voyagersquare.rfilm.film.KodakEktachromeE100VS
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KodakEktachromeE100VSTest {

    private val e100vs = KodakEktachromeE100VS.Profile
    private val velvia50 = FujichromeVelvia50.Profile
    private val colorPlus = KodakColorPlus200.Profile

    @Test
    fun e100vsIsRegisteredAsFixedIso100VividColorReversalSlideStock() {
        assertEquals(18, FilmCatalog.all.size)
        assertEquals(e100vs.id, FilmCatalog.byId(KodakEktachromeE100VS.ID).id)
        assertEquals("E100VS", e100vs.code)
        assertEquals("KODAK EKTACHROME E100VS", e100vs.displayName)
        assertEquals("E100VS", e100vs.fileTag)
        assertTrue(e100vs.isColor)
        assertEquals(100, e100vs.nominalIso)
        assertEquals(listOf(100), e100vs.allowedIsoOptions())
        assertEquals(100, e100vs.ratedAtIso(400).nominalIso)
    }

    @Test
    fun e100vsMatchesRms11GrainWarmerRedsYellowsAndSlightlyMoreOpenSlideCurveThanVelvia50() {
        // Kodak E-163 RMS 11 vs Velvia 50 RMS 9 -> slightly more tactile T-GRAIN than Velvia 50, finer than ISO 200
        assertTrue(e100vs.grainStrength > velvia50.grainStrength)
        assertTrue(e100vs.grainDensityCells < velvia50.grainDensityCells)
        assertTrue(e100vs.grainStrength < colorPlus.grainStrength)

        // Slightly more open sunlight handling than Velvia 50 while keeping steep E-6 slide contrast & true blacks
        assertTrue(e100vs.contrast < velvia50.contrast)
        assertTrue(e100vs.contrast > colorPlus.contrast)
        assertTrue(e100vs.shoulderRollOff > velvia50.shoulderRollOff)
        assertTrue(e100vs.blackFloor < colorPlus.blackFloor)

        // Stronger warm yellow/red Kodak punch & electric cerulean sky bias vs Velvia 50's emerald/cobalt balance
        assertTrue(e100vs.warmYellowShift > velvia50.warmYellowShift)
        assertTrue(e100vs.cyanSkyBias > velvia50.cyanSkyBias)
        assertTrue(e100vs.saturation >= 1.40f)
    }

    @Test
    fun e100vsDyeMatrixPreservesNeutralGrayScaleAndWritesCleanExif() {
        for (row in 0..2) {
            val sum = e100vs.colorMatrix[row * 3] +
                e100vs.colorMatrix[row * 3 + 1] +
                e100vs.colorMatrix[row * 3 + 2]
            assertEquals("E100VS dye matrix row $row must sum to 1.0 for neutral grays", 1.0f, sum, 0.001f)
        }

        val midGrey = e100vs.evaluateToneCurve(0.18f)
        val highlight = e100vs.evaluateToneCurve(0.85f)
        assertTrue("Expected slide midtone (0.44..0.54), got $midGrey", midGrey in 0.44f..0.54f)
        assertTrue("Expected crisp slide highlight (> 0.96), got $highlight", highlight > 0.96f)

        val tags = FilmExifMetadata.buildFilmTags(
            profile = e100vs,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("KODAK EKTACHROME E100VS (ISO 100)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("KODAK EKTACHROME E100VS"))
    }
}
