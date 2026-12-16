package com.example.tollTool.service;

import com.example.tollTool.entity.PasswordResetToken;
import com.example.tollTool.repository.PasswordResetTokenRepository;
import com.example.tollTool.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class PasswordRecoveryService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordResetDelivery delivery;
    private final PasswordEncoder encoder;
    private final SessionRevocationService sessions;
    private final jakarta.persistence.EntityManager entityManager;

    public boolean isEnabled() { return delivery.isEnabled(); }

    @Transactional
    public void request(String email) {
        if (!delivery.isEnabled()) throw new IllegalStateException("Password recovery delivery is disabled");
        users.findByEmail(email).ifPresent(user -> {
            // Serialize token issuance with password changes and resets for this user.
            var locked = users.findByIdForUpdate(user.getUserId())
                    .orElseThrow(() -> new BadCredentialsException("Account is unavailable"));
            entityManager.refresh(locked);
            if (!email.equals(locked.getEmail())) return;
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            tokens.save(new PasswordResetToken(hash(token), user.getUserId(), now().plusMinutes(15), null));
            delivery.deliver(email, token);
        });
    }

    @Transactional
    public void reset(String rawToken, String password) {
        if (!delivery.isEnabled()) throw new IllegalStateException("Password recovery delivery is disabled");
        String tokenHash = hash(rawToken);
        String userId = tokens.findUserIdByHash(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired reset token"));
        var user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired reset token"));
        PasswordResetToken token = tokens.findByHashForUpdate(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired reset token"));
        LocalDateTime now = now();
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(now)) {
            throw new BadCredentialsException("Invalid or expired reset token");
        }
        user.setPasswordHash(encoder.encode(password));
        users.save(user);
        tokens.invalidateForUser(user.getUserId(), now);
        sessions.revokeAllUserSessions(user.getUserId());
    }

    private static LocalDateTime now() { return LocalDateTime.now(ZoneOffset.UTC); }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
