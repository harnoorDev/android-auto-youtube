package dev.harnoor.primeauto

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * Prime Video on the phone, set up exactly like the car's WebView: the Amazon sign-in happens here (the cookies are
 * the car's too), and playing a title here shows whether this phone's WebView can play Prime Video at all.
 */
class BrowseActivity : Activity() {
    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val frame = FrameLayout(this)
        val wv = WebView(this)
        setUpPrimeWebView(wv)
        wv.addJavascriptInterface(object {
            @JavascriptInterface
            fun drm(json: String) = prefs(this@BrowseActivity).edit().putString(DRM_RESULT, json).apply()

            @JavascriptInterface
            fun state(p: Boolean, t: String) {}
        }, "pva")
        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                view.evaluateJavascript(DRM_PROBE_JS, null)
                CookieManager.getInstance().flush()
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            private var custom: View? = null

            override fun onPermissionRequest(request: PermissionRequest) = answerPermission(request)

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                custom = view
                frame.addView(view, FrameLayout.LayoutParams(-1, -1))
            }

            override fun onHideCustomView() {
                custom?.let(frame::removeView)
                custom = null
            }
        }
        frame.addView(wv, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        web = wv
        if (savedInstanceState == null) wv.loadUrl(HOME_URL) else wv.restoreState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web?.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    @Deprecated("Activity back handling; fine for this minSdk")
    override fun onBackPressed() {
        val wv = web
        if (wv != null && wv.canGoBack()) wv.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }
}
