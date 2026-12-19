package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "offline_gps_points", uniqueConstraints = @UniqueConstraint(name = "uk_offline_gps_identity", columnNames = {"vehicle_id", "device_id", "sequence_epoch", "sequence_number"}))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class OfflineGpsPoint {
    public enum State { BUFFERED, PROCESSED, REVIEW_REQUIRED }
    @Id @Column(name = "id", nullable = false) private UUID id;
    @Column(name = "vehicle_id", nullable = false, length = 50) private String vehicleId;
    @Column(name = "device_id", nullable = false, length = 50) private String deviceId;
    @Column(name = "credential_version", nullable = false, length = 36) private String credentialVersion;
    @Builder.Default @Column(name = "device_authenticated", nullable = false) private boolean deviceAuthenticated = false;
    @Column(name = "sequence_epoch", nullable = false) private UUID sequenceEpoch;
    @Column(name = "sequence_number", nullable = false) private Long sequenceNumber;
    @Column(name = "fingerprint", nullable = false, length = 64) private String fingerprint;
    @Column(name = "payload", nullable = false, columnDefinition = "text") private String payload;
    @Enumerated(EnumType.STRING) @Column(name = "state", nullable = false, length = 20) private State state;
    @Column(name = "location_id") private UUID locationId;
    @Column(name = "reason", length = 500) private String reason;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
}
