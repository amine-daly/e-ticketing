package com.eticketing.app.kafka;

import com.eticketing.app.kafka.event.BookingEvent;
import com.eticketing.app.kafka.event.BookingEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingEventProducerTest {

    @Mock
    private KafkaTemplate<String, BookingEvent> kafkaTemplate;

    @Test
    void publishesBookingEventPartitionedByTripIdWhenEnabled() {
        when(kafkaTemplate.send(eq("eticketing.booking.events"), eq("trip-42"), any(BookingEvent.class)))
                .thenReturn(new CompletableFuture<>());

        BookingEventProducer producer = new BookingEventProducer(
                kafkaTemplate, "eticketing.booking.events", true);

        producer.publish(
                BookingEventType.BOOKING_CONFIRMED,
                "trip-42",
                null,
                "ticket-1",
                "REF-123",
                "company-1",
                1
        );

        ArgumentCaptor<BookingEvent> captor = ArgumentCaptor.forClass(BookingEvent.class);
        verify(kafkaTemplate).send(eq("eticketing.booking.events"), eq("trip-42"), captor.capture());

        BookingEvent sent = captor.getValue();
        assertNotNull(sent.eventId());
        assertNotNull(sent.occurredAt());
        assertEquals(BookingEventType.BOOKING_CONFIRMED, sent.eventType());
        assertEquals("trip-42", sent.tripId());
        assertEquals("ticket-1", sent.ticketId());
        assertEquals("REF-123", sent.ticketReference());
        assertEquals("company-1", sent.companyId());
        assertEquals(1, sent.seatCount());
    }

    @Test
    void skipsPublishingWhenKafkaIsDisabled() {
        BookingEventProducer producer = new BookingEventProducer(
                kafkaTemplate, "eticketing.booking.events", false);

        producer.publish(
                BookingEventType.HOLD_EXPIRED,
                "trip-42",
                "order-9",
                null,
                null,
                "company-1",
                3
        );

        verify(kafkaTemplate, never()).send(any(), any(), any());
    }
}
