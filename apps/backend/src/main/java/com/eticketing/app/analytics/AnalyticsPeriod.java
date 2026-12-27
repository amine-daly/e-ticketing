package com.eticketing.app.analytics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Supported analytics time windows with helpers for UTC range boundaries,
 * previous-period comparison windows, and zero-filled bucket keys.
 */
public enum AnalyticsPeriod {
    WEEK(7, "%Y-%m-%d"),
    MONTH(30, "%Y-%m-%d"),
    YEAR(12, "%Y-%m");

    private static final DateTimeFormatter DAY_KEY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_KEY = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final int units;
    private final String mongoDateFormat;

    AnalyticsPeriod(int units, String mongoDateFormat) {
        this.units = units;
        this.mongoDateFormat = mongoDateFormat;
    }

    public String getMongoDateFormat() {
        return mongoDateFormat;
    }

    public static AnalyticsPeriod fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return YEAR;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "WEEK", "7D" -> WEEK;
            case "MONTH", "30D" -> MONTH;
            default -> YEAR;
        };
    }

    public DateRange currentRange(Instant now) {
        if (this == YEAR) {
            YearMonth currentMonth = YearMonth.from(now.atZone(ZoneOffset.UTC));
            YearMonth startMonth = currentMonth.minusMonths(units - 1L);
            Instant start = startMonth.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant end = currentMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            return new DateRange(start, end);
        }
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate startDay = today.minusDays(units - 1L);
        Instant start = startDay.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new DateRange(start, end);
    }

    public DateRange previousRange(Instant now) {
        DateRange current = currentRange(now);
        if (this == YEAR) {
            YearMonth currentStartMonth = YearMonth.from(current.startInclusive().atZone(ZoneOffset.UTC));
            YearMonth prevStart = currentStartMonth.minusMonths(units);
            return new DateRange(
                    prevStart.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
                    current.startInclusive()
            );
        }
        LocalDate currentStartDay = current.startInclusive().atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate prevStart = currentStartDay.minusDays(units);
        return new DateRange(
                prevStart.atStartOfDay(ZoneOffset.UTC).toInstant(),
                current.startInclusive()
        );
    }

    public List<Bucket> buildBuckets(Instant now) {
        List<Bucket> buckets = new ArrayList<>(units);
        if (this == YEAR) {
            YearMonth currentMonth = YearMonth.from(now.atZone(ZoneOffset.UTC));
            YearMonth cursor = currentMonth.minusMonths(units - 1L);
            for (int i = 0; i < units; i++) {
                buckets.add(new Bucket(cursor.format(MONTH_KEY), cursor.format(MONTH_LABEL)));
                cursor = cursor.plusMonths(1);
            }
            return buckets;
        }
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate cursor = today.minusDays(units - 1L);
        for (int i = 0; i < units; i++) {
            buckets.add(new Bucket(cursor.format(DAY_KEY), cursor.format(DAY_LABEL)));
            cursor = cursor.plusDays(1);
        }
        return buckets;
    }

    public record DateRange(Instant startInclusive, Instant endExclusive) {
    }

    public record Bucket(String key, String label) {
    }
}
