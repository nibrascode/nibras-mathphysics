package com.nibrascode.mathphysics.ui.ar

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.google.ar.core.Anchor
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.google.ar.core.LightEstimate
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.nibrascode.mathphysics.engine.ar.TriMesh
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Minimal OpenGL ES 2 renderer for ARCore: the camera image as background, detected horizontal
 * planes as a translucent grid tint, and one lit, vertex-coloured model on the tapped anchor.
 * Pinch scales the model and a one-finger horizontal drag spins it.
 */
class ArRenderer(
    private val mesh: TriMesh,
    private val sessionProvider: () -> Session?,
    private val rotationProvider: () -> Int,
    private val onState: (ArState) -> Unit,
) : GLSurfaceView.Renderer {
    enum class ArState { SEARCHING, READY, PLACED, NOT_TRACKING }

    val taps = ConcurrentLinkedQueue<FloatArray>()
    @Volatile var scale = 1f
    @Volatile var spinDeg = 0f

    private var anchor: Anchor? = null
    private var width = 1; private var height = 1; private var geometryDirty = true
    private var lastState: ArState? = null

    private var camTex = 0; private var bgProg = 0; private var meshProg = 0; private var planeProg = 0
    private lateinit var bgPos: FloatBuffer; private lateinit var bgUv: FloatBuffer
    private lateinit var meshBuf: FloatBuffer
    private val proj = FloatArray(16); private val view = FloatArray(16); private val model = FloatArray(16)
    private val tmp = FloatArray(16); private val mvp = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); camTex = t[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, camTex)
        for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GLES20.GL_CLAMP_TO_EDGE)
        for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GLES20.GL_LINEAR)
        bgProg = program(BG_VS, BG_FS); meshProg = program(MESH_VS, MESH_FS); planeProg = program(PLANE_VS, PLANE_FS)
        bgPos = floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); bgUv = floats(FloatArray(8))
        meshBuf = floats(mesh.interleaved())
        sessionProvider()?.setCameraTextureName(camTex)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { GLES20.glViewport(0, 0, w, h); width = w; height = h; geometryDirty = true }

    fun resetAnchor() { anchor?.detach(); anchor = null }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val session = sessionProvider() ?: return
        if (geometryDirty) { session.setDisplayGeometry(rotationProvider(), width, height); geometryDirty = false }
        session.setCameraTextureName(camTex)
        val frame = try { session.update() } catch (_: Exception) { return }
        drawBackground(frame)
        val camera = frame.camera
        if (camera.trackingState != TrackingState.TRACKING) { state(ArState.NOT_TRACKING); taps.clear(); return }
        camera.getProjectionMatrix(proj, 0, 0.05f, 50f); camera.getViewMatrix(view, 0)

        taps.poll()?.let { (x, y) ->
            taps.clear()
            frame.hitTest(x, y).firstOrNull { h ->
                val p = h.trackable
                p is Plane && p.isPoseInPolygon(h.hitPose) && p.type == Plane.Type.HORIZONTAL_UPWARD_FACING
            }?.let { hit -> anchor?.detach(); anchor = hit.createAnchor() }
        }

        val planes = session.getAllTrackables(Plane::class.java).filter { it.trackingState == TrackingState.TRACKING && it.subsumedBy == null }
        val a = anchor?.takeIf { it.trackingState == TrackingState.TRACKING }
        if (a == null) drawPlanes(planes)
        state(when { a != null -> ArState.PLACED; planes.isNotEmpty() -> ArState.READY; else -> ArState.SEARCHING })
        if (a != null) drawMesh(a, frame.lightEstimate)
    }

    private fun state(s: ArState) { if (s != lastState) { lastState = s; onState(s) } }

    private fun drawBackground(frame: Frame) {
        if (frame.hasDisplayGeometryChanged() || bgUv[0] == 0f && bgUv[1] == 0f && bgUv[2] == 0f) {
            bgPos.position(0); bgUv.position(0)
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, bgPos, Coordinates2d.TEXTURE_NORMALIZED, bgUv)
        }
        if (frame.timestamp == 0L) return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDepthMask(false)
        GLES20.glUseProgram(bgProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, camTex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(bgProg, "uTex"), 0)
        attrib(bgProg, "aPos", 2, 0, bgPos.also { it.position(0) }); attrib(bgProg, "aUv", 2, 0, bgUv.also { it.position(0) })
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDepthMask(true)
    }

    private fun drawPlanes(planes: List<Plane>) {
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(planeProg)
        for (p in planes) {
            val poly = p.polygon ?: continue
            val n = poly.limit() / 2
            if (n < 3) continue
            val verts = FloatArray(n * 3); for (i in 0 until n) { verts[3 * i] = poly.get(2 * i); verts[3 * i + 2] = poly.get(2 * i + 1) }
            p.centerPose.toMatrix(model, 0)
            Matrix.multiplyMM(tmp, 0, view, 0, model, 0); Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(planeProg, "uMvp"), 1, false, mvp, 0)
            attrib(planeProg, "aPos", 3, 0, floats(verts))
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, n)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawMesh(a: Anchor, light: LightEstimate) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_CULL_FACE)
        a.pose.toMatrix(model, 0)
        Matrix.rotateM(model, 0, spinDeg, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, scale, scale, scale)
        Matrix.multiplyMM(tmp, 0, view, 0, model, 0); Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)
        GLES20.glUseProgram(meshProg)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProg, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(meshProg, "uModel"), 1, false, model, 0)
        val intensity = if (light.state == LightEstimate.State.VALID) (light.pixelIntensity * 1.8f).coerceIn(0.35f, 1.4f) else 1f
        GLES20.glUniform1f(GLES20.glGetUniformLocation(meshProg, "uLight"), intensity)
        val stride = 10 * 4
        attrib(meshProg, "aPos", 3, stride, meshBuf.also { it.position(0) })
        attrib(meshProg, "aNormal", 3, stride, meshBuf.also { it.position(3) })
        attrib(meshProg, "aColor", 4, stride, meshBuf.also { it.position(6) })
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun attrib(prog: Int, name: String, size: Int, stride: Int, buf: FloatBuffer) {
        val loc = GLES20.glGetAttribLocation(prog, name)
        if (loc < 0) return
        GLES20.glEnableVertexAttribArray(loc); GLES20.glVertexAttribPointer(loc, size, GLES20.GL_FLOAT, false, stride, buf)
    }

    companion object {
        fun floats(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

        private fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }
            return s
        }

        private fun program(vs: String, fs: String): Int {
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs)); GLES20.glLinkProgram(p)
            return p
        }

        private const val BG_VS = "attribute vec2 aPos; attribute vec2 aUv; varying vec2 vUv; void main(){ vUv = aUv; gl_Position = vec4(aPos, 0.0, 1.0); }"
        private const val BG_FS = "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 vUv; uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vUv); }"
        private const val PLANE_VS = "uniform mat4 uMvp; attribute vec3 aPos; varying vec2 vXZ; void main(){ vXZ = aPos.xz; gl_Position = uMvp * vec4(aPos, 1.0); }"
        private const val PLANE_FS = "precision mediump float; varying vec2 vXZ; void main(){ vec2 g = abs(fract(vXZ * 10.0) - 0.5); float l = step(0.45, max(g.x, g.y)); gl_FragColor = vec4(1.0, 1.0, 1.0, 0.12 + 0.35 * l); }"
        private const val MESH_VS = "uniform mat4 uMvp; uniform mat4 uModel; attribute vec3 aPos; attribute vec3 aNormal; attribute vec4 aColor; varying vec3 vN; varying vec4 vC; void main(){ vN = normalize((uModel * vec4(aNormal, 0.0)).xyz); vC = aColor; gl_Position = uMvp * vec4(aPos, 1.0); }"
        private const val MESH_FS = "precision mediump float; uniform float uLight; varying vec3 vN; varying vec4 vC; void main(){ vec3 l = normalize(vec3(0.35, 1.0, 0.45)); float d = abs(dot(normalize(vN), l)); gl_FragColor = vec4(vC.rgb * (0.38 + 0.62 * d) * uLight, 1.0); }"
    }
}
