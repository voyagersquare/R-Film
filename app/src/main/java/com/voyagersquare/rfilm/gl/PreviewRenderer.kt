package com.voyagersquare.rfilm.gl

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.voyagersquare.rfilm.film.FilmProfile
import com.voyagersquare.rfilm.film.KodakTriX400
import com.voyagersquare.rfilm.film.RawColorScience
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Real-time OpenGL ES 3.0 viewfinder renderer displaying the live Camera2 stream
 * through the calibrated Kodak Tri-X 400 emulation shader at up to 60fps.
 */
class PreviewRenderer(
    private val onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    private val requestRender: () -> Unit
) : GLSurfaceView.Renderer {

    @Volatile
    var filmProfile: FilmProfile = KodakTriX400.Profile

    @Volatile
    var evFineGain: Float = 1.0f

    @Volatile
    private var cameraUprightWidth: Int = 1080

    @Volatile
    private var cameraUprightHeight: Int = 1440

    private var viewWidth: Int = 1080
    private var viewHeight: Int = 1620

    private var program: Int = 0
    private var oesTextureId: Int = 0
    private var surfaceTexture: SurfaceTexture? = null

    private val quadBuffer: FloatBuffer = GlUtils.createFloatBuffer(GlUtils.FULLSCREEN_QUAD_DATA)
    private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val frameAvailable = AtomicBoolean(false)
    private var frameCounter: Long = 0L

    fun updateCameraBufferSize(bufferWidth: Int, bufferHeight: Int, sensorOrientation: Int) {
        val isRotated = sensorOrientation == 90 || sensorOrientation == 270
        cameraUprightWidth = if (isRotated) bufferHeight else bufferWidth
        cameraUprightHeight = if (isRotated) bufferWidth else bufferHeight
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.04f, 0.04f, 0.04f, 1.0f)
        program = GlUtils.linkProgram(
            TriXShaderSources.PREVIEW_VERTEX_SHADER,
            TriXShaderSources.PREVIEW_FRAGMENT_SHADER
        )

        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        oesTextureId = texIds[0]
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_WRAP_S,
            GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES30.GL_TEXTURE_WRAP_T,
            GLES30.GL_CLAMP_TO_EDGE
        )

        val st = SurfaceTexture(oesTextureId).apply {
            setOnFrameAvailableListener {
                frameAvailable.set(true)
                requestRender()
            }
        }
        surfaceTexture = st
        onSurfaceTextureReady(st)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        val st = surfaceTexture ?: return

        if (frameAvailable.compareAndSet(true, false)) {
            st.updateTexImage()
            st.getTransformMatrix(texMatrix)
            frameCounter++
        }

        GLES30.glUseProgram(program)

        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
        val (cropU, cropV) = RawColorScience.computeCenterCropScale(
            cameraUprightWidth,
            cameraUprightHeight,
            viewAspect
        )

        val uTexMatrixLoc = GLES30.glGetUniformLocation(program, "uTexMatrix")
        GLES30.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
        GlUtils.setUniform2f(program, "uCropScale", cropU, cropV)
        GlUtils.setUniform2f(
            program,
            "uTexelStep",
            1.0f / cameraUprightWidth.coerceAtLeast(1).toFloat(),
            1.0f / cameraUprightHeight.coerceAtLeast(1).toFloat()
        )

        // Subtle organic grain refresh (~15Hz feel in live viewfinder)
        val grainSeed = ((frameCounter / 4L) % 97L).toFloat() + 1.0f
        GlUtils.bindFilmProfileUniforms(
            program = program,
            profile = filmProfile,
            grainSeed = grainSeed,
            outWidth = viewWidth,
            outHeight = viewHeight,
            exposureGainMultiplier = evFineGain
        )

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GlUtils.setUniform1i(program, "uTexture", 0)

        val posLoc = GLES30.glGetAttribLocation(program, "aPosition")
        val texLoc = GLES30.glGetAttribLocation(program, "aTexCoord")

        quadBuffer.position(0)
        GLES30.glEnableVertexAttribArray(posLoc)
        GLES30.glVertexAttribPointer(posLoc, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        quadBuffer.position(2)
        GLES30.glEnableVertexAttribArray(texLoc)
        GLES30.glVertexAttribPointer(texLoc, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(posLoc)
        GLES30.glDisableVertexAttribArray(texLoc)
    }

    fun release() {
        surfaceTexture?.setOnFrameAvailableListener(null)
        surfaceTexture?.release()
        surfaceTexture = null
    }
}
