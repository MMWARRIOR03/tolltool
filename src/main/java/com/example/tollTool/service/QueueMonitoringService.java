package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Service for monitoring RabbitMQ queue health and sending alerts.
 * Monitors queue depths, dead letter queues, and system performance.
 */
@Service
public class QueueMonitoringService {

    private static final Logger logger = LoggerFactory.getLogger(QueueMonitoringService.class);
    
    // Queue depth thresholds
    private static final int GPS_QUEUE_THRESHOLD = 1000;
    private static final int TOLL_QUEUE_THRESHOLD = 500;
    private static final int PAYMENT_QUEUE_THRESHOLD = 200;
    private static final int FRAUD_QUEUE_THRESHOLD = 100;
    private static final int DLQ_THRESHOLD = 10;
    
    @Autowired
    private RabbitAdmin rabbitAdmin;
    
    @Autowired
    private ErrorNotificationService errorNotificationService;
    
    private final Map<String, Integer> previousQueueDepths = new HashMap<>();
    private final Map<String, Long> lastAlertTimes = new HashMap<>();
    
    // Alert cooldown period (5 minutes)
    private static final long ALERT_COOLDOWN_MS = 5 * 60 * 1000;

    /**
     * Monitors queue depths every 30 seconds.
     */
    @Scheduled(fixedRate = 30000)
    public void monitorQueueDepths() {
        try {
            monitorQueue(RabbitMQConfig.GPS_PROCESSING_QUEUE, GPS_QUEUE_THRESHOLD);
            monitorQueue(RabbitMQConfig.TOLL_CALCULATION_QUEUE, TOLL_QUEUE_THRESHOLD);
            monitorQueue(RabbitMQConfig.PAYMENT_PROCESSING_QUEUE, PAYMENT_QUEUE_THRESHOLD);
            monitorQueue(RabbitMQConfig.FRAUD_DETECTION_QUEUE, FRAUD_QUEUE_THRESHOLD);
            
            // Monitor dead letter queues
            monitorDlq(RabbitMQConfig.GPS_PROCESSING_DLQ);
            monitorDlq(RabbitMQConfig.TOLL_CALCULATION_DLQ);
            monitorDlq(RabbitMQConfig.PAYMENT_PROCESSING_DLQ);
            monitorDlq(RabbitMQConfig.FRAUD_DETECTION_DLQ);
            monitorDlq(RabbitMQConfig.NOTIFICATION_DLQ);
            
        } catch (Exception e) {
            logger.error("Error monitoring queue depths", e);
            errorNotificationService.notifySystemHealthIssue(
                "QueueMonitoringService",
                "Failed to monitor queue depths",
                Map.of("error", e.getMessage())
            );
        }
    }
    
    /**
     * Monitors a specific queue and sends alerts if threshold is exceeded.
     */
    private void monitorQueue(String queueName, int threshold) {
        try {
            QueueInformation queueInfo = rabbitAdmin.getQueueInfo(queueName);
            if (queueInfo != null) {
                int messageCount = queueInfo.getMessageCount();
                int consumerCount = queueInfo.getConsumerCount();
                
                // Store previous depth for trend analysis
                Integer previousDepth = previousQueueDepths.put(queueName, messageCount);
                
                // Check if threshold exceeded
                if (messageCount > threshold) {
                    if (shouldSendAlert(queueName)) {
                        logger.warn("Queue depth threshold exceeded: {} has {} messages (threshold: {})", 
                                queueName, messageCount, threshold);
                        
                        errorNotificationService.notifyQueueDepthAlert(queueName, messageCount, threshold);
                        lastAlertTimes.put(queueName, System.currentTimeMillis());
                    }
                }
                
                // Check for consumer issues
                if (messageCount > 0 && consumerCount == 0) {
                    if (shouldSendAlert(queueName + "_no_consumers")) {
                        logger.warn("Queue has messages but no consumers: {} has {} messages", 
                                queueName, messageCount);
                        
                        errorNotificationService.notifySystemHealthIssue(
                            "QueueConsumers",
                            "Queue has messages but no active consumers",
                            Map.of(
                                "queueName", queueName,
                                "messageCount", messageCount,
                                "consumerCount", consumerCount
                            )
                        );
                        lastAlertTimes.put(queueName + "_no_consumers", System.currentTimeMillis());
                    }
                }
                
                // Log queue statistics
                if (messageCount > 0 || (previousDepth != null && previousDepth > 0)) {
                    logger.debug("Queue stats - {}: {} messages, {} consumers", 
                            queueName, messageCount, consumerCount);
                }
            }
        } catch (Exception e) {
            logger.error("Error monitoring queue: {}", queueName, e);
        }
    }
    
    /**
     * Monitors dead letter queues for message accumulation.
     */
    private void monitorDlq(String dlqName) {
        try {
            QueueInformation queueInfo = rabbitAdmin.getQueueInfo(dlqName);
            if (queueInfo != null) {
                int messageCount = queueInfo.getMessageCount();
                
                if (messageCount > DLQ_THRESHOLD) {
                    if (shouldSendAlert(dlqName)) {
                        logger.warn("Dead letter queue accumulating messages: {} has {} messages", 
                                dlqName, messageCount);
                        
                        errorNotificationService.notifyDlqAccumulation(dlqName, messageCount);
                        lastAlertTimes.put(dlqName, System.currentTimeMillis());
                    }
                }
                
                if (messageCount > 0) {
                    logger.debug("DLQ stats - {}: {} messages", dlqName, messageCount);
                }
            }
        } catch (Exception e) {
            logger.error("Error monitoring DLQ: {}", dlqName, e);
        }
    }
    
    /**
     * Checks if an alert should be sent based on cooldown period.
     */
    private boolean shouldSendAlert(String alertKey) {
        Long lastAlertTime = lastAlertTimes.get(alertKey);
        if (lastAlertTime == null) {
            return true;
        }
        
        return (System.currentTimeMillis() - lastAlertTime) > ALERT_COOLDOWN_MS;
    }
    
    /**
     * Gets comprehensive queue statistics for monitoring dashboard.
     */
    public Map<String, Object> getQueueStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        try {
            // Main processing queues
            stats.put("gpsProcessingQueue", getQueueStats(RabbitMQConfig.GPS_PROCESSING_QUEUE));
            stats.put("tollCalculationQueue", getQueueStats(RabbitMQConfig.TOLL_CALCULATION_QUEUE));
            stats.put("paymentProcessingQueue", getQueueStats(RabbitMQConfig.PAYMENT_PROCESSING_QUEUE));
            stats.put("fraudDetectionQueue", getQueueStats(RabbitMQConfig.FRAUD_DETECTION_QUEUE));
            stats.put("notificationQueue", getQueueStats(RabbitMQConfig.NOTIFICATION_QUEUE));
            
            // Dead letter queues
            Map<String, Object> dlqStats = new HashMap<>();
            dlqStats.put("gpsProcessingDlq", getQueueStats(RabbitMQConfig.GPS_PROCESSING_DLQ));
            dlqStats.put("tollCalculationDlq", getQueueStats(RabbitMQConfig.TOLL_CALCULATION_DLQ));
            dlqStats.put("paymentProcessingDlq", getQueueStats(RabbitMQConfig.PAYMENT_PROCESSING_DLQ));
            dlqStats.put("fraudDetectionDlq", getQueueStats(RabbitMQConfig.FRAUD_DETECTION_DLQ));
            dlqStats.put("notificationDlq", getQueueStats(RabbitMQConfig.NOTIFICATION_DLQ));
            stats.put("deadLetterQueues", dlqStats);
            
            // Retry queues
            Map<String, Object> retryStats = new HashMap<>();
            retryStats.put("gpsProcessingRetry", getQueueStats(RabbitMQConfig.GPS_PROCESSING_RETRY_QUEUE));
            retryStats.put("tollCalculationRetry", getQueueStats(RabbitMQConfig.TOLL_CALCULATION_RETRY_QUEUE));
            retryStats.put("paymentProcessingRetry", getQueueStats(RabbitMQConfig.PAYMENT_PROCESSING_RETRY_QUEUE));
            retryStats.put("fraudDetectionRetry", getQueueStats(RabbitMQConfig.FRAUD_DETECTION_RETRY_QUEUE));
            stats.put("retryQueues", retryStats);
            
        } catch (Exception e) {
            logger.error("Error getting queue statistics", e);
            stats.put("error", e.getMessage());
        }
        
        return stats;
    }
    
    /**
     * Gets statistics for a specific queue.
     */
    private Map<String, Object> getQueueStats(String queueName) {
        Map<String, Object> stats = new HashMap<>();
        
        try {
            QueueInformation queueInfo = rabbitAdmin.getQueueInfo(queueName);
            if (queueInfo != null) {
                stats.put("messageCount", queueInfo.getMessageCount());
                stats.put("consumerCount", queueInfo.getConsumerCount());
                stats.put("queueName", queueName);
            } else {
                stats.put("error", "Queue not found");
            }
        } catch (Exception e) {
            stats.put("error", e.getMessage());
        }
        
        return stats;
    }
    
    /**
     * Performs health check on RabbitMQ connection and queues.
     */
    public Map<String, Object> performHealthCheck() {
        Map<String, Object> healthCheck = new HashMap<>();
        
        try {
            // Check RabbitMQ connection
            rabbitAdmin.getRabbitTemplate().getConnectionFactory().createConnection();
            
            healthCheck.put("rabbitMqConnected", true);
            healthCheck.put("serverVersion", "unknown");
            
            // Check critical queues exist
            boolean allQueuesHealthy = true;
            Map<String, Boolean> queueHealth = new HashMap<>();
            
            String[] criticalQueues = {
                RabbitMQConfig.GPS_PROCESSING_QUEUE,
                RabbitMQConfig.TOLL_CALCULATION_QUEUE,
                RabbitMQConfig.PAYMENT_PROCESSING_QUEUE,
                RabbitMQConfig.FRAUD_DETECTION_QUEUE
            };
            
            for (String queueName : criticalQueues) {
                try {
                    QueueInformation queueInfo = rabbitAdmin.getQueueInfo(queueName);
                    boolean healthy = queueInfo != null;
                    queueHealth.put(queueName, healthy);
                    if (!healthy) {
                        allQueuesHealthy = false;
                    }
                } catch (Exception e) {
                    queueHealth.put(queueName, false);
                    allQueuesHealthy = false;
                }
            }
            
            healthCheck.put("allQueuesHealthy", allQueuesHealthy);
            healthCheck.put("queueHealth", queueHealth);
            
        } catch (Exception e) {
            logger.error("Health check failed", e);
            healthCheck.put("rabbitMqConnected", false);
            healthCheck.put("error", e.getMessage());
        }
        
        return healthCheck;
    }
}