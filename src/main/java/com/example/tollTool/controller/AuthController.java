package com.example.tollTool.controller;

import com.example.tollTool.dto.AuthenticationRequest;
import com.example.tollTool.dto.AuthenticationResponse;
import com.example.tollTool.dto.RefreshTokenRequest;
import com.example.tollTool.dto.UserRegistrationRequest;
import com.example.tollTool.service.AuthenticationService;
import com.example.tollTool.service.TollUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Authentication controller for user login, registration, and token management.
 * Handles JWT-based authentication for the toll system.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Authentication", description = "User authentication and token management")
public class AuthController {

    private final AuthenticationService authenticationService;

    /**
     * Authenticate user and return JWT tokens
     * @param request authentication request with email/username and password
     * @return authentication response with access and refresh tokens
     */
    @PostMapping("/login")
    @Operation(summary = "User login", description = "Authenticate user and return JWT tokens")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Authentication successful"),
        @ApiResponse(responseCode = "401", description = "Invalid credentials"),
        @ApiResponse(responseCode = "423", description = "Account locked or suspended")
    })
    public ResponseEntity<AuthenticationResponse> login(@Valid @RequestBody AuthenticationRequest request) {
        log.info("Login attempt for user: {}", request.getEmailOrUsername());
        
        AuthenticationResponse response = authenticationService.authenticate(request);
        
        log.info("Login successful for user: {}", request.getEmailOrUsername());
        return ResponseEntity.ok(response);
    }

    /**
     * Register new user account
     * @param request user registration request
     * @return authentication response with tokens for the new user
     */
    @PostMapping("/register")
    @Operation(summary = "User registration", description = "Register new user account")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Registration successful"),
        @ApiResponse(responseCode = "400", description = "Invalid registration data"),
        @ApiResponse(responseCode = "409", description = "Email or phone already exists")
    })
    public ResponseEntity<AuthenticationResponse> register(@Valid @RequestBody UserRegistrationRequest request) {
        log.info("Registration attempt for email: {}", request.getEmail());
        
        AuthenticationResponse response = authenticationService.register(request);
        
        log.info("Registration successful for email: {}", request.getEmail());
        return ResponseEntity.ok(response);
    }

    /**
     * Refresh access token using refresh token
     * @param request refresh token request
     * @return new authentication response with fresh tokens
     */
    @PostMapping("/refresh")
    @Operation(summary = "Refresh token", description = "Get new access token using refresh token")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Token refresh successful"),
        @ApiResponse(responseCode = "401", description = "Invalid or expired refresh token")
    })
    public ResponseEntity<AuthenticationResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        log.debug("Token refresh attempt");
        
        AuthenticationResponse response = authenticationService.refreshToken(request.getRefreshToken());
        
        log.debug("Token refresh successful");
        return ResponseEntity.ok(response);
    }

    /**
     * Logout user (invalidate tokens)
     * @param userPrincipal the authenticated user
     * @return success response
     */
    @PostMapping("/logout")
    @Operation(summary = "User logout", description = "Logout user and invalidate tokens")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Logout successful"),
        @ApiResponse(responseCode = "401", description = "User not authenticated")
    })
    public ResponseEntity<String> logout(@AuthenticationPrincipal TollUserPrincipal userPrincipal) {
        if (userPrincipal != null) {
            log.info("Logout for user: {}", userPrincipal.getUserId());
            authenticationService.logout(userPrincipal.getUserId());
        }
        
        return ResponseEntity.ok("Logout successful");
    }

    /**
     * Get current user profile information
     * @param userPrincipal the authenticated user
     * @return user profile information
     */
    @GetMapping("/profile")
    @Operation(summary = "Get user profile", description = "Get current authenticated user profile")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Profile retrieved successfully"),
        @ApiResponse(responseCode = "401", description = "User not authenticated")
    })
    public ResponseEntity<TollUserPrincipal> getProfile(@AuthenticationPrincipal TollUserPrincipal userPrincipal) {
        log.debug("Profile request for user: {}", userPrincipal.getUserId());
        return ResponseEntity.ok(userPrincipal);
    }

    /**
     * Validate current token
     * @param userPrincipal the authenticated user
     * @return token validation response
     */
    @GetMapping("/validate")
    @Operation(summary = "Validate token", description = "Validate current authentication token")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Token is valid"),
        @ApiResponse(responseCode = "401", description = "Token is invalid or expired")
    })
    public ResponseEntity<String> validateToken(@AuthenticationPrincipal TollUserPrincipal userPrincipal) {
        log.debug("Token validation for user: {}", userPrincipal.getUserId());
        return ResponseEntity.ok("Token is valid");
    }

    /**
     * Device authentication for GPS units
     * @param deviceId the device identifier
     * @param vehicleId the vehicle identifier
     * @param deviceSecret the device secret key
     * @return authentication response for device
     */
    @PostMapping("/device")
    @Operation(summary = "Device authentication", description = "Authenticate GPS device")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Device authentication successful"),
        @ApiResponse(responseCode = "401", description = "Invalid device credentials"),
        @ApiResponse(responseCode = "404", description = "Device or vehicle not found")
    })
    public ResponseEntity<AuthenticationResponse> authenticateDevice(
            @RequestParam String deviceId,
            @RequestParam String vehicleId,
            @RequestParam String deviceSecret) {
        
        log.info("Device authentication attempt for device: {} vehicle: {}", deviceId, vehicleId);
        
        AuthenticationResponse response = authenticationService.authenticateDevice(deviceId, vehicleId, deviceSecret);
        
        log.info("Device authentication successful for device: {} vehicle: {}", deviceId, vehicleId);
        return ResponseEntity.ok(response);
    }

    /**
     * Admin authentication with elevated privileges
     * @param request authentication request
     * @return authentication response with admin privileges
     */
    @PostMapping("/admin")
    @Operation(summary = "Admin authentication", description = "Authenticate admin user with elevated privileges")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Admin authentication successful"),
        @ApiResponse(responseCode = "401", description = "Invalid admin credentials"),
        @ApiResponse(responseCode = "403", description = "User is not an admin")
    })
    public ResponseEntity<AuthenticationResponse> adminLogin(@Valid @RequestBody AuthenticationRequest request) {
        log.info("Admin login attempt for user: {}", request.getEmailOrUsername());
        
        AuthenticationResponse response = authenticationService.authenticateAdmin(request);
        
        log.info("Admin login successful for user: {}", request.getEmailOrUsername());
        return ResponseEntity.ok(response);
    }

    /**
     * Change user password
     * @param currentPassword current password
     * @param newPassword new password
     * @param userPrincipal the authenticated user
     * @return success response
     */
    @PostMapping("/change-password")
    @Operation(summary = "Change password", description = "Change user password")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Password changed successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid current password"),
        @ApiResponse(responseCode = "401", description = "User not authenticated")
    })
    public ResponseEntity<String> changePassword(
            @RequestParam String currentPassword,
            @RequestParam String newPassword,
            @AuthenticationPrincipal TollUserPrincipal userPrincipal) {
        
        log.info("Password change request for user: {}", userPrincipal.getUserId());
        
        authenticationService.changePassword(userPrincipal.getUserId(), currentPassword, newPassword);
        
        log.info("Password changed successfully for user: {}", userPrincipal.getUserId());
        return ResponseEntity.ok("Password changed successfully");
    }

    /**
     * Request password reset
     * @param email user email
     * @return success response
     */
    @PostMapping("/forgot-password")
    @Operation(summary = "Forgot password", description = "Request password reset")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Password reset email sent"),
        @ApiResponse(responseCode = "404", description = "Email not found")
    })
    public ResponseEntity<String> forgotPassword(@RequestParam String email) {
        log.info("Password reset request for email: {}", email);
        
        authenticationService.requestPasswordReset(email);
        
        log.info("Password reset email sent to: {}", email);
        return ResponseEntity.ok("Password reset email sent");
    }

    /**
     * Reset password with token
     * @param token reset token
     * @param newPassword new password
     * @return success response
     */
    @PostMapping("/reset-password")
    @Operation(summary = "Reset password", description = "Reset password with token")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Password reset successful"),
        @ApiResponse(responseCode = "400", description = "Invalid or expired reset token")
    })
    public ResponseEntity<String> resetPassword(
            @RequestParam String token,
            @RequestParam String newPassword) {
        
        log.info("Password reset attempt with token");
        
        authenticationService.resetPassword(token, newPassword);
        
        log.info("Password reset successful");
        return ResponseEntity.ok("Password reset successful");
    }
}