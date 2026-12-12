package dev.harnoor.primeauto

import android.content.Context

// Same thresholds as YT Auto: moving above 2 m/s (7 km/h), stopped again below 0.5 m/s.
internal fun movingAfter(was: Boolean, mps: Float) = if (was) mps >= 0.5f else mps > 2f

/**
 * Whether the car is moving, from the phone's GPS ([onChange] runs when that flips). An aftermarket head unit gives
 * a sideloaded app no speed, so the phone's GPS it is. Without location access [start] does nothing.
 */
internal class SpeedWatch(private val ctx: Context, private val onChange: () -> Unit) {
    var moving = false
        private set
    private var lastFix: android.location.Location? = null
    private val listener = android.location.LocationListener { l ->
        val prev = lastFix
        lastFix = l
        val dt = prev?.let { (l.elapsedRealtimeNanos - it.elapsedRealtimeNanos) / 1e9f } ?: 0f
        val mps = if (l.hasSpeed()) l.speed else if (dt > 0) l.distanceTo(prev!!) / dt else return@LocationListener
        val m = movingAfter(moving, mps)
        if (m != moving) {
            moving = m
            onChange()
        }
    }

    fun start() {
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        runCatching {
            ctx.getSystemService(android.location.LocationManager::class.java).requestLocationUpdates(
                android.location.LocationManager.GPS_PROVIDER, 1000L, 0f, listener, android.os.Looper.getMainLooper(),
            )
        }
    }

    fun stop() {
        runCatching { ctx.getSystemService(android.location.LocationManager::class.java).removeUpdates(listener) }
        moving = false
    }
}
