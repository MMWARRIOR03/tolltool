package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for message retry and error handling functionality.
 */
@SpringBootTest
@ActiveProfiles("test")
class MessageRetryIntegrationTest {

    @Autowired
    private MessageRetryService messageRetryService;
    
    @Autowired
    private ErrorNotificationService errorNotificationService;
    
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testRetryableErrorHandling() {
        // Create a test message
        MessageProperties properties = new MessageProperties();
        properties.setMessageId("test-message-1");
        Message message = new Message("test message body".getBytes(), properties);
        
        // Create a retryable exception
        RuntimeException retryableException = new RuntimeException("Connection timeout");
        
        // Test that retryable error is identified correctly
        assertTrue(messageRetryService.isRetryableError(retryableException));
        
        // Test retry handling
        boolean retryScheduled = messageRetryService.handleMessageRetry(
            message, 
            RabbitMQConfig.GPS_PROCESSING_QUEUE, 
            retryableException
        );
        
        assertTrue(retryScheduled, "Retryable error should be scheduled for retry");
    }
    
    @Test
    void testNonRetryableErrorHandling() {
        // Create a test message
        MessageProperties properties = new MessageProperties();
        properties.setMessageId("test-message-2");
        Message message = new Message("test message body".getBytes(), properties);
        
        // Create a non-retryable exception
        IllegalArgumentException nonRetryableException = new IllegalArgumentException("Invalid input");
        
        // Test that non-retryable error is identified correctly
        assertFalse(messageRetryService.isRetryableError(nonRetryableException));
    }
    
    @Test
    void testMaxRetryAttemptsExceeded() {
        // Create a test message with max retry count already reached
        MessageProperties properties = new MessageProperties();
        properties.setMessageId("test-message-3");
        properties.getHeaders().put("x-retry-count", 3);
        Message message = new Message("test message body".getBytes(), properties);
        
        RuntimeException exception = new RuntimeException("Persistent error");
        
        // Test that message is sent to DLQ when max retries exceeded
        boolean retryScheduled = messageRetryService.handleMessageRetry(
            message, 
            RabbitMQConfig.TOLL_CALCULATION_QUEUE, 
            exception
        );
        
        assertFalse(retryScheduled, "Message should be sent to DLQ when max retries exceeded");
    }
    
    @Test
    void testRetryStatistics() {
        // Test that retry statistics are available
        var stats = messageRetryService.getRetryStatistics();
        
        assertNotNull(stats);
        assertTrue(stats.containsKey("totalRetries"));
        assertTrue(stats.containsKey("successfulRetries"));
        assertTrue(stats.containsKey("failedRetries"));
        assertTrue(stats.containsKey("messagesInDlq"));
    }
}