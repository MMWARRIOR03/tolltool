package com.example.tollTool.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for JwtAuthenticationService.
 * Tests JWT token generation, validation, and parsing.
 */
class JwtAuthenticationServiceTest {

    private JwtAuthenticationService jwtAuthenticationService;
    private TollUserPrincipal testUserPrincipal;

    @BeforeEach
    void setUp() {
        // Initialize service with test configuration
        jwtAuthenticationService = new JwtAuthenticationService(
            "testSecretKeyForJWTTokenGenerationThatIsLongEnough123456789",
            86400000L, // 24 hours
            604800000L, // 7 days
            "test-toll-system",
            mock(SecurityMetricsService.class)
        );

        // Create test user principal
        testUserPrincipal = TollUserPrincipal.builder()
                .userId("TEST_USER_001")
                .email("test@example.com")
                .firstName("Test")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();
    }

    @Test
    void testGenerateAccessToken() {
        // When
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // Then
        assertNotNull(token);
        assertFalse(token.isEmpty());
        assertTrue(token.split("\\.").length == 3); // JWT has 3 parts
    }

    @Test
    void testGenerateRefreshToken() {
        // When
        String refreshToken = jwtAuthenticationService.generateRefreshToken("TEST_USER_001");

        // Then
        assertNotNull(refreshToken);
        assertFalse(refreshToken.isEmpty());
        assertTrue(refreshToken.split("\\.").length == 3);
    }

    @Test
    void testValidateToken() {
        // Given
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // When
        boolean isValid = jwtAuthenticationService.validateToken(token);

        // Then
        assertTrue(isValid);
    }

    @Test
    void testValidateInvalidToken() {
        // Given
        String invalidToken = "invalid.token.here";

        // When
        boolean isValid = jwtAuthenticationService.validateToken(invalidToken);

        // Then
        assertFalse(isValid);
    }

    @Test
    void testGetUserIdFromToken() {
        // Given
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // When
        String userId = jwtAuthenticationService.getUserIdFromToken(token);

        // Then
        assertEquals("TEST_USER_001", userId);
    }

    @Test
    void testGetEmailFromToken() {
        // Given
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // When
        String email = jwtAuthenticationService.getEmailFromToken(token);

        // Then
        assertEquals("test@example.com", email);
    }

    @Test
    void testGetAuthoritiesFromToken() {
        // Given
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // When
        List<String> authorities = jwtAuthenticationService.getAuthoritiesFromToken(token);

        // Then
        assertNotNull(authorities);
        assertEquals(1, authorities.size());
        assertEquals("ROLE_USER", authorities.get(0));
    }

    @Test
    void testGetUserTypeFromToken() {
        // Given
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // When
        String userType = jwtAuthenticationService.getUserTypeFromToken(token);

        // Then
        assertEquals("USER", userType);
    }

    @Test
    void testCreateUserPrincipalFromToken() {
        // Given
        String token = jwtAuthenticationService.generateAccessToken(testUserPrincipal);

        // When
        TollUserPrincipal recreatedPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(token);

        // Then
        assertNotNull(recreatedPrincipal);
        assertEquals(testUserPrincipal.getUserId(), recreatedPrincipal.getUserId());
        assertEquals(testUserPrincipal.getEmail(), recreatedPrincipal.getEmail());
        assertEquals(testUserPrincipal.getFirstName(), recreatedPrincipal.getFirstName());
        assertEquals(testUserPrincipal.getLastName(), recreatedPrincipal.getLastName());
        assertEquals(testUserPrincipal.getUserType(), recreatedPrincipal.getUserType());
        assertEquals(testUserPrincipal.isFullyVerified(), recreatedPrincipal.isFullyVerified());
    }

    @Test
    void testExtractTokenFromHeader() {
        // Given
        String token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.test.token";
        String authHeader = "Bearer " + token;

        // When
        String extractedToken = jwtAuthenticationService.extractTokenFromHeader(authHeader);

        // Then
        assertEquals(token, extractedToken);
    }

    @Test
    void testExtractTokenFromHeaderWithoutBearer() {
        // Given
        String authHeader = "InvalidHeader";

        // When
        String extractedToken = jwtAuthenticationService.extractTokenFromHeader(authHeader);

        // Then
        assertNull(extractedToken);
    }

    @Test
    void testExtractTokenFromNullHeader() {
        // When
        String extractedToken = jwtAuthenticationService.extractTokenFromHeader(null);

        // Then
        assertNull(extractedToken);
    }

    @Test
    void testTokenExpiration() {
        // Given - Create service with very short expiration for testing
        JwtAuthenticationService shortExpiryService = new JwtAuthenticationService(
            "testSecretKeyForJWTTokenGenerationThatIsLongEnough123456789",
            1L, // 1 millisecond
            604800000L,
            "test-toll-system",
            mock(SecurityMetricsService.class)
        );

        String token = shortExpiryService.generateAccessToken(testUserPrincipal);

        // Wait for token to expire
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // When
        boolean isExpired = shortExpiryService.isTokenExpired(token);

        // Then
        assertTrue(isExpired);
    }

    @Test
    void testDeviceTokenGeneration() {
        // Given
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice("DEVICE_001", "VEHICLE_001");

        // When
        String token = jwtAuthenticationService.generateAccessToken(devicePrincipal);

        // Then
        assertNotNull(token);
        assertTrue(jwtAuthenticationService.validateToken(token));
        
        String userId = jwtAuthenticationService.getUserIdFromToken(token);
        assertEquals("DEVICE_001", userId);
        
        String userType = jwtAuthenticationService.getUserTypeFromToken(token);
        assertEquals("DEVICE", userType);
    }

    @Test
    void testAdminTokenGeneration() {
        // Given
        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
            "ADMIN_001", "admin@tollsystem.com", "Admin", "User"
        );

        // When
        String token = jwtAuthenticationService.generateAccessToken(adminPrincipal);

        // Then
        assertNotNull(token);
        assertTrue(jwtAuthenticationService.validateToken(token));
        
        String userId = jwtAuthenticationService.getUserIdFromToken(token);
        assertEquals("ADMIN_001", userId);
        
        String userType = jwtAuthenticationService.getUserTypeFromToken(token);
        assertEquals("ADMIN", userType);
        
        List<String> authorities = jwtAuthenticationService.getAuthoritiesFromToken(token);
        assertTrue(authorities.contains("ROLE_ADMIN"));
        assertTrue(authorities.contains("ROLE_USER"));
    }
}