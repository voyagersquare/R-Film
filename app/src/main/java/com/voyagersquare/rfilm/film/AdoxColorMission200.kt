package com.voyagersquare.rfilm.film

/**
 * Calibrated ADOX Color Mission 200 (ISO 200, C-41 limited-edition European color negative).
 *
 * Calibration sources:
 * 1. Direct visual & pixel-level inspection of 9 Lomography ADOX Color Mission 200 photographs
 *    (garages, Berlin street, Alpine chapels, snow road, lanterns, sunlit wood portrait):
 *    - Bold, punchy high contrast with deep anchored charcoal blacks and bright, luminous glowing
 *      highlights (sunlit white chapel walls, radiant skin highlights, creamy clouds)
 *    - Electric, highly pronounced scarlet-crimson reds & fiery oranges that pop dramatically
 *      against deep royal-cobalt blue skies and warm olive-to-mint greens
 *    - Subtle warm peachy-cream overall highlight/midtone glow (measured R > G,B in highlights)
 *    - Airy, sandy, tactile 35mm ISO 200 grain visible across skies, reds, and shadows
 * 2. Blue Moon Camera Codex (11 Kodak HR500 1:1 scans) & official ADOX release notes (adox.de):
 *    - ISO 200/24°, standard C-41 orange-mask base, no DX code, motion-picture sprockets
 *    - "Delicately vibrant tones, minty greens, peachy reds, airy grain"
 */
object AdoxColorMission200 {
    /**
     * Punchy European C-41 dye matrix (strictly row-normalized to 1.0):
     * - Delivers ADOX Color Mission's unmistakable blazing scarlet-reds & oranges
     * - Preserves mint-teal & warm olive foliage alongside pure deep royal-cobalt skies
     */
    private val COLOR_MISSION_DYE_MATRIX = floatArrayOf(
         1.16f, -0.11f, -0.05f,
        -0.05f,  1.06f, -0.01f,
        -0.03f,  0.02f,  1.01f
    )

    val Profile = FilmProfile(
        id = "adox_color_mission_200",
        code = "MISSION",
        displayName = "ADOX COLOR MISSION",
        fileTag = "COLORMISSION200",
        subtitle = "C-41 COLOR · ISO 200",
        nominalIso = 200,
        isColor = true,
        accentColorArgb = 0xFFE66783, // Signature peachy-coral / scarlet-rose accent
        // Bold, crisp high contrast: deep rich blacks + bright, luminous glowing highlights
        exposureScale = 1.16f,
        toeStrength = 0.27f,
        contrast = 1.46f,
        pivot = 0.45f,
        shoulderRollOff = 0.19f,
        blackFloor = 0.009f,
        whitePoint = 0.996f,
        // "Airy" sandy tactile 35mm grain (clearly visible in skies, reds & shadows, finer than Phoenix)
        grainStrength = 0.116f,
        grainClumpMix = 0.28f,
        grainDensityCells = 920.0f,
        colorGrainChroma = 0.22f,
        // Crisp edge bite + subtle luminous highlight glow (no Phoenix red halation)
        acutance = 0.25f,
        bloomStrength = 0.15f,
        bloomThreshold = 0.77f,
        halationTintR = 1.00f,
        halationTintG = 0.93f,
        halationTintB = 0.86f,
        vignetteStrength = 0.19f,
        // Signature blazing reds/oranges, royal-cobalt skies & warm nostalgic vintage tone
        colorMatrix = COLOR_MISSION_DYE_MATRIX,
        channelGammaR = 0.94f, // Explosive pure scarlet-reds & radiant warm skin/wood
        channelGammaG = 0.99f, // Crisp mint-to-olive greens
        channelGammaB = 1.01f, // Deep royal-cobalt blue skies (not cyan-shifted)
        saturation = 1.28f,
        warmYellowShift = 0.16f,
        cyanSkyBias = 0.04f,
        // Deep, clean neutral-warm charcoal shadows
        shadowTintR = 0.005f,
        shadowTintG = 0.003f,
        shadowTintB = 0.004f,
        // Faint nostalgic warm-peachy midtone atmosphere
        midtoneTintR = 0.009f,
        midtoneTintG = 0.002f,
        midtoneTintB = -0.006f,
        // Luminous slightly rosy-peach creamy highlights (measured across 9 Lomography scans)
        paperTintR = 1.028f,
        paperTintG = 1.000f,
        paperTintB = 0.986f
    )
}
