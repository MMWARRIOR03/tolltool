package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * TollTransaction entity representing toll payment transactions in the system.
 * Maps to the toll_transactions table with payment status tracking and audit trail.
 */
@Entity
@Table(name = "toll_transactions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_toll_transactions_route_segment", columnNames = "route_segment_id")
}, indexes = {
    @Index(name = "idx_toll_transactions_vehicle_time", columnList = "vehicleId, transactionTime"),
    @Index(name = "idx_toll_transactions_status", columnList = "paymentStatus"),
    @Index(name = "idx_toll_transactions_route_segment", columnList = "routeSegmentId"),
    @Index(name = "idx_toll_transactions_payment_ref", columnList = "paymentReference"),
    @Index(name = "idx_toll_transactions_amount", columnList = "totalAmount"),
    @Index(name = "idx_toll_transactions_time", columnList = "transactionTime")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "vehicle_id", length = 50, nullable = false)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Column(name = "route_segment_id", nullable = false)
    @NotNull(message = "Route segment ID cannot be null")
    private UUID routeSegmentId;

    @Column(name = "toll_zone_id", nullable = false)
    @NotNull(message = "Toll zone ID cannot be null")
    private UUID tollZoneId;

    @Column(name = "base_amount", precision = 10, scale = 2, nullable = false)
    @NotNull(message = "Base amount cannot be null")
    @DecimalMin(value = "0.0", message = "Base amount cannot be negative")
    @DecimalMax(value = "10000.0", message = "Base amount cannot exceed ₹10,000")
    private BigDecimal baseAmount;

    @Column(name = "dynamic_multiplier", precision = 5, scale = 3, nullable = false)
    @NotNull(message = "Dynamic multiplier cannot be null")
    @DecimalMin(value = "0.1", message = "Dynamic multiplier cannot be less than 0.1")
    @DecimalMax(value = "10.0", message = "Dynamic multiplier cannot exceed 10.0")
    @Builder.Default
    private BigDecimal dynamicMultiplier = BigDecimal.ONE;

    @Column(name = "total_amount", precision = 10, scale = 2, nullable = false)
    @NotNull(message = "Total amount cannot be null")
    @DecimalMin(value = "0.0", message = "Total amount cannot be negative")
    @DecimalMax(value = "50000.0", message = "Total amount cannot exceed ₹50,000")
    private BigDecimal totalAmount;

    @Column(name = "distance_km", precision = 10, scale = 3, nullable = false)
    @NotNull(message = "Distance cannot be null")
    @DecimalMin(value = "0.001", message = "Distance must be at least 1 meter")
    @DecimalMax(value = "10000.0", message = "Distance cannot exceed 10,000 km")
    private BigDecimal distanceKm;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false)
    @NotNull(message = "Payment status cannot be null")
    @Builder.Default
    private PaymentStatus paymentStatus = PaymentStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method")
    private PaymentMethod paymentMethod;

    @Column(name = "payment_reference", length = 100)
    @Size(max = 100, message = "Payment reference cannot exceed 100 characters")
    private String paymentReference;

    @Column(name = "gateway_transaction_id", length = 100)
    @Size(max = 100, message = "Gateway transaction ID cannot exceed 100 characters")
    private String gatewayTransactionId;

    @Column(name = "transaction_time", nullable = false)
    @NotNull(message = "Transaction time cannot be null")
    private LocalDateTime transactionTime;

    @Column(name = "payment_processed_at")
    private LocalDateTime paymentProcessedAt;

    @Column(name = "retry_count", nullable = false)
    @Min(value = 0, message = "Retry count cannot be negative")
    @Max(value = 10, message = "Retry count cannot exceed 10")
    @Builder.Default
    private Integer retryCount = 0;

    @Column(name = "failure_reason", length = 500)
    @Size(max = 500, message = "Failure reason cannot exceed 500 characters")
    private String failureReason;

    @Column(name = "pricing_context", columnDefinition = "TEXT")
    private String pricingContext; // JSON string containing pricing rule details

    @Column(name = "fraud_score", precision = 3, scale = 2)
    @DecimalMin(value = "0.0", message = "Fraud score cannot be negative")
    @DecimalMax(value = "1.0", message = "Fraud score cannot exceed 1.0")
    private BigDecimal fraudScore;

    @Column(name = "is_disputed", nullable = false)
    @NotNull(message = "Disputed flag cannot be null")
    @Builder.Default
    private Boolean isDisputed = false;

    @Column(name = "dispute_reason", length = 500)
    @Size(max = 500, message = "Dispute reason cannot exceed 500 characters")
    private String disputeReason;

    @Column(name = "notes", length = 1000)
    @Size(max = 1000, message = "Notes cannot exceed 1000 characters")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "created_by", length = 50)
    @Size(max = 50, message = "Created by cannot exceed 50 characters")
    private String createdBy;

    @Column(name = "updated_by", length = 50)
    @Size(max = 50, message = "Updated by cannot exceed 50 characters")
    private String updatedBy;

    // Relationships
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", referencedColumnName = "vehicle_id", insertable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_segment_id", referencedColumnName = "segment_id", insertable = false, updatable = false)
    private RouteSegment routeSegment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "toll_zone_id", referencedColumnName = "zone_id", insertable = false, updatable = false)
    private TollZone tollZone;

    /**
     * Calculate the total amount based on base amount and dynamic multiplier
     */
    public void calculateTotalAmount() {
        if (baseAmount != null && dynamicMultiplier != null) {
            this.totalAmount = baseAmount.multiply(dynamicMultiplier).setScale(2, BigDecimal.ROUND_HALF_UP);
        }
    }

    /**
     * Calculate the rate per kilometer
     * @return rate per kilometer
     */
    public BigDecimal getRatePerKm() {
        if (totalAmount != null && distanceKm != null && distanceKm.compareTo(BigDecimal.ZERO) > 0) {
            return totalAmount.divide(distanceKm, 2, BigDecimal.ROUND_HALF_UP);
        }
        return BigDecimal.ZERO;
    }

    /**
     * Mark payment as completed
     * @param paymentReference the payment reference from gateway
     * @param gatewayTransactionId the gateway transaction ID
     */
    public void markPaymentCompleted(String paymentReference, String gatewayTransactionId) {
        this.paymentStatus = PaymentStatus.COMPLETED;
        this.paymentReference = paymentReference;
        this.gatewayTransactionId = gatewayTransactionId;
        this.paymentProcessedAt = LocalDateTime.now();
        this.failureReason = null;
    }

    /**
     * Mark payment as failed
     * @param reason the failure reason
     */
    public void markPaymentFailed(String reason) {
        this.paymentStatus = PaymentStatus.FAILED;
        this.failureReason = reason;
        this.retryCount++;
    }

    /**
     * Mark payment as processing
     * @param gatewayTransactionId the gateway transaction ID
     */
    public void markPaymentProcessing(String gatewayTransactionId) {
        this.paymentStatus = PaymentStatus.PROCESSING;
        this.gatewayTransactionId = gatewayTransactionId;
    }

    /**
     * Cancel the payment
     * @param reason the cancellation reason
     */
    public void cancelPayment(String reason) {
        this.paymentStatus = PaymentStatus.CANCELLED;
        this.failureReason = reason;
    }

    /**
     * Refund the payment
     * @param reason the refund reason
     */
    public void refundPayment(String reason) {
        if (paymentStatus == PaymentStatus.COMPLETED) {
            this.paymentStatus = PaymentStatus.REFUNDED;
            this.notes = (notes != null ? notes + "; " : "") + "Refunded: " + reason;
        }
    }

    /**
     * Mark payment as expired
     */
    public void markPaymentExpired() {
        this.paymentStatus = PaymentStatus.EXPIRED;
        this.failureReason = "Payment request expired";
    }

    /**
     * Dispute the transaction
     * @param reason the dispute reason
     */
    public void disputeTransaction(String reason) {
        this.isDisputed = true;
        this.disputeReason = reason;
        this.paymentStatus = PaymentStatus.DISPUTED;
    }

    /**
     * Resolve the dispute
     * @param resolution the dispute resolution
     */
    public void resolveDispute(String resolution) {
        this.isDisputed = false;
        this.disputeReason = null;
        this.paymentStatus = PaymentStatus.COMPLETED;
        this.notes = (notes != null ? notes + "; " : "") + "Dispute resolved: " + resolution;
    }

    /**
     * Check if payment can be retried
     * @return true if payment can be retried
     */
    public boolean canRetry() {
        return paymentStatus.canRetry() && retryCount < 3;
    }

    /**
     * Check if payment is successful
     * @return true if payment is completed
     */
    public boolean isPaymentSuccessful() {
        return paymentStatus.isSuccessful();
    }

    /**
     * Check if payment is in progress
     * @return true if payment is pending or processing
     */
    public boolean isPaymentInProgress() {
        return paymentStatus.isInProgress();
    }

    /**
     * Check if payment has failed
     * @return true if payment failed, was cancelled, or expired
     */
    public boolean isPaymentFailed() {
        return paymentStatus.isFailed();
    }

    /**
     * Check if transaction has high fraud risk
     * @return true if fraud score is above 0.7
     */
    public boolean hasHighFraudRisk() {
        return fraudScore != null && fraudScore.compareTo(BigDecimal.valueOf(0.7)) > 0;
    }

    /**
     * Check if transaction amount is significant
     * @return true if total amount is above ₹500
     */
    public boolean isSignificantAmount() {
        return totalAmount != null && totalAmount.compareTo(BigDecimal.valueOf(500.0)) > 0;
    }

    /**
     * Get formatted transaction information
     * @return formatted string with transaction details
     */
    public String getTransactionInfo() {
        return String.format("Transaction %s: Vehicle %s - ₹%.2f (%.2f km) - %s", 
            transactionId != null ? transactionId.toString().substring(0, 8) : "NEW",
            vehicleId,
            totalAmount != null ? totalAmount.doubleValue() : 0.0,
            distanceKm != null ? distanceKm.doubleValue() : 0.0,
            paymentStatus.getDisplayName()
        );
    }

    /**
     * Get the savings or surcharge compared to base amount
     * @return positive value for surcharge, negative for savings
     */
    public BigDecimal getSurchargeAmount() {
        if (totalAmount != null && baseAmount != null) {
            return totalAmount.subtract(baseAmount);
        }
        return BigDecimal.ZERO;
    }

    /**
     * Get the percentage change from base amount
     * @return percentage change (positive for increase, negative for decrease)
     */
    public BigDecimal getPercentageChange() {
        if (baseAmount != null && baseAmount.compareTo(BigDecimal.ZERO) > 0 && totalAmount != null) {
            BigDecimal change = totalAmount.subtract(baseAmount);
            return change.divide(baseAmount, 4, BigDecimal.ROUND_HALF_UP).multiply(BigDecimal.valueOf(100));
        }
        return BigDecimal.ZERO;
    }

    /**
     * Check if this is a discounted transaction
     * @return true if total amount is less than base amount
     */
    public boolean isDiscounted() {
        return totalAmount != null && baseAmount != null && totalAmount.compareTo(baseAmount) < 0;
    }

    /**
     * Check if this is a surge-priced transaction
     * @return true if total amount is more than base amount
     */
    public boolean isSurgePrice() {
        return totalAmount != null && baseAmount != null && totalAmount.compareTo(baseAmount) > 0;
    }

    /**
     * Add a note to the transaction
     * @param note the note to add
     */
    public void addNote(String note) {
        if (note != null && !note.trim().isEmpty()) {
            if (this.notes == null || this.notes.trim().isEmpty()) {
                this.notes = note;
            } else {
                this.notes += "; " + note;
            }
        }
    }

    /**
     * Set fraud score and add note if high risk
     * @param score the fraud score
     */
    public void setFraudScore(BigDecimal score) {
        this.fraudScore = score;
        if (hasHighFraudRisk()) {
            addNote("High fraud risk detected (score: " + score + ")");
        }
    }
}
