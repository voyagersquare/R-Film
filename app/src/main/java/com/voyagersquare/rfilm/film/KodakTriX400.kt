package com.voyagersquare.rfilm.film

/**
 * Calibrated Kodak Professional Tri-X 400 (400TX) emulation profile.
 *
 * Calibration sources:
 * 1. Kodak Alaris Technical Data F-4017 (Oct 2021):
 *    - Panchromatic spectral sensitivity: elevated violet/blue sensitivity (360-400nm),
 *      slight dip near 505nm (green), broad 575-620nm peak with steep drop past 625nm.
 *      Result: blue skies render noticeably lighter (+3 L*) and skin/red tones deeper (-3 L*)
 *      compared to standard Rec.709 desaturation (0.2126 / 0.7152 / 0.0722).
 *    - Contrast index ~0.56 (classic D-76 1+1 / HC-110 B print): deep obsidian shadows with
 *      a controlled charcoal toe, punchy Zone IV-VII midtone separation, forgiving highlight roll-off.
 *    - Diffuse RMS granularity = 17: classic cubic silver-halide grain with tactile organic clumping.
 * 2. Visual calibration from Lomography & Flickr Kodak Tri-X 400 35mm galleries:
 *    - Pure neutral monochrome silver scan palette.
 *    - Crisp edge acutance (stonework, foliage, architectural lines).
 *    - Subtle monochrome highlight bloom/halation around streetlamps, windows, and backlit edges.
 */
object KodakTriX400 {
    val Profile = FilmProfile(
        id = "kodak_trix_400",
        code = "TX 400",
        displayName = "KODAK TRI-X 400",
        nominalIso = 400,
        // Measured panchromatic linear sRGB weights (blue elevated vs Rec.709 0.0722; red/green balanced)
        spectralRed = 0.25f,
        spectralGreen = 0.48f,
        spectralBlue = 0.27f,
        // H&D tone curve tuned for D-76 / HC-110 punchy midtones & smooth shoulder
        exposureScale = 1.06f,
        toeStrength = 0.22f,
        contrast = 1.32f,
        pivot = 0.44f,
        shoulderRollOff = 0.28f,
        blackFloor = 0.022f,
        whitePoint = 0.988f,
        // 35mm cubic silver-halide grain (RMS 17 character)
        grainStrength = 0.078f,
        grainClumpMix = 0.42f,
        grainDensityCells = 1150.0f,
        // Micro-contrast & monochrome highlight glow
        acutance = 0.22f,
        bloomStrength = 0.14f,
        bloomThreshold = 0.76f,
        vignetteStrength = 0.16f,
        // Pure neutral monochrome silver base
        paperTintR = 1.0f,
        paperTintG = 1.0f,
        paperTintB = 1.0f
    )
}
