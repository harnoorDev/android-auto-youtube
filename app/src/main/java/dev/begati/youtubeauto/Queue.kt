package dev.begati.youtubeauto

import android.content.SharedPreferences

// Car queue (spec queue): media ids shared with "Add to car queue", played in order after the current video.
// Kept in the settings file so the phone and the car screen see the same list, one id per line.
private const val QUEUE = "queue"
internal const val QUEUE_MAX = 50

internal fun queue(prefs: SharedPreferences): List<String> =
    prefs.getString(QUEUE, null).orEmpty().split('\n').filter { it.isNotBlank() }

internal fun queueSize(prefs: SharedPreferences) = queue(prefs).size

/** Adds [mediaId] at the end; the same video twice in a row is kept once, and the oldest drop past [QUEUE_MAX]. */
internal fun queueAdd(prefs: SharedPreferences, mediaId: String) {
    val q = queue(prefs)
    if (q.lastOrNull() == mediaId) return
    prefs.edit().putString(QUEUE, (q + mediaId).takeLast(QUEUE_MAX).joinToString("\n")).apply()
}

/** Takes the first queued media id off the queue; null when it is empty. */
internal fun queuePop(prefs: SharedPreferences): String? {
    val q = queue(prefs)
    if (q.isEmpty()) return null
    prefs.edit().putString(QUEUE, q.drop(1).joinToString("\n")).apply()
    return q.first()
}

internal fun queueClear(prefs: SharedPreferences) = prefs.edit().remove(QUEUE).apply()

/**
 * Whether the car plays the queue's next video as a video [ended] on page [url]: once per end ([sent]), with something
 * queued, and only when the player's own video ([playerVideo]) is the URL's (during an ad the player holds the ad).
 */
internal fun queueNextDue(ended: Boolean, url: String, sent: Boolean, queued: Boolean, playerVideo: String) =
    ended && !sent && queued && playerVideo == videoIdFromUrl(url)
