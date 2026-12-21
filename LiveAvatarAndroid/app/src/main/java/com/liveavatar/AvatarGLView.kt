package com.liveavatar

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

data class AvatarPose(
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val roll: Float = 0f,
    val mouthOpen: Float = 0f,
    val blink: Float = 0f
)

class AvatarGLView(context: Context) : GLSurfaceView(context) {
    private val avatarRenderer = AvatarRenderer()
    init {
        setEGLContextClientVersion(2)
        setRenderer(avatarRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }
    fun updatePose(pose: AvatarPose) { avatarRenderer.pose = pose }
}

private class AvatarRenderer : GLSurfaceView.Renderer {
    @Volatile var pose = AvatarPose()
    private var program = 0
    private var positionHandle = 0
    private var normalHandle = 0
    private var mvpHandle = 0
    private var modelHandle = 0
    private var colorHandle = 0
    private lateinit var sphere: SphereMesh
    private lateinit var headMesh: HeadMesh
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.035f, 0.04f, 0.065f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        val vertex = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vNormal;
            varying vec3 vPosition;
            void main() {
                vec4 world = uModel * vec4(aPosition, 1.0);
                vPosition = world.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                gl_Position = uMvp * vec4(aPosition, 1.0);
            }
        """.trimIndent()
        val fragment = """
            precision mediump float;
            uniform vec4 uColor;
            varying vec3 vNormal;
            varying vec3 vPosition;
            void main() {
                vec3 lightDir = normalize(vec3(-0.35, 0.7, 1.0));
                float diffuse = max(dot(normalize(vNormal), lightDir), 0.0);
                float light = 0.48 + diffuse * 0.62;
                gl_FragColor = vec4(uColor.rgb * light, uColor.a);
            }
        """.trimIndent()
        program = linkProgram(vertex, fragment)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        normalHandle = GLES20.glGetAttribLocation(program, "aNormal")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMvp")
        modelHandle = GLES20.glGetUniformLocation(program, "uModel")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        sphere = SphereMesh(28, 36)
        headMesh = HeadMesh(96, 128)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(projection, 0, 48f, width.toFloat() / height.coerceAtLeast(1), 0.1f, 40f)
        Matrix.setLookAtM(view, 0, 0f, 0.15f, 7.8f, 0f, -0.48f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)
        val p = pose
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, p.roll * 57.2958f, 0f, 0f, 1f)
        Matrix.rotateM(model, 0, p.pitch * 57.2958f, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, p.yaw * 57.2958f, 0f, 1f, 0f)

        // Neck and shoulders
        draw(0f, -1.20f, -0.42f, 0.38f, 0.58f, 0.34f, 0.52f, 0.34f, 0.28f)
        draw(0f, -2.02f, -0.48f, 1.28f, 0.72f, 0.42f, 0.22f, 0.27f, 0.42f)
        // Head
        drawHead()
        // Hair cap
        draw(0f, 1.08f, -0.16f, 0.96f, 0.42f, 0.70f, 0.12f, 0.10f, 0.18f)
        // Ears
        draw(-0.98f, 0.02f, -0.02f, 0.16f, 0.27f, 0.16f, 0.62f, 0.43f, 0.38f)
        draw(0.98f, 0.02f, -0.02f, 0.16f, 0.27f, 0.16f, 0.62f, 0.43f, 0.38f)
        // Eyes and pupils
        val eyeScale = 1f - p.blink.coerceIn(0f, 1f) * 0.88f
        draw(-0.40f, 0.31f, 0.765f, 0.18f, 0.135f * eyeScale + 0.012f, 0.045f, 0.96f, 0.95f, 0.90f)
        draw(0.40f, 0.31f, 0.765f, 0.18f, 0.135f * eyeScale + 0.012f, 0.045f, 0.96f, 0.95f, 0.90f)
        val pupilShift = (p.yaw * 0.10f).coerceIn(-0.07f, 0.07f)
        draw(-0.40f + pupilShift, 0.30f, 0.815f, 0.072f, 0.080f * eyeScale + 0.008f, 0.025f, 0.16f, 0.12f, 0.20f)
        draw(0.40f + pupilShift, 0.30f, 0.815f, 0.072f, 0.080f * eyeScale + 0.008f, 0.025f, 0.16f, 0.12f, 0.20f)
        // Nose is sculpted directly into the continuous head mesh; no overlapping sphere.
        // Mouth: grows vertically when the real mouth opens
        val mouthHeight = 0.065f + p.mouthOpen.coerceIn(0f, 1f) * 0.23f
        draw(0f, -0.55f, 0.715f, 0.22f, mouthHeight * 0.82f, 0.042f, 0.20f, 0.055f, 0.075f)
        // Brows
        draw(-0.40f, 0.57f, 0.735f, 0.17f, 0.045f, 0.025f, 0.20f, 0.14f, 0.16f)
        draw(0.40f, 0.57f, 0.735f, 0.17f, 0.045f, 0.025f, 0.20f, 0.14f, 0.16f)
    }


    private fun drawHead() {
        val part = FloatArray(16)
        Matrix.setIdentityM(part, 0)
        Matrix.translateM(part, 0, 0f, 0.05f, 0f)
        Matrix.scaleM(part, 0, 1.02f, 1.35f, 0.78f)
        val combined = FloatArray(16)
        Matrix.multiplyMM(combined, 0, model, 0, part, 0)
        Matrix.multiplyMM(mvp, 0, vp, 0, combined, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(modelHandle, 1, false, combined, 0)
        GLES20.glUniform4f(colorHandle, 0.72f, 0.55f, 0.48f, 1f)
        headMesh.draw(positionHandle, normalHandle)
    }

    private fun draw(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float) {
        val part = FloatArray(16)
        Matrix.setIdentityM(part, 0)
        Matrix.translateM(part, 0, x, y, z)
        Matrix.scaleM(part, 0, sx, sy, sz)
        val combined = FloatArray(16)
        Matrix.multiplyMM(combined, 0, model, 0, part, 0)
        Matrix.multiplyMM(mvp, 0, vp, 0, combined, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(modelHandle, 1, false, combined, 0)
        GLES20.glUniform4f(colorHandle, r, g, b, 1f)
        sphere.draw(positionHandle, normalHandle)
    }

    private fun linkProgram(vertex: String, fragment: String): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] != 0) { GLES20.glGetShaderInfoLog(shader) }
            return shader
        }
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vs)
        GLES20.glAttachShader(p, fs)
        GLES20.glLinkProgram(p)
        val status = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { GLES20.glGetProgramInfoLog(p) }
        return p
    }
}


private class HeadMesh(latitude: Int, longitude: Int) {
    private val vertices: FloatBuffer
    private val normals: FloatBuffer
    private val indices: ShortBuffer
    private val indexCount: Int

    init {
        val positions = ArrayList<Float>()
        val normalData = ArrayList<Float>()
        for (i in 0..latitude) {
            val theta = Math.PI * i / latitude
            val ny = cos(theta).toFloat()
            val ring = sin(theta).toFloat()
            for (j in 0..longitude) {
                val phi = 2.0 * Math.PI * j / longitude
                val nx = (ring * cos(phi)).toFloat()
                val nz = (ring * sin(phi)).toFloat()
                // Narrow the jaw and chin, while keeping the cranium broad.
                val jaw = (1f - 0.19f * (1f - ny).coerceIn(0f, 1f))
                val x = nx * jaw
                val y = ny * 1.0f
                // Project the nose bridge and tip into the same continuous surface.
                val front = nz.coerceAtLeast(0f)
                val bridge = kotlin.math.exp(-((x / 0.145f) * (x / 0.145f)) -
                    (((y + 0.02f) / 0.42f) * ((y + 0.02f) / 0.42f)))
                val tip = kotlin.math.exp(-((x / 0.205f) * (x / 0.205f)) -
                    (((y + 0.20f) / 0.155f) * ((y + 0.20f) / 0.155f)))
                val alae = kotlin.math.exp(-(((kotlin.math.abs(x) - 0.145f) / 0.075f).let { it * it }) -
                    (((y + 0.27f) / 0.105f).let { it * it }))
                val cheek = kotlin.math.exp(-(((kotlin.math.abs(x) - 0.48f) / 0.20f).let { it * it }) -
                    (((y + 0.18f) / 0.25f).let { it * it }))
                // Stronger integrated nose profile: bridge, rounded tip and both alae.
                val z = nz + front * (0.15f * bridge + 0.29f * tip + 0.065f * alae + 0.025f * cheek)
                positions.add(x); positions.add(y); positions.add(z)
                // Approximate the surface normal so the nose catches light as a raised form.
                val normal = floatArrayOf(
                    nx - 0.18f * x * bridge,
                    ny + 0.12f * (y + 0.20f) * tip,
                    nz + front * (0.26f * bridge + 0.48f * tip + 0.12f * alae)
                )
                val length = kotlin.math.sqrt(normal.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(0.001f)
                normalData.add(normal[0] / length)
                normalData.add(normal[1] / length)
                normalData.add(normal[2] / length)
            }
        }
        val idx = ArrayList<Short>()
        for (i in 0 until latitude) for (j in 0 until longitude) {
            val a = i * (longitude + 1) + j
            val b = a + longitude + 1
            idx.add(a.toShort()); idx.add((a + 1).toShort()); idx.add(b.toShort())
            idx.add((a + 1).toShort()); idx.add((b + 1).toShort()); idx.add(b.toShort())
        }
        vertices = floatBuffer(positions.toFloatArray())
        normals = floatBuffer(normalData.toFloatArray())
        indices = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        idx.forEach { indices.put(it) }
        indices.position(0)
        indexCount = idx.size
    }

    fun draw(positionHandle: Int, normalHandle: Int) {
        vertices.position(0); normals.position(0); indices.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, 0, normals)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, indices)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(normalHandle)
    }

    private fun floatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data); position(0)
        }
}

private class SphereMesh(latitude: Int, longitude: Int) {
    private val vertices: FloatBuffer
    private val normals: FloatBuffer
    private val indices: ShortBuffer
    private val count: Int

    init {
        val v = ArrayList<Float>()
        val n = ArrayList<Float>()
        for (i in 0..latitude) {
            val theta = Math.PI * i / latitude
            for (j in 0..longitude) {
                val phi = 2.0 * Math.PI * j / longitude
                val x = (sin(theta) * cos(phi)).toFloat()
                val y = cos(theta).toFloat()
                val z = (sin(theta) * sin(phi)).toFloat()
                v.add(x); v.add(y); v.add(z)
                n.add(x); n.add(y); n.add(z)
            }
        }
        val idx = ArrayList<Short>()
        for (i in 0 until latitude) for (j in 0 until longitude) {
            val a = (i * (longitude + 1) + j).toShort()
            val b = (a.toInt() + longitude + 1).toShort()
            idx.add(a); idx.add(b); idx.add((a.toInt() + 1).toShort())
            idx.add((a.toInt() + 1).toShort()); idx.add(b); idx.add((b.toInt() + 1).toShort())
        }
        vertices = floatBuffer(v.toFloatArray())
        normals = floatBuffer(n.toFloatArray())
        indices = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        idx.forEach { indices.put(it) }
        indices.position(0)
        count = idx.size
    }

    fun draw(positionHandle: Int, normalHandle: Int) {
        vertices.position(0); normals.position(0); indices.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, 0, normals)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, indices)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(normalHandle)
    }

    private fun floatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data); position(0)
        }
}
