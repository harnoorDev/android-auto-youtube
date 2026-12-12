package dev.harnoor.primeauto

import android.app.Presentation
import android.content.SharedPreferences
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Prime Video on the car's navigation Surface: a WebView in a Presentation on a VirtualDisplay, as in YT Auto.
 * The WebView outlives the surface, so audio keeps going while another car app is on screen.
 *
 * DRM: the page runs as desktop Chrome, whose Prime player asks for software Widevine (L3). WebView then decodes into
 * a normal texture, which the virtual display can show. Hardware Widevine (L1) would need a secure display, which only
 * system apps can create, and would show black.
 */
class PrimeScreen(ctx: CarContext) : Screen(ctx), SurfaceCallback {
    private var display: VirtualDisplay? = null
    private var displaySize: List<Int>? = null
    private var presentation: Presentation? = null
    private var webView: WebView? = null
    private var root: FrameLayout? = null
    private var cover: View? = null
    private var playing = false
    private var title = ""
    private var url = HOME_URL
    private var drmToldOnce = false
    private val speed = SpeedWatch(ctx) { updateCover() }
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PASSENGER) {
            listenSpeed()
            updateCover()
        }
    }

    // Steering wheel and Android Auto's media controls: next/previous skip 10 s (a film has no next video).
    private val session = MediaSession(ctx, "prime-auto").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = js(PLAY_JS)
            override fun onPause() = js(PAUSE_JS)
            override fun onSkipToNext() = js(seekJs(10))
            override fun onSkipToPrevious() = js(seekJs(-10))
            override fun onFastForward() = js(seekJs(10))
            override fun onRewind() = js(seekJs(-10))
        })
        isActive = true
    }

    init {
        ctx.getCarService(AppManager::class.java).setSurfaceCallback(this)
        prefs(ctx).registerOnSharedPreferenceChangeListener(prefListener)
        publish()
        listenSpeed()
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                speed.stop()
                prefs(carContext).unregisterOnSharedPreferenceChangeListener(prefListener)
                teardown()
                session.release()
            }
        })
    }

    // GPS only matters while video is parked-only.
    private fun listenSpeed() {
        if (prefs(carContext).getBoolean(PASSENGER, false)) speed.stop() else speed.start()
    }

    private fun updateCover() {
        val on = coverShown(speed.moving, prefs(carContext).getBoolean(PASSENGER, false))
        cover?.visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun js(script: String) {
        webView?.evaluateJavascript(script, null)
    }

    private fun icon(res: Int) = CarIcon.Builder(IconCompat.createWithResource(carContext, res)).build()

    private fun action(res: Int, label: Int, run: () -> Unit) =
        Action.Builder().setIcon(icon(res)).setTitle(carContext.getString(label)).setOnClickListener(run).build()

    override fun onGetTemplate(): androidx.car.app.model.Template = NavigationTemplate.Builder()
        .setActionStrip(
            ActionStrip.Builder()
                .addAction(action(R.drawable.ic_arrow_back, R.string.back) { webView?.takeIf { it.canGoBack() }?.goBack() })
                .addAction(action(R.drawable.ic_home, R.string.home) {
                    url = HOME_URL
                    webView?.loadUrl(HOME_URL)
                })
                .addAction(
                    if (playing) action(R.drawable.ic_pause, R.string.pause) { js(PAUSE_JS) }
                    else action(R.drawable.ic_play_arrow, R.string.play) { js(PLAY_JS) }
                )
                .build()
        )
        .setMapActionStrip(
            ActionStrip.Builder()
                .addAction(Action.Builder().setIcon(icon(R.drawable.ic_replay_10)).setOnClickListener { js(seekJs(-10)) }.build())
                .addAction(Action.Builder().setIcon(icon(R.drawable.ic_forward_10)).setOnClickListener { js(seekJs(10)) }.build())
                .build()
        )
        .build()

    private fun setState(p: Boolean, t: String) {
        val flipped = p != playing
        playing = p
        title = t
        publish()
        if (flipped) invalidate()
    }

    private fun publish() {
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title.ifBlank { "Prime Video" }).build())
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND or
                    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
    }

    // First DRM probe of this car screen: saved for the phone, and a toast when the car can't show the video.
    private fun onDrm(json: String) {
        prefs(carContext).edit().putString(DRM_RESULT, json).apply()
        if (drmToldOnce) return
        drmToldOnce = true
        when (parseDrm(json)) {
            Drm.NONE -> CarToast.makeText(carContext, R.string.drm_missing, CarToast.LENGTH_LONG).show()
            Drm.HARDWARE_ONLY -> CarToast.makeText(carContext, R.string.drm_hw_only, CarToast.LENGTH_LONG).show()
            else -> {}
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        val size = listOf(container.width, container.height, container.dpi)
        if (display != null && size == displaySize) {
            display?.surface = surface
            return
        }
        teardown()
        val vd = carContext.getSystemService(DisplayManager::class.java)
            .createVirtualDisplay("prime", container.width, container.height, container.dpi, surface, 0)
        display = vd
        displaySize = size
        presentation = Presentation(carContext, vd.display, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            val frame = FrameLayout(context)
            val wv = WebView(context)
            setUpPrimeWebView(wv)
            wv.addJavascriptInterface(object {
                @JavascriptInterface
                fun state(p: Boolean, t: String) = carContext.mainExecutor.execute { setState(p, t) }

                @JavascriptInterface
                fun drm(json: String) = carContext.mainExecutor.execute { onDrm(json) }
            }, "pva")
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, u: String?) {
                    view.evaluateJavascript(STATE_JS, null)
                    view.evaluateJavascript(DRM_PROBE_JS, null)
                    CookieManager.getInstance().flush()
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame || !isSignIn(request.url.toString())) return false
                    if (screenManager.top !is SignInScreen) screenManager.push(SignInScreen(carContext))
                    return true
                }

                override fun doUpdateVisitedHistory(view: WebView, u: String?, isReload: Boolean) {
                    if (u != null) url = u
                }
            }
            wv.webChromeClient = object : WebChromeClient() {
                private var custom: View? = null

                override fun onPermissionRequest(request: PermissionRequest) = answerPermission(request)

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    custom = view
                    frame.addView(view, 1, FrameLayout.LayoutParams(-1, -1)) // over the page, under the cover
                }

                override fun onHideCustomView() {
                    custom?.let(frame::removeView)
                    custom = null
                }
            }
            wv.loadUrl(url)
            webView = wv
            root = frame
            frame.addView(wv, FrameLayout.LayoutParams(-1, -1))
            frame.addView(coverView(frame).also { cover = it }, FrameLayout.LayoutParams(-1, -1))
            updateCover()
            setContentView(frame)
            show()
        }
    }

    // Black screen over the video while driving without Passenger screen mode; audio keeps playing. Swallows taps.
    private fun coverView(frame: FrameLayout) = LinearLayout(frame.context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(android.graphics.Color.BLACK)
        isClickable = true
        visibility = View.GONE
        addView(TextView(context).apply {
            setText(R.string.audio_only_moving)
            setTextColor(android.graphics.Color.WHITE)
            textSize = 24f
            gravity = Gravity.CENTER
        })
        addView(TextView(context).apply {
            setText(R.string.audio_only_hint)
            setTextColor(0xB3FFFFFF.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(32, 16, 32, 0)
        })
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        display?.surface = null
    }

    private fun teardown() {
        webView?.destroy()
        presentation?.dismiss()
        display?.release()
        webView = null
        root = null
        cover = null
        presentation = null
        display = null
        displaySize = null
    }

    // Double tap (the host's onScale with factor 2): 10 s back on the left half, forward on the right.
    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (scaleFactor != 2f || cover?.visibility == View.VISIBLE) return
        js(seekJs(doubleTapSkip(focusX, displaySize?.get(0) ?: return)))
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (cover?.visibility == View.VISIBLE) return
        webView?.scrollBy(distanceX.toInt(), distanceY.toInt())
    }

    // Car API 5+: a tap goes to the page as a touch (the cover, when up, swallows it).
    override fun onClick(x: Float, y: Float) {
        val target = root ?: return
        val t = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val e = MotionEvent.obtain(t, t, action, x, y, 0)
            target.dispatchTouchEvent(e)
            e.recycle()
        }
    }
}
