package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.RouteSegment;
import com.example.tollTool.entity.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Integration test for event publisher services.
 * Tests the message publishing functionality without requiring a running RabbitMQ instance.
 */
@SpringBootTest
@TestPropertySource(properties = {
    "spring.rabbitmq.host=localhost",
    "spring.rabbitmq.port=5672",
    "spring.rabbitmq.username=guest",
    "spring.rabbitmq.password=guest"
})
class EventPublisherIntegrationTest {

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void testGPSEventPublisher() {
        GPSEventPublisher gpsEventPublisher = new GPSEventPublisher(rabbitTemplate);
        
        // Test location update event
        LocationData locationData = new LocationData();
        locationData.setVehicleId("TEST_VEHICLE_001");
        locationData.setLatitude(new BigDecimal("28.6139"));
        locationData.setLongitude(new BigDecimal("77.2090"));
        locationData.setSpeed(new BigDecimal("60.0"));
        locationData.setTimestamp(LocalDateTime.now());
        locationData.setIsValid(true);
        
        TollZone tollZone = new TollZone();
        tollZone.setZoneName("Delhi-Gurgaon Highway");
        
        gpsEventPublisher.publishLocationUpdate(locationData, null, tollZone);
        
        // Verify that RabbitTemplate was called
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("gps.location.update"),
            any(Object.class)
        );
    }

    @Test
    void testPaymentEventPublisher() {
        PaymentEventPublisher paymentEventPublisher = new PaymentEventPublisher(rabbitTemplate);
        
        // Test payment success event
        TollTransaction tollTransaction = new TollTransaction();
        tollTransaction.setTransactionId(UUID.randomUUID());
        tollTransaction.setVehicleId("TEST_VEHICLE_001");
        tollTransaction.setTotalAmount(new BigDecimal("25.50"));
        tollTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        tollTransaction.setTransactionTime(LocalDateTime.now());
        
        paymentEventPublisher.publishPaymentSuccessEvent(tollTransaction, "UPI", "GATEWAY_TXN_001");
        
        // Verify that RabbitTemplate was called
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("payment.exchange"),
            eq("payment.processed"),
            any(Object.class)
        );
    }

    @Test
    void testTollSystemEventPublisher() {
        TollSystemEventPublisher tollSystemEventPublisher = new TollSystemEventPublisher(rabbitTemplate);
        
        // Test toll calculated event
        TollTransaction tollTransaction = new TollTransaction();
        tollTransaction.setTransactionId(UUID.randomUUID());
        tollTransaction.setVehicleId("TEST_VEHICLE_002");
        tollTransaction.setTotalAmount(new BigDecimal("15.75"));
        tollTransaction.setTransactionTime(LocalDateTime.now());
        
        RouteSegment routeSegment = new RouteSegment();
        routeSegment.setSegmentId(UUID.randomUUID());
        routeSegment.setDistanceKm(new BigDecimal("12.5"));
        
        tollSystemEventPublisher.publishTollCalculatedEvent(tollTransaction, routeSegment);
        
        // Verify that RabbitTemplate was called
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("toll.calculated"),
            any(Object.class)
        );
    }

    @Test
    void testSystemAlertEventPublisher() {
        SystemAlertEventPublisher systemAlertEventPublisher = new SystemAlertEventPublisher(rabbitTemplate);
        
        // Test database connection failure alert
        systemAlertEventPublisher.publishDatabaseConnectionFailureAlert(
            "PostgreSQL", "Connection timeout", 3
        );
        
        // Verify that RabbitTemplate was called
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            contains("system.alert.database_connection_failure"),
            any(Object.class)
        );
    }

    @Test
    void testEventPublisherFacade() {
        TollSystemEventPublisher tollSystemEventPublisher = new TollSystemEventPublisher(rabbitTemplate);
        GPSEventPublisher gpsEventPublisher = new GPSEventPublisher(rabbitTemplate);
        PaymentEventPublisher paymentEventPublisher = new PaymentEventPublisher(rabbitTemplate);
        FraudEventPublisher fraudEventPublisher = new FraudEventPublisher(rabbitTemplate);
        SystemAlertEventPublisher systemAlertEventPublisher = new SystemAlertEventPublisher(rabbitTemplate);
        
        EventPublisherFacade facade = new EventPublisherFacade(
            tollSystemEventPublisher,
            gpsEventPublisher,
            paymentEventPublisher,
            fraudEventPublisher,
            systemAlertEventPublisher
        );
        
        // Test complete toll transaction workflow
        TollTransaction tollTransaction = new TollTransaction();
        tollTransaction.setTransactionId(UUID.randomUUID());
        tollTransaction.setVehicleId("TEST_VEHICLE_WORKFLOW");
        tollTransaction.setTotalAmount(new BigDecimal("30.00"));
        tollTransaction.setTransactionTime(LocalDateTime.now());
        
        RouteSegment routeSegment = new RouteSegment();
        routeSegment.setSegmentId(UUID.randomUUID());
        routeSegment.setDistanceKm(new BigDecimal("20.0"));
        routeSegment.setTollZoneId(UUID.randomUUID());
        
        facade.publishTollTransactionWorkflow(
            tollTransaction, routeSegment, "USER_001", "UPI", "GATEWAY_WORKFLOW_001"
        );
        
        // Verify that multiple events were published
        verify(rabbitTemplate, times(3)).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    @Test
    void testBatchGPSProcessing() {
        GPSEventPublisher gpsEventPublisher = new GPSEventPublisher(rabbitTemplate);
        
        // Create test location data list
        List<LocationData> locationDataList = Arrays.asList(
            createLocationData("TEST_VEHICLE_BATCH", 28.6139, 77.2090, true),
            createLocationData("TEST_VEHICLE_BATCH", 28.6140, 77.2091, true),
            createLocationData("TEST_VEHICLE_BATCH", 28.6141, 77.2092, false) // Invalid location
        );
        
        gpsEventPublisher.publishBatchGPSProcessingEvent(
            "TEST_VEHICLE_BATCH", locationDataList, 150L, 2, 1
        );
        
        // Verify that RabbitTemplate was called
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("gps.batch.processed"),
            any(Object.class)
        );
    }

    @Test
    void testGPSValidationFailure() {
        GPSEventPublisher gpsEventPublisher = new GPSEventPublisher(rabbitTemplate);
        
        LocationData invalidLocationData = createLocationData("TEST_VEHICLE_INVALID", 0.0, 0.0, false);
        List<String> validationErrors = Arrays.asList(
            "Invalid coordinates: lat=0.0, lon=0.0",
            "GPS accuracy below threshold"
        );
        
        gpsEventPublisher.publishGPSValidationFailureEvent(
            "TEST_VEHICLE_INVALID", invalidLocationData, validationErrors
        );
        
        // Verify that RabbitTemplate was called
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("gps.validation.failed"),
            any(Object.class)
        );
    }

    @Test
    void testPaymentFailureWithRetry() {
        EventPublisherFacade facade = createEventPublisherFacade();
        
        facade.publishFailedPaymentWithRetry(
            "TXN_FAILED_001",
            "TEST_VEHICLE_FAILED",
            new BigDecimal("45.00"),
            "CREDIT_CARD",
            "Insufficient funds",
            1,
            LocalDateTime.now().plusMinutes(5)
        );
        
        // Verify that both failure and retry events were published
        verify(rabbitTemplate, times(2)).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    private LocationData createLocationData(String vehicleId, double lat, double lon, boolean isValid) {
        LocationData locationData = new LocationData();
        locationData.setVehicleId(vehicleId);
        locationData.setLatitude(BigDecimal.valueOf(lat));
        locationData.setLongitude(BigDecimal.valueOf(lon));
        locationData.setSpeed(BigDecimal.valueOf(50.0));
        locationData.setTimestamp(LocalDateTime.now());
        locationData.setIsValid(isValid);
        return locationData;
    }

    private EventPublisherFacade createEventPublisherFacade() {
        return new EventPublisherFacade(
            new TollSystemEventPublisher(rabbitTemplate),
            new GPSEventPublisher(rabbitTemplate),
            new PaymentEventPublisher(rabbitTemplate),
            new FraudEventPublisher(rabbitTemplate),
            new SystemAlertEventPublisher(rabbitTemplate)
        );
    }
}