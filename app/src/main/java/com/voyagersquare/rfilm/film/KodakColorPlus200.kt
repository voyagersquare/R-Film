package com.voyagersquare.rfilm.film

/**
 * Calibrated Kodak ColorPlus 200 (ISO 200/24°, classic Kodacolor VR-derived daylight C-41 negative).
 *
 * Calibration sources:
 * 1. Kodak ColorPlus 200 (135, DX-coded ISO 200) specifications & 1980s Kodacolor VR heritage:
 *    - Daylight-balanced C-41 consumer negative with classic warm nostalgic tone, fine Kodak Gold-level
 *      grain, and forgiving highlight roll-off
 * 2. Direct visual & pixel-level inspection of 15 real Kodak ColorPlus 200 photographs across
 *    portraits, yellow scooter/cherry seat, heirloom tomato, red suit street scene, golden sunset,
 *    wheat field, dusty skies, red/yellow lanterns, cat in shade, and sunlit waterpark:
 *    - BLUES: Softened, slightly muted vintage powder-blue / pale cerulean-cyan skies & denim
 *      (never electric cobalt like Phoenix II or Ektar 100)
 *    - YELLOWS: Rich, luminous golden-butter & honey-amber warmth across sunlight, wheat, and creams
 *    - REDS: Bold, warm juicy cherry/tomato-reds & coral accents that pop vibrantly against warm greys
 *    - GREENS & SHADOWS: Lively warm earthy greens with a subtle classic greenish-warm tint in deep
 *      shadows (measured G > R > B in dark shadow zones across reference scans)
 *    - GRAIN: Classic fine-to-medium uniform Kodak ISO 200 grain with smooth organic texture
 */
object KodakColorPlus200 {
    /**
     * Classic warm vintage Kodak ColorPlus 200 dye matrix (strictly row-normalized to 1.0):
     * - Boosts warm cherry/tomato reds & lively earthy-warm greens
     * - Gently softens and cyan-tints blues for ColorPlus's signature muted vintage skies
     */
    private val COLORPLUS_DYE_MATRIX = floatArrayOf(
         1.12f, -0.07f, -0.05f,
        -0.02f,  1.06f, -0.04f,
        -0.03f,  0.08f,  0.95f
    )

    val Profile = FilmProfile(
        id = "kodak_colorplus_200",
        code = "CPLUS 200",
        displayName = "KODAK COLORPLUS 200",
        fileTag = "COLORPLUS200",
        subtitle = "C-41 COLOR · ISO 200",
        nominalIso = 200,
        isColor = true,
        accentColorArgb = 0xFFF2C94C, // Iconic Kodak ColorPlus golden-yellow box accent
        // Classic gentle-to-moderate vintage Kodak contrast & creamy forgiving highlight roll-off
        exposureScale = 1.13f,
        toeStrength = 0.19f,
        contrast = 1.28f,
        pivot = 0.45f,
        shoulderRollOff = 0.28f,
        blackFloor = 0.014f,
        whitePoint = 0.992f,
        // Classic fine-to-medium Kodak Gold-level 35mm ISO 200 grain
        grainStrength = 0.094f,
        grainClumpMix = 0.24f,
        grainDensityCells = 1080.0f,
        colorGrainChroma = 0.19f,
        // Clean everyday sharpness & soft warm golden-hour highlight glow (standard anti-halation)
        acutance = 0.22f,
        bloomStrength = 0.13f,
        bloomThreshold = 0.79f,
        halationTintR = 1.00f,
        halationTintG = 0.90f,
        halationTintB = 0.70f,
        vignetteStrength = 0.17f,
        // Signature ColorPlus 200 color science: warm golden yellows, juicy reds, softer muted blues
        colorMatrix = COLORPLUS_DYE_MATRIX,
        channelGammaR = 0.96f, // Rich cherry/tomato reds & warm sunlit skin
        channelGammaG = 0.99f, // Lively warm-earthy foliage greens
        channelGammaB = 1.05f, // Restrained, mellow vintage blues & warm golden atmosphere
        saturation = 1.19f,
        warmYellowShift = 0.28f, // Iconic golden-butter & honey-amber ColorPlus yellows
        cyanSkyBias = 0.22f,     // Classic muted powder-cerulean 1980s vintage skies
        // Signature faint warm-greenish shadow floor (measured G > R > B across reference shadows)
        shadowTintR = 0.004f,
        shadowTintG = 0.010f,
        shadowTintB = 0.002f,
        // Subtle nostalgic warm-golden midtone cast
        midtoneTintR = 0.006f,
        midtoneTintG = 0.003f,
        midtoneTintB = -0.006f,
        // Creamy warm-ivory Kodak vintage print highlights
        paperTintR = 1.028f,
        paperTintG = 1.012f,
        paperTintB = 0.938f
    )
}
