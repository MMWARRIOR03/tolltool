package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity
@Table(name = "user_session_epochs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class UserSessionEpoch {
    @Id @Column(name = "user_id", length = 50)
    private String userId;
    @Column(name = "epoch", nullable = false)
    private UUID epoch;
}
