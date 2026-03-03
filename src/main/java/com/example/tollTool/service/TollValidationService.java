package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.TollTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Service for validating toll transactions and detecting potential issues.
 * Provides business rule validation and fraud detection for toll calculations.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TollValidationService {

    private final TollTransactionRepository tollTransactionRepository;

    /**
     * Validate a toll transaction before processing
     * @param transaction the toll transaction to validate
     * @return validation result
     */
    public TollValidationResult validateTransaction(TollTransaction transaction) {
        log.debug("Validating toll transaction: {}", transaction.getTransactionId());
        
        TollValidationResult result = new TollValidationResult();
        
        // Basic validation
        validateBasicFields(transaction, result);
        
        // Business rule validation
        validateBusinessRules(transaction, result);
        
        // Fraud detection
        validateForFraud(transaction, result);
        
        // Duplicate detection
        validateForDuplicates(transaction, result);
        
        log.debug("Validation completed for transaction {}: {} errors, {} warnings", 
                transaction.getTransactionId(), result.getErrorCount(), result.getWarningCount());
        
        return result;
    }

    /**
     * Validate basic required fields
     */
    private void validateBasicFields(TollTransaction transaction, TollValidationResult result) {
        if (transaction.getVehicleId() == null || transaction.getVehicleId().trim().isEmpty()) {
            result.addError("Vehicle ID is required");
        }
        
        if (transaction.getRouteSegmentId() == null) {
            result.addError("Route segment ID is required");
        }
        
        if (transaction.getTollZoneId() == null) {
            result.addError("Toll zone ID is required");
        }
        
        if (transaction.getBaseAmount() == null || transaction.getBaseAmount().compareTo(BigDecimal.ZERO) < 0) {
            result.addError("Base amount must be non-negative");
        }
        
        if (transaction.getTotalAmount() == null || transaction.getTotalAmount().compareTo(BigDecimal.ZERO) < 0) {
            result.addError("Total amount must be non-negative");
        }
        
        if (transaction.getDistanceKm() == null || transaction.getDistanceKm().compareTo(BigDecimal.ZERO) <= 0) {
            result.addError("Distance must be positive");
        }
        
        if (transaction.getDynamicMultiplier() == null || 
            transaction.getDynamicMultiplier().compareTo(BigDecimal.valueOf(0.1)) < 0 ||
            transaction.getDynamicMultiplier().compareTo(BigDecimal.valueOf(10.0)) > 0) {
            result.addError("Dynamic multiplier must be between 0.1 and 10.0");
        }
    }

    /**
     * Validate business rules
     */
    private void validateBusinessRules(TollTransaction transaction, TollValidationResult result) {
        // Check if total amount matches calculation
        if (transaction.getBaseAmount() != null && transaction.getDynamicMultiplier() != null) {
            BigDecimal expectedTotal = transaction.getBaseAmount()
                    .multiply(transaction.getDynamicMultiplier())
                    .setScale(2, BigDecimal.ROUND_HALF_UP);
            
            if (transaction.getTotalAmount().compareTo(expectedTotal) != 0) {
                result.addError("Total amount does not match base amount × dynamic multiplier");
            }
        }
        
        // Check for reasonable distance limits
        if (transaction.getDistanceKm() != null) {
            if (transaction.getDistanceKm().compareTo(BigDecimal.valueOf(1000)) > 0) {
                result.addWarning("Distance exceeds 1000 km, please verify");
            }
            
            if (transaction.getDistanceKm().compareTo(BigDecimal.valueOf(0.001)) < 0) {
                result.addWarning("Distance is less than 1 meter, please verify");
            }
        }
        
        // Check for reasonable toll amounts
        if (transaction.getTotalAmount() != null) {
            if (transaction.getTotalAmount().compareTo(BigDecimal.valueOf(10000)) > 0) {
                result.addWarning("Toll amount exceeds ₹10,000, please verify");
            }
            
            if (transaction.getTotalAmount().compareTo(BigDecimal.valueOf(0.01)) < 0) {
                result.addWarning("Toll amount is less than ₹0.01, please verify");
            }
        }
        
        // Check rate per kilometer
        if (transaction.getTotalAmount() != null && transaction.getDistanceKm() != null) {
            BigDecimal ratePerKm = transaction.getRatePerKm();
            if (ratePerKm.compareTo(BigDecimal.valueOf(1000)) > 0) {
                result.addWarning("Rate per km exceeds ₹1000, please verify pricing rules");
            }
        }
    }

    /**
     * Validate for potential fraud indicators
     */
    private void validateForFraud(TollTransaction transaction, TollValidationResult result) {
        // Check fraud score
        if (transaction.getFraudScore() != null && 
            transaction.getFraudScore().compareTo(BigDecimal.valueOf(0.7)) > 0) {
            result.addWarning("High fraud score detected: " + transaction.getFraudScore());
        }
        
        // Check for suspicious patterns
        if (transaction.getVehicleId() != null) {
            // Check for rapid consecutive transactions
            List<TollTransaction> recentTransactions = tollTransactionRepository
                    .findRecentTransactionsForVehicle(transaction.getVehicleId(), 
                            LocalDateTime.now().minusMinutes(5));
            
            if (recentTransactions.size() > 3) {
                result.addWarning("Multiple transactions in short time period for vehicle: " + 
                        transaction.getVehicleId());
            }
            
            // Check for unusually high amounts for this vehicle
            List<TollTransaction> vehicleHistory = tollTransactionRepository
                    .findByVehicleIdOrderByTransactionTimeDesc(transaction.getVehicleId());
            
            if (!vehicleHistory.isEmpty()) {
                BigDecimal averageAmount = vehicleHistory.stream()
                        .limit(10) // Last 10 transactions
                        .map(TollTransaction::getTotalAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(Math.min(10, vehicleHistory.size())), 2, BigDecimal.ROUND_HALF_UP);
                
                if (transaction.getTotalAmount().compareTo(averageAmount.multiply(BigDecimal.valueOf(5))) > 0) {
                    result.addWarning("Transaction amount is 5x higher than vehicle's average");
                }
            }
        }
    }

    /**
     * Validate for duplicate transactions
     */
    private void validateForDuplicates(TollTransaction transaction, TollValidationResult result) {
        if (transaction.getRouteSegmentId() != null) {
            List<TollTransaction> existingTransactions = tollTransactionRepository
                    .findByRouteSegmentIdOrderByTransactionTimeDesc(transaction.getRouteSegmentId());
            
            if (!existingTransactions.isEmpty()) {
                // Check if this is a new transaction for an already processed route segment
                boolean hasCompletedTransaction = existingTransactions.stream()
                        .anyMatch(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED);
                
                if (hasCompletedTransaction && transaction.getTransactionId() == null) {
                    result.addError("Route segment already has a completed transaction");
                }
            }
        }
    }

    /**
     * Validation result class
     */
    public static class TollValidationResult {
        private final java.util.List<String> errors = new java.util.ArrayList<>();
        private final java.util.List<String> warnings = new java.util.ArrayList<>();

        public void addError(String error) {
            errors.add(error);
        }

        public void addWarning(String warning) {
            warnings.add(warning);
        }

        public boolean isValid() {
            return errors.isEmpty();
        }

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }

        public List<String> getErrors() {
            return java.util.Collections.unmodifiableList(errors);
        }

        public List<String> getWarnings() {
            return java.util.Collections.unmodifiableList(warnings);
        }

        public int getErrorCount() {
            return errors.size();
        }

        public int getWarningCount() {
            return warnings.size();
        }

        public String getErrorSummary() {
            if (errors.isEmpty()) {
                return "No errors";
            }
            return String.join("; ", errors);
        }

        public String getWarningSummary() {
            if (warnings.isEmpty()) {
                return "No warnings";
            }
            return String.join("; ", warnings);
        }
    }
}