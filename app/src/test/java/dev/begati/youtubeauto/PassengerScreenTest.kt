package dev.begati.youtubeauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Passenger screen mode: video plays while moving only on a screen confirmed out of the driver's view. */
class PassengerScreenTest {
    @Test
    fun `PAS-01 parked-only by default, passenger mode off`() {
        val prefs = MemoryPrefs()
        assertTrue(flag(prefs, "audioWhileMoving"))
        assertFalse(flag(prefs, "passengerScreen"))
    }

    @Test
    fun `PAS-02 moving covers the video by default`() {
        assertTrue(audioCoverOn(moving = true, audioWhileMoving = true, passengerScreen = false))
        assertFalse(audioCoverOn(moving = false, audioWhileMoving = true, passengerScreen = false))
    }

    @Test
    fun `PAS-03 passenger screen keeps the video while moving`() {
        assertFalse(audioCoverOn(moving = true, audioWhileMoving = true, passengerScreen = true))
        assertFalse(needsSpeed(audioWhileMoving = true, passengerScreen = true))
    }

    @Test
    fun `PAS-04 GPS only when the cover can show`() {
        assertTrue(needsSpeed(audioWhileMoving = true, passengerScreen = false))
        assertFalse(needsSpeed(audioWhileMoving = false, passengerScreen = false))
    }

    @Test
    fun `PAS-05 passenger mode is first in the car settings and in the phone settings`() {
        assertEquals("passengerScreen", CAR_SETTINGS.first().first)
        assertEquals(1, PHONE_GROUPS.flatMap { it.second }.count { it == "passengerScreen" })
    }

    @Test
    fun `PAS-06 first turn-on needs confirmation, then never again`() {
        val prefs = MemoryPrefs()
        assertTrue(passengerNeedsConfirm(prefs, on = true))
        assertFalse(passengerNeedsConfirm(prefs, on = false))
        confirmPassenger(prefs)
        assertTrue(flag(prefs, "passengerScreen"))
        assertFalse(passengerNeedsConfirm(prefs, on = true))
    }
}
