package com.eticketing.app.analytics;

import com.eticketing.app.analytics.AnalyticsDtos.AnalyticsScope;
import com.eticketing.app.analytics.AnalyticsDtos.ChartSeriesResponse;
import com.eticketing.app.analytics.AnalyticsDtos.DashboardKpiResponse;
import com.eticketing.app.analytics.AnalyticsDtos.SeriesDto;
import com.eticketing.app.analytics.AnalyticsDtos.StatusBreakdownResponse;
import com.eticketing.app.analytics.AnalyticsDtos.TopRouteDto;
import com.eticketing.app.analytics.AnalyticsDtos.TopRoutesResponse;
import com.eticketing.app.analytics.AnalyticsPeriod.Bucket;
import com.eticketing.app.analytics.AnalyticsPeriod.DateRange;
import com.eticketing.app.place.PlaceRepository;
import com.eticketing.app.place.PlaceType;
import com.eticketing.app.ticket.OrderStatusEnum;
import com.eticketing.app.ticket.RefundStatusEnum;
import com.eticketing.app.ticket.TicketStatusEnum;
import com.eticketing.app.trip.StopType;
import com.eticketing.app.trip.TripStatusEnum;
import com.eticketing.app.trip.TripType;
import com.eticketing.app.trip.TripTypeRepository;
import com.eticketing.app.user.RoleEnum;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.DateOperators;
import org.springframework.data.mongodb.core.aggregation.GroupOperation;
import org.springframework.data.mongodb.core.aggregation.MatchOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DashboardAnalyticsService {

    private static final List<String> REVENUE_STATUSES = List.of(
            TicketStatusEnum.CONFIRMED.name(),
            TicketStatusEnum.BOARDED.name()
    );

    private static final String DEFAULT_CURRENCY = "TND";

    private final MongoTemplate mongoTemplate;
    private final TripTypeRepository tripRepository;
    private final PlaceRepository placeRepository;

    public DashboardKpiResponse getKpis(AnalyticsScope scope, AnalyticsPeriod period, String requestedCurrency) {
        Instant now = Instant.now();
        DateRange current = period.currentRange(now);
        DateRange previous = period.previousRange(now);

        List<String> availableCurrencies = findAvailableCurrencies(scope);
        String activeCurrency = resolveActiveCurrency(requestedCurrency, availableCurrencies);

        TicketTotals currentTickets = aggregateTicketTotals(scope, current, activeCurrency);
        TicketTotals previousTickets = aggregateTicketTotals(scope, previous, activeCurrency);

        long currentAllTickets = countTicketsInRange(scope, current, null);
        long currentCancelledTickets = countTicketsInRange(scope, current, List.of(TicketStatusEnum.CANCELLED.name()));
        double cancellationRatePct = currentAllTickets > 0
                ? round1((currentCancelledTickets * 100.0) / currentAllTickets)
                : 0.0;

        long currentOrders = countOrdersInRange(scope, current, List.of(OrderStatusEnum.CONFIRMED.name()));
        long previousOrders = countOrdersInRange(scope, previous, List.of(OrderStatusEnum.CONFIRMED.name()));

        long currentCustomers = countCustomersInRange(scope, current);
        long previousCustomers = countCustomersInRange(scope, previous);

        long pendingRefunds = countPendingRefunds(scope);
        long activeTrips = countActiveTrips(scope);

        return new DashboardKpiResponse(
                period.name(),
                activeCurrency,
                availableCurrencies,
                currentTickets.revenue(),
                calculateDeltaPct(currentTickets.revenue(), previousTickets.revenue()),
                currentTickets.count(),
                calculateDeltaPct(currentTickets.count(), previousTickets.count()),
                currentOrders,
                calculateDeltaPct(currentOrders, previousOrders),
                currentCustomers,
                calculateDeltaPct(currentCustomers, previousCustomers),
                pendingRefunds,
                cancellationRatePct,
                activeTrips,
                now
        );
    }

    public ChartSeriesResponse getRevenueAndTicketsSeries(
            AnalyticsScope scope,
            AnalyticsPeriod period,
            String requestedCurrency) {

        Instant now = Instant.now();
        DateRange range = period.currentRange(now);
        List<Bucket> buckets = period.buildBuckets(now);

        List<String> availableCurrencies = findAvailableCurrencies(scope);
        String activeCurrency = resolveActiveCurrency(requestedCurrency, availableCurrencies);

        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive())
                .and("status").in(REVENUE_STATUSES);
        if (activeCurrency != null) {
            criteria = criteria.and("currency").is(activeCurrency);
        }

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.project("appliedPrice")
                        .and(DateOperators.DateToString.dateOf("createdAt")
                                .toString(period.getMongoDateFormat())
                                .withTimezone(DateOperators.Timezone.valueOf("UTC")))
                        .as("bucket"),
                Aggregation.group("bucket")
                        .count().as("tickets")
                        .sum("appliedPrice").as("revenue")
        );

        Map<String, BigDecimal> revenueByBucket = new HashMap<>();
        Map<String, BigDecimal> ticketsByBucket = new HashMap<>();

        List<Document> results = mongoTemplate.aggregate(agg, "tickets", Document.class).getMappedResults();
        for (Document doc : results) {
            String key = doc.getString("_id");
            if (key == null) {
                continue;
            }
            revenueByBucket.put(key, toBigDecimal(doc.get("revenue")).setScale(2, RoundingMode.HALF_UP));
            ticketsByBucket.put(key, toBigDecimal(doc.get("tickets")));
        }

        List<String> categories = new ArrayList<>(buckets.size());
        List<BigDecimal> revenueData = new ArrayList<>(buckets.size());
        List<BigDecimal> ticketsData = new ArrayList<>(buckets.size());
        BigDecimal totalRevenue = BigDecimal.ZERO;
        BigDecimal totalTickets = BigDecimal.ZERO;

        for (Bucket bucket : buckets) {
            categories.add(bucket.label());
            BigDecimal rev = revenueByBucket.getOrDefault(bucket.key(), BigDecimal.ZERO);
            BigDecimal tkt = ticketsByBucket.getOrDefault(bucket.key(), BigDecimal.ZERO);
            revenueData.add(rev);
            ticketsData.add(tkt);
            totalRevenue = totalRevenue.add(rev);
            totalTickets = totalTickets.add(tkt);
        }

        return new ChartSeriesResponse(
                period.name(),
                activeCurrency,
                availableCurrencies,
                categories,
                List.of(
                        new SeriesDto("Revenue", revenueData),
                        new SeriesDto("Tickets Sold", ticketsData)
                ),
                totalRevenue.setScale(2, RoundingMode.HALF_UP),
                totalTickets
        );
    }

    public ChartSeriesResponse getOrdersSeries(AnalyticsScope scope, AnalyticsPeriod period) {
        Instant now = Instant.now();
        DateRange range = period.currentRange(now);
        List<Bucket> buckets = period.buildBuckets(now);

        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive());

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.project("status")
                        .and(DateOperators.DateToString.dateOf("createdAt")
                                .toString(period.getMongoDateFormat())
                                .withTimezone(DateOperators.Timezone.valueOf("UTC")))
                        .as("bucket"),
                Aggregation.group("bucket", "status").count().as("count")
        );

        Map<String, Long> confirmedByBucket = new HashMap<>();
        Map<String, Long> otherByBucket = new HashMap<>();

        List<Document> results = mongoTemplate.aggregate(agg, "orders", Document.class).getMappedResults();
        for (Document doc : results) {
            Document id = doc.get("_id", Document.class);
            if (id == null) {
                continue;
            }
            String key = id.getString("bucket");
            String status = id.getString("status");
            long count = toLong(doc.get("count"));
            if (OrderStatusEnum.CONFIRMED.name().equals(status)) {
                confirmedByBucket.merge(key, count, Long::sum);
            } else if (OrderStatusEnum.CANCELLED.name().equals(status)
                    || OrderStatusEnum.EXPIRED.name().equals(status)) {
                otherByBucket.merge(key, count, Long::sum);
            }
        }

        List<String> categories = new ArrayList<>(buckets.size());
        List<BigDecimal> confirmedData = new ArrayList<>(buckets.size());
        List<BigDecimal> otherData = new ArrayList<>(buckets.size());
        long totalConfirmed = 0;
        long totalOther = 0;

        for (Bucket bucket : buckets) {
            categories.add(bucket.label());
            long c = confirmedByBucket.getOrDefault(bucket.key(), 0L);
            long o = otherByBucket.getOrDefault(bucket.key(), 0L);
            confirmedData.add(BigDecimal.valueOf(c));
            otherData.add(BigDecimal.valueOf(o));
            totalConfirmed += c;
            totalOther += o;
        }

        return new ChartSeriesResponse(
                period.name(),
                null,
                List.of(),
                categories,
                List.of(
                        new SeriesDto("Confirmed Orders", confirmedData),
                        new SeriesDto("Cancelled / Expired", otherData)
                ),
                BigDecimal.valueOf(totalConfirmed),
                BigDecimal.valueOf(totalOther)
        );
    }

    public ChartSeriesResponse getChannelSeries(
            AnalyticsScope scope,
            AnalyticsPeriod period,
            String requestedCurrency) {

        Instant now = Instant.now();
        DateRange range = period.currentRange(now);
        List<Bucket> buckets = period.buildBuckets(now);

        List<String> availableCurrencies = findAvailableCurrencies(scope);
        String activeCurrency = resolveActiveCurrency(requestedCurrency, availableCurrencies);

        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive())
                .and("status").in(REVENUE_STATUSES);
        if (activeCurrency != null) {
            criteria = criteria.and("currency").is(activeCurrency);
        }

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.project("sourceChannel", "appliedPrice")
                        .and(DateOperators.DateToString.dateOf("createdAt")
                                .toString(period.getMongoDateFormat())
                                .withTimezone(DateOperators.Timezone.valueOf("UTC")))
                        .as("bucket"),
                Aggregation.group("bucket", "sourceChannel").sum("appliedPrice").as("revenue")
        );

        Map<String, BigDecimal> posByBucket = new HashMap<>();
        Map<String, BigDecimal> frontofficeByBucket = new HashMap<>();

        List<Document> results = mongoTemplate.aggregate(agg, "tickets", Document.class).getMappedResults();
        for (Document doc : results) {
            Document id = doc.get("_id", Document.class);
            if (id == null) {
                continue;
            }
            String key = id.getString("bucket");
            String channel = id.getString("sourceChannel");
            BigDecimal revenue = toBigDecimal(doc.get("revenue")).setScale(2, RoundingMode.HALF_UP);
            if ("FRONTOFFICE".equalsIgnoreCase(channel)) {
                frontofficeByBucket.merge(key, revenue, BigDecimal::add);
            } else {
                posByBucket.merge(key, revenue, BigDecimal::add);
            }
        }

        List<String> categories = new ArrayList<>(buckets.size());
        List<BigDecimal> posData = new ArrayList<>(buckets.size());
        List<BigDecimal> frontofficeData = new ArrayList<>(buckets.size());
        BigDecimal totalPos = BigDecimal.ZERO;
        BigDecimal totalFrontoffice = BigDecimal.ZERO;

        for (Bucket bucket : buckets) {
            categories.add(bucket.label());
            BigDecimal p = posByBucket.getOrDefault(bucket.key(), BigDecimal.ZERO);
            BigDecimal f = frontofficeByBucket.getOrDefault(bucket.key(), BigDecimal.ZERO);
            posData.add(p);
            frontofficeData.add(f);
            totalPos = totalPos.add(p);
            totalFrontoffice = totalFrontoffice.add(f);
        }

        return new ChartSeriesResponse(
                period.name(),
                activeCurrency,
                availableCurrencies,
                categories,
                List.of(
                        new SeriesDto("POS Terminal", posData),
                        new SeriesDto("Online / Frontoffice", frontofficeData)
                ),
                totalPos.setScale(2, RoundingMode.HALF_UP),
                totalFrontoffice.setScale(2, RoundingMode.HALF_UP)
        );
    }

    public ChartSeriesResponse getCustomersSeries(AnalyticsScope scope, AnalyticsPeriod period) {
        Instant now = Instant.now();
        DateRange range = period.currentRange(now);
        List<Bucket> buckets = period.buildBuckets(now);

        Criteria criteria = buildCustomerScopeCriteria(scope)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive());

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.project()
                        .and(DateOperators.DateToString.dateOf("createdAt")
                                .toString(period.getMongoDateFormat())
                                .withTimezone(DateOperators.Timezone.valueOf("UTC")))
                        .as("bucket"),
                Aggregation.group("bucket").count().as("count")
        );

        Map<String, Long> countByBucket = new HashMap<>();
        List<Document> results = mongoTemplate.aggregate(agg, "users", Document.class).getMappedResults();
        for (Document doc : results) {
            String key = doc.getString("_id");
            if (key != null) {
                countByBucket.put(key, toLong(doc.get("count")));
            }
        }

        List<String> categories = new ArrayList<>(buckets.size());
        List<BigDecimal> data = new ArrayList<>(buckets.size());
        long total = 0;

        for (Bucket bucket : buckets) {
            categories.add(bucket.label());
            long c = countByBucket.getOrDefault(bucket.key(), 0L);
            data.add(BigDecimal.valueOf(c));
            total += c;
        }

        return new ChartSeriesResponse(
                period.name(),
                null,
                List.of(),
                categories,
                List.of(new SeriesDto("New Customers", data)),
                BigDecimal.valueOf(total),
                BigDecimal.ZERO
        );
    }

    public StatusBreakdownResponse getTicketStatusBreakdown(AnalyticsScope scope, AnalyticsPeriod period) {
        Instant now = Instant.now();
        DateRange range = period.currentRange(now);

        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive());

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group("status").count().as("count")
        );

        Map<String, Long> countsMap = new LinkedHashMap<>();
        for (TicketStatusEnum status : TicketStatusEnum.values()) {
            countsMap.put(status.name(), 0L);
        }

        List<Document> results = mongoTemplate.aggregate(agg, "tickets", Document.class).getMappedResults();
        long total = 0;
        for (Document doc : results) {
            String status = doc.getString("_id");
            long count = toLong(doc.get("count"));
            if (status != null) {
                countsMap.put(status, count);
                total += count;
            }
        }

        long pendingRefunds = countPendingRefunds(scope);
        return new StatusBreakdownResponse(
                period.name(),
                new ArrayList<>(countsMap.keySet()),
                new ArrayList<>(countsMap.values()),
                total,
                pendingRefunds
        );
    }

    public TopRoutesResponse getTopRoutes(
            AnalyticsScope scope,
            AnalyticsPeriod period,
            String requestedCurrency,
            int limit) {

        int safeLimit = Math.max(1, Math.min(limit, 20));
        Instant now = Instant.now();
        DateRange range = period.currentRange(now);

        List<String> availableCurrencies = findAvailableCurrencies(scope);
        String activeCurrency = resolveActiveCurrency(requestedCurrency, availableCurrencies);

        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive())
                .and("status").in(REVENUE_STATUSES)
                .and("tripId").ne(null);
        if (activeCurrency != null) {
            criteria = criteria.and("currency").is(activeCurrency);
        }

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group("tripId")
                        .count().as("ticketsSold")
                        .sum("appliedPrice").as("revenue")
                        .first("currency").as("currency"),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "ticketsSold", "revenue")),
                Aggregation.limit(safeLimit)
        );

        List<Document> results = mongoTemplate.aggregate(agg, "tickets", Document.class).getMappedResults();
        if (results.isEmpty()) {
            return new TopRoutesResponse(period.name(), activeCurrency, List.of());
        }

        List<String> tripIds = results.stream()
                .map(d -> d.getString("_id"))
                .filter(StringUtils::isNotBlank)
                .toList();

        Map<String, TripType> tripsById = new HashMap<>();
        Set<String> placeIds = new HashSet<>();
        for (TripType trip : tripRepository.findAllById(tripIds)) {
            tripsById.put(trip.getId(), trip);
            List<StopType> stops = trip.getStopSchedule();
            if (stops != null && !stops.isEmpty()) {
                List<StopType> sorted = stops.stream()
                        .sorted(Comparator.comparingInt(StopType::getSequence))
                        .toList();
                if (sorted.get(0).getPlaceId() != null) {
                    placeIds.add(sorted.get(0).getPlaceId());
                }
                if (sorted.get(sorted.size() - 1).getPlaceId() != null) {
                    placeIds.add(sorted.get(sorted.size() - 1).getPlaceId());
                }
            }
        }

        Map<String, String> placeNames = new HashMap<>();
        if (!placeIds.isEmpty()) {
            for (PlaceType place : placeRepository.findAllById(placeIds)) {
                if (place.getCity() != null && !place.getCity().isBlank()) {
                    placeNames.put(place.getId(), place.getCity());
                }
            }
        }

        List<TopRouteDto> routes = new ArrayList<>();
        for (Document doc : results) {
            String tripId = doc.getString("_id");
            TripType trip = tripsById.get(tripId);
            String routeLabel = buildRouteLabel(trip, placeNames, tripId);
            routes.add(new TopRouteDto(
                    tripId,
                    routeLabel,
                    toLong(doc.get("ticketsSold")),
                    toBigDecimal(doc.get("revenue")).setScale(2, RoundingMode.HALF_UP),
                    StringUtils.defaultIfBlank(doc.getString("currency"), activeCurrency),
                    trip != null ? trip.getDepartureDate() : null
            ));
        }

        return new TopRoutesResponse(period.name(), activeCurrency, routes);
    }

    // ── Helper queries & utilities ──────────────────────────────────────────

    private List<String> findAvailableCurrencies(AnalyticsScope scope) {
        Criteria criteria = buildScopeCriteria(scope, true)
                .and("currency").ne(null);

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group("currency").count().as("count"),
                Aggregation.sort(Sort.Direction.DESC, "count")
        );

        List<Document> results = mongoTemplate.aggregate(agg, "tickets", Document.class).getMappedResults();
        List<String> currencies = results.stream()
                .map(d -> d.getString("_id"))
                .filter(StringUtils::isNotBlank)
                .toList();
        return currencies.isEmpty() ? List.of(DEFAULT_CURRENCY) : currencies;
    }

    static String resolveActiveCurrency(String requestedCurrency, List<String> availableCurrencies) {
        String normalized = StringUtils.trimToNull(requestedCurrency);
        if (normalized != null) {
            String upper = normalized.toUpperCase();
            if (availableCurrencies.contains(upper)) {
                return upper;
            }
            return upper;
        }
        return availableCurrencies.isEmpty() ? DEFAULT_CURRENCY : availableCurrencies.get(0);
    }

    private TicketTotals aggregateTicketTotals(AnalyticsScope scope, DateRange range, String currency) {
        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive())
                .and("status").in(REVENUE_STATUSES);
        if (currency != null) {
            criteria = criteria.and("currency").is(currency);
        }

        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group()
                        .count().as("count")
                        .sum("appliedPrice").as("revenue")
        );

        Document doc = mongoTemplate.aggregate(agg, "tickets", Document.class).getUniqueMappedResult();
        if (doc == null) {
            return new TicketTotals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), 0L);
        }
        return new TicketTotals(
                toBigDecimal(doc.get("revenue")).setScale(2, RoundingMode.HALF_UP),
                toLong(doc.get("count"))
        );
    }

    private long countTicketsInRange(AnalyticsScope scope, DateRange range, List<String> statuses) {
        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive());
        if (statuses != null && !statuses.isEmpty()) {
            criteria = criteria.and("status").in(statuses);
        }
        return mongoTemplate.count(org.springframework.data.mongodb.core.query.Query.query(criteria), "tickets");
    }

    private long countOrdersInRange(AnalyticsScope scope, DateRange range, List<String> statuses) {
        Criteria criteria = buildScopeCriteria(scope, true)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive());
        if (statuses != null && !statuses.isEmpty()) {
            criteria = criteria.and("status").in(statuses);
        }
        return mongoTemplate.count(org.springframework.data.mongodb.core.query.Query.query(criteria), "orders");
    }

    private long countCustomersInRange(AnalyticsScope scope, DateRange range) {
        Criteria criteria = buildCustomerScopeCriteria(scope)
                .and("createdAt").gte(range.startInclusive()).lt(range.endExclusive());
        return mongoTemplate.count(org.springframework.data.mongodb.core.query.Query.query(criteria), "users");
    }

    private long countActiveTrips(AnalyticsScope scope) {
        Criteria criteria = buildScopeCriteria(scope, false)
                .and("status").in(TripStatusEnum.SCHEDULED.name(), TripStatusEnum.ACTIVE.name());
        return mongoTemplate.count(org.springframework.data.mongodb.core.query.Query.query(criteria), "trips");
    }

    private long countPendingRefunds(AnalyticsScope scope) {
        if (scope.platformWide()) {
            Criteria criteria = Criteria.where("status").is(RefundStatusEnum.REQUESTED.name());
            return mongoTemplate.count(org.springframework.data.mongodb.core.query.Query.query(criteria), "refunds");
        }

        List<AggregationOperation> ops = new ArrayList<>();
        ops.add(Aggregation.match(Criteria.where("status").is(RefundStatusEnum.REQUESTED.name())));
        ops.add(Aggregation.lookup("tickets", "ticketId", "_id", "ticket"));
        ops.add(Aggregation.unwind("ticket"));
        Criteria ticketMatch = new Criteria();
        if (scope.companyId() != null) {
            ticketMatch = ticketMatch.and("ticket.target.company").is(scope.companyId());
        }
        if (scope.posId() != null) {
            ticketMatch = ticketMatch.and("ticket.target.pos").is(scope.posId());
        }
        ops.add(Aggregation.match(ticketMatch));
        ops.add(Aggregation.count().as("count"));

        Document doc = mongoTemplate.aggregate(Aggregation.newAggregation(ops), "refunds", Document.class)
                .getUniqueMappedResult();
        return doc != null ? toLong(doc.get("count")) : 0L;
    }

    private Criteria buildScopeCriteria(AnalyticsScope scope, boolean includePos) {
        Criteria criteria = new Criteria();
        if (scope.companyId() != null) {
            criteria = criteria.and("target.company").is(scope.companyId());
        }
        if (includePos && scope.posId() != null) {
            criteria = criteria.and("target.pos").is(scope.posId());
        }
        return criteria;
    }

    private Criteria buildCustomerScopeCriteria(AnalyticsScope scope) {
        Criteria criteria = Criteria.where("role").is(RoleEnum.CUSTOMER.name());
        if (scope.companyId() != null) {
            criteria = criteria.and("target.company").is(scope.companyId());
        }
        if (scope.posId() != null) {
            criteria = criteria.and("target.pos").is(scope.posId());
        }
        return criteria;
    }

    private String buildRouteLabel(TripType trip, Map<String, String> placeNames, String fallbackTripId) {
        if (trip == null || trip.getStopSchedule() == null || trip.getStopSchedule().isEmpty()) {
            return "Trip " + StringUtils.abbreviate(fallbackTripId, 12);
        }
        List<StopType> sorted = trip.getStopSchedule().stream()
                .sorted(Comparator.comparingInt(StopType::getSequence))
                .toList();
        StopType first = sorted.get(0);
        StopType last = sorted.get(sorted.size() - 1);
        String origin = placeNames.getOrDefault(first.getPlaceId(), "Origin");
        String dest = placeNames.getOrDefault(last.getPlaceId(), "Destination");
        return origin + " -> " + dest;
    }

    static double calculateDeltaPct(long current, long previous) {
        return calculateDeltaPct(BigDecimal.valueOf(current), BigDecimal.valueOf(previous));
    }

    static double calculateDeltaPct(BigDecimal current, BigDecimal previous) {
        BigDecimal cur = current != null ? current : BigDecimal.ZERO;
        BigDecimal prev = previous != null ? previous : BigDecimal.ZERO;
        if (prev.compareTo(BigDecimal.ZERO) == 0) {
            return cur.compareTo(BigDecimal.ZERO) > 0 ? 100.0 : 0.0;
        }
        double pct = cur.subtract(prev)
                .multiply(BigDecimal.valueOf(100))
                .divide(prev, 4, RoundingMode.HALF_UP)
                .doubleValue();
        return round1(pct);
    }

    private static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal bd) {
            return bd;
        }
        if (val instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        try {
            return new BigDecimal(val.toString());
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private static long toLong(Object val) {
        if (val instanceof Number n) {
            return n.longValue();
        }
        return 0L;
    }

    private record TicketTotals(BigDecimal revenue, long count) {
    }
}
