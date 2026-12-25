package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.HarmanPhoenix200
import com.voyagersquare.rfilm.film.KodakColorPlus200
import com.voyagersquare.rfilm.film.KodakPortra800
import com.voyagersquare.rfilm.film.LuckyC200
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LuckyC200Test {

    private val lucky = LuckyC200.Profile
    private val colorPlus = KodakColorPlus200.Profile
    private val phoenix = HarmanPhoenix200.Profile
    private val portra800 = KodakPortra800.Profile

    @Test
    fun luckyC200IsRegisteredAsFixedIso200ColorNegativeStock() {
        assertEquals(19, FilmCatalog.all.size)
        assertEquals(lucky.id, FilmCatalog.byId(LuckyC200.ID).id)
        assertEquals("LUCKY 200", lucky.code)
        assertEquals("LUCKY C200", lucky.displayName)
        assertEquals("LUCKYC200", lucky.fileTag)
        assertTrue(lucky.isColor)
        assertEquals(200, lucky.nominalIso)
        assertEquals(listOf(200), lucky.allowedIsoOptions())
        assertEquals(200, lucky.ratedAtIso(400).nominalIso)
    }

    @Test
    fun luckyC200HasPunchyRedWarmthCoolCyanBluesTighterLatitudeAndBalancedIso200Grain() {
        // Stronger pure red boost in dye matrix than ColorPlus 200 & Portra 800
        assertTrue(lucky.colorMatrix[0] > colorPlus.colorMatrix[0])
        assertTrue(lucky.colorMatrix[0] > portra800.colorMatrix[0])

        // Cooler cyan sky rendering & distinct cool green-teal shadow undertone (G > B > R)
        assertTrue(lucky.cyanSkyBias > colorPlus.cyanSkyBias)
        assertTrue(lucky.shadowTintG > lucky.shadowTintB)
        assertTrue(lucky.shadowTintB > lucky.shadowTintR)

        // Tighter latitude & punchier contrast than Kodak ColorPlus 200 and Portra 800
        assertTrue(lucky.contrast > colorPlus.contrast)
        assertTrue(lucky.contrast > portra800.contrast)
        assertTrue(lucky.shoulderRollOff < colorPlus.shoulderRollOff)
        assertTrue(lucky.toeStrength > colorPlus.toeStrength)
        assertTrue(lucky.blackFloor < colorPlus.blackFloor)

        // Grain sits between Kodak ColorPlus 200 and Harman Phoenix 200 / Portra 800
        assertTrue(lucky.grainStrength > colorPlus.grainStrength)
        assertTrue(lucky.grainStrength < phoenix.grainStrength)
        assertTrue(lucky.grainStrength < portra800.grainStrength)
    }

    @Test
    fun luckyC200DyeMatrixIsRowNormalizedAndWritesCleanAsciiExif() {
        for (row in 0..2) {
            val sum = lucky.colorMatrix[row * 3] +
                lucky.colorMatrix[row * 3 + 1] +
                lucky.colorMatrix[row * 3 + 2]
            assertEquals("Lucky C200 dye matrix row $row must sum to 1.0", 1.0f, sum, 0.001f)
        }

        val midGrey = lucky.evaluateToneCurve(0.18f)
        val highlight = lucky.evaluateToneCurve(0.85f)
        assertTrue("Expected balanced midtone (0.45..0.55), got $midGrey", midGrey in 0.45f..0.55f)
        assertTrue("Expected bright narrower-latitude highlight (> 0.96), got $highlight", highlight > 0.96f)

        val tags = FilmExifMetadata.buildFilmTags(
            profile = lucky,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "Xiaomi 17T Pro"
        )
        assertEquals("LUCKY C200 (ISO 200)", tags[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains("LUCKY C200"))
    }
}
