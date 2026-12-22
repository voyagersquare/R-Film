package com.voyagersquare.rfilm.gl

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.voyagersquare.rfilm.camera.FrameAspect
import com.voyagersquare.rfilm.film.FilmProfile
import com.voyagersquare.rfilm.film.RawColorScience
import com.voyagersquare.rfilm.film.RawExposureCalibrator
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Metadata extracted from CameraCharacteristics + TotalCaptureResult for linear RAW_SENSOR rendering.
 */
data class RawCapturePayload(
    val rawPixels: ByteBuffer,
    val width: Int,
    val height: Int,
    val cfaPattern: Int,
    val blackLevel: FloatArray,
    val whiteLevel: Float,
    val wbGains: FloatArray,
    val postRawBoost: Float,
    val camToLinearSrgb: FloatArray,
    val rotationDegrees: Int,
    val digitalZoomRatio: Float = 1.0f,
    val iso: Int,
    val shutterNs: Long,
    val equivalent35mm: Int = 23,
    val aperture: Float = 0f,
    val evCompensation: Float = 0.0f,
    val isManualExposure: Boolean = false
)

data class JpegCapturePayload(
    val jpegBytes: ByteArray,
    val rotationDegrees: Int,
    val iso: Int,
    val shutterNs: Long,
    val equivalent35mm: Int = 23,
    val aperture: Float = 0f,
    val evFineGain: Float = 1.0f
)

data class SavedPhotoResult(
    val uri: Uri,
    val thumbnail: Bitmap,
    val fromRaw: Boolean,
    val equivalent35mm: Int
)

/**
 * Offscreen OpenGL ES 3.0 still-photo developer.
 *
 * Processes either:
 *  - True 16-bit linear Camera2 RAW_SENSOR buffers (2-pass GPU pipeline: Bayer CFA demosaic ->
 *    floating-point linear FBO -> Kodak Tri-X 400 emulation + exact digital zoom crop), OR
 *  - Standard JPEG fallback (1-pass GPU pipeline through the exact same Tri-X 400 shader).
 *
 * Saves the developed 95%-quality JPEG directly into Pictures/R-Film via MediaStore with EXIF.
 */
class StillPhotoProcessor(private val context: Context) {

    companion object {
        private const val TAG = "RFilmStillProc"
        private const val MAX_OUTPUT_EDGE = 4096
        private const val THUMBNAIL_SIZE = 240
    }

    fun processRawAndSave(
        payload: RawCapturePayload,
        profile: FilmProfile,
        aspect: FrameAspect
    ): SavedPhotoResult {
        val bitmap = withOffscreenEgl {
            renderRawThroughTriX(payload, profile, aspect)
        }
        return saveBitmapToGallery(
            bitmap = bitmap,
            profile = profile,
            iso = payload.iso,
            shutterNs = payload.shutterNs,
            equivalent35mm = payload.equivalent35mm,
            aperture = payload.aperture,
            fromRaw = true
        )
    }

    fun processJpegAndSave(
        payload: JpegCapturePayload,
        profile: FilmProfile,
        aspect: FrameAspect
    ): SavedPhotoResult {
        val decoded = BitmapFactory.decodeByteArray(payload.jpegBytes, 0, payload.jpegBytes.size)
            ?: throw IllegalStateException("Failed to decode fallback JPEG bytes")
        val exifRot = readExifRotation(payload.jpegBytes)
        val effectiveRot = if (exifRot != 0) exifRot else payload.rotationDegrees

        val bitmap = try {
            withOffscreenEgl {
                renderBitmapThroughTriX(decoded, effectiveRot, profile, aspect, payload.evFineGain)
            }
        } finally {
            decoded.recycle()
        }
        return saveBitmapToGallery(
            bitmap = bitmap,
            profile = profile,
            iso = payload.iso,
            shutterNs = payload.shutterNs,
            equivalent35mm = payload.equivalent35mm,
            aperture = payload.aperture,
            fromRaw = false
        )
    }

    private fun readExifRotation(jpegBytes: ByteArray): Int {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(jpegBytes))
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun renderRawThroughTriX(
        payload: RawCapturePayload,
        profile: FilmProfile,
        aspect: FrameAspect
    ): Bitmap {
        val rawW = payload.width
        val rawH = payload.height

        // 1. Upload 16-bit unsigned integer RAW buffer directly to GL_R16UI texture
        val rawTex = IntArray(1)
        GLES30.glGenTextures(1, rawTex, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, rawTex[0])
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 2)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        payload.rawPixels.position(0)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_R16UI,
            rawW,
            rawH,
            0,
            GLES30.GL_RED_INTEGER,
            GLES30.GL_UNSIGNED_SHORT,
            payload.rawPixels
        )

        // 2. Create floating-point linear sRGB FBO (try RGBA16F first, fallback to core ES 3.0 R11F_G11F_B10F)
        val linearTex = IntArray(1)
        val linearFbo = IntArray(1)
        GLES30.glGenTextures(1, linearTex, 0)
        GLES30.glGenFramebuffers(1, linearFbo, 0)

        val fboReady = attachFloatFbo(
            linearFbo[0], linearTex[0], rawW, rawH,
            GLES30.GL_RGBA16F, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT
        ) || attachFloatFbo(
            linearFbo[0], linearTex[0], rawW, rawH,
            GLES30.GL_R11F_G11F_B10F, GLES30.GL_RGB, GLES30.GL_UNSIGNED_INT_10F_11F_11F_REV
        )
        if (!fboReady) {
            GLES30.glDeleteTextures(1, rawTex, 0)
            GLES30.glDeleteTextures(1, linearTex, 0)
            GLES30.glDeleteFramebuffers(1, linearFbo, 0)
            throw IllegalStateException("GPU failed to allocate floating-point linear FBO for RAW")
        }

        // 3. Pass 1: Demosaic 16-bit Bayer RAW -> Linear sRGB floating-point FBO
        val demosaicProgram = GlUtils.linkProgram(
            TriXShaderSources.RAW_DEMOSAIC_VERTEX_SHADER,
            TriXShaderSources.RAW_DEMOSAIC_FRAGMENT_SHADER
        )
        try {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, linearFbo[0])
            GLES30.glViewport(0, 0, rawW, rawH)
            GLES30.glUseProgram(demosaicProgram)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, rawTex[0])
            GlUtils.setUniform1i(demosaicProgram, "uRawTex", 0)
            GlUtils.setUniform2i(demosaicProgram, "uRawSize", rawW, rawH)
            GlUtils.setUniform1i(demosaicProgram, "uCfaPattern", payload.cfaPattern)
            GlUtils.setUniform4f(
                demosaicProgram,
                "uBlackLevel",
                payload.blackLevel[0],
                payload.blackLevel[1],
                payload.blackLevel[2],
                payload.blackLevel[3]
            )
            GlUtils.setUniform1f(demosaicProgram, "uWhiteLevel", payload.whiteLevel)
            GlUtils.setUniform3f(
                demosaicProgram,
                "uWbGains",
                payload.wbGains[0],
                payload.wbGains[1],
                payload.wbGains[2]
            )
            val calibratedGain = RawExposureCalibrator.calibrateRawExposureGain(
                rawPixels = payload.rawPixels,
                width = rawW,
                height = rawH,
                cfaPattern = payload.cfaPattern,
                blackLevel = payload.blackLevel,
                whiteLevel = payload.whiteLevel,
                wbGains = payload.wbGains,
                postRawBoost = payload.postRawBoost,
                digitalZoomRatio = payload.digitalZoomRatio,
                isManualExposure = payload.isManualExposure,
                evCompensation = payload.evCompensation
            )
            GlUtils.setUniform1f(demosaicProgram, "uPostRawBoost", payload.postRawBoost * calibratedGain)

            val matLoc = GLES30.glGetUniformLocation(demosaicProgram, "uCamToSrgb")
            if (matLoc >= 0) {
                val colMajor = RawColorScience.toColumnMajor(payload.camToLinearSrgb)
                GLES30.glUniformMatrix3fv(matLoc, 1, false, colMajor, 0)
            }

            drawFullscreenQuad()
        } finally {
            GLES30.glDeleteProgram(demosaicProgram)
            GLES30.glDeleteTextures(1, rawTex, 0)
        }

        // 4. Pass 2: Develop linear sRGB FBO through Kodak Tri-X 400 shader with rotation, zoom crop & aspect
        return try {
            renderTextureToBitmap(
                sourceTexId = linearTex[0],
                srcW = rawW,
                srcH = rawH,
                rotationDegrees = payload.rotationDegrees,
                digitalZoomRatio = payload.digitalZoomRatio,
                inputIsLinear = true,
                profile = profile,
                aspect = aspect
            )
        } finally {
            GLES30.glDeleteTextures(1, linearTex, 0)
            GLES30.glDeleteFramebuffers(1, linearFbo, 0)
        }
    }

    private fun renderBitmapThroughTriX(
        sourceBitmap: Bitmap,
        rotationDegrees: Int,
        profile: FilmProfile,
        aspect: FrameAspect,
        evFineGain: Float = 1.0f
    ): Bitmap {
        val srcTex = IntArray(1)
        GLES30.glGenTextures(1, srcTex, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, srcTex[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, sourceBitmap, 0)

        return try {
            renderTextureToBitmap(
                sourceTexId = srcTex[0],
                srcW = sourceBitmap.width,
                srcH = sourceBitmap.height,
                rotationDegrees = rotationDegrees,
                // Camera2 hardware ISP already applied CONTROL_ZOOM_RATIO to JPEG frames
                digitalZoomRatio = 1.0f,
                inputIsLinear = false,
                profile = profile,
                aspect = aspect,
                exposureGainMultiplier = evFineGain
            )
        } finally {
            GLES30.glDeleteTextures(1, srcTex, 0)
        }
    }

    private fun renderTextureToBitmap(
        sourceTexId: Int,
        srcW: Int,
        srcH: Int,
        rotationDegrees: Int,
        digitalZoomRatio: Float,
        inputIsLinear: Boolean,
        profile: FilmProfile,
        aspect: FrameAspect,
        exposureGainMultiplier: Float = 1.0f
    ): Bitmap {
        val normRot = ((rotationDegrees % 360) + 360) % 360
        val rotatedW = if (normRot == 90 || normRot == 270) srcH else srcW
        val rotatedH = if (normRot == 90 || normRot == 270) srcW else srcH

        val isPortrait = rotatedH >= rotatedW
        val targetRatio = if (isPortrait) aspect.ratioPortrait else aspect.ratioLandscape
        val (baseCropU, baseCropV) = RawColorScience.computeCenterCropScale(rotatedW, rotatedH, targetRatio)

        // Apply digital zoom crop on RAW frames (Camera2 does not crop RAW_SENSOR for CONTROL_ZOOM_RATIO)
        val zoom = digitalZoomRatio.coerceAtLeast(1.0f)
        val cropU = baseCropU / zoom
        val cropV = baseCropV / zoom

        var outW = (rotatedW * cropU).roundToInt().coerceAtLeast(1)
        var outH = (rotatedH * cropV).roundToInt().coerceAtLeast(1)

        // Cap output dimension safely to GPU limits & MAX_OUTPUT_EDGE
        val maxEdge = maxOf(outW, outH)
        if (maxEdge > MAX_OUTPUT_EDGE) {
            val scale = MAX_OUTPUT_EDGE.toFloat() / maxEdge.toFloat()
            outW = (outW * scale).roundToInt().coerceAtLeast(1)
            outH = (outH * scale).roundToInt().coerceAtLeast(1)
        }

        val outTex = IntArray(1)
        val outFbo = IntArray(1)
        GLES30.glGenTextures(1, outTex, 0)
        GLES30.glGenFramebuffers(1, outFbo, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, outTex[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA8,
            outW,
            outH,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_UNSIGNED_BYTE,
            null
        )

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, outFbo[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            outTex[0],
            0
        )

        val stillProgram = GlUtils.linkProgram(
            TriXShaderSources.STILL_VERTEX_SHADER,
            TriXShaderSources.STILL_TRIX_FRAGMENT_SHADER
        )

        val pixelBuffer = ByteBuffer.allocateDirect(outW * outH * 4).order(ByteOrder.nativeOrder())
        try {
            GLES30.glViewport(0, 0, outW, outH)
            GLES30.glUseProgram(stillProgram)

            // Generate mipmaps on sourceTexId so full-res plastic P&S optical PSF is silky-smooth
            // with zero discrete-tap ghosting at 12MP/50MP; falls back cleanly to GL_LINEAR if unsupported.
            while (GLES30.glGetError() != GLES30.GL_NO_ERROR) { /* clear prior state */ }
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sourceTexId)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            val mipmapsReady = (GLES30.glGetError() == GLES30.GL_NO_ERROR)
            GLES30.glTexParameteri(
                GLES30.GL_TEXTURE_2D,
                GLES30.GL_TEXTURE_MIN_FILTER,
                if (mipmapsReady) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR
            )

            GlUtils.setUniform1i(stillProgram, "uSourceTex", 0)
            GlUtils.setUniform1i(stillProgram, "uRotationDegrees", normRot)
            GlUtils.setUniform2f(stillProgram, "uCropScale", cropU, cropV)
            GlUtils.setUniform2f(stillProgram, "uTexelStep", 1.0f / srcW.toFloat(), 1.0f / srcH.toFloat())
            GlUtils.setUniform1f(stillProgram, "uInputIsLinear", if (inputIsLinear) 1.0f else 0.0f)
            GlUtils.setUniform1f(stillProgram, "uMipLodScale", if (mipmapsReady) 1.0f else 0.0f)

            val uniqueGrainSeed = Random.nextFloat() * 100.0f + 1.0f
            GlUtils.bindFilmProfileUniforms(
                program = stillProgram,
                profile = profile,
                grainSeed = uniqueGrainSeed,
                outWidth = outW,
                outHeight = outH,
                exposureGainMultiplier = exposureGainMultiplier
            )

            drawFullscreenQuad()
            GLES30.glFinish()

            pixelBuffer.position(0)
            GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT, 4)
            GLES30.glReadPixels(0, 0, outW, outH, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuffer)
        } finally {
            GLES30.glDeleteProgram(stillProgram)
            GLES30.glDeleteTextures(1, outTex, 0)
            GLES30.glDeleteFramebuffers(1, outFbo, 0)
        }

        pixelBuffer.position(0)
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            copyPixelsFromBuffer(pixelBuffer)
        }
        if (profile.id == com.voyagersquare.rfilm.film.KonoRekorder100_200.ID) {
            KonoRekorderImprint.applyRandomImprint(bitmap)
        }
        return bitmap
    }

    private fun attachFloatFbo(
        fboId: Int,
        texId: Int,
        width: Int,
        height: Int,
        internalFormat: Int,
        format: Int,
        type: Int
    ): Boolean {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, format, type, null)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            texId,
            0
        )
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            Log.w(TAG, "Float FBO format $internalFormat incomplete: 0x${status.toString(16)}")
            return false
        }
        return true
    }

    private fun drawFullscreenQuad() {
        val quadBuffer = GlUtils.createFloatBuffer(GlUtils.FULLSCREEN_QUAD_DATA)
        quadBuffer.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        quadBuffer.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun saveBitmapToGallery(
        bitmap: Bitmap,
        profile: FilmProfile,
        iso: Int,
        shutterNs: Long,
        equivalent35mm: Int,
        aperture: Float,
        fromRaw: Boolean
    ): SavedPhotoResult {
        val thumbScale = THUMBNAIL_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val thumbW = (bitmap.width * thumbScale).roundToInt().coerceAtLeast(1)
        val thumbH = (bitmap.height * thumbScale).roundToInt().coerceAtLeast(1)
        val thumbnail = Bitmap.createScaledBitmap(bitmap, thumbW, thumbH, true)

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "RFILM_${profile.fileTag}_${equivalent35mm}mm_$timestamp.jpg"

        val tempFile = File(context.cacheDir, filename)
        try {
            FileOutputStream(tempFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
            }
            bitmap.recycle()

            val exif = ExifInterface(tempFile.absolutePath)
            val exifDate = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
            exif.setAttribute(ExifInterface.TAG_DATETIME, exifDate)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDate)
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifDate)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            if (iso > 0) {
                exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, iso.toString())
            }
            if (shutterNs > 0L) {
                exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, (shutterNs / 1_000_000_000.0).toString())
            }
            if (equivalent35mm > 0) {
                exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, equivalent35mm.toString())
            }
            if (aperture > 0f) {
                exif.setAttribute(ExifInterface.TAG_F_NUMBER, String.format(Locale.US, "%.2f", aperture))
            }
            val filmTags = FilmExifMetadata.buildFilmTags(
                profile = profile,
                equivalent35mm = equivalent35mm,
                aperture = aperture,
                fromRaw = fromRaw,
                deviceManufacturer = Build.MANUFACTURER.orEmpty(),
                deviceModel = Build.MODEL.orEmpty()
            )
            for ((tag, value) in filmTags) {
                exif.setAttribute(tag, value)
            }
            exif.saveAttributes()

            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/R-Film")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: throw IllegalStateException("MediaStore insert failed")

            resolver.openOutputStream(uri)?.use { os ->
                tempFile.inputStream().use { ins -> ins.copyTo(os) }
            } ?: throw IllegalStateException("Could not open MediaStore output stream")

            contentValues.clear()
            contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, contentValues, null, null)

            return SavedPhotoResult(
                uri = uri,
                thumbnail = thumbnail,
                fromRaw = fromRaw,
                equivalent35mm = equivalent35mm
            )
        } finally {
            tempFile.delete()
        }
    }

    private fun <T> withOffscreenEgl(block: () -> T): T {
        val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "Unable to get EGL display" }

        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "Unable to initialize EGL" }

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT or 0x0040,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        val config = configs[0] ?: throw IllegalStateException("No matching EGL3 config found")

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        val eglContext: EGLContext =
            EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "Unable to create EGL3 context" }

        val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val surface: EGLSurface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
        check(surface != EGL14.EGL_NO_SURFACE) { "Unable to create EGL PBuffer surface" }

        check(EGL14.eglMakeCurrent(display, surface, surface, eglContext)) { "eglMakeCurrent failed" }
        return try {
            block()
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
        }
    }
}
