package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.gl.TriXShaderSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlasticLensOpticsTest {

    @Test
    fun bothPreviewAndStillShadersUseCleanNativeOpticsWithoutPlasticLensBlur() {
        val preview = TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        val still = TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER

        val removedPlasticTokens = listOf(
            "plasticLensRadiusNorm(",
            "samplePlasticLensRgb(",
            "plasticVig",
            "0.00419",
            "0.00209",
            "0.00126"
        )

        for (token in removedPlasticTokens) {
            assertFalse("Preview shader must not contain plastic lens token: $token", preview.contains(token))
            assertFalse("Still shader must not contain plastic lens token: $token", still.contains(token))
        }

        // Full native film acutance, bloom/halation, and grain remain untouched
        assertTrue(preview.contains("triXGrain("))
        assertTrue(preview.contains("developColorNegative("))
        assertTrue(still.contains("triXGrain("))
        assertTrue(still.contains("developColorNegative("))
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
    fun shadersGuardPowAgainstZeroBaseOnMobileGpus() {
        val preview = TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        val still = TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER

        assertFalse("Preview shader must not call unguarded pow(smoothstep(...))", preview.contains("pow(smoothstep("))
        assertFalse("Still shader must not call unguarded pow(smoothstep(...))", still.contains("pow(smoothstep("))
    }

    @Test
    fun allNineteenAnalogFilmsAreRegisteredInCatalog() {
        assertEquals(19, FilmCatalog.all.size)
    }
}
