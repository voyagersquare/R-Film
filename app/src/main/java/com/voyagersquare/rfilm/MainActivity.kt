package com.voyagersquare.rfilm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.voyagersquare.rfilm.camera.AnalogStops
import com.voyagersquare.rfilm.camera.Camera2Controller
import com.voyagersquare.rfilm.camera.ExposureMode
import com.voyagersquare.rfilm.camera.FrameAspect
import com.voyagersquare.rfilm.film.FilmCatalog
import com.voyagersquare.rfilm.film.FilmProfile
import com.voyagersquare.rfilm.film.KodakTriX400
import com.voyagersquare.rfilm.gl.PreviewRenderer
import com.voyagersquare.rfilm.gl.StillPhotoProcessor
import com.voyagersquare.rfilm.ui.CameraPermissionScreen
import com.voyagersquare.rfilm.ui.CameraScreen
import com.voyagersquare.rfilm.ui.CameraUiState
import com.voyagersquare.rfilm.ui.theme.RFilmTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    companion object {
        private const val PREFS_NAME = "rfilm_prefs"
        private const val KEY_ACTIVE_FILM_ID = "active_film_id"
    }

    private var hasCameraPermission by mutableStateOf(false)
    private var permissionPermanentlyDenied by mutableStateOf(false)

    private var uiState by mutableStateOf(
        CameraUiState(
            filmProfile = KodakTriX400.Profile,
            availableFilms = FilmCatalog.all
        )
    )

    private var cameraController: Camera2Controller? = null
    private var previewRenderer: PreviewRenderer? = null
    private var activeSurfaceTexture: SurfaceTexture? = null
    private lateinit var stillProcessor: StillPhotoProcessor

    private var lastSavedUri: Uri? = null
    private var deviceOrientationDegrees: Int = 0
    private var orientationListener: OrientationEventListener? = null
    private var statusClearJob: Job? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            permissionPermanentlyDenied = false
            activeSurfaceTexture?.let { startCamera(it) }
        } else {
            permissionPermanentlyDenied =
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Restore last loaded film roll
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedFilm = FilmCatalog.byId(prefs.getString(KEY_ACTIVE_FILM_ID, null))
        uiState = uiState.copy(
            filmProfile = savedFilm,
            availableFilms = FilmCatalog.all,
            manualIso = savedFilm.nominalIso
        )

        stillProcessor = StillPhotoProcessor(applicationContext)
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        setupOrientationListener()
        initCameraController()

        setContent {
            RFilmTheme {
                if (hasCameraPermission) {
                    CameraScreen(
                        uiState = uiState,
                        onSurfaceTextureReady = { st ->
                            activeSurfaceTexture = st
                            if (hasCameraPermission) {
                                startCamera(st)
                            }
                        },
                        onRendererCreated = { renderer ->
                            previewRenderer = renderer
                        },
                        onSelectFilm = ::handleSelectFilm,
                        onGlobalZoomChange = ::handleGlobalZoomChange,
                        onExposureModeChange = ::handleExposureModeChange,
                        onEvChange = ::handleEvChange,
                        onManualIsoChange = ::handleManualIsoChange,
                        onManualShutterChange = ::handleManualShutterChange,
                        onToggleAeLock = ::handleToggleAeLock,
                        onRemeterManual = ::handleRemeterManual,
                        onToggleAspect = ::handleToggleAspect,
                        onToggleGrid = {
                            uiState = uiState.copy(showGrid = !uiState.showGrid)
                        },
                        onTapFocus = { nx, ny ->
                            cameraController?.triggerFocusAndMeter(nx, ny)
                        },
                        onShutterClick = ::triggerShutterCapture,
                        onOpenGallery = ::openLastPhotoInGallery
                    )
                } else {
                    CameraPermissionScreen(
                        permanentlyDenied = permissionPermanentlyDenied,
                        onRequestPermission = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onOpenSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)
                            )
                            startActivity(intent)
                        }
                    )
                }
            }
        }

        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        orientationListener?.enable()
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPermission) {
            activeSurfaceTexture?.let { startCamera(it) }
        }
    }

    override fun onPause() {
        orientationListener?.disable()
        cameraController?.stop()
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (hasCameraPermission &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            triggerShutterCapture()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun setupOrientationListener() {
        orientationListener = object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                deviceOrientationDegrees = when (orientation) {
                    in 45..134 -> 90
                    in 135..224 -> 180
                    in 225..314 -> 270
                    else -> 0
                }
            }
        }
    }

    private fun initCameraController() {
        cameraController = Camera2Controller(
            context = applicationContext,
            onCapabilitiesReady = { caps, rawSupported ->
                runOnUiThread {
                    val defaultIso = AnalogStops.nearestIsoStop(uiState.manualIso, caps.supportedIsoStops())
                    val defaultShutter = AnalogStops.nearestShutterStop(
                        uiState.manualShutterNs,
                        caps.supportedShutterStopsNs()
                    )
                    uiState = uiState.copy(
                        capabilities = caps,
                        rawSupported = rawSupported,
                        manualIso = defaultIso,
                        manualShutterNs = defaultShutter
                    )
                }
            },
            onZoomStateReady = { zoomState ->
                runOnUiThread {
                    uiState = uiState.copy(
                        focalPresets = zoomState.presets,
                        minGlobalZoom = zoomState.minGlobalZoom,
                        maxGlobalZoom = zoomState.maxGlobalZoom,
                        currentGlobalZoom = zoomState.currentGlobalZoom,
                        currentEquivalent35mm = zoomState.currentEquivalent35mm,
                        rawSupported = zoomState.rawActiveForZoom
                    )
                }
            },
            onPreviewSizeChosen = { width, height, sensorOrientation ->
                previewRenderer?.updateCameraBufferSize(width, height, sensorOrientation)
            },
            onTelemetryUpdated = { telemetry ->
                runOnUiThread {
                    uiState = uiState.copy(liveTelemetry = telemetry)
                }
            },
            onError = { message ->
                runOnUiThread {
                    showStatusBanner(message)
                }
            }
        )
    }

    private fun startCamera(st: SurfaceTexture) {
        val controller = cameraController ?: return
        controller.start(st)
        controller.setExposureMode(
            mode = uiState.exposureMode,
            iso = uiState.manualIso,
            shutterNs = uiState.manualShutterNs,
            evSteps = uiState.capabilities.evToSteps(uiState.evCompensation)
        )
    }

    private fun handleSelectFilm(profile: FilmProfile) {
        if (profile.id == uiState.filmProfile.id) return
        uiState = uiState.copy(filmProfile = profile)
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_FILM_ID, profile.id)
            .apply()
        showStatusBanner("${profile.displayName} (${profile.subtitle})")
    }

    private fun handleGlobalZoomChange(requestedZoom: Float) {
        val clamped = requestedZoom.coerceIn(uiState.minGlobalZoom, uiState.maxGlobalZoom)
        uiState = uiState.copy(currentGlobalZoom = clamped)
        cameraController?.setGlobalZoom(clamped)
    }

    private fun handleExposureModeChange(mode: ExposureMode) {
        if (mode == uiState.exposureMode) return
        if (mode == ExposureMode.MANUAL) {
            val metered = uiState.liveTelemetry
            val isoStops = uiState.capabilities.supportedIsoStops()
            val shutterStops = uiState.capabilities.supportedShutterStopsNs()
            val snappedIso = AnalogStops.nearestIsoStop(metered.iso, isoStops)
            val snappedShutter = AnalogStops.nearestShutterStop(metered.shutterNs, shutterStops)

            uiState = uiState.copy(
                exposureMode = ExposureMode.MANUAL,
                aeLocked = false,
                manualIso = snappedIso,
                manualShutterNs = snappedShutter,
                meteredBaselineIso = metered.iso,
                meteredBaselineShutterNs = metered.shutterNs
            )
            cameraController?.setExposureMode(
                mode = ExposureMode.MANUAL,
                iso = snappedIso,
                shutterNs = snappedShutter,
                evSteps = 0
            )
        } else {
            uiState = uiState.copy(exposureMode = ExposureMode.AUTO)
            cameraController?.setExposureMode(
                mode = ExposureMode.AUTO,
                iso = uiState.manualIso,
                shutterNs = uiState.manualShutterNs,
                evSteps = uiState.capabilities.evToSteps(uiState.evCompensation)
            )
        }
    }

    private fun handleEvChange(ev: Float) {
        uiState = uiState.copy(evCompensation = ev)
        cameraController?.setEvCompensation(ev)
    }

    private fun handleManualIsoChange(iso: Int) {
        uiState = uiState.copy(manualIso = iso)
        cameraController?.setManualExposure(iso, uiState.manualShutterNs)
    }

    private fun handleManualShutterChange(shutterNs: Long) {
        uiState = uiState.copy(manualShutterNs = shutterNs)
        cameraController?.setManualExposure(uiState.manualIso, shutterNs)
    }

    private fun handleToggleAeLock() {
        val next = !uiState.aeLocked
        uiState = uiState.copy(aeLocked = next)
        cameraController?.setAeLock(next)
    }

    private fun handleRemeterManual() {
        val isoStops = uiState.capabilities.supportedIsoStops()
        val shutterStops = uiState.capabilities.supportedShutterStopsNs()
        val targetIso = AnalogStops.nearestIsoStop(uiState.filmProfile.nominalIso, isoStops)
        val equivalentShutter = (uiState.meteredBaselineShutterNs.toDouble() *
            (uiState.meteredBaselineIso.toDouble() / targetIso.toDouble())).toLong()
        val snappedShutter = AnalogStops.nearestShutterStop(equivalentShutter, shutterStops)

        uiState = uiState.copy(
            manualIso = targetIso,
            manualShutterNs = snappedShutter
        )
        cameraController?.setManualExposure(targetIso, snappedShutter)
        showStatusBanner("ISO $targetIso · ${AnalogStops.formatShutter(snappedShutter)}")
    }

    private fun handleToggleAspect() {
        val next = if (uiState.aspect == FrameAspect.CLASSIC_35MM) {
            FrameAspect.SENSOR_4_3
        } else {
            FrameAspect.CLASSIC_35MM
        }
        uiState = uiState.copy(aspect = next)
    }

    private fun triggerShutterCapture() {
        if (uiState.isCapturing) return
        uiState = uiState.copy(isCapturing = true, shutterFlashActive = true)

        lifecycleScope.launch {
            delay(110L)
            uiState = uiState.copy(shutterFlashActive = false)
        }

        val profile = uiState.filmProfile
        val aspect = uiState.aspect

        cameraController?.captureStillPhoto(
            deviceRotationDegrees = deviceOrientationDegrees,
            onRawReady = { rawPayload ->
                lifecycleScope.launch {
                    try {
                        val result = withContext(Dispatchers.Default) {
                            stillProcessor.processRawAndSave(rawPayload, profile, aspect)
                        }
                        lastSavedUri = result.uri
                        uiState = uiState.copy(
                            isCapturing = false,
                            frameCount = uiState.frameCount + 1,
                            lastThumbnail = result.thumbnail
                        )
                        showStatusBanner("RAW ${result.equivalent35mm}mm → ${profile.code}")
                    } catch (e: Exception) {
                        uiState = uiState.copy(isCapturing = false)
                        showStatusBanner("Greška obrade: ${e.message ?: "nepoznata"}")
                    }
                }
            },
            onJpegReady = { jpegPayload ->
                lifecycleScope.launch {
                    try {
                        val result = withContext(Dispatchers.Default) {
                            stillProcessor.processJpegAndSave(jpegPayload, profile, aspect)
                        }
                        lastSavedUri = result.uri
                        uiState = uiState.copy(
                            isCapturing = false,
                            frameCount = uiState.frameCount + 1,
                            lastThumbnail = result.thumbnail
                        )
                        showStatusBanner("${result.equivalent35mm}mm → ${profile.code}")
                    } catch (e: Exception) {
                        uiState = uiState.copy(isCapturing = false)
                        showStatusBanner("Greška obrade: ${e.message ?: "nepoznata"}")
                    }
                }
            },
            onFailure = { errorMsg ->
                runOnUiThread {
                    uiState = uiState.copy(isCapturing = false)
                    showStatusBanner(errorMsg)
                }
            }
        )
    }

    private fun openLastPhotoInGallery() {
        val uri = lastSavedUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "image/jpeg")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }
    }

    private fun showStatusBanner(message: String) {
        statusClearJob?.cancel()
        uiState = uiState.copy(statusBanner = message)
        statusClearJob = lifecycleScope.launch {
            delay(2200L)
            uiState = uiState.copy(statusBanner = null)
        }
    }
}
