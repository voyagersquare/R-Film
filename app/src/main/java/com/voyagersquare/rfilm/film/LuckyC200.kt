package com.voyagersquare.rfilm.film

/**
 * Calibrated Lucky C200 / Lucky Color 200 emulation profile
 * (ISO 200/24°, newly manufactured 14-layer daylight C-41 color negative).
 *
 * Calibration sources:
 * 1. Lucky C200 (135 DX-coded ISO 200 & 120) technical specifications & independent lab reviews
 *    (The Darkroom, Shoot It With Film, Zhenwei Film Lab):
 *    - Freshly coated 14-layer C-41 daylight emulsion (not repackaged cinema/old stock)
 *    - Standout pure, vivid reds and glowing warm oranges/yellows paired with subtler, cooler
 *      cyan-leaning blues and neutral-cool overcast rendering
 *    - Narrower exposure latitude than Kodak Gold/Portra: highlights clip/bloom sooner on bright
 *      sunlight while shadows drop off faster with punchy contrast
 *    - Fine-to-medium ISO 200 grain — slightly crisper/grittier than Kodak Gold/ColorPlus 200,
 *      yet noticeably smoother and cleaner than Harman Phoenix 200
 * 2. Direct visual, pixel-level & 4x zoomed grain analysis of 18 real Lucky C200 scans
 *    (including side-by-side Contax RTS II 35mm fishing-boat comparisons, red dress, red plaid
 *    shirt, Flo-Gas cylinder, orange patio fence, snow-covered caravan/car, pink/red architecture,
 *    blue skies, greenhouse foliage, and backlit street highlights):
 *    - WARM TONES: Explosive, clean vermilion/crimson reds, fiery oranges, and warm golden yellows
 *    - COOL TONES: Airy, restrained cyan-aquamarine skies & clean deep forest greens
 *    - SHADOWS & HIGHLIGHTS: Punchy dark shadows carrying a characteristic faint cool forest-green /
 *      teal undertone (measured G > B >= R in deep shadow zones) contrasted against crisp, glowy
 *      highlights with warm-reddish sunlight bloom
 */
object LuckyC200 {
    const val ID = "lucky_c200"

    /**
     * Lucky C200 14-layer dye matrix (strictly row-normalized to 1.00):
     * - Strongly elevates pure vermilion/scarlet reds & fiery warm oranges while preserving neutral grays
     * - Keeps greens crisp and subtly shifts blues toward cooler vintage cyan-aquamarine
     */
    private val LUCKY_C200_DYE_MATRIX = floatArrayOf(
         1.22f, -0.13f, -0.09f,
        -0.04f,  1.07f, -0.03f,
        -0.06f,  0.12f,  0.94f
    )

    val Profile = FilmProfile(
        id = ID,
        code = "LUCKY 200",
        displayName = "LUCKY C200",
        fileTag = "LUCKYC200",
        subtitle = "C-41 COLOR · ISO 200",
        nominalIso = 200,
        minIso = 200,
        maxIso = 200,
        isColor = true,
        accentColorArgb = 0xFFD93829, // Iconic Lucky C200 vermilion-red canister accent
        // Punchier contrast & tighter latitude than Kodak Gold/ColorPlus/Portra:
        // faster highlight pop & crunchier shadow roll-off
        exposureScale = 1.13f,
        toeStrength = 0.25f,
        contrast = 1.34f,
        pivot = 0.45f,
        shoulderRollOff = 0.20f,
        blackFloor = 0.008f,
        whitePoint = 0.995f,
        // Fine-to-medium ISO 200 grain: slightly grittier than Kodak ColorPlus 200, smoother than Phoenix 200
        grainStrength = 0.101f,
        grainClumpMix = 0.25f,
        grainDensityCells = 1010.0f,
        colorGrainChroma = 0.22f,
        // Crisp ISO 200 sharpness + characteristic glowy bright sunlight highlight bloom
        acutance = 0.25f,
        bloomStrength = 0.17f,
        bloomThreshold = 0.77f,
        halationTintR = 1.00f,
        halationTintG = 0.84f,
        halationTintB = 0.66f,
        vignetteStrength = 0.18f,
        // Signature Lucky C200 color response: blazing clean reds/oranges/yellows, cooler cyan blues
        colorMatrix = LUCKY_C200_DYE_MATRIX,
        channelGammaR = 0.98f, // Vivid warm reds & oranges without muddying neutral grays
        channelGammaG = 1.00f, // Clean deep greens
        channelGammaB = 1.01f, // Subtler, cooler blues
        saturation = 1.23f,
        warmYellowShift = 0.26f, // Rich warm golden-amber & copper yellows/oranges
        cyanSkyBias = 0.30f,     // Cool airy cyan-aquamarine skies seen across coastal & winter scans
        // Signature cool dark forest-green / teal shadow floor (measured G > B > R across scans)
        shadowTintR = 0.000f,
        shadowTintG = 0.016f,
        shadowTintB = 0.009f,
        // Faint warm-rosy sunlight midtone presence (The Darkroom: warm tones + subtle magenta edge)
        midtoneTintR = 0.006f,
        midtoneTintG = -0.001f,
        midtoneTintB = -0.003f,
        // Crisp, slightly warm bright daylight highlights
        paperTintR = 1.010f,
        paperTintG = 1.000f,
        paperTintB = 0.984f
    )
}
