package com.example.tollTool.service;

import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.RouteReview;
import com.example.tollTool.repository.RouteReviewRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Service for validating payment methods and transaction data
 * before processing payments.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentValidationService {

    private final RouteReviewRepository routeReviewRepository;

    @Value("${app.payment.min-amount:1.0}")
    private BigDecimal minPaymentAmount;

    @Value("${app.payment.max-amount:50000.0}")
    private BigDecimal maxPaymentAmount;

    @Value("${app.payment.upi-max-amount:100000.0}")
    private BigDecimal upiMaxAmount;

    @Value("${app.payment.card-max-amount:200000.0}")
    private BigDecimal cardMaxAmount;

    // Regex patterns for validation
    private static final Pattern UPI_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+$");
    private static final Pattern CARD_NUMBER_PATTERN = Pattern.compile("^[0-9]{13,19}$");
    private static final Pattern FASTAG_ID_PATTERN = Pattern.compile("^[A-Z0-9]{10,16}$");

    /**
     * Validate payment for a toll transaction
     * @param transaction the transaction to validate
     * @return validation result with success/failure and error message
     */
    public PaymentValidationResult validatePayment(TollTransaction transaction) {
        log.debug("Validating payment for transaction: {}", transaction.getTransactionId());

        try {
            // Validate transaction basic data
            if (transaction == null) {
                return PaymentValidationResult.failure("Transaction cannot be null");
            }

            if (transaction.getTransactionId() == null) {
                return PaymentValidationResult.failure("Transaction ID cannot be null");
            }

            if (transaction.getVehicleId() == null || transaction.getVehicleId().trim().isEmpty()) {
                return PaymentValidationResult.failure("Vehicle ID cannot be null or empty");
            }

            // Validate payment amount
            PaymentValidationResult amountValidation = validateAmount(transaction.getTotalAmount());
            if (!amountValidation.isValid()) {
                return amountValidation;
            }

            // Validate payment method
            PaymentValidationResult methodValidation = validatePaymentMethod(
                transaction.getPaymentMethod(), transaction.getTotalAmount());
            if (!methodValidation.isValid()) {
                return methodValidation;
            }

            // Validate transaction status
            if (transaction.getPaymentStatus() == null) {
                return PaymentValidationResult.failure("Payment status cannot be null");
            }

            // Check if transaction is already processed
            if (transaction.isPaymentSuccessful()) {
                return PaymentValidationResult.failure("Transaction is already completed");
            }

            // Check if transaction is cancelled
            if (transaction.getPaymentStatus().name().equals("CANCELLED")) {
                return PaymentValidationResult.failure("Cannot process cancelled transaction");
            }

            if (transaction.getPaymentStatus() != com.example.tollTool.entity.PaymentStatus.PENDING
                    && transaction.getPaymentStatus() != com.example.tollTool.entity.PaymentStatus.FAILED) {
                return PaymentValidationResult.failure("Payment cannot be processed in the current status");
            }

            // Validate fraud score if present
            if (transaction.getFraudScore() != null &&
                transaction.getFraudScore().compareTo(BigDecimal.valueOf(0.8)) > 0 &&
                (transaction.getRouteSegmentId() == null || !routeReviewRepository.existsBySegmentIdAndDecision(
                        transaction.getRouteSegmentId(), RouteReview.Decision.APPROVED))) {
                return PaymentValidationResult.failure("Transaction blocked due to high fraud risk");
            }

            // Check retry limits
            if (transaction.getRetryCount() != null && transaction.getRetryCount() >= 3) {
                return PaymentValidationResult.failure("Maximum retry attempts exceeded");
            }

            log.debug("Payment validation successful for transaction: {}", transaction.getTransactionId());
            return PaymentValidationResult.success();

        } catch (Exception e) {
            log.error("Error validating payment for transaction {}: {}", 
                transaction.getTransactionId(), e.getMessage(), e);
            return PaymentValidationResult.failure("Validation error: " + e.getMessage());
        }
    }

    /**
     * Validate payment method and amount
     * @param paymentMethod the payment method to validate
     * @param amount the transaction amount
     * @return validation result
     */
    public PaymentValidationResult validatePaymentMethod(PaymentMethod paymentMethod, BigDecimal amount) {
        if (paymentMethod == null) {
            return PaymentValidationResult.failure("Payment method cannot be null");
        }

        // Validate amount limits for specific payment methods
        switch (paymentMethod) {
            case UPI:
                if (amount.compareTo(upiMaxAmount) > 0) {
                    return PaymentValidationResult.failure(
                        String.format("UPI payment amount cannot exceed ₹%.2f", upiMaxAmount.doubleValue()));
                }
                break;
            
            case CREDIT_CARD:
            case DEBIT_CARD:
                if (amount.compareTo(cardMaxAmount) > 0) {
                    return PaymentValidationResult.failure(
                        String.format("Card payment amount cannot exceed ₹%.2f", cardMaxAmount.doubleValue()));
                }
                break;
            
            case FASTAG:
                // FASTag typically has lower limits
                if (amount.compareTo(BigDecimal.valueOf(10000)) > 0) {
                    return PaymentValidationResult.failure("FASTag payment amount cannot exceed ₹10,000");
                }
                break;
            
            case CASH:
                return PaymentValidationResult.failure("Cash payments not supported for GPS toll system");
            
            default:
                // Other payment methods use default limits
                break;
        }

        return PaymentValidationResult.success();
    }

    /**
     * Validate payment method with additional parameters (convenience method)
     * @param paymentMethod the payment method
     * @param amount the amount
     * @return true if valid
     */
    public boolean isPaymentMethodValid(PaymentMethod paymentMethod, BigDecimal amount) {
        return validatePaymentMethod(paymentMethod, amount).isValid();
    }

    /**
     * Validate payment amount
     * @param amount the amount to validate
     * @return validation result
     */
    private PaymentValidationResult validateAmount(BigDecimal amount) {
        if (amount == null) {
            return PaymentValidationResult.failure("Payment amount cannot be null");
        }

        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            return PaymentValidationResult.failure("Payment amount must be greater than zero");
        }

        if (amount.compareTo(minPaymentAmount) < 0) {
            return PaymentValidationResult.failure(
                String.format("Payment amount cannot be less than ₹%.2f", minPaymentAmount.doubleValue()));
        }

        if (amount.compareTo(maxPaymentAmount) > 0) {
            return PaymentValidationResult.failure(
                String.format("Payment amount cannot exceed ₹%.2f", maxPaymentAmount.doubleValue()));
        }

        // Check for reasonable decimal places (max 2)
        if (amount.scale() > 2) {
            return PaymentValidationResult.failure("Payment amount cannot have more than 2 decimal places");
        }

        return PaymentValidationResult.success();
    }

    /**
     * Validate UPI ID format
     * @param upiId the UPI ID to validate
     * @return true if valid
     */
    public boolean validateUpiId(String upiId) {
        if (upiId == null || upiId.trim().isEmpty()) {
            return false;
        }
        return UPI_ID_PATTERN.matcher(upiId.trim()).matches();
    }

    /**
     * Validate card number format (basic validation)
     * @param cardNumber the card number to validate
     * @return true if valid
     */
    public boolean validateCardNumber(String cardNumber) {
        if (cardNumber == null || cardNumber.trim().isEmpty()) {
            return false;
        }
        
        // Remove spaces and dashes
        String cleanCardNumber = cardNumber.replaceAll("[\\s-]", "");
        
        // Check format
        if (!CARD_NUMBER_PATTERN.matcher(cleanCardNumber).matches()) {
            return false;
        }
        
        // Luhn algorithm check
        return isValidLuhn(cleanCardNumber);
    }

    /**
     * Validate FASTag ID format
     * @param fastagId the FASTag ID to validate
     * @return true if valid
     */
    public boolean validateFastagId(String fastagId) {
        if (fastagId == null || fastagId.trim().isEmpty()) {
            return false;
        }
        return FASTAG_ID_PATTERN.matcher(fastagId.trim().toUpperCase()).matches();
    }

    /**
     * Luhn algorithm for card number validation
     * @param cardNumber the card number to check
     * @return true if valid according to Luhn algorithm
     */
    private boolean isValidLuhn(String cardNumber) {
        int sum = 0;
        boolean alternate = false;
        
        for (int i = cardNumber.length() - 1; i >= 0; i--) {
            int digit = Character.getNumericValue(cardNumber.charAt(i));
            
            if (alternate) {
                digit *= 2;
                if (digit > 9) {
                    digit = (digit % 10) + 1;
                }
            }
            
            sum += digit;
            alternate = !alternate;
        }
        
        return (sum % 10) == 0;
    }

    /**
     * Check if payment method supports instant processing
     * @param paymentMethod the payment method to check
     * @return true if supports instant processing
     */
    public boolean supportsInstantProcessing(PaymentMethod paymentMethod) {
        return paymentMethod != null && paymentMethod.supportsInstantProcessing();
    }

    /**
     * Check if payment method is electronic
     * @param paymentMethod the payment method to check
     * @return true if electronic
     */
    public boolean isElectronicPayment(PaymentMethod paymentMethod) {
        return paymentMethod != null && paymentMethod.isElectronic();
    }

    /**
     * Get maximum allowed amount for payment method
     * @param paymentMethod the payment method
     * @return maximum allowed amount
     */
    public BigDecimal getMaxAllowedAmount(PaymentMethod paymentMethod) {
        if (paymentMethod == null) {
            return maxPaymentAmount;
        }
        
        return switch (paymentMethod) {
            case UPI -> upiMaxAmount;
            case CREDIT_CARD, DEBIT_CARD -> cardMaxAmount;
            case FASTAG -> BigDecimal.valueOf(10000);
            case WALLET -> BigDecimal.valueOf(50000);
            case NET_BANKING -> BigDecimal.valueOf(100000);
            default -> maxPaymentAmount;
        };
    }

    /**
     * Get minimum allowed amount for payment method
     * @param paymentMethod the payment method
     * @return minimum allowed amount
     */
    public BigDecimal getMinAllowedAmount(PaymentMethod paymentMethod) {
        if (paymentMethod == null) {
            return minPaymentAmount;
        }
        
        return switch (paymentMethod) {
            case UPI -> BigDecimal.valueOf(1.0);
            case CREDIT_CARD, DEBIT_CARD -> BigDecimal.valueOf(10.0);
            case FASTAG -> BigDecimal.valueOf(5.0);
            case WALLET -> BigDecimal.valueOf(1.0);
            case NET_BANKING -> BigDecimal.valueOf(10.0);
            default -> minPaymentAmount;
        };
    }
}
