package dev.harnoor.primeauto

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * Phone screen: sign in to Amazon (cookies are shared with the car), Passenger screen mode, and the DRM check result.
 */
class PhoneActivity : Activity() {
    private lateinit var drmText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.app_name)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        list.addView(Button(this).apply {
            text = "Sign in / browse Prime Video on the phone"
            setOnClickListener { startActivity(Intent(this@PhoneActivity, BrowseActivity::class.java)) }
        })
        list.addView(text("Sign in here once; the car uses the same Amazon login. You can also play a title here " +
            "to check that Prime Video plays in this app at all."))

        drmText = text("")
        list.addView(drmText)

        val p = prefs(this)
        list.addView(Switch(this).apply {
            text = "Passenger screen mode"
            textSize = 18f
            setPadding(0, pad, 0, 0)
            isChecked = p.getBoolean(PASSENGER, false)
            setOnCheckedChangeListener { sw, on ->
                if (!needsConfirmation(on, p.getBoolean(PASSENGER_CONFIRMED, false))) {
                    p.edit().putBoolean(PASSENGER, on).apply()
                    return@setOnCheckedChangeListener
                }
                AlertDialog.Builder(this@PhoneActivity)
                    .setTitle("Passenger screen mode")
                    .setMessage("Video will keep playing while the car is moving. Only turn this on if the car " +
                        "screen is on the passenger side and can't be seen from the driver's seat.")
                    .setPositiveButton("It can't be seen by the driver") { _, _ ->
                        p.edit().putBoolean(PASSENGER, true).putBoolean(PASSENGER_CONFIRMED, true).apply()
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ -> sw.isChecked = false }
                    .setOnCancelListener { sw.isChecked = false }
                    .show()
            }
        })
        list.addView(text("Off: while the car moves, the car screen covers the video and only the sound plays " +
            "(speed from the phone's GPS). On: video keeps playing."))

        setContentView(ScrollView(this).apply { addView(list) })

        // GPS speed for parked-only video.
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        drmText.text = drmMessage(parseDrm(prefs(this).getString(DRM_RESULT, null)))
    }

    private fun text(s: String) = TextView(this).apply {
        text = s
        textSize = 15f
        gravity = Gravity.START
        setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, 0)
    }
}

internal fun drmMessage(drm: Drm?) = "DRM check: " + when (drm) {
    null -> "not run yet (opens with the first Prime Video page)"
    Drm.SOFTWARE -> "software Widevine available. This is the level that can show video on the car screen."
    Drm.HARDWARE_ONLY -> "only hardware Widevine. Video may play on the phone but stay black on the car screen."
    Drm.NONE -> "no Widevine in this phone's WebView. Prime Video can't play in this app."
}
