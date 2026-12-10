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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
    var showFilmDrawer by remember { mutableStateOf(false) }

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
            .background(RFilmColors.Obsidian)
    ) {
        // MAIN CAMERA LAYOUT (strictly bounded sections so GLSurfaceView NEVER overlaps bars)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. TOP ENGRAVED FILM & TELEMETRY BAR (fixed clear height, never overlapped)
            TopCameraStrip(
                uiState = uiState,
                onOpenFilmDrawer = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showFilmDrawer = true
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

            // 2. STRICTLY BOUNDED VIEWFINDER AREA (BoxWithConstraints fits exact 3:2 or 4:3 inside available height)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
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
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                        .onSizeChanged { viewfinderSize = it }
                        .pointerInput(Unit) {
                            // Unified conflict-free gesture handler:
                            // - 2-finger pinch -> smooth Leica zoom
                            // - 1-finger right-to-left swipe -> open Film Roll Drawer
                            // - 1-finger tap -> AF-only focus
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val downPos = firstDown.position
                                var lastPos = downPos
                                var wasMultiTouch = false
                                var movedTooMuch = false
                                var triggeredDrawerSwipe = false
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
                                        // Right-to-left horizontal swipe opens Film Roll Drawer
                                        if (!triggeredDrawerSwipe && dx < -64f && abs(dx) > abs(dy) * 1.35f) {
                                            triggeredDrawerSwipe = true
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showFilmDrawer = true
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                if (!wasMultiTouch && !movedTooMuch && !triggeredDrawerSwipe &&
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

                    // Subtle Nikon FM2 / Leica M6 Center-Weighted metering circle
                    CenterWeightedMeterCircle(modifier = Modifier.fillMaxSize())

                    if (uiState.showGrid) {
                        RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
                    }

                    // Focus reticle on tap (AF only)
                    focusTapPoint?.let { pt ->
                        val halfPx = with(LocalDensity.current) { 22.dp.toPx() }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (pt.x - halfPx).roundToInt(),
                                        (pt.y - halfPx).roundToInt()
                                    )
                                }
                                .size(44.dp)
                                .border(1.5.dp, filmAccent)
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
                            color = filmAccent,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                                .border(0.5.dp, filmAccent.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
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
                            color = RFilmColors.SilverCream,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.76f), RoundedCornerShape(4.dp))
                                .border(0.5.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    // Subtle right-edge swipe tab hint for Film Roll Drawer
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(
                                0.5.dp,
                                filmAccent.copy(alpha = 0.5f),
                                RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showFilmDrawer = true
                            }
                            .padding(horizontal = 5.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 24.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(filmAccent.copy(alpha = 0.85f))
                        )
                    }

                    // Classic 35mm LED frame counter in lower-right corner
                    Text(
                        text = String.format(Locale.US, "%02d", uiState.frameCount),
                        color = filmAccent.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(2.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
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

            // 3. DEDICATED LEICA FOCAL-LENGTH BAR (outside GLSurfaceView -> always 100% visible & tappable)
            if (uiState.focalPresets.size > 1) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FocalLengthSelectorBar(
                        presets = uiState.focalPresets,
                        currentEquivalent35mm = uiState.currentEquivalent35mm,
                        accentColor = filmAccent,
                        onSelectPreset = { preset ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showZoomHud = true
                            onGlobalZoomChange(preset.globalZoom)
                        }
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 4. ANALOG EXPOSURE CONTROL DECK (FIXED FILM ISO + CENTER-WEIGHTED METER)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RFilmColors.BodyMatte)
                    .border(0.5.dp, RFilmColors.Hairline)
                    .padding(top = 10.dp, bottom = 12.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .background(RFilmColors.ControlDeck, RoundedCornerShape(4.dp))
                            .border(0.5.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                            .padding(2.dp)
                    ) {
                        ModePill(
                            label = "AUTO",
                            selected = uiState.exposureMode == ExposureMode.AUTO,
                            accent = filmAccent,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExposureModeChange(ExposureMode.AUTO)
                            }
                        )
                        if (uiState.capabilities.supportsManualExposure) {
                            ModePill(
                                label = "M",
                                selected = uiState.exposureMode == ExposureMode.MANUAL,
                                accent = filmAccent,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExposureModeChange(ExposureMode.MANUAL)
                                }
                            )
                        }
                    }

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

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) {
                            Text(
                                text = "AE-L  ",
                                color = filmAccent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "ISO $shownIso  ·  ${AnalogStops.formatShutter(shownShutter)}",
                            color = RFilmColors.SilverCream,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                val isoOptions = uiState.filmProfile.allowedIsoOptions()
                if (isoOptions.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FilmIsoSelectorRow(
                        options = isoOptions,
                        selectedIso = uiState.filmProfile.nominalIso,
                        accent = filmAccent,
                        onSelectIso = { chosenIso ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFilmIsoChange(chosenIso)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (uiState.exposureMode == ExposureMode.AUTO) {
                    EvCompensationDial(
                        currentEv = uiState.evCompensation,
                        accent = filmAccent,
                        onEvChange = { ev ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEvChange(ev)
                        }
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
                        accent = filmAccent,
                        onShutterChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onManualShutterChange(it)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 5. MECHANICAL SHUTTER RELEASE BAR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(RFilmColors.ControlDeck)
                            .border(1.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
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
                                color = RFilmColors.MutedAluminum,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    MechanicalShutterButton(
                        isCapturing = uiState.isCapturing,
                        accent = filmAccent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onShutterClick()
                        }
                    )

                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 38.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) {
                                    filmAccent.copy(alpha = 0.22f)
                                } else {
                                    RFilmColors.ControlDeck
                                }
                            )
                            .border(
                                1.dp,
                                if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) {
                                    filmAccent
                                } else {
                                    RFilmColors.Hairline
                                },
                                RoundedCornerShape(4.dp)
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (uiState.exposureMode == ExposureMode.AUTO) {
                                    onToggleAeLock()
                                } else {
                                    onRemeterManual()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (uiState.exposureMode == ExposureMode.AUTO) "AE-L" else "METER",
                            color = if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) {
                                filmAccent
                            } else {
                                RFilmColors.SilverCream
                            },
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 6. RIGHT-TO-LEFT SWIPE FILM ROLL DRAWER OVERLAY
        RightFilmDrawerOverlay(
            visible = showFilmDrawer,
            films = uiState.availableFilms,
            activeFilm = uiState.filmProfile,
            onDismiss = { showFilmDrawer = false },
            onSelectFilm = { chosen ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectFilm(chosen)
                showFilmDrawer = false
            }
        )
    }
}

@Composable
private fun RightFilmDrawerOverlay(
    visible: Boolean,
    films: List<FilmProfile>,
    activeFilm: FilmProfile,
    onDismiss: () -> Unit,
    onSelectFilm: (FilmProfile) -> Unit
) {
    // Dimmed backdrop scrim (tap outside to close)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    // Slide-in drawer panel from the right edge (swipe right or tap close to dismiss)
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
            var accumulatedDrag by remember { mutableStateOf(0f) }
            Column(
                modifier = Modifier
                    .width(268.dp)
                    .fillMaxHeight()
                    .background(RFilmColors.BodyMatte)
                    .border(0.75.dp, RFilmColors.Hairline)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { accumulatedDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                accumulatedDrag += dragAmount
                                if (accumulatedDrag > 64f) {
                                    onDismiss()
                                }
                            }
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "FILMOVI",
                            color = RFilmColors.SilverCream,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "35mm ANALOG ROLLS",
                            color = RFilmColors.MutedAluminum,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(RFilmColors.ControlDeck)
                            .border(0.5.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✕",
                            color = RFilmColors.SilverCream,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    films.forEach { film ->
                        val selected = film.id == activeFilm.id
                        val accent = Color(film.accentColorArgb)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.14f) else RFilmColors.ControlDeck
                                )
                                .border(
                                    width = if (selected) 1.25.dp else 0.75.dp,
                                    color = if (selected) accent else RFilmColors.Hairline,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable { onSelectFilm(film) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Film canister color bar
                            Box(
                                modifier = Modifier
                                    .size(width = 5.dp, height = 44.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(accent, RoundedCornerShape(2.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = film.code,
                                            color = RFilmColors.Obsidian,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    if (selected) {
                                        Text(
                                            text = "AKTIVAN",
                                            color = accent,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = film.displayName,
                                    color = RFilmColors.SilverCream,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = film.subtitle,
                                    color = RFilmColors.MutedAluminum,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Povuci udesno za zatvaranje →",
                    color = RFilmColors.MutedAluminum.copy(alpha = 0.75f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun CenterWeightedMeterCircle(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val radius = minOf(size.width, size.height) * 0.19f
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.2f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.28f),
            radius = 2.0f,
            center = center
        )
    }
}

@Composable
private fun FocalLengthSelectorBar(
    presets: List<FocalPreset>,
    currentEquivalent35mm: Int,
    accentColor: Color,
    onSelectPreset: (FocalPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(RFilmColors.ControlDeck, RoundedCornerShape(18.dp))
            .border(0.75.dp, RFilmColors.Hairline, RoundedCornerShape(18.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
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
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) accentColor else Color.Transparent)
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selected) "${preset.label}mm" else preset.label,
                    color = when {
                        selected -> RFilmColors.Obsidian
                        preset.isNativeOptical -> RFilmColors.SilverCream
                        else -> RFilmColors.MutedAluminum
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (selected || preset.isNativeOptical) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun TopCameraStrip(
    uiState: CameraUiState,
    onOpenFilmDrawer: () -> Unit,
    onToggleAspect: () -> Unit,
    onToggleGrid: () -> Unit
) {
    val filmAccent = Color(uiState.filmProfile.accentColorArgb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Active film canister badge (tap or swipe left to open Film Drawer)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(filmAccent)
                    .clickable(onClick = onOpenFilmDrawer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = uiState.filmProfile.code,
                    color = RFilmColors.Obsidian,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${uiState.currentEquivalent35mm}mm · CW",
                color = RFilmColors.SilverCream,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
            if (uiState.rawSupported) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "RAW",
                    color = filmAccent,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(0.75.dp, filmAccent.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallToggleChip(
                text = uiState.aspect.label,
                active = uiState.aspect == FrameAspect.CLASSIC_35MM,
                onClick = onToggleAspect
            )
            SmallToggleChip(
                text = "GRID",
                active = uiState.showGrid,
                onClick = onToggleGrid
            )
        }
    }
}

@Composable
private fun SmallToggleChip(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) RFilmColors.ControlDeck else Color.Transparent)
            .border(
                0.75.dp,
                if (active) RFilmColors.SilverCream.copy(alpha = 0.6f) else RFilmColors.Hairline,
                RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = if (active) RFilmColors.SilverCream else RFilmColors.MutedAluminum,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ModePill(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) RFilmColors.Obsidian else RFilmColors.MutedAluminum,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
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
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CENTER-WEIGHTED · EV",
                color = RFilmColors.MutedAluminum,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp
            )
            Text(
                text = "EV ${AnalogStops.formatEv(currentEv)}",
                color = if (abs(currentEv) < 0.05f) RFilmColors.SilverCream else accent,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onEvChange(0f) }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(RFilmColors.ControlDeck)
                .border(
                    width = if (isDragging) 1.dp else 0.5.dp,
                    color = if (isDragging) accent.copy(alpha = 0.85f) else RFilmColors.Hairline,
                    shape = RoundedCornerShape(4.dp)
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
            // Analog track rail, 0-to-EV accent bar & tactile sliding thumb
            Canvas(modifier = Modifier.fillMaxSize()) {
                val leftX = edgeInsetPx
                val rightX = (size.width - edgeInsetPx).coerceAtLeast(leftX + 1f)
                val centerX = (leftX + rightX) * 0.5f
                val thumbX = leftX + (rightX - leftX) * activeFraction
                val railY = size.height * 0.36f

                // Subtle base scale rail
                drawLine(
                    color = RFilmColors.Hairline,
                    start = Offset(leftX, railY),
                    end = Offset(rightX, railY),
                    strokeWidth = 2.dp.toPx()
                )

                // Active EV fill from 0 to current thumb position
                if (abs(thumbX - centerX) > 1f) {
                    drawLine(
                        color = accent.copy(alpha = 0.85f),
                        start = Offset(centerX, railY),
                        end = Offset(thumbX, railY),
                        strokeWidth = 3.dp.toPx()
                    )
                }

                // Tick marks for all 13 stops (1/3 EV detents)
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
                        isMajor -> RFilmColors.SilverCream.copy(alpha = 0.78f)
                        else -> RFilmColors.MutedAluminum.copy(alpha = 0.48f)
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(x, railY - tickHalf),
                        end = Offset(x, railY + tickHalf),
                        strokeWidth = if (isSelected) 2.5.dp.toPx() else if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }

                // Sliding knurled analog thumb handle
                val thumbRadius = if (isDragging) 9.dp.toPx() else 7.5.dp.toPx()
                drawCircle(
                    color = RFilmColors.Obsidian,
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

            // Major EV stop labels (-2, -1, 0, +1, +2) neatly aligned under the rail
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
                    val label = when {
                        major > 0 -> "+$major"
                        else -> "$major"
                    }
                    Text(
                        text = label,
                        color = if (isSelected) accent else RFilmColors.MutedAluminum,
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "ASA / ISO (NO DX)",
            color = RFilmColors.MutedAluminum,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp
        )
        Row(
            modifier = Modifier
                .background(RFilmColors.ControlDeck, RoundedCornerShape(4.dp))
                .border(0.5.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { iso ->
                val selected = iso == selectedIso
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (selected) accent else Color.Transparent)
                        .clickable { onSelectIso(iso) }
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "$iso",
                        color = if (selected) RFilmColors.Obsidian else RFilmColors.SilverCream,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                    )
                }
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
                text = if (isVariableIso) {
                    "FILM ISO $fixedFilmIso (XR)"
                } else {
                    "FILM ISO $fixedFilmIso (FIKSNO)"
                },
                color = RFilmColors.MutedAluminum,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            val meterColor = when {
                abs(relativeEv) <= 0.35f -> RFilmColors.SilverCream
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
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "S",
                color = RFilmColors.MutedAluminum,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(24.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                shutterStops.forEach { ns ->
                    DialChip(
                        label = AnalogStops.formatShutter(ns),
                        selected = ns == selectedShutterNs,
                        accent = accent,
                        onClick = { onShutterChange(ns) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DialChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else RFilmColors.ControlDeck)
            .border(
                0.75.dp,
                if (selected) accent else RFilmColors.Hairline,
                RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else RFilmColors.SilverCream,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun MechanicalShutterButton(
    isCapturing: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .border(3.dp, RFilmColors.SilverCream, CircleShape)
            .clickable(enabled = !isCapturing, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(32.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(RFilmColors.SilverCream)
            )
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
            .background(RFilmColors.Obsidian)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .background(RFilmColors.KodakAmber, RoundedCornerShape(3.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "R-FILM ANALOG",
                color = RFilmColors.Obsidian,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.permission_title),
            color = RFilmColors.SilverCream,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.permission_description),
            color = RFilmColors.MutedAluminum,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = if (permanentlyDenied) onOpenSettings else onRequestPermission,
            colors = ButtonDefaults.buttonColors(
                containerColor = RFilmColors.KodakAmber,
                contentColor = RFilmColors.Obsidian
            ),
            shape = RoundedCornerShape(4.dp)
        ) {
            Text(
                text = stringResource(
                    if (permanentlyDenied) R.string.permission_settings else R.string.permission_grant
                ),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
