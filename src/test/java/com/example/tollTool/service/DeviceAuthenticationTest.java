package com.example.tollTool.service;

import com.example.tollTool.dto.AuthenticationResponse;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.VehicleRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test class for device authentication flow verification.
 * Tests device authentication service and token validation.
 */
@SpringBootTest
@ActiveProfiles("test")
@Slf4j
@Transactional
public class DeviceAuthenticationTest {

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private JwtAuthenticationService jwtAuthenticationService;

    @Autowired private VehicleRepository vehicleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    private static final String DEVICE_SECRET = "test-device-secret-0123456789abcdef";

    private void provision(String vehicleId, String deviceId, String registration) {
        vehicleRepository.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber(registration)
                .ownerId("TEST_OWNER").vehicleType(VehicleType.CAR).deviceId(deviceId)
                .deviceSecretHash(passwordEncoder.encode(DEVICE_SECRET)).deviceCredentialVersion("version-1").build());
    }

    @Test
    public void testDeviceAuthenticationFlow() {
        log.info("Testing device authentication flow");

        // Test device authentication
        String deviceId = "GPS_DEVICE_001";
        String vehicleId = "VEHICLE_001";
        String deviceSecret = DEVICE_SECRET;
        provision(vehicleId, deviceId, "MH12AB1292");

        AuthenticationResponse authResponse = authenticationService.authenticateDevice(deviceId, vehicleId, deviceSecret);

        // Verify response
        assertNotNull(authResponse, "Authentication response should not be null");
        assertNotNull(authResponse.getAccessToken(), "Access token should not be null");
        assertNotNull(authResponse.getRefreshToken(), "Refresh token should not be null");
        assertEquals(deviceId, authResponse.getUserId(), "User ID should match device ID");
        assertEquals("DEVICE", authResponse.getUserType(), "User type should be DEVICE");
        assertTrue(authResponse.getAuthorities().contains("ROLE_DEVICE"), "Should contain DEVICE role");

        log.info("Device authentication successful. Token: {}", authResponse.getAccessToken().substring(0, 20) + "...");
    }

    @Test
    public void testDeviceTokenValidation() {
        log.info("Testing device token validation");

        // Create device principal
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice("GPS_DEVICE_002", "VEHICLE_002");

        // Generate token
        String deviceToken = jwtAuthenticationService.generateAccessToken(devicePrincipal);
        assertNotNull(deviceToken, "Device token should be generated");

        // Validate token
        ValidationResult validation = jwtAuthenticationService.validateTokenWithDetails(deviceToken);
        assertTrue(validation.isValid(), "Device token should be valid");

        // Extract user principal from token
        TollUserPrincipal extractedPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(deviceToken);
        assertNotNull(extractedPrincipal, "Should be able to extract principal from device token");
        assertEquals("DEVICE", extractedPrincipal.getUserType(), "Extracted principal should have DEVICE type");
        assertTrue(extractedPrincipal.hasRole("DEVICE"), "Extracted principal should have DEVICE role");
        assertTrue(extractedPrincipal.canSubmitGpsData(), "Device should be able to submit GPS data");

        log.info("Device token validation successful");
    }

    @Test
    public void testDeviceTokenRefresh() {
        log.info("Testing device token refresh mechanism");

        // First authenticate device
        String deviceId = "GPS_DEVICE_003";
        String vehicleId = "VEHICLE_003";
        String deviceSecret = DEVICE_SECRET;
        provision(vehicleId, deviceId, "MH12AB1293");

        AuthenticationResponse authResponse = authenticationService.authenticateDevice(deviceId, vehicleId, deviceSecret);

        // Test token refresh
        AuthenticationResponse refreshResponse = authenticationService.refreshToken(authResponse.getRefreshToken());

        // Verify refreshed token maintains device properties
        assertEquals("DEVICE", refreshResponse.getUserType(), "Refreshed token should maintain DEVICE type");
        assertTrue(refreshResponse.getAuthorities().contains("ROLE_DEVICE"), "Refreshed token should contain DEVICE role");
        assertEquals(deviceId, refreshResponse.getUserId(), "Refreshed token should maintain device ID");

        log.info("Device token refresh successful");
    }

    @Test
    public void testInvalidDeviceCredentials() {
        log.info("Testing invalid device credentials");

        // Test with invalid device secret (too short)
        assertThrows(Exception.class, () -> {
            authenticationService.authenticateDevice("GPS_DEVICE_004", "VEHICLE_004", "short");
        }, "Should throw exception for invalid device secret");

        // Test with empty device ID
        assertThrows(Exception.class, () -> {
            authenticationService.authenticateDevice("", "VEHICLE_005", "device_secret_123456789");
        }, "Should throw exception for empty device ID");

        // Test with empty vehicle ID
        assertThrows(Exception.class, () -> {
            authenticationService.authenticateDevice("GPS_DEVICE_006", "", "device_secret_123456789");
        }, "Should throw exception for empty vehicle ID");

        log.info("Invalid device credentials properly rejected");
    }
}