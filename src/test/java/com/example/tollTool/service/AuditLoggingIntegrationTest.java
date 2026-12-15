package com.example.tollTool.service;

import com.example.tollTool.entity.AdminActionAuditLog;
import com.example.tollTool.entity.SecurityAuditLog;
import com.example.tollTool.entity.SystemEventLog;
import com.example.tollTool.entity.TollTransactionAuditLog;
import com.example.tollTool.repository.AdminActionAuditLogRepository;
import com.example.tollTool.repository.SecurityAuditLogRepository;
import com.example.tollTool.repository.SystemEventLogRepository;
import com.example.tollTool.repository.TollTransactionAuditLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test for audit logging functionality.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AuditLoggingIntegrationTest {

    @Autowired
    private TollTransactionAuditService tollTransactionAuditService;

    @Autowired
    private AdminActionAuditService adminActionAuditService;

    @Autowired
    private SecurityAuditService securityAuditService;

    @Autowired
    private SystemEventLogService systemEventLogService;

    @Autowired
    private LogAggregationService logAggregationService;

    @Autowired
    private TollTransactionAuditLogRepository tollTransactionAuditLogRepository;

    @Autowired
    private AdminActionAuditLogRepository adminActionAuditLogRepository;

    @Autowired
    private SecurityAuditLogRepository securityAuditLogRepository;

    @Autowired
    private SystemEventLogRepository systemEventLogRepository;

    @Test
    void testTollTransactionAuditLogging() {
        // Given
        String transactionId = "TX_" + UUID.randomUUID();
        String vehicleId = "TEST_VEHICLE_001";
        String userId = "TEST_USER_001";
        BigDecimal amount = new BigDecimal("25.50");
        String tollZoneId = "ZONE_001";
        String routeSegmentId = "SEGMENT_001";
        Double distanceKm = 15.5;
        String sourceIp = "192.168.1.100";
        String userAgent = "TestAgent/1.0";

        // When
        tollTransactionAuditService.logTollCalculation(
                transactionId, vehicleId, userId, amount, tollZoneId, routeSegmentId,
                distanceKm, 12.345678, 77.123456, 12.456789, 77.234567,
                LocalDateTime.now().minusMinutes(30), LocalDateTime.now(),
                Map.of("baseRate", "20.00", "multiplier", "1.275"),
                sourceIp, userAgent
        );

        // Then
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertFalse(tollTransactionAuditLogRepository.findByTransactionIdOrderByTimestampDesc(transactionId).isEmpty()));
        List<TollTransactionAuditLog> auditLogs = tollTransactionAuditLogRepository.findByTransactionIdOrderByTimestampDesc(transactionId);
        assertFalse(auditLogs.isEmpty());
        
        TollTransactionAuditLog auditLog = auditLogs.get(0);
        assertEquals(transactionId, auditLog.getTransactionId());
        assertEquals(vehicleId, auditLog.getVehicleId());
        assertEquals(userId, auditLog.getUserId());
        assertEquals("TOLL_CALCULATED", auditLog.getEventType());
        assertEquals(amount, auditLog.getAmount());
        assertEquals(sourceIp, auditLog.getSourceIp());
        assertNotNull(auditLog.getCorrelationId());
    }

    @Test
    void testAdminActionAuditLogging() {
        // Given
        String adminUserId = "ADMIN_" + UUID.randomUUID();
        String adminUserName = "Test Admin";
        String actionType = "UPDATE";
        String resourceType = "VEHICLE";
        String resourceId = "VEHICLE_001";
        String sourceIp = "10.0.0.1";
        String userAgent = "AdminPanel/2.0";

        Map<String, Object> previousValues = Map.of("status", "ACTIVE");
        Map<String, Object> newValues = Map.of("status", "SUSPENDED");

        // When
        adminActionAuditService.logAdminAction(
                adminUserId, adminUserName, "ADMIN", actionType, resourceType, resourceId,
                "Test Vehicle", "Suspended vehicle for testing", previousValues, newValues,
                sourceIp, userAgent, "SESSION_123", "Testing audit logging"
        );

        // Then
        org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertFalse(adminActionAuditLogRepository.findByAdminUserIdAndTimestampBetweenOrderByTimestampDesc(
                        adminUserId, LocalDateTime.now().minusMinutes(1), LocalDateTime.now().plusMinutes(1)).isEmpty()));
        List<AdminActionAuditLog> auditLogs = adminActionAuditLogRepository.findByAdminUserIdAndTimestampBetweenOrderByTimestampDesc(
                adminUserId, LocalDateTime.now().minusMinutes(1), LocalDateTime.now().plusMinutes(1));
        assertFalse(auditLogs.isEmpty());
        
        AdminActionAuditLog auditLog = auditLogs.get(0);
        assertEquals(adminUserId, auditLog.getAdminUserId());
        assertEquals(actionType, auditLog.getActionType());
        assertEquals(resourceType, auditLog.getResourceType());
        assertEquals(resourceId, auditLog.getResourceId());
        assertEquals(sourceIp, auditLog.getSourceIp());
        assertTrue(auditLog.getIsSuccessful());
        assertNotNull(auditLog.getCorrelationId());
    }

    @Test
    void testSecurityAuditLogging() {
        // Given
        String eventType = "AUTH_FAILURE";
        String sourceIp = "203.0.113.1";
        String resource = "/api/auth/login";
        String description = "Failed login attempt";
        String userAgent = "Mozilla/5.0";

        // When
        securityAuditService.logSecurityEvent(eventType, sourceIp, resource, description, userAgent);

        // Then - Wait a moment for async processing
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        List<SecurityAuditLog> auditLogs = securityAuditLogRepository.findByEventTypeAndTimestampAfterOrderByTimestampDesc(
                eventType, LocalDateTime.now().minusMinutes(1));
        assertFalse(auditLogs.isEmpty());
        
        SecurityAuditLog auditLog = auditLogs.get(0);
        assertEquals(eventType, auditLog.getEventType());
        assertEquals(sourceIp, auditLog.getSourceIp());
        assertEquals(resource, auditLog.getResource());
        assertEquals(description, auditLog.getDescription());
        assertEquals("HIGH", auditLog.getSeverity()); // AUTH_FAILURE should be HIGH severity
    }

    @Test
    void testSystemEventLogging() {
        // Given
        String eventType = "ERROR";
        String component = "TOLL_SERVICE";
        String severity = "HIGH";
        String message = "Test error message";
        String details = "Detailed error information for testing";

        // When
        systemEventLogService.logSystemEvent(eventType, component, severity, message, details, 
                Map.of("testKey", "testValue"));

        // Then - Wait a moment for async processing
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        List<SystemEventLog> eventLogs = systemEventLogRepository.findByEventTypeAndTimestampBetweenOrderByTimestampDesc(
                eventType, LocalDateTime.now().minusMinutes(1), LocalDateTime.now().plusMinutes(1));
        assertFalse(eventLogs.isEmpty());
        
        SystemEventLog eventLog = eventLogs.get(0);
        assertEquals(eventType, eventLog.getEventType());
        assertEquals(component, eventLog.getComponent());
        assertEquals(severity, eventLog.getSeverity());
        assertEquals(message, eventLog.getMessage());
        assertEquals(details, eventLog.getDetails());
        assertNotNull(eventLog.getCorrelationId());
        assertFalse(eventLog.getIsResolved());
    }

    @Test
    void testLogAggregationService() {
        // Given - Create some test data
        LocalDateTime startTime = LocalDateTime.now().minusHours(1);
        LocalDateTime endTime = LocalDateTime.now();

        // Create test toll transaction audit log
        TollTransactionAuditLog tollLog = TollTransactionAuditLog.builder()
                .transactionId("AGG_TEST_001")
                .vehicleId("AGG_VEHICLE_001")
                .eventType("TOLL_CALCULATED")
                .transactionStatus("COMPLETED")
                .amount(new BigDecimal("30.00"))
                .timestamp(LocalDateTime.now())
                .build();
        tollTransactionAuditLogRepository.save(tollLog);

        // Create test admin action audit log
        AdminActionAuditLog adminLog = AdminActionAuditLog.builder()
                .adminUserId("AGG_ADMIN_001")
                .actionType("CREATE")
                .resourceType("VEHICLE")
                .resourceId("AGG_VEHICLE_001")
                .timestamp(LocalDateTime.now())
                .isSuccessful(true)
                .build();
        adminActionAuditLogRepository.save(adminLog);

        // When
        Map<String, Object> dashboardData = logAggregationService.getSystemDashboardData(startTime, endTime);
        Map<String, Object> summaryStats = logAggregationService.getLogSummaryStatistics(startTime, endTime);

        // Then
        assertNotNull(dashboardData);
        assertFalse(dashboardData.containsKey("error"));
        assertNotNull(dashboardData.get("generatedAt"));

        assertNotNull(summaryStats);
        assertFalse(summaryStats.containsKey("error"));
        assertNotNull(summaryStats.get("totalCounts"));
        assertNotNull(summaryStats.get("recentActivity"));
    }

    @Test
    void testCorrelatedEventsRetrieval() {
        // Given
        String correlationId = "CORR_TEST_001";
        
        // Create correlated events
        TollTransactionAuditLog tollLog = TollTransactionAuditLog.builder()
                .transactionId(correlationId)
                .vehicleId("CORR_VEHICLE_001")
                .eventType("TOLL_CALCULATED")
                .transactionStatus("COMPLETED")
                .correlationId(correlationId)
                .timestamp(LocalDateTime.now())
                .build();
        tollTransactionAuditLogRepository.save(tollLog);

        AdminActionAuditLog adminLog = AdminActionAuditLog.builder()
                .adminUserId("CORR_ADMIN_001")
                .actionType("VIEW")
                .resourceType("VEHICLE")
                .resourceId("CORR_VEHICLE_001")
                .correlationId(correlationId)
                .timestamp(LocalDateTime.now())
                .isSuccessful(true)
                .build();
        adminActionAuditLogRepository.save(adminLog);

        // When
        Map<String, Object> correlatedEvents = logAggregationService.getCorrelatedEvents(correlationId);

        // Then
        assertNotNull(correlatedEvents);
        assertEquals(correlationId, correlatedEvents.get("correlationId"));
        assertNotNull(correlatedEvents.get("retrievedAt"));
        
        // Should have toll transactions since we used transaction ID as correlation ID
        if (correlatedEvents.containsKey("tollTransactions")) {
            @SuppressWarnings("unchecked")
            List<TollTransactionAuditLog> tollEvents = (List<TollTransactionAuditLog>) correlatedEvents.get("tollTransactions");
            assertFalse(tollEvents.isEmpty());
        }
    }

    @Test
    void testSystemEventResolution() {
        // Given
        SystemEventLog eventLog = SystemEventLog.builder()
                .eventType("ERROR")
                .component("TEST_COMPONENT")
                .severity("CRITICAL")
                .message("Test critical error")
                .details("This is a test error for resolution testing")
                .timestamp(LocalDateTime.now())
                .isResolved(false)
                .build();
        SystemEventLog savedEvent = systemEventLogRepository.save(eventLog);

        // When
        systemEventLogService.markEventAsResolved(savedEvent.getId(), "TEST_ADMIN", "Resolved during testing");

        // Then
        SystemEventLog resolvedEvent = systemEventLogRepository.findById(savedEvent.getId()).orElse(null);
        assertNotNull(resolvedEvent);
        assertTrue(resolvedEvent.getIsResolved());
        assertEquals("TEST_ADMIN", resolvedEvent.getResolvedBy());
        assertEquals("Resolved during testing", resolvedEvent.getResolutionNotes());
        assertNotNull(resolvedEvent.getResolvedAt());
    }
}
