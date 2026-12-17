package com.eticketing.app.ai;

import com.eticketing.app.ai.AiDtos.IngestResponse;
import com.eticketing.app.bus.BusRepository;
import com.eticketing.app.bus.BusType;
import com.eticketing.app.currency.CurrencyRepository;
import com.eticketing.app.currency.CurrencyType;
import com.eticketing.app.place.PlaceRepository;
import com.eticketing.app.place.PlaceType;
import com.eticketing.app.trip.SegmentType;
import com.eticketing.app.trip.StopType;
import com.eticketing.app.trip.TripPlaceRef;
import com.eticketing.app.trip.TripType;
import com.eticketing.app.trip.TripTypeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Chunks and embeds company-scoped operational data (trips, buses) plus global
 * platform policies into MongoDB for multi-tenant RAG retrieval.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class RagIngestionService {

    public static final String GLOBAL_TENANT = "GLOBAL";

    private final KnowledgeChunkRepository chunkRepository;
    private final TripTypeRepository tripRepository;
    private final BusRepository busRepository;
    private final PlaceRepository placeRepository;
    private final CurrencyRepository currencyRepository;
    private final GeminiClient geminiClient;

    public IngestResponse ingestCompanyKnowledge(String companyId) {
        ensureGlobalPoliciesIndexed();

        chunkRepository.deleteByTenantId(companyId);

        Map<String, String> placeNames = placeRepository.findAll().stream()
                .collect(Collectors.toMap(
                        PlaceType::getId,
                        p -> p.getCity() != null ? p.getCity() : p.getId(),
                        (a, b) -> a));

        Map<String, String> currencyCodes = currencyRepository.findAll().stream()
                .collect(Collectors.toMap(
                        CurrencyType::getId,
                        c -> c.getCode() != null ? c.getCode() : "TND",
                        (a, b) -> a));

        Map<String, BusType> busesById = busRepository.findAll().stream()
                .collect(Collectors.toMap(BusType::getId, b -> b, (a, b) -> a));

        List<KnowledgeChunk> toSave = new ArrayList<>();

        // 1. Index company buses
        List<BusType> companyBuses = busRepository
                .findByTargetCompany(companyId, PageRequest.of(0, 100))
                .getContent();
        for (BusType bus : companyBuses) {
            String text = String.format(
                    "Bus %s (ID: %s) belongs to company %s. Total seat capacity: %d seats.",
                    bus.getName(), bus.getId(), companyId, bus.getTotalSeats());
            toSave.add(buildChunk(companyId, "BUS", bus.getId(), "Bus: " + bus.getName(), text));
        }

        // 2. Index company trips
        List<TripType> trips = tripRepository
                .findByTargetCompany(companyId, PageRequest.of(0, 50))
                .getContent();
        for (TripType trip : trips) {
            String busLabel = trip.getBus() != null && busesById.containsKey(trip.getBus().getBusId())
                    ? busesById.get(trip.getBus().getBusId()).getName()
                      + " (" + busesById.get(trip.getBus().getBusId()).getTotalSeats() + " seats)"
                    : "Unknown bus";
            String currency = trip.getCurrency() != null
                    ? currencyCodes.getOrDefault(trip.getCurrency().getCurrencyId(), "TND")
                    : "TND";

            String stopsSummary = trip.getStopSchedule().stream()
                    .map(StopType::getPlaceId)
                    .map(pid -> placeNames.getOrDefault(pid, pid))
                    .collect(Collectors.joining(" -> "));

            String segmentsSummary = trip.getSegments().stream()
                    .map(s -> formatSegment(s, placeNames, currency))
                    .collect(Collectors.joining("; "));

            String expressSummary = trip.getExpressSegments().isEmpty()
                    ? "None"
                    : trip.getExpressSegments().stream()
                            .map(es -> {
                                String fromId = TripPlaceRef.idOf(es.getFromPlace());
                                String toId = TripPlaceRef.idOf(es.getToPlace());
                                return placeNames.getOrDefault(fromId, fromId)
                                        + " -> "
                                        + placeNames.getOrDefault(toId, toId)
                                        + " (" + es.getPrice() + " " + currency + ", active=" + es.isActive() + ")";
                            })
                            .collect(Collectors.joining("; "));

            String text = String.format(
                    "Trip ID %s for company %s | Status: %s | Departure: %s (%s) | Bus: %s | Route: %s | Segments: %s | Express routes: %s",
                    trip.getId(), companyId, trip.getStatus(), trip.getDepartureDate(),
                    trip.getTimezone(), busLabel, stopsSummary, segmentsSummary, expressSummary);

            toSave.add(buildChunk(companyId, "TRIP", trip.getId(),
                    "Trip " + stopsSummary + " (" + trip.getStatus() + ")", text));
        }

        if (!toSave.isEmpty()) {
            chunkRepository.saveAll(toSave);
        }

        return IngestResponse.builder()
                .tenantId(companyId)
                .chunksIndexed(toSave.size())
                .embeddingModel(geminiClient.getEmbeddingModel())
                .build();
    }

    private void ensureGlobalPoliciesIndexed() {
        if (chunkRepository.countByTenantId(GLOBAL_TENANT) > 0) {
            return;
        }
        List<KnowledgeChunk> policies = List.of(
                buildChunk(GLOBAL_TENANT, "POLICY", "bus-lock-rule",
                        "Bus Assignment & Lock Rule",
                        "A bus can only be assigned to one SCHEDULED or ACTIVE trip at a time. Trying to assign an already-booked bus returns BUS_ALREADY_ASSIGNED (409 Conflict)."),
                buildChunk(GLOBAL_TENANT, "POLICY", "trip-edit-rule",
                        "Trip Edit & Lifecycle Rules",
                        "Trips follow a strict state machine: SCHEDULED -> ACTIVE -> COMPLETED or CANCELLED. COMPLETED and CANCELLED trips cannot be edited. Segments are frozen after trip creation to protect ticket inventory."),
                buildChunk(GLOBAL_TENANT, "POLICY", "express-segments",
                        "Express Segments & Inventory",
                        "Express segments bundle consecutive route segments into a direct point-to-point fare (e.g., Tunis -> Sfax) with atomic compare-and-set seat/booking counters and multi-tenant company isolation."),
                buildChunk(GLOBAL_TENANT, "POLICY", "architecture-security",
                        "Platform Architecture & Security",
                        "E-Ticketing uses Spring Boot 3, MongoDB, Apache Kafka for async booking events, Angular 19 + Capacitor, JWT authentication, and strict multi-tenant company scoping via X-Company-Id."),
                buildChunk(GLOBAL_TENANT, "GUIDE", "assistant-capabilities",
                        "How to Create, Update & Manage Trips",
                        "This Operations AI Copilot is read-only and cannot directly create, edit, or delete trips. To create a new trip, go to Operations -> Trips -> New Trip, select an available bus, set the departure date/timezone, add stops and segment pricing, and save. To update a SCHEDULED trip, open it from the Trips list.")
        );
        chunkRepository.saveAll(policies);
    }

    private KnowledgeChunk buildChunk(String tenantId, String sourceType, String sourceId, String title, String content) {
        List<Double> embedding = geminiClient.embed(title + "\n" + content);
        return KnowledgeChunk.builder()
                .tenantId(tenantId)
                .sourceType(sourceType)
                .sourceId(sourceId)
                .title(title)
                .content(content)
                .embedding(embedding)
                .createdAt(Instant.now())
                .build();
    }

    private String formatSegment(SegmentType seg, Map<String, String> placeNames, String currency) {
        String fromId = TripPlaceRef.idOf(seg.getFromPlace());
        String toId = TripPlaceRef.idOf(seg.getToPlace());
        String from = fromId != null ? placeNames.getOrDefault(fromId, fromId) : "?";
        String to = toId != null ? placeNames.getOrDefault(toId, toId) : "?";
        return String.format("%s -> %s (%s %s, %d/%d booked)",
                from, to, seg.getBasePrice(), currency, seg.getBookedCount(), seg.getMaxBooking());
    }
}
