package com.voyagersquare.rfilm.film

/**
 * Calibrated AgfaPhoto Vista Plus 200 / Agfa Vista 200 (ISO 200, C-41 daylight color negative).
 *
 * Calibration sources:
 * 1. AgfaPhoto Vista Plus 200 Technical Datasheet (485.pdf):
 *    - Nominal ISO 200 daylight-balanced C-41 negative with >9 stops wide exposure latitude
 *    - New Super Uniform Fine Grain technology: uniform fine-to-medium ISO 200 grain & good sharpness
 *    - Saturated warm everyday colors emphasizing reds & greens with natural skin reproduction
 * 2. Visual inspection of 6 full-resolution Filmtypes / Flickr reference frames (daylight streets,
 *    foliage, portraits, indoor wood, and backlit golden-hour sunset):
 *    - Punchy warm scarlet-vermilion reds & lively fresh grass/emerald greens
 *    - Soft-to-moderate forgiving contrast (gentler than Ektar 100 / Phoenix 200) with open midtones
 *    - Clean neutral-to-faintly-cool shadows and creamy warm-white highlight roll-off
 *    - Crisp, uniform fine-medium luma grain in bright areas with subtle fine chroma in dim shadows
 */
object AgfaVista200 {
    /**
     * Warm everyday Agfa Vista 200 dye matrix (strictly row-normalized to 1.0):
     * - Emphasizes warm scarlet-reds & lively emerald-grass greens while keeping skin tones natural
     */
    private val VISTA_DYE_MATRIX = floatArrayOf(
         1.10f, -0.07f, -0.03f,
        -0.04f,  1.08f, -0.04f,
        -0.02f,  0.02f,  1.00f
    )

    val Profile = FilmProfile(
        id = "agfa_vista_200",
        code = "VISTA 200",
        displayName = "AGFA VISTA 200",
        fileTag = "VISTA200",
        subtitle = "C-41 COLOR · ISO 200",
        nominalIso = 200,
        isColor = true,
        accentColorArgb = 0xFF4EB872, // Fresh Agfa Vista emerald green
        // Soft-to-moderate contrast & >9-stop forgiving latitude (open shadows + wide creamy shoulder)
        exposureScale = 1.14f,
        toeStrength = 0.17f,
        contrast = 1.24f,
        pivot = 0.45f,
        shoulderRollOff = 0.30f,
        blackFloor = 0.015f,
        whitePoint = 0.992f,
        // New Super Uniform Fine Grain (ISO 200): uniform fine-medium texture between Ektar & Phoenix
        grainStrength = 0.088f,
        grainClumpMix = 0.22f,
        grainDensityCells = 1140.0f,
        colorGrainChroma = 0.18f,
        // Crisp everyday sharpness & gentle warm golden-hour highlight bloom
        acutance = 0.23f,
        bloomStrength = 0.14f,
        bloomThreshold = 0.78f,
        halationTintR = 1.00f,
        halationTintG = 0.88f,
        halationTintB = 0.72f,
        vignetteStrength = 0.16f,
        // Warm, nostalgic everyday saturation with scarlet-red & fresh-green emphasis
        colorMatrix = VISTA_DYE_MATRIX,
        channelGammaR = 0.98f, // Warm inviting reds without harsh magenta skin cast
        channelGammaG = 0.99f, // Lively fresh foliage greens
        channelGammaB = 1.03f, // Gently warm everyday sunlight feel
        saturation = 1.18f,
        warmYellowShift = 0.14f,
        cyanSkyBias = 0.08f,
        // Clean neutral-to-faintly-cool shadow floor
        shadowTintR = 0.002f,
        shadowTintG = 0.006f,
        shadowTintB = 0.005f,
        // Subtle creamy warm-white highlight print tint
        paperTintR = 1.020f,
        paperTintG = 1.008f,
        paperTintB = 0.962f
    )
}
