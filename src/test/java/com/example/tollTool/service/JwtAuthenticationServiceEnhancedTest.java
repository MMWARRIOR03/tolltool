package com.example.tollTool.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Test class for enhanced JWT authentication service functionality.
 */
@SpringBootTest
@ActiveProfiles("test")
class JwtAuthenticationServiceEnhancedTest {

    private JwtAuthenticationService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtAuthenticationService(
                "testSecretKeyForJwtTokenGenerationThatIsLongEnough",
                3600000L, // 1 hour
                604800000L, // 7 days
                "test-issuer",
            mock(SecurityMetricsService.class)
        );
    }

    @Test
    void testValidateTokenWithDetails_NullToken() {
        ValidationResult result = jwtService.validateTokenWithDetails(null);
        
        assertFalse(result.isValid());
        assertEquals("TOKEN_MISSING", result.getErrorCode());
        assertEquals("Token is null or empty", result.getErrorMessage());
        assertNotNull(result.getDebugInfo());
        assertEquals(0, result.getDebugInfo().get("tokenLength"));
        assertEquals(false, result.getDebugInfo().get("tokenPresent"));
    }

    @Test
    void testValidateTokenWithDetails_EmptyToken() {
        ValidationResult result = jwtService.validateTokenWithDetails("");
        
        assertFalse(result.isValid());
        assertEquals("TOKEN_MISSING", result.getErrorCode());
        assertEquals("Token is null or empty", result.getErrorMessage());
    }

    @Test
    void testValidateTokenWithDetails_MalformedToken() {
        ValidationResult result = jwtService.validateTokenWithDetails("invalid.token.here");
        
        assertFalse(result.isValid());
        assertEquals("MALFORMED_TOKEN", result.getErrorCode());
        assertTrue(result.getErrorMessage().contains("Invalid JWT token format"));
        assertNotNull(result.getDebugInfo());
        assertEquals("MALFORMED_JWT", result.getDebugInfo().get("errorType"));
    }

    @Test
    void testExtractRolesWithValidation_InvalidToken() {
        List<String> roles = jwtService.extractRolesWithValidation("invalid.token");
        
        assertTrue(roles.isEmpty());
    }

    @Test
    void testExtractRolesWithValidation_NullToken() {
        List<String> roles = jwtService.extractRolesWithValidation(null);
        
        assertTrue(roles.isEmpty());
    }

    @Test
    void testCheckTokenHealth_InvalidToken() {
        TokenHealthStatus status = jwtService.checkTokenHealth("invalid.token");
        
        assertFalse(status.isHealthy());
        assertEquals("MALFORMED_TOKEN", status.getStatus());
        assertTrue(status.getHealthMessage().contains("Invalid JWT token format"));
    }

    @Test
    void testGenerateAndValidateToken() {
        // Create a test user principal
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("test-user-123")
                .email("test@example.com")
                .firstName("Test")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        // Generate token
        String token = jwtService.generateTokenWithLogging(userPrincipal);
        assertNotNull(token);
        assertFalse(token.isEmpty());

        // Validate token with details
        ValidationResult result = jwtService.validateTokenWithDetails(token);
        assertTrue(result.isValid());
        assertNull(result.getErrorCode());
        assertNull(result.getErrorMessage());

        // Extract roles
        List<String> roles = jwtService.extractRolesWithValidation(token);
        assertEquals(1, roles.size());
        assertEquals("ROLE_USER", roles.get(0));

        // Check token health
        TokenHealthStatus health = jwtService.checkTokenHealth(token);
        assertTrue(health.isHealthy());
        assertEquals("HEALTHY", health.getStatus());
        assertEquals("test-user-123", health.getUserId());
        assertEquals("USER", health.getUserType());
        assertTrue(health.getRemainingValidityMs() > 0);
        assertEquals(1, health.getRoleCount());
        assertTrue(health.isHasValidRoles());

        // Create user principal from token
        TollUserPrincipal recreatedPrincipal = jwtService.createUserPrincipalFromToken(token);
        assertEquals(userPrincipal.getUserId(), recreatedPrincipal.getUserId());
        assertEquals(userPrincipal.getEmail(), recreatedPrincipal.getEmail());
        assertEquals(userPrincipal.getUserType(), recreatedPrincipal.getUserType());
        assertEquals(userPrincipal.isFullyVerified(), recreatedPrincipal.isFullyVerified());
        assertEquals(userPrincipal.getAuthorities().size(), recreatedPrincipal.getAuthorities().size());
    }

    @Test
    void testRefreshToken() throws InterruptedException {
        // Create a test user principal
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("test-user-456")
                .email("test2@example.com")
                .firstName("Test2")
                .lastName("User2")
                .userType("ADMIN")
                .fullyVerified(true)
                .authorities(List.of("ROLE_ADMIN", "ROLE_USER"))
                .build();

        // Generate original token
        String originalToken = jwtService.generateAccessToken(userPrincipal);
        
        // Wait a bit to ensure different timestamps
        Thread.sleep(1000);
        
        // Check if token can be refreshed
        assertTrue(jwtService.canTokenBeRefreshed(originalToken));
        
        // Refresh token
        String refreshedToken = jwtService.refreshToken(originalToken);
        assertNotNull(refreshedToken);
        
        // Validate refreshed token preserves claims
        TollUserPrincipal refreshedPrincipal = jwtService.createUserPrincipalFromToken(refreshedToken);
        assertEquals(userPrincipal.getUserId(), refreshedPrincipal.getUserId());
        assertEquals(userPrincipal.getEmail(), refreshedPrincipal.getEmail());
        assertEquals(userPrincipal.getUserType(), refreshedPrincipal.getUserType());
        assertEquals(userPrincipal.isFullyVerified(), refreshedPrincipal.isFullyVerified());
        assertEquals(userPrincipal.getAuthorities().size(), refreshedPrincipal.getAuthorities().size());
    }

    @Test
    void testDetermineUserTypeFromRoles() {
        // Test with admin role
        TollUserPrincipal adminPrincipal = TollUserPrincipal.builder()
                .userId("admin-123")
                .email("admin@example.com")
                .userType("ADMIN")
                .authorities(List.of("ROLE_ADMIN", "ROLE_USER"))
                .build();

        String adminToken = jwtService.generateAccessToken(adminPrincipal);
        TollUserPrincipal recreatedAdmin = jwtService.createUserPrincipalFromToken(adminToken);
        assertEquals("ADMIN", recreatedAdmin.getUserType());

        // Test with device role
        TollUserPrincipal devicePrincipal = TollUserPrincipal.builder()
                .userId("device-456")
                .userType("DEVICE")
                .authorities(List.of("ROLE_DEVICE"))
                .build();

        String deviceToken = jwtService.generateAccessToken(devicePrincipal);
        TollUserPrincipal recreatedDevice = jwtService.createUserPrincipalFromToken(deviceToken);
        assertEquals("DEVICE", recreatedDevice.getUserType());
    }
}