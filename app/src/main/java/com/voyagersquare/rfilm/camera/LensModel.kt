package com.voyagersquare.rfilm.camera

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Represents a discovered rear physical or logical camera lens exposed by Android Camera2.
 */
data class RearLensInfo(
    val cameraId: String,
    val focalLengthMm: Float,
    val equivalent35mm: Int,
    /** Zoom factor relative to the main wide lens (e.g. 0.65f for 15mm, 1.0f for 23mm, 5.0f for 115mm). */
    val opticalZoomFactor: Float,
    val minZoomRatio: Float,
    val maxZoomRatio: Float,
    val supportsRaw: Boolean,
    val isLogicalMultiCamera: Boolean
)

/**
 * Quick-select Leica-style focal length button shown on the viewfinder (e.g. 15, 23, 35, 50, 115 mm).
 */
data class FocalPreset(
    val label: String,
    val equivalent35mm: Int,
    /** Global zoom multiplier relative to main 1x (e.g. 0.65, 1.0, 1.5, 2.2, 5.0). */
    val globalZoom: Float,
    val isNativeOptical: Boolean
)

data class ResolvedZoomTarget(
    val lens: RearLensInfo,
    val internalZoomRatio: Float,
    val globalZoom: Float,
    val equivalent35mm: Int,
    /** True when capturing RAW_SENSOR from this lens accurately represents the framed view. */
    val useRawForStill: Boolean
)

object ZoomResolver {
    private const val FULL_FRAME_DIAGONAL_MM = 43.2666f
    const val DEFAULT_STARTUP_FOCAL_35MM = 35

    /**
     * Returns the startup global zoom multiplier targeting the classic 35mm street focal length,
     * clamped safely to the device's available lens/zoom range.
     */
    fun defaultStartupGlobalZoom(lenses: List<RearLensInfo>): Float {
        if (lenses.isEmpty()) return 1.0f
        val presets = buildFocalPresets(lenses)
        val preset35 = presets.firstOrNull { it.equivalent35mm == DEFAULT_STARTUP_FOCAL_35MM }
        if (preset35 != null) return preset35.globalZoom
        val mainLens = lenses.firstOrNull { abs(it.opticalZoomFactor - 1.0f) < 0.05f } ?: lenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(18).toFloat()
        val (minZ, maxZ) = globalZoomBounds(lenses)
        return (DEFAULT_STARTUP_FOCAL_35MM / mainEq).coerceIn(minZ, maxZ)
    }

    /**
     * Computes 35mm full-frame equivalent focal length from physical lens focal length and sensor size.
     */
    fun compute35mmEquivalent(
        focalLengthMm: Float,
        sensorWidthMm: Float,
        sensorHeightMm: Float
    ): Int {
        if (focalLengthMm <= 0f || sensorWidthMm <= 0f || sensorHeightMm <= 0f) return 24
        val diag = hypot(sensorWidthMm.toDouble(), sensorHeightMm.toDouble()).toFloat()
        if (diag <= 0.1f) return 24
        return (focalLengthMm * (FULL_FRAME_DIAGONAL_MM / diag)).roundToInt().coerceIn(10, 600)
    }

    /**
     * Deduplicates discovered rear lenses into distinct optical lenses (ultra-wide, main wide, telephoto)
     * and normalizes their optical zoom factors relative to the main wide lens.
     */
    fun normalizeRearLenses(rawLenses: List<RearLensInfo>): List<RearLensInfo> {
        if (rawLenses.isEmpty()) return emptyList()

        // Pick main wide lens: closest to 23-26mm (preferring RAW support & logical multi-cam)
        val mainLens = rawLenses.minByOrNull { lens ->
            val dist = abs(lens.equivalent35mm - 23)
            val rawBonus = if (lens.supportsRaw) 0 else 50
            dist + rawBonus
        } ?: rawLenses.first()

        val mainEq = mainLens.equivalent35mm.coerceAtLeast(15).toFloat()

        // Group lenses into optical buckets so duplicate HAL IDs for the same lens don't appear twice
        val byBucket = linkedMapOf<String, RearLensInfo>()
        for (lens in rawLenses) {
            val ratio = lens.equivalent35mm / mainEq
            val bucket = when {
                ratio < 0.82f -> "UW"
                ratio < 1.85f -> "MAIN"
                ratio < 3.8f -> "TELE_MID"
                else -> "TELE_LONG"
            }
            val existing = byBucket[bucket]
            if (existing == null || scoreLensCandidate(lens, mainLens.cameraId) > scoreLensCandidate(existing, mainLens.cameraId)) {
                byBucket[bucket] = lens.copy(
                    opticalZoomFactor = if (bucket == "MAIN") 1.0f else ratio
                )
            }
        }

        return byBucket.values.sortedBy { it.opticalZoomFactor }
    }

    private fun scoreLensCandidate(lens: RearLensInfo, mainId: String): Int {
        var score = 0
        if (lens.cameraId == mainId) score += 100
        if (lens.supportsRaw) score += 40
        if (lens.isLogicalMultiCamera) score += 20
        return score
    }

    /**
     * Computes overall minimum and maximum global zoom across all available lenses.
     */
    fun globalZoomBounds(lenses: List<RearLensInfo>): Pair<Float, Float> {
        if (lenses.isEmpty()) return 1.0f to 4.0f
        val minZoom = lenses.minOf { lens ->
            if (lens.opticalZoomFactor == 1.0f) {
                minOf(1.0f, lens.minZoomRatio)
            } else {
                lens.opticalZoomFactor
            }
        }.coerceIn(0.45f, 1.0f)

        val maxRaw = lenses.maxOf { lens ->
            lens.opticalZoomFactor * lens.maxZoomRatio
        }
        // Cap practical analog zoom at 10x (230mm on a 23mm main lens) so framing stays crisp & controllable
        val maxZoom = maxRaw.coerceIn(2.0f, 10.0f)
        return minZoom to maxZoom
    }

    /**
     * Builds Leica-inspired classic focal length presets (e.g. 15, 23, 35, 50, 115 mm)
     * tailored to the phone's actual lenses and zoom bounds.
     */
    fun buildFocalPresets(lenses: List<RearLensInfo>): List<FocalPreset> {
        if (lenses.isEmpty()) {
            return listOf(FocalPreset("23", 23, 1.0f, true))
        }
        val mainLens = lenses.firstOrNull { abs(it.opticalZoomFactor - 1.0f) < 0.05f } ?: lenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(18)
        val (minZ, maxZ) = globalZoomBounds(lenses)

        val presets = mutableListOf<FocalPreset>()

        // 1. Ultra-wide (if standalone lens OR logical camera supports < 0.8x zoom)
        val uwLens = lenses.firstOrNull { it.opticalZoomFactor < 0.82f }
        if (uwLens != null) {
            presets.add(
                FocalPreset(
                    label = "${uwLens.equivalent35mm}",
                    equivalent35mm = uwLens.equivalent35mm,
                    globalZoom = uwLens.opticalZoomFactor,
                    isNativeOptical = true
                )
            )
        } else if (minZ <= 0.75f) {
            val uwEq = (mainEq * minZ).roundToInt().coerceAtLeast(12)
            presets.add(
                FocalPreset(
                    label = "$uwEq",
                    equivalent35mm = uwEq,
                    globalZoom = minZ,
                    isNativeOptical = true
                )
            )
        }

        // 2. Main Wide (e.g. 23mm / 1x)
        presets.add(
            FocalPreset(
                label = "$mainEq",
                equivalent35mm = mainEq,
                globalZoom = 1.0f,
                isNativeOptical = true
            )
        )

        // 3. Classic 35mm street focal length
        val zoom35 = 35f / mainEq
        if (zoom35 in 1.15f..maxZ && lenses.none { abs(it.equivalent35mm - 35) <= 4 }) {
            presets.add(
                FocalPreset(
                    label = "35",
                    equivalent35mm = 35,
                    globalZoom = zoom35,
                    isNativeOptical = false
                )
            )
        }

        // 4. Classic 50mm standard focal length
        val zoom50 = 50f / mainEq
        if (zoom50 in 1.6f..maxZ && lenses.none { abs(it.equivalent35mm - 50) <= 6 }) {
            presets.add(
                FocalPreset(
                    label = "50",
                    equivalent35mm = 50,
                    globalZoom = zoom50,
                    isNativeOptical = false
                )
            )
        }

        // 5. Any optical telephoto lenses (e.g. 75mm 3x or 115mm 5x Leica Periscope)
        val teleLenses = lenses.filter { it.opticalZoomFactor >= 1.85f }
        if (teleLenses.isNotEmpty()) {
            teleLenses.forEach { tele ->
                presets.add(
                    FocalPreset(
                        label = "${tele.equivalent35mm}",
                        equivalent35mm = tele.equivalent35mm,
                        globalZoom = tele.opticalZoomFactor,
                        isNativeOptical = true
                    )
                )
            }
        } else {
            // Logical-only telephoto (e.g. Xiaomi logical camera switching to 5x at CONTROL_ZOOM_RATIO = 5.0)
            val zoom115 = 115f / mainEq
            if (maxZ >= 4.8f) {
                presets.add(
                    FocalPreset(
                        label = "115",
                        equivalent35mm = (mainEq * 5f).roundToInt().let { if (it in 110..125) 115 else it },
                        globalZoom = zoom115.coerceAtMost(maxZ),
                        isNativeOptical = true
                    )
                )
            } else if (maxZ >= 2.8f) {
                val eqTele = (mainEq * 3f).roundToInt()
                presets.add(
                    FocalPreset(
                        label = "$eqTele",
                        equivalent35mm = eqTele,
                        globalZoom = 3.0f.coerceAtMost(maxZ),
                        isNativeOptical = false
                    )
                )
            }
        }

        return presets.sortedBy { it.globalZoom }
    }

    /**
     * Resolves a desired global zoom multiplier into the best physical lens and its internal
     * CONTROL_ZOOM_RATIO, maximizing optical sharpness and 16-bit RAW accuracy.
     */
    fun resolveZoom(
        requestedGlobalZoom: Float,
        lenses: List<RearLensInfo>
    ): ResolvedZoomTarget {
        val (minZ, maxZ) = globalZoomBounds(lenses)
        val clampedGlobal = requestedGlobalZoom.coerceIn(minZ, maxZ)
        val mainLens = lenses.firstOrNull { abs(it.opticalZoomFactor - 1.0f) < 0.05f } ?: lenses.first()
        val mainEq = mainLens.equivalent35mm.coerceAtLeast(18)

        // Pick highest opticalZoomFactor lens whose opticalZoomFactor <= clampedGlobal (with small hysteresis)
        // except when clampedGlobal < 0.92 -> pick ultra-wide lens if standalone exists.
        val chosenLens = if (clampedGlobal < 0.92f) {
            lenses.firstOrNull { it.opticalZoomFactor < 0.85f } ?: mainLens
        } else {
            lenses
                .filter { it.opticalZoomFactor <= clampedGlobal + 0.08f }
                .maxByOrNull { it.opticalZoomFactor }
                ?: mainLens
        }

        val internalRatio = (clampedGlobal / chosenLens.opticalZoomFactor)
            .coerceIn(chosenLens.minZoomRatio, chosenLens.maxZoomRatio)

        val actualGlobal = chosenLens.opticalZoomFactor * internalRatio
        val eq35 = (mainEq * actualGlobal).roundToInt().coerceAtLeast(12)

        // RAW_SENSOR is ideal when:
        // - The lens supports RAW, AND
        // - We are shooting at native optical 1.0x on this physical lens (internalRatio <= 1.12f).
        //   Beyond 1.12x (e.g. 35mm / 1.52x or 50mm / 2.17x on Xiaomi 17T Pro's 50MP 4-in-1 sensor),
        //   cropping a binned 12MP RAW frame shrinks resolution down to ~4.5MP / ~2.4MP, whereas
        //   the hardware ISP JPEG stream leverages 50MP In-Sensor Zoom (ISZ) to deliver full ~12MP!
        // - On logical multi-cameras, also avoid RAW below 0.98x or >= 4.6x where HAL switches sensors.
        val isDigitalInSensorZoom = internalRatio > 1.12f
        val isLogicalCrossLensSwitch = chosenLens.isLogicalMultiCamera &&
            (internalRatio < 0.98f || (internalRatio >= 4.6f && chosenLens.opticalZoomFactor == 1.0f))

        val useRaw = chosenLens.supportsRaw && !isDigitalInSensorZoom && !isLogicalCrossLensSwitch

        return ResolvedZoomTarget(
            lens = chosenLens,
            internalZoomRatio = internalRatio,
            globalZoom = actualGlobal,
            equivalent35mm = eq35,
            useRawForStill = useRaw
        )
    }
}
