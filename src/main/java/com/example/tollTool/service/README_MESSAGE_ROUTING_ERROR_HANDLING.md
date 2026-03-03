# Message Routing and Error Handling Implementation

This document describes the implementation of task 9.3: "Add message routing and error handling" for the GPS-Based Dynamic Toll Collection System.

## Overview

The implementation provides comprehensive message routing, retry logic, and error handling for the RabbitMQ-based messaging system. It ensures reliable message processing with proper error recovery and monitoring capabilities.

## Components Implemented

### 1. Enhanced RabbitMQ Configuration (`RabbitMQConfig.java`)

**Key Features:**
- **Dead Letter Exchange**: Centralized `toll.system.dlx` for handling failed messages
- **Retry Queues**: Dedicated retry queues with exponential backoff delays
- **Dead Letter Queues**: Separate DLQs for each processing queue with configurable retention
- **Message TTL**: Configurable time-to-live for messages and DLQ retention
- **Retry Limits**: Maximum retry attempts per queue type

**Queue Structure:**
```
Main Queues → Retry Queues → Dead Letter Queues
     ↓              ↓              ↓
Processing    Delayed Retry    Manual Review
```

### 2. Message Retry Service (`MessageRetryService.java`)

**Functionality:**
- **Exponential Backoff**: 30s → 1m → 2m retry delays
- **Retry Tracking**: Headers track retry count, timestamps, and failure reasons
- **Error Classification**: Distinguishes between retryable and non-retryable errors
- **DLQ Management**: Automatic routing to dead letter queues after max retries

**Retry Logic:**
```java
// Retryable errors: network, timeout, connection issues
// Non-retryable errors: validation, security, illegal arguments
boolean isRetryable = isRetryableError(exception);
```

### 3. Error Notification Service (`ErrorNotificationService.java`)

**Alert Types:**
- **Message Processing Failures**: Failed message processing notifications
- **System Health Issues**: Component health problems
- **Queue Depth Alerts**: Queue backlog warnings
- **DLQ Accumulation**: Dead letter queue monitoring
- **Payment Failures**: Critical payment processing errors
- **Fraud System Failures**: Security system alerts

**Severity Levels:**
- **CRITICAL**: Payment failures, fraud system issues
- **HIGH**: Message processing failures, DLQ accumulation
- **MEDIUM**: Queue depth alerts, system health issues
- **LOW**: General notifications

### 4. Queue Monitoring Service (`QueueMonitoringService.java`)

**Monitoring Features:**
- **Real-time Queue Statistics**: Message counts, consumer counts
- **Health Checks**: RabbitMQ connectivity and queue status
- **Threshold Monitoring**: Configurable alert thresholds
- **Alert Cooldown**: Prevents alert spam with 5-minute cooldown
- **Automated Monitoring**: Scheduled checks every 30 seconds

**Monitored Metrics:**
- Queue depths and consumer counts
- Dead letter queue accumulation
- System connectivity status
- Processing performance

### 5. Queue Monitoring Controller (`QueueMonitoringController.java`)

**REST Endpoints:**
- `GET /api/admin/queues/statistics` - Comprehensive queue statistics
- `GET /api/admin/queues/health` - RabbitMQ health check
- `GET /api/admin/queues/retry-statistics` - Retry operation metrics

### 6. Configuration Properties (`MessageRetryProperties.java`)

**Configurable Settings:**
- Retry attempts and delays
- Queue depth thresholds
- DLQ retention periods
- Alert cooldown periods
- Monitoring intervals

## Message Flow

### Normal Processing
```
GPS Data → GPS Processing Queue → Toll Calculation → Payment Processing
```

### Error Handling Flow
```
Failed Message → Retry Queue (with delay) → Retry Processing
                      ↓ (if max retries exceeded)
                 Dead Letter Queue → Admin Notification
```

### Retry Mechanism
1. **First Failure**: Message sent to retry queue with 30s delay
2. **Second Failure**: Retry with 1m delay
3. **Third Failure**: Retry with 2m delay
4. **Final Failure**: Send to DLQ and notify administrators

## Configuration

### Application Properties
```properties
# Message Retry Configuration
toll.system.messaging.retry.max-retry-attempts=3
toll.system.messaging.retry.initial-retry-delay=30000
toll.system.messaging.retry.retry-multiplier=2.0
toll.system.messaging.retry.max-retry-delay=300000

# Queue Thresholds
toll.system.messaging.retry.gps-queue-threshold=1000
toll.system.messaging.retry.toll-queue-threshold=500
toll.system.messaging.retry.payment-queue-threshold=200
toll.system.messaging.retry.fraud-queue-threshold=100
toll.system.messaging.retry.dlq-threshold=10
```

### RabbitMQ Settings
```properties
spring.rabbitmq.listener.simple.prefetch=10
spring.rabbitmq.listener.simple.acknowledge-mode=auto
spring.rabbitmq.publisher-confirms=true
spring.rabbitmq.publisher-returns=true
spring.rabbitmq.template.mandatory=true
```

## Error Types and Handling

### Retryable Errors
- Network timeouts
- Connection failures
- Temporary service unavailability
- Database connection issues

### Non-Retryable Errors
- Validation failures
- Security exceptions
- Illegal arguments
- Business logic violations

## Monitoring and Alerting

### Queue Depth Monitoring
- GPS Processing: 1000 message threshold
- Toll Calculation: 500 message threshold
- Payment Processing: 200 message threshold
- Fraud Detection: 100 message threshold

### Dead Letter Queue Alerts
- Automatic alerts when DLQ exceeds 10 messages
- Email notifications to administrators
- Integration with system monitoring tools

## Benefits

1. **Reliability**: Automatic retry with exponential backoff
2. **Observability**: Comprehensive monitoring and alerting
3. **Scalability**: Configurable thresholds and retry policies
4. **Maintainability**: Clear separation of concerns
5. **Compliance**: Audit trails and error tracking

## Requirements Satisfied

- **Requirement 6.4**: Reliable hardware communication and error handling
- **Requirement 2.4**: System monitoring and automated alerts

The implementation ensures robust message processing with proper error recovery, monitoring, and alerting capabilities for the toll collection system.