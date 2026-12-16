package com.example.tollTool.repository;

import com.example.tollTool.entity.RouteReview;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface RouteReviewRepository extends JpaRepository<RouteReview, UUID> {
    boolean existsBySegmentIdAndDecision(UUID segmentId, RouteReview.Decision decision);
}
