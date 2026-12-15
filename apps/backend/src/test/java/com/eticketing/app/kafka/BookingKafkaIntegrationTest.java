package com.eticketing.app.kafka;

import com.eticketing.app.kafka.event.BookingEvent;
import com.eticketing.app.kafka.event.BookingEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end Kafka round-trip test using an in-memory EmbeddedKafka broker
 * (no external Docker or MongoDB required).
 */
@SpringBootTest(
        classes = BookingKafkaIntegrationTest.KafkaTestConfig.class,
        properties = {
                "app.kafka.enabled=true",
                "app.kafka.topics.booking-events=eticketing.booking.events.test",
                "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
                "spring.kafka.producer.acks=all",
                "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
                "spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JsonSerializer",
                "spring.kafka.consumer.auto-offset-reset=earliest",
                "spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                "spring.kafka.consumer.value-deserializer=org.springframework.kafka.support.serializer.JsonDeserializer",
                "spring.kafka.consumer.properties.spring.json.trusted.packages=com.eticketing.app.kafka.event",
                "spring.kafka.listener.auto-startup=true"
        }
)
@EmbeddedKafka(partitions = 3, topics = {"eticketing.booking.events.test"})
@DirtiesContext
class BookingKafkaIntegrationTest {

    @Configuration
    @EnableAutoConfiguration(exclude = {
            MongoAutoConfiguration.class,
            MongoDataAutoConfiguration.class,
            MongoRepositoriesAutoConfiguration.class
    })
    @Import({KafkaTopicsConfig.class, BookingEventProducer.class, BookingEventConsumer.class})
    static class KafkaTestConfig {
    }

    @Autowired
    private BookingEventProducer producer;

    @Autowired
    private BookingEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer.clearRecordedEvents();
    }

    @Test
    void producerPublishesAndBothConsumerGroupsReceiveEvent() throws InterruptedException {
        producer.publish(
                BookingEventType.BOOKING_CONFIRMED,
                "trip-embedded-1",
                "order-100",
                "ticket-200",
                "REF-EMBED",
                "company-tn",
                2
        );

        long deadline = System.currentTimeMillis() + Duration.ofSeconds(10).toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (!consumer.getReceivedNotificationEvents().isEmpty()
                    && !consumer.getReceivedAuditEvents().isEmpty()) {
                break;
            }
            Thread.sleep(100);
        }

        List<BookingEvent> notifications = consumer.getReceivedNotificationEvents();
        List<BookingEvent> audits = consumer.getReceivedAuditEvents();

        assertEquals(1, notifications.size(), "notification consumer group should receive 1 event");
        assertEquals(1, audits.size(), "audit consumer group should receive 1 event");
        assertTrue(notifications.get(0).tripId().equals("trip-embedded-1"));
        assertEquals(BookingEventType.BOOKING_CONFIRMED, notifications.get(0).eventType());
        assertEquals(2, audits.get(0).seatCount());
    }
}
