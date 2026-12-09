package com.voyagersquare.rfilm.film

/**
 * Calibrated Lomography LomoChrome Metropolis (XR 100–400, C-41 experimental colour negative).
 *
 * Calibration sources:
 * 1. Analog.Cafe 16 ISO-400 colour negative comparison (Spyder Checkr 24 + studio daylight/tungsten):
 *    - Heavily desaturated, bright "washed-out" / bleach-bypass aesthetic.
 *    - Muted slate-blue / steel-grey blues and olive-sage greens.
 *    - Red & orange details stay selectively prominent; pale, balanced ivory-peach skin tones.
 *    - Prominent, gritty medium-coarse 35mm cinema-style grain visible across shadows, midtones & sky.
 * 2. The Grain Archive CIELab RAW calibration (GA-040) & Lomography Film Guide (5500K daylight):
 *    - Sky/sea chroma reduced ~65% while red chroma retains ~85% relative strength.
 *    - Marked S-curve contrast with deep shadows and expressive bright highlights.
 *    - Cool greenish-cyan veil in shadows & midtones for urban / film-noir mood.
 *    - Extended range ISO 100–400 (no DX code; manual ISO selection between 100, 200, and 400).
 */
object LomoChromeMetropolis {
    /**
     * Desaturated urban cinema dye matrix:
     * - Pulls blues & greens gently toward muted slate-green/teal
     * - Keeps red channel crisp so red/orange subjects separate cleanly from muted backgrounds
     */
    private val METROPOLIS_DYE_MATRIX = floatArrayOf(
         1.05f, -0.02f, -0.02f,
        -0.01f,  1.03f,  0.02f,
        -0.03f,  0.05f,  0.96f
    )

    val Profile = FilmProfile(
        id = "lomochrome_metropolis",
        code = "METRO",
        displayName = "LOMOCHROME METROPOLIS",
        fileTag = "METROPOLIS",
        subtitle = "C-41 XR · ISO 100–400",
        nominalIso = 200,
        minIso = 100,
        maxIso = 400,
        isColor = true,
        accentColorArgb = 0xFF6BA38D, // Muted industrial cinema teal-sage
        // Marked S-curve: deep shadows, punchy urban contrast, bright washed-out highlights
        exposureScale = 1.12f,
        toeStrength = 0.25f,
        contrast = 1.46f,
        pivot = 0.45f,
        shoulderRollOff = 0.19f,
        blackFloor = 0.016f,
        whitePoint = 0.992f,
        // Prominent, gritty 35mm cine-style grain (visible in shadows, midtones & pale skies)
        grainStrength = 0.140f,
        grainClumpMix = 0.38f,
        grainDensityCells = 760.0f,
        colorGrainChroma = 0.22f,
        // Crisp urban edge bite, minimal neutral bloom (unlike Phoenix's red halation)
        acutance = 0.24f,
        bloomStrength = 0.11f,
        bloomThreshold = 0.82f,
        halationTintR = 1.00f,
        halationTintG = 1.00f,
        halationTintB = 0.96f,
        vignetteStrength = 0.22f,
        // Signature washed-out bleach-bypass color science with selective red/orange pop
        colorMatrix = METROPOLIS_DYE_MATRIX,
        channelGammaR = 1.01f,
        channelGammaG = 0.98f, // Faint cool-green cinema bias
        channelGammaB = 1.03f, // Subdued blues & muted yellows
        saturation = 0.48f, // Core desaturated "washed-out" Metropolis look
        redOrangePreserve = 0.80f, // Keeps reds, oranges & skin tones alive while rest fades
        warmYellowShift = 0.05f,
        cyanSkyBias = 0.22f, // Dusty steel-cyan skies
        // Cool greenish-slate shadow cast & faint cinema-green midtone veil
        shadowTintR = 0.002f,
        shadowTintG = 0.018f,
        shadowTintB = 0.015f,
        midtoneTintR = -0.009f,
        midtoneTintG = 0.010f,
        midtoneTintB = 0.004f,
        // Bright, slightly warm ivory-white highlights (matches Analog.Cafe studio backdrop)
        paperTintR = 1.016f,
        paperTintG = 1.010f,
        paperTintB = 0.968f
    )
}
