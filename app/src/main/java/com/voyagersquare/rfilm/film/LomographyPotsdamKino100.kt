package com.voyagersquare.rfilm.film

/**
 * Calibrated Lomography Potsdam Kino 100 (B&W ISO 100 German cinema negative, cut from
 * Filmotec ORWO UN54 panchromatic motion-picture stock).
 *
 * Calibration sources:
 * 1. Filmotec ORWO Universal Negative UN54 Technical Data Sheet:
 *    - Nominal ISO 100 (triacetate base, silver-rich panchromatic emulsion, non-DX 35mm)
 *    - Fine RMS granularity = 12 (vs Tri-X 400 RMS = 17) with tight, uniform crystal structure
 *    - High modulation transfer factor (MTF >= 0.80) for crisp cinematic acutance
 *    - Recommended negative gradient 0.65 (D-96) with strong Dmax density & wide latitude
 * 2. Visual inspection of Lomography Potsdam Kino 100 gallery (popular shots across direct sun,
 *    overcast landscapes, architecture, and portraits):
 *    - Strong, bold cinema contrast with deep inky blacks (high Dmax) and creamy, silky midtone
 *      gradations + graceful highlight roll-off in overcast/misty scenes
 *    - Classic cinema panchromatic spectral response: moderately deeper blue skies in sunlight,
 *      luminous smooth skin tones, and deep contrasty foliage
 */
object LomographyPotsdamKino100 {
    val Profile = FilmProfile(
        id = "lomography_potsdam_kino_100",
        code = "KINO 100",
        displayName = "POTSDAM KINO 100",
        fileTag = "POTSDAM100",
        subtitle = "B&W CINE · ISO 100",
        nominalIso = 100,
        isColor = false,
        accentColorArgb = 0xFF8FB4D8, // Cool German cinema silver-blue
        // Classic cinema panchromatic weights (ORWO UN54): deeper sunlit skies, smooth luminous skin
        spectralRed = 0.34f,
        spectralGreen = 0.50f,
        spectralBlue = 0.16f,
        // Bold New German Cinema H&D curve: high Dmax blacks, strong contrast, wide silky shoulder
        exposureScale = 1.14f,
        toeStrength = 0.24f,
        contrast = 1.44f,
        pivot = 0.46f,
        shoulderRollOff = 0.29f,
        blackFloor = 0.009f,
        whitePoint = 0.994f,
        // Very fine, tight ISO 100 motion-picture silver grain (RMS 12 vs Tri-X 400 RMS 17)
        grainStrength = 0.082f,
        grainClumpMix = 0.20f,
        grainDensityCells = 1320.0f,
        colorGrainChroma = 0.0f,
        // High MTF (>= 0.80) crisp cinematic sharpness & tight anti-halation highlight control
        acutance = 0.28f,
        bloomStrength = 0.10f,
        bloomThreshold = 0.82f,
        halationTintR = 1.0f,
        halationTintG = 1.0f,
        halationTintB = 1.0f,
        vignetteStrength = 0.19f,
        // Subtle cool silver-gelatin cinema print neutrality
        paperTintR = 0.992f,
        paperTintG = 0.998f,
        paperTintB = 1.008f
    )
}
