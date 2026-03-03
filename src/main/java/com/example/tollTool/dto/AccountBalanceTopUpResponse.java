package com.example.tollTool.dto;

import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Response DTO for account balance top-up operations.
 * Returned after processing a top-up request.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountBalanceTopUpResponse {

    private String transactionId;
    private String userId;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal amount;
    
    private String formattedAmount;
    private PaymentMethod paymentMethod;
    private PaymentStatus paymentStatus;
    private String paymentStatusDisplayName;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal previousBalance;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal newBalance;
    
    private String formattedPreviousBalance;
    private String formattedNewBalance;
    
    private String paymentReference;
    private String gatewayTransactionId;
    private String maskedPaymentDetails;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime transactionTime;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime processedAt;
    
    private String notes;
    private String failureReason;
    private Boolean successful;
    private Boolean canRetry;
    
    /**
     * Create a successful top-up response
     */
    public static AccountBalanceTopUpResponse success(String transactionId, String userId, 
                                                     BigDecimal amount, PaymentMethod paymentMethod,
                                                     BigDecimal previousBalance, BigDecimal newBalance,
                                                     String paymentReference, String gatewayTransactionId) {
        return AccountBalanceTopUpResponse.builder()
                .transactionId(transactionId)
                .userId(userId)
                .amount(amount)
                .formattedAmount(String.format("₹%.2f", amount.doubleValue()))
                .paymentMethod(paymentMethod)
                .paymentStatus(PaymentStatus.COMPLETED)
                .paymentStatusDisplayName(PaymentStatus.COMPLETED.getDisplayName())
                .previousBalance(previousBalance)
                .newBalance(newBalance)
                .formattedPreviousBalance(String.format("₹%.2f", previousBalance.doubleValue()))
                .formattedNewBalance(String.format("₹%.2f", newBalance.doubleValue()))
                .paymentReference(paymentReference)
                .gatewayTransactionId(gatewayTransactionId)
                .transactionTime(LocalDateTime.now())
                .processedAt(LocalDateTime.now())
                .successful(true)
                .canRetry(false)
                .build();
    }

    /**
     * Create a failed top-up response
     */
    public static AccountBalanceTopUpResponse failure(String transactionId, String userId,
                                                     BigDecimal amount, PaymentMethod paymentMethod,
                                                     String failureReason, boolean canRetry) {
        return AccountBalanceTopUpResponse.builder()
                .transactionId(transactionId)
                .userId(userId)
                .amount(amount)
                .formattedAmount(String.format("₹%.2f", amount.doubleValue()))
                .paymentMethod(paymentMethod)
                .paymentStatus(PaymentStatus.FAILED)
                .paymentStatusDisplayName(PaymentStatus.FAILED.getDisplayName())
                .transactionTime(LocalDateTime.now())
                .failureReason(failureReason)
                .successful(false)
                .canRetry(canRetry)
                .build();
    }

    /**
     * Create a pending top-up response
     */
    public static AccountBalanceTopUpResponse pending(String transactionId, String userId,
                                                     BigDecimal amount, PaymentMethod paymentMethod,
                                                     String gatewayTransactionId) {
        return AccountBalanceTopUpResponse.builder()
                .transactionId(transactionId)
                .userId(userId)
                .amount(amount)
                .formattedAmount(String.format("₹%.2f", amount.doubleValue()))
                .paymentMethod(paymentMethod)
                .paymentStatus(PaymentStatus.PROCESSING)
                .paymentStatusDisplayName(PaymentStatus.PROCESSING.getDisplayName())
                .gatewayTransactionId(gatewayTransactionId)
                .transactionTime(LocalDateTime.now())
                .successful(false)
                .canRetry(false)
                .build();
    }
}