package com.example.tollTool.service;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * Result of JWT token validation with detailed error information.
 * Provides comprehensive feedback for debugging authentication issues.
 */
@Data
@Builder
public class ValidationResult {
    
    private boolean valid;
    private String errorCode;
    private String errorMessage;
    private Map<String, Object> debugInfo;
    
    /**
     * Create a successful validation result
     * @return successful validation result
     */
    public static ValidationResult success() {
        return ValidationResult.builder()
                .valid(true)
                .errorCode(null)
                .errorMessage(null)
                .debugInfo(Map.of())
                .build();
    }
    
    /**
     * Create a failed validation result
     * @param errorCode the error code
     * @param errorMessage the error message
     * @return failed validation result
     */
    public static ValidationResult failure(String errorCode, String errorMessage) {
        return ValidationResult.builder()
                .valid(false)
                .errorCode(errorCode)
                .errorMessage(errorMessage)
                .debugInfo(Map.of())
                .build();
    }
    
    /**
     * Create a failed validation result with debug info
     * @param errorCode the error code
     * @param errorMessage the error message
     * @param debugInfo additional debug information
     * @return failed validation result
     */
    public static ValidationResult failure(String errorCode, String errorMessage, Map<String, Object> debugInfo) {
        return ValidationResult.builder()
                .valid(false)
                .errorCode(errorCode)
                .errorMessage(errorMessage)
                .debugInfo(debugInfo != null ? debugInfo : Map.of())
                .build();
    }
}