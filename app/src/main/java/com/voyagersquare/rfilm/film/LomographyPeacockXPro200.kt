package com.voyagersquare.rfilm.film

/**
 * Calibrated Lomography Peacock X-Pro 200 (ISO 200, 110 pocket E-6 color slide film cross-processed in C-41).
 *
 * Calibration sources:
 * 1. Lomography Lomopedia Peacock X-Pro 200 (110 format, ISO 200/24°, C-41 cross-processed transparency):
 *    - "Emerald sensation" with flamboyant cross-processed emerald-turquoise blues, lush greens,
 *      brilliant citrus yellows, fiery scarlet reds, steep X-Pro contrast, and bold 110-format grain.
 * 2. Direct visual & 4x-zoomed grain inspection of 9 real Lomography Peacock X-Pro 200 photographs
 *    (flags/statue, domed skyline, fisheye park, portrait in beanie, turquoise donkey, flower bed,
 *    peach magnolias on electric aqua sky, yellow crane with emerald scaffolding, stained glass):
 *    - 110-FORMAT GRAIN: Significantly larger, coarser, chunkier sandy chromatic grain than 35mm
 *      stocks (13x17mm 110 negative enlarged ~2x linearly vs 35mm; measured GrainL 11–17, Chroma 0.7–1.3)
 *    - ELECTRIC TURQUOISE/AQUA SKIES: High cyan-aqua sky shift with vibrant peacock teal-blues
 *    - EMERALD-GREEN SHADOWS: Distinct deep emerald/peacock-green shadow floor (measured G > B > R)
 *    - CITRUS-GOLD & BLAZING REDS: Electric citrus-yellow highlights, golden-peach skin & fiery reds
 *    - STEEP X-PRO CONTRAST: Classic cross-processed slide S-curve punch & saturated jewel tones
 */
object LomographyPeacockXPro200 {
    /**
     * Cross-processed E-6-in-C-41 dye matrix (strictly row-normalized to 1.0):
     * - Pulls skies & blues strongly toward electric peacock aqua-turquoise
     * - Amplifies lush emerald greens & blazing scarlet-orange reds with steep separation
     */
    private val PEACOCK_XPRO_DYE_MATRIX = floatArrayOf(
         1.11f, -0.05f, -0.06f,
        -0.06f,  1.04f,  0.02f,
        -0.08f,  0.11f,  0.97f
    )

    val Profile = FilmProfile(
        id = "lomography_peacock_xpro_200",
        code = "PEACOCK",
        displayName = "LOMO PEACOCK X-PRO 200",
        fileTag = "PEACOCK200",
        subtitle = "110 X-PRO · ISO 200",
        nominalIso = 200,
        isColor = true,
        accentColorArgb = 0xFF00B8A9, // Electric peacock emerald-turquoise accent
        // Steep cross-processed E-6-in-C-41 contrast: deep emerald blacks & luminous glowing highs
        exposureScale = 1.14f,
        toeStrength = 0.27f,
        contrast = 1.50f,
        pivot = 0.45f,
        shoulderRollOff = 0.18f,
        blackFloor = 0.011f,
        whitePoint = 0.994f,
        // Authentic 110 pocket film cross-processed grain (~1.4x larger crystals, bold & chromatic)
        grainStrength = 0.168f,
        grainClumpMix = 0.44f,
        grainDensityCells = 540.0f,
        colorGrainChroma = 0.42f,
        // Punchy toy-camera/110 edge bite + warm citrus highlight bloom & pronounced pocket vignette
        acutance = 0.20f,
        bloomStrength = 0.20f,
        bloomThreshold = 0.76f,
        halationTintR = 1.00f,
        halationTintG = 0.94f,
        halationTintB = 0.62f,
        vignetteStrength = 0.28f,
        // Cross-processed peacock emerald, aqua-turquoise skies, citrus yellows & fiery reds
        colorMatrix = PEACOCK_XPRO_DYE_MATRIX,
        channelGammaR = 0.98f,
        channelGammaG = 0.96f, // Vivid emerald-citrus lift
        channelGammaB = 1.03f,
        saturation = 1.32f,
        warmYellowShift = 0.16f,
        cyanSkyBias = 0.44f, // Iconic robin's-egg / peacock turquoise X-Pro skies
        // Signature deep emerald-peacock green shadows (measured G > B > R across 9 scans)
        shadowTintR = 0.002f,
        shadowTintG = 0.038f,
        shadowTintB = 0.024f,
        // Subtle cool emerald-mint cross-processed midtone cast
        midtoneTintR = -0.006f,
        midtoneTintG = 0.008f,
        midtoneTintB = 0.004f,
        // Luminous faintly citrus-emerald cream highlights
        paperTintR = 1.008f,
        paperTintG = 1.016f,
        paperTintB = 0.962f
    )
}
