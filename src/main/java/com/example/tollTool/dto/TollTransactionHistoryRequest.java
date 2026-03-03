package com.example.tollTool.dto;

import com.example.tollTool.entity.PaymentStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Request DTO for toll transaction history queries.
 * Used for filtering and paginating transaction history.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollTransactionHistoryRequest {

    private String vehicleId;
    private UUID tollZoneId;
    private List<PaymentStatus> paymentStatuses;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    
    @Min(value = 0, message = "Page number cannot be negative")
    @Builder.Default
    private int page = 0;
    
    @Min(value = 1, message = "Page size must be at least 1")
    @Max(value = 100, message = "Page size cannot exceed 100")
    @Builder.Default
    private int size = 20;
    
    private String sortBy = "transactionTime";
    private String sortDirection = "DESC";
    
    private boolean includeDisputed;
    private boolean includeHighFraudRisk;
}