package com.example.tollTool.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "revoked_sessions")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class RevokedSession {
    @Id
    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "revoked_at", nullable = false)
    private LocalDateTime revokedAt;
}
