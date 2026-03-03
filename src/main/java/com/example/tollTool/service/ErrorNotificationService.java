package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for handling error notifications and system alerts.
 * Sends notifications to administrators when critical errors occur.
 */
@Service
public class ErrorNotificationService {

    private static final Logger logger = LoggerFactory.getLogger(ErrorNotificationService.class);
    
    @Autowired
    private RabbitTemplate rabbitTemplate;
    
    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Notifies administrators about message processing failures.
     */
    public void notifyMessageFailure(String originalQueue, String dlqName, Exception exception, Message failedMessage) {
        try {
            Map<String, Object> notification = createErrorNotification(
                "MESSAGE_PROCESSING_FAILURE",
                "Message processing failed and sent to DLQ",
                Map.of(
                    "originalQueue", originalQueue,
                    "dlqName", dlqName,
                    "errorMessage", exception.getMessage(),
                    "messageId", failedMessage.getMessageProperties().getMessageId(),
                    "timestamp", LocalDateTime.now().toString()
                )
            );
            
            sendErrorNotification(notification);
            
        } catch (Exception e) {
            logger.error("Failed to send error notification for message failure", e);
        }
    }
    
    /**
     * Notifies administrators about system health issues.
     */
    public void notifySystemHealthIssue(String component, String issue, Map<String, Object> details) {
        try {
            Map<String, Object> notification = createErrorNotification(
                "SYSTEM_HEALTH_ISSUE",
                "System component health issue detected",
                Map.of(
                    "component", component,
                    "issue", issue,
                    "details", details,
                    "timestamp", LocalDateTime.now().toString()
                )
            );
            
            sendErrorNotification(notification);
            
        } catch (Exception e) {
            logger.error("Failed to send system health notification", e);
        }
    }
    
    /**
     * Notifies administrators about queue depth issues.
     */
    public void notifyQueueDepthAlert(String queueName, int currentDepth, int threshold) {
        try {
            Map<String, Object> notification = createErrorNotification(
                "QUEUE_DEPTH_ALERT",
                "Queue depth exceeded threshold",
                Map.of(
                    "queueName", queueName,
                    "currentDepth", currentDepth,
                    "threshold", threshold,
                    "timestamp", LocalDateTime.now().toString()
                )
            );
            
            sendErrorNotification(notification);
            
        } catch (Exception e) {
            logger.error("Failed to send queue depth alert", e);
        }
    }
    
    /**
     * Notifies administrators about dead letter queue accumulation.
     */
    public void notifyDlqAccumulation(String dlqName, int messageCount) {
        try {
            Map<String, Object> notification = createErrorNotification(
                "DLQ_ACCUMULATION_ALERT",
                "Dead letter queue accumulating messages",
                Map.of(
                    "dlqName", dlqName,
                    "messageCount", messageCount,
                    "timestamp", LocalDateTime.now().toString(),
                    "action", "Manual intervention may be required"
                )
            );
            
            sendErrorNotification(notification);
            
        } catch (Exception e) {
            logger.error("Failed to send DLQ accumulation alert", e);
        }
    }
    
    /**
     * Notifies administrators about payment processing failures.
     */
    public void notifyPaymentFailure(String transactionId, String vehicleId, String errorMessage) {
        try {
            Map<String, Object> notification = createErrorNotification(
                "PAYMENT_PROCESSING_FAILURE",
                "Critical payment processing failure",
                Map.of(
                    "transactionId", transactionId,
                    "vehicleId", vehicleId,
                    "errorMessage", errorMessage,
                    "timestamp", LocalDateTime.now().toString(),
                    "priority", "HIGH"
                )
            );
            
            sendErrorNotification(notification);
            
        } catch (Exception e) {
            logger.error("Failed to send payment failure notification", e);
        }
    }
    
    /**
     * Notifies administrators about fraud detection system issues.
     */
    public void notifyFraudSystemFailure(String vehicleId, String fraudType, String errorMessage) {
        try {
            Map<String, Object> notification = createErrorNotification(
                "FRAUD_SYSTEM_FAILURE",
                "Fraud detection system failure",
                Map.of(
                    "vehicleId", vehicleId,
                    "fraudType", fraudType,
                    "errorMessage", errorMessage,
                    "timestamp", LocalDateTime.now().toString(),
                    "priority", "CRITICAL"
                )
            );
            
            sendErrorNotification(notification);
            
        } catch (Exception e) {
            logger.error("Failed to send fraud system failure notification", e);
        }
    }
    
    /**
     * Creates a standardized error notification structure.
     */
    private Map<String, Object> createErrorNotification(String alertType, String description, Map<String, Object> details) {
        Map<String, Object> notification = new HashMap<>();
        notification.put("alertType", alertType);
        notification.put("description", description);
        notification.put("details", details);
        notification.put("timestamp", LocalDateTime.now().toString());
        notification.put("source", "toll-system");
        notification.put("severity", determineSeverity(alertType));
        
        return notification;
    }
    
    /**
     * Determines the severity level based on alert type.
     */
    private String determineSeverity(String alertType) {
        switch (alertType) {
            case "PAYMENT_PROCESSING_FAILURE":
            case "FRAUD_SYSTEM_FAILURE":
                return "CRITICAL";
            case "MESSAGE_PROCESSING_FAILURE":
            case "DLQ_ACCUMULATION_ALERT":
                return "HIGH";
            case "QUEUE_DEPTH_ALERT":
            case "SYSTEM_HEALTH_ISSUE":
                return "MEDIUM";
            default:
                return "LOW";
        }
    }
    
    /**
     * Sends the error notification to the error notification queue.
     */
    private void sendErrorNotification(Map<String, Object> notification) {
        try {
            String notificationJson = objectMapper.writeValueAsString(notification);
            
            rabbitTemplate.convertAndSend(
                RabbitMQConfig.NOTIFICATION_EXCHANGE,
                "error.notification",
                notificationJson
            );
            
            logger.info("Error notification sent: {}", notification.get("alertType"));
            
        } catch (Exception e) {
            logger.error("Failed to serialize and send error notification", e);
        }
    }
    
    /**
     * Sends immediate alert for critical system failures.
     */
    public void sendCriticalAlert(String message, Map<String, Object> context) {
        try {
            Map<String, Object> alert = createErrorNotification(
                "CRITICAL_SYSTEM_ALERT",
                message,
                context
            );
            
            // Send to both error notification queue and system alert queue
            sendErrorNotification(alert);
            
            String alertJson = objectMapper.writeValueAsString(alert);
            rabbitTemplate.convertAndSend(
                RabbitMQConfig.TOLL_SYSTEM_EXCHANGE,
                RabbitMQConfig.SYSTEM_ALERT_ROUTING_KEY.replace("*", "critical"),
                alertJson
            );
            
            logger.error("CRITICAL ALERT SENT: {}", message);
            
        } catch (Exception e) {
            logger.error("Failed to send critical alert", e);
        }
    }
}