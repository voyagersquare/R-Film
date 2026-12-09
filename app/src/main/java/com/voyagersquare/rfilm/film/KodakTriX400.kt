package com.voyagersquare.rfilm.film

/**
 * Calibrated Kodak Professional Tri-X 400 (400TX) emulation profile.
 *
 * Calibration sources:
 * 1. Kodak Alaris Technical Data F-4017 (Oct 2021)
 * 2. Visual calibration from Lomography & Flickr Kodak Tri-X 400 35mm galleries
 * 3. Daylight field test calibration on Xiaomi 17T Pro (Light Fusion 950 16-bit RAW)
 */
object KodakTriX400 {
    val Profile = FilmProfile(
        id = "kodak_trix_400",
        code = "TX 400",
        displayName = "KODAK TRI-X 400",
        fileTag = "TRIX400",
        subtitle = "B&W · ISO 400",
        nominalIso = 400,
        isColor = false,
        accentColorArgb = 0xFFE5A93C,
        // Measured panchromatic linear sRGB weights (blue elevated vs Rec.709 0.0722)
        spectralRed = 0.25f,
        spectralGreen = 0.48f,
        spectralBlue = 0.27f,
        // H&D tone curve tuned for D-76 / HC-110 punchy midtones & smooth shoulder
        exposureScale = 1.15f,
        toeStrength = 0.20f,
        contrast = 1.34f,
        pivot = 0.44f,
        shoulderRollOff = 0.26f,
        blackFloor = 0.018f,
        whitePoint = 0.990f,
        // Authentic 35mm Kodak Tri-X 400 cubic silver-halide grain (~26.5um clumps, crisp across all zones)
        grainStrength = 0.138f,
        grainClumpMix = 0.32f,
        grainDensityCells = 900.0f,
        colorGrainChroma = 0.0f,
        // Micro-contrast & monochrome highlight glow
        acutance = 0.22f,
        bloomStrength = 0.14f,
        bloomThreshold = 0.76f,
        halationTintR = 1.0f,
        halationTintG = 1.0f,
        halationTintB = 1.0f,
        vignetteStrength = 0.16f,
        // Pure neutral monochrome silver base
        paperTintR = 1.0f,
        paperTintG = 1.0f,
        paperTintB = 1.0f
    )
}
