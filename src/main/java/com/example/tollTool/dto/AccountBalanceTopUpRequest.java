package com.example.tollTool.dto;

import com.example.tollTool.entity.PaymentMethod;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

/**
 * Request DTO for account balance top-up operations.
 * Used when users add money to their account balance.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountBalanceTopUpRequest {

    @NotNull(message = "Amount cannot be null")
    @DecimalMin(value = "10.0", message = "Minimum top-up amount is ₹10")
    @DecimalMax(value = "50000.0", message = "Maximum top-up amount is ₹50,000")
    @Digits(integer = 8, fraction = 2, message = "Amount must have at most two decimal places")
    private BigDecimal amount;

    @NotBlank(message = "Idempotency key is required")
    @Pattern(regexp = "^[A-Za-z0-9._:-]{1,128}$", message = "Invalid idempotency key")
    private String idempotencyKey;

    @NotNull(message = "Payment method cannot be null")
    private PaymentMethod paymentMethod;

    @Size(max = 100, message = "Payment reference cannot exceed 100 characters")
    private String paymentReference;

    @Size(max = 500, message = "Notes cannot exceed 500 characters")
    private String notes;

    // UPI specific fields
    @Size(max = 100, message = "UPI ID cannot exceed 100 characters")
    private String upiId;

    // Credit card specific fields
    @Size(max = 20, message = "Card number cannot exceed 20 characters")
    @ToString.Exclude
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String cardNumber;

    @Size(max = 50, message = "Card holder name cannot exceed 50 characters")
    private String cardHolderName;

    @Pattern(regexp = "^(0[1-9]|1[0-2])/([0-9]{2})$", message = "Expiry date must be in MM/YY format")
    private String expiryDate;

    @Size(min = 3, max = 4, message = "CVV must be 3 or 4 digits")
    @Pattern(regexp = "^[0-9]{3,4}$", message = "CVV must contain only digits")
    @ToString.Exclude
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String cvv;

    // FASTag specific fields
    @Size(max = 50, message = "FASTag ID cannot exceed 50 characters")
    private String fasTagId;

    /**
     * Validate payment method specific fields
     */
    public boolean isValidForPaymentMethod() {
        if (paymentMethod == null) return false;
        switch (paymentMethod) {
            case UPI:
                return upiId != null && !upiId.trim().isEmpty();
            case CREDIT_CARD:
                return cardNumber != null && !cardNumber.trim().isEmpty() &&
                       cardHolderName != null && !cardHolderName.trim().isEmpty() &&
                       expiryDate != null && !expiryDate.trim().isEmpty() &&
                       cvv != null && !cvv.trim().isEmpty();
            case FASTAG:
                return fasTagId != null && !fasTagId.trim().isEmpty();
            default:
                return true;
        }
    }

    /**
     * Get masked card number for display
     */
    public String getMaskedCardNumber() {
        if (cardNumber == null || cardNumber.length() < 4) {
            return cardNumber;
        }
        return "**** **** **** " + cardNumber.substring(cardNumber.length() - 4);
    }

    /**
     * Get masked UPI ID for display
     */
    public String getMaskedUpiId() {
        if (upiId == null || !upiId.contains("@")) {
            return upiId;
        }
        String[] parts = upiId.split("@");
        String username = parts[0];
        String provider = parts[1];
        
        if (username.length() <= 2) {
            return upiId;
        }
        
        String maskedUsername = username.substring(0, 2) + "***" + username.substring(username.length() - 1);
        return maskedUsername + "@" + provider;
    }
}
