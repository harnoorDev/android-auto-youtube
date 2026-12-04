package dev.begati.youtubeauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hand-off at the shared timestamp, and the car queue fed by "Add to car queue". */
class HandoffQueueTest {
    private val v = "dQw4w9WgXcQ"

    @Test
    fun `HAND-01 start time formats`() {
        assertEquals(90, startSeconds("https://youtu.be/$v?si=abc&t=90"))
        assertEquals(90, startSeconds("https://youtu.be/$v?t=90s"))
        assertEquals(90, startSeconds("https://www.youtube.com/watch?v=$v&t=1m30s"))
        assertEquals(3723, startSeconds("https://www.youtube.com/watch?v=$v&t=1h2m3s"))
        assertEquals(42, startSeconds("https://www.youtube.com/watch?v=$v&start=42"))
    }

    @Test
    fun `HAND-02 no, zero or bad start time is none`() {
        assertNull(startSeconds("https://youtu.be/$v?si=abc"))
        assertNull(startSeconds("https://youtu.be/$v?t=0"))
        assertNull(startSeconds("https://youtu.be/$v?t=ms"))
    }

    @Test
    fun `HAND-03 shared text keeps the start time and the car opens there`() {
        val id = sharedMediaId("Watch this https://youtu.be/$v?si=xyz&t=754")
        assertEquals("$v~754", id)
        assertEquals("https://m.youtube.com/watch?v=$v&t=754s", watchUrl(id!!))
        assertEquals(v, sharedMediaId("https://youtu.be/$v?si=xyz"))
        assertNull(sharedMediaId("no link here"))
    }

    @Test
    fun `HAND-04 playlist ids still work, with or without a start`() {
        assertEquals("https://m.youtube.com/watch?v=$v&list=WL", watchUrl("$v@WL"))
        assertEquals("https://m.youtube.com/watch?v=$v&list=WL&t=5s", watchUrl("$v@WL~5"))
        assertEquals("https://m.youtube.com/watch?v=$v", watchUrl("$v~0"))
    }

    @Test
    fun `QUEUE-01 adds in order, pops first, clears`() {
        val prefs = MemoryPrefs()
        assertNull(queuePop(prefs))
        queueAdd(prefs, "a"); queueAdd(prefs, "b~10"); queueAdd(prefs, "b~10")
        assertEquals(listOf("a", "b~10"), queue(prefs))
        assertEquals("a", queuePop(prefs))
        assertEquals(1, queueSize(prefs))
        queueClear(prefs)
        assertEquals(0, queueSize(prefs))
    }

    @Test
    fun `QUEUE-02 keeps the newest QUEUE_MAX`() {
        val prefs = MemoryPrefs()
        repeat(QUEUE_MAX + 5) { queueAdd(prefs, "v$it") }
        assertEquals(QUEUE_MAX, queueSize(prefs))
        assertEquals("v5", queue(prefs).first())
    }

    @Test
    fun `QUEUE-03 plays next only at the real end, once, with something queued`() {
        val url = "https://m.youtube.com/watch?v=$v"
        assertTrue(queueNextDue(true, url, sent = false, queued = true, playerVideo = v))
        assertFalse(queueNextDue(true, url, sent = true, queued = true, playerVideo = v))
        assertFalse(queueNextDue(true, url, sent = false, queued = false, playerVideo = v))
        assertFalse(queueNextDue(false, url, sent = false, queued = true, playerVideo = v))
        assertFalse(queueNextDue(true, url, sent = false, queued = true, playerVideo = "adVideo123"))
    }
}
