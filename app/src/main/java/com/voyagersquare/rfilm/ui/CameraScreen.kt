package com.voyagersquare.rfilm.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.voyagersquare.rfilm.R
import com.voyagersquare.rfilm.camera.AnalogStops
import com.voyagersquare.rfilm.camera.CameraCapabilities
import com.voyagersquare.rfilm.camera.ExposureMode
import com.voyagersquare.rfilm.camera.FocalPreset
import com.voyagersquare.rfilm.camera.FrameAspect
import com.voyagersquare.rfilm.camera.LiveTelemetry
import com.voyagersquare.rfilm.film.FilmProfile
import com.voyagersquare.rfilm.gl.PreviewRenderer
import com.voyagersquare.rfilm.ui.theme.RFilmColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class CameraUiState(
    val filmProfile: FilmProfile,
    val availableFilms: List<FilmProfile> = emptyList(),
    val rawSupported: Boolean = false,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val focalPresets: List<FocalPreset> = listOf(FocalPreset("23", 23, 1.0f, true)),
    val minGlobalZoom: Float = 1.0f,
    val maxGlobalZoom: Float = 4.0f,
    val currentGlobalZoom: Float = 35f / 23f,
    val currentEquivalent35mm: Int = 35,
    val exposureMode: ExposureMode = ExposureMode.AUTO,
    val evCompensation: Float = 0.0f,
    val manualShutterNs: Long = 4_000_000L,
    val meteredBaselineProduct: Double = 400.0 * 4_000_000.0,
    val liveTelemetry: LiveTelemetry = LiveTelemetry(),
    val aeLocked: Boolean = false,
    val aspect: FrameAspect = FrameAspect.CLASSIC_35MM,
    val showGrid: Boolean = false,
    val isCapturing: Boolean = false,
    val shutterFlashActive: Boolean = false,
    val frameCount: Int = 0,
    val lastThumbnail: Bitmap? = null,
    val statusBanner: String? = null
)

private enum class ProControlTab {
    EV,
    SHUTTER,
    ISO
}

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    onRendererCreated: (PreviewRenderer) -> Unit,
    onSelectFilm: (FilmProfile) -> Unit,
    onFilmIsoChange: (Int) -> Unit,
    onGlobalZoomChange: (Float) -> Unit,
    onExposureModeChange: (ExposureMode) -> Unit,
    onEvChange: (Float) -> Unit,
    onManualShutterChange: (Long) -> Unit,
    onToggleAeLock: () -> Unit,
    onRemeterManual: () -> Unit,
    onToggleAspect: () -> Unit,
    onToggleGrid: () -> Unit,
    onTapFocus: (nx: Float, ny: Float) -> Unit,
    onShutterClick: () -> Unit,
    onOpenGallery: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var focusTapPoint by remember { mutableStateOf<Offset?>(null) }
    var viewfinderSize by remember { mutableStateOf(IntSize.Zero) }
    var showZoomHud by remember { mutableStateOf(false) }
    var showFilmSheet by remember { mutableStateOf(false) }
    var activeProTab by remember { mutableStateOf<ProControlTab?>(ProControlTab.EV) }

    val latestZoom by rememberUpdatedState(uiState.currentGlobalZoom)
    val latestMinZoom by rememberUpdatedState(uiState.minGlobalZoom)
    val latestMaxZoom by rememberUpdatedState(uiState.maxGlobalZoom)
    val latestOnZoomChange by rememberUpdatedState(onGlobalZoomChange)
    val latestOnTapFocus by rememberUpdatedState(onTapFocus)

    val filmAccent = Color(uiState.filmProfile.accentColorArgb)

    LaunchedEffect(focusTapPoint) {
        if (focusTapPoint != null) {
            delay(1500L)
            focusTapPoint = null
        }
    }

    LaunchedEffect(uiState.currentGlobalZoom, showZoomHud) {
        if (showZoomHud) {
            delay(1200L)
            showZoomHud = false
        }
    }

    // Keep activeProTab aligned when switching exposure modes
    LaunchedEffect(uiState.exposureMode) {
        if (uiState.exposureMode == ExposureMode.MANUAL && activeProTab == ProControlTab.EV) {
            activeProTab = ProControlTab.SHUTTER
        } else if (uiState.exposureMode == ExposureMode.AUTO && activeProTab == ProControlTab.SHUTTER) {
            activeProTab = ProControlTab.EV
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RFilmColors.XiaomiBlack)
    ) {
        // MAIN XIAOMI HYPEROS PRO CAMERA LAYOUT (viewfinder is ALWAYS 100% unobstructed!)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. XIAOMI MINIMALIST TOP BAR (tap chevron or swipe DOWN -> Film Roll List Sheet)
            XiaomiTopBar(
                uiState = uiState,
                filmSheetOpen = showFilmSheet,
                onToggleFilmSheet = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showFilmSheet = !showFilmSheet
                },
                onOpenFilmSheetBySwipe = {
                    if (!showFilmSheet) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showFilmSheet = true
                    }
                },
                onToggleAspect = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleAspect()
                }
            )

            // 2. LARGE UNOBSTRUCTED LIVE VIEWFINDER (exact 3:2 or 4:3 bounded inside available height)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val targetRatio = uiState.aspect.ratioPortrait
                val fittedWidth = if (maxWidth / targetRatio <= maxHeight) {
                    maxWidth
                } else {
                    maxHeight * targetRatio
                }
                val fittedHeight = fittedWidth / targetRatio

                Box(
                    modifier = Modifier
                        .size(width = fittedWidth, height = fittedHeight)
                        .clip(RoundedCornerShape(2.dp))
                        .onSizeChanged { viewfinderSize = it }
                        .pointerInput(Unit) {
                            // Unified conflict-free gesture handler:
                            // - 2-finger pinch -> smooth Leica zoom
                            // - 1-finger swipe DOWN -> Top Film Roll List
                            // - 1-finger swipe RIGHT-TO-LEFT -> toggle bottom Pro EV/S/ISO ruler
                            // - 1-finger tap -> AF-only focus
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val downPos = firstDown.position
                                var lastPos = downPos
                                var wasMultiTouch = false
                                var movedTooMuch = false
                                var triggeredSwipe = false
                                var runningZoom = latestZoom

                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        wasMultiTouch = true
                                        val zoomDelta = event.calculateZoom()
                                        if (abs(zoomDelta - 1f) > 0.005f) {
                                            runningZoom = (runningZoom * zoomDelta)
                                                .coerceIn(latestMinZoom, latestMaxZoom)
                                            showZoomHud = true
                                            latestOnZoomChange(runningZoom)
                                            event.changes.forEach { it.consume() }
                                        }
                                    } else if (!wasMultiTouch && pressedCount == 1) {
                                        lastPos = event.changes.first().position
                                        val dx = lastPos.x - downPos.x
                                        val dy = lastPos.y - downPos.y
                                        if (abs(dx) > 22f || abs(dy) > 22f) {
                                            movedTooMuch = true
                                        }
                                        if (!triggeredSwipe) {
                                            if (dy > 64f && abs(dy) > abs(dx) * 1.3f) {
                                                // Top-down swipe -> Film Roll List Sheet
                                                triggeredSwipe = true
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showFilmSheet = true
                                                event.changes.forEach { it.consume() }
                                            } else if (dx < -64f && abs(dx) > abs(dy) * 1.3f) {
                                                // Right-to-left swipe -> reveal/cycle bottom Pro ruler
                                                triggeredSwipe = true
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeProTab = when (activeProTab) {
                                                    null -> ProControlTab.EV
                                                    ProControlTab.EV -> if (uiState.filmProfile.allowedIsoOptions().size > 1) {
                                                        ProControlTab.ISO
                                                    } else if (uiState.capabilities.supportsManualExposure) {
                                                        ProControlTab.SHUTTER
                                                    } else {
                                                        ProControlTab.EV
                                                    }
                                                    ProControlTab.ISO -> if (uiState.capabilities.supportsManualExposure) {
                                                        ProControlTab.SHUTTER
                                                    } else {
                                                        ProControlTab.EV
                                                    }
                                                    ProControlTab.SHUTTER -> ProControlTab.EV
                                                }
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                if (!wasMultiTouch && !movedTooMuch && !triggeredSwipe &&
                                    viewfinderSize.width > 0 && viewfinderSize.height > 0
                                ) {
                                    focusTapPoint = downPos
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnTapFocus(
                                        downPos.x / viewfinderSize.width.toFloat(),
                                        downPos.y / viewfinderSize.height.toFloat()
                                    )
                                }
                            }
                        }
                ) {
                    val liveEvFineGain = if (uiState.exposureMode == ExposureMode.AUTO) {
                        uiState.capabilities.splitGentleEv(uiState.evCompensation).residualLinearGain
                    } else {
                        1.0f
                    }
                    LiveGlViewfinder(
                        filmProfile = uiState.filmProfile,
                        evFineGain = liveEvFineGain,
                        onSurfaceTextureReady = onSurfaceTextureReady,
                        onRendererCreated = onRendererCreated,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (uiState.showGrid) {
                        RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
                    }

                    // Focus reticle on tap (AF only)
                    focusTapPoint?.let { pt ->
                        val halfPx = with(LocalDensity.current) { 24.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (pt.x - halfPx).roundToInt(),
                                        (pt.y - halfPx).roundToInt()
                                    )
                                }
                                .size(48.dp)
                                .border(1.5.dp, RFilmColors.XiaomiGold, RoundedCornerShape(2.dp))
                        )
                    }

                    // Floating Leica zoom HUD while pinching or switching lens
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showZoomHud && uiState.statusBanner == null,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(260)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        val zoomLabel = String.format(Locale.US, "%.1fx", uiState.currentGlobalZoom)
                        Text(
                            text = "${uiState.currentEquivalent35mm}mm  ·  $zoomLabel",
                            color = RFilmColors.XiaomiGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(16.dp))
                                .border(0.5.dp, RFilmColors.XiaomiGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // Status toast inside top of viewfinder
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.statusBanner != null,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(300)),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = uiState.statusBanner.orEmpty(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.74f), RoundedCornerShape(16.dp))
                                .border(0.5.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // Classic analog LED frame counter in lower-right corner
                    Text(
                        text = String.format(Locale.US, "%02d", uiState.frameCount),
                        color = RFilmColors.XiaomiGold.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )

                    // Mechanical SLR shutter blackout blink
                    val blackoutAlpha by animateFloatAsState(
                        targetValue = if (uiState.shutterFlashActive) 0.96f else 0f,
                        animationSpec = tween(durationMillis = 90),
                        label = "shutterBlackout"
                    )
                    if (blackoutAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(blackoutAlpha)
                                .background(Color.Black)
                        )
                    }
                }
            }

            // 3. XIAOMI PRO BOTTOM CONTROL DECK (100% live viewfinder visibility while scrubbing EV/S/ISO!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RFilmColors.XiaomiBlack)
                    .padding(top = 6.dp, bottom = 14.dp, start = 14.dp, end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Row A: Xiaomi circular focal-length bar (15 · 23 · 35 · 50 · 115)
                if (uiState.focalPresets.size > 1) {
                    XiaomiFocalLengthBar(
                        presets = uiState.focalPresets,
                        currentEquivalent35mm = uiState.currentEquivalent35mm,
                        onSelectPreset = { preset ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showZoomHud = true
                            onGlobalZoomChange(preset.globalZoom)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Row B: Xiaomi Pro Parameter Strip (↺ · EV · S · ISO · AE-L · Mreža)
                val shownIso = if (uiState.exposureMode == ExposureMode.MANUAL) {
                    uiState.filmProfile.nominalIso.coerceIn(uiState.capabilities.isoRange)
                } else {
                    uiState.liveTelemetry.iso
                }
                val shownShutter = if (uiState.exposureMode == ExposureMode.MANUAL) {
                    uiState.manualShutterNs
                } else {
                    uiState.liveTelemetry.shutterNs
                }
                val isoOptions = uiState.filmProfile.allowedIsoOptions()
                val canReset = uiState.exposureMode == ExposureMode.MANUAL ||
                    abs(uiState.evCompensation) >= 0.05f ||
                    uiState.aeLocked

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Reset icon (↺) — restores Auto EV 0.0
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canReset) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (uiState.exposureMode == ExposureMode.MANUAL) {
                                    onExposureModeChange(ExposureMode.AUTO)
                                }
                                if (abs(uiState.evCompensation) >= 0.05f) {
                                    onEvChange(0f)
                                }
                                if (uiState.aeLocked) {
                                    onToggleAeLock()
                                }
                                activeProTab = ProControlTab.EV
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ResetArcGlyph(
                            color = if (canReset) Color.White else Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // EV parameter button
                    val evSelected = activeProTab == ProControlTab.EV
                    val evValueText = if (uiState.exposureMode == ExposureMode.AUTO) {
                        AnalogStops.formatEv(uiState.evCompensation)
                    } else {
                        val relEv = AnalogStops.computeRelativeEv(
                            manualIso = shownIso,
                            manualShutterNs = uiState.manualShutterNs,
                            meteredExposureProduct = uiState.meteredBaselineProduct
                        )
                        AnalogStops.formatEv(relEv)
                    }
                    XiaomiProParamCell(
                        value = evValueText,
                        label = "EV",
                        selected = evSelected,
                        highlighted = evSelected || (uiState.exposureMode == ExposureMode.AUTO && abs(uiState.evCompensation) >= 0.05f),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (uiState.exposureMode == ExposureMode.MANUAL) {
                                onExposureModeChange(ExposureMode.AUTO)
                            }
                            activeProTab = if (evSelected) null else ProControlTab.EV
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // S (Shutter Speed) parameter button
                    val shutterSelected = activeProTab == ProControlTab.SHUTTER
                    XiaomiProParamCell(
                        value = AnalogStops.formatShutter(shownShutter),
                        label = if (uiState.exposureMode == ExposureMode.MANUAL) "S M" else "S A",
                        selected = shutterSelected,
                        highlighted = shutterSelected || uiState.exposureMode == ExposureMode.MANUAL,
                        onClick = {
                            if (uiState.capabilities.supportsManualExposure) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (shutterSelected) {
                                    activeProTab = null
                                } else {
                                    if (uiState.exposureMode != ExposureMode.MANUAL) {
                                        onExposureModeChange(ExposureMode.MANUAL)
                                    }
                                    activeProTab = ProControlTab.SHUTTER
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // ISO parameter button
                    val isoSelected = activeProTab == ProControlTab.ISO
                    XiaomiProParamCell(
                        value = "$shownIso",
                        label = if (isoOptions.size > 1) "ISO XR" else "ISO DX",
                        selected = isoSelected,
                        highlighted = isoSelected || isoOptions.size > 1,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeProTab = if (isoSelected) null else ProControlTab.ISO
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // AE-L / CW Remeter button
                    XiaomiProParamCell(
                        value = if (uiState.exposureMode == ExposureMode.AUTO) {
                            if (uiState.aeLocked) "ON" else "OFF"
                        } else {
                            "CW"
                        },
                        label = if (uiState.exposureMode == ExposureMode.AUTO) "AE-L" else "MJER",
                        selected = false,
                        highlighted = uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (uiState.exposureMode == ExposureMode.AUTO) {
                                onToggleAeLock()
                            } else {
                                onRemeterManual()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // Grid (3x3) button
                    Column(
                        modifier = Modifier
                            .weight(0.85f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleGrid()
                            }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GridGlyph(
                            color = if (uiState.showGrid) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "3x3",
                            color = if (uiState.showGrid) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.55f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Row C: Xiaomi Pro Vertical-Ticks Ruler Dial (inline at bottom, live preview 100% visible!)
                if (activeProTab != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    when (activeProTab) {
                        ProControlTab.EV -> {
                            XiaomiTickRulerSlider(
                                stops = AnalogStops.EV_COMP_STOPS,
                                activeIndex = AnalogStops.EV_COMP_STOPS.indices.minByOrNull {
                                    abs(AnalogStops.EV_COMP_STOPS[it] - uiState.evCompensation)
                                } ?: (AnalogStops.EV_COMP_STOPS.size / 2),
                                currentLabel = AnalogStops.formatEv(uiState.evCompensation),
                                leftLabel = "-2.0",
                                centerLabel = "0",
                                rightLabel = "+2.0",
                                accent = RFilmColors.XiaomiGold,
                                onSelectIndex = { idx ->
                                    val chosenEv = AnalogStops.EV_COMP_STOPS[idx]
                                    if (abs(chosenEv - uiState.evCompensation) > 0.01f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onEvChange(chosenEv)
                                    }
                                },
                                onResetTap = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onEvChange(0f)
                                }
                            )
                        }

                        ProControlTab.SHUTTER -> {
                            val shutterStops = remember(uiState.capabilities) {
                                uiState.capabilities.supportedShutterStopsNs()
                            }
                            val activeShutterIdx = shutterStops.indices.minByOrNull {
                                abs(shutterStops[it] - uiState.manualShutterNs)
                            } ?: 0
                            XiaomiTickRulerSlider(
                                stops = shutterStops,
                                activeIndex = activeShutterIdx,
                                currentLabel = AnalogStops.formatShutter(uiState.manualShutterNs),
                                leftLabel = AnalogStops.formatShutter(shutterStops.first()),
                                centerLabel = AnalogStops.formatShutter(shutterStops[shutterStops.size / 2]),
                                rightLabel = AnalogStops.formatShutter(shutterStops.last()),
                                accent = RFilmColors.XiaomiGold,
                                onSelectIndex = { idx ->
                                    val chosenNs = shutterStops[idx]
                                    if (chosenNs != uiState.manualShutterNs) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onManualShutterChange(chosenNs)
                                    }
                                },
                                onResetTap = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRemeterManual()
                                }
                            )
                        }

                        ProControlTab.ISO -> {
                            XiaomiInlineIsoBar(
                                filmProfile = uiState.filmProfile,
                                options = isoOptions,
                                accent = RFilmColors.XiaomiGold,
                                onSelectIso = { chosenIso ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onFilmIsoChange(chosenIso)
                                }
                            )
                        }

                        null -> Unit
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Row D: Iconic Xiaomi 3-button Shutter Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Circular Gallery Thumbnail
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(RFilmColors.XiaomiCircleTile)
                            .border(1.2.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .clickable(enabled = uiState.lastThumbnail != null, onClick = onOpenGallery),
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.lastThumbnail != null) {
                            Image(
                                bitmap = uiState.lastThumbnail.asImageBitmap(),
                                contentDescription = "Posljednja fotografija",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "35mm",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Center: Iconic Xiaomi Leica White Shutter Button
                    XiaomiShutterButton(
                        isCapturing = uiState.isCapturing,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onShutterClick()
                        }
                    )

                    // Right: Quick Film Canister Button (opens Top Film List alongside swipe-down)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(RFilmColors.XiaomiCircleTile)
                            .border(1.2.dp, filmAccent.copy(alpha = 0.70f), CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFilmSheet = !showFilmSheet
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        FilmCanisterGlyph(
                            accent = filmAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 4. TOP SWIPE-DOWN FILM ROLL LIST SHEET (Full film names + film canister icon, Xiaomi frosted dark card)
        TopFilmListSheetOverlay(
            visible = showFilmSheet,
            films = uiState.availableFilms,
            activeFilm = uiState.filmProfile,
            onDismiss = { showFilmSheet = false },
            onSelectFilm = { chosen ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectFilm(chosen)
                showFilmSheet = false
            }
        )
    }
}

@Composable
private fun XiaomiProParamCell(
    value: String,
    label: String,
    selected: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = if (selected || highlighted) RFilmColors.XiaomiGold else Color.White
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) RFilmColors.XiaomiGold.copy(alpha = 0.14f) else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = activeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = if (selected) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.58f),
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Xiaomi Pro-style horizontal vertical-ticks exposure/shutter ruler.
 * Sits compactly above the shutter button so the user watches the live image react in real time
 * while pressing and dragging their finger smoothly left or right across the ticks.
 */
@Composable
private fun <T> XiaomiTickRulerSlider(
    stops: List<T>,
    activeIndex: Int,
    currentLabel: String,
    leftLabel: String,
    centerLabel: String,
    rightLabel: String,
    accent: Color,
    onSelectIndex: (Int) -> Unit,
    onResetTap: () -> Unit
) {
    if (stops.isEmpty()) return
    val clampedActive = activeIndex.coerceIn(0, stops.lastIndex)
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val latestActive by rememberUpdatedState(clampedActive)
    var trackWidthPx by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    val edgeInsetPx = with(density) { 18.dp.toPx() }

    // Visual tick count: at least 25 crisp vertical ticks across the bar (like Xiaomi Pro ruler)
    val totalVisualTicks = maxOf(stops.size, 25)
    val activeFraction = clampedActive.toFloat() / stops.lastIndex.coerceAtLeast(1).toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Scale reference labels + live active value centered above the ruler
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
        ) {
            Text(
                text = leftLabel,
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            Text(
                text = currentLabel,
                color = accent,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clickable(onClick = onResetTap)
            )
            Text(
                text = rightLabel,
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Tactile press-and-drag Xiaomi vertical tick ruler
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(stops.size) {
                    fun resolveIndexForX(x: Float): Int {
                        val width = trackWidthPx.coerceAtLeast(1f)
                        val usable = (width - edgeInsetPx * 2f).coerceAtLeast(1f)
                        val frac = ((x - edgeInsetPx) / usable).coerceIn(0f, 1f)
                        return (frac * stops.lastIndex).roundToInt().coerceIn(0, stops.lastIndex)
                    }

                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        var lastEmitted = latestActive
                        val downIdx = resolveIndexForX(firstDown.position.x)
                        if (downIdx != lastEmitted) {
                            lastEmitted = downIdx
                            latestOnSelect(downIdx)
                        }
                        firstDown.consume()

                        do {
                            val event = awaitPointerEvent()
                            val primary = event.changes.firstOrNull { it.pressed }
                            if (primary != null) {
                                val draggedIdx = resolveIndexForX(primary.position.x)
                                if (draggedIdx != lastEmitted) {
                                    lastEmitted = draggedIdx
                                    latestOnSelect(draggedIdx)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val leftX = edgeInsetPx
                val rightX = (size.width - edgeInsetPx).coerceAtLeast(leftX + 1f)
                val usableW = rightX - leftX
                val centerY = size.height * 0.56f
                val activeX = leftX + usableW * activeFraction

                for (i in 0 until totalVisualTicks) {
                    val frac = i.toFloat() / (totalVisualTicks - 1).coerceAtLeast(1).toFloat()
                    val x = leftX + usableW * frac
                    val edgeFade = 1f - 0.55f * abs(frac - 0.5f) * 2f
                    val isCenter = i == totalVisualTicks / 2
                    val isQuarter = i % (totalVisualTicks / 4).coerceAtLeast(1) == 0
                    val halfH = when {
                        isCenter -> 9.dp.toPx()
                        isQuarter -> 7.dp.toPx()
                        else -> 5.5.dp.toPx()
                    }
                    drawLine(
                        color = Color.White.copy(alpha = (if (isCenter) 0.85f else 0.55f) * edgeFade),
                        start = Offset(x, centerY - halfH),
                        end = Offset(x, centerY + halfH),
                        strokeWidth = if (isCenter) 1.6.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Tall glowing golden-amber active indicator needle (exact Xiaomi Pro style)
                drawLine(
                    color = accent,
                    start = Offset(activeX, centerY - 13.dp.toPx()),
                    end = Offset(activeX, centerY + 11.dp.toPx()),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun XiaomiInlineIsoBar(
    filmProfile: FilmProfile,
    options: List<Int>,
    accent: Color,
    onSelectIso: (Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        contentAlignment = Alignment.Center
    ) {
        if (options.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(RFilmColors.XiaomiCircleTile.copy(alpha = 0.85f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEach { iso ->
                    val selected = iso == filmProfile.nominalIso
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accent else Color.Transparent)
                            .clickable { onSelectIso(iso) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ISO $iso",
                            color = if (selected) RFilmColors.XiaomiBlack else Color.White,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(RFilmColors.XiaomiCircleTile.copy(alpha = 0.72f))
                    .border(0.6.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = filmProfile.displayName,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = "ISO ${filmProfile.nominalIso} (DX)",
                    color = accent,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun XiaomiTopBar(
    uiState: CameraUiState,
    filmSheetOpen: Boolean,
    onToggleFilmSheet: () -> Unit,
    onOpenFilmSheetBySwipe: () -> Unit,
    onToggleAspect: () -> Unit
) {
    var topDragY by remember { mutableStateOf(0f) }
    val filmAccent = Color(uiState.filmProfile.accentColorArgb)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(RFilmColors.XiaomiBlack)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { topDragY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        topDragY += dragAmount
                        if (topDragY > 36f) {
                            onOpenFilmSheetBySwipe()
                        }
                    }
                )
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left cluster: Resolution & RAW badge
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "12.5M",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
            if (uiState.rawSupported) {
                Text(
                    text = "RAW",
                    color = RFilmColors.XiaomiGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(0.8.dp, RFilmColors.XiaomiGold.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // Center: Iconic Xiaomi Leica chevron (down white when closed, up amber-gold when open)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleFilmSheet),
            contentAlignment = Alignment.Center
        ) {
            XiaomiChevronGlyph(
                pointUp = filmSheetOpen,
                color = if (filmSheetOpen) RFilmColors.XiaomiGold else Color.White,
                modifier = Modifier.size(width = 22.dp, height = 12.dp)
            )
        }

        // Right cluster: Bracketed Aspect icon ([3:2] / [4:3]) + stacked active film badge
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AspectBracketBadge(
                label = uiState.aspect.label,
                onClick = onToggleAspect
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleFilmSheet)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = uiState.filmProfile.code,
                    color = if (filmSheetOpen) RFilmColors.XiaomiGold else Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    lineHeight = 11.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(filmAccent)
                    )
                    Text(
                        text = "ISO ${uiState.filmProfile.nominalIso}",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        lineHeight = 10.sp
                    )
                }
            }
        }
    }
}

/**
 * Top swipe-down Film Roll List Sheet (Xiaomi HyperOS frosted dark card):
 * Displays a crisp vertical list of all 11 analog films with FULL film names and a custom
 * colored 35mm/110 film canister icon on each row.
 */
@Composable
private fun TopFilmListSheetOverlay(
    visible: Boolean,
    films: List<FilmProfile>,
    activeFilm: FilmProfile,
    onDismiss: () -> Unit,
    onSelectFilm: (FilmProfile) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(top = 50.dp)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 54.dp, bottom = 24.dp, start = 12.dp, end = 12.dp)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = tween(220),
                initialOffsetY = { fullHeight -> -fullHeight }
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(180),
                targetOffsetY = { fullHeight -> -fullHeight }
            ) + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            var swipeUpAccum by remember { mutableStateOf(0f) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(RFilmColors.XiaomiSheet)
                    .border(1.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(26.dp))
                    .padding(top = 16.dp, bottom = 10.dp, start = 14.dp, end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Izbor filma",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = "${films.size} analognih filmova",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(RFilmColors.XiaomiCircleTile)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✕",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Vertical list with full film names + analog film canister icon
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    films.forEach { film ->
                        val selected = film.id == activeFilm.id
                        val accent = Color(film.accentColorArgb)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.16f)
                                    else RFilmColors.XiaomiCircleTile.copy(alpha = 0.72f)
                                )
                                .border(
                                    width = if (selected) 1.25.dp else 0.6.dp,
                                    color = if (selected) accent else Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSelectFilm(film) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Analog film canister icon
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .border(0.75.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                FilmCanisterGlyph(
                                    accent = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            // Full film name + subtitle
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = film.displayName,
                                    color = if (selected) RFilmColors.XiaomiGold else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = film.subtitle,
                                    color = Color.White.copy(alpha = 0.58f),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // ISO badge / active indicator
                            val isoLabel = if (film.minIso < film.maxIso) {
                                "ISO ${film.minIso}-${film.maxIso}"
                            } else {
                                "ISO ${film.nominalIso}"
                            }
                            Text(
                                text = if (selected) "✓ $isoLabel" else isoLabel,
                                color = if (selected) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.72f),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom swipe-up grab handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { swipeUpAccum = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    swipeUpAccum += dragAmount
                                    if (swipeUpAccum < -36f) {
                                        onDismiss()
                                    }
                                }
                            )
                        }
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.36f))
                    )
                }
            }
        }
    }
}

/**
 * Custom Canvas-drawn miniature analog 35mm film canister icon (spool + canister body + leader tab).
 */
@Composable
private fun FilmCanisterGlyph(
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Top rewind spool nub
        drawRoundRect(
            color = Color.White.copy(alpha = 0.75f),
            topLeft = Offset(w * 0.28f, h * 0.05f),
            size = Size(w * 0.26f, h * 0.14f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )

        // Top metal rim
        drawRoundRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(w * 0.14f, h * 0.17f),
            size = Size(w * 0.54f, h * 0.10f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )

        // Canister body tinted with the film's signature brand color
        drawRoundRect(
            color = accent,
            topLeft = Offset(w * 0.17f, h * 0.27f),
            size = Size(w * 0.48f, h * 0.58f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )

        // Dark stripe label across canister body
        drawRect(
            color = Color.Black.copy(alpha = 0.32f),
            topLeft = Offset(w * 0.17f, h * 0.46f),
            size = Size(w * 0.48f, h * 0.18f)
        )

        // Bottom metal rim
        drawRoundRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(w * 0.14f, h * 0.85f),
            size = Size(w * 0.54f, h * 0.10f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )

        // Film leader tongue sticking out on the right side
        val leader = Path().apply {
            moveTo(w * 0.65f, h * 0.34f)
            lineTo(w * 0.90f, h * 0.34f)
            lineTo(w * 0.90f, h * 0.54f)
            lineTo(w * 0.78f, h * 0.72f)
            lineTo(w * 0.65f, h * 0.72f)
            close()
        }
        drawPath(path = leader, color = accent.copy(alpha = 0.75f))
    }
}

@Composable
private fun ResetArcGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 1.6.dp.toPx()
        val pad = size.width * 0.14f
        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 295f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        // Small arrowhead near top-right
        val tip = Offset(size.width * 0.68f, size.height * 0.24f)
        drawLine(color, tip, Offset(tip.x + 3.5.dp.toPx(), tip.y - 2.dp.toPx()), stroke, StrokeCap.Round)
        drawLine(color, tip, Offset(tip.x - 1.5.dp.toPx(), tip.y - 4.dp.toPx()), stroke, StrokeCap.Round)
    }
}

@Composable
private fun XiaomiChevronGlyph(
    pointUp: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val path = Path()
        val padX = size.width * 0.08f
        val padY = size.height * 0.18f
        if (pointUp) {
            path.moveTo(padX, size.height - padY)
            path.lineTo(size.width * 0.5f, padY)
            path.lineTo(size.width - padX, size.height - padY)
        } else {
            path.moveTo(padX, padY)
            path.lineTo(size.width * 0.5f, size.height - padY)
            path.lineTo(size.width - padX, padY)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun AspectBracketBadge(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 26.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = 1.5.dp.toPx()
            val c = Color.White
            val leg = 6.dp.toPx()
            val w = size.width
            val h = size.height
            drawLine(c, Offset(s, s), Offset(leg, s), s, StrokeCap.Round)
            drawLine(c, Offset(s, s), Offset(s, leg), s, StrokeCap.Round)
            drawLine(c, Offset(w - leg, s), Offset(w - s, s), s, StrokeCap.Round)
            drawLine(c, Offset(w - s, s), Offset(w - s, leg), s, StrokeCap.Round)
            drawLine(c, Offset(s, h - leg), Offset(s, h - s), s, StrokeCap.Round)
            drawLine(c, Offset(s, h - s), Offset(leg, h - s), s, StrokeCap.Round)
            drawLine(c, Offset(w - s, h - leg), Offset(w - s, h - s), s, StrokeCap.Round)
            drawLine(c, Offset(w - leg, h - s), Offset(w - s, h - s), s, StrokeCap.Round)
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun GridGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val pad = size.width * 0.10f
        val span = size.width - pad * 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(pad, pad),
            size = Size(span, span),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawLine(color, Offset(pad + span / 3f, pad), Offset(pad + span / 3f, pad + span), stroke * 0.85f)
        drawLine(color, Offset(pad + 2f * span / 3f, pad), Offset(pad + 2f * span / 3f, pad + span), stroke * 0.85f)
        drawLine(color, Offset(pad, pad + span / 3f), Offset(pad + span, pad + span / 3f), stroke * 0.85f)
        drawLine(color, Offset(pad, pad + 2f * span / 3f), Offset(pad + span, pad + 2f * span / 3f), stroke * 0.85f)
    }
}

@Composable
private fun XiaomiFocalLengthBar(
    presets: List<FocalPreset>,
    currentEquivalent35mm: Int,
    onSelectPreset: (FocalPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(RFilmColors.XiaomiCircleTile.copy(alpha = 0.72f), RoundedCornerShape(22.dp))
            .border(0.6.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 5.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val nearestPreset = presets.minByOrNull { abs(it.equivalent35mm - currentEquivalent35mm) }
        val nearestMatches = nearestPreset != null &&
            abs(nearestPreset.equivalent35mm - currentEquivalent35mm) <=
            (nearestPreset.equivalent35mm * 0.12f).coerceAtLeast(3f)

        presets.forEach { preset ->
            val selected = nearestMatches && preset == nearestPreset
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) Color.Black.copy(alpha = 0.65f) else Color.Transparent
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) RFilmColors.XiaomiGold else Color.Transparent,
                        shape = CircleShape
                    )
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = if (selected) 10.dp else 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selected) "${preset.label}mm" else preset.label,
                    color = when {
                        selected -> RFilmColors.XiaomiGold
                        preset.isNativeOptical -> Color.White
                        else -> Color.White.copy(alpha = 0.62f)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (selected || preset.isNativeOptical) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun XiaomiShutterButton(
    isCapturing: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(70.dp)
            .clip(CircleShape)
            .border(3.2.dp, Color.White, CircleShape)
            .clickable(enabled = !isCapturing, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = RFilmColors.XiaomiGold,
                strokeWidth = 2.8.dp,
                modifier = Modifier.size(32.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun CenterWeightedMeterCircle(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val radius = minOf(size.width, size.height) * 0.19f
        drawCircle(
            color = Color.White.copy(alpha = 0.20f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.2f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.26f),
            radius = 2.0f,
            center = center
        )
    }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 1f
        val gridColor = Color.White.copy(alpha = 0.22f)
        val w = size.width
        val h = size.height
        drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
        drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
        drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
        drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
    }
}

@Composable
private fun LiveGlViewfinder(
    filmProfile: FilmProfile,
    evFineGain: Float,
    onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    onRendererCreated: (PreviewRenderer) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var rendererRef by remember { mutableStateOf<PreviewRenderer?>(null) }

    LaunchedEffect(filmProfile, evFineGain) {
        rendererRef?.filmProfile = filmProfile
        rendererRef?.evFineGain = evFineGain
        glViewRef?.requestRender()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef?.onPause()
                Lifecycle.Event.ON_DESTROY -> rendererRef?.release()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            rendererRef?.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            GLSurfaceView(ctx).apply {
                setEGLContextClientVersion(3)
                val renderer = PreviewRenderer(
                    onSurfaceTextureReady = onSurfaceTextureReady,
                    requestRender = { requestRender() }
                ).apply {
                    this.filmProfile = filmProfile
                    this.evFineGain = evFineGain
                }
                rendererRef = renderer
                onRendererCreated(renderer)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                glViewRef = this
            }
        }
    )
}

@Composable
fun CameraPermissionScreen(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RFilmColors.XiaomiBlack)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .background(RFilmColors.XiaomiGold, RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = "R-FILM ANALOG",
                color = RFilmColors.XiaomiBlack,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.permission_title),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_description),
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = if (permanentlyDenied) onOpenSettings else onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = RFilmColors.XiaomiGold,
                contentColor = RFilmColors.XiaomiBlack
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                text = stringResource(
                    if (permanentlyDenied) R.string.permission_settings else R.string.permission_grant
                ),
                fontWeight = FontWeight.Bold
            )
        }
    }
}
