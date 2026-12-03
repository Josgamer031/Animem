package com.example

import com.example.model.AnimeProvider
import com.example.model.AnimeSchedule
import com.example.model.ScheduleDay
import com.example.model.ScheduleItem
import com.example.notifications.ScheduleReleaseTimeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PremiereScheduleCalculatorTest {

    @Test
    fun parseReleaseTime_supports24hAnd12hFormats() {
        assertEquals(14 to 30, ScheduleReleaseTimeCalculator.parseReleaseTime("14:30"))
        assertEquals(9 to 5, ScheduleReleaseTimeCalculator.parseReleaseTime("09:05 hrs"))
        assertEquals(22 to 15, ScheduleReleaseTimeCalculator.parseReleaseTime("10:15 PM"))
        assertEquals(0 to 0, ScheduleReleaseTimeCalculator.parseReleaseTime("12:00 am"))
        assertEquals(12 to 45, ScheduleReleaseTimeCalculator.parseReleaseTime("12:45 p.m."))
        assertNull(ScheduleReleaseTimeCalculator.parseReleaseTime("En emisión"))
    }

    @Test
    fun computeNextReleaseMillis_schedulesSameDayFutureOrWrapsNextWeek() {
        val tz = TimeZone.getTimeZone("UTC")
        // Wednesday 2026-12-02 10:00:00 UTC
        val nowCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 2, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis

        // Same day later: Miércoles 15:30 -> same day 2026-12-02 15:30
        val sameDayLater = ScheduleReleaseTimeCalculator.computeNextReleaseMillis(
            dayKey = "miercoles",
            releaseTime = "15:30",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertNotNull(sameDayLater)
        val nonNullLater = requireNotNull(sameDayLater)
        val laterCal = Calendar.getInstance(tz).apply { timeInMillis = nonNullLater.first }
        assertEquals(Calendar.WEDNESDAY, laterCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(2, laterCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(15, laterCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, laterCal.get(Calendar.MINUTE))
        assertTrue(nonNullLater.second)

        // Same day already passed: Miércoles 08:00 -> next week 2026-12-09 08:00
        val sameDayPassed = ScheduleReleaseTimeCalculator.computeNextReleaseMillis(
            dayKey = "Miércoles",
            releaseTime = "08:00",
            nowMillis = nowMillis,
            timeZone = tz
        )
        assertNotNull(sameDayPassed)
        val nextWeekCal = Calendar.getInstance(tz).apply { timeInMillis = sameDayPassed!!.first }
        assertEquals(Calendar.WEDNESDAY, nextWeekCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, nextWeekCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, nextWeekCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextWeekCal.get(Calendar.MINUTE))
    }

    @Test
    fun findUpcomingPremieres_selectsTrackedAndFollowedAndOrdersEarliestFirst() {
        val tz = TimeZone.getTimeZone("UTC")
        // Wednesday 2026-12-02 10:00:00 UTC
        val nowMillis = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 2, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val schedule = AnimeSchedule(
            provider = AnimeProvider.JKANIME,
            days = listOf(
                ScheduleDay(
                    dayKey = "miercoles",
                    dayLabel = "Miércoles",
                    items = listOf(
                        ScheduleItem(
                            slug = "dandadan",
                            title = "Dandadan",
                            url = "https://jkanime.net/dandadan/",
                            releaseTime = "18:00",
                            provider = AnimeProvider.JKANIME
                        ),
                        ScheduleItem(
                            slug = "untracked-anime",
                            title = "Untracked",
                            url = "https://jkanime.net/untracked-anime/",
                            releaseTime = "12:00",
                            provider = AnimeProvider.JKANIME
                        )
                    )
                ),
                ScheduleDay(
                    dayKey = "viernes",
                    dayLabel = "Viernes",
                    items = listOf(
                        ScheduleItem(
                            slug = "frieren-2",
                            title = "Frieren 2",
                            url = "https://jkanime.net/frieren-2/",
                            releaseTime = "",
                            provider = AnimeProvider.JKANIME
                        )
                    )
                )
            )
        )

        val targets = ScheduleReleaseTimeCalculator.findUpcomingPremieres(
            schedules = listOf(schedule),
            followedKeys = setOf("jkanime:frieren-2"),
            trackedFavoriteKeys = setOf("jkanime:dandadan"),
            nowMillis = nowMillis,
            timeZone = tz
        )

        assertEquals(2, targets.size)
        assertEquals("jkanime:dandadan", targets[0].animeKey)
        assertTrue(targets[0].hasExplicitClockTime)
        assertEquals("jkanime:frieren-2", targets[1].animeKey)
        assertEquals(false, targets[1].hasExplicitClockTime)
    }
}
