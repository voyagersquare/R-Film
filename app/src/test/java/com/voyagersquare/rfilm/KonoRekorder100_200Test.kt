package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.KodakTriX400
import com.voyagersquare.rfilm.film.KonoRekorder100_200
import com.voyagersquare.rfilm.film.LomographyPotsdamKino100
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import com.voyagersquare.rfilm.gl.KonoRekorderImprint
import com.voyagersquare.rfilm.gl.RekorderImprintStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KonoRekorder100_200Test {

    private val rekorder100 = KonoRekorder100_200.Profile
    private val rekorder200 = rekorder100.ratedAtIso(200)
    private val potsdam = LomographyPotsdamKino100.Profile
    private val triX = KodakTriX400.Profile

    @Test
    fun rekorderIsRegisteredAsFlexibleIso100To200MonochromeStock() {
        assertEquals(18, FilmCatalog.all.size)
        assertEquals(rekorder100.id, FilmCatalog.byId(KonoRekorder100_200.ID).id)
        assertFalse(rekorder100.isColor)
        assertEquals(100, rekorder100.nominalIso)
        assertEquals(listOf(100, 200), rekorder100.allowedIsoOptions())

        // Out-of-range ISO clamps cleanly to 100..200
        assertEquals(100, rekorder100.ratedAtIso(50).nominalIso)
        assertEquals(200, rekorder100.ratedAtIso(400).nominalIso)
    }

    @Test
    fun rekorderHasPunchierContrastDeeperBlacksAndTighterSoundRecordingGrain() {
        // High graphic contrast with deeper blacks & snappier whites than both Tri-X 400 and Potsdam Kino 100
        assertTrue(rekorder100.contrast > potsdam.contrast)
        assertTrue(rekorder100.contrast > triX.contrast)
        assertTrue(rekorder100.blackFloor < potsdam.blackFloor)
        assertTrue(rekorder100.whitePoint > triX.whitePoint)
        assertTrue(rekorder100.shoulderRollOff < potsdam.shoulderRollOff)

        // Fine, tightly knit technical sound-recording silver grain at ISO 100 + high acutance
        assertTrue(rekorder100.grainStrength < triX.grainStrength)
        assertTrue(rekorder100.grainDensityCells > triX.grainDensityCells)
        assertTrue(rekorder100.acutance > potsdam.acutance)

        // ISO 200 pushes contrast deeper and increases grain grit naturally vs ISO 100
        assertTrue(rekorder200.contrast > rekorder100.contrast)
        assertTrue(rekorder200.grainStrength > rekorder100.grainStrength)
        assertTrue(rekorder200.grainDensityCells < rekorder100.grainDensityCells)
    }

    @Test
    fun rekorderSpectralBalanceAndToneCurveDeliverDeepShadowsAndCrispWhites() {
        val spectralSum = rekorder100.spectralRed + rekorder100.spectralGreen + rekorder100.spectralBlue
        assertEquals(1.0f, spectralSum, 0.0001f)

        val black = rekorder100.evaluateToneCurve(0.0f)
        val deepShadow = rekorder100.evaluateToneCurve(0.04f)
        val midGrey = rekorder100.evaluateToneCurve(0.18f)
        val brightSky = rekorder100.evaluateToneCurve(0.80f)

        assertEquals(rekorder100.blackFloor, black, 0.001f)
        assertTrue("Expected deep graphic shadows (< 0.14), got $deepShadow", deepShadow < 0.14f)
        assertTrue("Expected sculpted Zone V mid-grey (0.42..0.52), got $midGrey", midGrey in 0.42f..0.52f)
        assertTrue("Expected brilliant crisp highlights (> 0.96), got $brightSky", brightSky > 0.96f)
    }

    @Test
    fun rekorderFactoryPreExposedImprintsAreUnpredictableBoundedAndDiverse() {
        val total = 400
        var withImprint = 0
        val stylesSeen = mutableSetOf<RekorderImprintStyle>()
        val textsSeen = mutableSetOf<String>()

        for (i in 0 until total) {
            val plan = KonoRekorderImprint.planForFrame(seed = 1000L + i * 31L, isPortrait = (i % 2 == 0))
            if (plan.hasImprint) {
                withImprint++
                stylesSeen.add(plan.style)
                textsSeen.add(plan.text)
                assertTrue(plan.text.isNotBlank())
                assertTrue(plan.normX in 0.04f..0.96f)
                assertTrue(plan.normY in 0.04f..0.96f)
                assertTrue(plan.opacity in 0.18f..0.62f)
                assertTrue(plan.relativeSize in 0.03f..0.30f)
            }
        }

        // Unpredictable rate around IMPRINT_PROBABILITY (~45%): both imprinted and clean frames occur
        val ratio = withImprint.toFloat() / total.toFloat()
        assertTrue("Expected imprint ratio near 0.35..0.55, got $ratio", ratio in 0.35f..0.55f)
        assertEquals(RekorderImprintStyle.entries.toSet(), stylesSeen)
        assertTrue("Expected varied factory codes/numerals, got ${textsSeen.size}", textsSeen.size >= 12)
    }

    @Test
    fun rekorderExifMetadataIsPureAsciiAndIncludesFilmNameAndRatedIso() {
        val tags100 = FilmExifMetadata.buildFilmTags(
            profile = rekorder100,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        val tags200 = FilmExifMetadata.buildFilmTags(
            profile = rekorder200,
            equivalent35mm = 23,
            aperture = 1.67f,
            fromRaw = true,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )

        assertEquals("KONO! REKORDER 100-200 (ISO 100)", tags100[FilmExifMetadata.KEY_MODEL])
        assertEquals("KONO! REKORDER 100-200 (ISO 200)", tags200[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags100[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("KONO! REKORDER 100-200"))
    }
}
