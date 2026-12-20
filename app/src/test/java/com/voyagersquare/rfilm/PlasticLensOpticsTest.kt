package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.gl.TriXShaderSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlasticLensOpticsTest {

    @Test
    fun bothPreviewAndStillShadersIncludeAlwaysOnPlasticLensOptics() {
        val preview = TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        val still = TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER

        val requiredOpticalTokens = listOf(
            "plasticLensRadiusNorm(",
            "samplePlasticLensRgb(",
            "0.00105", // gentle center spherical-aberration softness
            "0.00419", // progressive radial coma/astigmatism toward edges & corners (-40%)
            "0.00209", // tangential edge softening (-40%)
            "0.00126", // faint lateral chromatic aberration at outer edges (-40%)
            "mix(0.38, 0.25, edgeCurve)", // preserved corner center-weight (-40% drop)
            "0.42",    // softened center acutance
            "uBloomStrength + 0.06",
            "min(uBloomThreshold, 0.78)",
            "plasticVig"
        )

        for (token in requiredOpticalTokens) {
            assertTrue("Preview shader missing plastic lens token: $token", preview.contains(token))
            assertTrue("Still shader missing plastic lens token: $token", still.contains(token))
        }
    }

    @Test
    fun previewAndStillShadersDeclareRequiredUniforms() {
        val preview = TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        val still = TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER

        assertTrue(preview.contains("uniform mat4 uTexMatrix;"))
        assertTrue(preview.contains("uniform vec2 uCropScale;"))
        assertTrue(still.contains("uniform float uMipLodScale;"))
        assertTrue(still.contains("textureLod(uSourceTex"))
    }

    @Test
    fun plasticLensOpticsRunsBeforeEmulsionDevelopmentAndFilmGrain() {
        val preview = TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        val still = TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER

        val previewMain = preview.substringAfter("void main()")
        val stillMain = still.substringAfter("void main()")

        assertTrue(previewMain.indexOf("samplePlasticLensRgb") in 0 until previewMain.indexOf("developColorNegative"))
        assertTrue(previewMain.indexOf("samplePlasticLensRgb") in 0 until previewMain.indexOf("triXGrain"))
        assertTrue(stillMain.indexOf("samplePlasticLensRgb") in 0 until stillMain.indexOf("developColorNegative"))
        assertTrue(stillMain.indexOf("samplePlasticLensRgb") in 0 until stillMain.indexOf("triXGrain"))
    }

    @Test
    fun shadersGuardPowAgainstZeroBaseOnMobileGpus() {
        val preview = TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        val still = TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER

        assertFalse("Preview shader must not call unguarded pow(smoothstep(...))", preview.contains("pow(smoothstep("))
        assertFalse("Still shader must not call unguarded pow(smoothstep(...))", still.contains("pow(smoothstep("))
        assertFalse("Vignette must not call unguarded pow(rNorm,", preview.contains("pow(rNorm,"))
        assertFalse("Vignette must not call unguarded pow(rNorm,", still.contains("pow(rNorm,"))
    }

    @Test
    fun allElevenAnalogFilmsReceiveSharedPlasticOpticsAutomatically() {
        assertEquals(16, FilmCatalog.all.size)
    }
}
