package com.example.tollTool.dto;

import com.example.tollTool.entity.UserStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Response DTO for user account information.
 * Used in mobile app APIs to display user account details.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserAccountResponse {

    private String userId;
    private String email;
    private String maskedEmail;
    private String phoneNumber;
    private String maskedPhoneNumber;
    private String firstName;
    private String lastName;
    private String fullName;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal accountBalance;
    
    private String formattedBalance;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "0.00")
    private BigDecimal lowBalanceThreshold;
    
    private UserStatus status;
    private String statusDisplayName;
    private Boolean emailVerified;
    private Boolean phoneVerified;
    private Boolean fullyVerified;
    private Boolean hasLowBalance;
    private Boolean canMakePayments;
    
    private String profileImageUrl;
    private String address;
    private String city;
    private String state;
    private String pincode;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime lastLoginAt;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;
    
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;
    
    private Integer totalVehicles;
    private Integer activeVehicles;
}