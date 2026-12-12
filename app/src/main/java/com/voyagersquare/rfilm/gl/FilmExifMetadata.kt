package com.voyagersquare.rfilm.gl

import com.voyagersquare.rfilm.film.FilmProfile
import java.util.Locale

/**
 * Pure-ASCII EXIF metadata builder for R-Film JPEG outputs.
 *
 * Writes the analog film stock name & rated ISO across all standard EXIF fields read by
 * Android/Xiaomi HyperOS Gallery, Google Photos, Lightroom, macOS/Windows, and ExifTool:
 * - Make / Model (displayed at the top of Xiaomi Gallery & Google Photos details)
 * - LensMake / LensModel (displayed in Xiaomi Gallery & desktop RAW/JPEG viewers)
 * - ImageDescription & UserComment (full film + exposure + device record)
 * - Software (app + film emulsion identifier)
 */
object FilmExifMetadata {
    const val KEY_MAKE = "Make"
    const val KEY_MODEL = "Model"
    const val KEY_LENS_MAKE = "LensMake"
    const val KEY_LENS_MODEL = "LensModel"
    const val KEY_IMAGE_DESCRIPTION = "ImageDescription"
    const val KEY_USER_COMMENT = "UserComment"
    const val KEY_SOFTWARE = "Software"

    fun buildFilmTags(
        profile: FilmProfile,
        equivalent35mm: Int,
        aperture: Float,
        fromRaw: Boolean,
        deviceManufacturer: String,
        deviceModel: String
    ): Map<String, String> {
        val filmName = toPureAscii(profile.displayName)
        val ratedIso = profile.nominalIso
        val sourceTag = if (fromRaw) "RAW16" else "STD"
        val focalPart = if (equivalent35mm > 0) "${equivalent35mm}mm" else "35mm"
        val aperturePart = if (aperture > 0f) {
            " f/" + String.format(Locale.US, "%.2f", aperture)
        } else {
            ""
        }
        val deviceName = formatDeviceName(deviceManufacturer, deviceModel)

        return linkedMapOf(
            KEY_MAKE to "R-Film",
            KEY_MODEL to "$filmName (ISO $ratedIso)",
            KEY_LENS_MAKE to "R-Film",
            KEY_LENS_MODEL to "$focalPart Plastic Lens - $filmName",
            KEY_IMAGE_DESCRIPTION to "Film: $filmName | ISO $ratedIso | $focalPart (R-Film $sourceTag)",
            KEY_USER_COMMENT to "Film: $filmName | Rated ISO: $ratedIso | Lens: $focalPart$aperturePart | Device: $deviceName | Pipeline: R-Film $sourceTag",
            KEY_SOFTWARE to "R-Film - $filmName"
        )
    }

    private fun formatDeviceName(manufacturer: String, model: String): String {
        val cleanMfg = toPureAscii(manufacturer).trim()
        val cleanModel = toPureAscii(model).trim()
        return when {
            cleanModel.isEmpty() && cleanMfg.isEmpty() -> "Android"
            cleanMfg.isEmpty() -> cleanModel
            cleanModel.isEmpty() -> cleanMfg
            cleanModel.startsWith(cleanMfg, ignoreCase = true) -> cleanModel
            else -> "$cleanMfg $cleanModel"
        }
    }

    /** Strips/normalizes non-ASCII characters so strict EXIF 2.32 ASCII fields never garble. */
    fun toPureAscii(input: String): String {
        return buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    '\u00B7', '\u2022' -> append('-') // middot / bullet
                    '\u2013', '\u2014' -> append('-') // en-dash / em-dash
                    else -> if (ch.code in 0x20..0x7E) append(ch)
                }
            }
        }
    }
}
