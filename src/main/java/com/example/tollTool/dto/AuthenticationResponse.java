package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO for successful authentication.
 * Contains JWT tokens and user information.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthenticationResponse {

    private String accessToken;
    private String refreshToken;
    private String tokenType;
    private long expiresIn; // in seconds
    
    // User information
    private String userId;
    private String email;
    private String firstName;
    private String lastName;
    private String userType;
    private List<String> authorities;
    private boolean fullyVerified;
    
    // Additional metadata
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime issuedAt;
    
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expiresAt;

    /**
     * Create authentication response with default token type
     * @param accessToken the access token
     * @param refreshToken the refresh token
     * @param expiresIn expiration time in seconds
     * @param userId user ID
     * @param email user email
     * @param firstName user first name
     * @param lastName user last name
     * @param userType user type
     * @param authorities user authorities
     * @param fullyVerified verification status
     * @return authentication response
     */
    public static AuthenticationResponse create(String accessToken, String refreshToken, long expiresIn,
                                              String userId, String email, String firstName, String lastName,
                                              String userType, List<String> authorities, boolean fullyVerified) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusSeconds(expiresIn);
        
        return AuthenticationResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(expiresIn)
                .userId(userId)
                .email(email)
                .firstName(firstName)
                .lastName(lastName)
                .userType(userType)
                .authorities(authorities)
                .fullyVerified(fullyVerified)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .build();
    }

    /**
     * Get full name
     * @return full name
     */
    public String getFullName() {
        if (firstName != null && lastName != null) {
            return firstName + " " + lastName;
        }
        return firstName != null ? firstName : lastName;
    }

    /**
     * Check if user is admin
     * @return true if user has admin role
     */
    public boolean isAdmin() {
        return authorities != null && authorities.contains("ROLE_ADMIN");
    }

    /**
     * Check if user is device
     * @return true if user is device
     */
    public boolean isDevice() {
        return "DEVICE".equals(userType);
    }

    /**
     * Check if user is regular user
     * @return true if user is regular user
     */
    public boolean isUser() {
        return "USER".equals(userType);
    }

    /**
     * Get display name for UI
     * @return display name
     */
    public String getDisplayName() {
        if (isDevice()) {
            return "Device " + lastName; // lastName contains vehicleId for devices
        }
        return getFullName();
    }

    /**
     * Get user type display name
     * @return user type display name
     */
    public String getUserTypeDisplayName() {
        switch (userType) {
            case "ADMIN":
                return "Administrator";
            case "DEVICE":
                return "GPS Device";
            case "USER":
            default:
                return "User";
        }
    }

    /**
     * Check if token is expired
     * @return true if token is expired
     */
    public boolean isExpired() {
        return expiresAt != null && LocalDateTime.now().isAfter(expiresAt);
    }

    /**
     * Get remaining validity in seconds
     * @return remaining validity in seconds
     */
    public long getRemainingValidity() {
        if (expiresAt == null) {
            return 0;
        }
        
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(expiresAt)) {
            return 0;
        }
        
        return java.time.Duration.between(now, expiresAt).getSeconds();
    }
}