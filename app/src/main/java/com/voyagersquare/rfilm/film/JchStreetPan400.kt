package com.voyagersquare.rfilm.film

/**
 * Calibrated JCH StreetPan 400 (Japan Camera Hunter StreetPan 400 — reborn Agfa-Gevaert
 * high-speed traffic-surveillance panchromatic B&W negative coated on a 100µm clear polyester base).
 *
 * Calibration sources:
 * 1. Official Japan Camera Hunter announcement & technical specifications + The Darkroom /
 *    Keith Wee field reviews:
 *    - Nominal ISO 400 (DX 868400), practical exposure range ISO 200–800 (200 pull for softer
 *      highlights/open shadows, 400 nominal charcoal street punch, 800 gritty night/street push)
 *    - Extended red / near-infrared spectral sensitivity up to 750 nm: cuts atmospheric haze,
 *      deepens blue skies dramatically, and renders skin tones & warm red accents luminous and smooth
 *    - Two-layer emulsion architecture with zero halation: crisp, etching-like high-contrast edges
 *      and remarkably clean, fine-to-medium tight salt-and-pepper grain (less clumpy than Tri-X 400)
 * 2. Direct visual, histogram & 4x zoomed grain inspection of 11 real JCH StreetPan 400 scans
 *    across sunlit alleys, dramatic clouds/rivers, Japanese street scenes, portraits, classic cars,
 *    and geometric colonnade shadows:
 *    - Rich charcoal obsidian blacks (13–33.5% pixels < 5% luma), crisp brilliant whites, zero
 *      bright-edge halation around overhead power lines & sunlit edges
 *    - Crisp, uniform sandy/salt-and-pepper ISO 400 grain clearly finer & less clumpy than Tri-X 400,
 *      while visibly more tactile than ISO 100 cinema stocks (Potsdam Kino 100)
 */
object JchStreetPan400 {
    const val ID = "jch_streetpan_400"

    /** Nominal ISO 400 street-surveillance profile (user can rate live at ISO 200, 400, or 800). */
    val Profile = FilmProfile(
        id = ID,
        code = "STREETPAN",
        displayName = "JCH STREETPAN 400",
        fileTag = "STREETPAN400",
        subtitle = "B&W 750nm · ISO 200–800",
        nominalIso = 400,
        minIso = 200,
        maxIso = 800,
        isColor = false,
        accentColorArgb = 0xFFC9342B, // Iconic Japan Camera Hunter crimson-red & charcoal box accent
        // Extended red / near-IR (750nm) panchromatic weights: dramatic dark skies, luminous skin & reds
        spectralRed = 0.48f,
        spectralGreen = 0.42f,
        spectralBlue = 0.10f,
        // High-contrast street H&D curve: rich charcoal blacks, punchy midtones, crisp etching-like whites
        exposureScale = 1.15f,
        toeStrength = 0.29f,
        contrast = 1.54f,
        pivot = 0.46f,
        shoulderRollOff = 0.20f,
        blackFloor = 0.005f,
        whitePoint = 0.996f,
        // Two-layer ISO 400 emulsion: crisp, tight salt-and-pepper grain (less clumpy than Tri-X 400)
        grainStrength = 0.112f,
        grainClumpMix = 0.21f,
        grainDensityCells = 1180.0f,
        colorGrainChroma = 0.0f,
        // Etching-like edge sharpness with virtually zero halation (confirmed across power-line scans)
        acutance = 0.33f,
        bloomStrength = 0.02f,
        bloomThreshold = 0.92f,
        halationTintR = 1.0f,
        halationTintG = 1.0f,
        halationTintB = 1.0f,
        vignetteStrength = 0.20f,
        // Crisp neutral charcoal-silver polyester base neutrality
        paperTintR = 0.997f,
        paperTintG = 0.999f,
        paperTintB = 1.002f
    )

    /**
     * Adapts JCH StreetPan 400 across its practical rating range:
     * - ISO 200 (1-stop pull): open shadows, gentler portrait contrast, finer two-layer grain
     * - ISO 400 (nominal): iconic high-contrast charcoal street look with crisp salt-and-pepper grain
     * - ISO 800 (1-stop push): starker nocturnal/street contrast, deeper crushed blacks, grittier grain
     */
    fun profileForIso(iso: Int): FilmProfile {
        val clamped = iso.coerceIn(200, 800)
        return when {
            clamped <= 200 -> Profile.copy(
                nominalIso = 200,
                exposureScale = 1.16f,
                toeStrength = 0.24f,
                contrast = 1.42f,
                pivot = 0.45f,
                shoulderRollOff = 0.26f,
                blackFloor = 0.008f,
                grainStrength = 0.096f,
                grainClumpMix = 0.18f,
                grainDensityCells = 1280.0f
            )
            clamped >= 800 -> Profile.copy(
                nominalIso = 800,
                exposureScale = 1.13f,
                toeStrength = 0.33f,
                contrast = 1.66f,
                pivot = 0.47f,
                shoulderRollOff = 0.16f,
                blackFloor = 0.004f,
                grainStrength = 0.130f,
                grainClumpMix = 0.25f,
                grainDensityCells = 1040.0f
            )
            else -> Profile.copy(nominalIso = 400)
        }
    }
}
