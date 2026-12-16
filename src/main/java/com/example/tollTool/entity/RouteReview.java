package com.example.tollTool.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "route_reviews")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class RouteReview {
    @Id @Column(name = "segment_id", nullable = false, updatable = false) private UUID segmentId;
    @Column(name = "reviewer_id", nullable = false, length = 50, updatable = false) private String reviewerId;
    @Enumerated(EnumType.STRING) @Column(name = "decision", nullable = false, length = 20, updatable = false) private Decision decision;
    @Column(name = "reason", nullable = false, length = 1000, updatable = false) private String reason;
    @Column(name = "fraud_flags", length = 255, updatable = false) private String fraudFlags;
    @Column(name = "distance_km", precision = 10, scale = 3, updatable = false) private BigDecimal distanceKm;
    @Column(name = "reviewed_at", nullable = false, updatable = false) private LocalDateTime reviewedAt;

    public enum Decision { APPROVED, CANCELLED }
}
