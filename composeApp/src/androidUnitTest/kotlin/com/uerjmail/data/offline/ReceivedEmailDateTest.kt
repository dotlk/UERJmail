package com.uerjmail.data.offline

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReceivedEmailDateTest {
    private val mailZone = ZoneId.of("America/Sao_Paulo")

    @Test
    fun parsesIsoDateWithOffset() {
        val expected = Instant.parse("2026-12-21T02:31:00Z").toEpochMilli()

        assertEquals(expected, ReceivedEmailDate.parse("2026-12-20T23:31:00-03:00"))
    }

    @Test
    fun parsesRfc2822DateWithOffset() {
        val expected = Instant.parse("2026-12-21T02:31:00Z").toEpochMilli()

        assertEquals(expected, ReceivedEmailDate.parse("Sun, 20 Dec 2026 23:31:00 -0300"))
    }

    @Test
    fun parsesPortugueseAbbreviatedMonth() {
        val expected = ZonedDateTime.of(2026, 12, 20, 0, 0, 0, 0, mailZone).toInstant().toEpochMilli()

        assertEquals(expected, ReceivedEmailDate.parse("20-Dez-26"))
    }

    @Test
    fun relativeTodayAndYesterdayResolveToStartOfDay() {
        val today = ReceivedEmailDate.parse("Hoje")
        val yesterday = ReceivedEmailDate.parse("Ontem")

        assertEquals(0, hourOfDay(today))
        assertEquals(0, minuteOfHour(today))
        assertEquals(0, hourOfDay(yesterday))
        assertEquals(0, minuteOfHour(yesterday))
    }

    @Test
    fun timeOnlyDateKeepsTheSuppliedLocalTime() {
        val parsed = ReceivedEmailDate.parse("23:31")

        assertEquals(23, hourOfDay(parsed))
        assertEquals(31, minuteOfHour(parsed))
    }

    @Test
    fun rejectsAmbiguousNumbersAndMalformedValues() {
        assertNull(ReceivedEmailDate.parse(null))
        assertNull(ReceivedEmailDate.parse(""))
        assertNull(ReceivedEmailDate.parse("123456"))
        assertNull(ReceivedEmailDate.parse("not a date"))
    }

    @Test
    fun cutoffIsAtLocalMidnightThirtyDaysAgo() {
        val dateBeforeRead = LocalDate.now(mailZone)
        val cutoff = ReceivedEmailDate.oldestAllowedReceivedAtMillis()
        val dateAfterRead = LocalDate.now(mailZone)
        val calendar = Calendar.getInstance(TimeZone.getTimeZone(mailZone)).apply {
            time = Date(cutoff)
        }

        assertEquals(0, calendar.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, calendar.get(Calendar.MINUTE))
        assertEquals(0, calendar.get(Calendar.SECOND))
        assertEquals(0, calendar.get(Calendar.MILLISECOND))
        val cutoffDate = Instant.ofEpochMilli(cutoff).atZone(mailZone).toLocalDate()
        assertTrue(cutoffDate == dateBeforeRead.minusDays(30) || cutoffDate == dateAfterRead.minusDays(30))
    }

    private fun hourOfDay(timestamp: Long?): Int? = timestamp?.let {
        Calendar.getInstance(TimeZone.getTimeZone(mailZone)).apply {
            time = Date(it)
        }.get(Calendar.HOUR_OF_DAY)
    }

    private fun minuteOfHour(timestamp: Long?): Int? = timestamp?.let {
        Calendar.getInstance(TimeZone.getTimeZone(mailZone)).apply {
            time = Date(it)
        }.get(Calendar.MINUTE)
    }

}
