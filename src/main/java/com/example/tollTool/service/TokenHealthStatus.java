package com.example.tollTool.service;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Health status information for JWT tokens.
 * Provides detailed information about token state and validity.
 */
@Data
@Builder
public class TokenHealthStatus {
    
    private boolean healthy;
    private String status;
    private LocalDateTime issuedAt;
    private LocalDateTime expiresAt;
    private long remainingValidityMs;
    private String userId;
    private String userType;
    private boolean hasValidRoles;
    private int roleCount;
    private Map<String, Object> claims;
    private String healthMessage;
    
    /**
     * Create a healthy token status
     * @param userId the user ID
     * @param userType the user type
     * @param issuedAt when the token was issued
     * @param expiresAt when the token expires
     * @param remainingValidityMs remaining validity in milliseconds
     * @param roleCount number of roles
     * @return healthy token status
     */
    public static TokenHealthStatus healthy(String userId, String userType, 
                                          LocalDateTime issuedAt, LocalDateTime expiresAt, 
                                          long remainingValidityMs, int roleCount) {
        return TokenHealthStatus.builder()
                .healthy(true)
                .status("HEALTHY")
                .userId(userId)
                .userType(userType)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .remainingValidityMs(remainingValidityMs)
                .hasValidRoles(roleCount > 0)
                .roleCount(roleCount)
                .healthMessage("Token is valid and healthy")
                .build();
    }
    
    /**
     * Create an unhealthy token status
     * @param status the status code
     * @param message the health message
     * @return unhealthy token status
     */
    public static TokenHealthStatus unhealthy(String status, String message) {
        return TokenHealthStatus.builder()
                .healthy(false)
                .status(status)
                .healthMessage(message)
                .remainingValidityMs(0)
                .hasValidRoles(false)
                .roleCount(0)
                .build();
    }
    
    /**
     * Check if token is expiring soon (within 1 hour)
     * @return true if token is expiring soon
     */
    public boolean isExpiringSoon() {
        return remainingValidityMs > 0 && remainingValidityMs < 3600000; // 1 hour
    }
    
    /**
     * Check if token is expired
     * @return true if token is expired
     */
    public boolean isExpired() {
        return remainingValidityMs <= 0;
    }
}