package com.voyagersquare.rfilm.film

/**
 * Calibrated Fujifilm Fujichrome Provia 100F Professional [RDP III] emulation profile
 * (ISO 100/21°, E-6 / CR-56 daylight color reversal / slide transparency film).
 *
 * Calibration sources:
 * 1. Official Fujifilm Data Sheet AF3-036E — FUJICHROME PROVIA 100F Professional [RDP III]:
 *    - Nominal speed ISO 100/21° (daylight 5500K, E-6 / CR-56 / C6R reversal process)
 *    - World-leading super-fine grain among ISO 100 color reversal films: Diffuse RMS Granularity = 8
 *      (even finer than Velvia 50 RMS 9 and Kodak E100VS RMS 11 via SFSC + MGSC emulsion technology)
 *    - High resolving power: 60 lines/mm (1.6:1) and 140 lines/mm (1000:1)
 *    - Vivid yet faithful color reproduction ("brilliant primaries without sacrificing delicate pastels")
 *    - Smooth, linear highlight-to-shadow gradation with bias-free, brilliant highlights and smooth
 *      skin tones (softer highlight shoulder and gentler contrast than Velvia 50 & E100VS)
 *    - Reciprocity immunity from 1/4000 s up to 128 s; open-shade cool tendency (81A recommended)
 * 2. Direct visual, histogram & flat-patch high-pass grain analysis of 9 real Fujichrome Provia 100F
 *    scans (Thai lacquer pavilion, Auckland twilight skyline, NYC elevated overcast, sunlit ramen bowl,
 *    carnival stands, fairground Ferris wheel, sky-blue banner & border collies, black Cadillac by
 *    ochre facade, and winter dusk snow dunes):
 *    - Ultra-clean microscopic grain (median flat-patch HP = 0.0042, finest in catalog)
 *    - Deep crisp slide blacks (p1 = 0.048–0.140) with Provia's signature subtle cool cyan-sapphire
 *      clarity in overcast/open-shade shadows & winter snow
 *    - Clean luminous azure/periwinkle skies, fresh Fuji foliage greens, faithful crimson lacquer &
 *      golden highlights, and noticeably smoother, truer daylight skin tones than Velvia 50 or E100VS
 */
object FujichromeProvia100F {
    const val ID = "fujichrome_provia_100f"

    /**
     * Fujifilm RDP III faithful inter-image dye matrix (strictly row-normalized to 1.00):
     * - Crisp, true primary separation (rich lacquer reds, fresh Fuji greens, crystalline azure blues)
     * - Deliberately more faithful and restrained than Velvia 50 / E100VS to preserve delicate pastels
     *   and natural daylight skin tones while keeping neutral grays razor-clean
     */
    private val PROVIA_100F_DYE_MATRIX = floatArrayOf(
         1.08f, -0.05f, -0.03f,
        -0.04f,  1.09f, -0.05f,
        -0.03f, -0.02f,  1.05f
    )

    val Profile = FilmProfile(
        id = ID,
        code = "PROVIA 100F",
        displayName = "FUJICHROME PROVIA 100F",
        fileTag = "PROVIA100F",
        subtitle = "E-6 SLIDE · ISO 100",
        nominalIso = 100,
        minIso = 100,
        maxIso = 100,
        isColor = true,
        accentColorArgb = 0xFF00A3E0, // Classic Fujichrome Provia 100F bright cyan-azure accent
        // Refined linear E-6 slide gradation: deep clean blacks with smoother highlights & mid-shadows than Velvia 50
        exposureScale = 1.10f,
        toeStrength = 0.18f,
        contrast = 1.32f,
        pivot = 0.47f,
        shoulderRollOff = 0.23f,
        blackFloor = 0.008f,
        whitePoint = 0.992f,
        // World-finest RMS 8 color reversal grain (finer than Velvia 50 RMS 9 and E100VS RMS 11)
        grainStrength = 0.040f,
        grainClumpMix = 0.09f,
        grainDensityCells = 2050.0f,
        colorGrainChroma = 0.08f,
        // High 140 lp/mm resolving acutance & crisp anti-halation highlight clarity
        acutance = 0.33f,
        bloomStrength = 0.05f,
        bloomThreshold = 0.90f,
        halationTintR = 0.99f,
        halationTintG = 0.99f,
        halationTintB = 1.00f,
        vignetteStrength = 0.15f,
        // Vivid yet faithful Provia 100F color science: refined primaries, delicate pastels, clean skin tones
        colorMatrix = PROVIA_100F_DYE_MATRIX,
        channelGammaR = 0.99f,
        channelGammaG = 0.99f,
        channelGammaB = 0.97f, // Subtle crystalline blue-channel freshness in skies & shade
        saturation = 1.18f,    // Faithful slide brilliance without Velvia 50 / E100VS hyper-saturation
        warmYellowShift = 0.05f,
        cyanSkyBias = 0.14f,   // Luminous Provia azure skies & crisp twilight cyan-blue
        // Signature cool-neutral Provia 100F shadow clarity (matches overcast/shade/snow scans)
        shadowTintR = -0.002f,
        shadowTintG = 0.004f,
        shadowTintB = 0.011f,
        // Cool-neutral precision midtones (datasheet notes 81A warming filter in open shade)
        midtoneTintR = -0.002f,
        midtoneTintG = 0.001f,
        midtoneTintB = 0.004f,
        // Bias-free, brilliant light-table transparency whites with faint cool crispness
        paperTintR = 0.996f,
        paperTintG = 0.999f,
        paperTintB = 1.006f
    )
}
