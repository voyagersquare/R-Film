package com.voyagersquare.rfilm

import com.voyagersquare.rfilm.camera.RearLensInfo
import com.voyagersquare.rfilm.camera.ZoomResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LensAndZoomTest {

    @Test
    fun computesAccurate35mmEquivalentsForXiaomi17TProLeicaSensors() {
        // Main 23mm: 1/1.31" sensor (~9.8mm x 7.3mm, diag ~12.2mm), physical focal ~6.5mm -> ~23mm
        val mainEq = ZoomResolver.compute35mmEquivalent(6.5f, 9.8f, 7.35f)
        assertTrue("Expected main ~23mm, got $mainEq", mainEq in 22..24)

        // Ultra-wide 15mm: 1/3.06" sensor (~4.7mm x 3.5mm, diag ~5.86mm), physical focal ~2.03mm -> ~15mm
        val uwEq = ZoomResolver.compute35mmEquivalent(2.03f, 4.7f, 3.52f)
        assertTrue("Expected ultrawide ~15mm, got $uwEq", uwEq in 14..16)

        // Periscope 115mm: 1/2.76" sensor (~5.2mm x 3.9mm, diag ~6.5mm), physical focal ~17.3mm -> ~115mm
        val teleEq = ZoomResolver.compute35mmEquivalent(17.3f, 5.2f, 3.9f)
        assertTrue("Expected periscope ~115mm, got $teleEq", teleEq in 113..117)
    }

    @Test
    fun standaloneLeicaTripleLensesGenerateFullMasterLensPresetsAndOpticalHandoff() {
        val raw = listOf(
            RearLensInfo("0", 6.5f, 23, 1.0f, 1.0f, 10.0f, supportsRaw = true, isLogicalMultiCamera = false),
            RearLensInfo("2", 2.03f, 15, 0.65f, 1.0f, 4.0f, supportsRaw = false, isLogicalMultiCamera = false),
            RearLensInfo("3", 17.3f, 115, 5.0f, 1.0f, 10.0f, supportsRaw = true, isLogicalMultiCamera = false)
        )
        val lenses = ZoomResolver.normalizeRearLenses(raw)
        assertEquals(3, lenses.size)

        val presets = ZoomResolver.buildFocalPresets(lenses)
        assertEquals(listOf("15", "23", "35", "50", "115"), presets.map { it.label })

        // 0.65x -> switches to physical 15mm ultrawide lens
        val rUw = ZoomResolver.resolveZoom(0.65f, lenses)
        assertEquals("2", rUw.lens.cameraId)
        assertEquals(15, rUw.equivalent35mm)
        assertFalse(rUw.useRawForStill) // lens "2" doesn't support RAW

        // 1.0x (23mm) -> native optical main lens with full 12MP 16-bit RAW
        val r23 = ZoomResolver.resolveZoom(1.0f, lenses)
        assertEquals("0", r23.lens.cameraId)
        assertEquals(23, r23.equivalent35mm)
        assertTrue(r23.useRawForStill)

        // 1.52x (35mm) & 2.17x (50mm) -> main 50MP sensor hardware In-Sensor-Zoom (full ~12MP JPEG, not 4.5MP cropped RAW)
        val r35 = ZoomResolver.resolveZoom(35f / 23f, lenses)
        assertEquals("0", r35.lens.cameraId)
        assertEquals(35, r35.equivalent35mm)
        assertFalse(r35.useRawForStill)
        assertEquals(35f / 23f, r35.internalZoomRatio, 0.01f)

        val r50 = ZoomResolver.resolveZoom(50f / 23f, lenses)
        assertEquals("0", r50.lens.cameraId)
        assertEquals(50, r50.equivalent35mm)
        assertFalse(r50.useRawForStill)

        // 5.0x (115mm) -> switches to physical 5x periscope telephoto lens at 1.0x optical + full 12MP 16-bit RAW
        val r115 = ZoomResolver.resolveZoom(5.0f, lenses)
        assertEquals("3", r115.lens.cameraId)
        assertEquals(115, r115.equivalent35mm)
        assertEquals(1.0f, r115.internalZoomRatio, 0.02f)
        assertTrue(r115.useRawForStill)

        // 10.0x (230mm) -> stays on 5x periscope at 2.0x internal In-Sensor-Zoom (full ~12MP JPEG)
        val r230 = ZoomResolver.resolveZoom(10.0f, lenses)
        assertEquals("3", r230.lens.cameraId)
        assertEquals(230, r230.equivalent35mm)
        assertEquals(2.0f, r230.internalZoomRatio, 0.02f)
        assertFalse(r230.useRawForStill)
    }

    @Test
    fun singleLogicalMultiCameraUsesRawOnMainAndSafeJpegAcrossLogicalLensSwitches() {
        val logicalOnly = ZoomResolver.normalizeRearLenses(
            listOf(
                RearLensInfo("0", 6.5f, 23, 1.0f, 0.65f, 120.0f, supportsRaw = true, isLogicalMultiCamera = true)
            )
        )
        val presets = ZoomResolver.buildFocalPresets(logicalOnly)
        assertEquals(listOf("15", "23", "35", "50", "115"), presets.map { it.label })

        // 1.0x (23mm) -> native optical 16-bit RAW active
        assertTrue(ZoomResolver.resolveZoom(1.0f, logicalOnly).useRawForStill)

        // 1.52x (35mm), 0.65x (15mm) & 5.0x (115mm) -> full-res ~12MP hardware ISZ / switched-lens JPEG
        assertFalse(ZoomResolver.resolveZoom(1.52f, logicalOnly).useRawForStill)
        assertFalse(ZoomResolver.resolveZoom(0.65f, logicalOnly).useRawForStill)
        assertFalse(ZoomResolver.resolveZoom(5.0f, logicalOnly).useRawForStill)
    }

    @Test
    fun appStartsAtClassic35mmFocalLengthOnBothTripleLensAndLogicalMultiCamera() {
        val triple = ZoomResolver.normalizeRearLenses(
            listOf(
                RearLensInfo("0", 6.5f, 23, 1.0f, 1.0f, 10.0f, supportsRaw = true, isLogicalMultiCamera = false),
                RearLensInfo("2", 2.03f, 15, 0.65f, 1.0f, 4.0f, supportsRaw = false, isLogicalMultiCamera = false),
                RearLensInfo("3", 17.3f, 115, 5.0f, 1.0f, 10.0f, supportsRaw = true, isLogicalMultiCamera = false)
            )
        )
        val startZoomTriple = ZoomResolver.defaultStartupGlobalZoom(triple)
        val resolvedTriple = ZoomResolver.resolveZoom(startZoomTriple, triple)
        assertEquals(35, resolvedTriple.equivalent35mm)
        assertEquals("0", resolvedTriple.lens.cameraId)
        assertFalse(resolvedTriple.useRawForStill) // Uses 50MP->12MP In-Sensor-Zoom at 35mm

        val logicalOnly = ZoomResolver.normalizeRearLenses(
            listOf(
                RearLensInfo("0", 6.5f, 23, 1.0f, 0.65f, 120.0f, supportsRaw = true, isLogicalMultiCamera = true)
            )
        )
        val startZoomLogical = ZoomResolver.defaultStartupGlobalZoom(logicalOnly)
        val resolvedLogical = ZoomResolver.resolveZoom(startZoomLogical, logicalOnly)
        assertEquals(35, resolvedLogical.equivalent35mm)
    }
}
