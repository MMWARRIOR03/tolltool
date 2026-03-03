package com.example.tollTool.service;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result of payment validation containing success status and error message.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentValidationResult {
    
    private boolean valid;
    private String errorMessage;
    
    /**
     * Create a successful validation result
     * @return successful validation result
     */
    public static PaymentValidationResult success() {
        return new PaymentValidationResult(true, null);
    }
    
    /**
     * Create a failed validation result with error message
     * @param errorMessage the error message
     * @return failed validation result
     */
    public static PaymentValidationResult failure(String errorMessage) {
        return new PaymentValidationResult(false, errorMessage);
    }
    
    /**
     * Check if validation was successful
     * @return true if valid
     */
    public boolean isValid() {
        return valid;
    }
    
    /**
     * Check if validation failed
     * @return true if invalid
     */
    public boolean isInvalid() {
        return !valid;
    }
}