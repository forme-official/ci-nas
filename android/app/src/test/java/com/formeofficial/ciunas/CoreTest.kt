package com.formeofficial.ciunas

import android.app.usage.UsageEvents.Event
import com.formeofficial.ciunas.core.EmergencyUnblocks
import com.formeofficial.ciunas.core.Foreground
import com.formeofficial.ciunas.core.PairedTag
import com.formeofficial.ciunas.core.PairedTags
import com.formeofficial.ciunas.core.ShieldMessages
import com.formeofficial.ciunas.ui.durationText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoreTest {
    private val january = LocalDate.of(2027, 1, 20)

    private fun use(times: Int, day: LocalDate): EmergencyUnblocks? =
        (1..times).fold(EmergencyUnblocks("", 0) as EmergencyUnblocks?) { count, _ -> count?.useOne(day) }

    @Test fun threeUnblocksThenNone() {
        assertEquals(3, EmergencyUnblocks("", 0).remaining(january))
        assertEquals(1, use(2, january)!!.remaining(january))
        assertEquals(0, use(3, january)!!.remaining(january))
        assertNull(use(4, january))
    }

    @Test fun unblocksRefillNextMonth() {
        assertEquals(3, use(3, january)!!.remaining(LocalDate.of(2027, 2, 1)))
        assertEquals(3, use(3, LocalDate.of(2026, 12, 31))!!.remaining(LocalDate.of(2027, 1, 1)))
    }

    @Test fun movingTheClockBackDoesNotRefill() {
        assertEquals(0, use(3, january)!!.remaining(LocalDate.of(2026, 12, 1)))
    }

    @Test fun refillDate() {
        assertEquals("1 February", EmergencyUnblocks.nextRefillText(january))
        assertEquals("1 January", EmergencyUnblocks.nextRefillText(LocalDate.of(2026, 12, 31)))
    }

    @Test fun tagsAreSavedAndNamed() {
        val tags = listOf(PairedTag("04A1", "Ciúnas 1"), PairedTag("04B2", "Car \"blue\""))
        assertEquals(tags, PairedTags.decode(PairedTags.encode(tags)))
        assertEquals(emptyList<PairedTag>(), PairedTags.decode(null))
        assertEquals("Ciúnas 1", PairedTags.nextName(emptyList()))
        assertEquals("Ciúnas 2", PairedTags.nextName(tags))
    }

    @Test fun changingIdsAreRefused() {
        assertEquals("04A1FF0000BEEF", PairedTags.idOf(byteArrayOf(4, 0xA1.toByte(), 0xFF.toByte(), 0, 0, 0xBE.toByte(), 0xEF.toByte())))
        assertNull(PairedTags.idOf(byteArrayOf(8, 1, 2, 3)))
        assertNull(PairedTags.idOf(byteArrayOf()))
    }

    @Test fun followsTheOpenApp() {
        val foreground = Foreground()
        assertNull(foreground.app)
        foreground.apply(Event.ACTIVITY_RESUMED, "chat", "Main")
        assertEquals("chat", foreground.app)
        // Moving between two screens of one app: the old one may report closing last.
        foreground.apply(Event.ACTIVITY_RESUMED, "chat", "Video")
        foreground.apply(Event.ACTIVITY_PAUSED, "chat", "Main")
        assertEquals("chat", foreground.app)
        foreground.apply(Event.ACTIVITY_PAUSED, "chat", "Video")
        assertNull(foreground.app)
    }

    @Test fun forgetsTheOpenAppOnRestart() {
        val foreground = Foreground()
        foreground.apply(Event.ACTIVITY_RESUMED, "chat", "Main")
        foreground.apply(Event.DEVICE_STARTUP, "android", null)
        assertNull(foreground.app)
    }

    @Test fun messagesNeverRepeatAndNightOnesStayAtNight() {
        val night = "Go to sleep. It'll keep."
        assertTrue(night in ShieldMessages.pool(23) && night in ShieldMessages.pool(5))
        assertTrue(night !in ShieldMessages.pool(6) && night !in ShieldMessages.pool(21))
        repeat(200) { assertNotEquals(ShieldMessages.next(12), ShieldMessages.next(12)) }
    }

    @Test fun durations() {
        assertEquals("0m", durationText(-5))
        assertEquals("35m", durationText(35 * 60_000L))
        assertEquals("2h", durationText(120 * 60_000L))
        assertEquals("1h 24m", durationText(84 * 60_000L))
    }
}
