package com.example.tollTool.service;

import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import lombok.Builder;
import lombok.Data;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Custom UserDetails implementation for the toll system.
 * Represents an authenticated user with their roles and permissions.
 */
@Data
@Builder
public class TollUserPrincipal implements UserDetails {

    private String userId;
    private String email;
    private String firstName;
    private String lastName;
    private String passwordHash;
    private UserStatus status;
    private String userType; // USER, ADMIN, DEVICE
    private boolean emailVerified;
    private boolean phoneVerified;
    private boolean fullyVerified;
    private List<String> authorities;

    /**
     * Create TollUserPrincipal from User entity
     * @param user the user entity
     * @return user principal
     */
    public static TollUserPrincipal create(User user) {
        List<String> authorities = determineAuthorities(user);
        
        return TollUserPrincipal.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .passwordHash(user.getPasswordHash())
                .status(user.getStatus())
                .userType(determineUserType(user))
                .emailVerified(user.getEmailVerified())
                .phoneVerified(user.getPhoneVerified())
                .fullyVerified(user.isFullyVerified())
                .authorities(authorities)
                .build();
    }

    /**
     * Create TollUserPrincipal for device authentication
     * @param deviceId the device identifier
     * @param vehicleId the vehicle identifier
     * @return device user principal
     */
    public static TollUserPrincipal createForDevice(String deviceId, String vehicleId) {
        return TollUserPrincipal.builder()
                .userId(deviceId)
                .email(null)
                .firstName("Device")
                .lastName(vehicleId)
                .passwordHash(null)
                .status(UserStatus.ACTIVE)
                .userType("DEVICE")
                .emailVerified(false)
                .phoneVerified(false)
                .fullyVerified(true) // Devices are considered verified if authenticated
                .authorities(List.of("ROLE_DEVICE"))
                .build();
    }

    /**
     * Create TollUserPrincipal for admin users
     * @param adminId the admin identifier
     * @param email the admin email
     * @param firstName the admin first name
     * @param lastName the admin last name
     * @return admin user principal
     */
    public static TollUserPrincipal createForAdmin(String adminId, String email, String firstName, String lastName) {
        return TollUserPrincipal.builder()
                .userId(adminId)
                .email(email)
                .firstName(firstName)
                .lastName(lastName)
                .passwordHash(null)
                .status(UserStatus.ACTIVE)
                .userType("ADMIN")
                .emailVerified(true)
                .phoneVerified(true)
                .fullyVerified(true)
                .authorities(List.of("ROLE_ADMIN", "ROLE_USER"))
                .build();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email != null ? email : userId;
    }

    @Override
    public boolean isAccountNonExpired() {
        return status != UserStatus.BLOCKED;
    }

    @Override
    public boolean isAccountNonLocked() {
        return status != UserStatus.BLOCKED && status != UserStatus.SUSPENDED;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true; // We handle this through JWT token expiration
    }

    @Override
    public boolean isEnabled() {
        return status == UserStatus.ACTIVE || 
               (status == UserStatus.SUSPENDED && "ADMIN".equals(userType));
    }

    /**
     * Check if user has a specific role
     * @param role the role to check
     * @return true if user has the role
     */
    public boolean hasRole(String role) {
        return authorities.contains("ROLE_" + role.toUpperCase());
    }

    /**
     * Check if user has any of the specified roles
     * @param roles the roles to check
     * @return true if user has any of the roles
     */
    public boolean hasAnyRole(String... roles) {
        for (String role : roles) {
            if (hasRole(role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Check if user is an admin
     * @return true if user is admin
     */
    public boolean isAdmin() {
        return hasRole("ADMIN");
    }

    /**
     * Check if user is a regular user
     * @return true if user is regular user
     */
    public boolean isUser() {
        return hasRole("USER");
    }

    /**
     * Check if user is a device
     * @return true if user is device
     */
    public boolean isDevice() {
        return hasRole("DEVICE");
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
     * Check if user can make transactions
     * @return true if user can make transactions
     */
    public boolean canMakeTransactions() {
        return isEnabled() && (isUser() || isAdmin()) && fullyVerified;
    }

    /**
     * Check if user can access admin features
     * @return true if user can access admin features
     */
    public boolean canAccessAdmin() {
        return isEnabled() && isAdmin();
    }

    /**
     * Check if user can submit GPS data
     * @return true if user can submit GPS data
     */
    public boolean canSubmitGpsData() {
        return isEnabled() && (isDevice() || isAdmin());
    }

    /**
     * Determine user authorities based on user entity
     * @param user the user entity
     * @return list of authority strings
     */
    private static List<String> determineAuthorities(User user) {
        // For now, all regular users get USER role
        // In a real system, this would be based on user roles/permissions
        if (isAdminUser(user)) {
            return List.of("ROLE_ADMIN", "ROLE_USER");
        } else {
            return List.of("ROLE_USER");
        }
    }

    /**
     * Determine user type based on user entity
     * @param user the user entity
     * @return user type string
     */
    private static String determineUserType(User user) {
        // For now, determine based on email domain or other criteria
        if (isAdminUser(user)) {
            return "ADMIN";
        }
        return "USER";
    }

    /**
     * Check if user is an admin based on business rules
     * @param user the user entity
     * @return true if user is admin
     */
    private static boolean isAdminUser(User user) {
        // Simple admin detection - in real system this would be role-based
        return user.getEmail() != null && 
               (user.getEmail().endsWith("@tollsystem.gov.in") || 
                user.getEmail().endsWith("@admin.tollsystem.com") ||
                user.getUserId().startsWith("ADMIN_"));
    }

    /**
     * Get display name for UI
     * @return display name
     */
    public String getDisplayName() {
        if ("DEVICE".equals(userType)) {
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
     * Check if user needs verification
     * @return true if user needs verification
     */
    public boolean needsVerification() {
        return "USER".equals(userType) && !fullyVerified;
    }

    /**
     * Get verification status message
     * @return verification status message
     */
    public String getVerificationStatusMessage() {
        if (fullyVerified) {
            return "Fully verified";
        }
        
        if (!emailVerified && !phoneVerified) {
            return "Email and phone verification required";
        } else if (!emailVerified) {
            return "Email verification required";
        } else if (!phoneVerified) {
            return "Phone verification required";
        }
        
        return "Verification pending";
    }
}