package com.dither.wallpaper

import android.content.Context
import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class DitherGLRenderer(private val context: Context) {

    companion object {
        private const val TAG = "DitherGLRenderer"

        private val bayerMatrixValues = byteArrayOf(
            (0.0f/64.0f*255).toInt().toByte(), (48.0f/64.0f*255).toInt().toByte(), (12.0f/64.0f*255).toInt().toByte(), (60.0f/64.0f*255).toInt().toByte(),  (3.0f/64.0f*255).toInt().toByte(), (51.0f/64.0f*255).toInt().toByte(), (15.0f/64.0f*255).toInt().toByte(), (63.0f/64.0f*255).toInt().toByte(),
           (32.0f/64.0f*255).toInt().toByte(), (16.0f/64.0f*255).toInt().toByte(), (44.0f/64.0f*255).toInt().toByte(), (28.0f/64.0f*255).toInt().toByte(), (35.0f/64.0f*255).toInt().toByte(), (19.0f/64.0f*255).toInt().toByte(), (47.0f/64.0f*255).toInt().toByte(), (31.0f/64.0f*255).toInt().toByte(),
            (8.0f/64.0f*255).toInt().toByte(), (56.0f/64.0f*255).toInt().toByte(),  (4.0f/64.0f*255).toInt().toByte(), (52.0f/64.0f*255).toInt().toByte(), (11.0f/64.0f*255).toInt().toByte(), (59.0f/64.0f*255).toInt().toByte(),  (7.0f/64.0f*255).toInt().toByte(), (55.0f/64.0f*255).toInt().toByte(),
           (40.0f/64.0f*255).toInt().toByte(), (24.0f/64.0f*255).toInt().toByte(), (36.0f/64.0f*255).toInt().toByte(), (20.0f/64.0f*255).toInt().toByte(), (43.0f/64.0f*255).toInt().toByte(), (27.0f/64.0f*255).toInt().toByte(), (39.0f/64.0f*255).toInt().toByte(), (23.0f/64.0f*255).toInt().toByte(),
            (2.0f/64.0f*255).toInt().toByte(), (50.0f/64.0f*255).toInt().toByte(), (14.0f/64.0f*255).toInt().toByte(), (62.0f/64.0f*255).toInt().toByte(),  (1.0f/64.0f*255).toInt().toByte(), (49.0f/64.0f*255).toInt().toByte(), (13.0f/64.0f*255).toInt().toByte(), (61.0f/64.0f*255).toInt().toByte(),
           (34.0f/64.0f*255).toInt().toByte(), (18.0f/64.0f*255).toInt().toByte(), (46.0f/64.0f*255).toInt().toByte(), (30.0f/64.0f*255).toInt().toByte(), (33.0f/64.0f*255).toInt().toByte(), (17.0f/64.0f*255).toInt().toByte(), (45.0f/64.0f*255).toInt().toByte(), (29.0f/64.0f*255).toInt().toByte(),
           (10.0f/64.0f*255).toInt().toByte(), (58.0f/64.0f*255).toInt().toByte(),  (6.0f/64.0f*255).toInt().toByte(), (54.0f/64.0f*255).toInt().toByte(),  (9.0f/64.0f*255).toInt().toByte(), (57.0f/64.0f*255).toInt().toByte(),  (5.0f/64.0f*255).toInt().toByte(), (53.0f/64.0f*255).toInt().toByte(),
           (42.0f/64.0f*255).toInt().toByte(), (26.0f/64.0f*255).toInt().toByte(), (38.0f/64.0f*255).toInt().toByte(), (22.0f/64.0f*255).toInt().toByte(), (41.0f/64.0f*255).toInt().toByte(), (25.0f/64.0f*255).toInt().toByte(), (37.0f/64.0f*255).toInt().toByte(), (21.0f/64.0f*255).toInt().toByte()
        )
    }

    private var program = 0
    private var uResolutionLoc = -1
    private var uTimeLoc = -1
    private var uEnableTrailLoc = -1
    private var uEnableRippleLoc = -1
    private var uActiveTrailCountLoc = -1
    private var uFlowSpeedLoc = -1
    private var uWaveAmplitudeLoc = -1
    private var uRippleSpeedLoc = -1
    private var uPixelSizeLoc = -1
    private var uColorThemeLoc = -1
    private var uMouseTrailLoc = -1
    private var uRipplesLoc = -1
    private var uBayerTexLoc = -1
    private var bayerTexId = 0
    private var aPositionLoc = -1

    // Blit Program & FBO
    private var blitProgram = 0
    private var blitAPositionLoc = -1
    private var blitUTextureLoc = -1
    private var fboId = 0
    private var fboTexId = 0
    private var fboW = 0
    private var fboH = 0

    private lateinit var vertexBuffer: FloatBuffer

    var width = 1080f
    var height = 1920f
    var renderScale = 0.50f
    var pixelScale = 2.0f
    var colorTheme = 0
    var enableTrail = true
    var enableRipple = true
    var flowSpeed = 0.05f
    var waveAmplitude = 0.12f
    var rippleSpeed = 0.40f

    private val quadCoords = floatArrayOf(
        -1.0f, -1.0f,
         1.0f, -1.0f,
        -1.0f,  1.0f,
         1.0f,  1.0f
    )

    fun initGL() {
        val vertCode = loadAssetShader("shaders/dither.vert")
        val fragCode = loadAssetShader("shaders/dither.frag")
        val vertShader = compileShader(GLES20.GL_VERTEX_SHADER, vertCode)
        val fragShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragCode)

        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertShader)
        GLES20.glAttachShader(program, fragShader)
        GLES20.glLinkProgram(program)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Error linking GL program: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            program = 0
            return
        }

        uResolutionLoc = GLES20.glGetUniformLocation(program, "uResolution")
        uTimeLoc = GLES20.glGetUniformLocation(program, "uTime")
        uEnableTrailLoc = GLES20.glGetUniformLocation(program, "uEnableTrail")
        uEnableRippleLoc = GLES20.glGetUniformLocation(program, "uEnableRipple")
        uActiveTrailCountLoc = GLES20.glGetUniformLocation(program, "uActiveTrailCount")
        uFlowSpeedLoc = GLES20.glGetUniformLocation(program, "uFlowSpeed")
        uWaveAmplitudeLoc = GLES20.glGetUniformLocation(program, "uWaveAmplitude")
        uRippleSpeedLoc = GLES20.glGetUniformLocation(program, "uRippleSpeed")
        uPixelSizeLoc = GLES20.glGetUniformLocation(program, "uPixelSize")
        uColorThemeLoc = GLES20.glGetUniformLocation(program, "uColorTheme")
        uMouseTrailLoc = GLES20.glGetUniformLocation(program, "uMouseTrail")
        uRipplesLoc = GLES20.glGetUniformLocation(program, "uRipples")
        uBayerTexLoc = GLES20.glGetUniformLocation(program, "uBayerTex")
        aPositionLoc = GLES20.glGetAttribLocation(program, "aPosition")

        // Blit Shader Program
        val blitVertCode = loadAssetShader("shaders/blit.vert")
        val blitFragCode = loadAssetShader("shaders/blit.frag")
        val blitVertShader = compileShader(GLES20.GL_VERTEX_SHADER, blitVertCode)
        val blitFragShader = compileShader(GLES20.GL_FRAGMENT_SHADER, blitFragCode)

        blitProgram = GLES20.glCreateProgram()
        GLES20.glAttachShader(blitProgram, blitVertShader)
        GLES20.glAttachShader(blitProgram, blitFragShader)
        GLES20.glLinkProgram(blitProgram)

        blitAPositionLoc = GLES20.glGetAttribLocation(blitProgram, "aPosition")
        blitUTextureLoc = GLES20.glGetUniformLocation(blitProgram, "uTexture")

        // Create 8x8 Hardware Bayer Texture
        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        bayerTexId = texIds[0]

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bayerTexId)
        val buffer = ByteBuffer.allocateDirect(64)
        buffer.put(bayerMatrixValues)
        buffer.position(0)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, 8, 8, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, buffer)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)

        val bb = ByteBuffer.allocateDirect(quadCoords.size * 4)
        bb.order(ByteOrder.nativeOrder())
        vertexBuffer = bb.asFloatBuffer()
        vertexBuffer.put(quadCoords)
        vertexBuffer.position(0)
    }

    fun onSurfaceChanged(w: Int, h: Int) {
        width = w.toFloat()
        height = h.toFloat()
        updateFBO((w * renderScale).toInt().coerceAtLeast(1), (h * renderScale).toInt().coerceAtLeast(1))
    }

    private fun updateFBO(targetW: Int, targetH: Int) {
        if (fboW == targetW && fboH == targetH && fboId != 0) return

        fboW = targetW
        fboH = targetH

        if (fboId != 0) {
            val fbos = intArrayOf(fboId)
            GLES20.glDeleteFramebuffers(1, fbos, 0)
            val texs = intArrayOf(fboTexId)
            GLES20.glDeleteTextures(1, texs, 0)
        }

        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        fboId = fbos[0]

        val texs = IntArray(1)
        GLES20.glGenTextures(1, texs, 0)
        fboTexId = texs[0]

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, fboW, fboH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTexId, 0)

        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            Log.e(TAG, "FBO initialization failed with status: $status")
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    fun drawFrame(timeSec: Float, physics: TouchPhysicsEngine) {
        if (program == 0) return

        val targetW = (width * renderScale).toInt().coerceAtLeast(1)
        val targetH = (height * renderScale).toInt().coerceAtLeast(1)

        if (fboW != targetW || fboH != targetH) {
            updateFBO(targetW, targetH)
        }

        // PASS 1: Render main dither shader to FBO at scaled resolution
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glViewport(0, 0, fboW, fboH)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(program)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bayerTexId)
        GLES20.glUniform1i(uBayerTexLoc, 0)

        GLES20.glUniform2f(uResolutionLoc, width, height)
        GLES20.glUniform1f(uTimeLoc, timeSec)
        GLES20.glUniform1i(uEnableTrailLoc, if (enableTrail) 1 else 0)
        GLES20.glUniform1i(uEnableRippleLoc, if (enableRipple) 1 else 0)
        GLES20.glUniform1i(uActiveTrailCountLoc, physics.trailCount)
        GLES20.glUniform1f(uFlowSpeedLoc, flowSpeed)
        GLES20.glUniform1f(uWaveAmplitudeLoc, waveAmplitude)
        GLES20.glUniform1f(uRippleSpeedLoc, rippleSpeed)
        GLES20.glUniform1f(uPixelSizeLoc, pixelScale)
        GLES20.glUniform1i(uColorThemeLoc, colorTheme)

        val trailData = physics.getOrderedTrail()
        GLES20.glUniform4fv(uMouseTrailLoc, 32, trailData, 0)

        val rippleData = physics.getRipplesData()
        GLES20.glUniform4fv(uRipplesLoc, 8, rippleData, 0)

        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPositionLoc)

        // PASS 2: Blit FBO texture to full physical screen viewport
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width.toInt(), height.toInt())

        GLES20.glUseProgram(blitProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexId)
        GLES20.glUniform1i(blitUTextureLoc, 0)

        GLES20.glEnableVertexAttribArray(blitAPositionLoc)
        GLES20.glVertexAttribPointer(blitAPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(blitAPositionLoc)
    }

    private fun loadAssetShader(filename: String): String {
        return context.assets.open(filename).bufferedReader().use { it.readText() }
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)

        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Could not compile shader $type: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }
}
