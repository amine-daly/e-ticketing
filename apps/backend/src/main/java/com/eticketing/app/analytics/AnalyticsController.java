package com.eticketing.app.analytics;

import com.eticketing.app.analytics.AnalyticsDtos.AnalyticsScope;
import com.eticketing.app.analytics.AnalyticsDtos.ChartSeriesResponse;
import com.eticketing.app.analytics.AnalyticsDtos.DashboardKpiResponse;
import com.eticketing.app.analytics.AnalyticsDtos.StatusBreakdownResponse;
import com.eticketing.app.analytics.AnalyticsDtos.TopRoutesResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dynamic dashboard & analytics REST API, scoped by authenticated user role
 * and active company/POS context.
 */
@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsScopeResolver scopeResolver;
    private final DashboardAnalyticsService analyticsService;

    @GetMapping("/kpis")
    public ResponseEntity<DashboardKpiResponse> getKpis(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @RequestParam(required = false) String currency,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(analyticsService.getKpis(scope, AnalyticsPeriod.fromParam(period), currency));
    }

    @GetMapping("/revenue-tickets")
    public ResponseEntity<ChartSeriesResponse> getRevenueAndTickets(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @RequestParam(required = false) String currency,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(
                analyticsService.getRevenueAndTicketsSeries(scope, AnalyticsPeriod.fromParam(period), currency));
    }

    @GetMapping("/orders")
    public ResponseEntity<ChartSeriesResponse> getOrders(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(analyticsService.getOrdersSeries(scope, AnalyticsPeriod.fromParam(period)));
    }

    @GetMapping("/channels")
    public ResponseEntity<ChartSeriesResponse> getChannels(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @RequestParam(required = false) String currency,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(
                analyticsService.getChannelSeries(scope, AnalyticsPeriod.fromParam(period), currency));
    }

    @GetMapping("/customers")
    public ResponseEntity<ChartSeriesResponse> getCustomers(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(analyticsService.getCustomersSeries(scope, AnalyticsPeriod.fromParam(period)));
    }

    @GetMapping("/ticket-status")
    public ResponseEntity<StatusBreakdownResponse> getTicketStatus(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(
                analyticsService.getTicketStatusBreakdown(scope, AnalyticsPeriod.fromParam(period)));
    }

    @GetMapping("/top-routes")
    public ResponseEntity<TopRoutesResponse> getTopRoutes(
            @RequestParam(required = false, defaultValue = "YEAR") String period,
            @RequestParam(required = false, defaultValue = "5") int limit,
            @RequestParam(required = false) String companyId,
            @RequestParam(required = false) String posId,
            @RequestParam(required = false) String currency,
            @AuthenticationPrincipal User principal,
            HttpServletRequest request) {

        AnalyticsScope scope = scopeResolver.resolve(principal, request, companyId, posId);
        return ResponseEntity.ok(
                analyticsService.getTopRoutes(scope, AnalyticsPeriod.fromParam(period), currency, limit));
    }
}
