package com.example.tollTool.dto;

import com.example.tollTool.entity.PaymentStatus;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for toll transaction history queries.
 * Contains paginated transaction history with summary statistics.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollTransactionHistoryResponse {

    private List<TollTransactionSummary> transactions;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean hasNext;
    private boolean hasPrevious;
    
    // Summary statistics
    private BigDecimal totalAmount;
    private BigDecimal totalDistance;
    private long completedTransactions;
    private long pendingTransactions;
    private long failedTransactions;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TollTransactionSummary {
        private UUID transactionId;
        private String vehicleId;
        private UUID tollZoneId;
        private String tollZoneName;
        private BigDecimal totalAmount;
        private BigDecimal distanceKm;
        private PaymentStatus paymentStatus;
        private LocalDateTime transactionTime;
        private LocalDateTime paymentProcessedAt;
        private BigDecimal fraudScore;
        private boolean isDisputed;
        private String paymentReference;
        private String notes;
    }
}