package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Audited decisions for held journeys. Approval creates a toll, never a payment. */
@Service
@RequiredArgsConstructor
public class RouteReviewService {
    private final RouteSegmentRepository segments;
    private final RouteReviewRepository reviews;
    private final LocationDataRepository locations;
    private final TollTransactionRepository transactions;
    private final TollCalculationService tollCalculation;

    @Transactional(readOnly = true)
    public Page<RouteSegment> pending(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or page size");
        return segments.findByStatus(SegmentStatus.FRAUD_SUSPECTED,
                PageRequest.of(page, size, org.springframework.data.domain.Sort.by("createdAt").descending().and(
                        org.springframework.data.domain.Sort.by("segmentId"))));
    }

    @Transactional(readOnly = true)
    public java.util.Optional<RouteReview> findDecision(UUID segmentId) {
        return reviews.findById(segmentId);
    }

    @Transactional(readOnly = true)
    public Page<EvidencePoint> repairCandidates(UUID segmentId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or page size");
        var segment = segments.findById(segmentId).orElseThrow(() -> new java.util.NoSuchElementException("Route segment not found"));
        if (segment.getEntryTime() == null) throw new IllegalStateException("Journey has no recorded entry time");
        return locations.findRepairWindow(segment.getVehicleId(), segment.getEntryTime(), LocalDateTime.now(), PageRequest.of(page, size))
                .map(point -> new EvidencePoint(point.getLocationId(), point.getTimestamp(), point.getLatitude(), point.getLongitude(),
                        point.getSpeed(), point.getAccuracy(), point.getSatellites(), point.getIsValid(), point.getSequenceEpoch(), point.getSequenceNumber()));
    }

    @Transactional(readOnly = true)
    public Evidence evidence(UUID segmentId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or page size");
        var segment = segments.findById(segmentId)
                .orElseThrow(() -> new java.util.NoSuchElementException("Route segment not found"));
        if (segment.getHoldLocationId() == null || segment.getEntryTime() == null) {
            throw new IllegalStateException("This held journey has no recorded evidence boundary");
        }
        var hold = locations.findById(segment.getHoldLocationId())
                .orElseThrow(() -> new IllegalStateException("The recorded hold point is unavailable"));
        if (!segment.getVehicleId().equals(hold.getVehicleId()) || hold.getTimestamp().isBefore(segment.getEntryTime())) {
            throw new IllegalStateException("The recorded hold point is inconsistent with the journey");
        }
        var points = locations.findRouteHoldEvidence(segment.getVehicleId(), segment.getEntryTime(), hold.getTimestamp(),
                hold.getLocationId(), PageRequest.of(page, size)).map(point -> new EvidencePoint(point.getLocationId(),
                point.getTimestamp(), point.getLatitude(), point.getLongitude(), point.getSpeed(), point.getAccuracy(),
                point.getSatellites(), point.getIsValid(), point.getSequenceEpoch(), point.getSequenceNumber()));
        return new Evidence(segmentId, segment.getVehicleId(), segment.getEntryTime(), hold.getLocationId(), hold.getTimestamp(), points);
    }

    @Transactional
    public Result decide(UUID segmentId, String reviewerId, RouteReview.Decision decision, String reason) {
        if (reviewerId == null || reviewerId.isBlank() || reviewerId.length() > 50 || decision == null || reason == null
                || reason.isBlank() || reason.length() > 1000) {
            throw new IllegalArgumentException("Reviewer and a reason of up to 1000 characters are required");
        }
        RouteSegment segment = segments.findByIdForUpdate(segmentId)
                .orElseThrow(() -> new java.util.NoSuchElementException("Route segment not found"));
        var existing = reviews.findById(segmentId);
        if (existing.isPresent()) {
            if (existing.get().getDecision() != decision) throw new IllegalStateException("Journey already has a different review decision");
            var toll = transactions.findByRouteSegmentIdOrderByTransactionTimeDesc(segmentId).stream().findFirst();
            if (decision == RouteReview.Decision.APPROVED && toll.isEmpty()) throw new IllegalStateException("Approved journey has no toll transaction");
            return new Result(segmentId, decision, toll.map(TollTransaction::getTransactionId).orElse(null));
        }
        if (segment.getStatus() != SegmentStatus.FRAUD_SUSPECTED) throw new IllegalStateException("Journey is not awaiting fraud review");
        if (!transactions.findByRouteSegmentIdOrderByTransactionTimeDesc(segmentId).isEmpty()) {
            throw new IllegalStateException("Journey already has a toll transaction and requires reconciliation");
        }
        if (decision == RouteReview.Decision.APPROVED) {
            if (segment.getEntryTime() == null || segment.getExitTime() == null || segment.getExitPoint() == null
                    || !segment.getExitTime().isAfter(segment.getEntryTime()) || segment.getDistanceKm() == null
                    || segment.getDistanceKm().compareTo(BigDecimal.ZERO) <= 0
                    || (segment.getFraudFlags() != null && segment.getFraudFlags().contains("UNTRUSTED_GPS_UPDATE"))) {
                throw new IllegalStateException("Incomplete or untrusted GPS journeys cannot be approved for billing");
            }
            var points = locations.findByVehicleIdAndTimestampBetween(segment.getVehicleId(), segment.getEntryTime(), segment.getExitTime());
            if (points.size() < 2 || points.stream().anyMatch(point -> !Boolean.TRUE.equals(point.getIsValid()))) {
                throw new IllegalStateException("Journey does not have enough trusted GPS points for billing");
            }
        }
        reviews.saveAndFlush(RouteReview.builder().segmentId(segmentId).reviewerId(reviewerId).decision(decision)
                .reason(reason.trim()).fraudFlags(segment.getFraudFlags()).distanceKm(segment.getDistanceKm())
                .reviewedAt(LocalDateTime.now()).build());
        if (decision == RouteReview.Decision.CANCELLED) {
            segment.setStatus(SegmentStatus.CANCELLED);
            return new Result(segmentId, decision, null);
        }
        segment.setStatus(SegmentStatus.VALIDATED);
        segments.saveAndFlush(segment);
        TollTransaction toll = tollCalculation.calculateTollByIds(segment.getVehicleId(), segmentId);
        return new Result(segmentId, decision, toll.getTransactionId());
    }

    public record Result(UUID segmentId, RouteReview.Decision decision, UUID transactionId) {}
    public record Evidence(UUID segmentId, String vehicleId, LocalDateTime entryTime, UUID holdLocationId,
                           LocalDateTime holdTime, Page<EvidencePoint> points) {}
    public record EvidencePoint(UUID locationId, LocalDateTime timestamp, BigDecimal latitude, BigDecimal longitude,
                                BigDecimal speed, BigDecimal accuracy, Integer satellites, Boolean valid,
                                UUID sequenceEpoch, Long sequenceNumber) {}
}
