package com.example.tollTool.controller;

import com.example.tollTool.dto.*;
import com.example.tollTool.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * REST Controller for user account and trip management operations.
 * Provides endpoints for mobile app users to manage their accounts and view trip history.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "User Management", description = "User account and trip management APIs for mobile app")
public class UserController {

    private final UserService userService;

    /**
     * Register a new user account
     */
    @PostMapping("/register")
    @Operation(summary = "Register new user account", 
               description = "Create a new user account with initial balance and profile information")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "201", description = "User registered successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid registration data"),
        @ApiResponse(responseCode = "409", description = "Email or phone number already exists")
    })
    public ResponseEntity<UserAccountResponse> registerUser(
            @Valid @RequestBody UserRegistrationRequest request) {
        
        log.info("Registering new user with email: {}", request.getEmail());
        
        try {
            UserAccountResponse response = userService.registerUser(request);
            log.info("User registered successfully with ID: {}", response.getUserId());
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("User registration failed: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error registering user: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get user account information
     */
    @GetMapping("/{userId}/account")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Get user account information", 
               description = "Retrieve detailed account information including balance and profile")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Account information retrieved successfully"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<UserAccountResponse> getUserAccount(
            @Parameter(description = "User ID") @PathVariable String userId) {
        
        log.debug("Getting account information for user: {}", userId);
        
        try {
            UserAccountResponse response = userService.getUserAccount(userId);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("User not found: {}", userId);
            return ResponseEntity.notFound().build();
            
        } catch (Exception e) {
            log.error("Error getting user account: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Update user account information
     */
    @PutMapping("/{userId}/account")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Update user account information", 
               description = "Update user profile information and settings")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Account updated successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid update data"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<UserAccountResponse> updateUserAccount(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Valid @RequestBody UserRegistrationRequest request) {
        
        log.info("Updating account information for user: {}", userId);
        
        try {
            UserAccountResponse response = userService.updateUserAccount(userId, request);
            log.info("User account updated successfully: {}", userId);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("User update failed: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error updating user account: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get current trip status for a user's vehicle
     */
    @GetMapping("/{userId}/vehicles/{vehicleId}/current-trip")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Get current trip status", 
               description = "Get real-time status of ongoing trip including estimated toll charges")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Trip status retrieved successfully"),
        @ApiResponse(responseCode = "404", description = "User or vehicle not found"),
        @ApiResponse(responseCode = "403", description = "Vehicle does not belong to user")
    })
    public ResponseEntity<CurrentTripStatusResponse> getCurrentTripStatus(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Parameter(description = "Vehicle ID") @PathVariable String vehicleId) {
        
        log.debug("Getting current trip status for user: {}, vehicle: {}", userId, vehicleId);
        
        try {
            CurrentTripStatusResponse response = userService.getCurrentTripStatus(userId, vehicleId);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid request for trip status: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error getting current trip status: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get trip history for a user
     */
    @PostMapping("/{userId}/trip-history")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Get trip history", 
               description = "Retrieve paginated trip history with filtering options")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Trip history retrieved successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid filter criteria"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<TripHistoryResponse> getTripHistory(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Valid @RequestBody TripHistoryRequest request) {
        
        log.debug("Getting trip history for user: {} with filters: {}", userId, request);
        
        try {
            TripHistoryResponse response = userService.getTripHistory(userId, request);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid trip history request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error getting trip history: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get trip history with GET method (for simple queries)
     */
    @GetMapping("/{userId}/trip-history")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Get trip history (simple)", 
               description = "Retrieve trip history with basic query parameters")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Trip history retrieved successfully"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<TripHistoryResponse> getTripHistorySimple(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Parameter(description = "Vehicle ID (optional)") @RequestParam(required = false) String vehicleId,
            @Parameter(description = "Page number") @RequestParam(defaultValue = "0") Integer page,
            @Parameter(description = "Page size") @RequestParam(defaultValue = "20") Integer size,
            @Parameter(description = "Sort by field") @RequestParam(defaultValue = "entryTime") String sortBy,
            @Parameter(description = "Sort direction") @RequestParam(defaultValue = "desc") String sortDirection) {
        
        log.debug("Getting simple trip history for user: {}", userId);
        
        try {
            TripHistoryRequest request = TripHistoryRequest.builder()
                    .vehicleId(vehicleId)
                    .page(page)
                    .size(size)
                    .sortBy(sortBy)
                    .sortDirection(sortDirection)
                    .build();
            
            TripHistoryResponse response = userService.getTripHistory(userId, request);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid trip history request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error getting trip history: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Top up account balance
     */
    @PostMapping("/{userId}/balance/top-up")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Top up account balance", 
               description = "Add money to user account balance using various payment methods")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Balance top-up successful"),
        @ApiResponse(responseCode = "400", description = "Invalid payment details"),
        @ApiResponse(responseCode = "402", description = "Payment failed"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<AccountBalanceTopUpResponse> topUpBalance(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Valid @RequestBody AccountBalanceTopUpRequest request) {
        
        log.info("Processing balance top-up for user: {}, amount: {}", userId, request.getAmount());
        
        try {
            AccountBalanceTopUpResponse response = userService.topUpBalance(userId, request);
            
            if (response.getSuccessful()) {
                log.info("Balance top-up successful for user: {}", userId);
                return ResponseEntity.ok(response);
            } else {
                log.warn("Balance top-up failed for user: {}, reason: {}", userId, response.getFailureReason());
                return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(response);
            }
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid top-up request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error processing balance top-up: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get account balance
     */
    @GetMapping("/{userId}/balance")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Get account balance", 
               description = "Retrieve current account balance")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Balance retrieved successfully"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<BalanceResponse> getAccountBalance(
            @Parameter(description = "User ID") @PathVariable String userId) {
        
        log.debug("Getting account balance for user: {}", userId);
        
        try {
            BigDecimal balance = userService.getAccountBalance(userId);
            boolean hasLowBalance = userService.hasLowBalance(userId);
            
            BalanceResponse response = BalanceResponse.builder()
                    .userId(userId)
                    .balance(balance)
                    .formattedBalance(String.format("₹%.2f", balance.doubleValue()))
                    .hasLowBalance(hasLowBalance)
                    .build();
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("User not found: {}", userId);
            return ResponseEntity.notFound().build();
            
        } catch (Exception e) {
            log.error("Error getting account balance: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Check low balance status
     */
    @GetMapping("/{userId}/balance/low-balance-check")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Check low balance status", 
               description = "Check if user account balance is below threshold")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Balance status checked successfully"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<LowBalanceCheckResponse> checkLowBalance(
            @Parameter(description = "User ID") @PathVariable String userId) {
        
        log.debug("Checking low balance status for user: {}", userId);
        
        try {
            boolean hasLowBalance = userService.hasLowBalance(userId);
            BigDecimal currentBalance = userService.getAccountBalance(userId);
            
            LowBalanceCheckResponse response = LowBalanceCheckResponse.builder()
                    .userId(userId)
                    .hasLowBalance(hasLowBalance)
                    .currentBalance(currentBalance)
                    .formattedBalance(String.format("₹%.2f", currentBalance.doubleValue()))
                    .message(hasLowBalance ? "Account balance is low. Please top up to continue using toll services." 
                                          : "Account balance is sufficient.")
                    .build();
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("User not found: {}", userId);
            return ResponseEntity.notFound().build();
            
        } catch (Exception e) {
            log.error("Error checking low balance: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // Helper DTOs for simple responses

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class BalanceResponse {
        private String userId;
        private BigDecimal balance;
        private String formattedBalance;
        private Boolean hasLowBalance;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class LowBalanceCheckResponse {
        private String userId;
        private Boolean hasLowBalance;
        private BigDecimal currentBalance;
        private String formattedBalance;
        private String message;
    }

    /**
     * Register FCM token for push notifications
     */
    @PostMapping("/{userId}/fcm-token")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Register FCM token", 
               description = "Register Firebase Cloud Messaging token for push notifications")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "FCM token registered successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid token"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<FCMTokenResponse> registerFCMToken(
            @Parameter(description = "User ID") @PathVariable String userId,
            @Valid @RequestBody FCMTokenRequest request) {
        
        log.info("Registering FCM token for user: {}", userId);
        
        try {
            userService.registerFCMToken(userId, request.getFcmToken());
            
            FCMTokenResponse response = FCMTokenResponse.builder()
                    .userId(userId)
                    .success(true)
                    .message("FCM token registered successfully")
                    .build();
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid FCM token registration: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
            
        } catch (Exception e) {
            log.error("Error registering FCM token: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Unregister FCM token
     */
    @DeleteMapping("/{userId}/fcm-token")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and principal instanceof T(com.example.tollTool.service.TollUserPrincipal) and #userId == principal.userId)")
    @Operation(summary = "Unregister FCM token", 
               description = "Remove FCM token to stop push notifications")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "FCM token unregistered successfully"),
        @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<FCMTokenResponse> unregisterFCMToken(
            @Parameter(description = "User ID") @PathVariable String userId) {
        
        log.info("Unregistering FCM token for user: {}", userId);
        
        try {
            userService.unregisterFCMToken(userId);
            
            FCMTokenResponse response = FCMTokenResponse.builder()
                    .userId(userId)
                    .success(true)
                    .message("FCM token unregistered successfully")
                    .build();
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("User not found: {}", userId);
            return ResponseEntity.notFound().build();
            
        } catch (Exception e) {
            log.error("Error unregistering FCM token: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // Helper DTOs for FCM token management

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class FCMTokenRequest {
        @jakarta.validation.constraints.NotBlank(message = "FCM token cannot be blank")
        private String fcmToken;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class FCMTokenResponse {
        private String userId;
        private Boolean success;
        private String message;
    }
}
