package com.eticketing.app.analytics;

import com.eticketing.app.analytics.AnalyticsPeriod.Bucket;
import com.eticketing.app.analytics.AnalyticsPeriod.DateRange;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DashboardAnalyticsServiceTest {

    @Test
    void yearPeriodBuildsTwelveMonthlyBuckets() {
        Instant now = Instant.parse("2026-12-27T12:00:00Z");
        List<Bucket> buckets = AnalyticsPeriod.YEAR.buildBuckets(now);

        assertEquals(12, buckets.size());
        assertEquals("2026-01", buckets.get(0).key());
        assertEquals("2026-12", buckets.get(11).key());
    }

    @Test
    void monthAndWeekPeriodsBuildExpectedDailyBuckets() {
        Instant now = Instant.parse("2026-12-27T12:00:00Z");

        List<Bucket> weekBuckets = AnalyticsPeriod.WEEK.buildBuckets(now);
        assertEquals(7, weekBuckets.size());
        assertEquals("2026-12-21", weekBuckets.get(0).key());
        assertEquals("2026-12-27", weekBuckets.get(6).key());

        List<Bucket> monthBuckets = AnalyticsPeriod.MONTH.buildBuckets(now);
        assertEquals(30, monthBuckets.size());
        assertEquals("2026-12-27", monthBuckets.get(29).key());
    }

    @Test
    void previousRangeEndsWhereCurrentRangeStarts() {
        Instant now = Instant.parse("2026-12-27T12:00:00Z");
        for (AnalyticsPeriod period : AnalyticsPeriod.values()) {
            DateRange cur = period.currentRange(now);
            DateRange prev = period.previousRange(now);
            assertEquals(cur.startInclusive(), prev.endExclusive());
            assertTrue(prev.startInclusive().isBefore(prev.endExclusive()));
        }
    }

    @Test
    void deltaCalculationHandlesZeroPreviousPeriodSafely() {
        assertEquals(0.0, DashboardAnalyticsService.calculateDeltaPct(BigDecimal.ZERO, BigDecimal.ZERO));
        assertEquals(100.0, DashboardAnalyticsService.calculateDeltaPct(BigDecimal.TEN, BigDecimal.ZERO));
        assertEquals(50.0, DashboardAnalyticsService.calculateDeltaPct(new BigDecimal("150"), new BigDecimal("100")));
        assertEquals(-25.0, DashboardAnalyticsService.calculateDeltaPct(new BigDecimal("75"), new BigDecimal("100")));
    }

    @Test
    void resolveActiveCurrencyPrefersRequestedElsePrimary() {
        List<String> available = List.of("TND", "EUR");
        assertEquals("TND", DashboardAnalyticsService.resolveActiveCurrency(null, available));
        assertEquals("EUR", DashboardAnalyticsService.resolveActiveCurrency("eur", available));
        assertEquals("TND", DashboardAnalyticsService.resolveActiveCurrency("   ", List.of()));
    }
}
