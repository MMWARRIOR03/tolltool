package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.PaymentStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Test class for message producer services.
 * Verifies that events are published correctly to RabbitMQ.
 */
@ExtendWith(MockitoExtension.class)
class MessageProducerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void testGPSEventPublisher_publishLocationUpdate() {
        GPSEventPublisher gpsEventPublisher = new GPSEventPublisher(rabbitTemplate);
        
        // Create test data
        LocationData locationData = new LocationData();
        locationData.setVehicleId("TEST_VEHICLE_001");
        locationData.setLatitude(new BigDecimal("28.6139"));
        locationData.setLongitude(new BigDecimal("77.2090"));
        locationData.setSpeed(new BigDecimal("60.0"));
        locationData.setTimestamp(LocalDateTime.now());
        locationData.setIsValid(true);
        
        TollZone tollZone = new TollZone();
        tollZone.setZoneName("Delhi-Gurgaon Highway");
        
        // Execute
        gpsEventPublisher.publishLocationUpdate(locationData, null, tollZone);
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("gps.location.update"),
            any(Object.class)
        );
    }

    @Test
    void testPaymentEventPublisher_publishPaymentSuccess() {
        PaymentEventPublisher paymentEventPublisher = new PaymentEventPublisher(rabbitTemplate);
        
        // Create test data
        TollTransaction tollTransaction = new TollTransaction();
        tollTransaction.setTransactionId(UUID.randomUUID());
        tollTransaction.setVehicleId("TEST_VEHICLE_001");
        tollTransaction.setTotalAmount(new BigDecimal("25.50"));
        tollTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        tollTransaction.setTransactionTime(LocalDateTime.now());
        
        // Execute
        paymentEventPublisher.publishPaymentSuccessEvent(tollTransaction, "UPI", "GATEWAY_TXN_001");
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("payment.exchange"),
            eq("payment.processed"),
            any(Object.class)
        );
    }

    @Test
    void testTollSystemEventPublisher_publishTollCalculated() {
        TollSystemEventPublisher tollSystemEventPublisher = new TollSystemEventPublisher(rabbitTemplate);
        
        // Create test data
        TollTransaction tollTransaction = new TollTransaction();
        tollTransaction.setTransactionId(UUID.randomUUID());
        tollTransaction.setVehicleId("TEST_VEHICLE_002");
        tollTransaction.setTotalAmount(new BigDecimal("15.75"));
        tollTransaction.setTransactionTime(LocalDateTime.now());
        
        // Execute
        tollSystemEventPublisher.publishTollCalculatedEvent(tollTransaction, null);
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("toll.calculated"),
            any(Object.class)
        );
    }

    @Test
    void testSystemAlertEventPublisher_publishDatabaseConnectionFailure() {
        SystemAlertEventPublisher systemAlertEventPublisher = new SystemAlertEventPublisher(rabbitTemplate);
        
        // Execute
        systemAlertEventPublisher.publishDatabaseConnectionFailureAlert(
            "PostgreSQL", "Connection timeout", 3
        );
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            contains("system.alert.database_connection_failure"),
            any(Object.class)
        );
    }

    @Test
    void testEventPublisherFacade_publishLocationUpdate() {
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
        
        // Create test data
        LocationData locationData = new LocationData();
        locationData.setVehicleId("TEST_VEHICLE_FACADE");
        locationData.setLatitude(new BigDecimal("28.6139"));
        locationData.setLongitude(new BigDecimal("77.2090"));
        locationData.setSpeed(new BigDecimal("50.0"));
        locationData.setTimestamp(LocalDateTime.now());
        locationData.setIsValid(true);
        
        TollZone tollZone = new TollZone();
        tollZone.setZoneName("Test Zone");
        
        // Execute
        facade.publishLocationUpdate(locationData, null, tollZone);
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("gps.location.update"),
            any(Object.class)
        );
    }

    @Test
    void testGPSEventPublisher_publishZoneEntry() {
        GPSEventPublisher gpsEventPublisher = new GPSEventPublisher(rabbitTemplate);
        
        // Create test data
        LocationData entryCoordinates = new LocationData();
        entryCoordinates.setLatitude(new BigDecimal("28.6139"));
        entryCoordinates.setLongitude(new BigDecimal("77.2090"));
        entryCoordinates.setSpeed(new BigDecimal("45.0"));
        entryCoordinates.setTimestamp(LocalDateTime.now());
        
        TollZone tollZone = new TollZone();
        tollZone.setZoneName("Entry Test Zone");
        
        // Execute
        gpsEventPublisher.publishZoneEntryEvent("TEST_VEHICLE_ENTRY", tollZone, entryCoordinates, LocalDateTime.now());
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            eq("gps.zone.entry"),
            any(Object.class)
        );
    }

    @Test
    void testPaymentEventPublisher_publishPaymentFailure() {
        PaymentEventPublisher paymentEventPublisher = new PaymentEventPublisher(rabbitTemplate);
        
        // Execute
        paymentEventPublisher.publishPaymentFailureEvent(
            "TXN_FAILED_001",
            "TEST_VEHICLE_FAILED",
            new BigDecimal("45.00"),
            "CREDIT_CARD",
            "Insufficient funds",
            1
        );
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("payment.exchange"),
            eq("payment.failed"),
            any(Object.class)
        );
    }

    @Test
    void testSystemAlertEventPublisher_publishHighCPUUsage() {
        SystemAlertEventPublisher systemAlertEventPublisher = new SystemAlertEventPublisher(rabbitTemplate);
        
        // Execute
        systemAlertEventPublisher.publishHighCPUUsageAlert(85.5, 80.0, 300);
        
        // Verify
        verify(rabbitTemplate, times(1)).convertAndSend(
            eq("toll.system.exchange"),
            contains("system.alert.high_cpu_usage"),
            any(Object.class)
        );
    }
}