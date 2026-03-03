package com.example.tollTool.controller;

import com.example.tollTool.service.MessageRetryService;
import com.example.tollTool.service.QueueMonitoringService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * REST controller for queue monitoring and system health endpoints.
 * Provides visibility into message queue status and error handling.
 */
@RestController
@RequestMapping("/api/admin/queues")
public class QueueMonitoringController {

    @Autowired
    private QueueMonitoringService queueMonitoringService;
    
    @Autowired
    private MessageRetryService messageRetryService;

    /**
     * Gets comprehensive queue statistics.
     */
    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> getQueueStatistics() {
        Map<String, Object> statistics = queueMonitoringService.getQueueStatistics();
        return ResponseEntity.ok(statistics);
    }
    
    /**
     * Performs health check on RabbitMQ and queues.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> getQueueHealth() {
        Map<String, Object> healthCheck = queueMonitoringService.performHealthCheck();
        return ResponseEntity.ok(healthCheck);
    }
    
    /**
     * Gets retry statistics for monitoring.
     */
    @GetMapping("/retry-statistics")
    public ResponseEntity<Map<String, Object>> getRetryStatistics() {
        Map<String, Object> retryStats = messageRetryService.getRetryStatistics();
        return ResponseEntity.ok(retryStats);
    }
}