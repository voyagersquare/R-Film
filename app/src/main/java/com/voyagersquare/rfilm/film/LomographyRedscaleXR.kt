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
        0.98f, 0.42f, 0.18f,
        0.19f, 0.19f, 0.05f,
        0.04f, 0.05f, 0.09f
    )

    private val REDSCALE_ISO100_MATRIX = floatArrayOf(
        0.92f, 0.38f, 0.16f,
        0.24f, 0.26f, 0.07f,
        0.05f, 0.07f, 0.15f
    )

    private val REDSCALE_ISO50_MATRIX = floatArrayOf(
        0.86f, 0.34f, 0.12f,
        0.25f, 0.40f, 0.17f,
        0.04f, 0.16f, 0.46f
    )

    /** Default blazing scarlet-crimson rating (ISO 100; user can switch live between ISO 50, 100, 200). */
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
        // Blazing crimson-scarlet Redscale XR at ISO 100 (calibrated to real sunset-red beach/dune scan)
        exposureScale = 1.12f,
        toeStrength = 0.24f,
        contrast = 1.38f,
        pivot = 0.45f,
        shoulderRollOff = 0.24f,
        blackFloor = 0.014f,
        whitePoint = 0.990f,
        // Organic medium 35mm grain (adapts finer at ISO 50, grittier/coarser at ISO 200)
        grainStrength = 0.118f,
        grainClumpMix = 0.32f,
        grainDensityCells = 865.0f,
        colorGrainChroma = 0.26f,
        // Base-side light scatter creates pronounced blazing scarlet-orange halation
        acutance = 0.20f,
        bloomStrength = 0.28f,
        bloomThreshold = 0.72f,
        halationTintR = 1.00f,
        halationTintG = 0.36f,
        halationTintB = 0.08f,
        vignetteStrength = 0.23f,
        // Strong reverse-rolled red-layer dominance with suppressed green & blue at ISO 100
        colorMatrix = REDSCALE_ISO100_MATRIX,
        channelGammaR = 0.92f,
        channelGammaG = 1.24f,
        channelGammaB = 1.32f,
        saturation = 1.16f,
        warmYellowShift = 0.24f,
        cyanSkyBias = 0.04f,
        // Deep garnet-crimson shadows & rich scarlet midtones
        shadowTintR = 0.048f,
        shadowTintG = 0.012f,
        shadowTintB = 0.036f,
        midtoneTintR = 0.036f,
        midtoneTintG = -0.014f,
        midtoneTintB = 0.055f,
        // Fiery molten vermilion-orange highlights (never washed pale yellow)
        paperTintR = 0.995f,
        paperTintG = 0.770f,
        paperTintB = 0.240f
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
                exposureScale = 1.16f,
                toeStrength = 0.18f,
                contrast = 1.28f,
                pivot = 0.46f,
                shoulderRollOff = 0.29f,
                blackFloor = 0.016f,
                whitePoint = 0.994f,
                // Finer, cleaner grain & open highlight/shadow detail at ISO 50
                grainStrength = 0.096f,
                grainClumpMix = 0.25f,
                grainDensityCells = 1010.0f,
                colorGrainChroma = 0.20f,
                bloomStrength = 0.20f,
                bloomThreshold = 0.76f,
                halationTintR = 1.00f,
                halationTintG = 0.56f,
                halationTintB = 0.22f,
                // Overexposed warm fiery red-orange with cool teal-blue breakthrough in deep shadows
                colorMatrix = REDSCALE_ISO50_MATRIX,
                channelGammaR = 0.95f,
                channelGammaG = 1.08f,
                channelGammaB = 1.14f,
                saturation = 1.12f,
                warmYellowShift = 0.20f,
                cyanSkyBias = 0.22f,
                shadowTintR = -0.010f,
                shadowTintG = 0.058f,
                shadowTintB = 0.078f,
                midtoneTintR = 0.026f,
                midtoneTintG = -0.006f,
                midtoneTintB = 0.004f,
                paperTintR = 1.010f,
                paperTintG = 0.860f,
                paperTintB = 0.500f
            )
            clamped >= 200 -> Profile.copy(
                nominalIso = 200,
                exposureScale = 1.10f,
                toeStrength = 0.27f,
                contrast = 1.46f,
                pivot = 0.45f,
                shoulderRollOff = 0.20f,
                blackFloor = 0.012f,
                whitePoint = 0.992f,
                // Heavier, coarser, grittier 35mm grain at ISO 200
                grainStrength = 0.142f,
                grainClumpMix = 0.40f,
                grainDensityCells = 735.0f,
                colorGrainChroma = 0.34f,
                bloomStrength = 0.35f,
                bloomThreshold = 0.70f,
                halationTintR = 1.00f,
                halationTintG = 0.22f,
                halationTintB = 0.05f,
                // Intense blazing blood-crimson & Martian scarlet (red-layer dominated)
                colorMatrix = REDSCALE_ISO200_MATRIX,
                channelGammaR = 0.88f,
                channelGammaG = 1.34f,
                channelGammaB = 1.44f,
                saturation = 1.20f,
                warmYellowShift = 0.28f,
                cyanSkyBias = 0.00f,
                shadowTintR = 0.062f,
                shadowTintG = 0.010f,
                shadowTintB = 0.038f,
                midtoneTintR = 0.048f,
                midtoneTintG = -0.022f,
                midtoneTintB = 0.058f,
                paperTintR = 1.005f,
                paperTintG = 0.670f,
                paperTintB = 0.190f
            )
            else -> Profile.copy(nominalIso = 100)
        }
    }
}
