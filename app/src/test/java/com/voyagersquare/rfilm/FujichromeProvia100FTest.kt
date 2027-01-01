package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.FujichromeProvia100F
import com.voyagersquare.rfilm.film.FujichromeVelvia50
import com.voyagersquare.rfilm.film.KodakEktachromeE100VS
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FujichromeProvia100FTest {

    private val provia = FujichromeProvia100F.Profile
    private val velvia = FujichromeVelvia50.Profile
    private val e100vs = KodakEktachromeE100VS.Profile

    @Test
    fun provia100FIsRegisteredAsFixedIso100ColorReversalSlideStock() {
        assertEquals(20, FilmCatalog.all.size)
        assertEquals(provia.id, FilmCatalog.byId(FujichromeProvia100F.ID).id)
        assertEquals("PROVIA 100F", provia.code)
        assertEquals("FUJICHROME PROVIA 100F", provia.displayName)
        assertEquals("PROVIA100F", provia.fileTag)
        assertTrue(provia.isColor)
        assertEquals(100, provia.nominalIso)
        assertEquals(listOf(100), provia.allowedIsoOptions())
        // Fixed ISO 100 box-speed lock ignores other ISO requests
        assertEquals(100, provia.ratedAtIso(400).nominalIso)
    }

    @Test
    fun provia100FHasFinestRms8GrainSmootherGradationAndMoreFaithfulSaturationThanVelvia50AndE100VS() {
        // World-leading RMS 8 granularity: finer grain & higher micro-density than Velvia 50 (RMS 9) and E100VS (RMS 11)
        assertTrue("Provia 100F RMS 8 grain must be finer than Velvia 50 RMS 9", provia.grainStrength < velvia.grainStrength)
        assertTrue("Provia 100F grain density must exceed Velvia 50", provia.grainDensityCells > velvia.grainDensityCells)
        assertTrue("Provia 100F RMS 8 grain must be finer than E100VS RMS 11", provia.grainStrength < e100vs.grainStrength)

        // Smoother, more linear slide gradation & gentler highlight shoulder than Velvia 50 and E100VS
        assertTrue("Provia 100F contrast must be smoother than Velvia 50", provia.contrast < velvia.contrast)
        assertTrue("Provia 100F contrast must be smoother than E100VS", provia.contrast < e100vs.contrast)
        assertTrue("Provia 100F highlight roll-off must be smoother than Velvia 50", provia.shoulderRollOff > velvia.shoulderRollOff)

        // Faithful vivid saturation (less exaggerated than Velvia 50 / E100VS) + signature cool-neutral clarity
        assertTrue("Provia 100F saturation must be vivid (>1.10) yet calmer than Velvia 50", provia.saturation in 1.10f..1.28f)
        assertTrue(provia.saturation < velvia.saturation)
        assertTrue(provia.saturation < e100vs.saturation)
        assertTrue("Provia 100F shadows keep subtle cool blue-cyan clarity", provia.shadowTintB > provia.shadowTintR)
        assertTrue("Provia 100F high resolving power (140 lp/mm) acutance", provia.acutance >= 0.30f)
    }

    @Test
    fun provia100FDyeMatrixIsRowNormalizedAndToneCurvePreservesHighlightsAndShadows() {
        for (row in 0..2) {
            val rowSum = provia.colorMatrix[row * 3] +
                provia.colorMatrix[row * 3 + 1] +
                provia.colorMatrix[row * 3 + 2]
            assertEquals("Dye matrix row $row must sum to 1.0", 1.0f, rowSum, 0.001f)
        }

        val shadow = provia.evaluateToneCurve(0.03f)
        val velviaShadow = velvia.evaluateToneCurve(0.03f)
        val midGrey = provia.evaluateToneCurve(0.18f)
        val highlight = provia.evaluateToneCurve(0.82f)
        val velviaHighlight = velvia.evaluateToneCurve(0.82f)

        assertTrue("Provia shadow ($shadow) should be slightly more open than Velvia 50 ($velviaShadow)", shadow > velviaShadow)
        assertTrue("Expected balanced mid-tone (0.43..0.52), got $midGrey", midGrey in 0.43f..0.52f)
        assertTrue("Provia highlight ($highlight) should preserve detail slightly better than Velvia 50 ($velviaHighlight)", highlight < velviaHighlight)
    }

    @Test
    fun provia100FExifMetadataRecordsFilmNameAndIso100InPureAscii() {
        val tags = FilmExifMetadata.buildFilmTags(
            profile = provia,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = true,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("FUJICHROME PROVIA 100F (ISO 100)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("FUJICHROME PROVIA 100F"))
    }
}
