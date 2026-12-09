package com.voyagersquare.rfilm.film

/**
 * Calibrated HARMAN Phoenix 200 (ISO 200, experimental maskless C-41 colour negative) profile.
 *
 * Calibration sources:
 * 1. HARMAN Technology Technical Data Sheet (Nov 2023 / Sep 2024):
 *    - Clear, unmasked base (no orange mask) and no DIR couplers -> steep, slide-like contrast,
 *      narrower exposure latitude, punchy saturation, and strong visible 35mm dye-cloud grain.
 *    - Minimal anti-halation layer -> dramatic red-orange/crimson halation around bright highlights,
 *      specular reflections, and backlit edges.
 * 2. Forensic analysis of 15 reference photographs across daylight, sunset, overcast, indoor,
 *    and backlit scenes:
 *    - Shadows: Deep, decisive blacks with a distinctive dark olive-green bias (measured avg RGB ~19/20/11).
 *    - Warm hues: Fiery vermilion/crimson reds, electric oranges, and golden-amber shifted yellows
 *      (sunflowers, rusty bus, autumn oak, terracotta roofs).
 *    - Greens: Deep emerald/forest greens in shadows with vivid warm-green sunlit foliage.
 *    - Blues & Skies: Rich cobalt blues in clear sky shifting toward cool cyan-teal in bright/overcast skies.
 *    - Highlights: Warm creamy-ivory highlight cast (measured avg RGB ~237/231/211).
 *    - Grain: Bold, coarse, slightly chromatic 35mm C-41 dye clouds clearly visible across skies & walls.
 */
object HarmanPhoenix200 {
    /**
     * Linear-space maskless C-41 dye coupling matrix:
     * - Strengthens fiery reds & warm amber separation
     * - Deepens greens with clean separation from reds
     * - Shifts bright blues subtly toward cool teal-cobalt while keeping deep blues rich
     */
    private val PHOENIX_DYE_MATRIX = floatArrayOf(
         1.14f, -0.06f, -0.05f,
        -0.05f,  1.06f,  0.02f,
        -0.08f,  0.07f,  1.00f
    )

    val Profile = FilmProfile(
        id = "harman_phoenix_200",
        code = "PHX 200",
        displayName = "HARMAN PHOENIX 200",
        fileTag = "PHOENIX200",
        subtitle = "C-41 COLOR · ISO 200",
        nominalIso = 200,
        isColor = true,
        accentColorArgb = 0xFFE85630, // Fiery Phoenix coral-vermilion
        // Steep, slide-like experimental C-41 characteristic curve (narrower latitude, deep blacks)
        exposureScale = 1.07f,
        toeStrength = 0.28f,
        contrast = 1.50f,
        pivot = 0.45f,
        shoulderRollOff = 0.17f,
        blackFloor = 0.014f,
        whitePoint = 0.992f,
        // Bold, coarse 35mm Phoenix dye-cloud grain with chromatic R/G/B variation
        grainStrength = 0.108f,
        grainClumpMix = 0.52f,
        grainDensityCells = 860.0f,
        colorGrainChroma = 0.36f,
        // Crisp edge bite + unmistakable red-orange/crimson anti-halation absence halo
        acutance = 0.18f,
        bloomStrength = 0.44f,
        bloomThreshold = 0.72f,
        halationTintR = 1.00f,
        halationTintG = 0.30f,
        halationTintB = 0.07f,
        vignetteStrength = 0.22f,
        // Maskless C-41 color science
        colorMatrix = PHOENIX_DYE_MATRIX,
        channelGammaR = 0.96f, // Warm glowing red midtones & fiery highlights
        channelGammaG = 1.01f, // Rich punchy greens
        channelGammaB = 1.07f, // Slightly lower blue sensitivity (per Harman datasheet) -> warm balance
        saturation = 1.26f,
        warmYellowShift = 0.22f,
        cyanSkyBias = 0.16f,
        // Signature dark olive-green shadow cast & warm creamy-ivory highlights
        shadowTintR = 0.006f,
        shadowTintG = 0.013f,
        shadowTintB = 0.001f,
        paperTintR = 1.032f,
        paperTintG = 1.004f,
        paperTintB = 0.918f
    )
}
