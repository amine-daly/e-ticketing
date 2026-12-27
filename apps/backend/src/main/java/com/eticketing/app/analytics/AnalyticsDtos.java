package com.eticketing.app.analytics;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record AnalyticsScope(String companyId, String posId, boolean platformWide) {
    }

    public record DashboardKpiResponse(
            String period,
            String currency,
            List<String> availableCurrencies,
            BigDecimal revenue,
            double revenueDeltaPct,
            long ticketsSold,
            double ticketsDeltaPct,
            long ordersCount,
            double ordersDeltaPct,
            long newCustomers,
            double customersDeltaPct,
            long pendingRefunds,
            double cancellationRatePct,
            long activeTrips,
            Instant generatedAt
    ) {
    }

    public record SeriesDto(String name, List<BigDecimal> data) {
    }

    public record ChartSeriesResponse(
            String period,
            String currency,
            List<String> availableCurrencies,
            List<String> categories,
            List<SeriesDto> series,
            BigDecimal subtitleTotal,
            BigDecimal secondaryTotal
    ) {
    }

    public record StatusBreakdownResponse(
            String period,
            List<String> labels,
            List<Long> counts,
            long total,
            long pendingRefunds
    ) {
    }

    public record TopRouteDto(
            String tripId,
            String routeLabel,
            long ticketsSold,
            BigDecimal revenue,
            String currency,
            Instant departureDate
    ) {
    }

    public record TopRoutesResponse(
            String period,
            String currency,
            List<TopRouteDto> routes
    ) {
    }
}
