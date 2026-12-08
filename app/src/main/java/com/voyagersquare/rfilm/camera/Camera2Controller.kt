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

/**
 * Lifecycle-aware Camera2 controller engineered for analog film emulation.
 *
 * Prioritizes true 16-bit linear RAW_SENSOR capture (with automatic JPEG fallback
 * on devices/lenses without RAW capability), live exposure telemetry, EV compensation,
 * manual ISO & shutter speed, AE lock, and tap-to-focus/meter.
 */
class Camera2Controller(
    private val context: Context,
    private val onCapabilitiesReady: (CameraCapabilities, Boolean) -> Unit,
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

    private var cameraId: String? = null
    private var characteristics: CameraCharacteristics? = null
    private var sensorOrientation: Int = 90
    private var rawSupported: Boolean = false
    private var capabilities: CameraCapabilities = CameraCapabilities()

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var previewSurface: Surface? = null
    private var stillImageReader: ImageReader? = null
    private var previewSize: Size = Size(1440, 1080)

    // Current exposure state
    @Volatile
    private var exposureMode: ExposureMode = ExposureMode.AUTO

    @Volatile
    private var evCompSteps: Int = 0

    @Volatile
    private var aeLocked: Boolean = false

    @Volatile
    private var manualIso: Int = 400

    @Volatile
    private var manualShutterNs: Long = 4_000_000L

    @Volatile
    private var lastTelemetry: LiveTelemetry = LiveTelemetry()

    private var lastTelemetryDispatchMs: Long = 0L

    // Active still capture synchronization (pairs ImageReader buffer with TotalCaptureResult)
    private val captureLock = Any()
    private var activeCapture: PendingStillCapture? = null

    private class PendingStillCapture(
        val useRaw: Boolean,
        val deviceRotationDegrees: Int,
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
        openCamera()
    }

    fun stop() {
        closeCamera()
        stopBackgroundThread()
    }

    fun setExposureMode(mode: ExposureMode, iso: Int, shutterNs: Long, evSteps: Int) {
        exposureMode = mode
        manualIso = iso.coerceIn(capabilities.isoRange)
        manualShutterNs = shutterNs.coerceIn(capabilities.exposureTimeRangeNs)
        evCompSteps = evSteps.coerceIn(capabilities.minEvSteps, capabilities.maxEvSteps)
        if (mode == ExposureMode.MANUAL) {
            aeLocked = false
        }
        updateRepeatingPreview()
    }

    fun setEvCompensation(ev: Float) {
        evCompSteps = capabilities.evToSteps(ev)
        if (exposureMode == ExposureMode.AUTO) {
            updateRepeatingPreview()
        }
    }

    fun setManualExposure(iso: Int, shutterNs: Long) {
        manualIso = iso.coerceIn(capabilities.isoRange)
        manualShutterNs = shutterNs.coerceIn(capabilities.exposureTimeRangeNs)
        if (exposureMode == ExposureMode.MANUAL) {
            updateRepeatingPreview()
        }
    }

    fun setAeLock(locked: Boolean) {
        aeLocked = locked
        if (exposureMode == ExposureMode.AUTO) {
            updateRepeatingPreview()
        }
    }

    fun triggerFocusAndMeter(normalizedX: Float, normalizedY: Float) {
        val session = captureSession ?: return
        val device = cameraDevice ?: return
        val chars = characteristics ?: return
        val surface = previewSurface ?: return
        val handler = backgroundHandler ?: return

        val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return

        // Map portrait viewfinder tap (x in 0..1 left-to-right, y in 0..1 top-to-bottom)
        // into sensor active-array coordinates according to sensorOrientation.
        val sensorPoint = mapViewTapToSensor(normalizedX, normalizedY, activeArray, sensorOrientation)
        val halfW = (activeArray.width() * 0.08f).roundToInt().coerceAtLeast(64)
        val halfH = (activeArray.height() * 0.08f).roundToInt().coerceAtLeast(64)
        val focusRect = Rect(
            (sensorPoint.first - halfW).coerceIn(activeArray.left, activeArray.right - 1),
            (sensorPoint.second - halfH).coerceIn(activeArray.top, activeArray.bottom - 1),
            (sensorPoint.first + halfW).coerceIn(activeArray.left + 1, activeArray.right),
            (sensorPoint.second + halfH).coerceIn(activeArray.top + 1, activeArray.bottom)
        )
        val region = MeteringRectangle(focusRect, MeteringRectangle.METERING_WEIGHT_MAX - 100)

        try {
            val afBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                applyExposureSettings(this)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)
                if ((chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0) {
                    set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(region))
                }
                if (exposureMode == ExposureMode.AUTO &&
                    (chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0) > 0
                ) {
                    set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
                }
                set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            }
            session.capture(afBuilder.build(), null, handler)

            // Return to continuous autofocus after 3.5 seconds so handheld shooting stays responsive
            handler.removeCallbacks(resetAfRunnable)
            handler.postDelayed(resetAfRunnable, 3500L)
        } catch (e: Exception) {
            Log.w(TAG, "Tap-to-focus failed", e)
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
        val session = captureSession
        val device = cameraDevice
        val reader = stillImageReader
        val handler = backgroundHandler

        if (session == null || device == null || reader == null || handler == null) {
            onFailure("Kamera nije spremna")
            return
        }

        val pending = PendingStillCapture(
            useRaw = rawSupported,
            deviceRotationDegrees = deviceRotationDegrees,
            onRawReady = onRawReady,
            onJpegReady = onJpegReady,
            onFailure = onFailure
        )
        synchronized(captureLock) {
            if (activeCapture != null) {
                onFailure("Snimanje je već u tijeku")
                return
            }
            activeCapture = pending
        }

        try {
            val captureBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                applyExposureSettings(this)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)

                // Disable aggressive vendor digital sharpening so Tri-X 400 shader defines acutance & grain
                if (rawSupported) {
                    set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_OFF)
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
                    }
                },
                handler
            )
        } catch (e: Exception) {
            synchronized(captureLock) { activeCapture = null }
            Log.e(TAG, "Still capture request failed", e)
            onFailure(e.message ?: "Greška pri okidanju")
        }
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
    private fun openCamera() {
        val handler = backgroundHandler ?: return
        try {
            val selectedId = selectBestBackCamera()
            if (selectedId == null) {
                onError("Stražnja kamera nije pronađena")
                return
            }
            cameraId = selectedId
            val chars = cameraManager.getCameraCharacteristics(selectedId)
            characteristics = chars
            sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90

            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val rawSizes = streamMap?.getOutputSizes(ImageFormat.RAW_SENSOR)
            rawSupported = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) &&
                !rawSizes.isNullOrEmpty()

            capabilities = extractCapabilities(chars, caps)
            onCapabilitiesReady(capabilities, rawSupported)

            val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java) ?: emptyArray()
            previewSize = chooseOptimalPreviewSize(previewSizes)
            onPreviewSizeChosen(previewSize.width, previewSize.height, sensorOrientation)

            setupStillImageReader(streamMap, rawSizes)

            cameraManager.openCamera(
                selectedId,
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
                        onError("Greška otvaranja kamere (kod $error)")
                    }
                },
                handler
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open camera", e)
            onError(e.message ?: "Neuspjelo pokretanje kamere")
        }
    }

    private fun setupStillImageReader(
        streamMap: android.hardware.camera2.params.StreamConfigurationMap?,
        rawSizes: Array<Size>?
    ) {
        stillImageReader?.close()
        val handler = backgroundHandler ?: return

        val (format, chosenSize) = if (rawSupported && !rawSizes.isNullOrEmpty()) {
            // Choose primary full-resolution RAW size (typically 12MP 4000x3000 on Xiaomi main sensor)
            val bestRaw = rawSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }!!
            ImageFormat.RAW_SENSOR to bestRaw
        } else {
            val jpegSizes = streamMap?.getOutputSizes(ImageFormat.JPEG) ?: arrayOf(Size(4000, 3000))
            // Pick crisp ~12MP JPEG (up to 4096px edge) for fast & clean fallback
            val bestJpeg = jpegSizes
                .filter { maxOf(it.width, it.height) <= 4608 }
                .maxByOrNull { it.width.toLong() * it.height.toLong() }
                ?: jpegSizes.maxByOrNull { it.width.toLong() * it.height.toLong() }!!
            ImageFormat.JPEG to bestJpeg
        }

        Log.i(TAG, "Configured still ImageReader: format=$format size=${chosenSize.width}x${chosenSize.height} raw=$rawSupported")
        stillImageReader = ImageReader.newInstance(chosenSize.width, chosenSize.height, format, 2).apply {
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

    private fun handleCapturedImage(image: Image) {
        synchronized(captureLock) {
            val current = activeCapture ?: return
            if (current.useRaw && image.format == ImageFormat.RAW_SENSOR) {
                current.rawWidth = image.width
                current.rawHeight = image.height
                current.rawBuffer = extractPackedRaw16(image)
            } else {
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
        val iso = result.get(TotalCaptureResult.SENSOR_SENSITIVITY) ?: lastTelemetry.iso
        val shutterNs = result.get(TotalCaptureResult.SENSOR_EXPOSURE_TIME) ?: lastTelemetry.shutterNs

        if (pending.useRaw) {
            val rawBuf = pending.rawBuffer ?: return
            val payload = buildRawPayload(
                rawBuffer = rawBuf,
                width = pending.rawWidth,
                height = pending.rawHeight,
                chars = chars,
                result = result,
                rotationDegrees = rotation,
                iso = iso,
                shutterNs = shutterNs
            )
            pending.onRawReady(payload)
        } else {
            val jpeg = pending.jpegBytes ?: return
            pending.onJpegReady(
                JpegCapturePayload(
                    jpegBytes = jpeg,
                    rotationDegrees = rotation,
                    iso = iso,
                    shutterNs = shutterNs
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
        iso: Int,
        shutterNs: Long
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

        // Official Camera2 gain factor that matches RAW exposure brightness to ISP viewfinder
        val boostPct = result.get(TotalCaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
        val postRawBoost = (boostPct / 100.0f).coerceIn(1.0f, 8.0f)

        // Prefer D65 reference illuminant (21) when selecting Camera2 forward/color matrices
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
            iso = iso,
            shutterNs = shutterNs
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
        val reader = stillImageReader ?: return
        val executor = backgroundExecutor ?: return

        try {
            st.setDefaultBufferSize(previewSize.width, previewSize.height)
            previewSurface?.release()
            val surface = Surface(st)
            previewSurface = surface

            val outputs = listOf(
                OutputConfiguration(surface),
                OutputConfiguration(reader.surface)
            )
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
                        onError("Konfiguracija kamera sesije nije uspjela")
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
                applyExposureSettings(this)
            }
            session.setRepeatingRequest(builder.build(), previewCallback, handler)
        } catch (e: Exception) {
            Log.w(TAG, "updateRepeatingPreview failed", e)
        }
    }

    private fun applyExposureSettings(builder: CaptureRequest.Builder) {
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        if (exposureMode == ExposureMode.MANUAL && capabilities.supportsManualExposure) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, manualIso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, manualShutterNs)
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evCompSteps)
            builder.set(CaptureRequest.CONTROL_AE_LOCK, aeLocked)
        }
    }

    private val previewCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = System.currentTimeMillis()
            if (now - lastTelemetryDispatchMs < 150L) return
            lastTelemetryDispatchMs = now

            val iso = result.get(TotalCaptureResult.SENSOR_SENSITIVITY) ?: lastTelemetry.iso
            val shutter = result.get(TotalCaptureResult.SENSOR_EXPOSURE_TIME) ?: lastTelemetry.shutterNs
            val telemetry = LiveTelemetry(iso = iso, shutterNs = shutter, aeLocked = aeLocked)
            lastTelemetry = telemetry
            onTelemetryUpdated(telemetry)
        }
    }

    private fun selectBestBackCamera(): String? {
        var fallbackBack: String? = null
        for (id in cameraManager.cameraIdList) {
            val chars = cameraManager.getCameraCharacteristics(id)
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
            if (fallbackBack == null) fallbackBack = id

            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            if (caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)) {
                return id
            }
        }
        return fallbackBack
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
            isoRange = if (isoRangeObj != null) isoRangeObj.lower..isoRangeObj.upper else 100..3200,
            exposureTimeRangeNs = if (expRangeObj != null) expRangeObj.lower..expRangeObj.upper else 125_000L..500_000_000L,
            supportsManualExposure = supportsManual
        )
    }

    private fun chooseOptimalPreviewSize(sizes: Array<Size>): Size {
        if (sizes.isEmpty()) return Size(1440, 1080)
        // Prefer 4:3 preview near 1440x1080 for crisp viewfinder detail and fast 60fps shading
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
        // Rear-facing camera formula: (sensorOrientation + deviceRotation) % 360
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
            stillImageReader?.close()
        } catch (_: Exception) {
        }
        stillImageReader = null
        previewSurface?.release()
        previewSurface = null
    }
}
