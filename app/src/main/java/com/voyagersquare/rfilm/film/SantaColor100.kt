package com.voyagersquare.rfilm.film

/**
 * Calibrated SantaColor 100 emulation profile (ISO 100, C-41 daylight aerial-surveillance
 * color negative — respooled fresh Kodak Aerocolor IV 2460 on a thin clear polyester base).
 *
 * Calibration sources:
 * 1. Official SantaColor 100 website & technical specifications (https://santa1000.com/):
 *    - Nominal speed ISO 100 (non-DX 35mm, C-41 process, wide exposure latitude ISO 25–800)
 *    - Clear, thin slightly-orange polyester base (no heavy C-41 orange mask -> subtle warm-red
 *      highlight halation/bloom on bright edges)
 *    - Engineered for aerial mapping: very fine grain, high sharpness, slightly elevated red
 *      sensitivity for haze penetration -> punchy reds and lush verdant greens
 *    - Sits cleanly between Kodak Portra 160 and Kodak Ektar 100: richer saturation than Portra,
 *      slightly gentler saturation and longer, more forgiving contrast curve than Ektar 100
 * 2. Direct visual & pixel-level inspection of official SantaColor 100 gallery & 6 full-size
 *    lightbox scans on santa1000.com (red ivy & white bicycle, red Finnish wooden houses,
 *    brick church & cyan sky, teal camper van, frosted Norway pines, portrait):
 *    - Deep velvety punchy reds & warm terracotta brick with intact texture
 *    - Lush, crisp emerald-to-teal greens without muddy yellow cast
 *    - Airy pale cyan-blue daylight skies, warm rosy skin tones, gentle warm shadow base
 */
object SantaColor100 {
    const val ID = "santacolor_100"

    /**
     * Kodak Aerocolor IV 2460 / SantaColor 100 dye matrix:
     * - Slightly elevated red sensitivity (haze-penetration aerial emulsion) for punchy reds & warm bricks
     * - Clean emerald/teal green separation and crisp airy cyan-blue skies
     */
    private val SANTACOLOR_DYE_MATRIX = floatArrayOf(
         1.13f, -0.07f, -0.04f,
        -0.05f,  1.08f, -0.02f,
        -0.04f,  0.02f,  1.01f
    )

    val Profile = FilmProfile(
        id = ID,
        code = "SANTA 100",
        displayName = "SANTACOLOR 100",
        fileTag = "SANTACOLOR100",
        subtitle = "C-41 AERO · ISO 100",
        nominalIso = 100,
        minIso = 100,
        maxIso = 100,
        isColor = true,
        accentColorArgb = 0xFFC82829, // Iconic Finnish SantaColor 100 festive crimson-red badge
        // Longer, more forgiving contrast curve than Kodak Ektar 100 with graceful highlight roll-off
        exposureScale = 1.13f,
        toeStrength = 0.19f,
        contrast = 1.24f,
        pivot = 0.45f,
        shoulderRollOff = 0.30f,
        blackFloor = 0.012f,
        whitePoint = 0.993f,
        // Very fine aerial-mapping grain (smooth & unobtrusive, close to Ektar 100 / Portra 160)
        grainStrength = 0.064f,
        grainClumpMix = 0.16f,
        grainDensityCells = 1520.0f,
        colorGrainChroma = 0.14f,
        // High aerial resolving acutance + subtle warm-reddish clear-base highlight glow
        acutance = 0.28f,
        bloomStrength = 0.14f,
        bloomThreshold = 0.79f,
        halationTintR = 1.00f,
        halationTintG = 0.76f,
        halationTintB = 0.56f,
        vignetteStrength = 0.16f,
        // Elevated red sensitivity, lush greens, airy cyan skies, balanced saturation (< Ektar 100)
        colorMatrix = SANTACOLOR_DYE_MATRIX,
        channelGammaR = 0.94f, // Punchy velvety reds & warm brick/terracotta
        channelGammaG = 0.99f, // Lush verdant greens
        channelGammaB = 1.01f, // Clean skies
        saturation = 1.24f,
        warmYellowShift = 0.10f,
        cyanSkyBias = 0.22f, // Crisp airy pale-cyan Nordic skies seen on santa1000.com
        // Subtle warm terracotta-amber shadow undertone (clear-base Aerocolor IV scan signature)
        shadowTintR = 0.014f,
        shadowTintG = 0.006f,
        shadowTintB = 0.002f,
        midtoneTintR = 0.006f,
        midtoneTintG = 0.001f,
        midtoneTintB = -0.004f,
        // Gentle warm-creamy daylight whites
        paperTintR = 1.012f,
        paperTintG = 1.000f,
        paperTintB = 0.985f
    )
}
