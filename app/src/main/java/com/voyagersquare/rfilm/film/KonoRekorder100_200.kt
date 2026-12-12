package com.voyagersquare.rfilm.film

/**
 * Calibrated KONO! REKORDER 100-200 emulation profile (35mm repurposed panchromatic
 * optical sound-recording black & white film, ISO 100–200).
 *
 * Calibration sources:
 * 1. Official KONO Manufaktur® technical details (https://konomanufaktur.com/shopnow/kono-rekorder-100-200-35mm-film):
 *    - Originally manufactured as 35mm optical sound-recording film, never intended for still photography
 *    - Panchromatic B&W negative emulsion, ISO 100–200 flexible speed (standard B&W process)
 *    - High graphic contrast with deep obsidian blacks, crisp brilliant whites, and unpredictable
 *      factory pre-exposed numbers, letters, and technical sync marks across frames
 * 2. Direct visual & 4x zoomed grain/histogram analysis of 7 real KONO! REKORDER 100-200 scans:
 *    - Dramatic high-contrast S-curve: 18–33% deep ink shadows (p1 = 0.020–0.047) and snapping
 *      brilliant paper whites (p95–p99 = 0.969–0.988), clearly punchier than Tri-X 400 and Potsdam Kino 100
 *    - Tight, fine, high-resolving technical silver-halide grain (4x flat-wall HP std 0.0126–0.0157),
 *      smooth and silky across plaster/sky midtones with high micro-acutance on architectural edges
 *    - Subtle bright-edge silver halation around high-contrast white signs, arches, and backlit roofs
 *    - Pure crisp neutral silver-gelatin base with tiny cool-silver studio clarity
 */
object KonoRekorder100_200 {
    const val ID = "kono_rekorder_100_200"

    /** Default ISO 100 technical sound-recording rating (user can toggle live between ISO 100 and 200). */
    val Profile = FilmProfile(
        id = ID,
        code = "REKORDER",
        displayName = "KONO! REKORDER 100-200",
        fileTag = "KONOREKORDER",
        subtitle = "B&W SOUND · ISO 100–200",
        nominalIso = 100,
        minIso = 100,
        maxIso = 200,
        isColor = false,
        accentColorArgb = 0xFFD6DCE2, // Stark silver-white graphic sound-recording film badge
        // Panchromatic sound-recording spectral response: dramatic dark skies & foliage, crisp stone/concrete
        spectralRed = 0.32f,
        spectralGreen = 0.52f,
        spectralBlue = 0.16f,
        // Steep graphic sound-recording H&D curve: deep obsidian blacks, sculpted midtones, snapping crisp whites
        exposureScale = 1.16f,
        toeStrength = 0.30f,
        contrast = 1.62f,
        pivot = 0.47f,
        shoulderRollOff = 0.16f,
        blackFloor = 0.005f,
        whitePoint = 0.996f,
        // Fine, tightly knit technical sound-recording silver grain (very clean & silky on flat gray surfaces)
        grainStrength = 0.076f,
        grainClumpMix = 0.18f,
        grainDensityCells = 1380.0f,
        colorGrainChroma = 0.0f,
        // High optical resolving power (soundtrack acutance) + subtle bright-edge silver halation
        acutance = 0.32f,
        bloomStrength = 0.17f,
        bloomThreshold = 0.78f,
        halationTintR = 1.0f,
        halationTintG = 1.0f,
        halationTintB = 1.0f,
        vignetteStrength = 0.22f,
        // Pure neutral crisp silver-gelatin print base (trace cool technical clarity)
        paperTintR = 0.995f,
        paperTintG = 0.999f,
        paperTintB = 1.004f
    )

    /**
     * Adapts KONO! REKORDER 100-200 between ISO 100 (finer technical grain, slightly wider midtones)
     * and ISO 200 (even punchier graphic contrast, deeper crushed blacks, slightly grittier grain).
     */
    fun profileForIso(iso: Int): FilmProfile {
        val clamped = iso.coerceIn(100, 200)
        return if (clamped >= 200) {
            Profile.copy(
                nominalIso = 200,
                exposureScale = 1.14f,
                toeStrength = 0.34f,
                contrast = 1.72f,
                pivot = 0.48f,
                shoulderRollOff = 0.14f,
                blackFloor = 0.004f,
                whitePoint = 0.997f,
                grainStrength = 0.094f,
                grainClumpMix = 0.23f,
                grainDensityCells = 1190.0f,
                bloomStrength = 0.19f,
                bloomThreshold = 0.76f
            )
        } else {
            Profile.copy(nominalIso = 100)
        }
    }
}
