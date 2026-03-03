package com.example.tollTool.service;

import io.micrometer.core.instrument.*;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service for managing custom metrics for toll processing performance,
 * GPS accuracy, and fraud detection
 */
@Service
@Slf4j
public class MetricsService {

    private final MeterRegistry meterRegistry;
    
    // Toll Processing Metrics
    private final Timer tollCalculationTimer;
    private final Counter tollTransactionCounter;
    private final DistributionSummary tollAmountDistribution;
    
    // GPS Processing Metrics
    private final Timer gpsProcessingTimer;
    private final Counter gpsDataPointsCounter;
    private final DistributionSummary gpsAccuracyDistribution;
    
    // Fraud Detection Metrics
    private final Timer fraudDetectionTimer;
    
    // System Performance Metrics
    private final Timer databaseQueryTimer;
    
    // Internal state for gauges
    private final AtomicLong tollProcessingQueueSizeValue = new AtomicLong(0);
    private final Map<String, Double> gpsAccuracyValues = new ConcurrentHashMap<>();
    private final AtomicLong activeVehiclesCount = new AtomicLong(0);
    private volatile double fraudDetectionAccuracyValue = 0.0;
    private volatile double systemHealthScoreValue = 100.0;

    public MetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        
        // Initialize Toll Processing Metrics
        this.tollCalculationTimer = Timer.builder("toll.processing.duration")
                .description("Time taken to calculate toll charges")
                .tag("component", "toll-calculation")
                .register(meterRegistry);
                
        this.tollTransactionCounter = Counter.builder("toll.transactions.total")
                .description("Total number of toll transactions processed")
                .tag("component", "toll-processing")
                .register(meterRegistry);
                
        this.tollAmountDistribution = DistributionSummary.builder("toll.amount.distribution")
                .description("Distribution of toll amounts charged")
                .tag("component", "toll-processing")
                .baseUnit("INR")
                .register(meterRegistry);
        
        // Initialize GPS Processing Metrics
        this.gpsProcessingTimer = Timer.builder("gps.processing.duration")
                .description("Time taken to process GPS data points")
                .tag("component", "gps-processing")
                .register(meterRegistry);
                
        this.gpsDataPointsCounter = Counter.builder("gps.datapoints.total")
                .description("Total number of GPS data points processed")
                .tag("component", "gps-processing")
                .register(meterRegistry);
                
        this.gpsAccuracyDistribution = DistributionSummary.builder("gps.accuracy.distribution")
                .description("Distribution of GPS accuracy values")
                .tag("component", "gps-processing")
                .baseUnit("meters")
                .register(meterRegistry);
        
        // Initialize Fraud Detection Metrics
        this.fraudDetectionTimer = Timer.builder("fraud.detection.duration")
                .description("Time taken to perform fraud detection analysis")
                .tag("component", "fraud-detection")
                .register(meterRegistry);
        
        // Initialize System Performance Metrics
        this.databaseQueryTimer = Timer.builder("database.query.duration")
                .description("Time taken for database queries")
                .tag("component", "database")
                .register(meterRegistry);
        
        // Initialize Gauges using lambda approach
        meterRegistry.gauge("toll.processing.queue.size", 
                Tags.of("component", "toll-processing"), 
                tollProcessingQueueSizeValue, 
                AtomicLong::get);
                
        meterRegistry.gauge("gps.accuracy.current", 
                Tags.of("component", "gps-processing"), 
                this, 
                MetricsService::getAverageGpsAccuracy);
                
        meterRegistry.gauge("fraud.detection.accuracy", 
                Tags.of("component", "fraud-detection"), 
                this, 
                MetricsService::getFraudDetectionAccuracy);
                
        meterRegistry.gauge("system.vehicles.active", 
                Tags.of("component", "system"), 
                activeVehiclesCount, 
                AtomicLong::get);
                
        meterRegistry.gauge("system.health.score", 
                Tags.of("component", "system"), 
                this, 
                MetricsService::getSystemHealthScore);
    }

    // Toll Processing Metrics Methods
    public Timer.Sample startTollCalculationTimer() {
        return Timer.start(meterRegistry);
    }

    public void recordTollCalculationTime(Timer.Sample sample) {
        sample.stop(tollCalculationTimer);
    }

    public void incrementTollTransactionCount() {
        tollTransactionCounter.increment();
    }

    public void incrementTollTransactionCount(String vehicleType, String roadType) {
        Counter.builder("toll.transactions.total")
                .tag("vehicle.type", vehicleType)
                .tag("road.type", roadType)
                .register(meterRegistry)
                .increment();
    }

    public void incrementTollTransactionError(String errorType) {
        Counter.builder("toll.transactions.errors")
                .tag("error.type", errorType)
                .register(meterRegistry)
                .increment();
    }

    public void updateTollProcessingQueueSize(long size) {
        tollProcessingQueueSizeValue.set(size);
    }

    public void recordTollAmount(double amount) {
        tollAmountDistribution.record(amount);
    }

    // GPS Processing Metrics Methods
    public Timer.Sample startGpsProcessingTimer() {
        return Timer.start(meterRegistry);
    }

    public void recordGpsProcessingTime(Timer.Sample sample) {
        sample.stop(gpsProcessingTimer);
    }

    public void incrementGpsDataPointsCount() {
        gpsDataPointsCounter.increment();
    }

    public void incrementGpsDataPointsCount(String vehicleId) {
        Counter.builder("gps.datapoints.total")
                .tag("vehicle.id", vehicleId)
                .register(meterRegistry)
                .increment();
    }

    public void incrementGpsValidationError(String errorType) {
        Counter.builder("gps.validation.errors")
                .tag("error.type", errorType)
                .register(meterRegistry)
                .increment();
    }

    public void recordGpsAccuracy(String vehicleId, double accuracy) {
        gpsAccuracyValues.put(vehicleId, accuracy);
        gpsAccuracyDistribution.record(accuracy);
    }

    public void incrementGpsSignalLoss(String vehicleId) {
        Counter.builder("gps.signal.loss.total")
                .tag("vehicle.id", vehicleId)
                .register(meterRegistry)
                .increment();
    }

    // Fraud Detection Metrics Methods
    public Timer.Sample startFraudDetectionTimer() {
        return Timer.start(meterRegistry);
    }

    public void recordFraudDetectionTime(Timer.Sample sample) {
        sample.stop(fraudDetectionTimer);
    }

    public void incrementFraudDetected(String fraudType) {
        Counter.builder("fraud.detected.total")
                .tag("fraud.type", fraudType)
                .register(meterRegistry)
                .increment();
    }

    public void incrementFraudFalsePositive(String fraudType) {
        Counter.builder("fraud.false.positive.total")
                .tag("fraud.type", fraudType)
                .register(meterRegistry)
                .increment();
    }

    public void updateFraudDetectionAccuracy(double accuracy) {
        this.fraudDetectionAccuracyValue = accuracy;
    }

    public void incrementSuspiciousActivity(String activityType) {
        Counter.builder("fraud.suspicious.activity.total")
                .tag("activity.type", activityType)
                .register(meterRegistry)
                .increment();
    }

    // System Performance Metrics Methods
    public void updateActiveVehiclesCount(long count) {
        activeVehiclesCount.set(count);
    }

    public void incrementPaymentFailure(String failureReason) {
        Counter.builder("payment.failures.total")
                .tag("failure.reason", failureReason)
                .register(meterRegistry)
                .increment();
    }

    public Timer.Sample startDatabaseQueryTimer() {
        return Timer.start(meterRegistry);
    }

    public void recordDatabaseQueryTime(Timer.Sample sample, String queryType) {
        sample.stop(Timer.builder("database.query.duration")
                .tag("query.type", queryType)
                .register(meterRegistry));
    }

    public void updateSystemHealthScore(double score) {
        this.systemHealthScoreValue = score;
    }

    // Custom Business Metrics
    public void recordRouteDistance(double distanceKm, String roadType) {
        DistributionSummary.builder("route.distance.distribution")
                .description("Distribution of route distances")
                .tag("road.type", roadType)
                .baseUnit("km")
                .register(meterRegistry)
                .record(distanceKm);
    }

    public void recordDynamicPricingMultiplier(double multiplier, String pricingType) {
        DistributionSummary.builder("pricing.multiplier.distribution")
                .description("Distribution of dynamic pricing multipliers")
                .tag("pricing.type", pricingType)
                .register(meterRegistry)
                .record(multiplier);
    }

    public void recordVehicleSpeed(String vehicleId, double speedKmh) {
        DistributionSummary.builder("vehicle.speed.distribution")
                .description("Distribution of vehicle speeds")
                .tag("vehicle.id", vehicleId)
                .baseUnit("kmh")
                .register(meterRegistry)
                .record(speedKmh);
    }

    // Gauge value providers
    public double getTollProcessingQueueSize() {
        return tollProcessingQueueSizeValue.get();
    }

    public double getAverageGpsAccuracy() {
        return gpsAccuracyValues.values().stream()
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0.0);
    }

    public double getActiveVehiclesCount() {
        return activeVehiclesCount.get();
    }

    public double getFraudDetectionAccuracy() {
        return fraudDetectionAccuracyValue;
    }

    public double getSystemHealthScore() {
        return systemHealthScoreValue;
    }

    // Utility methods for creating custom timers
    public Timer createCustomTimer(String name, String description, String... tags) {
        Timer.Builder builder = Timer.builder(name).description(description);
        for (int i = 0; i < tags.length; i += 2) {
            if (i + 1 < tags.length) {
                builder.tag(tags[i], tags[i + 1]);
            }
        }
        return builder.register(meterRegistry);
    }

    public Counter createCustomCounter(String name, String description, String... tags) {
        Counter.Builder builder = Counter.builder(name).description(description);
        for (int i = 0; i < tags.length; i += 2) {
            if (i + 1 < tags.length) {
                builder.tag(tags[i], tags[i + 1]);
            }
        }
        return builder.register(meterRegistry);
    }
}