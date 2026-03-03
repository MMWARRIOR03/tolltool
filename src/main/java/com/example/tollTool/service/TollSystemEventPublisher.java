package com.example.tollTool.service;

import com.example.tollTool.dto.event.*;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.RouteSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for publishing toll system events to RabbitMQ.
 * Handles GPS location updates, toll calculations, payment processing,
 * and trip completion events.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TollSystemEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publish a GPS location update event
     * @param locationData the GPS location data
     * @param previousZone the previous toll zone (if any)
     * @param currentZone the current toll zone (if any)
     */
    public void publishLocationUpdateEvent(LocationData locationData, String previousZone, String currentZone) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("LOCATION_UPDATE")
                .vehicleId(locationData.getVehicleId())
                .source("GPSProcessingService")
                .latitude(locationData.getLatitude())
                .longitude(locationData.getLongitude())
                .speed(locationData.getSpeed() != null ? locationData.getSpeed() : BigDecimal.ZERO)
                .previousZone(previousZone)
                .currentZone(currentZone)
                .timestamp(locationData.getTimestamp())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.debug("Published location update event: vehicleId={}, lat={}, lon={}, zone={}", 
                    locationData.getVehicleId(), locationData.getLatitude(), 
                    locationData.getLongitude(), currentZone);

        } catch (Exception e) {
            log.error("Failed to publish location update event for vehicle: {}", 
                    locationData.getVehicleId(), e);
        }
    }

    /**
     * Publish a toll calculated event
     * @param tollTransaction the toll transaction that was calculated
     * @param routeSegment the route segment for which toll was calculated
     */
    public void publishTollCalculatedEvent(TollTransaction tollTransaction, RouteSegment routeSegment) {
        try {
            TollCalculatedEvent event = TollCalculatedEvent.builder()
                .eventType("TOLL_CALCULATED")
                .vehicleId(tollTransaction.getVehicleId())
                .source("TollCalculationService")
                .transactionId(tollTransaction.getTransactionId().toString())
                .amount(tollTransaction.getTotalAmount())
                .routeSegmentId(routeSegment != null ? routeSegment.getSegmentId().toString() : null)
                .timestamp(tollTransaction.getTransactionTime())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published toll calculated event: transactionId={}, vehicleId={}, amount={}", 
                    tollTransaction.getTransactionId(), tollTransaction.getVehicleId(), 
                    tollTransaction.getTotalAmount());

        } catch (Exception e) {
            log.error("Failed to publish toll calculated event for transaction: {}", 
                    tollTransaction.getTransactionId(), e);
        }
    }

    /**
     * Publish a payment processed event
     * @param transactionId the transaction ID
     * @param vehicleId the vehicle ID
     * @param amount the payment amount
     * @param paymentStatus the payment status (SUCCESS, FAILED, PENDING)
     */
    public void publishPaymentProcessedEvent(String transactionId, String vehicleId, 
                                           BigDecimal amount, String paymentStatus) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_PROCESSED")
                .vehicleId(vehicleId)
                .source("PaymentService")
                .transactionId(transactionId)
                .amount(amount)
                .paymentStatus(paymentStatus)
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published payment processed event: transactionId={}, vehicleId={}, status={}, amount={}", 
                    transactionId, vehicleId, paymentStatus, amount);

        } catch (Exception e) {
            log.error("Failed to publish payment processed event for transaction: {}", transactionId, e);
        }
    }

    /**
     * Publish a trip completed event
     * @param tollTransaction the completed toll transaction
     * @param routeSegment the route segment that was completed
     * @param userId the user ID associated with the vehicle
     */
    public void publishTripCompletedEvent(TollTransaction tollTransaction, RouteSegment routeSegment, String userId) {
        try {
            TripCompletedEvent event = TripCompletedEvent.builder()
                .eventType("TRIP_COMPLETED")
                .vehicleId(tollTransaction.getVehicleId())
                .source("TollCalculationService")
                .transactionId(tollTransaction.getTransactionId().toString())
                .routeSegmentId(routeSegment != null ? routeSegment.getSegmentId().toString() : null)
                .tollAmount(tollTransaction.getTotalAmount())
                .distanceKm(routeSegment != null ? routeSegment.getDistanceKm() : BigDecimal.ZERO)
                .tollZoneName(routeSegment != null ? routeSegment.getTollZoneId().toString() : null)
                .entryPoint(routeSegment != null ? formatCoordinates(routeSegment.getEntryPoint()) : null)
                .exitPoint(routeSegment != null ? formatCoordinates(routeSegment.getExitPoint()) : null)
                .userId(userId)
                .timestamp(tollTransaction.getTransactionTime())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published trip completed event: transactionId={}, vehicleId={}, userId={}, amount={}", 
                    tollTransaction.getTransactionId(), tollTransaction.getVehicleId(), 
                    userId, tollTransaction.getTotalAmount());

        } catch (Exception e) {
            log.error("Failed to publish trip completed event for transaction: {}", 
                    tollTransaction.getTransactionId(), e);
        }
    }

    /**
     * Publish a low balance event
     * @param userId the user ID with low balance
     * @param vehicleId the vehicle ID
     * @param currentBalance the current account balance
     * @param threshold the low balance threshold
     */
    public void publishLowBalanceEvent(String userId, String vehicleId, BigDecimal currentBalance, BigDecimal threshold) {
        try {
            LowBalanceEvent event = LowBalanceEvent.builder()
                .eventType("LOW_BALANCE")
                .vehicleId(vehicleId)
                .source("BalanceMonitoringService")
                .userId(userId)
                .currentBalance(currentBalance)
                .threshold(threshold)
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published low balance event: userId={}, vehicleId={}, balance={}, threshold={}", 
                    userId, vehicleId, currentBalance, threshold);

        } catch (Exception e) {
            log.error("Failed to publish low balance event for user: {}", userId, e);
        }
    }

    /**
     * Publish a batch location update event for multiple GPS points
     * @param vehicleId the vehicle ID
     * @param locationCount number of locations processed
     * @param processingTimeMs time taken to process the batch
     * @param metadata additional processing metadata
     */
    public void publishBatchLocationProcessedEvent(String vehicleId, int locationCount, 
                                                 long processingTimeMs, Map<String, Object> metadata) {
        try {
            Map<String, Object> eventMetadata = new HashMap<>();
            eventMetadata.put("locationCount", locationCount);
            eventMetadata.put("processingTimeMs", processingTimeMs);
            eventMetadata.put("batchProcessed", true);
            if (metadata != null) {
                eventMetadata.putAll(metadata);
            }

            // Create a generic location update event for batch processing
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("LOCATION_UPDATE")
                .vehicleId(vehicleId)
                .source("BatchLocationDataService")
                .latitude(BigDecimal.ZERO) // Placeholder for batch event
                .longitude(BigDecimal.ZERO) // Placeholder for batch event
                .speed(BigDecimal.ZERO)
                .previousZone("BATCH_PROCESSING")
                .currentZone("BATCH_PROCESSING")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.batch.processed", // Special routing key for batch events
                event
            );

            log.info("Published batch location processed event: vehicleId={}, count={}, processingTime={}ms", 
                    vehicleId, locationCount, processingTimeMs);

        } catch (Exception e) {
            log.error("Failed to publish batch location processed event for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Publish a system alert event for critical system issues
     * @param alertType the type of alert (GPS_FAILURE, PAYMENT_GATEWAY_DOWN, etc.)
     * @param severity severity level (1-10)
     * @param message alert message
     * @param metadata additional alert metadata
     */
    public void publishSystemAlertEvent(String alertType, int severity, String message, Map<String, Object> metadata) {
        try {
            Map<String, Object> alertData = new HashMap<>();
            alertData.put("alertType", alertType);
            alertData.put("severity", severity);
            alertData.put("message", message);
            alertData.put("timestamp", LocalDateTime.now());
            if (metadata != null) {
                alertData.putAll(metadata);
            }

            // Use a generic location update event structure for system alerts
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("SYSTEM_ALERT")
                .vehicleId("SYSTEM")
                .source("TollSystemEventPublisher")
                .latitude(BigDecimal.ZERO)
                .longitude(BigDecimal.ZERO)
                .speed(BigDecimal.ZERO)
                .previousZone(alertType)
                .currentZone("ALERT")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                "toll.system.exchange",
                "system.alert." + alertType.toLowerCase(),
                event
            );

            log.warn("Published system alert event: type={}, severity={}, message={}", 
                    alertType, severity, message);

        } catch (Exception e) {
            log.error("Failed to publish system alert event: type={}, message={}", alertType, message, e);
        }
    }

    /**
     * Format coordinates as a string for display purposes
     * @param coordinates the coordinates object (assuming it has lat/lon properties)
     * @return formatted coordinate string
     */
    private String formatCoordinates(Object coordinates) {
        if (coordinates == null) {
            return null;
        }
        // This is a placeholder implementation - would need to be adapted based on actual Coordinates class
        return coordinates.toString();
    }
}