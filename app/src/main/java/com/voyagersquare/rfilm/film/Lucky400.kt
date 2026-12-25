package com.voyagersquare.rfilm.film

/**
 * Calibrated Lucky 400 (Lucky Color 400 / C400) emulation profile
 * (ISO 400/27°, modern daylight C-41 color negative film from Lucky Film Group).
 *
 * Calibration sources:
 * 1. Independent 35mmc field reviews & comparisons against Kodak UltraMax 400 / Lucky C200:
 *    - Nominal ISO 400 (true high sensitivity ~0.5 stop livelier than UltraMax 400), standard C-41
 *    - Noticeably golden-yellow warm daylight balance (distinct from Lucky C200's cooler shadows
 *      and reddish cast), higher contrast with tighter highlight latitude, and slight warm halation
 *    - Coarser, classic expressive consumer ISO 400–800 grain structure (clearly more tactile than
 *      Lucky C200 / Kodak ColorPlus 200, cleaner than ORWO NC400)
 * 2. Direct visual, histogram & 4x zoomed grain inspection of 41 real Lucky 400 reference photos
 *    (31 Drive scans + 10 Badlands/Wall Drug/Dolomites screenshots):
 *    - YELLOWS & REDS: Vivid mustard-gold / sunflower yellows and fiery warm vermilion-terracotta
 *      reds paired with an unmistakable warm sunlit daylight glow
 *    - LIFTED COBALT-NAVY SHADOWS: Deep shadows are visibly lifted (never pure jet black) and carry
 *      a signature cool cobalt-navy / slate-indigo blue cast (measured B >> G > R, Hue ~222°–232°
 *      in deep tree, barn, doorway, and cast shadows; shifting dark pine foliage toward ~187°
 *      blue-teal and red-orange clay shadows toward muted indigo-violet)
 *    - COOL TONES: Muted vintage petrol-cyan / turquoise skies and rich warm-earthy sunlit foliage
 */
object Lucky400 {
    const val ID = "lucky_400"

    /**
     * Lucky 400 (C400) daylight C-41 dye matrix (strictly row-normalized to 1.00):
     * - Elevates fiery vermilion-terracotta reds and luminous golden yellows/greens
     * - Gently subdues and shifts blues toward vintage petrol-cyan skies
     */
    private val LUCKY_400_DYE_MATRIX = floatArrayOf(
         1.19f, -0.10f, -0.09f,
        -0.01f,  1.08f, -0.07f,
        -0.05f,  0.14f,  0.91f
    )

    val Profile = FilmProfile(
        id = ID,
        code = "LUCKY 400",
        displayName = "LUCKY 400",
        fileTag = "LUCKY400",
        subtitle = "C-41 COLOR · ISO 400",
        nominalIso = 400,
        minIso = 400,
        maxIso = 400,
        isColor = true,
        accentColorArgb = 0xFFE89B2D, // Iconic Lucky 400 warm golden-amber canister accent
        // Higher punchy contrast with visibly lifted non-black shadow floor & tighter highlight shoulder
        exposureScale = 1.16f,
        toeStrength = 0.22f,
        contrast = 1.38f,
        pivot = 0.45f,
        shoulderRollOff = 0.19f,
        blackFloor = 0.048f,
        whitePoint = 0.994f,
        // Expressive classic ISO 400–800 consumer C-41 grain (coarser than Lucky C200, tactile & organic)
        grainStrength = 0.114f,
        grainClumpMix = 0.29f,
        grainDensityCells = 890.0f,
        colorGrainChroma = 0.25f,
        // Good classic 400-speed acutance + slight warm golden-red highlight halation
        acutance = 0.23f,
        bloomStrength = 0.18f,
        bloomThreshold = 0.76f,
        halationTintR = 1.00f,
        halationTintG = 0.86f,
        halationTintB = 0.62f,
        vignetteStrength = 0.19f,
        // Signature Lucky 400 color science: vivid golden yellows, fiery terracotta reds, petrol-cyan skies
        colorMatrix = LUCKY_400_DYE_MATRIX,
        channelGammaR = 0.97f, // Rich warm vermilion-terracotta reds & sun-kissed skin
        channelGammaG = 0.99f, // Luminous golden yellows & earthy foliage
        channelGammaB = 1.02f, // Preserves blue shadow density while keeping highlights warm daylight
        saturation = 1.26f,
        warmYellowShift = 0.34f, // Signature vibrant mustard-gold & sunflower yellows
        cyanSkyBias = 0.34f,     // Muted vintage petrol-cyan / turquoise skies
        // Signature lifted deep cobalt-navy / slate-indigo shadow floor (measured B >> G > R, H ~224°)
        shadowTintR = 0.006f,
        shadowTintG = 0.054f,
        shadowTintB = 0.192f,
        // Counter-balanced warm golden-amber daylight midtones (split-tone contrast vs cool shadows)
        midtoneTintR = 0.012f,
        midtoneTintG = 0.004f,
        midtoneTintB = -0.026f,
        // Warm sunlit cream highlights
        paperTintR = 1.016f,
        paperTintG = 1.006f,
        paperTintB = 0.954f
    )
}
