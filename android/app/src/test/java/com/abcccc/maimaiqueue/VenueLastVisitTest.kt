package com.abcccc.maimaiqueue

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class VenueLastVisitTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2027-01-01T16:05:00Z").toEpochMilli()

    @Test
    fun todayKeepsRelativeAndClockFormats() {
        val noon = now + 12 * 3_600_000L
        assertEquals("刚刚", formatVenueLastVisit(noon, noon, zone))
        assertEquals("30 分钟前", formatVenueLastVisit(noon - 30 * 60_000L, noon, zone))
        assertEquals("11:34", formatVenueLastVisit(noon - 31 * 60_000L, noon, zone))
    }

    @Test
    fun yesterdayUsesLocalCalendarEvenWithinMinutesOrBeyond24Hours() {
        assertEquals("昨天 23:55", formatVenueLastVisit(now - 600_000L, now, zone))
        assertEquals("昨天 00:05", formatVenueLastVisit(now - 86_400_000L, now + 60_000L, zone))
        val newYear = now - 86_400_000L
        assertEquals("昨天 23:55", formatVenueLastVisit(newYear - 600_000L, newYear, zone))
        assertEquals("12 月 31 日 23:55", formatVenueLastVisit(newYear - 600_000L, now, zone))
    }

    @Test
    fun missingVisitDoesNotShowEpoch() {
        assertEquals("暂无记录", formatVenueLastVisit(null, now, zone))
        assertEquals("暂无记录", formatVenueLastVisit(0L, now, zone))
    }
}
