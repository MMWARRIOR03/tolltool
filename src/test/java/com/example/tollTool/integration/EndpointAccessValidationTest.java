package com.example.tollTool.integration;

import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.UserRepository;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.TollUserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests endpoint access validation for role-based access control.
 * Verifies that each endpoint enforces proper role requirements.
 * Requirements: 7.2
 */
@AutoConfigureWebMvc
@Transactional
class EndpointAccessValidationTest extends BaseIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtAuthenticationService jwtAuthenticationService;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;
    private String userToken;
    private String adminToken;
    private String deviceToken;

    @Test
    void gpsHistoryRequiresVehicleOwnershipForUsers() throws Exception {
        vehicleRepository.saveAndFlush(Vehicle.builder().vehicleId("ACCESS_OWNER_VEHICLE")
                .registrationNumber("MH12AB1241").vehicleType(VehicleType.CAR)
                .ownerId("ACCESS_TEST_USER").build());
        var otherUser = TollUserPrincipal.builder().userId("OTHER_USER").email("other@example.com")
                .userType("USER").authorities(List.of("ROLE_USER")).build();
        String otherToken = jwtAuthenticationService.generateAccessToken(otherUser);

        mockMvc.perform(get("/api/gps/location/history/ACCESS_OWNER_VEHICLE")
                .header("Authorization", "Bearer " + userToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/gps/location/history/ACCESS_OWNER_VEHICLE")
                .header("Authorization", "Bearer " + otherToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/gps/location/history/ACCESS_OWNER_VEHICLE")
                .header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
    }

    @Test
    void accountAndTopUpRequireTheAccountOwnerOrAnAdministrator() throws Exception {
        var otherUser = TollUserPrincipal.builder().userId("OTHER_USER").email("other@example.com")
                .userType("USER").authorities(List.of("ROLE_USER")).build();
        String otherToken = jwtAuthenticationService.generateAccessToken(otherUser);
        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account")
                .header("Authorization", "Bearer " + otherToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/balance")
                .header("Authorization", "Bearer " + otherToken)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/users/ACCESS_TEST_USER/balance/top-up")
                .header("Authorization", "Bearer " + otherToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":10,\"paymentMethod\":\"UPI\",\"upiId\":\"test@example.com\",\"idempotencyKey\":\"access-test\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/users/ACCESS_TEST_USER/balance/top-up")
                .header("Authorization", "Bearer " + userToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":10,\"paymentMethod\":\"UPI\",\"upiId\":\"test@example.com\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account")
                .header("Authorization", "Bearer " + userToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account")
                .header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
    }

    @BeforeEach
    void setUpTest() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Clean up any existing test data
        userRepository.deleteAll();

        userRepository.saveAndFlush(User.builder().userId("ACCESS_TEST_USER").email("access.user@example.com")
                .phoneNumber("+919876543219").firstName("Access").lastName("User").build());
        // Create tokens for different user types
        setupTestTokens();
    }

    private void setupTestTokens() {
        // Create USER token
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("ACCESS_TEST_USER")
                .email("access.user@example.com")
                .firstName("Access")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();
        userToken = jwtAuthenticationService.generateAccessToken(userPrincipal);

        // Create ADMIN token
        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
                "ACCESS_TEST_ADMIN",
                "access.admin@tollsystem.gov.in",
                "Access",
                "Admin"
        );
        adminToken = jwtAuthenticationService.generateAccessToken(adminPrincipal);

        // Create DEVICE token
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice(
                "ACCESS_TEST_DEVICE",
                "ACCESS_TEST_VEHICLE"
        );
        deviceToken = jwtAuthenticationService.generateAccessToken(devicePrincipal);
    }

    @Test
    @DisplayName("Public endpoints should be accessible without authentication")
    void testPublicEndpointsAccess() throws Exception {
        // Authentication endpoints
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"emailOrUsername\":\"test@example.com\",\"password\":\"password\"}"))
                .andExpect(status().isUnauthorized()); // Expected since user doesn't exist, but not 403

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"test@example.com\",\"password\":\"Password1!\",\"acceptTerms\":true,\"firstName\":\"Test\",\"lastName\":\"User\",\"phoneNumber\":\"+919876543210\",\"address\":\"Test Address\",\"city\":\"Test City\",\"state\":\"Test State\",\"pincode\":\"123456\"}"))
                .andExpect(status().isOk());

        // Health endpoints
        mockMvc.perform(get("/api/health/ping"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({
            "/api/users/ACCESS_TEST_USER/account, GET, USER, 200",
            "/api/users/ACCESS_TEST_USER/account, GET, ADMIN, 200",
            "/api/users/ACCESS_TEST_USER/account, GET, DEVICE, 403",
            "/api/auth/profile, GET, USER, 200",
            "/api/auth/profile, GET, ADMIN, 200",
            "/api/auth/profile, GET, DEVICE, 200",
            "/api/auth/validate, GET, USER, 200",
            "/api/auth/validate, GET, ADMIN, 200",
            "/api/auth/validate, GET, DEVICE, 200"
    })
    @DisplayName("User endpoints access control")
    void testUserEndpointsAccess(String endpoint, String method, String userType, int expectedStatus) throws Exception {
        String token = getTokenForUserType(userType);
        
        switch (method) {
            case "GET":
                mockMvc.perform(get(endpoint)
                        .header("Authorization", "Bearer " + token))
                        .andExpect(status().is(expectedStatus));
                break;
            case "POST":
                mockMvc.perform(post(endpoint)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                        .andExpect(status().is(expectedStatus));
                break;
        }
    }

    @ParameterizedTest
    @CsvSource({
            "/api/admin/vehicles/active, GET, USER, 403",
            "/api/admin/vehicles/active, GET, ADMIN, 200",
            "/api/admin/vehicles/active, GET, DEVICE, 403",
            "/api/admin/vehicles/register, POST, USER, 403",
            "/api/admin/vehicles/register, POST, ADMIN, 400", // 400 because missing required data, but access allowed
            "/api/admin/vehicles/register, POST, DEVICE, 403",
            "/api/admin/vehicles/eligible, GET, USER, 403",
            "/api/admin/vehicles/eligible, GET, ADMIN, 200",
            "/api/admin/vehicles/eligible, GET, DEVICE, 403"
    })
    @DisplayName("Admin endpoints access control")
    void testAdminEndpointsAccess(String endpoint, String method, String userType, int expectedStatus) throws Exception {
        String token = getTokenForUserType(userType);
        
        switch (method) {
            case "GET":
                mockMvc.perform(get(endpoint)
                        .header("Authorization", "Bearer " + token))
                        .andExpect(status().is(expectedStatus));
                break;
            case "POST":
                mockMvc.perform(post(endpoint)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                        .andExpect(status().is(expectedStatus));
                break;
        }
    }

    @ParameterizedTest
    @CsvSource({
            "/api/gps/location, POST, USER, 403",
            "/api/gps/location, POST, ADMIN, 400", // Admin can access GPS endpoints
            "/api/gps/location, POST, DEVICE, 400",
            "/api/gps/location/batch, POST, USER, 403",
            "/api/gps/location/batch, POST, ADMIN, 400", // 400 because missing required data, but access allowed
            "/api/gps/location/batch, POST, DEVICE, 400" // 400 because missing required data, but access allowed
    })
    @DisplayName("GPS endpoints access control")
    void testGpsEndpointsAccess(String endpoint, String method, String userType, int expectedStatus) throws Exception {
        String token = getTokenForUserType(userType);
        
        String gpsLocationData = """
            {
                "latitude": 28.6139,
                "longitude": 77.2090,
                "timestamp": "2024-01-01T10:00:00Z",
                "vehicleId": "TEST_VEHICLE_001"
            }
            """;
        
        switch (method) {
            case "POST":
                mockMvc.perform(post(endpoint)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(gpsLocationData))
                        .andExpect(status().is(expectedStatus));
                break;
        }
    }

    @Test
    @DisplayName("Test access without authentication token")
    void testAccessWithoutAuthentication() throws Exception {
        // Protected endpoints should return 401 without token
        mockMvc.perform(get("/api/auth/profile"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/vehicles/active"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/gps/location")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\": 28.6139, \"longitude\": 77.2090}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Test access with invalid authentication token")
    void testAccessWithInvalidAuthentication() throws Exception {
        String invalidToken = "invalid.jwt.token";

        // All protected endpoints should return 401 with invalid token
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + invalidToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account")
                .header("Authorization", "Bearer " + invalidToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + invalidToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + invalidToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\": 28.6139, \"longitude\": 77.2090}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Test access with malformed Authorization header")
    void testAccessWithMalformedAuthHeader() throws Exception {
        // Test various malformed Authorization headers
        String[] malformedHeaders = {
                "InvalidFormat token",
                "Bearer",
                "Bearer ",
                "Basic " + userToken,
                "Token " + userToken
        };

        for (String header : malformedHeaders) {
            mockMvc.perform(get("/api/auth/profile")
                    .header("Authorization", header))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    @DisplayName("Test role hierarchy - Admin should access user endpoints")
    void testRoleHierarchy() throws Exception {
        // Admin should be able to access user endpoints
        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Admin should be able to access admin endpoints
        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Admin should be able to access GPS endpoints
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\": 28.6139, \"longitude\": 77.2090, \"timestamp\": \"2024-01-01T10:00:00Z\", \"vehicleId\": \"TEST_VEHICLE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Test cross-role access restrictions")
    void testCrossRoleAccessRestrictions() throws Exception {
        // USER cannot access admin endpoints
        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // USER cannot access GPS endpoints
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\": 28.6139, \"longitude\": 77.2090}"))
                .andExpect(status().isForbidden());

        // DEVICE cannot access user endpoints
        mockMvc.perform(get("/api/users/ACCESS_TEST_USER/account")
                .header("Authorization", "Bearer " + deviceToken))
                .andExpect(status().isForbidden());

        // DEVICE cannot access admin endpoints
        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + deviceToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Test endpoint access with expired token")
    void testAccessWithExpiredToken() throws Exception {
        // Create a token with very short expiration (this would need to be mocked in real scenario)
        // For now, we'll test with an obviously invalid token structure
        String expiredToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c";

        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Test consistent security policy application across similar endpoints")
    void testConsistentSecurityPolicyApplication() throws Exception {
        // Test that similar endpoints have consistent security policies
        
        // All user-specific endpoints should require USER or ADMIN role
        String[] userEndpoints = {
                "/api/users/ACCESS_TEST_USER/account"
        };

        for (String endpoint : userEndpoints) {
            // Should work with USER token
            mockMvc.perform(get(endpoint)
                    .header("Authorization", "Bearer " + userToken))
                    .andExpect(status().isOk());

            // Should work with ADMIN token
            mockMvc.perform(get(endpoint)
                    .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());

            // Should NOT work with DEVICE token
            mockMvc.perform(get(endpoint)
                    .header("Authorization", "Bearer " + deviceToken))
                    .andExpect(status().isForbidden());
        }

        // All admin endpoints should require ADMIN role only
        String[] adminEndpoints = {
                "/api/admin/vehicles/active",
                "/api/admin/vehicles/eligible"
        };

        for (String endpoint : adminEndpoints) {
            // Should NOT work with USER token
            mockMvc.perform(get(endpoint)
                    .header("Authorization", "Bearer " + userToken))
                    .andExpect(status().isForbidden());

            // Should work with ADMIN token
            mockMvc.perform(get(endpoint)
                    .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());

            // Should NOT work with DEVICE token
            mockMvc.perform(get(endpoint)
                    .header("Authorization", "Bearer " + deviceToken))
                    .andExpect(status().isForbidden());
        }
    }

    private String getTokenForUserType(String userType) {
        return switch (userType) {
            case "USER" -> userToken;
            case "ADMIN" -> adminToken;
            case "DEVICE" -> deviceToken;
            default -> throw new IllegalArgumentException("Unknown user type: " + userType);
        };
    }
}
