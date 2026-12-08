package com.voyagersquare.rfilm.ui

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.voyagersquare.rfilm.R
import com.voyagersquare.rfilm.camera.AnalogStops
import com.voyagersquare.rfilm.camera.CameraCapabilities
import com.voyagersquare.rfilm.camera.ExposureMode
import com.voyagersquare.rfilm.camera.FrameAspect
import com.voyagersquare.rfilm.camera.LiveTelemetry
import com.voyagersquare.rfilm.film.FilmProfile
import com.voyagersquare.rfilm.gl.PreviewRenderer
import com.voyagersquare.rfilm.ui.theme.RFilmColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

data class CameraUiState(
    val filmProfile: FilmProfile,
    val rawSupported: Boolean = false,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val exposureMode: ExposureMode = ExposureMode.AUTO,
    val evCompensation: Float = 0.0f,
    val manualIso: Int = 400,
    val manualShutterNs: Long = 4_000_000L,
    val meteredBaselineIso: Int = 400,
    val meteredBaselineShutterNs: Long = 4_000_000L,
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
    onExposureModeChange: (ExposureMode) -> Unit,
    onEvChange: (Float) -> Unit,
    onManualIsoChange: (Int) -> Unit,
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

    LaunchedEffect(focusTapPoint) {
        if (focusTapPoint != null) {
            delay(1500L)
            focusTapPoint = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RFilmColors.Obsidian)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. TOP ENGRAVED FILM & TELEMETRY BAR
        TopCameraStrip(
            uiState = uiState,
            onToggleAspect = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleAspect()
            },
            onToggleGrid = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleGrid()
            }
        )

        // 2. LIVE OPTICAL VIEWFINDER (KODAK TRI-X 400 GPU PREVIEW)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(uiState.aspect.ratioPortrait)
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                    .onSizeChanged { viewfinderSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            if (viewfinderSize.width > 0 && viewfinderSize.height > 0) {
                                focusTapPoint = offset
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTapFocus(
                                    offset.x / viewfinderSize.width.toFloat(),
                                    offset.y / viewfinderSize.height.toFloat()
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

                if (uiState.showGrid) {
                    RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
                }

                // Focus reticle on tap
                focusTapPoint?.let { pt ->
                    val halfPx = with(LocalDensity.current) { 26.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (pt.x - halfPx).roundToInt(),
                                    (pt.y - halfPx).roundToInt()
                                )
                            }
                            .size(52.dp)
                            .border(1.5.dp, RFilmColors.KodakAmber)
                    )
                }

                // Classic 35mm LED frame counter in lower-right corner
                Text(
                    text = String.format("%02d", uiState.frameCount),
                    color = RFilmColors.KodakAmber.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )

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
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                            .border(0.5.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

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

        // 3. ANALOG EXPOSURE CONTROL DECK
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(RFilmColors.BodyMatte)
                .border(0.5.dp, RFilmColors.Hairline)
                .padding(top = 10.dp, bottom = 14.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mode selector row: AUTO vs MANUAL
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
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExposureModeChange(ExposureMode.AUTO)
                        }
                    )
                    if (uiState.capabilities.supportsManualExposure) {
                        ModePill(
                            label = "M",
                            selected = uiState.exposureMode == ExposureMode.MANUAL,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onExposureModeChange(ExposureMode.MANUAL)
                            }
                        )
                    }
                }

                // Live exposure readout (ISO & Shutter)
                val shownIso = if (uiState.exposureMode == ExposureMode.MANUAL) {
                    uiState.manualIso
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
                            color = RFilmColors.KodakAmber,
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

            Spacer(modifier = Modifier.height(10.dp))

            // Exposure Controls (Auto EV Dial vs Manual ISO/Shutter + Light Meter)
            if (uiState.exposureMode == ExposureMode.AUTO) {
                EvCompensationDial(
                    currentEv = uiState.evCompensation,
                    onEvChange = { ev ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEvChange(ev)
                    }
                )
            } else {
                val relativeEv = AnalogStops.computeRelativeEv(
                    manualIso = uiState.manualIso,
                    manualShutterNs = uiState.manualShutterNs,
                    meteredIso = uiState.meteredBaselineIso,
                    meteredShutterNs = uiState.meteredBaselineShutterNs
                )
                ManualExposureDeck(
                    capabilities = uiState.capabilities,
                    selectedIso = uiState.manualIso,
                    selectedShutterNs = uiState.manualShutterNs,
                    relativeEv = relativeEv,
                    onIsoChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onManualIsoChange(it)
                    },
                    onShutterChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onManualShutterChange(it)
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. MECHANICAL SHUTTER RELEASE BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Last captured photo thumbnail
                Box(
                    modifier = Modifier
                        .size(48.dp)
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

                // Center: Classic mechanical shutter button
                MechanicalShutterButton(
                    isCapturing = uiState.isCapturing,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onShutterClick()
                    }
                )

                // Right: AE-L lock (Auto) or Re-meter (Manual)
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 40.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) {
                                RFilmColors.KodakAmberDim
                            } else {
                                RFilmColors.ControlDeck
                            }
                        )
                        .border(
                            1.dp,
                            if (uiState.aeLocked && uiState.exposureMode == ExposureMode.AUTO) {
                                RFilmColors.KodakAmber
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
                            RFilmColors.KodakAmber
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
}

@Composable
private fun TopCameraStrip(
    uiState: CameraUiState,
    onToggleAspect: () -> Unit,
    onToggleGrid: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Film stock emblem (Kodak Tri-X 400) + RAW pipeline indicator
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .background(RFilmColors.KodakAmber, RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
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
                text = uiState.filmProfile.displayName,
                color = RFilmColors.SilverCream,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            if (uiState.rawSupported) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "RAW",
                    color = RFilmColors.KodakAmber,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(0.75.dp, RFilmColors.KodakAmber.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // Aspect ratio (3:2 / 4:3) & composition grid switches
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            .padding(horizontal = 7.dp, vertical = 3.dp)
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
private fun ModePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) RFilmColors.KodakAmber else Color.Transparent)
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
    onEvChange: (Float) -> Unit
) {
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
                text = "EV KOMPENZACIJA",
                color = RFilmColors.MutedAluminum,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "EV ${AnalogStops.formatEv(currentEv)}",
                color = if (abs(currentEv) < 0.05f) RFilmColors.SilverCream else RFilmColors.KodakAmber,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onEvChange(0f) }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(RFilmColors.ControlDeck, RoundedCornerShape(4.dp))
                .border(0.5.dp, RFilmColors.Hairline, RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnalogStops.EV_COMP_STOPS.forEach { stop ->
                val isSelected = abs(stop - currentEv) < 0.16f
                val isMajor = abs(stop - stop.roundToInt().toFloat()) < 0.05f
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onEvChange(stop) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 2.5.dp else if (isMajor) 1.5.dp else 1.dp)
                            .height(if (isSelected) 18.dp else if (isMajor) 12.dp else 7.dp)
                            .background(
                                when {
                                    isSelected -> RFilmColors.KodakAmber
                                    isMajor -> RFilmColors.SilverCream.copy(alpha = 0.75f)
                                    else -> RFilmColors.MutedAluminum.copy(alpha = 0.5f)
                                }
                            )
                    )
                    if (isMajor) {
                        Spacer(modifier = Modifier.height(2.dp))
                        val label = when {
                            stop > 0.1f -> "+${stop.roundToInt()}"
                            stop < -0.1f -> "${stop.roundToInt()}"
                            else -> "0"
                        }
                        Text(
                            text = label,
                            color = if (isSelected) RFilmColors.KodakAmber else RFilmColors.MutedAluminum,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualExposureDeck(
    capabilities: CameraCapabilities,
    selectedIso: Int,
    selectedShutterNs: Long,
    relativeEv: Float,
    onIsoChange: (Int) -> Unit,
    onShutterChange: (Long) -> Unit
) {
    val isoStops = remember(capabilities) { capabilities.supportedIsoStops() }
    val shutterStops = remember(capabilities) { capabilities.supportedShutterStopsNs() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Analog Light Meter Bar (-2 .. 0 .. +2)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SVJETLOMJER",
                color = RFilmColors.MutedAluminum,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
            val meterColor = when {
                abs(relativeEv) <= 0.35f -> RFilmColors.SilverCream
                abs(relativeEv) >= 1.8f -> RFilmColors.MeterAlert
                else -> RFilmColors.KodakAmber
            }
            Text(
                text = "${AnalogStops.formatEv(relativeEv)} EV",
                color = meterColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        // ISO Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ISO",
                color = RFilmColors.MutedAluminum,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(34.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                isoStops.forEach { iso ->
                    val selected = iso == selectedIso
                    DialChip(
                        label = iso.toString(),
                        selected = selected,
                        onClick = { onIsoChange(iso) }
                    )
                }
            }
        }

        // Shutter Speed Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "S",
                color = RFilmColors.MutedAluminum,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(34.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                shutterStops.forEach { ns ->
                    val selected = ns == selectedShutterNs
                    DialChip(
                        label = AnalogStops.formatShutter(ns),
                        selected = selected,
                        onClick = { onShutterChange(ns) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DialChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) RFilmColors.KodakAmberDim else RFilmColors.ControlDeck)
            .border(
                0.75.dp,
                if (selected) RFilmColors.KodakAmber else RFilmColors.Hairline,
                RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) RFilmColors.KodakAmber else RFilmColors.SilverCream,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun MechanicalShutterButton(
    isCapturing: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .border(3.dp, RFilmColors.SilverCream, CircleShape)
            .clickable(enabled = !isCapturing, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isCapturing) {
            CircularProgressIndicator(
                color = RFilmColors.KodakAmber,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(34.dp)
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
                text = "KODAK TRI-X 400",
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
