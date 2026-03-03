package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.RouteSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Facade service that provides a unified interface for publishing all types of events
 * in the toll system. This service delegates to specialized event publishers.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventPublisherFacade {

    private final TollSystemEventPublisher tollSystemEventPublisher;
    private final GPSEventPublisher gpsEventPublisher;
    private final PaymentEventPublisher paymentEventPublisher;
    private final FraudEventPublisher fraudEventPublisher;
    private final SystemAlertEventPublisher systemAlertEventPublisher;

    // GPS-related event publishing methods

    /**
     * Publish a GPS location update event
     */
    public void publishLocationUpdate(LocationData locationData, TollZone previousZone, TollZone currentZone) {
        gpsEventPublisher.publishLocationUpdate(locationData, previousZone, currentZone);
    }

    /**
     * Publish a zone entry event
     */
    public void publishZoneEntry(String vehicleId, TollZone tollZone, LocationData entryCoordinates, LocalDateTime timestamp) {
        gpsEventPublisher.publishZoneEntryEvent(vehicleId, tollZone, entryCoordinates, timestamp);
    }

    /**
     * Publish a zone exit event
     */
    public void publishZoneExit(String vehicleId, TollZone tollZone, LocationData exitCoordinates, LocalDateTime timestamp) {
        gpsEventPublisher.publishZoneExitEvent(vehicleId, tollZone, exitCoordinates, timestamp);
    }

    /**
     * Publish a batch GPS processing event
     */
    public void publishBatchGPSProcessing(String vehicleId, List<LocationData> locationDataList, 
                                        long processingTimeMs, int validLocations, int invalidLocations) {
        gpsEventPublisher.publishBatchGPSProcessingEvent(vehicleId, locationDataList, 
                                                        processingTimeMs, validLocations, invalidLocations);
    }

    /**
     * Publish a GPS validation failure event
     */
    public void publishGPSValidationFailure(String vehicleId, LocationData locationData, List<String> validationErrors) {
        gpsEventPublisher.publishGPSValidationFailureEvent(vehicleId, locationData, validationErrors);
    }

    /**
     * Publish a GPS signal lost event
     */
    public void publishGPSSignalLost(String vehicleId, LocationData lastKnownLocation, long signalLostDurationSeconds) {
        gpsEventPublisher.publishGPSSignalLostEvent(vehicleId, lastKnownLocation, signalLostDurationSeconds);
    }

    /**
     * Publish a GPS signal restored event
     */
    public void publishGPSSignalRestored(String vehicleId, LocationData restoredLocation, long signalLostDurationSeconds) {
        gpsEventPublisher.publishGPSSignalRestoredEvent(vehicleId, restoredLocation, signalLostDurationSeconds);
    }

    // Toll calculation and trip-related event publishing methods

    /**
     * Publish a toll calculated event
     */
    public void publishTollCalculated(TollTransaction tollTransaction, RouteSegment routeSegment) {
        tollSystemEventPublisher.publishTollCalculatedEvent(tollTransaction, routeSegment);
    }

    /**
     * Publish a trip completed event
     */
    public void publishTripCompleted(TollTransaction tollTransaction, RouteSegment routeSegment, String userId) {
        tollSystemEventPublisher.publishTripCompletedEvent(tollTransaction, routeSegment, userId);
    }

    // Payment-related event publishing methods

    /**
     * Publish a payment success event
     */
    public void publishPaymentSuccess(TollTransaction tollTransaction, String paymentMethod, String gatewayTransactionId) {
        paymentEventPublisher.publishPaymentSuccessEvent(tollTransaction, paymentMethod, gatewayTransactionId);
    }

    /**
     * Publish a payment failure event
     */
    public void publishPaymentFailure(String transactionId, String vehicleId, BigDecimal amount, 
                                    String paymentMethod, String failureReason, int retryAttempt) {
        paymentEventPublisher.publishPaymentFailureEvent(transactionId, vehicleId, amount, 
                                                        paymentMethod, failureReason, retryAttempt);
    }

    /**
     * Publish a payment retry event
     */
    public void publishPaymentRetry(String transactionId, String vehicleId, BigDecimal amount, 
                                  int retryAttempt, LocalDateTime nextRetryTime) {
        paymentEventPublisher.publishPaymentRetryEvent(transactionId, vehicleId, amount, retryAttempt, nextRetryTime);
    }

    /**
     * Publish a payment timeout event
     */
    public void publishPaymentTimeout(String transactionId, String vehicleId, BigDecimal amount, long timeoutDurationMs) {
        paymentEventPublisher.publishPaymentTimeoutEvent(transactionId, vehicleId, amount, timeoutDurationMs);
    }

    /**
     * Publish a low balance event
     */
    public void publishLowBalance(String userId, String vehicleId, BigDecimal currentBalance, 
                                BigDecimal threshold, LocalDateTime lastNotificationTime) {
        paymentEventPublisher.publishLowBalanceEvent(userId, vehicleId, currentBalance, threshold, lastNotificationTime);
    }

    /**
     * Publish a payment gateway down event
     */
    public void publishPaymentGatewayDown(String gatewayName, String errorMessage, int affectedTransactions) {
        paymentEventPublisher.publishPaymentGatewayDownEvent(gatewayName, errorMessage, affectedTransactions);
    }

    /**
     * Publish a payment gateway restored event
     */
    public void publishPaymentGatewayRestored(String gatewayName, long downDurationMs, int pendingTransactions) {
        paymentEventPublisher.publishPaymentGatewayRestoredEvent(gatewayName, downDurationMs, pendingTransactions);
    }

    /**
     * Publish a refund processed event
     */
    public void publishRefundProcessed(String originalTransactionId, String refundTransactionId, 
                                     String vehicleId, BigDecimal refundAmount, String refundReason) {
        paymentEventPublisher.publishRefundProcessedEvent(originalTransactionId, refundTransactionId, 
                                                         vehicleId, refundAmount, refundReason);
    }

    // System alert event publishing methods

    /**
     * Publish a database connection failure alert
     */
    public void publishDatabaseConnectionFailure(String databaseName, String errorMessage, int connectionAttempts) {
        systemAlertEventPublisher.publishDatabaseConnectionFailureAlert(databaseName, errorMessage, connectionAttempts);
    }

    /**
     * Publish a message queue failure alert
     */
    public void publishMessageQueueFailure(String queueName, String errorMessage) {
        systemAlertEventPublisher.publishMessageQueueFailureAlert(queueName, errorMessage);
    }

    /**
     * Publish a high CPU usage alert
     */
    public void publishHighCPUUsage(double cpuUsagePercent, double threshold, long duration) {
        systemAlertEventPublisher.publishHighCPUUsageAlert(cpuUsagePercent, threshold, duration);
    }

    /**
     * Publish a high memory usage alert
     */
    public void publishHighMemoryUsage(double memoryUsagePercent, double threshold, long availableMemoryMB) {
        systemAlertEventPublisher.publishHighMemoryUsageAlert(memoryUsagePercent, threshold, availableMemoryMB);
    }

    /**
     * Publish a disk space low alert
     */
    public void publishDiskSpaceLow(String diskPath, double freeSpaceGB, double threshold) {
        systemAlertEventPublisher.publishDiskSpaceLowAlert(diskPath, freeSpaceGB, threshold);
    }

    /**
     * Publish an external service unavailable alert
     */
    public void publishExternalServiceUnavailable(String serviceName, String serviceUrl, 
                                                String errorMessage, Long responseTimeMs) {
        systemAlertEventPublisher.publishExternalServiceUnavailableAlert(serviceName, serviceUrl, 
                                                                        errorMessage, responseTimeMs);
    }

    /**
     * Publish a high error rate alert
     */
    public void publishHighErrorRate(String serviceName, double errorRate, double threshold, int timeWindowMinutes) {
        systemAlertEventPublisher.publishHighErrorRateAlert(serviceName, errorRate, threshold, timeWindowMinutes);
    }

    /**
     * Publish a slow response time alert
     */
    public void publishSlowResponseTime(String serviceName, long averageResponseTimeMs, 
                                      long threshold, int requestCount) {
        systemAlertEventPublisher.publishSlowResponseTimeAlert(serviceName, averageResponseTimeMs, 
                                                              threshold, requestCount);
    }

    /**
     * Publish a security breach alert
     */
    public void publishSecurityBreach(String alertType, String sourceIP, String description, String affectedResources) {
        systemAlertEventPublisher.publishSecurityBreachAlert(alertType, sourceIP, description, affectedResources);
    }

    /**
     * Publish a configuration error alert
     */
    public void publishConfigurationError(String configurationName, String errorMessage, String configValue) {
        systemAlertEventPublisher.publishConfigurationErrorAlert(configurationName, errorMessage, configValue);
    }

    /**
     * Publish a license expiration alert
     */
    public void publishLicenseExpiration(String licenseName, LocalDateTime expirationDate, int daysUntilExpiration) {
        systemAlertEventPublisher.publishLicenseExpirationAlert(licenseName, expirationDate, daysUntilExpiration);
    }

    // Convenience methods for common event publishing scenarios

    /**
     * Publish events for a complete toll transaction workflow
     */
    public void publishTollTransactionWorkflow(TollTransaction tollTransaction, RouteSegment routeSegment, 
                                             String userId, String paymentMethod, String gatewayTransactionId) {
        // Publish toll calculated event
        publishTollCalculated(tollTransaction, routeSegment);
        
        // Publish payment success event
        publishPaymentSuccess(tollTransaction, paymentMethod, gatewayTransactionId);
        
        // Publish trip completed event
        publishTripCompleted(tollTransaction, routeSegment, userId);
        
        log.info("Published complete toll transaction workflow events for transaction: {}", 
                tollTransaction.getTransactionId());
    }

    /**
     * Publish events for a failed payment with retry
     */
    public void publishFailedPaymentWithRetry(String transactionId, String vehicleId, BigDecimal amount, 
                                            String paymentMethod, String failureReason, int retryAttempt, 
                                            LocalDateTime nextRetryTime) {
        // Publish payment failure event
        publishPaymentFailure(transactionId, vehicleId, amount, paymentMethod, failureReason, retryAttempt);
        
        // Publish payment retry event if there will be a retry
        if (nextRetryTime != null) {
            publishPaymentRetry(transactionId, vehicleId, amount, retryAttempt, nextRetryTime);
        }
        
        log.info("Published failed payment with retry events for transaction: {}", transactionId);
    }

    /**
     * Publish events for GPS zone transition
     */
    public void publishZoneTransition(String vehicleId, TollZone fromZone, TollZone toZone, 
                                    LocationData exitCoordinates, LocationData entryCoordinates, 
                                    LocalDateTime transitionTime) {
        if (fromZone != null) {
            publishZoneExit(vehicleId, fromZone, exitCoordinates, transitionTime);
        }
        
        if (toZone != null) {
            publishZoneEntry(vehicleId, toZone, entryCoordinates, transitionTime);
        }
        
        log.info("Published zone transition events for vehicle: {} from {} to {}", 
                vehicleId, 
                fromZone != null ? fromZone.getZoneName() : "none", 
                toZone != null ? toZone.getZoneName() : "none");
    }
}