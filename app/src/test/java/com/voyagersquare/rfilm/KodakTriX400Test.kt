package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.KodakTriX400
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KodakTriX400Test {

    private val triX = KodakTriX400.Profile

    @Test
    fun spectralWeightsNormalizeToOneAndElevateBlueOverRec709() {
        val sum = triX.spectralRed + triX.spectralGreen + triX.spectralBlue
        assertEquals(1.0f, sum, 0.0001f)
        // Kodak F-4017: Tri-X 400 has significantly higher blue/violet response than Rec.709 (0.0722)
        assertTrue(triX.spectralBlue > 0.20f)
        // Pure blue renders brighter than Rec.709 luminance
        val triXBlue = triX.evaluateLinearLuminance(0f, 0f, 1f)
        assertTrue(triXBlue > 0.0722f * 2.5f)
    }

    @Test
    fun toneCurveIsMonotonicAndPreservesHighlightRollOff() {
        val black = triX.evaluateToneCurve(0.0f)
        val shadow = triX.evaluateToneCurve(0.04f)
        val midGrey = triX.evaluateToneCurve(0.18f)
        val bright = triX.evaluateToneCurve(0.75f)
        val specular = triX.evaluateToneCurve(1.0f)
        val overexposed = triX.evaluateToneCurve(1.8f)

        assertEquals(triX.blackFloor, black, 0.002f)
        assertTrue("Expected shadow > black", shadow > black)
        assertTrue("Expected midGrey > shadow", midGrey > shadow)
        assertTrue("Expected bright > midGrey", bright > midGrey)
        assertTrue("Expected specular > bright", specular > bright)
        assertTrue("Expected overexposed highlights to remain bounded by whitePoint", overexposed <= triX.whitePoint)
        // Midtone 18% grey should land near photographic Zone V (0.40 - 0.56)
        assertTrue("Midtone 18% grey was $midGrey", midGrey in 0.38f..0.58f)
    }

    @Test
    fun grainEnvelopePeaksInMidtonesAndRemainsAliveInShadowsAndSkies() {
        val deepShadow = triX.evaluateGrainEnvelope(0.06f)
        val midtone = triX.evaluateGrainEnvelope(0.50f)
        val brightSky = triX.evaluateGrainEnvelope(0.88f)
        val pureWhite = triX.evaluateGrainEnvelope(0.995f)

        // Midtones peak at 1.0
        assertEquals(1.0f, midtone, 0.01f)
        // Real Tri-X retains crisp grain in dark backdrops (L=0.06) and bright overcast skies (L=0.88)
        assertTrue("Expected visible shadow grain (~0.45..0.65), got $deepShadow", deepShadow in 0.40f..0.68f)
        assertTrue("Expected crisp sky grain (~0.75..0.98), got $brightSky", brightSky in 0.72f..0.98f)
        // Blown specular highlights taper cleanly below midtones
        assertTrue("Expected pure white to taper ($pureWhite < $midtone)", pureWhite < midtone * 0.5f)
    }
}
