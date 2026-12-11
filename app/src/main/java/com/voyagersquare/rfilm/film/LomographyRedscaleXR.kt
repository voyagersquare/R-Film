package com.voyagersquare.rfilm.film

/**
 * Calibrated Lomography Redscale XR 50–200 (ISO 50–200, reverse-rolled C-41 color negative film).
 *
 * Physical mechanism & calibration sources:
 * - Reverse-rolled emulsion: light enters through the film base and red-sensitive layer first,
 *   then the green layer, and reaches the blue layer last only with stronger exposure (lower ISO).
 * - Direct visual & pixel-level inspection of 9 real Lomography Redscale XR 50–200 photographs
 *   spanning the entire ISO 50 -> ISO 100 -> ISO 200 exposure range:
 *   * ISO 200 (least light penetration): blazing crimson, molten vermilion-orange, deep maroon-black
 *     shadows, incandescent golden-orange highlights, strong warm halation & heavier gritty grain.
 *   * ISO 100 (balanced redscale): rich burnt-orange & golden-amber midtones, glowing yellow-gold
 *     highlights, warm mahogany-rust shadows & organic medium 35mm grain.
 *   * ISO 50 (overexposed +2 stops): light breaks through into green & blue layers — open luminous
 *     warm apricot/golden-cream highlights paired with cool turquoise-teal / olive-blue shadows &
 *     muted cyan-green skies, plus finer grain and wider tonal detail.
 */
object LomographyRedscaleXR {
    const val ID = "lomography_redscale_xr"

    private val REDSCALE_ISO200_MATRIX = floatArrayOf(
        0.90f, 0.42f, 0.14f,
        0.38f, 0.34f, 0.08f,
        0.07f, 0.08f, 0.13f
    )

    private val REDSCALE_ISO100_MATRIX = floatArrayOf(
        0.84f, 0.36f, 0.12f,
        0.34f, 0.48f, 0.14f,
        0.08f, 0.14f, 0.30f
    )

    private val REDSCALE_ISO50_MATRIX = floatArrayOf(
        0.78f, 0.28f, 0.06f,
        0.24f, 0.56f, 0.26f,
        0.04f, 0.22f, 0.68f
    )

    /** Default balanced golden-amber rating (ISO 100; user can switch live between ISO 50, 100, 200). */
    val Profile = FilmProfile(
        id = ID,
        code = "REDSCALE",
        displayName = "LOMO REDSCALE XR",
        fileTag = "REDSCALEXR",
        subtitle = "C-41 XR · ISO 50–200",
        nominalIso = 100,
        minIso = 50,
        maxIso = 200,
        isColor = true,
        accentColorArgb = 0xFFE63E26, // Molten Redscale crimson-vermilion badge
        // Balanced golden-amber Redscale XR at ISO 100
        exposureScale = 1.12f,
        toeStrength = 0.22f,
        contrast = 1.36f,
        pivot = 0.45f,
        shoulderRollOff = 0.23f,
        blackFloor = 0.015f,
        whitePoint = 0.992f,
        // Organic medium 35mm grain (adapts finer at ISO 50, grittier/coarser at ISO 200)
        grainStrength = 0.118f,
        grainClumpMix = 0.32f,
        grainDensityCells = 865.0f,
        colorGrainChroma = 0.26f,
        // Base-side light scatter creates pronounced warm amber-orange halation
        acutance = 0.20f,
        bloomStrength = 0.26f,
        bloomThreshold = 0.74f,
        halationTintR = 1.00f,
        halationTintG = 0.62f,
        halationTintB = 0.16f,
        vignetteStrength = 0.23f,
        // Reverse-rolled red -> green -> blue layer attenuation at ISO 100
        colorMatrix = REDSCALE_ISO100_MATRIX,
        channelGammaR = 0.95f,
        channelGammaG = 1.02f,
        channelGammaB = 1.18f,
        saturation = 1.15f,
        warmYellowShift = 0.22f,
        cyanSkyBias = 0.08f,
        // Deep mahogany-rust shadows & warm amber midtones
        shadowTintR = 0.024f,
        shadowTintG = 0.020f,
        shadowTintB = 0.016f,
        midtoneTintR = 0.018f,
        midtoneTintG = 0.005f,
        midtoneTintB = -0.014f,
        // Glowing golden-amber highlights
        paperTintR = 1.025f,
        paperTintG = 0.970f,
        paperTintB = 0.740f
    )

    /**
     * Physically shifts reverse-rolled layer penetration, color chemistry, halation, and grain
     * according to the chosen XR ISO rating (50, 100, or 200).
     */
    fun profileForIso(iso: Int): FilmProfile {
        val clamped = iso.coerceIn(50, 200)
        return when {
            clamped <= 50 -> Profile.copy(
                nominalIso = 50,
                exposureScale = 1.18f,
                toeStrength = 0.18f,
                contrast = 1.26f,
                pivot = 0.46f,
                shoulderRollOff = 0.29f,
                blackFloor = 0.018f,
                whitePoint = 0.994f,
                // Finer, cleaner grain & open highlight/shadow detail at ISO 50
                grainStrength = 0.096f,
                grainClumpMix = 0.25f,
                grainDensityCells = 1010.0f,
                colorGrainChroma = 0.20f,
                bloomStrength = 0.18f,
                bloomThreshold = 0.77f,
                halationTintR = 1.00f,
                halationTintG = 0.80f,
                halationTintB = 0.36f,
                // Light breaks through to green & blue layers: cool turquoise-teal shadows & dusty blue skies
                colorMatrix = REDSCALE_ISO50_MATRIX,
                channelGammaR = 1.00f,
                channelGammaG = 0.98f,
                channelGammaB = 1.02f,
                saturation = 1.10f,
                warmYellowShift = 0.14f,
                cyanSkyBias = 0.26f,
                shadowTintR = -0.014f,
                shadowTintG = 0.078f,
                shadowTintB = 0.102f,
                midtoneTintR = 0.012f,
                midtoneTintG = 0.004f,
                midtoneTintB = -0.006f,
                paperTintR = 1.020f,
                paperTintG = 0.965f,
                paperTintB = 0.800f
            )
            clamped >= 200 -> Profile.copy(
                nominalIso = 200,
                exposureScale = 1.08f,
                toeStrength = 0.27f,
                contrast = 1.45f,
                pivot = 0.45f,
                shoulderRollOff = 0.19f,
                blackFloor = 0.012f,
                whitePoint = 0.992f,
                // Heavier, coarser, grittier 35mm grain at ISO 200
                grainStrength = 0.142f,
                grainClumpMix = 0.40f,
                grainDensityCells = 735.0f,
                colorGrainChroma = 0.34f,
                bloomStrength = 0.34f,
                bloomThreshold = 0.71f,
                halationTintR = 1.00f,
                halationTintG = 0.42f,
                halationTintB = 0.08f,
                // Intense fiery crimson & molten vermilion-orange (red-layer dominated)
                colorMatrix = REDSCALE_ISO200_MATRIX,
                channelGammaR = 0.92f,
                channelGammaG = 1.12f,
                channelGammaB = 1.32f,
                saturation = 1.18f,
                warmYellowShift = 0.24f,
                cyanSkyBias = 0.00f,
                shadowTintR = 0.044f,
                shadowTintG = 0.010f,
                shadowTintB = 0.008f,
                midtoneTintR = 0.030f,
                midtoneTintG = -0.004f,
                midtoneTintB = -0.018f,
                paperTintR = 1.030f,
                paperTintG = 0.950f,
                paperTintB = 0.640f
            )
            else -> Profile.copy(nominalIso = 100)
        }
    }
}
