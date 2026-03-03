package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for handling message retry logic and error recovery.
 * Implements exponential backoff and dead letter queue management.
 */
@Service
public class MessageRetryService {

    private static final Logger logger = LoggerFactory.getLogger(MessageRetryService.class);
    
    private static final String RETRY_COUNT_HEADER = "x-retry-count";
    private static final String ORIGINAL_QUEUE_HEADER = "x-original-queue";
    private static final String FIRST_FAILURE_TIME_HEADER = "x-first-failure-time";
    private static final String LAST_FAILURE_TIME_HEADER = "x-last-failure-time";
    private static final String FAILURE_REASON_HEADER = "x-failure-reason";
    
    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long[] RETRY_DELAYS = {30000, 60000, 120000}; // 30s, 1m, 2m
    
    @Autowired
    private RabbitTemplate rabbitTemplate;
    
    @Autowired
    private ObjectMapper objectMapper;
    
    @Autowired
    private ErrorNotificationService errorNotificationService;

    /**
     * Handles message retry logic with exponential backoff.
     * 
     * @param message The failed message
     * @param originalQueue The original queue name
     * @param exception The exception that caused the failure
     * @return true if message was queued for retry, false if sent to DLQ
     */
    public boolean handleMessageRetry(Message message, String originalQueue, Exception exception) {
        MessageProperties properties = message.getMessageProperties();
        
        // Get current retry count
        Integer retryCount = (Integer) properties.getHeaders().get(RETRY_COUNT_HEADER);
        if (retryCount == null) {
            retryCount = 0;
        }
        
        // Check if we've exceeded max retry attempts
        if (retryCount >= MAX_RETRY_ATTEMPTS) {
            logger.warn("Message exceeded max retry attempts ({}), sending to DLQ. Original queue: {}, Error: {}", 
                    MAX_RETRY_ATTEMPTS, originalQueue, exception.getMessage());
            
            sendToDeadLetterQueue(message, originalQueue, exception);
            return false;
        }
        
        // Increment retry count and add metadata
        retryCount++;
        Map<String, Object> headers = new HashMap<>(properties.getHeaders());
        headers.put(RETRY_COUNT_HEADER, retryCount);
        headers.put(ORIGINAL_QUEUE_HEADER, originalQueue);
        headers.put(LAST_FAILURE_TIME_HEADER, LocalDateTime.now().toString());
        headers.put(FAILURE_REASON_HEADER, exception.getMessage());
        
        if (!headers.containsKey(FIRST_FAILURE_TIME_HEADER)) {
            headers.put(FIRST_FAILURE_TIME_HEADER, LocalDateTime.now().toString());
        }
        
        properties.setHeaders(headers);
        
        // Determine retry queue and delay
        String retryQueue = getRetryQueue(originalQueue);
        long delay = RETRY_DELAYS[Math.min(retryCount - 1, RETRY_DELAYS.length - 1)];
        
        logger.info("Scheduling message for retry #{} in {} ms. Original queue: {}, Retry queue: {}", 
                retryCount, delay, originalQueue, retryQueue);
        
        // Set TTL for delay
        properties.setExpiration(String.valueOf(delay));
        
        // Send to retry queue
        rabbitTemplate.send(retryQueue, message);
        
        return true;
    }
    
    /**
     * Sends a message to the appropriate dead letter queue.
     */
    private void sendToDeadLetterQueue(Message message, String originalQueue, Exception exception) {
        MessageProperties properties = message.getMessageProperties();
        
        // Add DLQ metadata
        Map<String, Object> headers = new HashMap<>(properties.getHeaders());
        headers.put("x-dlq-timestamp", LocalDateTime.now().toString());
        headers.put("x-dlq-reason", "Max retry attempts exceeded");
        headers.put("x-final-error", exception.getMessage());
        properties.setHeaders(headers);
        
        String dlqName = getDlqName(originalQueue);
        
        logger.error("Sending message to DLQ: {}. Original queue: {}, Final error: {}", 
                dlqName, originalQueue, exception.getMessage());
        
        // Send to DLQ via dead letter exchange
        rabbitTemplate.send(RabbitMQConfig.DEAD_LETTER_EXCHANGE, dlqName, message);
        
        // Send error notification to administrators
        errorNotificationService.notifyMessageFailure(originalQueue, dlqName, exception, message);
    }
    
    /**
     * Gets the retry queue name for a given original queue.
     */
    private String getRetryQueue(String originalQueue) {
        switch (originalQueue) {
            case RabbitMQConfig.GPS_PROCESSING_QUEUE:
                return RabbitMQConfig.GPS_PROCESSING_RETRY_QUEUE;
            case RabbitMQConfig.TOLL_CALCULATION_QUEUE:
                return RabbitMQConfig.TOLL_CALCULATION_RETRY_QUEUE;
            case RabbitMQConfig.PAYMENT_PROCESSING_QUEUE:
                return RabbitMQConfig.PAYMENT_PROCESSING_RETRY_QUEUE;
            case RabbitMQConfig.FRAUD_DETECTION_QUEUE:
                return RabbitMQConfig.FRAUD_DETECTION_RETRY_QUEUE;
            default:
                logger.warn("No retry queue configured for: {}", originalQueue);
                return originalQueue + ".retry";
        }
    }
    
    /**
     * Gets the DLQ name for a given original queue.
     */
    private String getDlqName(String originalQueue) {
        switch (originalQueue) {
            case RabbitMQConfig.GPS_PROCESSING_QUEUE:
                return RabbitMQConfig.GPS_PROCESSING_DLQ;
            case RabbitMQConfig.TOLL_CALCULATION_QUEUE:
                return RabbitMQConfig.TOLL_CALCULATION_DLQ;
            case RabbitMQConfig.PAYMENT_PROCESSING_QUEUE:
                return RabbitMQConfig.PAYMENT_PROCESSING_DLQ;
            case RabbitMQConfig.FRAUD_DETECTION_QUEUE:
                return RabbitMQConfig.FRAUD_DETECTION_DLQ;
            case RabbitMQConfig.NOTIFICATION_QUEUE:
                return RabbitMQConfig.NOTIFICATION_DLQ;
            default:
                logger.warn("No DLQ configured for: {}", originalQueue);
                return originalQueue + ".dlq";
        }
    }
    
    /**
     * Checks if a message is eligible for retry based on error type.
     */
    public boolean isRetryableError(Exception exception) {
        // Don't retry for certain types of errors
        if (exception instanceof IllegalArgumentException ||
            exception instanceof SecurityException ||
            exception.getMessage().contains("validation")) {
            return false;
        }
        
        // Retry for transient errors
        return exception instanceof RuntimeException ||
               exception.getMessage().contains("timeout") ||
               exception.getMessage().contains("connection") ||
               exception.getMessage().contains("network");
    }
    
    /**
     * Gets retry statistics for monitoring.
     */
    public Map<String, Object> getRetryStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        // These would typically be collected from metrics or database
        stats.put("totalRetries", 0);
        stats.put("successfulRetries", 0);
        stats.put("failedRetries", 0);
        stats.put("messagesInDlq", 0);
        
        return stats;
    }
}