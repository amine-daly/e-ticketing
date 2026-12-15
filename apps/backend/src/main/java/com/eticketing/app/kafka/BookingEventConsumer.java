package com.eticketing.app.kafka;

import com.eticketing.app.kafka.event.BookingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Demonstrates independent Kafka consumer groups reacting to the same
 * booking events topic without blocking the synchronous booking HTTP flow.
 */
@Component
public class BookingEventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(BookingEventConsumer.class);

    private final List<BookingEvent> receivedNotificationEvents = new CopyOnWriteArrayList<>();
    private final List<BookingEvent> receivedAuditEvents = new CopyOnWriteArrayList<>();

    @KafkaListener(
            topics = "${app.kafka.topics.booking-events:eticketing.booking.events}",
            groupId = "eticketing-notification-group"
    )
    public void onBookingEventForNotifications(
            BookingEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        LOG.info("[notification-group] Received {} for trip={} ticket={} (partition={}, offset={})",
                event.eventType(), event.tripId(), event.ticketId(), partition, offset);
        receivedNotificationEvents.add(event);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.booking-events:eticketing.booking.events}",
            groupId = "eticketing-audit-group"
    )
    public void onBookingEventForAudit(
            BookingEvent event,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset) {
        LOG.info("[audit-group] Recorded {} for trip={} order={} seats={} (partition={}, offset={})",
                event.eventType(), event.tripId(), event.orderId(), event.seatCount(), partition, offset);
        receivedAuditEvents.add(event);
    }

    public List<BookingEvent> getReceivedNotificationEvents() {
        return List.copyOf(receivedNotificationEvents);
    }

    public List<BookingEvent> getReceivedAuditEvents() {
        return List.copyOf(receivedAuditEvents);
    }

    public void clearRecordedEvents() {
        receivedNotificationEvents.clear();
        receivedAuditEvents.clear();
    }
}
