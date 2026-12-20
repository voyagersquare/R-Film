package com.voyagersquare.rfilm.film

/**
 * Calibrated Kodak Professional Portra 800 emulation profile (ISO 800/30°, daylight C-41 color negative).
 *
 * Calibration sources:
 * 1. Official Kodak Alaris Technical Data E-4040 & Kodak Professional Portra 800 product specs:
 *    - Nominal speed ISO 800/30°, Process C-41, daylight-balanced 5500K with broad mixed-light tolerance
 *    - KODAK T-GRAIN® tabular emulsion & advanced antenna-dye sensitizers: Print Grain Index = 48
 *      (~RMS 13 — refined, organic medium-pronounced high-speed 35mm grain without dirty blotches)
 *    - Lower contrast, exceptionally wide highlight & shadow latitude, natural flattering skin tones,
 *      and slightly richer color punch than Portra 160/400 while staying much softer than Ektar 100
 * 2. Direct visual, histogram & 4x zoomed grain inspection of 15 real Kodak Portra 800 scans
 *    across sunlit portraits, beach rock/skin, cliff/sea shadows, under-bridge concrete, cherry
 *    blossoms, red lighthouse, twilight cityscape/bus, autumn leaves, and warm butter-cream walls:
 *    - TONE CURVE: Virtually zero crushed blacks (soft lifted warm-amber shadow floor) and silky,
 *      creamy highlight roll-off with generous overexposure headroom
 *    - SKIN TONES & COLOR: Unmatched natural rosy-peach skin flattery (never clipped orange),
 *      warm creamy-butter sunlight, clean crimson accents, fresh organic daylight greens, and
 *      airy pastel-cerulean / twilight slate-blue skies
 *    - GRAIN: Distinct, refined ISO 800 organic dye-cloud grain clearly coarser than ISO 100/200
 *      stocks (Ektar 100, SantaColor 100, ColorPlus 200) yet cleaner than consumer 800-speed films
 */
object KodakPortra800 {
    const val ID = "kodak_portra_800"

    /**
     * Kodak Portra 800 professional C-41 portrait dye matrix (strictly row-normalized to 1.00):
     * - Gently separates natural rosy-peach skin tones, clean crimson accents, and organic greens
     * - Preserves soft, airy pastel blues without hyper-saturated slide exaggeration
     */
    private val PORTRA_800_DYE_MATRIX = floatArrayOf(
         1.07f, -0.04f, -0.03f,
        -0.02f,  1.05f, -0.03f,
        -0.02f,  0.03f,  0.99f
    )

    val Profile = FilmProfile(
        id = ID,
        code = "PORTRA 800",
        displayName = "KODAK PORTRA 800",
        fileTag = "PORTRA800",
        subtitle = "C-41 PRO · ISO 800",
        nominalIso = 800,
        minIso = 800,
        maxIso = 800,
        isColor = true,
        accentColorArgb = 0xFFD98A3C, // Iconic Kodak Portra 800 warm amber-terracotta canister accent
        // Lower, creamier portrait contrast with open lifted shadows & silky C-41 highlight headroom
        exposureScale = 1.08f,
        toeStrength = 0.14f,
        contrast = 1.16f,
        pivot = 0.45f,
        shoulderRollOff = 0.38f,
        blackFloor = 0.022f,
        whitePoint = 0.986f,
        // Authentic ISO 800 T-GRAIN® (PGI 48 / ~RMS 13): distinct, organic, refined dye-cloud texture
        grainStrength = 0.108f,
        grainClumpMix = 0.27f,
        grainDensityCells = 920.0f,
        colorGrainChroma = 0.23f,
        // Flattering portrait micro-contrast (smooth on skin) + subtle creamy highlight bloom
        acutance = 0.19f,
        bloomStrength = 0.12f,
        bloomThreshold = 0.80f,
        halationTintR = 1.00f,
        halationTintG = 0.91f,
        halationTintB = 0.78f,
        vignetteStrength = 0.16f,
        // Signature Portra 800 palette: natural skin, warm creamy light, balanced saturation (< Ektar)
        colorMatrix = PORTRA_800_DYE_MATRIX,
        channelGammaR = 0.98f, // Warm flattering skin & rich non-clipped crimson accents
        channelGammaG = 1.00f, // Natural organic daylight & foliage greens
        channelGammaB = 1.02f, // Gentle warmth with airy pastel-cerulean skies
        saturation = 1.11f,
        warmYellowShift = 0.10f, // Soft butter-cream & golden sunlight warmth
        cyanSkyBias = 0.09f,     // Airy pastel daylight & twilight sky tones
        // Signature softer, warmer Portra 800 shadow floor (open warm-amber/rosy dark tones)
        shadowTintR = 0.017f,
        shadowTintG = 0.012f,
        shadowTintB = 0.006f,
        // Faint flattering rosy-warm midtone richness for portraits
        midtoneTintR = 0.005f,
        midtoneTintG = 0.002f,
        midtoneTintB = -0.004f,
        // Creamy warm-ivory sunlit highlights
        paperTintR = 1.010f,
        paperTintG = 1.002f,
        paperTintB = 0.982f
    )
}
