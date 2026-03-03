package com.example.tollTool.dto;

import com.example.tollTool.entity.PaymentStatus;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Response DTO for toll calculation operations.
 * Contains the calculated toll information and transaction details.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollCalculationResponse {

    private UUID transactionId;
    private String vehicleId;
    private UUID routeSegmentId;
    private UUID tollZoneId;
    private String tollZoneName;
    private BigDecimal baseAmount;
    private BigDecimal dynamicMultiplier;
    private BigDecimal totalAmount;
    private BigDecimal distanceKm;
    private PaymentStatus paymentStatus;
    private LocalDateTime transactionTime;
    private BigDecimal fraudScore;
    private String pricingContext;
    private boolean isEstimate;
    private String calculationMessage;

    /**
     * Create response from toll calculation for completed transaction
     */
    public static TollCalculationResponse fromTransaction(UUID transactionId, String vehicleId, 
                                                        UUID routeSegmentId, UUID tollZoneId, 
                                                        String tollZoneName, BigDecimal baseAmount, 
                                                        BigDecimal dynamicMultiplier, BigDecimal totalAmount, 
                                                        BigDecimal distanceKm, PaymentStatus paymentStatus, 
                                                        LocalDateTime transactionTime, BigDecimal fraudScore, 
                                                        String pricingContext) {
        return TollCalculationResponse.builder()
                .transactionId(transactionId)
                .vehicleId(vehicleId)
                .routeSegmentId(routeSegmentId)
                .tollZoneId(tollZoneId)
                .tollZoneName(tollZoneName)
                .baseAmount(baseAmount)
                .dynamicMultiplier(dynamicMultiplier)
                .totalAmount(totalAmount)
                .distanceKm(distanceKm)
                .paymentStatus(paymentStatus)
                .transactionTime(transactionTime)
                .fraudScore(fraudScore)
                .pricingContext(pricingContext)
                .isEstimate(false)
                .calculationMessage("Toll calculated successfully")
                .build();
    }

    /**
     * Create response for toll estimate
     */
    public static TollCalculationResponse forEstimate(String vehicleId, UUID routeSegmentId, 
                                                    UUID tollZoneId, String tollZoneName, 
                                                    BigDecimal estimatedAmount, BigDecimal distanceKm) {
        return TollCalculationResponse.builder()
                .vehicleId(vehicleId)
                .routeSegmentId(routeSegmentId)
                .tollZoneId(tollZoneId)
                .tollZoneName(tollZoneName)
                .totalAmount(estimatedAmount)
                .distanceKm(distanceKm)
                .isEstimate(true)
                .calculationMessage("Toll estimate calculated")
                .build();
    }

    /**
     * Get formatted amount string
     */
    public String getFormattedAmount() {
        if (totalAmount == null) {
            return "₹0.00";
        }
        return String.format("₹%.2f", totalAmount.doubleValue());
    }

    /**
     * Get rate per kilometer
     */
    public BigDecimal getRatePerKm() {
        if (totalAmount == null || distanceKm == null || distanceKm.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return totalAmount.divide(distanceKm, 2, BigDecimal.ROUND_HALF_UP);
    }

    /**
     * Check if this is a high-value transaction
     */
    public boolean isHighValue() {
        return totalAmount != null && totalAmount.compareTo(BigDecimal.valueOf(500)) > 0;
    }

    /**
     * Check if fraud score is high
     */
    public boolean hasHighFraudRisk() {
        return fraudScore != null && fraudScore.compareTo(BigDecimal.valueOf(0.7)) > 0;
    }
}