package com.example.tollTool.integration;

import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.repository.UserRepository;
import com.example.tollTool.repository.PasswordResetTokenRepository;
import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.MockPasswordResetDelivery;
import com.example.tollTool.service.TollUserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
@TestPropertySource(properties = "app.password-reset.mock-enabled=true")
class PasswordRecoveryIntegrationTest extends BaseIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtAuthenticationService jwt;
    @Autowired MockPasswordResetDelivery delivery;
    @Autowired PasswordResetTokenRepository tokens;

    @Test
    void resetIsSingleUseAndRevokesEveryUserSession() throws Exception {
        createUser("RESET_USER", "reset@example.com", "+919876543210");
        var login = Map.of("emailOrUsername", "reset@example.com", "password", "Password1!");
        var first = login(login);
        var second = login(login);
        mvc.perform(post("/api/auth/forgot-password").param("email", "reset@example.com"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/forgot-password").param("email", "unknown@example.com"))
                .andExpect(status().isOk());
        String token = delivery.getTokenForTesting("reset@example.com");
        assertNotNull(token);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        assertTrue(tokens.findById(hash).isPresent());
        assertFalse(tokens.findById(token).isPresent());

        String admin = jwt.generateAccessToken(TollUserPrincipal.createForAdmin("MOCK_ADMIN", "admin@example.com", "Admin", "Test"));
        mvc.perform(get("/api/admin/testing/password-reset-token").param("email", "reset@example.com"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/testing/password-reset-token").param("email", "reset@example.com")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()).andExpect(content().string(token));

        var reset = Map.of("token", token, "newPassword", "NewPass2!");
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(reset))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(reset))).andExpect(status().isUnauthorized());
        for (var session : new com.fasterxml.jackson.databind.JsonNode[]{first, second}) {
            mvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + session.get("accessToken").asText()))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("refreshToken", session.get("refreshToken").asText()))))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(login))).andExpect(status().isUnauthorized());
        var newSession = login(Map.of("emailOrUsername", "reset@example.com", "password", "NewPass2!"));
        mvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + newSession.get("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void expiredTokenCannotChangePassword() throws Exception {
        createUser("EXPIRED_USER", "expired@example.com", "+919876543211");
        mvc.perform(post("/api/auth/forgot-password").param("email", "expired@example.com")).andExpect(status().isOk());
        String raw = delivery.getTokenForTesting("expired@example.com");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        var token = tokens.findById(hash).orElseThrow();
        token.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1));
        tokens.saveAndFlush(token);
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("token", raw, "newPassword", "NewPass2!"))))
                .andExpect(status().isUnauthorized());
        assertNotNull(login(Map.of("emailOrUsername", "expired@example.com", "password", "Password1!")));
    }

    @Test
    void concurrentResetTokensCannotBothSucceed() throws Exception {
        createUser("RACE_USER", "race@example.com", "+919876543212");
        mvc.perform(post("/api/auth/forgot-password").param("email", "race@example.com")).andExpect(status().isOk());
        String first = delivery.getTokenForTesting("race@example.com");
        mvc.perform(post("/api/auth/forgot-password").param("email", "race@example.com")).andExpect(status().isOk());
        String second = delivery.getTokenForTesting("race@example.com");
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(() -> resetStatus(start, first, "NewPass2!"));
            var two = pool.submit(() -> resetStatus(start, second, "OtherPass3!"));
            start.countDown();
            var results = java.util.List.of(one.get(20, java.util.concurrent.TimeUnit.SECONDS), two.get(20, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter(code -> code == 200).count());
            assertEquals(1, results.stream().filter(code -> code == 401).count());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void passwordChangeRevokesAllExistingSessions() throws Exception {
        createUser("CHANGE_USER", "change@example.com", "+919876543213");
        var request = Map.of("emailOrUsername", "change@example.com", "password", "Password1!");
        var first = login(request);
        var second = login(request);
        mvc.perform(post("/api/auth/forgot-password").param("email", "change@example.com")).andExpect(status().isOk());
        String oldResetToken = delivery.getTokenForTesting("change@example.com");
        mvc.perform(post("/api/auth/change-password")
                .header("Authorization", "Bearer " + first.get("accessToken").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("currentPassword", "Password1!", "newPassword", "NewPass2!"))))
                .andExpect(status().isOk());
        for (var session : new com.fasterxml.jackson.databind.JsonNode[]{first, second}) {
            mvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + session.get("accessToken").asText()))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("token", oldResetToken, "newPassword", "OtherPass3!"))))
                .andExpect(status().isUnauthorized());
        assertNotNull(login(Map.of("emailOrUsername", "change@example.com", "password", "NewPass2!")));
    }

    private int resetStatus(java.util.concurrent.CountDownLatch start, String token, String password) throws Exception {
        start.await();
        return mvc.perform(post("/api/auth/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("token", token, "newPassword", password))))
                .andReturn().getResponse().getStatus();
    }

    private void createUser(String id, String email, String phone) {
        users.saveAndFlush(User.builder().userId(id).email(email).phoneNumber(phone).firstName("Test").lastName("User")
                .passwordHash(encoder.encode("Password1!")).status(UserStatus.ACTIVE).build());
    }

    private com.fasterxml.jackson.databind.JsonNode login(Map<String, String> request) throws Exception {
        var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request))).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }
}
