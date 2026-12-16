package com.example.tollTool.integration;

import com.example.tollTool.dto.AuthenticationRequest;
import com.example.tollTool.dto.DeviceRegistrationRequest;
import com.example.tollTool.dto.UserRegistrationRequest;
import com.example.tollTool.entity.User;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.dto.LocationUpdateRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.repository.UserRepository;
import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.TollUserPrincipal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for authentication flows for all user types.
 * Tests complete login flows, token usage, and authentication failure scenarios.
 * Requirements: 7.1, 7.3
 */
@AutoConfigureWebMvc
@Transactional
class AuthenticationFlowIntegrationTest extends BaseIntegrationTest {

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

    @BeforeEach
    void setUpTest() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Clean up any existing test data
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Complete USER authentication flow")
    void testCompleteUserAuthenticationFlow() throws Exception {
        // 1. Register new user
        UserRegistrationRequest registrationRequest = UserRegistrationRequest.builder()
                .email("user.flow@example.com")
                .phoneNumber("+919876543210")
                .firstName("Flow")
                .lastName("User")
                .password("Password1!")
                .acceptTerms(true)
                .address("123 Test Street")
                .city("Test City")
                .state("Test State")
                .pincode("123456")
                .build();

        MvcResult registrationResult = mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registrationRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andExpect(jsonPath("$.userType").value("USER"))
                .andReturn();

        JsonNode registrationResponse = objectMapper.readTree(registrationResult.getResponse().getContentAsString());
        String registrationToken = registrationResponse.get("accessToken").asText();
        String userId = registrationResponse.get("userId").asText();

        // 2. Use token to access user endpoints
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + registrationToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("user.flow@example.com"))
                .andExpect(jsonPath("$.userType").value("USER"));

        // 3. Test user endpoint access
        mockMvc.perform(get("/api/users/{userId}/account", userId)
                .header("Authorization", "Bearer " + registrationToken))
                .andExpect(status().isOk());

        // 4. Test that user cannot access admin endpoints
        mockMvc.perform(get("/api/admin/users")
                .header("Authorization", "Bearer " + registrationToken))
                .andExpect(status().isForbidden());

        // 5. Login with same credentials
        AuthenticationRequest loginRequest = AuthenticationRequest.builder()
                .emailOrUsername("user.flow@example.com")
                .password("Password1!")
                .build();

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.userType").value("USER"))
                .andReturn();

        JsonNode loginResponse = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String loginToken = loginResponse.get("accessToken").asText();

        // 6. Verify new token works
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + loginToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("user.flow@example.com"));

        // 7. Test token validation endpoint
        mockMvc.perform(get("/api/auth/validate")
                .header("Authorization", "Bearer " + loginToken))
                .andExpect(status().isOk())
                .andExpect(content().string("Token is valid"));
    }

    @Test
    @DisplayName("Complete ADMIN authentication flow")
    void testCompleteAdminAuthenticationFlow() throws Exception {
        // 1. Create admin user directly (admins are not registered through public endpoint)
        User adminUser = User.builder()
                .userId("ADMIN_FLOW_001")
                .email("admin.flow@tollsystem.gov.in")
                .phoneNumber("+919876543211")
                .firstName("Flow")
                .lastName("Admin")
                .passwordHash(passwordEncoder.encode("adminpassword123"))
                .status(UserStatus.ACTIVE)
                .admin(true)
                .emailVerified(true)
                .phoneVerified(true)
                .build();
        userRepository.save(adminUser);

        // 2. Login as admin
        AuthenticationRequest loginRequest = AuthenticationRequest.builder()
                .emailOrUsername("admin.flow@tollsystem.gov.in")
                .password("adminpassword123")
                .build();

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.userType").value("ADMIN"))
                .andReturn();

        JsonNode loginResponse = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String adminToken = loginResponse.get("accessToken").asText();

        // 3. Test admin can access admin endpoints
        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 4. Test admin can also access user endpoints (role hierarchy)
        mockMvc.perform(get("/api/users/{userId}/account", "ADMIN_FLOW_001")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 5. Test admin profile access
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin.flow@tollsystem.gov.in"))
                .andExpect(jsonPath("$.userType").value("ADMIN"));

        // 6. Test admin-specific functionality
        mockMvc.perform(get("/api/health/status")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Complete DEVICE authentication flow")
    void testCompleteDeviceAuthenticationFlow() throws Exception {
        vehicleRepository.saveAndFlush(Vehicle.builder().vehicleId("VEHICLE_FLOW_001")
                .registrationNumber("MH12AB1234").vehicleType(VehicleType.CAR)
                .ownerId("DEVICE_OWNER").deviceId("DEVICE_FLOW_001")
                .deviceSecretHash(passwordEncoder.encode("test-device-secret-0123456789abcdef"))
                .deviceCredentialVersion("device-flow-version").build());

        // 1. Authenticate device
        MvcResult deviceAuthResult = mockMvc.perform(post("/api/auth/device")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("deviceId", "DEVICE_FLOW_001", "vehicleId", "VEHICLE_FLOW_001", "deviceSecret", "test-device-secret-0123456789abcdef"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.userType").value("DEVICE"))
                .andReturn();

        JsonNode deviceResponse = objectMapper.readTree(deviceAuthResult.getResponse().getContentAsString());
        String deviceToken = deviceResponse.get("accessToken").asText();

        // 2. Test device can access GPS endpoints
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + deviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(location("VEHICLE_FLOW_001", "DEVICE_FLOW_001"))))
                .andExpect(status().isOk());

        // 3. Test device cannot access user endpoints
        mockMvc.perform(get("/api/users/account")
                .header("Authorization", "Bearer " + deviceToken))
                .andExpect(status().isForbidden());

        // 4. Test device cannot access admin endpoints
        mockMvc.perform(get("/api/admin/users")
                .header("Authorization", "Bearer " + deviceToken))
                .andExpect(status().isForbidden());

        // 5. Test device token validation
        mockMvc.perform(get("/api/auth/validate")
                .header("Authorization", "Bearer " + deviceToken))
                .andExpect(status().isOk())
                .andExpect(content().string("Token is valid"));
    }

    @Test
    @DisplayName("Authentication failure scenarios")
    void testAuthenticationFailureScenarios() throws Exception {
        // 1. Login with non-existent user
        AuthenticationRequest invalidUserRequest = AuthenticationRequest.builder()
                .emailOrUsername("nonexistent@example.com")
                .password("password123")
                .build();

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidUserRequest)))
                .andExpect(status().isUnauthorized());

        // 2. Login with wrong password
        User testUser = User.builder()
                .userId("FAILURE_TEST_001")
                .email("failure.test@example.com")
                .phoneNumber("+919876543212")
                .firstName("Failure")
                .lastName("Test")
                .passwordHash(passwordEncoder.encode("correctpassword"))
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .phoneVerified(true)
                .build();
        userRepository.save(testUser);

        AuthenticationRequest wrongPasswordRequest = AuthenticationRequest.builder()
                .emailOrUsername("failure.test@example.com")
                .password("wrongpassword")
                .build();

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(wrongPasswordRequest)))
                .andExpect(status().isUnauthorized());

        // 3. Access protected endpoint without token
        mockMvc.perform(get("/api/auth/profile"))
                .andExpect(status().isUnauthorized());

        // 4. Access protected endpoint with invalid token
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer invalid.token.here"))
                .andExpect(status().isUnauthorized());

        // 5. Access protected endpoint with malformed Authorization header
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "InvalidFormat token"))
                .andExpect(status().isUnauthorized());

        // 6. Device authentication with invalid secret
        mockMvc.perform(post("/api/auth/device")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("deviceId", "DEVICE_INVALID", "vehicleId", "VEHICLE_INVALID", "deviceSecret", "short"))))
                .andExpect(status().isBadRequest());

        // 7. Device authentication with missing parameters
        mockMvc.perform(post("/api/auth/device")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"deviceId\":\"DEVICE_MISSING\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Token expiration and refresh scenarios")
    void testTokenExpirationAndRefreshScenarios() throws Exception {
        // 1. Create user and get tokens
        User testUser = User.builder()
                .userId("REFRESH_TEST_001")
                .email("refresh.test@example.com")
                .phoneNumber("+919876543213")
                .firstName("Refresh")
                .lastName("Test")
                .passwordHash(passwordEncoder.encode("password123"))
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .phoneVerified(true)
                .build();
        userRepository.save(testUser);

        AuthenticationRequest loginRequest = AuthenticationRequest.builder()
                .emailOrUsername("refresh.test@example.com")
                .password("password123")
                .build();

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode loginResponse = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginResponse.get("accessToken").asText();
        String refreshToken = loginResponse.get("refreshToken").asText();

        // 2. Verify access token works
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("refreshToken", accessToken))))
                .andExpect(status().isUnauthorized());

        // 3. Test token refresh
        MvcResult refreshedSession = mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists()).andReturn();

        // 4. Test refresh with invalid token
        mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("refreshToken", "invalid.refresh.token"))))
                .andExpect(status().isUnauthorized());

        MvcResult anotherLogin = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk()).andReturn();
        String otherAccess = objectMapper.readTree(anotherLogin.getResponse().getContentAsString()).get("accessToken").asText();
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
        String refreshedAccess = objectMapper.readTree(refreshedSession.getResponse().getContentAsString()).get("accessToken").asText();
        mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + refreshedAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + otherAccess))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Cross-user type token validation")
    void testCrossUserTypeTokenValidation() throws Exception {
        userRepository.saveAndFlush(User.builder().userId("CROSS_USER_001").email("cross.user@example.com")
                .phoneNumber("+919876543210").firstName("Cross").lastName("User").build());
        vehicleRepository.saveAndFlush(Vehicle.builder().vehicleId("CROSS_VEHICLE_001")
                .registrationNumber("MH12AB1235").vehicleType(VehicleType.CAR)
                .ownerId("CROSS_USER_001").deviceId("CROSS_DEVICE_001")
                .deviceSecretHash(passwordEncoder.encode("test-device-secret-0123456789abcdef"))
                .deviceCredentialVersion("cross-device-version").build());
        // Create tokens for different user types
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("CROSS_USER_001")
                .email("cross.user@example.com")
                .firstName("Cross")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
                "CROSS_ADMIN_001",
                "cross.admin@tollsystem.gov.in",
                "Cross",
                "Admin"
        );

        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice(
                "CROSS_DEVICE_001",
                "CROSS_VEHICLE_001"
        );

        devicePrincipal.setDeviceCredentialVersion("cross-device-version");
        String userToken = jwtAuthenticationService.generateAccessToken(userPrincipal);
        String adminToken = jwtAuthenticationService.generateAccessToken(adminPrincipal);
        String deviceToken = jwtAuthenticationService.generateAccessToken(devicePrincipal);

        // Test that each token type can only access appropriate endpoints
        
        // User token tests
        mockMvc.perform(get("/api/users/CROSS_USER_001/account")
                .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // Admin token tests
        mockMvc.perform(get("/api/admin/vehicles/active")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/CROSS_USER_001/account")
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Device token tests
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + deviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(location("CROSS_VEHICLE_001", "CROSS_DEVICE_001"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/CROSS_USER_001/account")
                .header("Authorization", "Bearer " + deviceToken))
                .andExpect(status().isForbidden());
    }
    private LocationUpdateRequest location(String vehicleId, String deviceId) {
        return LocationUpdateRequest.builder().vehicleId(vehicleId).deviceId(deviceId)
                .latitude(new BigDecimal("28.6139")).longitude(new BigDecimal("77.2090"))
                .accuracy(new BigDecimal("5.0")).speed(new BigDecimal("30.0"))
                .satellites(8).timestamp(LocalDateTime.now().minusMinutes(1)).build();
    }

}
