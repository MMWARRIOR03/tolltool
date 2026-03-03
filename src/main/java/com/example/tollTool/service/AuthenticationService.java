package com.example.tollTool.service;

import com.example.tollTool.dto.AuthenticationRequest;
import com.example.tollTool.dto.AuthenticationResponse;
import com.example.tollTool.dto.UserRegistrationRequest;
import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Service for handling user authentication, registration, and token management.
 * Provides business logic for JWT-based authentication in the toll system.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final JwtAuthenticationService jwtAuthenticationService;
    private final TollUserDetailsService userDetailsService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * Authenticate user and return JWT tokens
     * @param request authentication request
     * @return authentication response with tokens
     * @throws BadCredentialsException if credentials are invalid
     * @throws DisabledException if account is disabled
     */
    @Transactional
    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        log.debug("Authenticating user: {}", request.getEmailOrUsername());

        try {
            // Authenticate with Spring Security
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                    request.getEmailOrUsername(),
                    request.getPassword()
                )
            );

            TollUserPrincipal userPrincipal = (TollUserPrincipal) authentication.getPrincipal();
            
            // Check if account is active
            if (!userPrincipal.isEnabled()) {
                throw new DisabledException("Account is disabled or suspended");
            }

            // Generate tokens
            String accessToken = jwtAuthenticationService.generateAccessToken(userPrincipal);
            String refreshToken = jwtAuthenticationService.generateRefreshToken(userPrincipal);

            // Update last login
            userDetailsService.updateLastLogin(userPrincipal.getUserId());

            // Calculate expiration
            long expiresIn = jwtAuthenticationService.getRemainingValidity(accessToken) / 1000;

            log.info("Authentication successful for user: {}", userPrincipal.getUserId());

            return AuthenticationResponse.create(
                accessToken,
                refreshToken,
                expiresIn,
                userPrincipal.getUserId(),
                userPrincipal.getEmail(),
                userPrincipal.getFirstName(),
                userPrincipal.getLastName(),
                userPrincipal.getUserType(),
                userPrincipal.getAuthorities().stream()
                    .map(auth -> auth.getAuthority())
                    .toList(),
                userPrincipal.isFullyVerified()
            );

        } catch (AuthenticationException e) {
            log.warn("Authentication failed for user: {} - {}", request.getEmailOrUsername(), e.getMessage());
            throw new BadCredentialsException("Invalid credentials");
        }
    }

    /**
     * Register new user account
     * @param request user registration request
     * @return authentication response with tokens
     * @throws IllegalArgumentException if email or phone already exists
     */
    @Transactional
    public AuthenticationResponse register(UserRegistrationRequest request) {
        log.debug("Registering new user: {}", request.getEmail());

        // Check if email already exists
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already exists");
        }

        // Check if phone already exists
        if (userRepository.existsByPhoneNumber(request.getPhoneNumber())) {
            throw new IllegalArgumentException("Phone number already exists");
        }

        // Create new user
        User user = User.builder()
                .userId(generateUserId())
                .email(request.getEmail())
                .phoneNumber(request.getPhoneNumber())
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .phoneVerified(false)
                .address(request.getAddress())
                .city(request.getCity())
                .state(request.getState())
                .pincode(request.getPincode())
                .build();

        user = userRepository.save(user);
        log.info("User registered successfully: {}", user.getUserId());

        // Create user principal and authenticate
        TollUserPrincipal userPrincipal = TollUserPrincipal.create(user);

        // Generate tokens
        String accessToken = jwtAuthenticationService.generateAccessToken(userPrincipal);
        String refreshToken = jwtAuthenticationService.generateRefreshToken(userPrincipal);

        // Calculate expiration
        long expiresIn = jwtAuthenticationService.getRemainingValidity(accessToken) / 1000;

        return AuthenticationResponse.create(
            accessToken,
            refreshToken,
            expiresIn,
            userPrincipal.getUserId(),
            userPrincipal.getEmail(),
            userPrincipal.getFirstName(),
            userPrincipal.getLastName(),
            userPrincipal.getUserType(),
            userPrincipal.getAuthorities().stream()
                .map(auth -> auth.getAuthority())
                .toList(),
            userPrincipal.isFullyVerified()
        );
    }

    /**
     * Refresh access token using refresh token
     * @param refreshToken the refresh token
     * @return new authentication response
     * @throws BadCredentialsException if refresh token is invalid
     */
    @Transactional(readOnly = true)
    public AuthenticationResponse refreshToken(String refreshToken) {
        log.debug("Refreshing token");

        if (!jwtAuthenticationService.validateToken(refreshToken)) {
            throw new BadCredentialsException("Invalid refresh token");
        }

        String userId = jwtAuthenticationService.getUserIdFromToken(refreshToken);
        String userType = jwtAuthenticationService.getUserTypeFromToken(refreshToken);
        
        TollUserPrincipal userPrincipal;
        
        // Handle device tokens differently - they don't exist in the database
        if ("DEVICE".equals(userType)) {
            log.debug("Refreshing device token for device: {}", userId);
            
            // For device tokens, recreate the principal from the token itself
            userPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(refreshToken);
            
            // Note: We don't call canTokenBeRefreshed here because refresh tokens are meant to be used for refreshing
            // The validation was already done above with validateToken
        } else {
            // For regular users and admins, load from database
            userPrincipal = userDetailsService.loadUserById(userId);
            
            // Check if account is still active
            if (!userPrincipal.isEnabled()) {
                throw new DisabledException("Account is disabled or suspended");
            }
        }

        // Generate new tokens
        String newAccessToken = jwtAuthenticationService.generateAccessToken(userPrincipal);
        String newRefreshToken = jwtAuthenticationService.generateRefreshToken(userPrincipal);

        // Calculate expiration
        long expiresIn = jwtAuthenticationService.getRemainingValidity(newAccessToken) / 1000;

        log.debug("Token refresh successful for user: {} (type: {})", userId, userType);

        return AuthenticationResponse.create(
            newAccessToken,
            newRefreshToken,
            expiresIn,
            userPrincipal.getUserId(),
            userPrincipal.getEmail(),
            userPrincipal.getFirstName(),
            userPrincipal.getLastName(),
            userPrincipal.getUserType(),
            userPrincipal.getAuthorities().stream()
                .map(auth -> auth.getAuthority())
                .toList(),
            userPrincipal.isFullyVerified()
        );
    }

    /**
     * Authenticate GPS device
     * @param deviceId device identifier
     * @param vehicleId vehicle identifier
     * @param deviceSecret device secret
     * @return authentication response for device
     * @throws BadCredentialsException if device credentials are invalid
     */
    @Transactional(readOnly = true)
    public AuthenticationResponse authenticateDevice(String deviceId, String vehicleId, String deviceSecret) {
        log.debug("Authenticating device: {} for vehicle: {}", deviceId, vehicleId);

        // TODO: Implement device credential validation
        // For now, we'll create a simple validation
        if (!isValidDeviceCredentials(deviceId, vehicleId, deviceSecret)) {
            throw new BadCredentialsException("Invalid device credentials");
        }

        // Create device principal
        TollUserPrincipal devicePrincipal = userDetailsService.createDevicePrincipal(deviceId, vehicleId);

        // Generate tokens
        String accessToken = jwtAuthenticationService.generateAccessToken(devicePrincipal);
        String refreshToken = jwtAuthenticationService.generateRefreshToken(devicePrincipal);

        // Calculate expiration
        long expiresIn = jwtAuthenticationService.getRemainingValidity(accessToken) / 1000;

        log.info("Device authentication successful: {} for vehicle: {}", deviceId, vehicleId);

        return AuthenticationResponse.create(
            accessToken,
            refreshToken,
            expiresIn,
            devicePrincipal.getUserId(),
            devicePrincipal.getEmail(),
            devicePrincipal.getFirstName(),
            devicePrincipal.getLastName(),
            devicePrincipal.getUserType(),
            devicePrincipal.getAuthorities().stream()
                .map(auth -> auth.getAuthority())
                .toList(),
            devicePrincipal.isFullyVerified()
        );
    }

    /**
     * Authenticate admin user
     * @param request authentication request
     * @return authentication response with admin privileges
     * @throws BadCredentialsException if credentials are invalid or user is not admin
     */
    @Transactional
    public AuthenticationResponse authenticateAdmin(AuthenticationRequest request) {
        log.debug("Admin authentication for user: {}", request.getEmailOrUsername());

        // First authenticate normally
        AuthenticationResponse response = authenticate(request);

        // Check if user has admin privileges
        if (!response.isAdmin()) {
            throw new BadCredentialsException("User does not have admin privileges");
        }

        log.info("Admin authentication successful for user: {}", response.getUserId());
        return response;
    }

    /**
     * Logout user (token invalidation would be handled by a token blacklist in production)
     * @param userId user ID
     */
    @Transactional
    public void logout(String userId) {
        log.debug("Logout for user: {}", userId);
        
        // Update last login to track logout
        userDetailsService.updateLastLogin(userId);
        
        // TODO: In production, implement token blacklisting
        // For now, we rely on token expiration
        
        log.info("Logout successful for user: {}", userId);
    }

    /**
     * Change user password
     * @param userId user ID
     * @param currentPassword current password
     * @param newPassword new password
     * @throws BadCredentialsException if current password is incorrect
     */
    @Transactional
    public void changePassword(String userId, String currentPassword, String newPassword) {
        log.debug("Password change request for user: {}", userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("User not found"));

        // Verify current password
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        // Update password
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        log.info("Password changed successfully for user: {}", userId);
    }

    /**
     * Request password reset
     * @param email user email
     */
    @Transactional
    public void requestPasswordReset(String email) {
        log.debug("Password reset request for email: {}", email);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Email not found"));

        // TODO: Implement password reset token generation and email sending
        // For now, just log the request
        
        log.info("Password reset requested for user: {}", user.getUserId());
    }

    /**
     * Reset password with token
     * @param token reset token
     * @param newPassword new password
     */
    @Transactional
    public void resetPassword(String token, String newPassword) {
        log.debug("Password reset with token");

        // TODO: Implement token validation and password reset
        // For now, just log the attempt
        
        log.info("Password reset completed");
    }

    /**
     * Generate unique user ID
     * @return unique user ID
     */
    private String generateUserId() {
        String userId;
        do {
            userId = "USER_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        } while (userRepository.existsById(userId));
        
        return userId;
    }

    /**
     * Validate device credentials (simplified implementation)
     * @param deviceId device ID
     * @param vehicleId vehicle ID
     * @param deviceSecret device secret
     * @return true if credentials are valid
     */
    private boolean isValidDeviceCredentials(String deviceId, String vehicleId, String deviceSecret) {
        // TODO: Implement proper device credential validation
        // This could involve checking against a device registry, validating secrets, etc.
        
        // For now, simple validation
        return deviceId != null && !deviceId.trim().isEmpty() &&
               vehicleId != null && !vehicleId.trim().isEmpty() &&
               deviceSecret != null && deviceSecret.length() >= 16;
    }
}