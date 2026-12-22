package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.JchStreetPan400
import com.voyagersquare.rfilm.film.KodakTriX400
import com.voyagersquare.rfilm.film.LomographyPotsdamKino100
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JchStreetPan400Test {

    private val streetPan = JchStreetPan400.Profile
    private val triX = KodakTriX400.Profile
    private val potsdam = LomographyPotsdamKino100.Profile

    @Test
    fun streetPan400IsRegisteredAsFlexibleIso200To800MonochromeStock() {
        assertEquals(18, FilmCatalog.all.size)
        assertEquals(streetPan.id, FilmCatalog.byId(JchStreetPan400.ID).id)
        assertEquals("STREETPAN", streetPan.code)
        assertEquals("JCH STREETPAN 400", streetPan.displayName)
        assertEquals("STREETPAN400", streetPan.fileTag)
        assertFalse(streetPan.isColor)
        assertEquals(400, streetPan.nominalIso)
        assertEquals(listOf(200, 400, 800), streetPan.allowedIsoOptions())
        assertEquals(200, streetPan.ratedAtIso(100).nominalIso)
        assertEquals(800, streetPan.ratedAtIso(1600).nominalIso)
    }

    @Test
    fun streetPan400HasExtended750nmRedSensitivityZeroHalationHighContrastAndTightTwoLayerGrain() {
        // Spectral weights sum to 1.0 with extended red/near-IR response & suppressed blue for dark skies
        val sum = streetPan.spectralRed + streetPan.spectralGreen + streetPan.spectralBlue
        assertEquals(1.0f, sum, 0.001f)
        assertTrue(streetPan.spectralRed > triX.spectralRed)
        assertTrue(streetPan.spectralRed > potsdam.spectralRed)
        assertTrue(streetPan.spectralBlue < triX.spectralBlue)
        assertTrue(streetPan.spectralBlue < potsdam.spectralBlue)

        // Blue sky renders significantly darker while red/skin renders brighter than Tri-X 400
        val spBlueSky = streetPan.evaluateLinearLuminance(0.08f, 0.22f, 0.58f)
        val triXBlueSky = triX.evaluateLinearLuminance(0.08f, 0.22f, 0.58f)
        assertTrue(spBlueSky < triXBlueSky)

        val spRed = streetPan.evaluateLinearLuminance(0.55f, 0.06f, 0.05f)
        val triXRed = triX.evaluateLinearLuminance(0.55f, 0.06f, 0.05f)
        assertTrue(spRed > triXRed)

        // Higher contrast & deeper charcoal blacks than Tri-X 400 and Potsdam Kino 100
        assertTrue(streetPan.contrast > triX.contrast)
        assertTrue(streetPan.contrast > potsdam.contrast)
        assertTrue(streetPan.blackFloor < triX.blackFloor)

        // Virtually zero halation & higher etching-like acutance than Tri-X 400
        assertTrue(streetPan.bloomStrength < 0.05f)
        assertTrue(streetPan.acutance > triX.acutance)

        // Tighter, less clumpy two-layer ISO 400 grain than Tri-X 400, more tactile than ISO 100 Potsdam
        assertTrue(streetPan.grainStrength < triX.grainStrength)
        assertTrue(streetPan.grainClumpMix < triX.grainClumpMix)
        assertTrue(streetPan.grainDensityCells > triX.grainDensityCells)
        assertTrue(streetPan.grainStrength > potsdam.grainStrength)
    }

    @Test
    fun streetPan400AdaptsAcrossIso200_400_800AndWritesCleanExif() {
        val iso200 = streetPan.ratedAtIso(200)
        val iso400 = streetPan.ratedAtIso(400)
        val iso800 = streetPan.ratedAtIso(800)

        assertTrue(iso200.contrast < iso400.contrast)
        assertTrue(iso400.contrast < iso800.contrast)
        assertTrue(iso200.grainStrength < iso400.grainStrength)
        assertTrue(iso400.grainStrength < iso800.grainStrength)

        val tags = FilmExifMetadata.buildFilmTags(
            profile = iso400,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("JCH STREETPAN 400 (ISO 400)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("JCH STREETPAN 400"))
    }
}
