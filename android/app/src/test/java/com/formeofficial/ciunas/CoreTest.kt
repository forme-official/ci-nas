package com.formeofficial.ciunas

import android.app.usage.UsageEvents.Event
import com.formeofficial.ciunas.core.ActivityStats
import com.formeofficial.ciunas.core.Block
import com.formeofficial.ciunas.core.BoughtUnblocks
import com.formeofficial.ciunas.core.EmergencyUnblocks
import com.formeofficial.ciunas.core.Foreground
import com.formeofficial.ciunas.core.NewEvents
import com.formeofficial.ciunas.core.PairedTag
import com.formeofficial.ciunas.core.PairedTags
import com.formeofficial.ciunas.core.ScheduleTimes
import com.formeofficial.ciunas.core.Session
import com.formeofficial.ciunas.core.Sessions
import com.formeofficial.ciunas.core.ShieldMessages
import com.formeofficial.ciunas.core.StampCard
import com.formeofficial.ciunas.core.StampCards
import com.formeofficial.ciunas.core.StampCatalog
import com.formeofficial.ciunas.core.TimeCounter
import com.formeofficial.ciunas.ui.comparison
import com.formeofficial.ciunas.ui.daysText
import com.formeofficial.ciunas.ui.durationText
import com.formeofficial.ciunas.ui.spacedDuration
import com.formeofficial.ciunas.widget.StampWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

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

    @Test fun aPermissionQuestionBelongsToTheAppAsking() {
        val foreground = Foreground()
        val question = "com.android.permissioncontroller.permission.ui.GrantPermissionsActivity"
        foreground.apply(Event.ACTIVITY_RESUMED, "chat", "Main")
        foreground.apply(Event.ACTIVITY_PAUSED, "chat", "Main")
        foreground.apply(Event.ACTIVITY_RESUMED, "permissions", question)
        assertEquals("chat", foreground.app)
        foreground.apply(Event.ACTIVITY_PAUSED, "permissions", question)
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

    // Blocks

    private val minute = 60_000L
    private val hour = 60 * minute

    @Test fun aTimerEndsTheBlock() {
        val block = Block(startedAt = 1_000, endsAt = 1_000 + hour)
        assertEquals(block, block.at(hour))
        assertFalse(block.at(1_000 + hour).isOn)
        // Without one, it never ends by itself.
        assertTrue(Block(startedAt = 1_000).at(Long.MAX_VALUE).isOn)
    }

    @Test fun blockingComesBackAfterABreak() {
        val block = Block(startedAt = 1_000, breakEndsAt = 5_000)
        assertTrue(block.isOnBreak(4_999) && block.isOn)
        assertEquals(Block(startedAt = 1_000), block.at(5_000))
        // A timer that runs out during a break ends the block.
        assertFalse(block.copy(endsAt = 3_000).at(3_000).isOn)
    }

    @Test fun aScheduleNeverShortensABlock() {
        assertEquals(Block(100, endsAt = 900, scheduleEndsAt = 900), Block().withSchedule(900, 100))
        assertEquals(900, Block(50, endsAt = 400).withSchedule(900, 100).endsAt)
        assertEquals(2_000, Block(50, endsAt = 2_000).withSchedule(900, 100).endsAt)
        // Started with no timer: still only the Ciúnas stops it.
        assertEquals(0, Block(50).withSchedule(900, 100).endsAt)
    }

    // Schedule

    private val dublin = ZoneId.of("Europe/Dublin")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(dublin).toInstant().toEpochMilli()

    @Test fun scheduleOverMidnight() {
        // Weeknights, 22:30 to 07:00. 8 January 2027 is a Friday.
        val times = ScheduleTimes(days = (1..5).toSet())
        assertEquals(8 * 60 + 30, times.length)
        val friday = at("2027-01-08T22:30") to at("2027-01-09T07:00")
        assertNull(times.window(at("2027-01-08T22:29"), dublin))
        assertEquals(friday, times.window(at("2027-01-08T22:30"), dublin))
        assertEquals(friday, times.window(at("2027-01-09T06:59"), dublin))
        assertNull(times.window(at("2027-01-09T07:00"), dublin))
        assertNull(times.window(at("2027-01-09T23:00"), dublin))
        assertEquals(at("2027-01-11T22:30"), times.nextStart(at("2027-01-08T22:30"), dublin))
    }

    @Test fun scheduleInOneDay() {
        val times = ScheduleTimes(start = 9 * 60, end = 17 * 60, days = setOf(1))
        assertEquals(at("2027-01-11T09:00"), times.nextStart(at("2027-01-08T12:00"), dublin))
        assertEquals(at("2027-01-18T09:00"), times.nextStart(at("2027-01-11T09:00"), dublin))
        assertEquals(at("2027-01-11T17:00"), times.window(at("2027-01-11T12:00"), dublin)!!.second)
    }

    @Test fun scheduleHasToMakeSense() {
        assertTrue(ScheduleTimes().isValid)
        assertFalse(ScheduleTimes(days = emptySet()).isValid)
        assertFalse(ScheduleTimes(start = 600, end = 614).isValid)
        assertFalse(ScheduleTimes(start = 600, end = 600).isValid)
        assertEquals("weekdays", daysText((1..5).toSet()))
        assertEquals("Mon, Wed", daysText(setOf(3, 1)))
    }

    // Activity

    @Test fun activityNumbers() {
        val now = at("2027-01-08T12:00")
        val sessions = listOf(
            Session(at("2026-12-31T23:00"), at("2027-01-01T01:00")),
            Session(at("2027-01-07T23:30"), at("2027-01-08T00:30")),
        )
        val stats = ActivityStats(sessions, at("2027-01-08T11:15"), now, dublin)
        assertEquals(30 * minute + 45 * minute, stats.blockedToday)
        assertEquals(hour + hour + 45 * minute, stats.timeThisMonth)
        assertEquals(2, stats.sessionsLast7Days)
        assertEquals(hour, stats.longestLast7Days)
        assertEquals(28, stats.days.size)
        assertEquals(LocalDate.of(2026, 12, 14), stats.days.first().date)
        assertEquals(LocalDate.of(2027, 1, 8), stats.days.single { it.isToday }.date)
        assertEquals(2, stats.days.count { it.isFuture })
        assertTrue(stats.recent.first().isRunning)
        assertEquals(sessions, Sessions.decode(Sessions.encode(sessions)))
    }

    @Test fun oldSessionsAreDropped() {
        val old = Session(0, hour)
        val new = Session(90 * 24 * hour, 90 * 24 * hour + minute)
        assertEquals(listOf(new), Sessions.add(listOf(old), new))
    }

    @Test fun comparisons() {
        assertNull(comparison(30 * minute, january))
        // Which two are shown changes each day.
        val lines = (0L..5L).map { comparison(14 * hour, january.plusDays(it)) }
        assertEquals(6, lines.toSet().size)
        assertTrue("That's 7 films, or 2 books." in lines)
        assertEquals("1 h 10 m", spacedDuration(70 * minute))
    }

    // Stamps

    private val files = File("../../Ciunas/Resources")
    private val catalog = StampCatalog(File(files, "stamps.json").readText(), File(files, "reward-codes.json").readText())

    @Test fun everyStampHasAPictureAndWords() {
        for (month in 1..12) {
            val order = catalog.order("2027-%02d".format(month))
            assertEquals("month $month", 20, order.toSet().size)
            assertEquals(order, catalog.order("2027-%02d".format(month)))
            order.forEach {
                assertTrue(it, catalog.about.containsKey(it))
                assertTrue(it, File("src/main/res/drawable/stamp_${it.replace("-", "_")}.xml").exists())
            }
        }
        assertEquals("Sligo", catalog.county("2027-01"))
    }

    @Test fun twentyDaysFillACardAndGiveACode() {
        var cards = emptyList<StampCard>()
        for (day in 1..20) {
            val today = LocalDate.of(2027, 1, day)
            val card = StampCards.current(cards, today)
            assertFalse(StampCards.canStamp(card, hour - 1, today))
            assertTrue(StampCards.canStamp(card, hour, today))
            cards = StampCards.stamp(cards, catalog, today)
            assertFalse(StampCards.canStamp(StampCards.current(cards, today), 5 * hour, today))
        }
        val card = cards.single()
        assertTrue(card.isFull)
        assertEquals(20, card.stamps.map { it.art }.toSet().size)
        assertEquals("CIUNAS-JAN27", card.code)
        assertFalse(StampCards.canStamp(card, hour, LocalDate.of(2027, 1, 21)))
        assertEquals(cards, StampCards.decode(StampCards.encode(cards)))
        // February starts a new card.
        assertEquals(0, StampCards.current(cards, LocalDate.of(2027, 2, 1)).stamps.size)
        assertEquals(cards, StampCards.past(cards, LocalDate.of(2027, 2, 1)))
    }

    @Test fun widgetNotes() {
        val card = StampCard("2027-01")
        assertEquals("Today: 25 min to your next stamp", StampWidget.note(card, 35 * minute, false))
        assertEquals("Today: 1 min to your next stamp", StampWidget.note(card, hour - 1, false))
        assertEquals("Your stamp is ready. Tap to stamp it", StampWidget.note(card, hour, false))
        assertEquals("Today's stamp is done", StampWidget.note(card, hour, true))
    }

    // Reminders

    @Test fun addsUpTimeOnTheChosenApps() {
        val counter = TimeCounter(setOf("chat", "video"), from = 0)
        // Open since before the count began.
        counter.apply(Event.ACTIVITY_PAUSED, "chat", "Main", 100)
        counter.apply(Event.ACTIVITY_RESUMED, "mail", "Main", 100)
        counter.apply(Event.ACTIVITY_PAUSED, "mail", "Main", 500)
        // Moving between two screens, and straight into another chosen app, counts once.
        counter.apply(Event.ACTIVITY_RESUMED, "chat", "Main", 1_000)
        counter.apply(Event.ACTIVITY_RESUMED, "chat", "Photo", 1_200)
        counter.apply(Event.ACTIVITY_PAUSED, "chat", "Main", 1_210)
        counter.apply(Event.ACTIVITY_RESUMED, "video", "Main", 1_400)
        counter.apply(Event.ACTIVITY_PAUSED, "chat", "Photo", 1_410)
        assertEquals(100L + 600, counter.total(1_600))
        counter.apply(Event.ACTIVITY_PAUSED, "video", "Main", 2_000)
        assertEquals(100L + 1_000, counter.total(9_000))
    }

    @Test fun readingTheSameEventsAgainChangesNothing() {
        val foreground = Foreground()
        repeat(2) {
            foreground.apply(Event.ACTIVITY_RESUMED, "chat", "Main")
            foreground.apply(Event.ACTIVITY_PAUSED, "chat", "Main")
            foreground.apply(Event.ACTIVITY_RESUMED, "home", "Main")
            assertEquals("home", foreground.app)
        }
    }

    @Test fun eachEventCountsOnce() {
        val new = NewEvents()
        assertEquals(listOf("a", "b"), new.of(listOf("a", "b")) { it })
        assertEquals(listOf("c"), new.of(listOf("b", "c")) { it })
        assertEquals(emptyList<String>(), new.of(listOf("b", "c")) { it })
    }

    @Test fun noticesAnAppBeingDeleted() {
        val foreground = Foreground()
        foreground.apply(Event.ACTIVITY_RESUMED, "com.android.packageinstaller", "com.android.packageinstaller.UninstallerActivity")
        assertTrue(foreground.isDeletingApp)
        foreground.apply(Event.ACTIVITY_RESUMED, "com.android.packageinstaller", "com.android.packageinstaller.InstallStart")
        assertFalse(foreground.isDeletingApp)
    }

    // Bought unblocks

    @Test fun aPurchaseCountsOnce() {
        val one = BoughtUnblocks(0, emptyList()).add("a", 1)
        assertEquals(1, one.left)
        assertEquals(one, one.add("a", 1))
        assertEquals(0, one.useOne()!!.left)
        assertNull(one.useOne()!!.useOne())
        assertEquals(0, one.useOne()!!.add("a", 1).left)
    }
}
