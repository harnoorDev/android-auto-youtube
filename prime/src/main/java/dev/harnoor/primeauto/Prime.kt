package dev.harnoor.primeauto

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

// Amazon picks the region from the account and redirects (amazon.com/gp/video, primevideo.com/region/...).
internal const val HOME_URL = "https://www.primevideo.com/"

internal fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("prime", Context.MODE_PRIVATE)

// Passenger screen mode: video keeps playing while the car moves. Off by default; turning it on the first time asks
// for a one-time confirmation that the screen can't be seen from the driver's seat (PhoneActivity).
internal const val PASSENGER = "passengerMode"
internal const val PASSENGER_CONFIRMED = "passengerConfirmed"

// Last DRM probe result from a page (see DRM_PROBE_JS), shown on the phone.
internal const val DRM_RESULT = "drmResult"

/** Whether the car screen hides the video (audio keeps playing): moving, and Passenger screen mode off. */
internal fun coverShown(moving: Boolean, passengerMode: Boolean) = moving && !passengerMode

/** Whether turning Passenger screen mode on still needs the one-time confirmation. */
internal fun needsConfirmation(turningOn: Boolean, confirmedBefore: Boolean) = turningOn && !confirmedBefore

/**
 * Desktop Chrome on Windows with the WebView's own Chrome version (from [webViewUa]). Amazon sends Android browsers
 * to the Play Store instead of its web player, and the desktop player asks for software Widevine (L3), the level
 * that can draw on the car's virtual display.
 */
internal fun desktopUserAgent(webViewUa: String): String {
    val version = Regex("Chrome/([0-9.]+)").find(webViewUa)?.groupValues?.get(1)?.substringBefore('.') ?: "131"
    return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version.0.0.0 Safari/537.36"
}

/** Hosts that may use protected media (Widevine): Amazon's own, nothing else. */
internal fun isAmazonHost(host: String?): Boolean {
    val h = host?.lowercase() ?: return false
    return listOf("primevideo.com", "amazon.com", "amazon.co.uk", "amazon.de", "amazon.ca", "amazon.in", "amazon.co.jp",
        "amazon.com.au", "amazon.fr", "amazon.it", "amazon.es", "amazon.com.br", "amazon.com.mx", "amazon.nl")
        .any { h == it || h.endsWith(".$it") }
}

/** Amazon's sign-in pages: the car can't type, so it points to the phone instead. */
internal fun isSignIn(url: String) =
    Regex("^https://[^/]*(amazon\\.[a-z.]+|primevideo\\.com)/(ap/(signin|register|mfa|cvf)|auth)").containsMatchIn(url)

enum class Drm { NONE, HARDWARE_ONLY, SOFTWARE }

/**
 * Probe result from DRM_PROBE_JS: `{"SW_SECURE_CRYPTO":1,"SW_SECURE_DECODE":1,"HW_SECURE_ALL":0}`.
 * Software robustness is what the car needs: WebView then decodes into an ordinary texture. Hardware-only Widevine
 * (L1) goes to a secure overlay, which a non-secure virtual display shows as black.
 */
internal fun parseDrm(json: String?): Drm? {
    val o = runCatching { JSONObject(json ?: return null) }.getOrNull() ?: return null
    val sw = o.optInt("SW_SECURE_CRYPTO") == 1 || o.optInt("SW_SECURE_DECODE") == 1
    val hw = o.optInt("HW_SECURE_ALL") == 1 || o.optInt("HW_SECURE_DECODE") == 1
    return when {
        sw -> Drm.SOFTWARE
        hw -> Drm.HARDWARE_ONLY
        else -> Drm.NONE
    }
}

/** Seconds a double tap at [x] skips on a page [width] wide: back on the left half, forward on the right. */
internal fun doubleTapSkip(x: Float, width: Int) = if (x < width / 2f) -10 else 10

/** Same WebView setup for the car and the phone, so the phone's sign-in and DRM check match what the car gets. */
@SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
internal fun setUpPrimeWebView(wv: WebView) {
    val s = wv.settings
    s.javaScriptEnabled = true
    s.domStorageEnabled = true
    s.mediaPlaybackRequiresUserGesture = false
    s.useWideViewPort = true
    s.loadWithOverviewMode = true
    s.builtInZoomControls = true
    s.displayZoomControls = false
    s.userAgentString = desktopUserAgent(WebSettings.getDefaultUserAgent(wv.context))
    // Client hints say Android even with a desktop UA string: make them agree with it.
    if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
        runCatching {
            WebSettingsCompat.setUserAgentMetadata(
                s,
                UserAgentMetadata.Builder()
                    .setPlatform("Windows")
                    .setPlatformVersion("15.0.0")
                    .setMobile(false)
                    .setArchitecture("x86")
                    .setBitness(64)
                    .setModel("")
                    .build(),
            )
        }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        WebViewCompat.addDocumentStartJavaScript(wv, DESKTOP_JS, setOf("*"))
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
}

/** Grants Widevine (protected media id) to Amazon's pages only; everything else is denied. */
internal fun answerPermission(request: PermissionRequest) {
    if (isAmazonHost(request.origin?.host) && PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources) {
        request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
    } else {
        request.deny()
    }
}

// navigator.platform still reads Linux under a desktop UA; Amazon's player checks it.
private const val DESKTOP_JS = """
try {
  Object.defineProperty(Navigator.prototype, 'platform', { get: () => 'Win32' });
} catch (e) {}
"""

/** Asks the page's Widevine for each robustness level and reports the result to `window.pva.drm(json)`. */
internal const val DRM_PROBE_JS = """
(async () => {
  const r = {};
  for (const rb of ['SW_SECURE_CRYPTO', 'SW_SECURE_DECODE', 'HW_SECURE_DECODE', 'HW_SECURE_ALL']) {
    try {
      await navigator.requestMediaKeySystemAccess('com.widevine.alpha', [{
        initDataTypes: ['cenc'],
        videoCapabilities: [{ contentType: 'video/mp4; codecs="avc1.4d401f"', robustness: rb }],
      }]);
      r[rb] = 1;
    } catch (e) { r[rb] = 0; }
  }
  window.pva && window.pva.drm(JSON.stringify(r));
})();
"""

/** Reports the page's main video to `window.pva.state(playing, title)` every second; installed once per page. */
internal const val STATE_JS = """
(() => {
  if (window.__pvaState) return;
  window.__pvaState = true;
  let last = '';
  const video = () => [...document.querySelectorAll('video')].sort((a, b) => b.clientWidth - a.clientWidth)[0];
  setInterval(() => {
    const v = video();
    const playing = !!v && !v.paused && !v.ended && v.readyState > 2;
    const title = (document.querySelector('.atvwebplayersdk-title-text') || {}).textContent || document.title || '';
    const key = playing + '|' + title;
    if (key !== last) { last = key; window.pva && window.pva.state(playing, title); }
  }, 1000);
})();
"""

internal const val PLAY_JS = "(()=>{const v=[...document.querySelectorAll('video')].sort((a,b)=>b.clientWidth-a.clientWidth)[0];v&&v.play()})()"
internal const val PAUSE_JS = "document.querySelectorAll('video').forEach(v=>v.pause())"

internal fun seekJs(seconds: Int) =
    "(()=>{const v=[...document.querySelectorAll('video')].sort((a,b)=>b.clientWidth-a.clientWidth)[0];if(v)v.currentTime=Math.max(0,v.currentTime+($seconds))})()"
