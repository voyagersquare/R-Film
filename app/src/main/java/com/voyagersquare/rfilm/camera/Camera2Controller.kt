package com.voyagersquare.rfilm.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import android.view.Surface
import com.voyagersquare.rfilm.film.RawColorScience
import com.voyagersquare.rfilm.gl.JpegCapturePayload
import com.voyagersquare.rfilm.gl.RawCapturePayload
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.roundToInt

data class ZoomCapabilitiesState(
    val presets: List<FocalPreset>,
    val minGlobalZoom: Float,
    val maxGlobalZoom: Float,
    val currentGlobalZoom: Float,
    val currentEquivalent35mm: Int,
    val rawActiveForZoom: Boolean
)

/**
 * Lifecycle-aware Camera2 controller engineered like a classic 35mm analog camera
 * (Leica M6 / Nikon FM2 metering & fixed film-speed workflow):
 *
 * - Center-Weighted Metering ONLY (60/40 center circle + outer frame weighting)
 * - Tap-to-Focus controls AF ONLY so metering never jumps erratically on focus taps
 * - Strict film-roll ISO limit (ISO 400 for Kodak Tri-X 400, ISO 200 for Harman Phoenix 200)
 * - EMA-smoothed exposure meter + deterministic manual-locked still capture to prevent
 *   HAL frame-to-frame exposure drift across consecutive shots
 * - Multi-lens Leica optical switching + pinch zoom + OIS + 16-bit linear RAW_SENSOR pipeline
 */
class Camera2Controller(
    private val context: Context,
    private val onCapabilitiesReady: (CameraCapabilities, Boolean) -> Unit,
    private val onZoomStateReady: (ZoomCapabilitiesState) -> Unit,
    private val onPreviewSizeChosen: (width: Int, height: Int, sensorOrientation: Int) -> Unit,
    private val onTelemetryUpdated: (LiveTelemetry) -> Unit,
    private val onError: (String) -> Unit
) {
    companion object {
        private const val TAG = "RFilmCamera2"
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var backgroundExecutor: Executor? = null

    private var rearLenses: List<RearLensInfo> = emptyList()
    private var focalPresets: List<FocalPreset> = emptyList()
    private var minGlobalZoom: Float = 1.0f
    private var maxGlobalZoom: Float = 4.0f

    private var currentLens: RearLensInfo? = null
    private var currentInternalZoom: Float = 1.0f
    private var currentGlobalZoom: Float = 1.0f
    private var currentEquivalent35mm: Int = ZoomResolver.DEFAULT_STARTUP_FOCAL_35MM
    private var useRawAtCurrentZoom: Boolean = false
    private var hasInitializedStartupZoom: Boolean = false

    private var characteristics: CameraCharacteristics? = null
    private var sensorOrientation: Int = 90
    private var oisSupported: Boolean = false
    private var lensAperture: Float = 0f
    private var centerWeightedAeRegions: Array<MeteringRectangle>? = null
    private var capabilities: CameraCapabilities = CameraCapabilities()

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewSurface: Surface? = null
    private var rawImageReader: ImageReader? = null
    private var jpegImageReader: ImageReader? = null
    private var previewSize: Size = Size(1440, 1080)

    // Analog film roll & exposure state
    @Volatile
    private var filmNominalIso: Int = 400

    @Volatile
    private var exposureMode: ExposureMode = ExposureMode.AUTO

    @Volatile
    private var evCompensation: Float = 0.0f

    @Volatile
    private var evCompSteps: Int = 0

    @Volatile
    private var aeLocked: Boolean = false

    @Volatile
    private var manualShutterNs: Long = 4_000_000L

    @Volatile
    private var smoothedMeteredProduct: Double = 0.0

    @Volatile
    private var lastTelemetry: LiveTelemetry = LiveTelemetry()

    private var lastTelemetryDispatchMs: Long = 0L

    // Active still capture synchronization (pairs ImageReader buffer with TotalCaptureResult)
    private val captureLock = Any()
    private var activeCapture: PendingStillCapture? = null

    private class PendingStillCapture(
        val useRaw: Boolean,
        val deviceRotationDegrees: Int,
        val digitalZoomRatio: Float,
        val equivalent35mm: Int,
        val aperture: Float,
        val evCompensation: Float,
        val isManualExposure: Boolean,
        val onRawReady: (RawCapturePayload) -> Unit,
        val onJpegReady: (JpegCapturePayload) -> Unit,
        val onFailure: (String) -> Unit
    ) {
        var rawBuffer: ByteBuffer? = null
        var rawWidth: Int = 0
        var rawHeight: Int = 0
        var jpegBytes: ByteArray? = null
        var captureResult: TotalCaptureResult? = null
        var completed: Boolean = false
    }

    fun start(surfaceTexture: SurfaceTexture) {
        previewSurfaceTexture = surfaceTexture
        startBackgroundThread()
        backgroundHandler?.post {
            if (rearLenses.isEmpty()) {
                discoverRearLenses()
            }
            if (rearLenses.isEmpty()) {
                onError("Stražnja kamera nije pronađena")
                return@post
            }
            if (!hasInitializedStartupZoom) {
                currentGlobalZoom = ZoomResolver.defaultStartupGlobalZoom(rearLenses)
                hasInitializedStartupZoom = true
            }
            val resolved = ZoomResolver.resolveZoom(currentGlobalZoom, rearLenses)
            applyResolvedTarget(resolved, forceReopen = true)
        }
    }

    fun stop() {
        closeCamera()
        stopBackgroundThread()
    }

    /**
     * Updates the loaded film stock's nominal ISO limit (e.g. 400 for Tri-X 400, 200 for Phoenix 200).
     */
    fun setFilmNominalIso(nominalIso: Int) {
        filmNominalIso = nominalIso.coerceAtLeast(50)
        backgroundHandler?.post {
            if (exposureMode == ExposureMode.MANUAL) {
                updateRepeatingPreview()
            }
        }
    }

    fun setGlobalZoom(requestedGlobalZoom: Float) {
        val handler = backgroundHandler ?: return
        handler.post {
            if (rearLenses.isEmpty()) return@post
            val resolved = ZoomResolver.resolveZoom(requestedGlobalZoom, rearLenses)
            applyResolvedTarget(resolved, forceReopen = false)
        }
    }

    fun setExposureMode(mode: ExposureMode, shutterNs: Long, evCompensation: Float) {
        exposureMode = mode
        manualShutterNs = shutterNs.coerceIn(capabilities.exposureTimeRangeNs)
        this.evCompensation = evCompensation
        evCompSteps = capabilities.evToSteps(evCompensation)
        if (mode == ExposureMode.MANUAL) {
            aeLocked = false
        } else {
            smoothedMeteredProduct = 0.0
        }
        backgroundHandler?.post { updateRepeatingPreview() }
    }

    fun setEvCompensation(ev: Float) {
        evCompensation = ev
        evCompSteps = capabilities.evToSteps(ev)
        smoothedMeteredProduct = 0.0 // Reset smoothing immediately so EV slider feels instantaneous
        if (exposureMode == ExposureMode.AUTO) {
            backgroundHandler?.post { updateRepeatingPreview() }
        }
    }

    fun setManualShutter(shutterNs: Long) {
        manualShutterNs = shutterNs.coerceIn(capabilities.exposureTimeRangeNs)
        if (exposureMode == ExposureMode.MANUAL) {
            backgroundHandler?.post { updateRepeatingPreview() }
        }
    }

    fun setAeLock(locked: Boolean) {
        aeLocked = locked
        if (exposureMode == ExposureMode.AUTO) {
            backgroundHandler?.post { updateRepeatingPreview() }
        }
    }

    /**
     * Classic analog tap-to-focus: sets AF region ONLY while keeping Center-Weighted AE untouched
     * so focusing on a dark shadow or bright facade never skews exposure unpredictably.
     */
    fun triggerFocusOnly(normalizedX: Float, normalizedY: Float) {
        val handler = backgroundHandler ?: return
        handler.post {
            val session = captureSession ?: return@post
            val device = cameraDevice ?: return@post
            val chars = characteristics ?: return@post
            val surface = previewSurface ?: return@post

            val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return@post
            val sensorPoint = mapViewTapToSensor(normalizedX, normalizedY, activeArray, sensorOrientation)
            val halfW = (activeArray.width() * 0.07f).roundToInt().coerceAtLeast(64)
            val halfH = (activeArray.height() * 0.07f).roundToInt().coerceAtLeast(64)
            val focusRect = Rect(
                (sensorPoint.first - halfW).coerceIn(activeArray.left, activeArray.right - 1),
                (sensorPoint.second - halfH).coerceIn(activeArray.top, activeArray.bottom - 1),
                (sensorPoint.first + halfW).coerceIn(activeArray.left + 1, activeArray.right),
                (sensorPoint.second + halfH).coerceIn(activeArray.top + 1, activeArray.bottom)
            )
            val afRegion = MeteringRectangle(focusRect, MeteringRectangle.METERING_WEIGHT_MAX - 100)

            try {
                val afBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                    addTarget(surface)
                    applyExposureAndZoomSettings(this) // Preserves Center-Weighted AE!
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                    if ((chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0) {
                        set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(afRegion))
                    }
                    set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
                }
                session.capture(afBuilder.build(), null, handler)

                handler.removeCallbacks(resetAfRunnable)
                handler.postDelayed(resetAfRunnable, 3500L)
            } catch (e: Exception) {
                Log.w(TAG, "Tap-to-focus failed", e)
            }
        }
    }

    private val resetAfRunnable = Runnable {
        updateRepeatingPreview()
    }

    fun captureStillPhoto(
        deviceRotationDegrees: Int,
        onRawReady: (RawCapturePayload) -> Unit,
        onJpegReady: (JpegCapturePayload) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val handler = backgroundHandler
        if (handler == null) {
            onFailure("Kamera nije spremna")
            return
        }
        handler.post {
            val session = captureSession
            val device = cameraDevice
            val useRaw = useRawAtCurrentZoom && rawImageReader != null
            val targetReader = if (useRaw) rawImageReader else jpegImageReader

            if (session == null || device == null || targetReader == null) {
                onFailure("Kamera nije spremna")
                return@post
            }

            val pending = PendingStillCapture(
                useRaw = useRaw,
                deviceRotationDegrees = deviceRotationDegrees,
                digitalZoomRatio = if (useRaw) currentInternalZoom.coerceAtLeast(1.0f) else 1.0f,
                equivalent35mm = currentEquivalent35mm,
                aperture = lensAperture,
                evCompensation = evCompensation,
                isManualExposure = exposureMode == ExposureMode.MANUAL,
                onRawReady = onRawReady,
                onJpegReady = onJpegReady,
                onFailure = onFailure
            )
            synchronized(captureLock) {
                if (activeCapture != null) {
                    onFailure("Snimanje je već u tijeku")
                    return@post
                }
                activeCapture = pending
            }

            if (capabilities.supportsManualExposure) {
                // Compute deterministic film-ISO-locked exposure so consecutive shots are 100% consistent
                // and ISO strictly respects the loaded film's speed (400 for Tri-X, 200 for Phoenix).
                val (lockedIso, lockedShutterNs) = if (exposureMode == ExposureMode.MANUAL) {
                    filmNominalIso.coerceIn(capabilities.isoRange) to
                        manualShutterNs.coerceIn(capabilities.exposureTimeRangeNs)
                } else {
                    val product = if (smoothedMeteredProduct > 0.0) {
                        smoothedMeteredProduct
                    } else {
                        lastTelemetry.meteredExposureProduct
                    }
                    AnalogStops.computeFilmLockedExposure(
                        meteredExposureProduct = product,
                        filmMaxIso = filmNominalIso,
                        isoRange = capabilities.isoRange,
                        shutterRangeNs = capabilities.exposureTimeRangeNs
                    )
                }

                if (exposureMode == ExposureMode.MANUAL) {
                    // Sensor is already settled at exact manual ISO & shutter
                    fireStillRequest(
                        session = session,
                        device = device,
                        targetSurface = targetReader.surface,
                        useRaw = useRaw,
                        forcedManualIso = lockedIso,
                        forcedManualShutterNs = lockedShutterNs,
                        handler = handler
                    )
                } else {
                    // Brief 1-frame hardware exposure settle before snapping to eliminate HAL 1-frame lag
                    settleAndFireStillCapture(
                        session = session,
                        device = device,
                        targetSurface = targetReader.surface,
                        useRaw = useRaw,
                        lockedIso = lockedIso,
                        lockedShutterNs = lockedShutterNs,
                        handler = handler
                    )
                }
            } else {
                // Fallback for auxiliary lenses without MANUAL_SENSOR: use Center-Weighted AE with AE lock
                fireStillRequest(
                    session = session,
                    device = device,
                    targetSurface = targetReader.surface,
                    useRaw = useRaw,
                    forcedManualIso = null,
                    forcedManualShutterNs = null,
                    handler = handler
                )
            }
        }
    }

    private fun settleAndFireStillCapture(
        session: CameraCaptureSession,
        device: CameraDevice,
        targetSurface: Surface,
        useRaw: Boolean,
        lockedIso: Int,
        lockedShutterNs: Long,
        handler: Handler
    ) {
        val prevSurface = previewSurface
        if (prevSurface == null) {
            fireStillRequest(session, device, targetSurface, useRaw, lockedIso, lockedShutterNs, handler)
            return
        }

        try {
            val settleBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(prevSurface)
                applyZoomAndOisSettings(this)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                set(CaptureRequest.SENSOR_SENSITIVITY, lockedIso)
                set(CaptureRequest.SENSOR_EXPOSURE_TIME, lockedShutterNs)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            }

            var fired = false
            val fireOnce = {
                if (!fired) {
                    fired = true
                    fireStillRequest(
                        session = session,
                        device = device,
                        targetSurface = targetSurface,
                        useRaw = useRaw,
                        forcedManualIso = lockedIso,
                        forcedManualShutterNs = lockedShutterNs,
                        handler = handler
                    )
                }
            }

            // Safety timeout in case settle callback is delayed
            handler.postDelayed({ fireOnce() }, 120L)

            session.capture(
                settleBuilder.build(),
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        fireOnce()
                    }

                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: CaptureFailure
                    ) {
                        fireOnce()
                    }
                },
                handler
            )
        } catch (e: Exception) {
            Log.w(TAG, "Exposure settle skipped, firing still directly", e)
            fireStillRequest(session, device, targetSurface, useRaw, lockedIso, lockedShutterNs, handler)
        }
    }

    private fun fireStillRequest(
        session: CameraCaptureSession,
        device: CameraDevice,
        targetSurface: Surface,
        useRaw: Boolean,
        forcedManualIso: Int?,
        forcedManualShutterNs: Long?,
        handler: Handler
    ) {
        try {
            val captureBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(targetSurface)
                applyZoomAndOisSettings(this)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)

                if (forcedManualIso != null && forcedManualShutterNs != null) {
                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                    set(CaptureRequest.SENSOR_SENSITIVITY, forcedManualIso)
                    set(CaptureRequest.SENSOR_EXPOSURE_TIME, forcedManualShutterNs)
                } else {
                    applyCenterWeightedAutoExposure(this, forceLock = true)
                }

                if (useRaw) {
                    set(
                        CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE,
                        CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_OFF
                    )
                } else {
                    set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
                    set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_MINIMAL)
                    set(CaptureRequest.JPEG_QUALITY, 96.toByte())
                }
            }

            session.capture(
                captureBuilder.build(),
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        synchronized(captureLock) {
                            val current = activeCapture ?: return
                            current.captureResult = result
                            tryDispatchPendingCaptureLocked(current)
                        }
                        // Resume normal live Center-Weighted preview immediately
                        updateRepeatingPreview()
                    }

                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: CaptureFailure
                    ) {
                        synchronized(captureLock) {
                            val current = activeCapture ?: return
                            activeCapture = null
                            current.completed = true
                            current.onFailure("Camera2 greška snimanja (${failure.reason})")
                        }
                        updateRepeatingPreview()
                    }
                },
                handler
            )
        } catch (e: Exception) {
            synchronized(captureLock) {
                val current = activeCapture
                activeCapture = null
                current?.onFailure(e.message ?: "Greška pri okidanju")
            }
            updateRepeatingPreview()
        }
    }

    private fun discoverRearLenses() {
        val discovered = mutableListOf<RearLensInfo>()
        for (id in cameraManager.cameraIdList) {
            try {
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing != CameraCharacteristics.LENS_FACING_BACK) continue

                val focals = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val focalMm = focals?.firstOrNull() ?: 5.0f
                val eq35 = if (sensorSize != null) {
                    ZoomResolver.compute35mmEquivalent(focalMm, sensorSize.width, sensorSize.height)
                } else {
                    23
                }

                val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
                val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val rawSizes = streamMap?.getOutputSizes(ImageFormat.RAW_SENSOR)
                val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) &&
                    !rawSizes.isNullOrEmpty()
                val isLogical = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)

                var minZoom = 1.0f
                var maxZoom = (chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 4.0f)
                    .coerceAtLeast(1.0f)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val zoomRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                    if (zoomRange != null) {
                        minZoom = zoomRange.lower
                        maxZoom = zoomRange.upper
                    }
                }

                discovered.add(
                    RearLensInfo(
                        cameraId = id,
                        focalLengthMm = focalMm,
                        equivalent35mm = eq35,
                        opticalZoomFactor = 1.0f,
                        minZoomRatio = minZoom,
                        maxZoomRatio = maxZoom,
                        supportsRaw = supportsRaw,
                        isLogicalMultiCamera = isLogical
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "Skipping camera $id during lens discovery", e)
            }
        }

        rearLenses = ZoomResolver.normalizeRearLenses(discovered)
        focalPresets = ZoomResolver.buildFocalPresets(rearLenses)
        val (minZ, maxZ) = ZoomResolver.globalZoomBounds(rearLenses)
        minGlobalZoom = minZ
        maxGlobalZoom = maxZ
    }

    private fun applyResolvedTarget(resolved: ResolvedZoomTarget, forceReopen: Boolean) {
        val switchingPhysicalLens = forceReopen || currentLens?.cameraId != resolved.lens.cameraId
        currentLens = resolved.lens
        currentInternalZoom = resolved.internalZoomRatio
        currentGlobalZoom = resolved.globalZoom
        currentEquivalent35mm = resolved.equivalent35mm
        useRawAtCurrentZoom = resolved.useRawForStill

        dispatchZoomState()

        if (switchingPhysicalLens) {
            smoothedMeteredProduct = 0.0
            closeCamera()
            openLens(resolved.lens)
        } else {
            updateRepeatingPreview()
        }
    }

    private fun dispatchZoomState() {
        onZoomStateReady(
            ZoomCapabilitiesState(
                presets = focalPresets,
                minGlobalZoom = minGlobalZoom,
                maxGlobalZoom = maxGlobalZoom,
                currentGlobalZoom = currentGlobalZoom,
                currentEquivalent35mm = currentEquivalent35mm,
                rawActiveForZoom = useRawAtCurrentZoom
            )
        )
    }

    private fun startBackgroundThread() {
        if (backgroundThread != null) return
        val thread = HandlerThread("RFilmCameraThread").apply { start() }
        val handler = Handler(thread.looper)
        backgroundThread = thread
        backgroundHandler = handler
        backgroundExecutor = Executor { command -> handler.post(command) }
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join(500L)
        } catch (_: InterruptedException) {
        }
        backgroundThread = null
        backgroundHandler = null
        backgroundExecutor = null
    }

    @SuppressLint("MissingPermission")
    private fun openLens(lens: RearLensInfo) {
        val handler = backgroundHandler ?: return
        try {
            val chars = cameraManager.getCameraCharacteristics(lens.cameraId)
            characteristics = chars
            sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

            val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            oisSupported = oisModes?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
            lensAperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull() ?: 0f
            centerWeightedAeRegions = buildCenterWeightedAeRegions(chars)

            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            capabilities = extractCapabilities(chars, caps)
            evCompSteps = capabilities.evToSteps(evCompensation)
            onCapabilitiesReady(capabilities, useRawAtCurrentZoom)

            val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java) ?: emptyArray()
            previewSize = chooseOptimalPreviewSize(previewSizes)
            onPreviewSizeChosen(previewSize.width, previewSize.height, sensorOrientation)

            setupStillImageReaders(streamMap, lens.supportsRaw)

            cameraManager.openCamera(
                lens.cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        createCaptureSession()
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        cameraDevice = null
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        cameraDevice = null
                        onError("Greška otvaranja objektiva ${lens.equivalent35mm}mm (kod $error)")
                    }
                },
                handler
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open lens ${lens.cameraId}", e)
            onError(e.message ?: "Neuspjelo pokretanje objektiva")
        }
    }

    /**
     * Constructs classic 60/40 Center-Weighted AE metering regions (Leica M6 / Nikon FM2 style).
     * When the HAL supports >= 2 AE regions, combines a high-weight central 42% circle zone (850)
     * with a low-weight full-frame surround (150); otherwise uses a centered 48% zone (900).
     */
    private fun buildCenterWeightedAeRegions(chars: CameraCharacteristics): Array<MeteringRectangle>? {
        val maxAe = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0
        val active = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return null
        if (maxAe <= 0) return null

        val w = active.width()
        val h = active.height()
        val cx = active.centerX()
        val cy = active.centerY()

        return if (maxAe >= 2) {
            val halfW = (w * 0.21f).roundToInt().coerceAtLeast(32)
            val halfH = (h * 0.21f).roundToInt().coerceAtLeast(32)
            val centerRect = Rect(
                (cx - halfW).coerceAtLeast(active.left),
                (cy - halfH).coerceAtLeast(active.top),
                (cx + halfW).coerceAtMost(active.right),
                (cy + halfH).coerceAtMost(active.bottom)
            )
            arrayOf(
                MeteringRectangle(centerRect, 850),
                MeteringRectangle(active, 150)
            )
        } else {
            val halfW = (w * 0.24f).roundToInt().coerceAtLeast(32)
            val halfH = (h * 0.24f).roundToInt().coerceAtLeast(32)
            val centerRect = Rect(
                (cx - halfW).coerceAtLeast(active.left),
                (cy - halfH).coerceAtLeast(active.top),
                (cx + halfW).coerceAtMost(active.right),
                (cy + halfH).coerceAtMost(active.bottom)
            )
            arrayOf(MeteringRectangle(centerRect, 900))
        }
    }

    private fun setupStillImageReaders(
        streamMap: android.hardware.camera2.params.StreamConfigurationMap?,
        lensSupportsRaw: Boolean
    ) {
        rawImageReader?.close()
        rawImageReader = null
        jpegImageReader?.close()
        jpegImageReader = null

        val handler = backgroundHandler ?: return

        val jpegSizes = streamMap?.getOutputSizes(ImageFormat.JPEG) ?: arrayOf(Size(4000, 3000))
        val bestJpeg = jpegSizes
            .filter { maxOf(it.width, it.height) <= 4608 }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
            ?: jpegSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }!!

        jpegImageReader = ImageReader.newInstance(bestJpeg.width, bestJpeg.height, ImageFormat.JPEG, 2).apply {
            setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    handleCapturedImage(image)
                } finally {
                    image.close()
                }
            }, handler)
        }

        if (lensSupportsRaw) {
            val rawSizes = streamMap?.getOutputSizes(ImageFormat.RAW_SENSOR)
            if (!rawSizes.isNullOrEmpty()) {
                val bestRaw = rawSizes
                    .filter { maxOf(it.width, it.height) <= 4608 }
                    .maxByOrNull { it.width.toLong() * it.height.toLong() }
                    ?: rawSizes.minByOrNull { it.width.toLong() * it.height.toLong() }!!

                rawImageReader = ImageReader.newInstance(bestRaw.width, bestRaw.height, ImageFormat.RAW_SENSOR, 2).apply {
                    setOnImageAvailableListener({ reader ->
                        val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                        try {
                            handleCapturedImage(image)
                        } finally {
                            image.close()
                        }
                    }, handler)
                }
            }
        }
    }

    private fun handleCapturedImage(image: Image) {
        synchronized(captureLock) {
            val current = activeCapture ?: return
            if (current.useRaw && image.format == ImageFormat.RAW_SENSOR) {
                current.rawWidth = image.width
                current.rawHeight = image.height
                current.rawBuffer = extractPackedRaw16(image)
            } else if (!current.useRaw && image.format == ImageFormat.JPEG) {
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                current.jpegBytes = bytes
            }
            tryDispatchPendingCaptureLocked(current)
        }
    }

    private fun tryDispatchPendingCaptureLocked(pending: PendingStillCapture) {
        if (pending.completed) return
        val result = pending.captureResult ?: return
        val hasImage = if (pending.useRaw) pending.rawBuffer != null else pending.jpegBytes != null
        if (!hasImage) return

        pending.completed = true
        activeCapture = null

        val chars = characteristics ?: return
        val rotation = computePhotoRotationDegrees(sensorOrientation, pending.deviceRotationDegrees)
        val iso = result.get(TotalCaptureResult.SENSOR_SENSITIVITY) ?: filmNominalIso
        val shutterNs = result.get(TotalCaptureResult.SENSOR_EXPOSURE_TIME) ?: lastTelemetry.shutterNs
        val aperture = result.get(TotalCaptureResult.LENS_APERTURE) ?: pending.aperture

        if (pending.useRaw) {
            val rawBuf = pending.rawBuffer ?: return
            val payload = buildRawPayload(
                rawBuffer = rawBuf,
                width = pending.rawWidth,
                height = pending.rawHeight,
                chars = chars,
                result = result,
                rotationDegrees = rotation,
                digitalZoomRatio = pending.digitalZoomRatio,
                iso = iso,
                shutterNs = shutterNs,
                equivalent35mm = pending.equivalent35mm,
                aperture = aperture,
                evCompensation = pending.evCompensation,
                isManualExposure = pending.isManualExposure
            )
            pending.onRawReady(payload)
        } else {
            val jpeg = pending.jpegBytes ?: return
            pending.onJpegReady(
                JpegCapturePayload(
                    jpegBytes = jpeg,
                    rotationDegrees = rotation,
                    iso = iso,
                    shutterNs = shutterNs,
                    equivalent35mm = pending.equivalent35mm,
                    aperture = aperture
                )
            )
        }
    }

    private fun extractPackedRaw16(image: Image): ByteBuffer {
        val plane = image.planes[0]
        val src = plane.buffer
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val packedRowBytes = width * 2
        val out = ByteBuffer.allocateDirect(packedRowBytes * height).order(ByteOrder.nativeOrder())

        if (rowStride == packedRowBytes) {
            src.position(0)
            out.put(src)
        } else {
            val rowBuf = ByteArray(packedRowBytes)
            for (y in 0 until height) {
                src.position(y * rowStride)
                src.get(rowBuf, 0, packedRowBytes)
                out.put(rowBuf)
            }
        }
        out.position(0)
        return out
    }

    private fun buildRawPayload(
        rawBuffer: ByteBuffer,
        width: Int,
        height: Int,
        chars: CameraCharacteristics,
        result: TotalCaptureResult,
        rotationDegrees: Int,
        digitalZoomRatio: Float,
        iso: Int,
        shutterNs: Long,
        equivalent35mm: Int,
        aperture: Float,
        evCompensation: Float,
        isManualExposure: Boolean
    ): RawCapturePayload {
        val cfa = chars.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
            ?: CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_RGGB

        val dynamicBlacks = result.get(TotalCaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)
        val staticBlackPattern = chars.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN)
        val blackLevel = FloatArray(4)
        if (dynamicBlacks != null && dynamicBlacks.size >= 4) {
            for (i in 0 until 4) blackLevel[i] = dynamicBlacks[i]
        } else if (staticBlackPattern != null) {
            val arr = IntArray(4)
            staticBlackPattern.copyTo(arr, 0)
            for (i in 0 until 4) blackLevel[i] = arr[i].toFloat()
        }

        val whiteLevel = (result.get(TotalCaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL)
            ?: chars.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL)
            ?: 1023).toFloat()

        val neutralPoint = result.get(TotalCaptureResult.SENSOR_NEUTRAL_COLOR_POINT)
        val wbGains = if (neutralPoint != null && neutralPoint.size >= 3) {
            RawColorScience.wbGainsFromNeutralPoint(
                neutralPoint[0].toFloat(),
                neutralPoint[1].toFloat(),
                neutralPoint[2].toFloat()
            )
        } else {
            val gains = result.get(TotalCaptureResult.COLOR_CORRECTION_GAINS)
            if (gains != null) {
                val g = ((gains.greenEven + gains.greenOdd) * 0.5f).coerceAtLeast(0.01f)
                floatArrayOf(
                    (gains.red / g).coerceIn(0.4f, 4.5f),
                    1.0f,
                    (gains.blue / g).coerceIn(0.4f, 4.5f)
                )
            } else {
                floatArrayOf(1.6f, 1.0f, 1.4f)
            }
        }

        val boostPct = result.get(TotalCaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
        val postRawBoost = (boostPct / 100.0f).coerceIn(1.0f, 8.0f)

        val ref1 = chars.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1) ?: 0
        val ref2 = chars.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT2) ?: 0
        val useSecond = (ref2.toInt() == CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1_D65) ||
            (ref2.toInt() == CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1_DAYLIGHT &&
                ref1 != CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1_D65)

        val forwardMat = colorTransformToFloatArray(
            if (useSecond) chars.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX2)
            else chars.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX1)
        ) ?: colorTransformToFloatArray(chars.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX1))

        val colorMat = colorTransformToFloatArray(
            if (useSecond) chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM2)
            else chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1)
        ) ?: colorTransformToFloatArray(chars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1))

        val camToLinearSrgb = RawColorScience.buildCameraToLinearSrgb(
            forwardMatrixD50 = forwardMat,
            colorTransform = colorMat,
            isD65Reference = true
        )

        return RawCapturePayload(
            rawPixels = rawBuffer,
            width = width,
            height = height,
            cfaPattern = cfa,
            blackLevel = blackLevel,
            whiteLevel = whiteLevel,
            wbGains = wbGains,
            postRawBoost = postRawBoost,
            camToLinearSrgb = camToLinearSrgb,
            rotationDegrees = rotationDegrees,
            digitalZoomRatio = digitalZoomRatio,
            iso = iso,
            shutterNs = shutterNs,
            equivalent35mm = equivalent35mm,
            aperture = aperture,
            evCompensation = evCompensation,
            isManualExposure = isManualExposure
        )
    }

    private fun colorTransformToFloatArray(transform: ColorSpaceTransform?): FloatArray? {
        if (transform == null) return null
        val out = FloatArray(9)
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                out[r * 3 + c] = transform.getElement(c, r).toFloat()
            }
        }
        return out
    }

    private fun createCaptureSession() {
        val device = cameraDevice ?: return
        val st = previewSurfaceTexture ?: return
        val executor = backgroundExecutor ?: return

        try {
            st.setDefaultBufferSize(previewSize.width, previewSize.height)
            previewSurface?.release()
            val surface = Surface(st)
            previewSurface = surface

            val outputs = mutableListOf(OutputConfiguration(surface))
            jpegImageReader?.let { outputs.add(OutputConfiguration(it.surface)) }
            rawImageReader?.let { outputs.add(OutputConfiguration(it.surface)) }

            val sessionConfig = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                outputs,
                executor,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (cameraDevice == null) return
                        captureSession = session
                        updateRepeatingPreview()
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        if (rawImageReader != null) {
                            Log.w(TAG, "Dual RAW+JPEG session failed; retrying JPEG-only session")
                            rawImageReader?.close()
                            rawImageReader = null
                            useRawAtCurrentZoom = false
                            dispatchZoomState()
                            createCaptureSession()
                        } else {
                            onError("Konfiguracija kamera sesije nije uspjela")
                        }
                    }
                }
            )
            device.createCaptureSession(sessionConfig)
        } catch (e: Exception) {
            Log.e(TAG, "createCaptureSession failed", e)
            onError(e.message ?: "Greška pokretanja prikaza kamere")
        }
    }

    private fun updateRepeatingPreview() {
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val surface = previewSurface ?: return
        val handler = backgroundHandler ?: return

        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                applyExposureAndZoomSettings(this)
            }
            session.setRepeatingRequest(builder.build(), previewCallback, handler)
        } catch (e: Exception) {
            Log.w(TAG, "updateRepeatingPreview failed", e)
        }
    }

    private fun applyZoomAndOisSettings(builder: CaptureRequest.Builder) {
        if (oisSupported) {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val lens = currentLens
            val clampedZoom = if (lens != null) {
                currentInternalZoom.coerceIn(lens.minZoomRatio, lens.maxZoomRatio)
            } else {
                currentInternalZoom.coerceAtLeast(1.0f)
            }
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, clampedZoom)
        } else {
            val activeArray = characteristics?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            if (activeArray != null && currentInternalZoom > 1.01f) {
                val cropW = (activeArray.width() / currentInternalZoom).roundToInt()
                val cropH = (activeArray.height() / currentInternalZoom).roundToInt()
                val dx = (activeArray.width() - cropW) / 2
                val dy = (activeArray.height() - cropH) / 2
                builder.set(
                    CaptureRequest.SCALER_CROP_REGION,
                    Rect(dx, dy, dx + cropW, dy + cropH)
                )
            }
        }
    }

    private fun applyCenterWeightedAutoExposure(builder: CaptureRequest.Builder, forceLock: Boolean) {
        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evCompSteps)
        builder.set(CaptureRequest.CONTROL_AE_LOCK, forceLock || aeLocked)
        centerWeightedAeRegions?.let { regions ->
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, regions)
        }
    }

    private fun applyExposureAndZoomSettings(builder: CaptureRequest.Builder) {
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        applyZoomAndOisSettings(builder)

        if (exposureMode == ExposureMode.MANUAL && capabilities.supportsManualExposure) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, filmNominalIso.coerceIn(capabilities.isoRange))
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, manualShutterNs)
        } else {
            applyCenterWeightedAutoExposure(builder, forceLock = false)
        }
    }

    private val previewCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val sensorIso = result.get(TotalCaptureResult.SENSOR_SENSITIVITY) ?: return
            val sensorShutter = result.get(TotalCaptureResult.SENSOR_EXPOSURE_TIME) ?: return
            val boostPct = (result.get(TotalCaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100)
                .coerceIn(100, 800)

            val instantProduct = sensorIso.toDouble() * sensorShutter.toDouble() * (boostPct / 100.0)

            if (exposureMode == ExposureMode.AUTO) {
                smoothedMeteredProduct = if (smoothedMeteredProduct <= 0.0 || aeLocked) {
                    if (smoothedMeteredProduct <= 0.0) instantProduct else smoothedMeteredProduct
                } else {
                    // Exponential moving average eliminates single-frame HAL metering jitter
                    smoothedMeteredProduct * 0.72 + instantProduct * 0.28
                }
            }

            val now = System.currentTimeMillis()
            if (now - lastTelemetryDispatchMs < 150L) return
            lastTelemetryDispatchMs = now

            val activeProduct = if (smoothedMeteredProduct > 0.0) smoothedMeteredProduct else instantProduct
            val (displayIso, displayShutter) = if (exposureMode == ExposureMode.MANUAL) {
                filmNominalIso.coerceIn(capabilities.isoRange) to manualShutterNs
            } else {
                AnalogStops.computeFilmLockedExposure(
                    meteredExposureProduct = activeProduct,
                    filmMaxIso = filmNominalIso,
                    isoRange = capabilities.isoRange,
                    shutterRangeNs = capabilities.exposureTimeRangeNs
                )
            }

            val telemetry = LiveTelemetry(
                iso = displayIso,
                shutterNs = displayShutter,
                meteredExposureProduct = activeProduct,
                aeLocked = aeLocked
            )
            lastTelemetry = telemetry
            onTelemetryUpdated(telemetry)
        }
    }

    private fun extractCapabilities(chars: CameraCharacteristics, caps: IntArray): CameraCapabilities {
        val evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val evStepRational = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)
        val isoRangeObj = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRangeObj = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)

        val supportsManual = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) &&
            isoRangeObj != null && expRangeObj != null

        return CameraCapabilities(
            minEvSteps = evRange?.lower ?: -6,
            maxEvSteps = evRange?.upper ?: 6,
            evStepSize = evStepRational?.toFloat() ?: (1f / 3f),
            isoRange = if (isoRangeObj != null) isoRangeObj.lower..isoRangeObj.upper else 50..3200,
            exposureTimeRangeNs = if (expRangeObj != null) expRangeObj.lower..expRangeObj.upper else 50_000L..500_000_000L,
            supportsManualExposure = supportsManual
        )
    }

    private fun chooseOptimalPreviewSize(sizes: Array<Size>): Size {
        if (sizes.isEmpty()) return Size(1440, 1080)
        val targetAspect = 4f / 3f
        val candidates = sizes.filter {
            val longEdge = maxOf(it.width, it.height)
            val shortEdge = minOf(it.width, it.height)
            longEdge in 960..1920 && shortEdge >= 720
        }.ifEmpty { sizes.toList() }

        return candidates.minByOrNull { size ->
            val aspect = size.width.toFloat() / size.height.toFloat()
            val aspectPenalty = abs(aspect - targetAspect) * 4.0f
            val resPenalty = abs(size.width - 1440) / 1440.0f
            aspectPenalty + resPenalty
        } ?: sizes.first()
    }

    private fun computePhotoRotationDegrees(sensorOrient: Int, deviceRotation: Int): Int {
        return (sensorOrient + deviceRotation + 360) % 360
    }

    private fun mapViewTapToSensor(
        nx: Float,
        ny: Float,
        activeArray: Rect,
        sensorOrient: Int
    ): Pair<Int, Int> {
        val clampedX = nx.coerceIn(0f, 1f)
        val clampedY = ny.coerceIn(0f, 1f)
        val (sx, sy) = when (sensorOrient) {
            90 -> clampedY to (1f - clampedX)
            180 -> (1f - clampedX) to (1f - clampedY)
            270 -> (1f - clampedY) to clampedX
            else -> clampedX to clampedY
        }
        val px = activeArray.left + (sx * activeArray.width()).roundToInt()
        val py = activeArray.top + (sy * activeArray.height()).roundToInt()
        return px to py
    }

    private fun closeCamera() {
        synchronized(captureLock) { activeCapture = null }
        try {
            captureSession?.close()
        } catch (_: Exception) {
        }
        captureSession = null
        try {
            cameraDevice?.close()
        } catch (_: Exception) {
        }
        cameraDevice = null
        try {
            rawImageReader?.close()
        } catch (_: Exception) {
        }
        rawImageReader = null
        try {
            jpegImageReader?.close()
        } catch (_: Exception) {
        }
        jpegImageReader = null
        previewSurface?.release()
        previewSurface = null
    }
}
