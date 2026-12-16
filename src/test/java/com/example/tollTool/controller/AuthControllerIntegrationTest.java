package com.example.tollTool.controller;

import com.example.tollTool.dto.AuthenticationRequest;
import com.example.tollTool.dto.UserRegistrationRequest;
import com.example.tollTool.entity.User;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for AuthController.
 * Tests authentication endpoints with real Spring Security configuration.
 */
@SpringBootTest
@AutoConfigureWebMvc
@ActiveProfiles("test")
@Transactional
class AuthControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        // Clean up any existing test data
        userRepository.deleteAll();
    }

    @Test
    void testRegisterUser() throws Exception {
        // Given
        UserRegistrationRequest request = UserRegistrationRequest.builder()
                .email("test@example.com")
                .phoneNumber("+919876543210")
                .firstName("Test")
                .lastName("User")
                .password("Password1!")
                .acceptTerms(true)
                .address("123 Test Street")
                .city("Test City")
                .state("Test State")
                .pincode("123456")
                .build();

        // When & Then
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andExpect(jsonPath("$.email").value("test@example.com"))
                .andExpect(jsonPath("$.firstName").value("Test"))
                .andExpect(jsonPath("$.lastName").value("User"))
                .andExpect(jsonPath("$.userType").value("USER"));
    }

    @Test
    void publicRegistrationCannotClaimAdminFromEmailDomain() throws Exception {
        var request = java.util.Map.of("email", "attacker@tollsystem.gov.in", "phoneNumber", "+919876543212",
                "firstName", "Test", "lastName", "User", "password", "Password1!", "acceptTerms", true,
                "admin", true);
        var result = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userType").value("USER"))
                .andReturn();
        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
        mockMvc.perform(get("/api/admin/vehicles/active").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void unfinishedPasswordResetEndpointsDoNotClaimSuccess() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password").param("email", "any@example.com"))
                .andExpect(status().isNotImplemented());
        mockMvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("token", "unused", "newPassword", "Password1!"))))
                .andExpect(status().isNotImplemented());
    }

    @Test
    void testLoginUser() throws Exception {
        // Given - Create a test user
        User testUser = User.builder()
                .userId("TEST_USER_001")
                .email("test@example.com")
                .phoneNumber("+919876543210")
                .firstName("Test")
                .lastName("User")
                .passwordHash(passwordEncoder.encode("password123"))
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .phoneVerified(true)
                .build();
        userRepository.save(testUser);

        AuthenticationRequest request = AuthenticationRequest.builder()
                .emailOrUsername("test@example.com")
                .password("password123")
                .build();

        // When & Then
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andExpect(jsonPath("$.email").value("test@example.com"))
                .andExpect(jsonPath("$.userId").value("TEST_USER_001"));
    }

    @Test
    void testLoginWithInvalidCredentials() throws Exception {
        // Given
        AuthenticationRequest request = AuthenticationRequest.builder()
                .emailOrUsername("nonexistent@example.com")
                .password("wrongpassword")
                .build();

        // When & Then
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testAccessProtectedEndpointWithoutToken() throws Exception {
        // When & Then
        mockMvc.perform(get("/api/auth/profile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testAccessProtectedEndpointWithValidToken() throws Exception {
        // Given - Create and login a user to get token
        User testUser = User.builder()
                .userId("TEST_USER_002")
                .email("test2@example.com")
                .phoneNumber("+919876543211")
                .firstName("Test2")
                .lastName("User2")
                .passwordHash(passwordEncoder.encode("password123"))
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .phoneVerified(true)
                .build();
        userRepository.save(testUser);

        AuthenticationRequest loginRequest = AuthenticationRequest.builder()
                .emailOrUsername("test2@example.com")
                .password("password123")
                .build();

        String loginResponse = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Extract token from response
        String accessToken = objectMapper.readTree(loginResponse).get("accessToken").asText();

        // When & Then - Access protected endpoint with token
        mockMvc.perform(get("/api/auth/profile")
                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("TEST_USER_002"))
                .andExpect(jsonPath("$.email").value("test2@example.com"));
    }

    @Test
    void testValidateToken() throws Exception {
        // Given - Create and login a user to get token
        User testUser = User.builder()
                .userId("TEST_USER_003")
                .email("test3@example.com")
                .phoneNumber("+919876543212")
                .firstName("Test3")
                .lastName("User3")
                .passwordHash(passwordEncoder.encode("password123"))
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .phoneVerified(true)
                .build();
        userRepository.save(testUser);

        AuthenticationRequest loginRequest = AuthenticationRequest.builder()
                .emailOrUsername("test3@example.com")
                .password("password123")
                .build();

        String loginResponse = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String accessToken = objectMapper.readTree(loginResponse).get("accessToken").asText();

        // When & Then - Validate token
        mockMvc.perform(get("/api/auth/validate")
                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(content().string("Token is valid"));
    }

    @Test
    void testRegisterWithDuplicateEmail() throws Exception {
        // Given - Create existing user
        User existingUser = User.builder()
                .userId("EXISTING_USER")
                .email("existing@example.com")
                .phoneNumber("+919876543213")
                .firstName("Existing")
                .lastName("User")
                .passwordHash(passwordEncoder.encode("password123"))
                .status(UserStatus.ACTIVE)
                .build();
        userRepository.save(existingUser);

        UserRegistrationRequest request = UserRegistrationRequest.builder()
                .email("existing@example.com") // Same email
                .phoneNumber("+919876543214")
                .firstName("New")
                .lastName("User")
                .password("password123")
                .address("123 Test Street")
                .city("Test City")
                .state("Test State")
                .pincode("123456")
                .build();

        // When & Then
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testDeviceAuthentication() throws Exception {
        vehicleRepository.saveAndFlush(Vehicle.builder().vehicleId("VEHICLE_001").registrationNumber("MH12AB1291")
                .ownerId("OWNER").vehicleType(VehicleType.CAR).deviceId("DEVICE_001")
                .deviceSecretHash(passwordEncoder.encode("test-device-secret-0123456789abcdef"))
                .deviceCredentialVersion("credential-version").build());
        // When & Then
        mockMvc.perform(post("/api/auth/device")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("deviceId", "DEVICE_001", "vehicleId", "VEHICLE_001", "deviceSecret", "test-device-secret-0123456789abcdef"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.userType").value("DEVICE"));
    }

    @Test
    void testDeviceAuthenticationWithInvalidSecret() throws Exception {
        // When & Then
        mockMvc.perform(post("/api/auth/device")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("deviceId", "DEVICE_001", "vehicleId", "VEHICLE_001", "deviceSecret", "short"))))
                .andExpect(status().isBadRequest());
    }
}
