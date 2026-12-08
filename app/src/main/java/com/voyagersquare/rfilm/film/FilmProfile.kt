package com.voyagersquare.rfilm.film

import kotlin.math.ln
import kotlin.math.pow

/**
 * Parameterized physical & sensitometric model of an analog monochrome film stock.
 * Designed so additional emulsions (e.g. Ilford HP5+, Kodak T-Max 400, Double-X 5222)
 * can be added cleanly without duplicating shader or camera code.
 */
data class FilmProfile(
    val id: String,
    val code: String,
    val displayName: String,
    val nominalIso: Int,
    /**
     * Panchromatic spectral sensitivity weights in linear sRGB (sum normalized to 1.0).
     * Real panchromatic B&W emulsions differ markedly from Rec.709 human luminance.
     */
    val spectralRed: Float,
    val spectralGreen: Float,
    val spectralBlue: Float,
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
     * Silver-halide granularity parameters (resolution-independent 35mm frame scale).
     */
    val grainStrength: Float,
    val grainClumpMix: Float,
    val grainDensityCells: Float,
    /**
     * Optical & emulsion micro-structure.
     */
    val acutance: Float,
    val bloomStrength: Float,
    val bloomThreshold: Float,
    val vignetteStrength: Float,
    /**
     * Silver-gelatin print paper tint (pure neutral = 1.0, 1.0, 1.0).
     */
    val paperTintR: Float = 1.0f,
    val paperTintG: Float = 1.0f,
    val paperTintB: Float = 1.0f
) {
    /**
     * CPU reference implementation of the exact spectral response & H&D characteristic curve
     * executed in the GLSL fragment shader. Used for unit verification and future LUT export.
     */
    fun evaluateLinearLuminance(linearR: Float, linearG: Float, linearB: Float): Float {
        return (linearR * spectralRed + linearG * spectralGreen + linearB * spectralBlue)
            .coerceAtLeast(0.0f)
    }

    fun evaluateToneCurve(linearLum: Float): Float {
        val exposed = (linearLum * exposureScale).coerceAtLeast(0.0f)
        // Photographic highlight shoulder compression (Filmic/Reinhard-inspired soft shoulder)
        val shouldered = exposed / (1.0f + exposed * shoulderRollOff) * (1.0f + shoulderRollOff)
        // Perceptual encoding with toe shaping
        val safeVal = shouldered.coerceIn(0.0f, 1.0f)
        val perceptual = safeVal.pow(1.0f / 2.2f)
        // Toe compression (rich, decisive Tri-X shadows without abrupt clipping)
        val toeShaped = perceptual.pow(1.0f + toeStrength * (1.0f - perceptual))
        // S-curve midtone contrast around Zone V pivot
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
        // Map onto negative/print black floor (dense charcoal D-min) to clean white point
        return (blackFloor + (whitePoint - blackFloor) * sCurve.coerceIn(0.0f, 1.0f))
            .coerceIn(0.0f, 1.0f)
    }

    /**
     * Luminance-dependent silver-halide grain envelope:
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
