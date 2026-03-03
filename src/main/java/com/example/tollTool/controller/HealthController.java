package com.example.tollTool.controller;

import com.example.tollTool.dto.SystemHealthResponse;
import com.example.tollTool.service.SystemHealthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Health monitoring controller for toll system components
 * Provides comprehensive system health status and diagnostics
 */
@RestController
@RequestMapping("/api/health")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Health Monitoring", description = "System health and status monitoring endpoints")
public class HealthController {

    private final SystemHealthService systemHealthService;

    @Operation(summary = "Get comprehensive system health status")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "System health status retrieved successfully"),
        @ApiResponse(responseCode = "503", description = "System is unhealthy"),
        @ApiResponse(responseCode = "403", description = "Access denied")
    })
    @GetMapping("/status")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SYSTEM')")
    public ResponseEntity<SystemHealthResponse> getSystemHealth() {
        log.debug("Checking comprehensive system health status");
        
        try {
            SystemHealthResponse healthResponse = systemHealthService.getSystemHealth();
            
            // Determine HTTP status based on overall health
            boolean isHealthy = "HEALTHY".equals(healthResponse.getOverallStatus());
            
            return isHealthy ? 
                ResponseEntity.ok(healthResponse) : 
                ResponseEntity.status(503).body(healthResponse);
                
        } catch (Exception e) {
            log.error("Error retrieving system health status", e);
            
            SystemHealthResponse errorResponse = SystemHealthResponse.builder()
                .overallStatus("UNHEALTHY")
                .timestamp(LocalDateTime.now())
                .serviceStatuses(Map.of("error", "Health check failed: " + e.getMessage()))
                .build();
                
            return ResponseEntity.status(503).body(errorResponse);
        }
    }

    @Operation(summary = "Get basic system status")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Basic system status retrieved"),
        @ApiResponse(responseCode = "503", description = "System is down")
    })
    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "UP");
        response.put("timestamp", LocalDateTime.now());
        response.put("service", "GPS Toll System");
        response.put("version", "1.0.0");
        
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Get detailed component health")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Component health details retrieved"),
        @ApiResponse(responseCode = "503", description = "One or more components are unhealthy"),
        @ApiResponse(responseCode = "403", description = "Access denied")
    })
    @GetMapping("/components")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getComponentHealth() {
        log.debug("Retrieving detailed component health information");
        
        try {
            SystemHealthResponse healthResponse = systemHealthService.getSystemHealth();
            
            Map<String, Object> components = new HashMap<>();
            
            // Database component
            if (healthResponse.getDatabase() != null) {
                components.put("database", Map.of(
                    "status", healthResponse.getDatabase().getStatus(),
                    "connectionCount", healthResponse.getDatabase().getConnectionCount(),
                    "activeConnections", healthResponse.getDatabase().getActiveConnections(),
                    "responseTimeMs", healthResponse.getDatabase().getResponseTimeMs(),
                    "lastChecked", LocalDateTime.now()
                ));
            }
            
            // Cache component
            if (healthResponse.getCache() != null) {
                components.put("cache", Map.of(
                    "status", healthResponse.getCache().getStatus(),
                    "hitRate", healthResponse.getCache().getHitRate(),
                    "missRate", healthResponse.getCache().getMissRate(),
                    "memoryUsage", healthResponse.getCache().getMemoryUsage(),
                    "lastChecked", LocalDateTime.now()
                ));
            }
            
            // Message Queue component
            if (healthResponse.getMessageQueue() != null) {
                components.put("messageQueue", Map.of(
                    "status", healthResponse.getMessageQueue().getStatus(),
                    "queueDepth", healthResponse.getMessageQueue().getQueueDepth(),
                    "messagesProcessed", healthResponse.getMessageQueue().getMessagesProcessed(),
                    "processingRate", healthResponse.getMessageQueue().getProcessingRate(),
                    "lastChecked", LocalDateTime.now()
                ));
            }
            
            // Performance metrics
            if (healthResponse.getPerformance() != null) {
                components.put("performance", Map.of(
                    "cpuUsage", healthResponse.getPerformance().getCpuUsage(),
                    "memoryUsage", healthResponse.getPerformance().getMemoryUsage(),
                    "diskUsage", healthResponse.getPerformance().getDiskUsage(),
                    "requestsPerSecond", healthResponse.getPerformance().getRequestsPerSecond(),
                    "lastChecked", LocalDateTime.now()
                ));
            }
            
            boolean allHealthy = components.values().stream()
                .allMatch(component -> {
                    if (component instanceof Map) {
                        Map<?, ?> componentMap = (Map<?, ?>) component;
                        return "HEALTHY".equals(componentMap.get("status"));
                    }
                    return false;
                });
            
            return allHealthy ? 
                ResponseEntity.ok(components) : 
                ResponseEntity.status(503).body(components);
                
        } catch (Exception e) {
            log.error("Error retrieving component health details", e);
            
            Map<String, Object> errorResponse = Map.of(
                "error", "Component health check failed: " + e.getMessage(),
                "timestamp", LocalDateTime.now()
            );
            
            return ResponseEntity.status(503).body(errorResponse);
        }
    }
}