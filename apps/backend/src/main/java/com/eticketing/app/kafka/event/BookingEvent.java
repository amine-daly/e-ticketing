package com.eticketing.app.kafka.event;

import java.time.Instant;

/**
 * Immutable domain event published to Kafka for booking lifecycle transitions.
 */
public record BookingEvent(
        String eventId,
        BookingEventType eventType,
        Instant occurredAt,
        String tripId,
        String orderId,
        String ticketId,
        String ticketReference,
        String companyId,
        int seatCount
) {
}
