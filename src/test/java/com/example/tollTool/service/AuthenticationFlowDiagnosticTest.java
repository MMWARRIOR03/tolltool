package com.example.tollTool.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

/**
 * Diagnostic test for authentication flows for different user types.
 * Documents issues found with USER, ADMIN, and DEVICE authentication.
 */
@SpringBootTest
@ActiveProfiles("test")
class AuthenticationFlowDiagnosticTest {

    @Autowired
    private JwtAuthenticationService jwtAuthenticationService;

    @Test
    @DisplayName("Document USER Authentication Flow Issues")
    void documentUserAuthenticationFlowIssues() {
        System.out.println("=== USER AUTHENTICATION FLOW DIAGNOSIS ===");
        
        // Create USER principal
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("USER_FLOW_TEST")
                .email("user@example.com")
                .firstName("Flow")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        System.out.println("1. USER Principal Creation:");
        System.out.println("   - UserId: " + userPrincipal.getUserId());
        System.out.println("   - UserType: " + userPrincipal.getUserType());
        System.out.println("   - Authorities: " + userPrincipal.getAuthorities());
        System.out.println("   - Has USER role: " + userPrincipal.hasRole("USER"));
        System.out.println("   - Can make transactions: " + userPrincipal.canMakeTransactions());

        // Generate token
        String userToken = jwtAuthenticationService.generateAccessToken(userPrincipal);
        System.out.println("\n2. USER Token Generation:");
        System.out.println("   - Token generated successfully: " + (userToken != null));
        System.out.println("   - Token length: " + (userToken != null ? userToken.length() : 0));

        // Validate token
        boolean isValid = jwtAuthenticationService.validateToken(userToken);
        System.out.println("\n3. USER Token Validation:");
        System.out.println("   - Token is valid: " + isValid);

        if (isValid) {
            // Recreate principal from token
            TollUserPrincipal recreatedPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(userToken);
            System.out.println("\n4. USER Principal Recreation from Token:");
            System.out.println("   - Recreation successful: " + (recreatedPrincipal != null));
            System.out.println("   - UserId matches: " + userPrincipal.getUserId().equals(recreatedPrincipal.getUserId()));
            System.out.println("   - UserType matches: " + userPrincipal.getUserType().equals(recreatedPrincipal.getUserType()));
            System.out.println("   - Authorities match: " + userPrincipal.getAuthorities().equals(recreatedPrincipal.getAuthorities()));
            System.out.println("   - Can make transactions: " + recreatedPrincipal.canMakeTransactions());
            
            // Check for issues
            if (!recreatedPrincipal.canMakeTransactions()) {
                System.out.println("   ❌ ISSUE: USER cannot make transactions after token recreation");
            }
        } else {
            System.out.println("   ❌ CRITICAL ISSUE: USER token validation failed");
        }
    }

    @Test
    @DisplayName("Document ADMIN Authentication Flow Issues")
    void documentAdminAuthenticationFlowIssues() {
        System.out.println("\n=== ADMIN AUTHENTICATION FLOW DIAGNOSIS ===");
        
        // Create ADMIN principal
        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
                "ADMIN_FLOW_TEST", 
                "admin@tollsystem.gov.in", 
                "Flow", 
                "Admin"
        );

        System.out.println("1. ADMIN Principal Creation:");
        System.out.println("   - UserId: " + adminPrincipal.getUserId());
        System.out.println("   - UserType: " + adminPrincipal.getUserType());
        System.out.println("   - Authorities: " + adminPrincipal.getAuthorities());
        System.out.println("   - Has USER role: " + adminPrincipal.hasRole("USER"));
        System.out.println("   - Has ADMIN role: " + adminPrincipal.hasRole("ADMIN"));
        System.out.println("   - Can access admin: " + adminPrincipal.canAccessAdmin());
        System.out.println("   - Can make transactions: " + adminPrincipal.canMakeTransactions());

        // Generate token
        String adminToken = jwtAuthenticationService.generateAccessToken(adminPrincipal);
        System.out.println("\n2. ADMIN Token Generation:");
        System.out.println("   - Token generated successfully: " + (adminToken != null));
        System.out.println("   - Token length: " + (adminToken != null ? adminToken.length() : 0));

        // Validate token
        boolean isValid = jwtAuthenticationService.validateToken(adminToken);
        System.out.println("\n3. ADMIN Token Validation:");
        System.out.println("   - Token is valid: " + isValid);

        if (isValid) {
            // Recreate principal from token
            TollUserPrincipal recreatedPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(adminToken);
            System.out.println("\n4. ADMIN Principal Recreation from Token:");
            System.out.println("   - Recreation successful: " + (recreatedPrincipal != null));
            System.out.println("   - UserId matches: " + adminPrincipal.getUserId().equals(recreatedPrincipal.getUserId()));
            System.out.println("   - UserType matches: " + adminPrincipal.getUserType().equals(recreatedPrincipal.getUserType()));
            System.out.println("   - Authorities match: " + adminPrincipal.getAuthorities().equals(recreatedPrincipal.getAuthorities()));
            System.out.println("   - Has USER role: " + recreatedPrincipal.hasRole("USER"));
            System.out.println("   - Has ADMIN role: " + recreatedPrincipal.hasRole("ADMIN"));
            System.out.println("   - Can access admin: " + recreatedPrincipal.canAccessAdmin());
            System.out.println("   - Can make transactions: " + recreatedPrincipal.canMakeTransactions());
            
            // Check for issues
            if (!recreatedPrincipal.canAccessAdmin()) {
                System.out.println("   ❌ CRITICAL ISSUE: ADMIN cannot access admin features after token recreation");
            }
            if (!recreatedPrincipal.hasRole("ADMIN")) {
                System.out.println("   ❌ CRITICAL ISSUE: ADMIN role lost after token recreation");
            }
            if (!recreatedPrincipal.hasRole("USER")) {
                System.out.println("   ❌ ISSUE: ADMIN should also have USER role");
            }
        } else {
            System.out.println("   ❌ CRITICAL ISSUE: ADMIN token validation failed");
        }
    }

    @Test
    @DisplayName("Document DEVICE Authentication Flow Issues")
    void documentDeviceAuthenticationFlowIssues() {
        System.out.println("\n=== DEVICE AUTHENTICATION FLOW DIAGNOSIS ===");
        
        // Create DEVICE principal
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice(
                "DEVICE_FLOW_TEST", 
                "VEHICLE_FLOW123"
        );

        System.out.println("1. DEVICE Principal Creation:");
        System.out.println("   - UserId: " + devicePrincipal.getUserId());
        System.out.println("   - UserType: " + devicePrincipal.getUserType());
        System.out.println("   - Authorities: " + devicePrincipal.getAuthorities());
        System.out.println("   - Has DEVICE role: " + devicePrincipal.hasRole("DEVICE"));
        System.out.println("   - Can submit GPS data: " + devicePrincipal.canSubmitGpsData());
        System.out.println("   - Email (should be null): " + devicePrincipal.getEmail());

        // Generate token
        String deviceToken = jwtAuthenticationService.generateAccessToken(devicePrincipal);
        System.out.println("\n2. DEVICE Token Generation:");
        System.out.println("   - Token generated successfully: " + (deviceToken != null));
        System.out.println("   - Token length: " + (deviceToken != null ? deviceToken.length() : 0));

        // Validate token
        boolean isValid = jwtAuthenticationService.validateToken(deviceToken);
        System.out.println("\n3. DEVICE Token Validation:");
        System.out.println("   - Token is valid: " + isValid);

        if (isValid) {
            // Recreate principal from token
            TollUserPrincipal recreatedPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(deviceToken);
            System.out.println("\n4. DEVICE Principal Recreation from Token:");
            System.out.println("   - Recreation successful: " + (recreatedPrincipal != null));
            System.out.println("   - UserId matches: " + devicePrincipal.getUserId().equals(recreatedPrincipal.getUserId()));
            System.out.println("   - UserType matches: " + devicePrincipal.getUserType().equals(recreatedPrincipal.getUserType()));
            System.out.println("   - Authorities match: " + devicePrincipal.getAuthorities().equals(recreatedPrincipal.getAuthorities()));
            System.out.println("   - Has DEVICE role: " + recreatedPrincipal.hasRole("DEVICE"));
            System.out.println("   - Can submit GPS data: " + recreatedPrincipal.canSubmitGpsData());
            System.out.println("   - Email (should be null): " + recreatedPrincipal.getEmail());
            
            // Check for issues
            if (!recreatedPrincipal.canSubmitGpsData()) {
                System.out.println("   ❌ CRITICAL ISSUE: DEVICE cannot submit GPS data after token recreation");
            }
            if (!recreatedPrincipal.hasRole("DEVICE")) {
                System.out.println("   ❌ CRITICAL ISSUE: DEVICE role lost after token recreation");
            }
        } else {
            System.out.println("   ❌ CRITICAL ISSUE: DEVICE token validation failed");
        }
    }

    @Test
    @DisplayName("Document Cross-Role Access Issues")
    void documentCrossRoleAccessIssues() {
        System.out.println("\n=== CROSS-ROLE ACCESS DIAGNOSIS ===");
        
        // Test USER trying to access ADMIN features
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("USER_CROSS_TEST")
                .email("user@example.com")
                .firstName("Cross")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        System.out.println("1. USER Cross-Access Check:");
        System.out.println("   - Can access admin: " + userPrincipal.canAccessAdmin());
        System.out.println("   - Can submit GPS data: " + userPrincipal.canSubmitGpsData());
        System.out.println("   - Expected: Both should be false ✓");

        // Test DEVICE trying to access USER features
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice(
                "DEVICE_CROSS_TEST", 
                "VEHICLE_CROSS123"
        );

        System.out.println("\n2. DEVICE Cross-Access Check:");
        System.out.println("   - Can access admin: " + devicePrincipal.canAccessAdmin());
        System.out.println("   - Can make transactions: " + devicePrincipal.canMakeTransactions());
        System.out.println("   - Expected: Both should be false ✓");

        // Test ADMIN access to all features
        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
                "ADMIN_CROSS_TEST", 
                "admin@tollsystem.gov.in", 
                "Cross", 
                "Admin"
        );

        System.out.println("\n3. ADMIN Cross-Access Check:");
        System.out.println("   - Can access admin: " + adminPrincipal.canAccessAdmin());
        System.out.println("   - Can make transactions: " + adminPrincipal.canMakeTransactions());
        System.out.println("   - Can submit GPS data: " + adminPrincipal.canSubmitGpsData());
        System.out.println("   - Expected: All should be true");
        
        if (!adminPrincipal.canAccessAdmin()) {
            System.out.println("   ❌ CRITICAL ISSUE: ADMIN cannot access admin features");
        }
        if (!adminPrincipal.canMakeTransactions()) {
            System.out.println("   ❌ ISSUE: ADMIN cannot make transactions");
        }
        if (!adminPrincipal.canSubmitGpsData()) {
            System.out.println("   ❌ ISSUE: ADMIN cannot submit GPS data");
        }
    }

    @Test
    @DisplayName("Document Token Refresh Flow Issues")
    void documentTokenRefreshFlowIssues() {
        System.out.println("\n=== TOKEN REFRESH FLOW DIAGNOSIS ===");
        
        // Test refresh for each user type
        String[] userTypes = {"USER", "ADMIN", "DEVICE"};
        
        for (String userType : userTypes) {
            System.out.println("\n" + userType + " Token Refresh Test:");
            
            TollUserPrincipal principal;
            switch (userType) {
                case "ADMIN":
                    principal = TollUserPrincipal.createForAdmin(
                            "ADMIN_REFRESH_TEST", 
                            "admin@tollsystem.gov.in", 
                            "Refresh", 
                            "Admin"
                    );
                    break;
                case "DEVICE":
                    principal = TollUserPrincipal.createForDevice(
                            "DEVICE_REFRESH_TEST", 
                            "VEHICLE_REFRESH123"
                    );
                    break;
                default: // USER
                    principal = TollUserPrincipal.builder()
                            .userId("USER_REFRESH_TEST")
                            .email("refresh@example.com")
                            .firstName("Refresh")
                            .lastName("User")
                            .userType("USER")
                            .fullyVerified(true)
                            .authorities(List.of("ROLE_USER"))
                            .build();
            }

            // Generate original token
            String originalToken = jwtAuthenticationService.generateAccessToken(principal);
            System.out.println("   - Original token generated: " + (originalToken != null));

            // Generate refresh token
            String refreshToken = jwtAuthenticationService.generateRefreshToken(principal.getUserId());
            System.out.println("   - Refresh token generated: " + (refreshToken != null));

            try {
                // Test token refresh
                String newToken = jwtAuthenticationService.refreshToken(originalToken);
                System.out.println("   - Token refresh successful: " + (newToken != null));

                if (newToken != null) {
                    // Validate new token
                    boolean newTokenValid = jwtAuthenticationService.validateToken(newToken);
                    System.out.println("   - New token is valid: " + newTokenValid);

                    if (newTokenValid) {
                        // Check if authorities are preserved
                        TollUserPrincipal originalPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(originalToken);
                        TollUserPrincipal newPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(newToken);
                        
                        boolean authoritiesPreserved = originalPrincipal.getAuthorities().equals(newPrincipal.getAuthorities());
                        System.out.println("   - Authorities preserved: " + authoritiesPreserved);
                        
                        if (!authoritiesPreserved) {
                            System.out.println("   ❌ CRITICAL ISSUE: Authorities lost during token refresh for " + userType);
                        }
                    }
                }
            } catch (Exception e) {
                System.out.println("   ❌ ERROR: Token refresh failed for " + userType + ": " + e.getMessage());
            }
        }
    }
}