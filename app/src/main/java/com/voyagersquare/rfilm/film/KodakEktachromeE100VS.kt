package com.voyagersquare.rfilm.film

/**
 * Calibrated Kodak Professional Ektachrome E100VS ("Vivid Saturation") emulation profile
 * (ISO 100, E-6 daylight color reversal / slide transparency film).
 *
 * Calibration sources:
 * 1. Official Kodak Publication E-163 Technical Data Sheet (Sep 2005):
 *    - Nominal speed ISO 100/21°, Process E-6, daylight-balanced 5500K
 *    - Kodak Color Amplifying Technology: vivid, saturated colors while maintaining a neutral gray scale
 *    - KODAK T-GRAIN® tabular emulsion: Diffuse RMS Granularity = 11 (very fine, visibly more tactile
 *      than Fujichrome Velvia 50's RMS 9) with high resolving sharpness
 *    - Tight ±½ EV slide exposure latitude with true neutral blacks & clean sunlight handling
 * 2. Field reviews (EMULSIVE & Bjørn Rørslett / naturfotograf.com):
 *    - True jet blacks (without Fuji's slight green/blue shadow cast), moderate-high slide contrast
 *      that spans harsh sunlight to deep shadows slightly more gracefully than Velvia 50
 *    - Slightly warmer neutral gray balance, blazing Kodak reds/yellows, electric cerulean-cobalt blues,
 *      and accurate natural greens (less blue-emerald exaggerated than Velvia 50)
 * 3. Direct visual, histogram & 4x zoomed grain inspection of 11 real Kodak Ektachrome E100VS scans
 *    (Joshua Tree, Hong Kong street, Tokyo VW garage, NYC Fire Exit, Lisbon rooftops, Harpa glass,
 *    swimming pool, sunlit portraits & red dahlia):
 *    - True deep blacks (14–42% < 5% luma), explosive fire-engine reds, canary yellows, electric pool/sky
 *      blues, golden sunlit skin tones, and crisp tactile T-GRAIN texture in skies & smooth bokeh
 */
object KodakEktachromeE100VS {
    const val ID = "kodak_ektachrome_e100vs"

    /**
     * Kodak Color Amplifying Technology inter-image dye matrix (strictly row-normalized to 1.00):
     * - Strongly amplifies blazing Kodak reds/oranges/yellows and electric azure-cobalt blues
     * - Keeps greens crisp and natural while preserving Kodak's neutral gray scale
     */
    private val E100VS_DYE_MATRIX = floatArrayOf(
         1.20f, -0.13f, -0.07f,
        -0.06f,  1.11f, -0.05f,
        -0.06f, -0.05f,  1.11f
    )

    val Profile = FilmProfile(
        id = ID,
        code = "E100VS",
        displayName = "KODAK EKTACHROME E100VS",
        fileTag = "E100VS",
        subtitle = "E-6 SLIDE · ISO 100",
        nominalIso = 100,
        minIso = 100,
        maxIso = 100,
        isColor = true,
        accentColorArgb = 0xFF1F78D1, // Iconic Kodak Ektachrome electric cobalt-blue canister accent
        // Tight ±½ EV E-6 slide curve: true deep blacks, punchy contrast slightly more open than Velvia 50
        exposureScale = 1.13f,
        toeStrength = 0.25f,
        contrast = 1.46f,
        pivot = 0.46f,
        shoulderRollOff = 0.18f,
        blackFloor = 0.004f,
        whitePoint = 0.996f,
        // KODAK T-GRAIN® RMS 11 very-fine slide grain (visibly more tactile than Velvia 50's RMS 9)
        grainStrength = 0.072f,
        grainClumpMix = 0.18f,
        grainDensityCells = 1420.0f,
        colorGrainChroma = 0.16f,
        // High T-GRAIN edge sharpness & clean E-6 anti-halation highlight control
        acutance = 0.31f,
        bloomStrength = 0.07f,
        bloomThreshold = 0.86f,
        halationTintR = 1.00f,
        halationTintG = 0.98f,
        halationTintB = 0.96f,
        vignetteStrength = 0.18f,
        // Vivid Saturation ("VS") Kodak color science: blazing reds/yellows, electric cerulean blues, warm neutral grays
        colorMatrix = E100VS_DYE_MATRIX,
        channelGammaR = 0.95f,
        channelGammaG = 0.99f,
        channelGammaB = 0.98f,
        saturation = 1.42f,
        warmYellowShift = 0.18f, // Vivid canary/sunflower yellows & golden sunlight warmth
        cyanSkyBias = 0.18f,     // Electric cerulean/azure Kodak Ektachrome skies & pool water
        // True neutral jet blacks (zero Fuji green-gray shadow cast)
        shadowTintR = 0.001f,
        shadowTintG = 0.001f,
        shadowTintB = 0.002f,
        // Subtle warm Kodak 18%-gray midtone richness
        midtoneTintR = 0.005f,
        midtoneTintG = 0.001f,
        midtoneTintB = -0.004f,
        // Crisp light-table white highlights with trace golden clarity
        paperTintR = 1.006f,
        paperTintG = 1.001f,
        paperTintB = 0.990f
    )
}
