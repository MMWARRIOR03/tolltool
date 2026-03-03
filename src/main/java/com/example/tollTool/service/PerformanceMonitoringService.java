package com.example.tollTool.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service for monitoring system performance and collecting metrics
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PerformanceMonitoringService {

    private final MetricsService metricsService;
    private final DataSource dataSource;
    private final MeterRegistry meterRegistry;
    
    private final AtomicLong lastHealthCheckTime = new AtomicLong(System.currentTimeMillis());

    /**
     * Scheduled task to collect system performance metrics every minute
     */
    @Scheduled(fixedRate = 60000) // Every minute
    public void collectSystemMetrics() {
        log.debug("Collecting system performance metrics");
        
        try {
            collectDatabaseMetrics();
            collectApplicationMetrics();
            calculateSystemHealthScore();
        } catch (Exception e) {
            log.error("Error collecting system metrics", e);
        }
    }

    /**
     * Collect database performance metrics
     */
    private void collectDatabaseMetrics() {
        Timer.Sample sample = metricsService.startDatabaseQueryTimer();
        
        try (Connection connection = dataSource.getConnection()) {
            // Check database connectivity
            Timer.Sample dbConnectSample = metricsService.startDatabaseQueryTimer();
            boolean isConnected = connection.isValid(5);
            metricsService.recordDatabaseQueryTime(dbConnectSample, "connectivity_check");
            
            if (!isConnected) {
                log.warn("Database connectivity check failed");
                return;
            }

            // Collect active vehicles count
            collectActiveVehiclesCount(connection);
            
            // Collect transaction metrics
            collectTransactionMetrics(connection);
            
            // Collect GPS data metrics
            collectGpsDataMetrics(connection);
            
            // Collect fraud detection metrics
            collectFraudMetrics(connection);
            
        } catch (Exception e) {
            log.error("Error collecting database metrics", e);
        } finally {
            metricsService.recordDatabaseQueryTime(sample, "metrics_collection");
        }
    }

    private void collectActiveVehiclesCount(Connection connection) throws Exception {
        Timer.Sample sample = metricsService.startDatabaseQueryTimer();
        
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COUNT(DISTINCT vehicle_id) FROM location_data WHERE timestamp > NOW() - INTERVAL '5 minutes'")) {
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                long activeVehicles = rs.getLong(1);
                metricsService.updateActiveVehiclesCount(activeVehicles);
                log.debug("Active vehicles count: {}", activeVehicles);
            }
        } finally {
            metricsService.recordDatabaseQueryTime(sample, "active_vehicles_count");
        }
    }

    private void collectTransactionMetrics(Connection connection) throws Exception {
        Timer.Sample sample = metricsService.startDatabaseQueryTimer();
        
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COUNT(*), AVG(total_amount), SUM(CASE WHEN payment_status = 'FAILED' THEN 1 ELSE 0 END) " +
                "FROM toll_transactions WHERE created_at > NOW() - INTERVAL '1 hour'")) {
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                long transactionCount = rs.getLong(1);
                double avgAmount = rs.getDouble(2);
                long failedPayments = rs.getLong(3);
                
                log.debug("Hourly transactions: {}, Avg amount: {}, Failed payments: {}", 
                         transactionCount, avgAmount, failedPayments);
            }
        } finally {
            metricsService.recordDatabaseQueryTime(sample, "transaction_metrics");
        }
    }

    private void collectGpsDataMetrics(Connection connection) throws Exception {
        Timer.Sample sample = metricsService.startDatabaseQueryTimer();
        
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COUNT(*), AVG(accuracy), COUNT(CASE WHEN accuracy > 50 THEN 1 END) " +
                "FROM location_data WHERE timestamp > NOW() - INTERVAL '1 hour'")) {
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                long gpsDataPoints = rs.getLong(1);
                double avgAccuracy = rs.getDouble(2);
                long lowAccuracyPoints = rs.getLong(3);
                
                log.debug("GPS data points: {}, Avg accuracy: {}m, Low accuracy points: {}", 
                         gpsDataPoints, avgAccuracy, lowAccuracyPoints);
                
                // Calculate GPS accuracy percentage
                if (gpsDataPoints > 0) {
                    double accuracyPercentage = ((double)(gpsDataPoints - lowAccuracyPoints) / gpsDataPoints) * 100;
                    meterRegistry.gauge("gps.accuracy.percentage", accuracyPercentage);
                }
            }
        } finally {
            metricsService.recordDatabaseQueryTime(sample, "gps_metrics");
        }
    }

    private void collectFraudMetrics(Connection connection) throws Exception {
        Timer.Sample sample = metricsService.startDatabaseQueryTimer();
        
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COUNT(*), COUNT(CASE WHEN status = 'RESOLVED' THEN 1 END) " +
                "FROM fraud_alerts WHERE created_at > NOW() - INTERVAL '24 hours'")) {
            
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                long totalFraudAlerts = rs.getLong(1);
                long resolvedAlerts = rs.getLong(2);
                
                log.debug("Fraud alerts (24h): {}, Resolved: {}", totalFraudAlerts, resolvedAlerts);
                
                // Calculate fraud detection accuracy (assuming resolved alerts are true positives)
                if (totalFraudAlerts > 0) {
                    double accuracy = ((double) resolvedAlerts / totalFraudAlerts) * 100;
                    metricsService.updateFraudDetectionAccuracy(accuracy);
                }
            }
        } finally {
            metricsService.recordDatabaseQueryTime(sample, "fraud_metrics");
        }
    }

    /**
     * Collect application-level metrics
     */
    private void collectApplicationMetrics() {
        // JVM metrics are automatically collected by Micrometer
        
        // Collect custom application metrics
        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        long usedMemory = totalMemory - freeMemory;
        
        meterRegistry.gauge("jvm.memory.used.custom", usedMemory);
        meterRegistry.gauge("jvm.memory.usage.percentage", (double) usedMemory / totalMemory * 100);
        
        // Update last health check time
        lastHealthCheckTime.set(System.currentTimeMillis());
    }

    /**
     * Calculate overall system health score based on various metrics
     */
    private void calculateSystemHealthScore() {
        double healthScore = 100.0;
        
        try {
            // Check database connectivity (20% weight)
            try (Connection connection = dataSource.getConnection()) {
                if (!connection.isValid(5)) {
                    healthScore -= 20;
                }
            } catch (Exception e) {
                healthScore -= 20;
                log.warn("Database connectivity issue detected", e);
            }
            
            // Check memory usage (15% weight)
            Runtime runtime = Runtime.getRuntime();
            double memoryUsage = (double) (runtime.totalMemory() - runtime.freeMemory()) / runtime.totalMemory();
            if (memoryUsage > 0.9) {
                healthScore -= 15;
            } else if (memoryUsage > 0.8) {
                healthScore -= 10;
            } else if (memoryUsage > 0.7) {
                healthScore -= 5;
            }
            
            // Check system responsiveness (15% weight)
            long timeSinceLastCheck = System.currentTimeMillis() - lastHealthCheckTime.get();
            if (timeSinceLastCheck > 300000) { // 5 minutes
                healthScore -= 15;
            } else if (timeSinceLastCheck > 120000) { // 2 minutes
                healthScore -= 10;
            }
            
            // Additional checks can be added here for:
            // - Message queue health (15% weight)
            // - External service availability (15% weight)
            // - Error rates (10% weight)
            // - Response times (10% weight)
            
            metricsService.updateSystemHealthScore(Math.max(0, healthScore));
            
        } catch (Exception e) {
            log.error("Error calculating system health score", e);
            metricsService.updateSystemHealthScore(50.0); // Default to 50% if calculation fails
        }
    }

    /**
     * Get current system performance summary
     */
    public SystemPerformanceSummary getPerformanceSummary() {
        return SystemPerformanceSummary.builder()
                .timestamp(LocalDateTime.now())
                .systemHealthScore(metricsService.getSystemHealthScore())
                .activeVehiclesCount((long) metricsService.getActiveVehiclesCount())
                .averageGpsAccuracy(metricsService.getAverageGpsAccuracy())
                .fraudDetectionAccuracy(metricsService.getFraudDetectionAccuracy())
                .build();
    }

    /**
     * Performance summary data class
     */
    public static class SystemPerformanceSummary {
        private LocalDateTime timestamp;
        private double systemHealthScore;
        private long activeVehiclesCount;
        private double averageGpsAccuracy;
        private double fraudDetectionAccuracy;

        public static SystemPerformanceSummaryBuilder builder() {
            return new SystemPerformanceSummaryBuilder();
        }

        public static class SystemPerformanceSummaryBuilder {
            private LocalDateTime timestamp;
            private double systemHealthScore;
            private long activeVehiclesCount;
            private double averageGpsAccuracy;
            private double fraudDetectionAccuracy;

            public SystemPerformanceSummaryBuilder timestamp(LocalDateTime timestamp) {
                this.timestamp = timestamp;
                return this;
            }

            public SystemPerformanceSummaryBuilder systemHealthScore(double systemHealthScore) {
                this.systemHealthScore = systemHealthScore;
                return this;
            }

            public SystemPerformanceSummaryBuilder activeVehiclesCount(long activeVehiclesCount) {
                this.activeVehiclesCount = activeVehiclesCount;
                return this;
            }

            public SystemPerformanceSummaryBuilder averageGpsAccuracy(double averageGpsAccuracy) {
                this.averageGpsAccuracy = averageGpsAccuracy;
                return this;
            }

            public SystemPerformanceSummaryBuilder fraudDetectionAccuracy(double fraudDetectionAccuracy) {
                this.fraudDetectionAccuracy = fraudDetectionAccuracy;
                return this;
            }

            public SystemPerformanceSummary build() {
                SystemPerformanceSummary summary = new SystemPerformanceSummary();
                summary.timestamp = this.timestamp;
                summary.systemHealthScore = this.systemHealthScore;
                summary.activeVehiclesCount = this.activeVehiclesCount;
                summary.averageGpsAccuracy = this.averageGpsAccuracy;
                summary.fraudDetectionAccuracy = this.fraudDetectionAccuracy;
                return summary;
            }
        }

        // Getters
        public LocalDateTime getTimestamp() { return timestamp; }
        public double getSystemHealthScore() { return systemHealthScore; }
        public long getActiveVehiclesCount() { return activeVehiclesCount; }
        public double getAverageGpsAccuracy() { return averageGpsAccuracy; }
        public double getFraudDetectionAccuracy() { return fraudDetectionAccuracy; }
    }
}