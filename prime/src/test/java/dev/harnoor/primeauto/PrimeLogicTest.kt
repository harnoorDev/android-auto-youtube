package dev.harnoor.primeauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrimeLogicTest {
    @Test fun `video is covered only while moving with passenger mode off`() {
        assertTrue(coverShown(moving = true, passengerMode = false))
        assertFalse(coverShown(moving = true, passengerMode = true))
        assertFalse(coverShown(moving = false, passengerMode = false))
        assertFalse(coverShown(moving = false, passengerMode = true))
    }

    @Test fun `passenger mode asks once, only when turned on`() {
        assertTrue(needsConfirmation(turningOn = true, confirmedBefore = false))
        assertFalse(needsConfirmation(turningOn = true, confirmedBefore = true))
        assertFalse(needsConfirmation(turningOn = false, confirmedBefore = false))
    }

    @Test fun `desktop user agent keeps the WebView's Chrome major version`() {
        val webView = "Mozilla/5.0 (Linux; Android 14; Pixel 7 Build/UQ1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/138.0.7204.63 Mobile Safari/537.36"
        val ua = desktopUserAgent(webView)
        assertTrue(ua.contains("Windows NT 10.0; Win64; x64"))
        assertTrue(ua.contains("Chrome/138.0.0.0"))
        assertFalse(ua.contains("Android") || ua.contains("Mobile") || ua.contains("wv"))
        assertTrue(desktopUserAgent("garbage").contains("Chrome/"))
    }

    @Test fun `widevine is granted to Amazon hosts only`() {
        assertTrue(isAmazonHost("www.primevideo.com"))
        assertTrue(isAmazonHost("www.amazon.co.uk"))
        assertTrue(isAmazonHost("amazon.com"))
        assertFalse(isAmazonHost("primevideo.com.evil.example"))
        assertFalse(isAmazonHost("notamazon.com"))
        assertFalse(isAmazonHost(null))
    }

    @Test fun `sign-in pages are recognized`() {
        assertTrue(isSignIn("https://www.amazon.com/ap/signin?openid.return_to=x"))
        assertTrue(isSignIn("https://www.amazon.co.uk/ap/mfa?x=1"))
        assertTrue(isSignIn("https://www.primevideo.com/auth/signin"))
        assertFalse(isSignIn("https://www.primevideo.com/detail/0ABC"))
        assertFalse(isSignIn("https://www.amazon.com/gp/video/storefront"))
    }

    @Test fun `drm probe result reads software, hardware-only and none`() {
        assertEquals(Drm.SOFTWARE, parseDrm("""{"SW_SECURE_CRYPTO":1,"SW_SECURE_DECODE":1,"HW_SECURE_DECODE":1,"HW_SECURE_ALL":1}"""))
        assertEquals(Drm.HARDWARE_ONLY, parseDrm("""{"SW_SECURE_CRYPTO":0,"SW_SECURE_DECODE":0,"HW_SECURE_DECODE":0,"HW_SECURE_ALL":1}"""))
        assertEquals(Drm.NONE, parseDrm("""{"SW_SECURE_CRYPTO":0,"SW_SECURE_DECODE":0,"HW_SECURE_DECODE":0,"HW_SECURE_ALL":0}"""))
        assertNull(parseDrm(null))
        assertNull(parseDrm("not json"))
    }

    @Test fun `double tap skips back on the left half and forward on the right`() {
        assertEquals(-10, doubleTapSkip(100f, 800))
        assertEquals(10, doubleTapSkip(500f, 800))
    }

    @Test fun `moving needs over 2 m per s and stops under half`() {
        assertFalse(movingAfter(false, 1.5f))
        assertTrue(movingAfter(false, 3f))
        assertTrue(movingAfter(true, 1f))
        assertFalse(movingAfter(true, 0.2f))
    }
}
