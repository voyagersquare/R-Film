package com.voyagersquare.rfilm.film

/**
 * Calibrated Kodak Professional Ektar 100 (ISO 100, C-41 daylight color negative).
 *
 * Calibration sources:
 * 1. Kodak Alaris Technical Data E-4046 (KODAK VISION technology, T-GRAIN tabular emulsion,
 *    DIR Development Inhibitor Releasing couplers, Print Grain Index 25 — visual threshold):
 *    - World's finest, smoothest grain of any C-41 color negative film
 *    - Ultra-vivid, slide-like color saturation with razor-sharp edge acutance
 *    - Clean daylight 5500K balance with professional anti-halation control
 * 2. Visual & pixel-level inspection of 10 real 35mm Kodak Ektar 100 reference photographs
 *    (Osijek / Drava daylight, autumn foliage, steam locomotive reds, river reflections, shade):
 *    - Blazing pure crimson-reds & fiery oranges, lush emerald greens, crisp turquoise-cyan skies
 *    - Subtle cool slate-blue cast in deep shadows with clean, crisp neutral-warm highlights
 *    - Virtually grainless silky skies & shadows (minimal chromatic dye-cloud speckle)
 */
object KodakEktar100 {
    /**
     * KODAK VISION DIR-coupler inter-image dye matrix (strictly row-normalized to 1.0):
     * - Separates blazing pure reds/oranges cleanly from lush emerald greens & deep azure blues
     * - Neutral greys stay dead-neutral with zero muddy crossover
     */
    private val EKTAR_DYE_MATRIX = floatArrayOf(
         1.13f, -0.09f, -0.04f,
        -0.05f,  1.09f, -0.04f,
        -0.04f, -0.02f,  1.06f
    )

    val Profile = FilmProfile(
        id = "kodak_ektar_100",
        code = "EKTAR 100",
        displayName = "KODAK EKTAR 100",
        fileTag = "EKTAR100",
        subtitle = "C-41 COLOR · ISO 100",
        nominalIso = 100,
        isColor = true,
        accentColorArgb = 0xFFD92B2B, // Iconic Kodak Ektar crimson red
        // Punchy, slide-like commercial contrast with smooth Kodak C-41 highlight latitude
        exposureScale = 1.12f,
        toeStrength = 0.22f,
        contrast = 1.38f,
        pivot = 0.45f,
        shoulderRollOff = 0.25f,
        blackFloor = 0.010f,
        whitePoint = 0.994f,
        // World's finest C-41 tabular T-GRAIN microstructure (PGI 25: silky, ultra-tight, low chroma)
        grainStrength = 0.056f,
        grainClumpMix = 0.14f,
        grainDensityCells = 1650.0f,
        colorGrainChroma = 0.12f,
        // Advanced DIR-coupler edge sharpness & clean anti-halation underlayer (no Phoenix bloom)
        acutance = 0.30f,
        bloomStrength = 0.08f,
        bloomThreshold = 0.85f,
        halationTintR = 1.00f,
        halationTintG = 0.98f,
        halationTintB = 0.96f,
        vignetteStrength = 0.14f,
        // Ultra-vivid Ektar 100 color science: blazing reds, emerald greens, electric turquoise-blue skies
        colorMatrix = EKTAR_DYE_MATRIX,
        channelGammaR = 0.96f, // Rich vivid crimson-reds & warm terracotta browns
        channelGammaG = 1.00f, // Clean emerald greens
        channelGammaB = 1.01f, // Deep blues
        saturation = 1.34f,
        warmYellowShift = 0.08f,
        cyanSkyBias = 0.26f, // Iconic luminous cyan-azure Ektar skies
        // Signature subtle cool slate-blue shadow bias (observed in deep shade & water reflections)
        shadowTintR = 0.002f,
        shadowTintG = 0.005f,
        shadowTintB = 0.011f,
        // Crisp, clean daylight highlights with faintest warm glow
        paperTintR = 1.008f,
        paperTintG = 1.000f,
        paperTintB = 0.992f
    )
}
