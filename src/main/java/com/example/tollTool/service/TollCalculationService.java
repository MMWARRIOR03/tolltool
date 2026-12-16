package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Service for calculating toll charges based on route segments and dynamic pricing rules.
 * Implements distance-based pricing with dynamic multipliers and transaction generation.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TollCalculationService {

    private final RouteSegmentRepository routeSegmentRepository;
    private final RouteReviewRepository routeReviewRepository;
    private final TollZoneRepository tollZoneRepository;
    private final PricingRuleRepository pricingRuleRepository;
    private final TollTransactionRepository tollTransactionRepository;
    private final VehicleRepository vehicleRepository;
    private final TollValidationService tollValidationService;
    private final DynamicPricingService dynamicPricingService;
    private final MetricsService metricsService;

    /**
     * Calculate toll for a completed route segment
     * @param routeSegment the completed route segment
     * @return the generated toll transaction
     */
    @Transactional
    public TollTransaction calculateToll(RouteSegment routeSegment) {
        return calculateToll(routeSegment, true);
    }

    private TollTransaction calculateToll(RouteSegment routeSegment, boolean persist) {
        log.info("Calculating toll for route segment: {}", routeSegment.getSegmentId());
        
        // Start metrics tracking
        var sample = metricsService.startTollCalculationTimer();
        
        try {
            // Validate route segment
            validateRouteSegment(routeSegment);
        
        // Get toll zone information
        TollZone tollZone = getTollZone(routeSegment.getTollZoneId());
        
        // Get vehicle information
        Vehicle vehicle = getVehicle(routeSegment.getVehicleId());
        
        // Calculate base toll amount
        BigDecimal baseAmount = calculateBaseAmount(routeSegment, tollZone, vehicle);
        
        // Apply dynamic pricing
        BigDecimal dynamicMultiplier = calculateDynamicMultiplier(routeSegment, tollZone, vehicle);
        
        // Calculate total amount
        BigDecimal totalAmount = baseAmount.multiply(dynamicMultiplier)
                .setScale(2, RoundingMode.HALF_UP);
        
        // Create toll transaction
        TollTransaction transaction = createTollTransaction(routeSegment, tollZone, vehicle, 
                baseAmount, dynamicMultiplier, totalAmount);
        
        // Validate transaction
        TollValidationService.TollValidationResult validationResult = 
                tollValidationService.validateTransaction(transaction);
        
        if (!validationResult.isValid()) {
            throw new IllegalArgumentException("Transaction validation failed: " + 
                    validationResult.getErrorSummary());
        }
        
        if (validationResult.hasWarnings()) {
            log.warn("Transaction validation warnings for {}: {}", 
                    transaction.getVehicleId(), validationResult.getWarningSummary());
            transaction.addNote("Validation warnings: " + validationResult.getWarningSummary());
        }
        
        // Save transaction
        TollTransaction savedTransaction = persist ? tollTransactionRepository.save(transaction) : transaction;
        
        // Record metrics
        if (persist) {
            metricsService.incrementTollTransactionCount(vehicle.getVehicleType().name(), tollZone.getRoadType().name());
            metricsService.recordTollAmount(totalAmount.doubleValue());
            metricsService.recordRouteDistance(routeSegment.getDistanceKm().doubleValue(), tollZone.getRoadType().name());
        }
        
        log.info("Toll calculated successfully: {} for vehicle {} - Amount: ₹{}", 
                savedTransaction.getTransactionId(), vehicle.getVehicleId(), totalAmount);
        
        return savedTransaction;
        
        } catch (Exception e) {
            metricsService.incrementTollTransactionError(e.getClass().getSimpleName());
            throw e;
        } finally {
            metricsService.recordTollCalculationTime(sample);
        }
    }

    /**
     * Calculate toll for a specific vehicle and route segment ID
     * @param vehicleId the vehicle ID
     * @param routeSegmentId the route segment ID
     * @return the generated toll transaction
     */
    @Transactional
    public TollTransaction calculateTollByIds(String vehicleId, UUID routeSegmentId) {
        log.info("Calculating toll for vehicle {} and route segment {}", vehicleId, routeSegmentId);
        
        RouteSegment routeSegment = routeSegmentRepository.findByIdForUpdate(routeSegmentId)
                .orElseThrow(() -> new IllegalArgumentException("Route segment not found: " + routeSegmentId));
        
        if (!routeSegment.getVehicleId().equals(vehicleId)) {
            throw new IllegalArgumentException("Route segment does not belong to vehicle: " + vehicleId);
        }
        
        return tollTransactionRepository.findByRouteSegmentIdOrderByTransactionTimeDesc(routeSegmentId)
                .stream().findFirst().orElseGet(() -> calculateToll(routeSegment));
    }

    /**
     * Estimate toll for an active route segment (before completion)
     * @param routeSegment the active route segment
     * @return estimated toll amount
     */
    public BigDecimal estimateToll(RouteSegment routeSegment) {
        log.debug("Estimating toll for active route segment: {}", routeSegment.getSegmentId());
        
        try {
            // Get toll zone information
            TollZone tollZone = getTollZone(routeSegment.getTollZoneId());
            
            // Get vehicle information
            Vehicle vehicle = getVehicle(routeSegment.getVehicleId());
            
            // Use current distance or estimate based on entry point
            BigDecimal estimatedDistance = routeSegment.getDistanceKm() != null ? 
                    routeSegment.getDistanceKm() : 
                    estimateDistanceFromEntry(routeSegment, tollZone);
            
            // Calculate base amount with estimated distance
            BigDecimal baseAmount = calculateBaseAmountForDistance(estimatedDistance, tollZone, vehicle);
            
            // Apply current dynamic pricing
            BigDecimal dynamicMultiplier = calculateDynamicMultiplier(routeSegment, tollZone, vehicle);
            
            return baseAmount.multiply(dynamicMultiplier).setScale(2, RoundingMode.HALF_UP);
            
        } catch (Exception e) {
            log.warn("Error estimating toll for route segment {}: {}", 
                    routeSegment.getSegmentId(), e.getMessage());
            return BigDecimal.ZERO;
        }
    }

    /**
     * Recalculate toll for an existing transaction (for dispute resolution)
     * @param transactionId the transaction ID to recalculate
     * @return the recalculated transaction
     */
    @Transactional
    public TollTransaction recalculateToll(UUID transactionId) {
        log.info("Recalculating toll for transaction: {}", transactionId);
        
        TollTransaction existingTransaction = tollTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found: " + transactionId));
        
        RouteSegment routeSegment = routeSegmentRepository.findById(existingTransaction.getRouteSegmentId())
                .orElseThrow(() -> new IllegalArgumentException("Route segment not found: " + 
                        existingTransaction.getRouteSegmentId()));
        
        // Calculate new toll
        TollTransaction newTransaction = calculateToll(routeSegment, false);
        
        // Update existing transaction with new values
        existingTransaction.setBaseAmount(newTransaction.getBaseAmount());
        existingTransaction.setDynamicMultiplier(newTransaction.getDynamicMultiplier());
        existingTransaction.setTotalAmount(newTransaction.getTotalAmount());
        existingTransaction.setPricingContext(newTransaction.getPricingContext());
        existingTransaction.addNote("Recalculated on " + LocalDateTime.now());
        
        return tollTransactionRepository.save(existingTransaction);
    }

    /**
     * Validate route segment for toll calculation
     */
    private void validateRouteSegment(RouteSegment routeSegment) {
        if (routeSegment == null) {
            throw new IllegalArgumentException("Route segment cannot be null");
        }
        
        if (!routeSegment.isCompleted()) {
            throw new IllegalArgumentException("Route segment must be completed for toll calculation");
        }
        
        if (routeSegment.getDistanceKm() == null || routeSegment.getDistanceKm().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Route segment must have valid distance");
        }
        
        if (routeSegment.hasFraudIndicators() && (routeSegment.getStatus() != SegmentStatus.VALIDATED
                || !routeReviewRepository.existsBySegmentIdAndDecision(routeSegment.getSegmentId(), RouteReview.Decision.APPROVED))) {
            throw new IllegalArgumentException("Route segment has fraud indicators and must be reviewed before billing");
        }
    }

    /**
     * Get toll zone by ID
     */
    private TollZone getTollZone(UUID tollZoneId) {
        return tollZoneRepository.findById(tollZoneId)
                .orElseThrow(() -> new IllegalArgumentException("Toll zone not found: " + tollZoneId));
    }

    /**
     * Get vehicle by ID
     */
    private Vehicle getVehicle(String vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found: " + vehicleId));
    }

    /**
     * Calculate base toll amount based on distance and zone rate
     */
    private BigDecimal calculateBaseAmount(RouteSegment routeSegment, TollZone tollZone, Vehicle vehicle) {
        BigDecimal distance = routeSegment.getDistanceKm();
        return calculateBaseAmountForDistance(distance, tollZone, vehicle);
    }

    /**
     * Calculate base toll amount for a specific distance
     */
    private BigDecimal calculateBaseAmountForDistance(BigDecimal distance, TollZone tollZone, Vehicle vehicle) {
        // Base rate per kilometer from toll zone
        BigDecimal baseRatePerKm = tollZone.getBaseRate();
        
        // Apply vehicle type multiplier
        BigDecimal vehicleMultiplier = BigDecimal.valueOf(vehicle.getVehicleType().getTollMultiplier());
        
        // Calculate base amount: distance * base_rate * vehicle_multiplier
        BigDecimal baseAmount = distance
                .multiply(baseRatePerKm)
                .multiply(vehicleMultiplier)
                .setScale(2, RoundingMode.HALF_UP);
        
        log.debug("Base amount calculation: {}km * ₹{}/km * {} = ₹{}", 
                distance, baseRatePerKm, vehicleMultiplier, baseAmount);
        
        return baseAmount;
    }

    /**
     * Calculate dynamic pricing multiplier based on applicable rules
     */
    private BigDecimal calculateDynamicMultiplier(RouteSegment routeSegment, TollZone tollZone, Vehicle vehicle) {
        // Use the new DynamicPricingService for comprehensive pricing calculation
        DynamicPricingService.PricingMultiplier pricingMultiplier = 
                dynamicPricingService.calculatePricingMultiplier(tollZone.getZoneId(), vehicle.getVehicleType());
        
        log.debug("Applied dynamic pricing multiplier: {} for zone {} and vehicle type {}", 
                pricingMultiplier.getFinalMultiplier(), tollZone.getZoneId(), vehicle.getVehicleType());
        
        return pricingMultiplier.getFinalMultiplier();
    }



    /**
     * Create toll transaction entity
     */
    private TollTransaction createTollTransaction(RouteSegment routeSegment, TollZone tollZone, 
                                                Vehicle vehicle, BigDecimal baseAmount, 
                                                BigDecimal dynamicMultiplier, BigDecimal totalAmount) {
        
        return TollTransaction.builder()
                .vehicleId(vehicle.getVehicleId())
                .routeSegmentId(routeSegment.getSegmentId())
                .tollZoneId(tollZone.getZoneId())
                .baseAmount(baseAmount)
                .dynamicMultiplier(dynamicMultiplier)
                .totalAmount(totalAmount)
                .distanceKm(routeSegment.getDistanceKm())
                .paymentStatus(PaymentStatus.PENDING)
                .transactionTime(LocalDateTime.now())
                .pricingContext(buildPricingContext(routeSegment, tollZone, vehicle, dynamicMultiplier))
                .fraudScore(calculateFraudScore(routeSegment))
                .createdBy("SYSTEM")
                .build();
    }

    /**
     * Build pricing context JSON for audit trail
     */
    private String buildPricingContext(RouteSegment routeSegment, TollZone tollZone, 
                                     Vehicle vehicle, BigDecimal dynamicMultiplier) {
        return String.format(
                "{\"tollZone\":\"%s\",\"vehicleType\":\"%s\",\"distance\":%.3f,\"baseRate\":%.2f,\"vehicleMultiplier\":%.1f,\"dynamicMultiplier\":%.3f,\"calculatedAt\":\"%s\"}",
                tollZone.getZoneName(),
                vehicle.getVehicleType().getDisplayName(),
                routeSegment.getDistanceKm().doubleValue(),
                tollZone.getBaseRate().doubleValue(),
                vehicle.getVehicleType().getTollMultiplier(),
                dynamicMultiplier.doubleValue(),
                LocalDateTime.now()
        );
    }

    /**
     * Calculate fraud score based on route segment characteristics
     */
    private BigDecimal calculateFraudScore(RouteSegment routeSegment) {
        double score = 0.0;
        
        // Check for fraud indicators
        if (routeSegment.hasFraudIndicators()) {
            score += 0.5;
        }
        
        // Check data quality
        if (!routeSegment.hasGoodDataQuality()) {
            score += 0.2;
        }
        
        // Check for impossible speeds
        if (routeSegment.getAverageSpeed() != null && 
            routeSegment.getAverageSpeed().compareTo(BigDecimal.valueOf(200)) > 0) {
            score += 0.3;
        }
        
        // Ensure score is between 0 and 1
        score = Math.min(1.0, Math.max(0.0, score));
        
        return BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Estimate distance from entry point (for active segments)
     */
    private BigDecimal estimateDistanceFromEntry(RouteSegment routeSegment, TollZone tollZone) {
        // Simple estimation: assume average distance through toll zone
        // In a real implementation, this could use route planning APIs
        double estimatedKm = tollZone.getAreaSquareKm() * 0.1; // Rough estimate
        return BigDecimal.valueOf(Math.max(1.0, estimatedKm)).setScale(3, RoundingMode.HALF_UP);
    }

    /**
     * Get toll calculation summary for a vehicle in a time period
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return toll calculation summary
     */
    public TollCalculationSummary getTollSummary(String vehicleId, LocalDateTime startTime, LocalDateTime endTime) {
        List<TollTransaction> transactions = tollTransactionRepository
                .findByVehicleIdAndTransactionTimeBetween(vehicleId, startTime, endTime);
        
        BigDecimal totalAmount = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(TollTransaction::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        
        BigDecimal totalDistance = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(TollTransaction::getDistanceKm)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        
        long transactionCount = transactions.size();
        
        return new TollCalculationSummary(vehicleId, startTime, endTime, 
                transactionCount, totalAmount, totalDistance);
    }

    /**
     * Inner class for toll calculation summary
     */
    public static class TollCalculationSummary {
        private final String vehicleId;
        private final LocalDateTime startTime;
        private final LocalDateTime endTime;
        private final long transactionCount;
        private final BigDecimal totalAmount;
        private final BigDecimal totalDistance;

        public TollCalculationSummary(String vehicleId, LocalDateTime startTime, LocalDateTime endTime,
                                    long transactionCount, BigDecimal totalAmount, BigDecimal totalDistance) {
            this.vehicleId = vehicleId;
            this.startTime = startTime;
            this.endTime = endTime;
            this.transactionCount = transactionCount;
            this.totalAmount = totalAmount;
            this.totalDistance = totalDistance;
        }

        // Getters
        public String getVehicleId() { return vehicleId; }
        public LocalDateTime getStartTime() { return startTime; }
        public LocalDateTime getEndTime() { return endTime; }
        public long getTransactionCount() { return transactionCount; }
        public BigDecimal getTotalAmount() { return totalAmount; }
        public BigDecimal getTotalDistance() { return totalDistance; }
        
        public BigDecimal getAverageRatePerKm() {
            if (totalDistance.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO;
            }
            return totalAmount.divide(totalDistance, 2, RoundingMode.HALF_UP);
        }
    }
}
