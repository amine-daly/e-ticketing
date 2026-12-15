package com.eticketing.app.kafka.event;

/**
 * Domain event types emitted on the booking events Kafka topic.
 */
public enum BookingEventType {
    BOOKING_CONFIRMED,
    BOOKING_CANCELLED,
    HOLD_EXPIRED,
    TICKET_BOARDED
}
