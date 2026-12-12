package com.voyagersquare.rfilm.gl

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import kotlin.math.roundToInt
import kotlin.random.Random

enum class RekorderImprintStyle {
    /** Classic cinema sound-stock edge/frame code (e.g. "K-14  35A", "REC 08", "019  F4"). */
    EDGE_CODE_STRIP,
    /** Optical soundtrack sync bars/dots paired with a short footage counter. */
    SOUNDTRACK_TICKS,
    /** Oversized translucent leader/reel numeral or letter bleeding into the frame edge. */
    GHOST_LARGE_NUMERAL
}

/**
 * Pure-data layout plan for an authentic factory pre-exposed KONO! REKORDER marking on a frame.
 * Kept Android-free so probability, geometry, and optical opacity are fully JVM unit-testable.
 */
data class RekorderImprintPlan(
    val hasImprint: Boolean,
    val style: RekorderImprintStyle = RekorderImprintStyle.EDGE_CODE_STRIP,
    val text: String = "",
    /** Normalized anchor position inside frame (0..1). */
    val normX: Float = 0.5f,
    val normY: Float = 0.5f,
    /** Rotation in degrees (0, 90, -90, or slight analog strip drift). */
    val rotationDeg: Float = 0f,
    /** Text size as a fraction of the image's short edge. */
    val relativeSize: Float = 0.055f,
    /** Pre-exposure screen opacity (0..1); stays subtle and physically additive on negative film. */
    val opacity: Float = 0.40f,
    /** Number of optical sync tick bars to draw adjacent to the code (for SOUNDTRACK_TICKS). */
    val tickCount: Int = 0
)

/**
 * Emulates KONO! REKORDER 100-200's signature unpredictable factory pre-exposed numbers, letters,
 * and optical sound-recording sync markings.
 *
 * Physically, pre-exposed factory markings add extra latent silver density to the B&W negative,
 * rendering as luminous white/silver-gray additive light (SCREEN blend) with soft emulsion-base
 * halation glow and subtle film grain breakup — clearly visible over shadows and midtones while
 * naturally vanishing into already-bright white skies.
 */
object KonoRekorderImprint {
    /** Authentic probability (~45%) that a given 35mm frame intersects factory pre-exposed markings. */
    const val IMPRINT_PROBABILITY = 0.45f

    private val EDGE_CODES = listOf(
        "K-14  35A",
        "REC  08",
        "24  7B",
        "019  F4",
        "S-100  22",
        "12A  40",
        "R-36  05",
        "88  K2",
        "04  28A",
        "F-09  16",
        "T-200  11",
        "31  03B"
    )

    private val TICK_CODES = listOf(
        "04", "08", "12A", "17", "21", "24A", "29", "33", "36"
    )

    private val LARGE_GLYPHS = listOf(
        "07", "14", "22", "35", "04", "8", "A", "K", "R", "2"
    )

    /**
     * Deterministically plans whether a captured frame shows factory pre-exposed markings and
     * where they land unpredictably on the frame.
     */
    fun planForFrame(seed: Long, isPortrait: Boolean): RekorderImprintPlan {
        val rng = Random(seed)
        if (rng.nextFloat() >= IMPRINT_PROBABILITY) {
            return RekorderImprintPlan(hasImprint = false)
        }

        val styleRoll = rng.nextFloat()
        return when {
            styleRoll < 0.48f -> {
                // Edge or inner-margin technical cinema code strip (horizontal or vertical along edge)
                val code = EDGE_CODES[rng.nextInt(EDGE_CODES.size)]
                val vertical = if (isPortrait) rng.nextFloat() < 0.65f else rng.nextFloat() < 0.35f
                val drift = (rng.nextFloat() - 0.5f) * 3.0f
                val (nx, ny, rot) = if (vertical) {
                    val leftSide = rng.nextBoolean()
                    val x = if (leftSide) 0.06f + rng.nextFloat() * 0.14f else 0.80f + rng.nextFloat() * 0.14f
                    val y = 0.24f + rng.nextFloat() * 0.52f
                    Triple(x, y, (if (leftSide) -90f else 90f) + drift)
                } else {
                    val topSide = rng.nextBoolean()
                    val x = 0.22f + rng.nextFloat() * 0.56f
                    val y = if (topSide) 0.08f + rng.nextFloat() * 0.14f else 0.78f + rng.nextFloat() * 0.14f
                    Triple(x, y, drift)
                }
                RekorderImprintPlan(
                    hasImprint = true,
                    style = RekorderImprintStyle.EDGE_CODE_STRIP,
                    text = code,
                    normX = nx,
                    normY = ny,
                    rotationDeg = rot,
                    relativeSize = 0.042f + rng.nextFloat() * 0.022f,
                    opacity = 0.34f + rng.nextFloat() * 0.24f
                )
            }
            styleRoll < 0.78f -> {
                // Optical soundtrack timing dashes + short frame counter along a strip
                val code = TICK_CODES[rng.nextInt(TICK_CODES.size)]
                val vertical = rng.nextBoolean()
                val drift = (rng.nextFloat() - 0.5f) * 2.4f
                val (nx, ny, rot) = if (vertical) {
                    val leftSide = rng.nextBoolean()
                    val x = if (leftSide) 0.08f + rng.nextFloat() * 0.12f else 0.80f + rng.nextFloat() * 0.12f
                    val y = 0.28f + rng.nextFloat() * 0.44f
                    Triple(x, y, (if (leftSide) -90f else 90f) + drift)
                } else {
                    val topSide = rng.nextBoolean()
                    val x = 0.25f + rng.nextFloat() * 0.50f
                    val y = if (topSide) 0.09f + rng.nextFloat() * 0.13f else 0.78f + rng.nextFloat() * 0.13f
                    Triple(x, y, drift)
                }
                RekorderImprintPlan(
                    hasImprint = true,
                    style = RekorderImprintStyle.SOUNDTRACK_TICKS,
                    text = code,
                    normX = nx,
                    normY = ny,
                    rotationDeg = rot,
                    relativeSize = 0.036f + rng.nextFloat() * 0.018f,
                    opacity = 0.32f + rng.nextFloat() * 0.22f,
                    tickCount = 4 + rng.nextInt(5)
                )
            }
            else -> {
                // Bold oversized ghosted leader numeral/letter bleeding across a corner or outer third
                val glyph = LARGE_GLYPHS[rng.nextInt(LARGE_GLYPHS.size)]
                val leftHalf = rng.nextBoolean()
                val topHalf = rng.nextBoolean()
                val nx = if (leftHalf) 0.10f + rng.nextFloat() * 0.24f else 0.66f + rng.nextFloat() * 0.24f
                val ny = if (topHalf) 0.16f + rng.nextFloat() * 0.22f else 0.62f + rng.nextFloat() * 0.22f
                val rot = when (rng.nextInt(4)) {
                    0 -> 0f
                    1 -> 90f
                    2 -> -90f
                    else -> (rng.nextFloat() - 0.5f) * 16f
                }
                RekorderImprintPlan(
                    hasImprint = true,
                    style = RekorderImprintStyle.GHOST_LARGE_NUMERAL,
                    text = glyph,
                    normX = nx,
                    normY = ny,
                    rotationDeg = rot,
                    relativeSize = 0.15f + rng.nextFloat() * 0.11f,
                    opacity = 0.22f + rng.nextFloat() * 0.18f
                )
            }
        }
    }

    /** Convenience entry point for live camera captures using a fresh unpredictable seed. */
    fun applyRandomImprint(bitmap: Bitmap, seed: Long = System.nanoTime() xor Random.nextLong()) {
        val plan = planForFrame(seed = seed, isPortrait = bitmap.height >= bitmap.width)
        if (plan.hasImprint) {
            applyToBitmap(bitmap, plan, seed)
        }
    }

    /**
     * Composites a pre-exposed silver-halide marking onto [bitmap] using additive SCREEN blending
     * and dual-pass emulsion halation blur so it behaves physically like pre-exposed B&W film.
     */
    fun applyToBitmap(bitmap: Bitmap, plan: RekorderImprintPlan, grainSeed: Long = 42L) {
        if (!plan.hasImprint || !bitmap.isMutable) return

        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val shortEdge = minOf(w, h).coerceAtLeast(1f)
        val textPx = (shortEdge * plan.relativeSize).coerceAtLeast(18f)

        val canvas = Canvas(bitmap)
        val anchorX = w * plan.normX
        val anchorY = h * plan.normY

        val baseAlpha = (plan.opacity.coerceIn(0.10f, 0.72f) * 255f).roundToInt()
        val haloAlpha = (baseAlpha * 0.42f).roundToInt().coerceAtLeast(8)

        val screenXfer = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        val haloBlur = (textPx * 0.14f).coerceIn(2f, 48f)
        val coreBlur = (textPx * 0.032f).coerceIn(1f, 12f)

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(haloAlpha, 238, 240, 244)
            typeface = Typeface.MONOSPACE
            textSize = textPx
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.16f
            xfermode = screenXfer
            maskFilter = BlurMaskFilter(haloBlur, BlurMaskFilter.Blur.NORMAL)
        }

        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(baseAlpha, 246, 248, 250)
            typeface = Typeface.MONOSPACE
            textSize = textPx
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.16f
            style = if (plan.style == RekorderImprintStyle.GHOST_LARGE_NUMERAL) {
                Paint.Style.FILL_AND_STROKE
            } else {
                Paint.Style.FILL
            }
            strokeWidth = (textPx * 0.025f).coerceAtLeast(1f)
            xfermode = screenXfer
            maskFilter = BlurMaskFilter(coreBlur, BlurMaskFilter.Blur.NORMAL)
        }

        canvas.save()
        canvas.translate(anchorX, anchorY)
        canvas.rotate(plan.rotationDeg)

        val fm = corePaint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) * 0.5f

        when (plan.style) {
            RekorderImprintStyle.EDGE_CODE_STRIP,
            RekorderImprintStyle.GHOST_LARGE_NUMERAL -> {
                canvas.drawText(plan.text, 0f, baselineOffset, haloPaint)
                canvas.drawText(plan.text, 0f, baselineOffset, corePaint)
            }
            RekorderImprintStyle.SOUNDTRACK_TICKS -> {
                // Draw cinema optical sync ticks flanking the footage number
                val textWidth = corePaint.measureText(plan.text)
                val barWidth = (textPx * 0.10f).coerceAtLeast(2f)
                val barHeight = textPx * 0.78f
                val step = textPx * 0.34f
                val rng = Random(grainSeed)

                fun drawTicks(paint: Paint) {
                    val leftStart = -textWidth * 0.5f - textPx * 0.55f
                    val rightStart = textWidth * 0.5f + textPx * 0.55f
                    for (i in 0 until plan.tickCount) {
                        val hScale = if (i % 2 == 0) 1.0f else 0.58f
                        val halfH = barHeight * 0.5f * hScale
                        val lx = leftStart - i * step
                        val rx = rightStart + i * step
                        canvas.drawRect(lx - barWidth * 0.5f, -halfH, lx + barWidth * 0.5f, halfH, paint)
                        if (i < plan.tickCount - 1) {
                            canvas.drawRect(rx - barWidth * 0.5f, -halfH, rx + barWidth * 0.5f, halfH, paint)
                        }
                    }
                    // Tiny circular registration pinhole dot like optical soundtrack leader
                    val dotR = (textPx * 0.11f).coerceAtLeast(2f)
                    val dotX = leftStart - (plan.tickCount + 0.6f) * step
                    if (rng.nextFloat() < 0.7f) {
                        canvas.drawCircle(dotX, 0f, dotR, paint)
                    }
                }

                drawTicks(haloPaint)
                canvas.drawText(plan.text, 0f, baselineOffset, haloPaint)
                drawTicks(corePaint)
                canvas.drawText(plan.text, 0f, baselineOffset, corePaint)
            }
        }

        // Subtle dark micro-grain breakup over the text bounding area so markings carry emulsion texture
        val grainRng = Random(grainSeed xor 0x5A17C0DEL)
        val approxW = corePaint.measureText(plan.text).coerceAtLeast(textPx * 1.4f) * 1.35f
        val approxH = textPx * 1.25f
        val grainPaint = Paint().apply {
            color = Color.argb((baseAlpha * 0.24f).roundToInt().coerceAtLeast(6), 12, 12, 14)
        }
        val dotSize = (shortEdge / 900f).coerceIn(1f, 3.5f)
        val speckleCount = 120
        for (i in 0 until speckleCount) {
            val sx = (grainRng.nextFloat() - 0.5f) * approxW
            val sy = (grainRng.nextFloat() - 0.5f) * approxH
            canvas.drawRect(sx, sy, sx + dotSize, sy + dotSize, grainPaint)
        }

        canvas.restore()
    }
}
