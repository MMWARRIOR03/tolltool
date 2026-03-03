# RabbitMQ Message Producers Implementation

This document describes the RabbitMQ message producers implemented for the GPS-based dynamic toll collection system.

## Overview

The implementation provides comprehensive event publishing capabilities for:
- GPS location updates and zone transitions
- Toll calculation and payment processing events
- Fraud detection and system alert events

## Implemented Services

### 1. TollSystemEventPublisher
**Purpose**: Publishes core toll system events

**Key Methods**:
- `publishLocationUpdateEvent()` - GPS location updates
- `publishTollCalculatedEvent()` - Toll calculation completion
- `publishPaymentProcessedEvent()` - Payment processing results
- `publishTripCompletedEvent()` - Trip completion notifications
- `publishLowBalanceEvent()` - Low balance alerts

**Exchange**: `toll.system.exchange`
**Routing Keys**: `gps.location.update`, `toll.calculated`, `trip.completed`

### 2. GPSEventPublisher
**Purpose**: Specialized GPS-related event publishing

**Key Methods**:
- `publishLocationUpdate()` - Standard location updates
- `publishZoneEntryEvent()` - Vehicle entering toll zones
- `publishZoneExitEvent()` - Vehicle exiting toll zones
- `publishBatchGPSProcessingEvent()` - Batch processing results
- `publishGPSValidationFailureEvent()` - GPS validation failures
- `publishGPSSignalLostEvent()` - GPS signal loss alerts
- `publishGPSSignalRestoredEvent()` - GPS signal restoration

**Exchange**: `toll.system.exchange`
**Routing Keys**: `gps.zone.entry`, `gps.zone.exit`, `gps.batch.processed`, `gps.validation.failed`, `gps.signal.lost`, `gps.signal.restored`

### 3. PaymentEventPublisher
**Purpose**: Payment-related event publishing

**Key Methods**:
- `publishPaymentSuccessEvent()` - Successful payments
- `publishPaymentFailureEvent()` - Failed payments
- `publishPaymentRetryEvent()` - Payment retry attempts
- `publishPaymentTimeoutEvent()` - Payment timeouts
- `publishLowBalanceEvent()` - Account balance alerts
- `publishPaymentGatewayDownEvent()` - Gateway failures
- `publishPaymentGatewayRestoredEvent()` - Gateway restoration
- `publishRefundProcessedEvent()` - Refund processing

**Exchange**: `payment.exchange`
**Routing Keys**: `payment.processed`, `payment.failed`, `payment.retry`, `payment.timeout`, `payment.gateway.down`, `payment.gateway.restored`, `payment.refund.processed`

### 4. SystemAlertEventPublisher
**Purpose**: System-wide alert and monitoring events

**Key Methods**:
- `publishDatabaseConnectionFailureAlert()` - Database issues
- `publishMessageQueueFailureAlert()` - Message queue problems
- `publishHighCPUUsageAlert()` - CPU usage alerts
- `publishHighMemoryUsageAlert()` - Memory usage alerts
- `publishDiskSpaceLowAlert()` - Disk space warnings
- `publishExternalServiceUnavailableAlert()` - External service failures
- `publishHighErrorRateAlert()` - Error rate monitoring
- `publishSlowResponseTimeAlert()` - Performance alerts
- `publishSecurityBreachAlert()` - Security incidents
- `publishConfigurationErrorAlert()` - Configuration issues
- `publishLicenseExpirationAlert()` - License expiration warnings

**Exchange**: `toll.system.exchange`
**Routing Keys**: `system.alert.{alert_type}.severity.{level}`

### 5. EventPublisherFacade
**Purpose**: Unified interface for all event publishing

**Features**:
- Single entry point for all event types
- Convenience methods for common workflows
- Simplified API for service integration

**Key Workflow Methods**:
- `publishTollTransactionWorkflow()` - Complete toll transaction flow
- `publishFailedPaymentWithRetry()` - Payment failure with retry logic
- `publishZoneTransition()` - Zone entry/exit transitions

## RabbitMQ Configuration

### Exchanges
- `toll.system.exchange` - Main toll system events
- `payment.exchange` - Payment-related events
- `fraud.detection.exchange` - Fraud detection events
- `notification.exchange` - User notifications
- `user.exchange` - User-specific events

### Queues
- `gps.processing.queue` - GPS data processing
- `toll.calculation.queue` - Toll calculations
- `payment.processing.queue` - Payment processing
- `fraud.detection.queue` - Fraud detection
- `notification.queue` - User notifications
- `gps.zone.transition.queue` - Zone transitions
- `gps.batch.processing.queue` - Batch GPS processing
- `payment.failure.queue` - Payment failures
- `payment.retry.queue` - Payment retries
- `system.alert.queue` - System alerts

### Dead Letter Queues
- `gps.processing.dlq`
- `toll.calculation.dlq`
- `payment.processing.dlq`
- `fraud.detection.dlq`

## Event Structure

All events extend the base `TollSystemEvent` class with:
- `eventId` - Unique event identifier
- `vehicleId` - Associated vehicle ID
- `timestamp` - Event timestamp
- `eventType` - Type of event
- `source` - Service that generated the event

## Usage Examples

### Publishing GPS Location Update
```java
@Autowired
private EventPublisherFacade eventPublisher;

public void processGPSUpdate(LocationData locationData, TollZone currentZone) {
    eventPublisher.publishLocationUpdate(locationData, null, currentZone);
}
```

### Publishing Payment Success
```java
public void processPaymentSuccess(TollTransaction transaction) {
    eventPublisher.publishPaymentSuccess(
        transaction, 
        "UPI", 
        "GATEWAY_TXN_12345"
    );
}
```

### Publishing System Alert
```java
public void monitorDatabaseHealth() {
    if (databaseConnectionFailed) {
        eventPublisher.publishDatabaseConnectionFailure(
            "PostgreSQL", 
            "Connection timeout after 30 seconds", 
            3
        );
    }
}
```

## Error Handling

All event publishers include:
- Exception handling with logging
- Graceful failure without affecting main business logic
- Detailed error messages for debugging

## Testing

The implementation includes comprehensive unit tests:
- `MessageProducerTest` - Tests for all event publishers
- Mock RabbitTemplate for isolated testing
- Verification of correct exchange and routing key usage

## Requirements Satisfied

This implementation satisfies the following requirements from the task:

**Requirement 1.2**: GPS location update events for continuous tracking
**Requirement 1.5**: Toll calculation and payment processing events
**Requirement 4.5**: Fraud detection and system alert events

The message producers provide the foundation for the event-driven architecture of the toll collection system, enabling real-time processing and monitoring of all system activities.