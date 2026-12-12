package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.LomographyRedscaleXR
import com.voyagersquare.rfilm.gl.FilmExifMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmExifMetadataTest {

    @Test
    fun everyFilmStockWritesPureAsciiExifTagsWithFilmName() {
        for (film in FilmCatalog.all) {
            val tags = FilmExifMetadata.buildFilmTags(
                profile = film,
                equivalent35mm = 23,
                aperture = 1.67f,
                fromRaw = true,
                deviceManufacturer = "Xiaomi",
                deviceModel = "Xiaomi 17T Pro"
            )

            assertEquals("R-Film", tags[FilmExifMetadata.KEY_MAKE])
            assertTrue(tags[FilmExifMetadata.KEY_MODEL]!!.contains(film.displayName))
            assertTrue(tags[FilmExifMetadata.KEY_MODEL]!!.contains("ISO ${film.nominalIso}"))
            assertTrue(tags[FilmExifMetadata.KEY_LENS_MODEL]!!.contains(film.displayName))
            assertTrue(tags[FilmExifMetadata.KEY_IMAGE_DESCRIPTION]!!.contains(film.displayName))
            assertTrue(tags[FilmExifMetadata.KEY_USER_COMMENT]!!.contains(film.displayName))
            assertTrue(tags[FilmExifMetadata.KEY_USER_COMMENT]!!.contains("Xiaomi 17T Pro"))
            assertTrue(tags[FilmExifMetadata.KEY_SOFTWARE]!!.contains(film.displayName))

            // Verify every EXIF tag value is strictly 7-bit ASCII (no mojibake in gallery viewers)
            for ((key, value) in tags) {
                assertTrue(
                    "EXIF tag $key for ${film.id} must be pure 7-bit ASCII: '$value'",
                    value.all { it.code in 0x20..0x7E }
                )
            }
        }
    }

    @Test
    fun xrFilmsRecordExactSelectedIsoRatingInExif() {
        val redscale50 = LomographyRedscaleXR.Profile.ratedAtIso(50)
        val redscale200 = LomographyRedscaleXR.Profile.ratedAtIso(200)

        val tags50 = FilmExifMetadata.buildFilmTags(
            profile = redscale50,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = true,
            deviceManufacturer = "Xiaomi",
            deviceModel = "17T Pro"
        )
        val tags200 = FilmExifMetadata.buildFilmTags(
            profile = redscale200,
            equivalent35mm = 35,
            aperture = 1.67f,
            fromRaw = false,
            deviceManufacturer = "Xiaomi",
            deviceModel = "17T Pro"
        )

        assertEquals("LOMO REDSCALE XR (ISO 50)", tags50[FilmExifMetadata.KEY_MODEL])
        assertEquals("LOMO REDSCALE XR (ISO 200)", tags200[FilmExifMetadata.KEY_MODEL])
        assertTrue(tags50[FilmExifMetadata.KEY_USER_COMMENT]!!.contains("Xiaomi 17T Pro"))
        assertTrue(tags200[FilmExifMetadata.KEY_IMAGE_DESCRIPTION]!!.contains("ISO 200"))
    }
}
