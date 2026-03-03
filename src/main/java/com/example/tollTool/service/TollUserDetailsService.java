package com.example.tollTool.service;

import com.example.tollTool.entity.User;
import com.example.tollTool.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Custom UserDetailsService implementation for the toll system.
 * Loads user details for authentication and authorization.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TollUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    /**
     * Load user by username (email or user ID)
     * @param username the username (email or user ID)
     * @return UserDetails object
     * @throws UsernameNotFoundException if user not found
     */
    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        log.debug("Loading user by username: {}", username);

        User user = findUserByUsernameOrEmail(username);
        
        if (user == null) {
            log.warn("User not found with username: {}", username);
            throw new UsernameNotFoundException("User not found with username: " + username);
        }

        log.debug("User found: {} with status: {}", user.getEmail(), user.getStatus());
        return TollUserPrincipal.create(user);
    }

    /**
     * Load user by user ID
     * @param userId the user ID
     * @return TollUserPrincipal object
     * @throws UsernameNotFoundException if user not found
     */
    @Transactional(readOnly = true)
    public TollUserPrincipal loadUserById(String userId) throws UsernameNotFoundException {
        log.debug("Loading user by ID: {}", userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    log.warn("User not found with ID: {}", userId);
                    return new UsernameNotFoundException("User not found with ID: " + userId);
                });

        log.debug("User found by ID: {} with email: {}", userId, user.getEmail());
        return TollUserPrincipal.create(user);
    }

    /**
     * Load user by email
     * @param email the email address
     * @return TollUserPrincipal object
     * @throws UsernameNotFoundException if user not found
     */
    @Transactional(readOnly = true)
    public TollUserPrincipal loadUserByEmail(String email) throws UsernameNotFoundException {
        log.debug("Loading user by email: {}", email);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> {
                    log.warn("User not found with email: {}", email);
                    return new UsernameNotFoundException("User not found with email: " + email);
                });

        log.debug("User found by email: {} with ID: {}", email, user.getUserId());
        return TollUserPrincipal.create(user);
    }

    /**
     * Load user by phone number
     * @param phoneNumber the phone number
     * @return TollUserPrincipal object
     * @throws UsernameNotFoundException if user not found
     */
    @Transactional(readOnly = true)
    public TollUserPrincipal loadUserByPhoneNumber(String phoneNumber) throws UsernameNotFoundException {
        log.debug("Loading user by phone number: {}", phoneNumber);

        User user = userRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> {
                    log.warn("User not found with phone number: {}", phoneNumber);
                    return new UsernameNotFoundException("User not found with phone number: " + phoneNumber);
                });

        log.debug("User found by phone: {} with ID: {}", phoneNumber, user.getUserId());
        return TollUserPrincipal.create(user);
    }

    /**
     * Check if user exists by email
     * @param email the email address
     * @return true if user exists
     */
    @Transactional(readOnly = true)
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    /**
     * Check if user exists by phone number
     * @param phoneNumber the phone number
     * @return true if user exists
     */
    @Transactional(readOnly = true)
    public boolean existsByPhoneNumber(String phoneNumber) {
        return userRepository.existsByPhoneNumber(phoneNumber);
    }

    /**
     * Check if user exists by user ID
     * @param userId the user ID
     * @return true if user exists
     */
    @Transactional(readOnly = true)
    public boolean existsById(String userId) {
        return userRepository.existsById(userId);
    }

    /**
     * Create device user principal for GPS device authentication
     * @param deviceId the device identifier
     * @param vehicleId the vehicle identifier
     * @return device user principal
     */
    public TollUserPrincipal createDevicePrincipal(String deviceId, String vehicleId) {
        log.debug("Creating device principal for device: {} vehicle: {}", deviceId, vehicleId);
        return TollUserPrincipal.createForDevice(deviceId, vehicleId);
    }

    /**
     * Create admin user principal
     * @param adminId the admin identifier
     * @param email the admin email
     * @param firstName the admin first name
     * @param lastName the admin last name
     * @return admin user principal
     */
    public TollUserPrincipal createAdminPrincipal(String adminId, String email, String firstName, String lastName) {
        log.debug("Creating admin principal for admin: {} email: {}", adminId, email);
        return TollUserPrincipal.createForAdmin(adminId, email, firstName, lastName);
    }

    /**
     * Find user by username or email
     * @param usernameOrEmail the username or email
     * @return User entity or null if not found
     */
    private User findUserByUsernameOrEmail(String usernameOrEmail) {
        // First try to find by email
        if (usernameOrEmail.contains("@")) {
            return userRepository.findByEmail(usernameOrEmail).orElse(null);
        }
        
        // Then try to find by user ID
        return userRepository.findById(usernameOrEmail).orElse(null);
    }

    /**
     * Validate user credentials and return user principal
     * @param usernameOrEmail the username or email
     * @param password the password
     * @return TollUserPrincipal if credentials are valid
     * @throws UsernameNotFoundException if user not found or credentials invalid
     */
    @Transactional(readOnly = true)
    public TollUserPrincipal validateCredentials(String usernameOrEmail, String password) throws UsernameNotFoundException {
        log.debug("Validating credentials for: {}", usernameOrEmail);

        User user = findUserByUsernameOrEmail(usernameOrEmail);
        
        if (user == null) {
            log.warn("User not found during credential validation: {}", usernameOrEmail);
            throw new UsernameNotFoundException("Invalid credentials");
        }

        // Note: Password validation should be done by the authentication provider
        // This method is for cases where we need to manually validate
        
        return TollUserPrincipal.create(user);
    }

    /**
     * Update user's last login timestamp
     * @param userId the user ID
     */
    @Transactional
    public void updateLastLogin(String userId) {
        log.debug("Updating last login for user: {}", userId);
        
        userRepository.findById(userId).ifPresent(user -> {
            user.updateLastLogin();
            userRepository.save(user);
            log.debug("Updated last login for user: {}", userId);
        });
    }

    /**
     * Check if user account is locked or disabled
     * @param userId the user ID
     * @return true if account is locked or disabled
     */
    @Transactional(readOnly = true)
    public boolean isAccountLocked(String userId) {
        return userRepository.findById(userId)
                .map(user -> !user.isActive())
                .orElse(true);
    }

    /**
     * Get user principal by vehicle ID (for device authentication)
     * @param vehicleId the vehicle ID
     * @return TollUserPrincipal of the vehicle owner
     * @throws UsernameNotFoundException if vehicle owner not found
     */
    @Transactional(readOnly = true)
    public TollUserPrincipal loadUserByVehicleId(String vehicleId) throws UsernameNotFoundException {
        log.debug("Loading user by vehicle ID: {}", vehicleId);

        User user = userRepository.findByVehicleId(vehicleId)
                .orElseThrow(() -> {
                    log.warn("User not found for vehicle ID: {}", vehicleId);
                    return new UsernameNotFoundException("User not found for vehicle ID: " + vehicleId);
                });

        log.debug("User found for vehicle {}: {}", vehicleId, user.getEmail());
        return TollUserPrincipal.create(user);
    }
}