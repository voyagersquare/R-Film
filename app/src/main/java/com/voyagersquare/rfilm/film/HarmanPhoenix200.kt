package com.voyagersquare.rfilm.film

/**
 * Calibrated HARMAN Phoenix 200 (ISO 200, experimental maskless C-41 colour negative) profile.
 *
 * Calibration sources:
 * 1. HARMAN Technology Technical Data Sheet (Nov 2023 / Sep 2024)
 * 2. Forensic analysis of 15 reference photographs across daylight, sunset, overcast, indoor,
 *    and backlit scenes, plus daylight field calibration on Xiaomi 17T Pro.
 */
object HarmanPhoenix200 {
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
        accentColorArgb = 0xFFE85630,
        // Steep, slide-like experimental C-41 characteristic curve (narrower latitude, deep blacks)
        exposureScale = 1.08f,
        toeStrength = 0.28f,
        contrast = 1.50f,
        pivot = 0.45f,
        shoulderRollOff = 0.17f,
        blackFloor = 0.014f,
        whitePoint = 0.992f,
        // Bold, coarse 35mm Phoenix C-41 chromatic dye-cloud grain (fine-tuned -10% size & intensity)
        grainStrength = 0.135f,
        grainClumpMix = 0.38f,
        grainDensityCells = 756.0f,
        colorGrainChroma = 0.38f,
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
        channelGammaR = 0.96f,
        channelGammaG = 1.01f,
        channelGammaB = 1.07f,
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
