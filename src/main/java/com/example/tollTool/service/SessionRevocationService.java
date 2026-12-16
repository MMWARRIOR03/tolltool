package com.example.tollTool.service;

import com.example.tollTool.entity.RevokedSession;
import com.example.tollTool.repository.RevokedSessionRepository;
import com.example.tollTool.repository.UserSessionEpochRepository;
import com.example.tollTool.entity.UserSessionEpoch;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SessionRevocationService {
    private final RevokedSessionRepository revokedSessions;
    private final UserSessionEpochRepository epochs;

    public boolean isRevoked(UUID sessionId) {
        return sessionId == null || revokedSessions.existsById(sessionId);
    }

    public boolean isRevoked(TollUserPrincipal principal) {
        if (principal == null || isRevoked(principal.getSessionId())) return true;
        if ("DEVICE".equals(principal.getUserType())) return false;
        UUID current = currentEpoch(principal.getUserId());
        return !java.util.Objects.equals(current, principal.getUserSessionEpoch());
    }

    public UUID currentEpoch(String userId) {
        return epochs.findById(userId).map(UserSessionEpoch::getEpoch).orElse(null);
    }

    @Transactional
    public void revokeAllUserSessions(String userId) {
        epochs.save(new UserSessionEpoch(userId, UUID.randomUUID()));
    }

    @Transactional
    public void revoke(UUID sessionId) {
        if (sessionId == null) throw new IllegalArgumentException("Session ID is required");
        if (!revokedSessions.existsById(sessionId)) {
            revokedSessions.save(new RevokedSession(sessionId, LocalDateTime.now()));
        }
    }
}
