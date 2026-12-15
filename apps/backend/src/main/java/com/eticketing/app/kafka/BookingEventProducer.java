package com.eticketing.app.kafka;

import com.eticketing.app.kafka.event.BookingEvent;
import com.eticketing.app.kafka.event.BookingEventType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Publishes booking lifecycle events to Kafka partitioned by {@code tripId}.
 * Using {@code tripId} as the message key preserves per-trip event ordering
 * while allowing multiple consumer instances to process different trips in parallel.
 */
@Service
public class BookingEventProducer {

    private static final Logger LOG = LoggerFactory.getLogger(BookingEventProducer.class);

    private final KafkaTemplate<String, BookingEvent> kafkaTemplate;
    private final String bookingEventsTopic;
    private final boolean kafkaEnabled;

    public BookingEventProducer(
            @Autowired(required = false) KafkaTemplate<String, BookingEvent> kafkaTemplate,
            @Value("${app.kafka.topics.booking-events:eticketing.booking.events}") String bookingEventsTopic,
            @Value("${app.kafka.enabled:false}") boolean kafkaEnabled) {
        this.kafkaTemplate = kafkaTemplate;
        this.bookingEventsTopic = bookingEventsTopic;
        this.kafkaEnabled = kafkaEnabled;
    }

    public void publish(
            BookingEventType eventType,
            String tripId,
            String orderId,
            String ticketId,
            String ticketReference,
            String companyId,
            int seatCount) {
        BookingEvent event = new BookingEvent(
                UUID.randomUUID().toString(),
                eventType,
                Instant.now(),
                tripId,
                orderId,
                ticketId,
                ticketReference,
                companyId,
                seatCount
        );

        if (!kafkaEnabled || kafkaTemplate == null) {
            LOG.debug("Kafka disabled; skipping publish for {} (tripId={}, ticketId={}, orderId={})",
                    eventType, tripId, ticketId, orderId);
            return;
        }

        String partitionKey = tripId != null && !tripId.isBlank() ? tripId : event.eventId();
        kafkaTemplate.send(bookingEventsTopic, partitionKey, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        LOG.error("Failed to publish {} event {} to topic {}", eventType, event.eventId(), bookingEventsTopic, ex);
                    } else if (result != null && result.getRecordMetadata() != null) {
                        LOG.info("Published {} event {} to topic={} partition={} offset={}",
                                eventType,
                                event.eventId(),
                                result.getRecordMetadata().topic(),
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}
