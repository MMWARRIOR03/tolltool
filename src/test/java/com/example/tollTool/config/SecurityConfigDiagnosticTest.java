package com.example.tollTool.config;

import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.TollUserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Diagnostic test for Spring Security configuration to identify
 * role mapping and endpoint access issues.
 */
@SpringBootTest
@AutoConfigureWebMvc
@ActiveProfiles("test")
class SecurityConfigDiagnosticTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtAuthenticationService jwtAuthenticationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void nonPublicActuatorEndpointRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void regularUserCannotAccessNonPublicActuatorEndpoint() throws Exception {
        mockMvc.perform(get("/actuator/info")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanAccessActuatorInfo() throws Exception {
        mockMvc.perform(get("/actuator/info")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Diagnose Public Endpoint Access")
    void diagnosePublicEndpointAccess() throws Exception {
        System.out.println("=== DIAGNOSING PUBLIC ENDPOINT ACCESS ===");
        
        // Test public auth endpoints
        System.out.println("Testing public auth endpoints...");
        
        mockMvc.perform(get("/api/auth/login"))
                .andExpect(status().isMethodNotAllowed()) // GET not allowed, should be POST
                .andDo(result -> System.out.println("/api/auth/login (GET): " + result.getResponse().getStatus()));

        mockMvc.perform(post("/api/auth/login"))
                .andExpect(status().isBadRequest()) // Missing credentials
                .andDo(result -> System.out.println("/api/auth/login (POST): " + result.getResponse().getStatus()));

        mockMvc.perform(post("/api/auth/register"))
                .andExpect(status().isBadRequest()) // Missing registration data
                .andDo(result -> System.out.println("/api/auth/register (POST): " + result.getResponse().getStatus()));

        mockMvc.perform(post("/api/auth/device").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()) // Missing device credentials
                .andDo(result -> System.out.println("/api/auth/device (POST): " + result.getResponse().getStatus()));

        // Test health endpoints
        System.out.println("Testing health endpoints...");
        
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andDo(result -> System.out.println("/actuator/health: " + result.getResponse().getStatus()));

        // Test if test endpoints are accessible
        mockMvc.perform(get("/api/test/ping"))
                .andDo(result -> System.out.println("/api/test/ping: " + result.getResponse().getStatus()));
    }

    @Test
    @DisplayName("Diagnose USER Role Access")
    void diagnoseUserRoleAccess() throws Exception {
        System.out.println("\n=== DIAGNOSING USER ROLE ACCESS ===");
        
        // Create USER token
        TollUserPrincipal userPrincipal = TollUserPrincipal.builder()
                .userId("USER_TEST")
                .email("user@example.com")
                .firstName("Test")
                .lastName("User")
                .userType("USER")
                .fullyVerified(true)
                .authorities(List.of("ROLE_USER"))
                .build();

        String userToken = jwtAuthenticationService.generateAccessToken(userPrincipal);
        System.out.println("Generated USER token: " + userToken.substring(0, 50) + "...");

        // Test user endpoints (should be accessible)
        System.out.println("Testing user endpoints with USER role...");
        
        mockMvc.perform(get("/api/users/profile")
                .header("Authorization", "Bearer " + userToken))
                .andDo(result -> {
                    System.out.println("/api/users/profile with USER token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() == 403) {
                        System.out.println("  ERROR: USER role cannot access /api/users/profile - this should be allowed!");
                    }
                });

        // Test admin endpoints (should be forbidden)
        System.out.println("Testing admin endpoints with USER role...");
        
        mockMvc.perform(get("/api/admin/dashboard")
                .header("Authorization", "Bearer " + userToken))
                .andDo(result -> {
                    System.out.println("/api/admin/dashboard with USER token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: USER role can access admin endpoint - this should be forbidden!");
                    }
                });

        // Test GPS endpoints (should be forbidden for USER)
        System.out.println("Testing GPS endpoints with USER role...");
        
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + userToken)
                .contentType("application/json")
                .content("{}"))
                .andDo(result -> {
                    System.out.println("/api/gps/location with USER token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: USER role can access GPS endpoint - this should be forbidden!");
                    }
                });

        // Test toll endpoints (should be accessible)
        mockMvc.perform(get("/api/toll/calculate")
                .header("Authorization", "Bearer " + userToken))
                .andDo(result -> {
                    System.out.println("/api/toll/calculate with USER token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() == 403) {
                        System.out.println("  ERROR: USER role cannot access toll endpoint - this should be allowed!");
                    }
                });
    }

    @Test
    @DisplayName("Diagnose ADMIN Role Access")
    void diagnoseAdminRoleAccess() throws Exception {
        System.out.println("\n=== DIAGNOSING ADMIN ROLE ACCESS ===");
        
        // Create ADMIN token
        TollUserPrincipal adminPrincipal = TollUserPrincipal.createForAdmin(
                "ADMIN_TEST", 
                "admin@tollsystem.gov.in", 
                "Test", 
                "Admin"
        );

        String adminToken = jwtAuthenticationService.generateAccessToken(adminPrincipal);
        System.out.println("Generated ADMIN token: " + adminToken.substring(0, 50) + "...");

        // Test admin endpoints (should be accessible)
        System.out.println("Testing admin endpoints with ADMIN role...");
        
        mockMvc.perform(get("/api/admin/dashboard")
                .header("Authorization", "Bearer " + adminToken))
                .andDo(result -> {
                    System.out.println("/api/admin/dashboard with ADMIN token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() == 403) {
                        System.out.println("  ERROR: ADMIN role cannot access admin endpoint - this should be allowed!");
                    }
                });

        // Test user endpoints (should be accessible - admin has user role too)
        System.out.println("Testing user endpoints with ADMIN role...");
        
        mockMvc.perform(get("/api/users/profile")
                .header("Authorization", "Bearer " + adminToken))
                .andDo(result -> {
                    System.out.println("/api/users/profile with ADMIN token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() == 403) {
                        System.out.println("  ERROR: ADMIN role cannot access user endpoint - this should be allowed!");
                    }
                });

        // Test GPS endpoints (should be accessible - admin can access GPS)
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + adminToken)
                .contentType("application/json")
                .content("{}"))
                .andDo(result -> {
                    System.out.println("/api/gps/location with ADMIN token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() == 403) {
                        System.out.println("  ERROR: ADMIN role cannot access GPS endpoint - this should be allowed!");
                    }
                });
    }

    @Test
    @DisplayName("Diagnose DEVICE Role Access")
    void diagnoseDeviceRoleAccess() throws Exception {
        System.out.println("\n=== DIAGNOSING DEVICE ROLE ACCESS ===");
        
        // Create DEVICE token
        TollUserPrincipal devicePrincipal = TollUserPrincipal.createForDevice(
                "DEVICE_TEST", 
                "VEHICLE_TEST123"
        );

        String deviceToken = jwtAuthenticationService.generateAccessToken(devicePrincipal);
        System.out.println("Generated DEVICE token: " + deviceToken.substring(0, 50) + "...");

        // Test GPS endpoints (should be accessible)
        System.out.println("Testing GPS endpoints with DEVICE role...");
        
        mockMvc.perform(post("/api/gps/location")
                .header("Authorization", "Bearer " + deviceToken)
                .contentType("application/json")
                .content("{}"))
                .andDo(result -> {
                    System.out.println("/api/gps/location with DEVICE token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() == 403) {
                        System.out.println("  ERROR: DEVICE role cannot access GPS endpoint - this should be allowed!");
                    }
                });

        // Test user endpoints (should be forbidden)
        System.out.println("Testing user endpoints with DEVICE role...");
        
        mockMvc.perform(get("/api/users/profile")
                .header("Authorization", "Bearer " + deviceToken))
                .andDo(result -> {
                    System.out.println("/api/users/profile with DEVICE token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: DEVICE role can access user endpoint - this should be forbidden!");
                    }
                });

        // Test admin endpoints (should be forbidden)
        System.out.println("Testing admin endpoints with DEVICE role...");
        
        mockMvc.perform(get("/api/admin/dashboard")
                .header("Authorization", "Bearer " + deviceToken))
                .andDo(result -> {
                    System.out.println("/api/admin/dashboard with DEVICE token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: DEVICE role can access admin endpoint - this should be forbidden!");
                    }
                });
    }

    @Test
    @DisplayName("Diagnose Authentication Without Token")
    void diagnoseAuthenticationWithoutToken() throws Exception {
        System.out.println("\n=== DIAGNOSING AUTHENTICATION WITHOUT TOKEN ===");
        
        // Test protected endpoints without token (should return 401 or 403)
        System.out.println("Testing protected endpoints without authentication...");
        
        mockMvc.perform(get("/api/users/profile"))
                .andDo(result -> {
                    System.out.println("/api/users/profile without token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 401 && result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: Protected endpoint accessible without authentication!");
                    }
                });

        mockMvc.perform(get("/api/admin/dashboard"))
                .andDo(result -> {
                    System.out.println("/api/admin/dashboard without token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 401 && result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: Admin endpoint accessible without authentication!");
                    }
                });

        mockMvc.perform(post("/api/gps/location")
                .contentType("application/json")
                .content("{}"))
                .andDo(result -> {
                    System.out.println("/api/gps/location without token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 401 && result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: GPS endpoint accessible without authentication!");
                    }
                });
    }

    @Test
    @DisplayName("Diagnose Invalid Token Handling")
    void diagnoseInvalidTokenHandling() throws Exception {
        System.out.println("\n=== DIAGNOSING INVALID TOKEN HANDLING ===");
        
        // Test with malformed token
        System.out.println("Testing with malformed token...");
        
        mockMvc.perform(get("/api/users/profile")
                .header("Authorization", "Bearer invalid.token.here"))
                .andDo(result -> {
                    System.out.println("/api/users/profile with invalid token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 401 && result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: Endpoint accessible with invalid token!");
                    }
                });

        // Test with expired token (create one manually)
        System.out.println("Testing with expired token...");
        
        // Create an expired token by using a past expiration time
        String expiredToken = "eyJhbGciOiJIUzM4NCJ9.eyJzdWIiOiJFWFBJUkVEX1VTRVIiLCJhdXRob3JpdGllcyI6WyJST0xFX1VTRVIiXSwiaXNzIjoidG9sbC1zeXN0ZW0tdGVzdCIsImlhdCI6MTY3NzAzODU3NSwiZXhwIjoxNjc3MDM4NTc1fQ.invalid";
        
        mockMvc.perform(get("/api/users/profile")
                .header("Authorization", "Bearer " + expiredToken))
                .andDo(result -> {
                    System.out.println("/api/users/profile with expired token: " + result.getResponse().getStatus());
                    if (result.getResponse().getStatus() != 401 && result.getResponse().getStatus() != 403) {
                        System.out.println("  ERROR: Endpoint accessible with expired token!");
                    }
                });
    }

    @Test
    @DisplayName("Diagnose CORS Configuration")
    void diagnoseCorsConfiguration() throws Exception {
        System.out.println("\n=== DIAGNOSING CORS CONFIGURATION ===");
        
        // Test CORS preflight request
        System.out.println("Testing CORS preflight request...");
        
        mockMvc.perform(options("/api/users/profile")
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "Authorization"))
                .andDo(result -> {
                    System.out.println("CORS preflight response status: " + result.getResponse().getStatus());
                    System.out.println("Access-Control-Allow-Origin: " + result.getResponse().getHeader("Access-Control-Allow-Origin"));
                    System.out.println("Access-Control-Allow-Methods: " + result.getResponse().getHeader("Access-Control-Allow-Methods"));
                    System.out.println("Access-Control-Allow-Headers: " + result.getResponse().getHeader("Access-Control-Allow-Headers"));
                });

        // Test actual CORS request
        System.out.println("Testing actual CORS request...");
        
        mockMvc.perform(get("/actuator/health")
                .header("Origin", "http://localhost:3000"))
                .andDo(result -> {
                    System.out.println("CORS actual request status: " + result.getResponse().getStatus());
                    System.out.println("Access-Control-Allow-Origin: " + result.getResponse().getHeader("Access-Control-Allow-Origin"));
                });
    }
}
