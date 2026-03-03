package com.example.tollTool.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for queue monitoring service functionality.
 */
@SpringBootTest
@ActiveProfiles("test")
class QueueMonitoringServiceTest {

    @Autowired
    private QueueMonitoringService queueMonitoringService;

    @Test
    void testGetQueueStatistics() {
        // Test that queue statistics are available
        Map<String, Object> stats = queueMonitoringService.getQueueStatistics();
        
        assertNotNull(stats);
        assertTrue(stats.containsKey("gpsProcessingQueue"));
        assertTrue(stats.containsKey("tollCalculationQueue"));
        assertTrue(stats.containsKey("paymentProcessingQueue"));
        assertTrue(stats.containsKey("fraudDetectionQueue"));
        assertTrue(stats.containsKey("deadLetterQueues"));
        assertTrue(stats.containsKey("retryQueues"));
    }
    
    @Test
    void testPerformHealthCheck() {
        // Test that health check returns expected structure
        Map<String, Object> healthCheck = queueMonitoringService.performHealthCheck();
        
        assertNotNull(healthCheck);
        assertTrue(healthCheck.containsKey("rabbitMqConnected"));
        assertTrue(healthCheck.containsKey("allQueuesHealthy"));
        assertTrue(healthCheck.containsKey("queueHealth"));
    }
}