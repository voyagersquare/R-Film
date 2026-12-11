package com.voyagersquare.rfilm.film

/**
 * Calibrated HARMAN Phoenix II (ISO 200/24°, 2nd-generation maskless C-41 color negative film).
 *
 * Calibration sources:
 * 1. Official HARMAN Technology Phoenix II Technical Data Sheet (Jul 2025):
 *    - 2nd-generation newly redesigned daylight C-41 emulsion on 0.125 mm (5-mil) acetate base
 *    - Maskless purple/magenta developed negative base (no orange mask), DX-coded ISO 200/24°
 *    - More balanced contrast, finer grain, wider exposure latitude & better shadow/highlight retention
 *      than original Phoenix 200, while preserving unmistakable experimental analog character
 * 2. Direct visual & pixel-level inspection of 12 real HARMAN Phoenix II photographs across bright
 *    sunlight, cobalt skies, foliage, indoor backlit windows, live stage lighting, architecture,
 *    and portraits, cross-referenced with Blue Moon Camera Codex & Kamerastore reviews:
 *    - Hyper-vivid electric cobalt/periwinkle skies & deep blues (minimal cyan shift vs Gen 1)
 *    - Punchy tangerine-oranges, corals, warm golden yellows & deep emerald-pine greens
 *    - Subtle cool-rose/lilac maskless-base undertone in clean neutrals & bright highlights
 *      (eliminating Gen 1's heavy yellow-ivory cast and muddy olive shadows)
 *    - Deep anchored shadows with subtle cool slate-indigo/teal undertone
 *    - Controlled warm golden-yellow / amber halation around intense backlit highlights
 *    - Tighter, finer 35mm grain than Gen 1 yet unmistakably tactile & alive across skies and midtones
 */
object HarmanPhoenixII200 {
    /**
     * 2nd-generation maskless HARMAN C-41 dye matrix (strictly row-normalized to 1.0):
     * - Delivers blazing tangerine-oranges & corals without muddy yellow crossover
     * - Renders crisp pine/emerald greens and electric royal-cobalt/periwinkle blues
     */
    private val PHOENIX_II_DYE_MATRIX = floatArrayOf(
         1.14f, -0.09f, -0.05f,
        -0.04f,  1.05f, -0.01f,
        -0.05f, -0.03f,  1.08f
    )

    val Profile = FilmProfile(
        id = "harman_phoenix_ii_200",
        code = "PHX II",
        displayName = "HARMAN PHOENIX II",
        fileTag = "PHOENIXII200",
        subtitle = "C-41 COLOR · ISO 200",
        nominalIso = 200,
        isColor = true,
        accentColorArgb = 0xFF9C4DF4, // Signature Phoenix II purple/magenta maskless-base accent
        // Better-balanced contrast & wider highlight/shadow latitude than Gen 1, yet still deep & punchy
        exposureScale = 1.11f,
        toeStrength = 0.25f,
        contrast = 1.40f,
        pivot = 0.45f,
        shoulderRollOff = 0.23f,
        blackFloor = 0.012f,
        whitePoint = 0.994f,
        // Finer, tighter 35mm grain than Gen 1 (885 vs 756 cells), still unmistakably gritty & analog
        grainStrength = 0.122f,
        grainClumpMix = 0.31f,
        grainDensityCells = 885.0f,
        colorGrainChroma = 0.29f,
        // Improved acutance + signature subtle warm golden-yellow/amber halation (less intense than Gen 1)
        acutance = 0.22f,
        bloomStrength = 0.28f,
        bloomThreshold = 0.75f,
        halationTintR = 1.00f,
        halationTintG = 0.68f,
        halationTintB = 0.16f,
        vignetteStrength = 0.20f,
        // 2nd-gen maskless C-41 color science: electric cobalt blues, punchy oranges/yellows, natural skin
        colorMatrix = PHOENIX_II_DYE_MATRIX,
        channelGammaR = 0.96f,
        channelGammaG = 1.01f,
        channelGammaB = 0.98f,
        saturation = 1.29f,
        warmYellowShift = 0.18f,
        cyanSkyBias = 0.02f, // Preserves deep royal-cobalt skies (unlike Gen 1's cyan-teal bias)
        // Deep anchored shadows with subtle cool slate-indigo/teal undertone (measured across 12 scans)
        shadowTintR = 0.002f,
        shadowTintG = 0.006f,
        shadowTintB = 0.010f,
        // Ultra-subtle magenta/lilac maskless-base nuance in neutral midtones
        midtoneTintR = 0.005f,
        midtoneTintG = -0.004f,
        midtoneTintB = 0.004f,
        // Clean, crisp highlights with faintest warm-blush neutrality (no heavy Gen 1 yellow cast)
        paperTintR = 1.014f,
        paperTintG = 1.000f,
        paperTintB = 1.002f
    )
}
