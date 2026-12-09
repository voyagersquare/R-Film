package com.voyagersquare.rfilm.film

import kotlin.math.pow

/**
 * Parameterized physical & sensitometric model of an analog film stock (B&W or C-41 Color Negative).
 *
 * Designed so new emulsions can be added purely as calibrated data profiles without duplicating
 * GPU shader or Camera2 capture logic.
 */
data class FilmProfile(
    val id: String,
    val code: String,
    val displayName: String,
    val fileTag: String,
    val subtitle: String,
    val nominalIso: Int,
    val isColor: Boolean = false,
    /** Brand accent color (ARGB hex) used for the film canister badge & active markings. */
    val accentColorArgb: Long = 0xFFE5A93C,
    /**
     * Panchromatic spectral sensitivity weights in linear sRGB (used for B&W stocks; sum = 1.0).
     */
    val spectralRed: Float = 0.25f,
    val spectralGreen: Float = 0.48f,
    val spectralBlue: Float = 0.27f,
    /**
     * Characteristic H&D tone curve parameters (applied after linear exposure).
     */
    val exposureScale: Float,
    val toeStrength: Float,
    val contrast: Float,
    val pivot: Float,
    val shoulderRollOff: Float,
    val blackFloor: Float,
    val whitePoint: Float,
    /**
     * Silver-halide / C-41 dye-cloud granularity parameters (resolution-independent 35mm frame scale).
     */
    val grainStrength: Float,
    val grainClumpMix: Float,
    val grainDensityCells: Float,
    /** 0.0 = pure monochrome grain, > 0.0 = RGB dye-cloud chromatic grain for color negative film. */
    val colorGrainChroma: Float = 0.0f,
    /**
     * Optical & emulsion micro-structure (edge acutance, halation/bloom, vignette).
     */
    val acutance: Float,
    val bloomStrength: Float,
    val bloomThreshold: Float,
    val halationTintR: Float = 1.0f,
    val halationTintG: Float = 1.0f,
    val halationTintB: Float = 1.0f,
    val vignetteStrength: Float,
    /**
     * Color film dye response & print/scan balance (ignored when isColor = false except paperTint).
     * colorMatrix is a 3x3 row-major matrix applied in linear sRGB.
     */
    val colorMatrix: FloatArray = RawColorScience.IDENTITY_3X3,
    val channelGammaR: Float = 1.0f,
    val channelGammaG: Float = 1.0f,
    val channelGammaB: Float = 1.0f,
    val saturation: Float = 1.0f,
    /** Subtle golden-amber shift on yellows/oranges & teal bias in cyans (characteristic of maskless C-41). */
    val warmYellowShift: Float = 0.0f,
    val cyanSkyBias: Float = 0.0f,
    /** Additive shadow floor color tint (e.g. Phoenix 200 deep olive-green shadows). */
    val shadowTintR: Float = 0.0f,
    val shadowTintG: Float = 0.0f,
    val shadowTintB: Float = 0.0f,
    /** Multiplicative paper/highlight tint (neutral = 1.0, 1.0, 1.0; Phoenix = warm ivory). */
    val paperTintR: Float = 1.0f,
    val paperTintG: Float = 1.0f,
    val paperTintB: Float = 1.0f
) {
    /**
     * CPU reference implementation of the exact spectral response & H&D characteristic curve
     * executed in the GLSL fragment shader.
     */
    fun evaluateLinearLuminance(linearR: Float, linearG: Float, linearB: Float): Float {
        return (linearR * spectralRed + linearG * spectralGreen + linearB * spectralBlue)
            .coerceAtLeast(0.0f)
    }

    fun evaluateToneCurve(linearLum: Float): Float {
        val exposed = (linearLum * exposureScale).coerceAtLeast(0.0f)
        val shouldered = exposed / (1.0f + exposed * shoulderRollOff) * (1.0f + shoulderRollOff)
        val safeVal = shouldered.coerceIn(0.0f, 1.0f)
        val perceptual = safeVal.pow(1.0f / 2.2f)
        val toeShaped = perceptual.pow(1.0f + toeStrength * (1.0f - perceptual))
        val centered = toeShaped - pivot
        val sCurve = if (centered >= 0.0f) {
            val upperRange = (1.0f - pivot).coerceAtLeast(0.001f)
            val norm = (centered / upperRange).coerceIn(0.0f, 1.0f)
            pivot + upperRange * (1.0f - (1.0f - norm).pow(contrast))
        } else {
            val lowerRange = pivot.coerceAtLeast(0.001f)
            val norm = (-centered / lowerRange).coerceIn(0.0f, 1.0f)
            pivot - lowerRange * (1.0f - (1.0f - norm).pow(contrast))
        }
        return (blackFloor + (whitePoint - blackFloor) * sCurve.coerceIn(0.0f, 1.0f))
            .coerceIn(0.0f, 1.0f)
    }

    /**
     * Luminance-dependent silver-halide / dye-cloud grain envelope:
     * peaks across midtones/upper-midtones and tapers cleanly in deep blacks & specular highlights.
     */
    fun evaluateGrainEnvelope(tone: Float): Float {
        val clamped = tone.coerceIn(0.0f, 1.0f)
        val bell = (4.0f * clamped * (1.0f - clamped)).coerceAtLeast(0.0f).pow(0.70f)
        val shadowTaper = smoothstep(0.02f, 0.22f, clamped)
        return bell * (0.28f + 0.72f * shadowTaper)
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0f, 1.0f)
        return t * t * (3.0f - 2.0f * t)
    }
}
