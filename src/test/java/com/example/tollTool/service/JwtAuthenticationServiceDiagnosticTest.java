package com.example.tollTool.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Diagnostic test for JWT Authentication Service to identify issues
 * with token generation and validation.
 */
@SpringBootTest
@ActiveProfiles("test")
class JwtAuthenticationServiceDiagnosticTest {

    private JwtAuthenticationService jwtService;
    private final String testSecret = "testSecretKeyForTollSystemThatShouldBeChangedInProduction";
    private final long testExpirationMs = 86400000; // 24 hours
    private final long testRefreshExpirationMs = 604800000; // 7 days
    private final String testIssuer = "toll-system-test";

    @BeforeEach
    void setUp() {
        jwtService = new JwtAuthenticationService(
            testSecret,
            testExpirationMs,
            testRefreshExpirationMs,
            testIssuer,
            mock(SecurityMetricsService.class)
        );
    }

    @Test
    @DisplayName("Diagnose JWT Token Generation for USER role")
    void diagnoseUserTokenGeneration() {
        System.out.println("=== DIAGNOSING USER TOKEN GENERATION ===");
        
        // Create a test user principal
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("USER_123")
                .email("test.user@example.com")
                .firstName("Test")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        // Generate token
        String token = jwtService.generateAccessToken(userPrincipal);
        System.out.println("Generated token: " + token);
        
        // Validate token
        boolean isValid = jwtService.validateToken(token);
        System.out.println("Token validation result: " + isValid);
        
        // Extract claims manually to verify structure
        SecretKey key = Keys.hmacShaKeyFor(testSecret.getBytes());
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        
        System.out.println("Token claims:");
        System.out.println("  Subject (userId): " + claims.getSubject());
        System.out.println("  Email: " + claims.get("email"));
        System.out.println("  Authorities: " + claims.get("authorities"));
        System.out.println("  UserType: " + claims.get("userType"));
        System.out.println("  Verified: " + claims.get("verified"));
        System.out.println("  Issuer: " + claims.getIssuer());
        System.out.println("  Issued At: " + claims.getIssuedAt());
        System.out.println("  Expiration: " + claims.getExpiration());
        
        // Test role extraction
        List<String> extractedAuthorities = jwtService.getAuthoritiesFromToken(token);
        System.out.println("Extracted authorities: " + extractedAuthorities);
        
        // Test user principal recreation
        TollUserPrincipal recreatedPrincipal = jwtService.createUserPrincipalFromToken(token);
        System.out.println("Recreated principal:");
        System.out.println("  UserId: " + recreatedPrincipal.getUserId());
        System.out.println("  Email: " + recreatedPrincipal.getEmail());
        System.out.println("  UserType: " + recreatedPrincipal.getUserType());
        System.out.println("  Authorities: " + recreatedPrincipal.getAuthorities());
        System.out.println("  Has USER role: " + recreatedPrincipal.hasRole("USER"));
        System.out.println("  Has ADMIN role: " + recreatedPrincipal.hasRole("ADMIN"));
        
        // Assertions
        assertTrue(isValid, "Token should be valid");
        assertEquals("USER_123", claims.getSubject());
        assertEquals("test.user@example.com", claims.get("email"));
        assertEquals("USER", claims.get("userType"));
        assertTrue((Boolean) claims.get("verified"));
        assertEquals(List.of("ROLE_USER"), claims.get("authorities"));
        assertEquals("USER_123", recreatedPrincipal.getUserId());
        assertTrue(recreatedPrincipal.hasRole("USER"));
        assertFalse(recreatedPrincipal.hasRole("ADMIN"));
    }

    @Test
    @DisplayName("Diagnose JWT Token Generation for ADMIN role")
    void diagnoseAdminTokenGeneration() {
        System.out.println("\n=== DIAGNOSING ADMIN TOKEN GENERATION ===");
        
        // Create a test admin principal
        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
                "ADMIN_456", 
                "admin@tollsystem.gov.in", 
                "Admin", 
                "User"
        );

        // Generate token
        String token = jwtService.generateAccessToken(adminPrincipal);
        System.out.println("Generated admin token: " + token);
        
        // Validate token
        boolean isValid = jwtService.validateToken(token);
        System.out.println("Admin token validation result: " + isValid);
        
        // Extract claims
        SecretKey key = Keys.hmacShaKeyFor(testSecret.getBytes());
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        
        System.out.println("Admin token claims:");
        System.out.println("  Subject (userId): " + claims.getSubject());
        System.out.println("  Email: " + claims.get("email"));
        System.out.println("  Authorities: " + claims.get("authorities"));
        System.out.println("  UserType: " + claims.get("userType"));
        
        // Test user principal recreation
        TollUserPrincipal recreatedPrincipal = jwtService.createUserPrincipalFromToken(token);
        System.out.println("Recreated admin principal:");
        System.out.println("  UserId: " + recreatedPrincipal.getUserId());
        System.out.println("  UserType: " + recreatedPrincipal.getUserType());
        System.out.println("  Authorities: " + recreatedPrincipal.getAuthorities());
        System.out.println("  Has USER role: " + recreatedPrincipal.hasRole("USER"));
        System.out.println("  Has ADMIN role: " + recreatedPrincipal.hasRole("ADMIN"));
        System.out.println("  Can access admin: " + recreatedPrincipal.canAccessAdmin());
        
        // Assertions
        assertTrue(isValid, "Admin token should be valid");
        assertEquals("ADMIN_456", claims.getSubject());
        assertEquals("admin@tollsystem.gov.in", claims.get("email"));
        assertEquals("ADMIN", claims.get("userType"));
        assertEquals(List.of("ROLE_ADMIN", "ROLE_USER"), claims.get("authorities"));
        assertTrue(recreatedPrincipal.hasRole("ADMIN"));
        assertTrue(recreatedPrincipal.hasRole("USER"));
        assertTrue(recreatedPrincipal.canAccessAdmin());
    }

    @Test
    @DisplayName("Diagnose JWT Token Generation for DEVICE role")
    void diagnoseDeviceTokenGeneration() {
        System.out.println("\n=== DIAGNOSING DEVICE TOKEN GENERATION ===");
        
        // Create a test device principal
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice(
                "DEVICE_789", 
                "VEHICLE_ABC123"
        );

        // Generate token
        String token = jwtService.generateAccessToken(devicePrincipal);
        System.out.println("Generated device token: " + token);
        
        // Validate token
        boolean isValid = jwtService.validateToken(token);
        System.out.println("Device token validation result: " + isValid);
        
        // Extract claims
        SecretKey key = Keys.hmacShaKeyFor(testSecret.getBytes());
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        
        System.out.println("Device token claims:");
        System.out.println("  Subject (deviceId): " + claims.getSubject());
        System.out.println("  Email: " + claims.get("email"));
        System.out.println("  Authorities: " + claims.get("authorities"));
        System.out.println("  UserType: " + claims.get("userType"));
        
        // Test user principal recreation
        TollUserPrincipal recreatedPrincipal = jwtService.createUserPrincipalFromToken(token);
        System.out.println("Recreated device principal:");
        System.out.println("  UserId: " + recreatedPrincipal.getUserId());
        System.out.println("  UserType: " + recreatedPrincipal.getUserType());
        System.out.println("  Authorities: " + recreatedPrincipal.getAuthorities());
        System.out.println("  Has DEVICE role: " + recreatedPrincipal.hasRole("DEVICE"));
        System.out.println("  Can submit GPS data: " + recreatedPrincipal.canSubmitGpsData());
        
        // Assertions
        assertTrue(isValid, "Device token should be valid");
        assertEquals("DEVICE_789", claims.getSubject());
        assertNull(claims.get("email")); // Devices don't have email
        assertEquals("DEVICE", claims.get("userType"));
        assertEquals(List.of("ROLE_DEVICE"), claims.get("authorities"));
        assertTrue(recreatedPrincipal.hasRole("DEVICE"));
        assertTrue(recreatedPrincipal.canSubmitGpsData());
    }

    @Test
    @DisplayName("Diagnose Token Validation Issues")
    void diagnoseTokenValidationIssues() {
        System.out.println("\n=== DIAGNOSING TOKEN VALIDATION ISSUES ===");
        
        // Test with null token
        boolean nullTokenValid = jwtService.validateToken(null);
        System.out.println("Null token validation: " + nullTokenValid);
        
        // Test with empty token
        boolean emptyTokenValid = jwtService.validateToken("");
        System.out.println("Empty token validation: " + emptyTokenValid);
        
        // Test with malformed token
        boolean malformedTokenValid = jwtService.validateToken("invalid.token.here");
        System.out.println("Malformed token validation: " + malformedTokenValid);
        
        // Test with expired token (create one with past expiration)
        String expiredToken = createExpiredToken();
        boolean expiredTokenValid = jwtService.validateToken(expiredToken);
        System.out.println("Expired token validation: " + expiredTokenValid);
        
        // Test token with wrong signature
        String wrongSignatureToken = createTokenWithWrongSignature();
        boolean wrongSigTokenValid = jwtService.validateToken(wrongSignatureToken);
        System.out.println("Wrong signature token validation: " + wrongSigTokenValid);
        
        // Assertions
        assertFalse(nullTokenValid, "Null token should be invalid");
        assertFalse(emptyTokenValid, "Empty token should be invalid");
        assertFalse(malformedTokenValid, "Malformed token should be invalid");
        assertFalse(expiredTokenValid, "Expired token should be invalid");
        assertFalse(wrongSigTokenValid, "Token with wrong signature should be invalid");
    }

    @Test
    @DisplayName("Diagnose Token Refresh Mechanism")
    void diagnoseTokenRefreshMechanism() {
        System.out.println("\n=== DIAGNOSING TOKEN REFRESH MECHANISM ===");
        
        // Create a valid token
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("USER_REFRESH_TEST")
                .email("refresh.test@example.com")
                .firstName("Refresh")
                .lastName("Test")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        String originalToken = jwtService.generateAccessToken(userPrincipal);
        System.out.println("Original token generated");
        
        // Test refresh token generation
        String refreshToken = jwtService.generateRefreshToken(userPrincipal.getUserId());
        System.out.println("Refresh token generated: " + refreshToken);
        
        boolean refreshTokenValid = jwtService.validateToken(refreshToken);
        System.out.println("Refresh token validation: " + refreshTokenValid);
        
        // Test token refresh
        try {
            String newToken = jwtService.refreshToken(originalToken);
            System.out.println("Token refresh successful");
            
            boolean newTokenValid = jwtService.validateToken(newToken);
            System.out.println("New token validation: " + newTokenValid);
            
            // Compare claims
            TollUserPrincipal originalPrincipal = jwtService.createUserPrincipalFromToken(originalToken);
            TollUserPrincipal newPrincipal = jwtService.createUserPrincipalFromToken(newToken);
            
            System.out.println("Claims preservation check:");
            System.out.println("  Original userId: " + originalPrincipal.getUserId());
            System.out.println("  New userId: " + newPrincipal.getUserId());
            System.out.println("  Original authorities: " + originalPrincipal.getAuthorities());
            System.out.println("  New authorities: " + newPrincipal.getAuthorities());
            
            assertTrue(newTokenValid, "Refreshed token should be valid");
            assertEquals(originalPrincipal.getUserId(), newPrincipal.getUserId());
            assertEquals(originalPrincipal.getAuthorities(), newPrincipal.getAuthorities());
            
        } catch (Exception e) {
            System.out.println("Token refresh failed: " + e.getMessage());
            e.printStackTrace();
            fail("Token refresh should not fail for valid token");
        }
    }

    private String createExpiredToken() {
        // Create a token that expired 1 hour ago
        Date expiredDate = new Date(System.currentTimeMillis() - 3600000);
        SecretKey key = Keys.hmacShaKeyFor(testSecret.getBytes());
        
        return Jwts.builder()
                .subject("EXPIRED_USER")
                .claim("authorities", List.of("ROLE_USER"))
                .issuer(testIssuer)
                .issuedAt(new Date(System.currentTimeMillis() - 7200000)) // 2 hours ago
                .expiration(expiredDate)
                .signWith(key)
                .compact();
    }

    private String createTokenWithWrongSignature() {
        // Create a token with a different secret
        String wrongSecret = "a-different-test-secret-with-at-least-32-bytes";
        SecretKey wrongKey = Keys.hmacShaKeyFor(wrongSecret.getBytes());
        
        return Jwts.builder()
                .subject("WRONG_SIG_USER")
                .claim("authorities", List.of("ROLE_USER"))
                .issuer(testIssuer)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + testExpirationMs))
                .signWith(wrongKey)
                .compact();
    }
}
