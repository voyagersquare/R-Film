package com.voyagersquare.rfilm.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
    val currentGlobalZoom: Float = 1.0f,
    val currentEquivalent35mm: Int = 23,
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
    var showSettingsDrawer by remember { mutableStateOf(false) }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RFilmColors.XiaomiBlack)
    ) {
        // MAIN XIAOMI HYPEROS LEICA CAMERA LAYOUT
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. XIAOMI LEICA MINIMALIST TOP BAR (tap chevron or swipe DOWN -> Film Roll Sheet)
            XiaomiTopBar(
                uiState = uiState,
                filmSheetOpen = showFilmSheet,
                onToggleFilmSheet = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showSettingsDrawer = false
                    showFilmSheet = !showFilmSheet
                },
                onOpenFilmSheetBySwipe = {
                    if (!showFilmSheet) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showSettingsDrawer = false
                        showFilmSheet = true
                    }
                },
                onToggleAspect = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleAspect()
                }
            )

            // 2. LARGE UNCLUTTERED LIVE VIEWFINDER (exact 3:2 or 4:3 bounded area)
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
                            // - 1-finger swipe DOWN -> Top Film Roll Sheet
                            // - 1-finger swipe RIGHT-TO-LEFT -> Right ISO & Exposure Settings Drawer
                            // - 1-finger tap -> AF-only focus
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val downPos = firstDown.position
                                var lastPos = downPos
                                var wasMultiTouch = false
                                var movedTooMuch = false
                                var triggeredOverlaySwipe = false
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
                                        if (!triggeredOverlaySwipe) {
                                            if (dy > 64f && abs(dy) > abs(dx) * 1.3f) {
                                                // Top-down swipe -> Film Roll Sheet
                                                triggeredOverlaySwipe = true
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showSettingsDrawer = false
                                                showFilmSheet = true
                                                event.changes.forEach { it.consume() }
                                            } else if (dx < -64f && abs(dx) > abs(dy) * 1.3f) {
                                                // Right-to-left swipe -> ISO & Exposure Settings Drawer
                                                triggeredOverlaySwipe = true
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showFilmSheet = false
                                                showSettingsDrawer = true
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                if (!wasMultiTouch && !movedTooMuch && !triggeredOverlaySwipe &&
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
                    LiveGlViewfinder(
                        filmProfile = uiState.filmProfile,
                        onSurfaceTextureReady = onSurfaceTextureReady,
                        onRendererCreated = onRendererCreated,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle analog Center-Weighted metering circle
                    CenterWeightedMeterCircle(modifier = Modifier.fillMaxSize())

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
                            .padding(top = 12.dp)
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
                            .padding(top = 12.dp)
                    ) {
                        Text(
                            text = uiState.statusBanner.orEmpty(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                                .border(0.5.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    // Subtle right-edge handle hint for Right-to-Left Settings Drawer
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clip(RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .border(
                                0.5.dp,
                                RFilmColors.XiaomiSheetBorder,
                                RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFilmSheet = false
                                showSettingsDrawer = true
                            }
                            .padding(horizontal = 5.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 26.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(RFilmColors.XiaomiGold.copy(alpha = 0.85f))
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
                            .padding(10.dp)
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

            // 3. CLEAN XIAOMI LEICA BOTTOM DECK (Focal Pills + Live Exposure Pill + 3-Button Shutter Row)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RFilmColors.XiaomiBlack)
                    .padding(top = 10.dp, bottom = 18.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Leica circular focal length buttons (15 · 23 · 35 · 50 · 115)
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
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Compact live exposure readout pill (tapping opens Right ISO & Exposure Settings Drawer)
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
                val modeTag = if (uiState.exposureMode == ExposureMode.MANUAL) "M" else "AUTO"
                val evTag = if (uiState.exposureMode == ExposureMode.AUTO && abs(uiState.evCompensation) >= 0.05f) {
                    "  ·  EV ${AnalogStops.formatEv(uiState.evCompensation)}"
                } else {
                    ""
                }
                val aelTag = if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) "  ·  AE-L" else ""
                val hasActiveOverride = uiState.exposureMode == ExposureMode.MANUAL ||
                    uiState.aeLocked ||
                    abs(uiState.evCompensation) >= 0.05f

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(RFilmColors.XiaomiCircleTile.copy(alpha = 0.72f))
                        .border(
                            0.6.dp,
                            if (hasActiveOverride) RFilmColors.XiaomiGold.copy(alpha = 0.65f) else RFilmColors.XiaomiSheetBorder,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showFilmSheet = false
                            showSettingsDrawer = true
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(filmAccent)
                    )
                    Text(
                        text = "$modeTag  ·  ISO $shownIso  ·  ${AnalogStops.formatShutter(shownShutter)}$evTag$aelTag",
                        color = if (hasActiveOverride) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Iconic Xiaomi Leica 3-button Shutter Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Circular Gallery Thumbnail
                    Box(
                        modifier = Modifier
                            .size(50.dp)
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
                                fontSize = 10.sp,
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

                    // Right: Circular Settings / ISO Drawer Button
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasActiveOverride) RFilmColors.XiaomiGold.copy(alpha = 0.22f)
                                else RFilmColors.XiaomiCircleTile
                            )
                            .border(
                                1.2.dp,
                                if (hasActiveOverride) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.22f),
                                CircleShape
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFilmSheet = false
                                showSettingsDrawer = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        SlidersGlyph(
                            color = if (hasActiveOverride) RFilmColors.XiaomiGold else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 4. TOP SWIPE-DOWN FILM ROLL SHEET (Xiaomi HyperOS frosted dark rounded card)
        TopFilmSheetOverlay(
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

        // 5. RIGHT-TO-LEFT SWIPE ISO & EXPOSURE SETTINGS DRAWER (Xiaomi HyperOS frosted dark panel)
        RightSettingsDrawerOverlay(
            visible = showSettingsDrawer,
            uiState = uiState,
            filmAccent = filmAccent,
            onDismiss = { showSettingsDrawer = false },
            onFilmIsoChange = { iso ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onFilmIsoChange(iso)
            },
            onExposureModeChange = { mode ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onExposureModeChange(mode)
            },
            onEvChange = { ev ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onEvChange(ev)
            },
            onManualShutterChange = { ns ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onManualShutterChange(ns)
            },
            onToggleAeLock = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleAeLock()
            },
            onRemeterManual = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRemeterManual()
            },
            onToggleAspect = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleAspect()
            },
            onToggleGrid = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleGrid()
            }
        )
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
            .height(52.dp)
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
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left cluster: Resolution & RAW indicator (styled like Xiaomi's "12.5M")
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
                letterSpacing = 0.2.sp
            )
            if (uiState.rawSupported) {
                Text(
                    text = "RAW",
                    color = RFilmColors.XiaomiGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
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

        // Right cluster: Bracketed Aspect icon ([3:2] / [4:3]) + stacked Leica-style active film badge
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AspectBracketBadge(
                label = uiState.aspect.label,
                onClick = onToggleAspect
            )
            Spacer(modifier = Modifier.width(12.dp))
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
                    letterSpacing = 0.4.sp,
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
                        lineHeight = 10.sp
                    )
                }
            }
        }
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
            // Top-left corner
            drawLine(c, Offset(s, s), Offset(leg, s), s, StrokeCap.Round)
            drawLine(c, Offset(s, s), Offset(s, leg), s, StrokeCap.Round)
            // Top-right corner
            drawLine(c, Offset(w - leg, s), Offset(w - s, s), s, StrokeCap.Round)
            drawLine(c, Offset(w - s, s), Offset(w - s, leg), s, StrokeCap.Round)
            // Bottom-left corner
            drawLine(c, Offset(s, h - leg), Offset(s, h - s), s, StrokeCap.Round)
            drawLine(c, Offset(s, h - s), Offset(leg, h - s), s, StrokeCap.Round)
            // Bottom-right corner
            drawLine(c, Offset(w - s, h - leg), Offset(w - s, h - s), s, StrokeCap.Round)
            drawLine(c, Offset(w - leg, h - s), Offset(w - s, h - s), s, StrokeCap.Round)
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SlidersGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 1.8.dp.toPx()
        val y1 = size.height * 0.24f
        val y2 = size.height * 0.50f
        val y3 = size.height * 0.76f
        val left = size.width * 0.12f
        val right = size.width * 0.88f
        val knobR = 2.6.dp.toPx()

        drawLine(color, Offset(left, y1), Offset(right, y1), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, y2), Offset(right, y2), stroke, StrokeCap.Round)
        drawLine(color, Offset(left, y3), Offset(right, y3), stroke, StrokeCap.Round)

        drawCircle(RFilmColors.XiaomiBlack, knobR + 0.6.dp.toPx(), Offset(size.width * 0.34f, y1))
        drawCircle(color, knobR, Offset(size.width * 0.34f, y1))

        drawCircle(RFilmColors.XiaomiBlack, knobR + 0.6.dp.toPx(), Offset(size.width * 0.68f, y2))
        drawCircle(color, knobR, Offset(size.width * 0.68f, y2))

        drawCircle(RFilmColors.XiaomiBlack, knobR + 0.6.dp.toPx(), Offset(size.width * 0.42f, y3))
        drawCircle(color, knobR, Offset(size.width * 0.42f, y3))
    }
}

@Composable
private fun GridGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val stroke = 1.6.dp.toPx()
        val pad = size.width * 0.12f
        val span = size.width - pad * 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(pad, pad),
            size = Size(span, span),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawLine(color, Offset(pad + span / 3f, pad), Offset(pad + span / 3f, pad + span), stroke * 0.85f)
        drawLine(color, Offset(pad + 2f * span / 3f, pad), Offset(pad + 2f * span / 3f, pad + span), stroke * 0.85f)
        drawLine(color, Offset(pad, pad + span / 3f), Offset(pad + span, pad + span / 3f), stroke * 0.85f)
        drawLine(color, Offset(pad, pad + 2f * span / 3f), Offset(pad + span, pad + 2f * span / 3f), stroke * 0.85f)
    }
}

/**
 * Top swipe-down Film Roll Sheet styled after Xiaomi HyperOS Camera's translucent rounded dark panel
 * with a 3-column circular tile grid of all analog film rolls.
 */
@Composable
private fun TopFilmSheetOverlay(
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
                .padding(top = 52.dp)
                .background(Color.Black.copy(alpha = 0.52f))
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
            .padding(top = 54.dp, start = 12.dp, end = 12.dp)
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
                    .clip(RoundedCornerShape(28.dp))
                    .background(RFilmColors.XiaomiSheet)
                    .border(1.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(28.dp))
                    .padding(top = 18.dp, bottom = 12.dp, start = 14.dp, end = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Izbor filma",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${films.size} analognih emulzija · ${activeFilm.displayName}",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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

                Spacer(modifier = Modifier.height(16.dp))

                // 3-column Xiaomi circular film tile grid
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val rows = films.chunked(3)
                    rows.forEach { rowFilms ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowFilms.forEach { film ->
                                val selected = film.id == activeFilm.id
                                val accent = Color(film.accentColorArgb)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onSelectFilm(film) }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) accent.copy(alpha = 0.24f)
                                                else RFilmColors.XiaomiCircleTile
                                            )
                                            .border(
                                                width = if (selected) 1.75.dp else 0.75.dp,
                                                color = if (selected) accent else Color.White.copy(alpha = 0.10f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 20.dp, height = 3.5.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(accent)
                                            )
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = film.code,
                                                color = if (selected) accent else Color.White,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(7.dp))
                                    Text(
                                        text = film.displayName,
                                        color = if (selected) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.90f),
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (film.minIso < film.maxIso) {
                                            "ISO ${film.minIso}-${film.maxIso}"
                                        } else {
                                            "ISO ${film.nominalIso}"
                                        },
                                        color = Color.White.copy(alpha = 0.48f),
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            repeat(3 - rowFilms.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom swipe-up grab handle (matching Xiaomi sheet handle)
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
 * Right-to-left swipe Settings & ISO Drawer styled after Xiaomi HyperOS Camera's frosted dark glass UI.
 * Hosts ISO / ASA rating, AUTO / MANUAL mode, tactile press-and-drag EV slider, Manual Shutter dial,
 * AE-L / METER, Grid, and Frame Aspect controls without cluttering the viewfinder.
 */
@Composable
private fun RightSettingsDrawerOverlay(
    visible: Boolean,
    uiState: CameraUiState,
    filmAccent: Color,
    onDismiss: () -> Unit,
    onFilmIsoChange: (Int) -> Unit,
    onExposureModeChange: (ExposureMode) -> Unit,
    onEvChange: (Float) -> Unit,
    onManualShutterChange: (Long) -> Unit,
    onToggleAeLock: () -> Unit,
    onRemeterManual: () -> Unit,
    onToggleAspect: () -> Unit,
    onToggleGrid: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                animationSpec = tween(220),
                initialOffsetX = { fullWidth -> fullWidth }
            ),
            exit = slideOutHorizontally(
                animationSpec = tween(180),
                targetOffsetX = { fullWidth -> fullWidth }
            ),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            var headerDragX by remember { mutableStateOf(0f) }
            val isoOptions = uiState.filmProfile.allowedIsoOptions()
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

            Column(
                modifier = Modifier
                    .width(296.dp)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                    .background(RFilmColors.XiaomiSheet)
                    .border(
                        1.dp,
                        RFilmColors.XiaomiSheetBorder,
                        RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                // Swipeable header (dragging right on header closes drawer without conflicting with EV slider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { headerDragX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    headerDragX += dragAmount
                                    if (headerDragX > 48f) {
                                        onDismiss()
                                    }
                                }
                            )
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Postavke & ISO",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "ISO $shownIso · ${AnalogStops.formatShutter(shownShutter)} · Center-Weighted",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(RFilmColors.XiaomiCircleTile)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✕",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 1. Xiaomi-style 3-circle quick toggles (Mode, AE-L/Meter, Grid)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        XiaomiCircleToggleTile(
                            title = if (uiState.exposureMode == ExposureMode.MANUAL) "Manual" else "Auto",
                            active = uiState.exposureMode == ExposureMode.MANUAL,
                            enabled = uiState.capabilities.supportsManualExposure,
                            onClick = {
                                val next = if (uiState.exposureMode == ExposureMode.AUTO) {
                                    ExposureMode.MANUAL
                                } else {
                                    ExposureMode.AUTO
                                }
                                onExposureModeChange(next)
                            },
                            modifier = Modifier.weight(1f)
                        ) { tint ->
                            Text(
                                text = if (uiState.exposureMode == ExposureMode.MANUAL) "M" else "A",
                                color = tint,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        XiaomiCircleToggleTile(
                            title = if (uiState.exposureMode == ExposureMode.AUTO) "AE-L" else "Izmjeri",
                            active = uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO,
                            enabled = true,
                            onClick = {
                                if (uiState.exposureMode == ExposureMode.AUTO) {
                                    onToggleAeLock()
                                } else {
                                    onRemeterManual()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { tint ->
                            Text(
                                text = if (uiState.exposureMode == ExposureMode.AUTO) "AE" else "CW",
                                color = tint,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        XiaomiCircleToggleTile(
                            title = "Mreža",
                            active = uiState.showGrid,
                            enabled = true,
                            onClick = onToggleGrid,
                            modifier = Modifier.weight(1f)
                        ) { tint ->
                            GridGlyph(
                                color = tint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // 2. Film ASA / ISO selector (variable for XR stocks, locked info for DX stocks)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ASA / ISO filma",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isoOptions.size > 1) "XR raspon" else "DX fiksno",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 10.sp
                            )
                        }
                        if (isoOptions.size > 1) {
                            FilmIsoSelectorRow(
                                options = isoOptions,
                                selectedIso = uiState.filmProfile.nominalIso,
                                accent = RFilmColors.XiaomiGold,
                                onSelectIso = onFilmIsoChange
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(RFilmColors.XiaomiCircleTile)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(filmAccent)
                                    )
                                    Text(
                                        text = uiState.filmProfile.displayName,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "ISO ${uiState.filmProfile.nominalIso}",
                                    color = RFilmColors.XiaomiGold,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // 3. Exposure compensation tactile drag slider (AUTO) or Shutter speed dial (MANUAL)
                    if (uiState.exposureMode == ExposureMode.AUTO) {
                        EvCompensationDial(
                            currentEv = uiState.evCompensation,
                            accent = RFilmColors.XiaomiGold,
                            onEvChange = onEvChange
                        )
                    } else {
                        val fixedIso = uiState.filmProfile.nominalIso.coerceIn(uiState.capabilities.isoRange)
                        val relativeEv = AnalogStops.computeRelativeEv(
                            manualIso = fixedIso,
                            manualShutterNs = uiState.manualShutterNs,
                            meteredExposureProduct = uiState.meteredBaselineProduct
                        )
                        ManualShutterDeck(
                            capabilities = uiState.capabilities,
                            fixedFilmIso = fixedIso,
                            isVariableIso = isoOptions.size > 1,
                            selectedShutterNs = uiState.manualShutterNs,
                            relativeEv = relativeEv,
                            accent = RFilmColors.XiaomiGold,
                            onShutterChange = onManualShutterChange
                        )
                    }

                    // 4. Frame Aspect Ratio toggle (3:2 Classic vs 4:3 Full Sensor)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Format kadra",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(RFilmColors.XiaomiCircleTile)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                FrameAspect.CLASSIC_35MM to "3:2 Klasik",
                                FrameAspect.SENSOR_4_3 to "4:3 Puni"
                            ).forEach { (aspectOption, label) ->
                                val selected = uiState.aspect == aspectOption
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) RFilmColors.XiaomiGold else Color.Transparent)
                                        .clickable {
                                            if (!selected) onToggleAspect()
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) RFilmColors.XiaomiBlack else Color.White.copy(alpha = 0.82f),
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom swipe-right hint
                Text(
                    text = "Povuci udesno na vrhu za zatvaranje →",
                    color = Color.White.copy(alpha = 0.42f),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { headerDragX = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    headerDragX += dragAmount
                                    if (headerDragX > 40f) {
                                        onDismiss()
                                    }
                                }
                            )
                        }
                        .padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun XiaomiCircleToggleTile(
    title: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable (Color) -> Unit
) {
    val tint = when {
        !enabled -> Color.White.copy(alpha = 0.30f)
        active -> RFilmColors.XiaomiGold
        else -> Color.White
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (active) RFilmColors.XiaomiGold.copy(alpha = 0.20f)
                    else RFilmColors.XiaomiCircleTile
                )
                .border(
                    width = if (active) 1.5.dp else 0.75.dp,
                    color = if (active) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.10f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            iconContent(tint)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            color = if (active) RFilmColors.XiaomiGold else Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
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
            .background(RFilmColors.XiaomiCircleTile.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
            .border(0.6.dp, RFilmColors.XiaomiSheetBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                    .padding(horizontal = if (selected) 11.dp else 9.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selected) "${preset.label}mm" else preset.label,
                    color = when {
                        selected -> RFilmColors.XiaomiGold
                        preset.isNativeOptical -> Color.White
                        else -> Color.White.copy(alpha = 0.65f)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (selected || preset.isNativeOptical) FontWeight.Bold else FontWeight.Medium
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
            .size(74.dp)
            .clip(CircleShape)
            .border(3.5.dp, Color.White, CircleShape)
            .clickable(enabled = !isCapturing, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = RFilmColors.XiaomiGold,
                strokeWidth = 2.8.dp,
                modifier = Modifier.size(34.dp)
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
private fun EvCompensationDial(
    currentEv: Float,
    accent: Color,
    onEvChange: (Float) -> Unit
) {
    val stops = AnalogStops.EV_COMP_STOPS
    val latestOnEvChange by rememberUpdatedState(onEvChange)
    val latestCurrentEv by rememberUpdatedState(currentEv)
    var trackWidthPx by remember { mutableStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val edgeInsetPx = with(density) { 16.dp.toPx() }

    val activeIndex = remember(currentEv) {
        stops.indices.minByOrNull { abs(stops[it] - currentEv) } ?: (stops.size / 2)
    }
    val activeFraction = activeIndex.toFloat() / stops.lastIndex.coerceAtLeast(1).toFloat()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ekspozicija (EV)",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "EV ${AnalogStops.formatEv(currentEv)}",
                color = if (abs(currentEv) < 0.05f) Color.White else accent,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onEvChange(0f) }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(RFilmColors.XiaomiCircleTile)
                .border(
                    width = if (isDragging) 1.2.dp else 0.6.dp,
                    color = if (isDragging) accent.copy(alpha = 0.85f) else RFilmColors.XiaomiSheetBorder,
                    shape = RoundedCornerShape(14.dp)
                )
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(stops) {
                    fun resolveStopForX(x: Float): Float {
                        val width = trackWidthPx.coerceAtLeast(1f)
                        val usable = (width - edgeInsetPx * 2f).coerceAtLeast(1f)
                        val frac = ((x - edgeInsetPx) / usable).coerceIn(0f, 1f)
                        val idx = (frac * stops.lastIndex).roundToInt().coerceIn(0, stops.lastIndex)
                        return stops[idx]
                    }

                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        isDragging = true
                        var lastEmitted = latestCurrentEv
                        val downStop = resolveStopForX(firstDown.position.x)
                        if (abs(downStop - lastEmitted) > 0.01f) {
                            lastEmitted = downStop
                            latestOnEvChange(downStop)
                        }
                        firstDown.consume()

                        try {
                            do {
                                val event = awaitPointerEvent()
                                val primary = event.changes.firstOrNull { it.pressed }
                                if (primary != null) {
                                    val draggedStop = resolveStopForX(primary.position.x)
                                    if (abs(draggedStop - lastEmitted) > 0.01f) {
                                        lastEmitted = draggedStop
                                        latestOnEvChange(draggedStop)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isDragging = false
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val leftX = edgeInsetPx
                val rightX = (size.width - edgeInsetPx).coerceAtLeast(leftX + 1f)
                val centerX = (leftX + rightX) * 0.5f
                val thumbX = leftX + (rightX - leftX) * activeFraction
                val railY = size.height * 0.38f

                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(leftX, railY),
                    end = Offset(rightX, railY),
                    strokeWidth = 2.dp.toPx()
                )

                if (abs(thumbX - centerX) > 1f) {
                    drawLine(
                        color = accent.copy(alpha = 0.90f),
                        start = Offset(centerX, railY),
                        end = Offset(thumbX, railY),
                        strokeWidth = 3.dp.toPx()
                    )
                }

                stops.forEachIndexed { idx, stop ->
                    val frac = idx.toFloat() / stops.lastIndex.coerceAtLeast(1).toFloat()
                    val x = leftX + (rightX - leftX) * frac
                    val isMajor = abs(stop - stop.roundToInt().toFloat()) < 0.05f
                    val isSelected = idx == activeIndex
                    val tickHalf = when {
                        isSelected -> 8.dp.toPx()
                        isMajor -> 5.5.dp.toPx()
                        else -> 3.5.dp.toPx()
                    }
                    val tickColor = when {
                        isSelected -> accent
                        isMajor -> Color.White.copy(alpha = 0.78f)
                        else -> Color.White.copy(alpha = 0.36f)
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(x, railY - tickHalf),
                        end = Offset(x, railY + tickHalf),
                        strokeWidth = if (isSelected) 2.5.dp.toPx() else if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }

                val thumbRadius = if (isDragging) 9.dp.toPx() else 7.5.dp.toPx()
                drawCircle(
                    color = RFilmColors.XiaomiBlack,
                    radius = thumbRadius,
                    center = Offset(thumbX, railY)
                )
                drawCircle(
                    color = accent,
                    radius = thumbRadius,
                    center = Offset(thumbX, railY),
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = accent,
                    radius = 2.5.dp.toPx(),
                    center = Offset(thumbX, railY)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(-2, -1, 0, 1, 2).forEach { major ->
                    val isSelected = abs(currentEv - major.toFloat()) < 0.16f
                    val label = if (major > 0) "+$major" else "$major"
                    Text(
                        text = label,
                        color = if (isSelected) accent else Color.White.copy(alpha = 0.55f),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FilmIsoSelectorRow(
    options: List<Int>,
    selectedIso: Int,
    accent: Color,
    onSelectIso: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(RFilmColors.XiaomiCircleTile)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { iso ->
            val selected = iso == selectedIso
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
                    color = if (selected) RFilmColors.XiaomiBlack else Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ManualShutterDeck(
    capabilities: CameraCapabilities,
    fixedFilmIso: Int,
    isVariableIso: Boolean,
    selectedShutterNs: Long,
    relativeEv: Float,
    accent: Color,
    onShutterChange: (Long) -> Unit
) {
    val shutterStops = remember(capabilities) { capabilities.supportedShutterStopsNs() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isVariableIso) "Brzina zatvarača (ISO $fixedFilmIso)" else "Brzina zatvarača",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            val meterColor = when {
                abs(relativeEv) <= 0.35f -> Color.White
                abs(relativeEv) >= 1.8f -> RFilmColors.MeterAlert
                else -> accent
            }
            Text(
                text = "CW ${AnalogStops.formatEv(relativeEv)} EV",
                color = meterColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            shutterStops.forEach { ns ->
                val selected = ns == selectedShutterNs
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent else RFilmColors.XiaomiCircleTile)
                        .border(
                            0.75.dp,
                            if (selected) accent else RFilmColors.XiaomiSheetBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onShutterChange(ns) }
                        .padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = AnalogStops.formatShutter(ns),
                        color = if (selected) RFilmColors.XiaomiBlack else Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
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
    onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    onRendererCreated: (PreviewRenderer) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    var rendererRef by remember { mutableStateOf<PreviewRenderer?>(null) }

    LaunchedEffect(filmProfile) {
        rendererRef?.filmProfile = filmProfile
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
