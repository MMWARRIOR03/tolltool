package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.ToString;

/**
 * User entity representing vehicle owners/users in the toll system.
 * Maps to the users table in the database.
 */
@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_users_email", columnList = "email", unique = true),
    @Index(name = "idx_users_phone", columnList = "phoneNumber", unique = true),
    @Index(name = "idx_users_status", columnList = "status")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @Column(name = "user_id", length = 50)
    @NotBlank(message = "User ID cannot be blank")
    @Size(max = 50, message = "User ID cannot exceed 50 characters")
    private String userId;

    @Column(name = "email", length = 100, nullable = false, unique = true)
    @NotBlank(message = "Email cannot be blank")
    @Email(message = "Email must be valid")
    @Size(max = 100, message = "Email cannot exceed 100 characters")
    private String email;

    @Column(name = "phone_number", length = 15, nullable = false, unique = true)
    @NotBlank(message = "Phone number cannot be blank")
    @Pattern(regexp = "^\\+91[6-9]\\d{9}$", message = "Phone number must be a valid Indian mobile number")
    private String phoneNumber;

    @Column(name = "first_name", length = 50, nullable = false)
    @NotBlank(message = "First name cannot be blank")
    @Size(max = 50, message = "First name cannot exceed 50 characters")
    private String firstName;

    @Column(name = "last_name", length = 50, nullable = false)
    @NotBlank(message = "Last name cannot be blank")
    @Size(max = 50, message = "Last name cannot exceed 50 characters")
    private String lastName;

    @Column(name = "account_balance", precision = 10, scale = 2, nullable = false)
    @NotNull(message = "Account balance cannot be null")
    @DecimalMin(value = "0.0", message = "Account balance cannot be negative")
    @DecimalMax(value = "100000.0", message = "Account balance cannot exceed ₹1,00,000")
    @Builder.Default
    private BigDecimal accountBalance = BigDecimal.ZERO;

    @Column(name = "low_balance_threshold", precision = 10, scale = 2, nullable = false)
    @NotNull(message = "Low balance threshold cannot be null")
    @DecimalMin(value = "0.0", message = "Low balance threshold cannot be negative")
    @DecimalMax(value = "1000.0", message = "Low balance threshold cannot exceed ₹1,000")
    @Builder.Default
    private BigDecimal lowBalanceThreshold = BigDecimal.valueOf(100.0);

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @NotNull(message = "User status cannot be null")
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "is_admin", nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    @JsonIgnore
    private Boolean admin = false;

    @Column(name = "email_verified", nullable = false)
    @NotNull(message = "Email verified flag cannot be null")
    @Builder.Default
    private Boolean emailVerified = false;

    @Column(name = "phone_verified", nullable = false)
    @NotNull(message = "Phone verified flag cannot be null")
    @Builder.Default
    private Boolean phoneVerified = false;

    @Column(name = "notification_preferences", length = 500)
    @Size(max = 500, message = "Notification preferences cannot exceed 500 characters")
    private String notificationPreferences; // JSON string

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "last_low_balance_notification")
    private LocalDateTime lastLowBalanceNotification;

    @Column(name = "password_hash", length = 255)
    @Size(max = 255, message = "Password hash cannot exceed 255 characters")
    @JsonIgnore
    @ToString.Exclude
    private String passwordHash;

    @Column(name = "profile_image_url", length = 500)
    @Size(max = 500, message = "Profile image URL cannot exceed 500 characters")
    private String profileImageUrl;

    @Column(name = "address", length = 500)
    @Size(max = 500, message = "Address cannot exceed 500 characters")
    private String address;

    @Column(name = "city", length = 50)
    @Size(max = 50, message = "City cannot exceed 50 characters")
    private String city;

    @Column(name = "state", length = 50)
    @Size(max = 50, message = "State cannot exceed 50 characters")
    private String state;

    @Column(name = "pincode", length = 10)
    @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Pincode must be a valid 6-digit Indian postal code")
    private String pincode;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // Relationships
    @OneToMany(mappedBy = "ownerId", fetch = FetchType.LAZY)
    private List<Vehicle> vehicles;

    /**
     * Get full name of the user
     * @return concatenated first and last name
     */
    public String getFullName() {
        return firstName + " " + lastName;
    }

    /**
     * Check if user account is active
     * @return true if user status is ACTIVE
     */
    public boolean isActive() {
        return this.status == UserStatus.ACTIVE;
    }

    /**
     * Check if user account balance is low
     * @return true if balance is below threshold
     */
    public boolean hasLowBalance() {
        return accountBalance.compareTo(lowBalanceThreshold) < 0;
    }

    /**
     * Check if user can make payments
     * @return true if user is active and has sufficient balance
     */
    public boolean canMakePayments() {
        return isActive() && accountBalance.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Add amount to account balance
     * @param amount the amount to add
     */
    public void addBalance(BigDecimal amount) {
        if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) {
            this.accountBalance = this.accountBalance.add(amount);
        }
    }

    /**
     * Deduct amount from account balance
     * @param amount the amount to deduct
     * @return true if deduction was successful
     */
    public boolean deductBalance(BigDecimal amount) {
        if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0 && 
            this.accountBalance.compareTo(amount) >= 0) {
            this.accountBalance = this.accountBalance.subtract(amount);
            return true;
        }
        return false;
    }

    /**
     * Check if user has sufficient balance for a transaction
     * @param amount the transaction amount
     * @return true if balance is sufficient
     */
    public boolean hasSufficientBalance(BigDecimal amount) {
        return amount != null && this.accountBalance.compareTo(amount) >= 0;
    }

    /**
     * Suspend the user account
     */
    public void suspend() {
        if (this.status == UserStatus.ACTIVE) {
            this.status = UserStatus.SUSPENDED;
        }
    }

    /**
     * Activate the user account
     */
    public void activate() {
        if (this.status == UserStatus.SUSPENDED || this.status == UserStatus.INACTIVE) {
            this.status = UserStatus.ACTIVE;
        }
    }

    /**
     * Deactivate the user account
     */
    public void deactivate() {
        if (this.status != UserStatus.BLOCKED) {
            this.status = UserStatus.INACTIVE;
        }
    }

    /**
     * Block the user account (permanent action)
     */
    public void block() {
        this.status = UserStatus.BLOCKED;
    }

    /**
     * Verify user's email
     */
    public void verifyEmail() {
        this.emailVerified = true;
    }

    /**
     * Verify user's phone number
     */
    public void verifyPhone() {
        this.phoneVerified = true;
    }

    /**
     * Check if user is fully verified
     * @return true if both email and phone are verified
     */
    public boolean isFullyVerified() {
        return emailVerified && phoneVerified;
    }

    /**
     * Update last login timestamp
     */
    public void updateLastLogin() {
        this.lastLoginAt = LocalDateTime.now();
    }

    /**
     * Set low balance threshold
     * @param threshold the new threshold amount
     */
    public void setLowBalanceThreshold(BigDecimal threshold) {
        if (threshold != null && threshold.compareTo(BigDecimal.ZERO) >= 0) {
            this.lowBalanceThreshold = threshold;
        }
    }

    /**
     * Get masked phone number for display
     * @return phone number with middle digits masked
     */
    public String getMaskedPhoneNumber() {
        if (phoneNumber == null || phoneNumber.length() < 10) {
            return phoneNumber;
        }
        String number = phoneNumber.replaceAll("\\+91", "");
        return "+91" + number.substring(0, 2) + "****" + number.substring(6);
    }

    /**
     * Get masked email for display
     * @return email with username partially masked
     */
    public String getMaskedEmail() {
        if (email == null || !email.contains("@")) {
            return email;
        }
        String[] parts = email.split("@");
        String username = parts[0];
        String domain = parts[1];
        
        if (username.length() <= 2) {
            return email;
        }
        
        String maskedUsername = username.substring(0, 2) + "***" + username.substring(username.length() - 1);
        return maskedUsername + "@" + domain;
    }

    /**
     * Get formatted account balance
     * @return formatted balance string
     */
    public String getFormattedBalance() {
        return String.format("₹%.2f", accountBalance.doubleValue());
    }

    /**
     * Get account status display name
     * @return user-friendly status name
     */
    public String getStatusDisplayName() {
        return status.getDisplayName();
    }
}
