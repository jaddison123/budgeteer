package com.jude.budgeteer.work

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Timing of the weekly summary: when it is due and which week it covers. */
class WorkScheduleTest {

    private val london = ZoneId.of("Europe/London")

    private fun at(text: String): ZonedDateTime = LocalDateTime.parse(text).atZone(london)

    @Test
    fun `midweek waits until Sunday at 18_00`() {
        // Wednesday 11 Nov 2026, 10:00 -> Sunday 15 Nov, 18:00.
        assertEquals(Duration.ofDays(4).plusHours(8), delayUntilSundayEvening(at("2026-11-11T10:00")))
    }

    @Test
    fun `Sunday before 18_00 is due the same day`() {
        assertEquals(Duration.ofHours(3), delayUntilSundayEvening(at("2026-11-15T15:00")))
    }

    @Test
    fun `Sunday at or after 18_00 waits a full week`() {
        assertEquals(Duration.ofDays(7), delayUntilSundayEvening(at("2026-11-15T18:00")))
        assertEquals(Duration.ofDays(7).minusHours(1), delayUntilSundayEvening(at("2026-11-15T19:00")))
    }

    @Test
    fun `clock change is respected`() {
        // UK clocks go back one hour at 02:00 on Sunday 25 Oct 2026, so that day is 25 hours long.
        // From Saturday 18:00 to Sunday 18:00 is therefore 25 real hours, not 24.
        assertEquals(Duration.ofHours(25), delayUntilSundayEvening(at("2026-10-24T18:00")))
    }

    @Test
    fun `summary on Sunday covers Monday to that Sunday`() {
        assertEquals(LocalDate.of(2026, 11, 9) to LocalDate.of(2026, 11, 15), summaryWeek(LocalDate.of(2026, 11, 15)))
    }

    @Test
    fun `summary that runs late on Monday still covers the week just finished`() {
        assertEquals(LocalDate.of(2026, 11, 9) to LocalDate.of(2026, 11, 15), summaryWeek(LocalDate.of(2026, 11, 16)))
    }
}
