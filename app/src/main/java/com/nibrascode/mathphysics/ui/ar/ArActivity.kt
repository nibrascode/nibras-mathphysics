package com.nibrascode.mathphysics.ui.ar

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import com.nibrascode.mathphysics.R
import com.nibrascode.mathphysics.engine.ar.ArModels
import com.nibrascode.mathphysics.engine.ar.TriMesh
import com.nibrascode.mathphysics.engine.science.Molecules
import com.nibrascode.mathphysics.engine.three.SolidKind
import com.nibrascode.mathphysics.engine.three.Solids

/**
 * Places a solid or a molecule on a real surface with ARCore. Only reachable when
 * [ArSupport.isSupported] said yes; still handles every failure (no camera permission, ARCore
 * declined or too old, camera busy) by explaining and closing.
 */
class ArActivity : AppCompatActivity() {
    private var session: Session? = null
    private var installRequested = false
    private lateinit var surface: GLSurfaceView
    private lateinit var renderer: ArRenderer
    private lateinit var hint: TextView

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mesh = buildMesh(intent) ?: run { finish(); return }
        renderer = ArRenderer(mesh, { session }, ::displayRotation) { s -> runOnUiThread { hint.text = getString(hintFor(s)) } }
        surface = GLSurfaceView(this).apply {
            preserveEGLContextOnPause = true; setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(renderer); renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        val tap = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean { renderer.taps.offer(floatArrayOf(e.x, e.y)); return true }
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean { renderer.spinDeg -= dx * 0.4f; return true }
        })
        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean { renderer.scale = (renderer.scale * d.scaleFactor).coerceIn(0.3f, 6f); return true }
        })
        surface.setOnTouchListener { _, e -> pinch.onTouchEvent(e); if (!pinch.isInProgress) tap.onTouchEvent(e); true }

        hint = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 16f; gravity = Gravity.CENTER; setBackgroundColor(0x99000000.toInt())
            setPadding(32, 24, 32, 24); text = getString(R.string.ar_hint_search)
        }
        val close = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel); setBackgroundColor(0x66000000)
            contentDescription = getString(R.string.ar_close); setOnClickListener { finish() }
        }
        val reset = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_rotate); setBackgroundColor(0x66000000)
            contentDescription = getString(R.string.ar_reset); setOnClickListener { surface.queueEvent { renderer.resetAnchor() }; renderer.scale = 1f; renderer.spinDeg = 0f }
        }
        val root = FrameLayout(this).apply {
            addView(surface, FrameLayout.LayoutParams(-1, -1))
            addView(hint, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            addView(close, FrameLayout.LayoutParams(144, 144, Gravity.TOP or Gravity.END))
            addView(reset, FrameLayout.LayoutParams(144, 144, Gravity.TOP or Gravity.START))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()); v.updatePadding(top = bars.top, bottom = bars.bottom); insets
        }
        setContentView(root)
    }

    private fun hintFor(s: ArRenderer.ArState) = when (s) {
        ArRenderer.ArState.SEARCHING -> R.string.ar_hint_search
        ArRenderer.ArState.READY -> R.string.ar_hint_tap
        ArRenderer.ArState.PLACED -> R.string.ar_hint_placed
        ArRenderer.ArState.NOT_TRACKING -> R.string.ar_hint_tracking
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int = if (Build.VERSION.SDK_INT >= 30) display?.rotation ?: 0 else windowManager.defaultDisplay.rotation

    override fun onResume() {
        super.onResume()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQ_CAMERA); return
        }
        if (session == null) {
            try {
                when (ArCoreApk.getInstance().requestInstall(this, !installRequested)) {
                    ArCoreApk.InstallStatus.INSTALL_REQUESTED -> { installRequested = true; return }
                    else -> Unit
                }
                session = Session(this).also { s ->
                    s.configure(Config(s).apply {
                        planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
                        lightEstimationMode = Config.LightEstimationMode.AMBIENT_INTENSITY
                        updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                        focusMode = Config.FocusMode.AUTO
                    })
                }
            } catch (e: UnavailableUserDeclinedInstallationException) { fail(R.string.ar_unavailable); return }
            catch (e: UnavailableException) { fail(R.string.ar_unavailable); return }
            catch (e: SecurityException) { fail(R.string.ar_camera_needed); return }
        }
        try { session?.resume() } catch (e: CameraNotAvailableException) { session = null; fail(R.string.ar_camera_busy); return }
        surface.onResume()
    }

    override fun onPause() {
        super.onPause()
        if (::surface.isInitialized) surface.onPause()
        session?.pause()
    }

    override fun onDestroy() { session?.close(); session = null; super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA && grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) fail(R.string.ar_camera_needed)
    }

    private fun fail(msg: Int) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); finish() }

    companion object {
        private const val REQ_CAMERA = 41
        private const val EXTRA_SOLID = "solid"; private const val EXTRA_KEYS = "keys"; private const val EXTRA_VALUES = "values"
        private const val EXTRA_MOLECULE = "molecule"

        private const val EXTRA_COLOR = "color"

        fun solidIntent(ctx: Context, kind: SolidKind, params: Map<String, Double>, argb: Long): Intent = Intent(ctx, ArActivity::class.java)
            .putExtra(EXTRA_SOLID, kind.name).putExtra(EXTRA_KEYS, params.keys.toTypedArray()).putExtra(EXTRA_VALUES, params.values.toDoubleArray())
            .putExtra(EXTRA_COLOR, argb)

        fun moleculeIntent(ctx: Context, id: String): Intent = Intent(ctx, ArActivity::class.java).putExtra(EXTRA_MOLECULE, id)

        internal fun buildMesh(i: Intent): TriMesh? = runCatching {
            i.getStringExtra(EXTRA_MOLECULE)?.let { id -> return@runCatching Molecules.byId(id)?.let { ArModels.molecule(it) } }
            val kind = i.getStringExtra(EXTRA_SOLID)?.let { n -> SolidKind.entries.firstOrNull { it.name == n } } ?: return@runCatching null
            val keys = i.getStringArrayExtra(EXTRA_KEYS) ?: return@runCatching null
            val values = i.getDoubleArrayExtra(EXTRA_VALUES) ?: return@runCatching null
            ArModels.solid(Solids.mesh(kind, keys.zip(values.toTypedArray()).toMap(), 40), i.getLongExtra(EXTRA_COLOR, 0xFFE8B23A))
        }.getOrNull()
    }
}

/** ARCore availability, cached; the AR buttons are shown only on supported devices. */
object ArSupport {
    @Volatile private var cached: Boolean? = null

    /** True / false once known; null while ARCore is still checking (call again later). */
    fun isSupported(ctx: Context): Boolean? {
        cached?.let { return it }
        val a = runCatching { ArCoreApk.getInstance().checkAvailability(ctx) }.getOrNull() ?: return false.also { cached = false }
        if (a.isTransient) return null
        return a.isSupported.also { cached = it }
    }
}

