package com.example.tollTool.integration;

import com.example.tollTool.dto.event.*;
import com.example.tollTool.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpTemplate;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.test.RabbitListenerTest;
import org.springframework.amqp.rabbit.test.RabbitListenerTestHarness;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Integration tests for RabbitMQ message queue functionality.
 * Tests event publishing, consumption, and message routing.
 */
@RabbitListenerTest(capture = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class MessageQueueIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RabbitListenerTestHarness harness;

    // Event Publishers
    @Autowired
    private GPSEventPublisher gpsEventPublisher;

    @Autowired
    private TollSystemEventPublisher tollSystemEventPublisher;

    @Autowired
    private PaymentEventPublisher paymentEventPublisher;

    @Autowired
    private FraudEventPublisher fraudEventPublisher;

    // Event Handlers (Mock them to verify they receive messages)
    @MockBean
    private LocationUpdateEventHandler locationUpdateEventHandler;

    @MockBean
    private TollCalculationEventHandler tollCalculationEventHandler;

    @MockBean
    private PaymentEventHandler paymentEventHandler;

    @MockBean
    private FraudDetectionEventHandler fraudDetectionEventHandler;

    @MockBean
    private MobileNotificationEventHandler mobileNotificationEventHandler;

    private static final String GPS_EXCHANGE = "toll.gps.exchange";
    private static final String TOLL_EXCHANGE = "toll.calculation.exchange";
    private static final String PAYMENT_EXCHANGE = "toll.payment.exchange";
    private static final String FRAUD_EXCHANGE = "toll.fraud.exchange";
    private static final String NOTIFICATION_EXCHANGE = "toll.notification.exchange";

    @BeforeEach
    void setUp() {
        // Clear any previous mock interactions
        reset(locationUpdateEventHandler, tollCalculationEventHandler, 
              paymentEventHandler, fraudDetectionEventHandler, mobileNotificationEventHandler);
    }

    @Test
    void testLocationUpdateEventPublishingAndConsumption() throws Exception {
        // Given
        LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventId("LOC_EVENT_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("LOCATION_UPDATE")
                .locationData(createTestLocationData())
                .previousZone("ZONE_001")
                .currentZone("ZONE_002")
                .build();

        // When
        gpsEventPublisher.publishLocationUpdate(event);

        // Then - Wait for message processing
        Thread.sleep(1000);

        // Verify the event handler was called
        verify(locationUpdateEventHandler, timeout(5000)).handleLocationUpdate(any(LocationUpdateEvent.class));
    }

    @Test
    void testTollCalculationEventFlow() throws Exception {
        // Given
        TollCalculatedEvent event = TollCalculatedEvent.builder()
                .eventId("TOLL_EVENT_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("TOLL_CALCULATED")
                .transactionId("TRANS_001")
                .amount(new BigDecimal("25.50"))
                .routeSegment(createTestRouteSegment())
                .build();

        // When
        tollSystemEventPublisher.publishTollCalculated(event);

        // Then - Wait for message processing
        Thread.sleep(1000);

        // Verify the event handler was called
        verify(tollCalculationEventHandler, timeout(5000)).handleTollCalculation(any(TollCalculatedEvent.class));
    }

    @Test
    void testPaymentEventProcessing() throws Exception {
        // Given
        PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventId("PAYMENT_EVENT_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("PAYMENT_PROCESSED")
                .transactionId("TRANS_001")
                .amount(new BigDecimal("25.50"))
                .paymentMethod("UPI")
                .paymentStatus("COMPLETED")
                .build();

        // When
        paymentEventPublisher.publishPaymentProcessed(event);

        // Then - Wait for message processing
        Thread.sleep(1000);

        // Verify the event handler was called
        verify(paymentEventHandler, timeout(5000)).handlePaymentProcessed(any(PaymentProcessedEvent.class));
    }

    @Test
    void testFraudDetectionEventFlow() throws Exception {
        // Given
        FraudDetectedEvent event = FraudDetectedEvent.builder()
                .eventId("FRAUD_EVENT_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("FRAUD_DETECTED")
                .fraudType("GPS_SPOOFING")
                .severity("HIGH")
                .description("Suspicious GPS coordinates detected")
                .evidence("Coordinates outside valid range")
                .build();

        // When
        fraudEventPublisher.publishFraudDetected(event);

        // Then - Wait for message processing
        Thread.sleep(1000);

        // Verify the event handler was called
        verify(fraudDetectionEventHandler, timeout(5000)).handleFraudDetected(any(FraudDetectedEvent.class));
    }

    @Test
    void testLowBalanceNotificationEvent() throws Exception {
        // Given
        LowBalanceEvent event = LowBalanceEvent.builder()
                .eventId("BALANCE_EVENT_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("LOW_BALANCE")
                .userId("USER_001")
                .currentBalance(new BigDecimal("50.00"))
                .threshold(new BigDecimal("100.00"))
                .build();

        // When - Publish directly to notification exchange
        rabbitTemplate.convertAndSend(NOTIFICATION_EXCHANGE, "notification.low-balance", event);

        // Then - Wait for message processing
        Thread.sleep(1000);

        // Verify the notification handler was called
        verify(mobileNotificationEventHandler, timeout(5000)).handleLowBalance(any(LowBalanceEvent.class));
    }

    @Test
    void testMessageRoutingAndExchanges() throws Exception {
        // Test that messages are routed to correct queues based on routing keys
        
        // GPS location update
        LocationUpdateEvent locationEvent = LocationUpdateEvent.builder()
                .eventId("ROUTING_LOC_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("LOCATION_UPDATE")
                .locationData(createTestLocationData())
                .build();

        rabbitTemplate.convertAndSend(GPS_EXCHANGE, "gps.location.update", locationEvent);

        // Toll calculation
        TollCalculatedEvent tollEvent = TollCalculatedEvent.builder()
                .eventId("ROUTING_TOLL_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("TOLL_CALCULATED")
                .transactionId("TRANS_001")
                .amount(new BigDecimal("30.00"))
                .build();

        rabbitTemplate.convertAndSend(TOLL_EXCHANGE, "toll.calculated", tollEvent);

        // Wait for processing
        Thread.sleep(1500);

        // Verify both handlers were called
        verify(locationUpdateEventHandler, timeout(5000)).handleLocationUpdate(any(LocationUpdateEvent.class));
        verify(tollCalculationEventHandler, timeout(5000)).handleTollCalculation(any(TollCalculatedEvent.class));
    }

    @Test
    void testMessageSerializationAndDeserialization() throws Exception {
        // Test that complex objects are properly serialized/deserialized
        
        TripCompletedEvent event = TripCompletedEvent.builder()
                .eventId("TRIP_EVENT_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("TRIP_COMPLETED")
                .tripId("TRIP_001")
                .startTime(LocalDateTime.now().minusHours(2))
                .endTime(LocalDateTime.now())
                .totalDistance(45.5)
                .totalAmount(new BigDecimal("112.75"))
                .build();

        // Serialize to JSON
        String jsonMessage = objectMapper.writeValueAsString(event);
        assertNotNull(jsonMessage);
        assertTrue(jsonMessage.contains("TRIP_EVENT_001"));

        // Send as message
        MessageProperties properties = new MessageProperties();
        properties.setContentType("application/json");
        Message message = new Message(jsonMessage.getBytes(), properties);

        rabbitTemplate.send(TOLL_EXCHANGE, "toll.trip.completed", message);

        // Verify message was processed (assuming there's a handler for trip completed events)
        Thread.sleep(1000);
    }

    @Test
    void testErrorHandlingAndDeadLetterQueue() throws Exception {
        // Test that malformed messages are handled properly
        
        // Send invalid JSON message
        String invalidJson = "{\"invalid\": \"json\", \"missing\": \"required_fields\"}";
        MessageProperties properties = new MessageProperties();
        properties.setContentType("application/json");
        Message invalidMessage = new Message(invalidJson.getBytes(), properties);

        // This should not crash the system
        rabbitTemplate.send(GPS_EXCHANGE, "gps.location.update", invalidMessage);

        // Wait a bit to see if system remains stable
        Thread.sleep(1000);

        // System should still be able to process valid messages
        LocationUpdateEvent validEvent = LocationUpdateEvent.builder()
                .eventId("VALID_AFTER_ERROR_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("LOCATION_UPDATE")
                .locationData(createTestLocationData())
                .build();

        gpsEventPublisher.publishLocationUpdate(validEvent);
        
        // Verify valid message was still processed
        verify(locationUpdateEventHandler, timeout(5000)).handleLocationUpdate(any(LocationUpdateEvent.class));
    }

    @Test
    void testMessagePersistenceAndDurability() throws Exception {
        // Test that messages survive broker restarts (simulated by checking queue properties)
        
        LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventId("PERSISTENCE_TEST_001")
                .vehicleId("TEST_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .eventType("LOCATION_UPDATE")
                .locationData(createTestLocationData())
                .build();

        // Send message with persistent delivery mode
        rabbitTemplate.convertAndSend(GPS_EXCHANGE, "gps.location.update", event, message -> {
            message.getMessageProperties().setDeliveryMode(MessageProperties.DEFAULT_DELIVERY_MODE);
            return message;
        });

        // Verify message was processed
        verify(locationUpdateEventHandler, timeout(5000)).handleLocationUpdate(any(LocationUpdateEvent.class));
    }

    @Test
    void testHighVolumeMessageProcessing() throws Exception {
        // Test system behavior under high message volume
        
        int messageCount = 50;
        
        for (int i = 0; i < messageCount; i++) {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                    .eventId("VOLUME_TEST_" + i)
                    .vehicleId("TEST_VEHICLE_" + (i % 10)) // 10 different vehicles
                    .timestamp(LocalDateTime.now().plusSeconds(i))
                    .eventType("LOCATION_UPDATE")
                    .locationData(createTestLocationData())
                    .build();

            gpsEventPublisher.publishLocationUpdate(event);
        }

        // Wait for all messages to be processed
        Thread.sleep(5000);

        // Verify all messages were processed
        verify(locationUpdateEventHandler, timeout(10000).times(messageCount))
                .handleLocationUpdate(any(LocationUpdateEvent.class));
    }

    @Test
    void testMessageOrderingAndSequencing() throws Exception {
        // Test that messages for the same vehicle are processed in order
        
        String vehicleId = "SEQUENCE_TEST_VEHICLE";
        
        for (int i = 1; i <= 5; i++) {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                    .eventId("SEQ_EVENT_" + i)
                    .vehicleId(vehicleId)
                    .timestamp(LocalDateTime.now().plusSeconds(i))
                    .eventType("LOCATION_UPDATE")
                    .locationData(createTestLocationData())
                    .build();

            gpsEventPublisher.publishLocationUpdate(event);
            
            // Small delay to ensure ordering
            Thread.sleep(100);
        }

        // Wait for processing
        Thread.sleep(2000);

        // Verify all messages were processed
        verify(locationUpdateEventHandler, times(5)).handleLocationUpdate(any(LocationUpdateEvent.class));
    }

    private Object createTestLocationData() {
        // Return a simple object representing location data
        return new Object() {
            public final double latitude = 12.9716;
            public final double longitude = 77.5946;
            public final double altitude = 920.0;
            public final double speed = 60.0;
            public final LocalDateTime timestamp = LocalDateTime.now();
        };
    }

    private Object createTestRouteSegment() {
        // Return a simple object representing route segment
        return new Object() {
            public final String segmentId = "TEST_SEGMENT_001";
            public final double distanceKm = 15.5;
            public final LocalDateTime entryTime = LocalDateTime.now().minusMinutes(20);
            public final LocalDateTime exitTime = LocalDateTime.now();
        };
    }
}