package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Computes a non-billing reconstruction from already accepted observations. */
@Service
@RequiredArgsConstructor
public class RouteRepairPreviewService {
    private final RouteSegmentRepository segments;
    private final RouteReviewRepository reviews;
    private final LocationDataRepository locations;
    private final VehicleRepository vehicles;
    private final TollZoneRepository zones;
    private final OfflineGpsPointRepository inbox;
    private final HistoricalGpsValidationService historicalValidation;
    private final OfflineGpsEvidenceService offlineEvidence;

    @Transactional(readOnly = true)
    public Preview preview(UUID segmentId, UUID exitId, Map<UUID, UUID> replacements) {
        if (exitId == null || replacements == null || replacements.size() > 1000) throw new IllegalArgumentException("An exit point and replacement mapping are required");
        var segment = segments.findById(segmentId).orElseThrow(() -> new NoSuchElementException("Journey not found"));
        if (segment.getStatus() != SegmentStatus.FRAUD_SUSPECTED || reviews.existsById(segmentId)
                || segment.getHoldLocationId() == null || segment.getEntryTime() == null || segment.getEntryPoint() == null
                || segment.getFraudFlags() == null || !segment.getFraudFlags().contains("UNTRUSTED_GPS_UPDATE")) {
            throw new IllegalStateException("Journey is not an eligible incomplete GPS hold");
        }
        var hold = locations.findById(segment.getHoldLocationId()).orElseThrow(() -> new IllegalStateException("Hold point unavailable"));
        var exit = locations.findById(exitId).orElseThrow(() -> new NoSuchElementException("Exit point not found"));
        var vehicle = vehicles.findById(segment.getVehicleId()).orElseThrow(() -> new IllegalStateException("Vehicle unavailable"));
        var zone = zones.findById(segment.getTollZoneId()).orElseThrow(() -> new IllegalStateException("Toll zone unavailable"));
        if (!segment.getVehicleId().equals(hold.getVehicleId()) || !segment.getVehicleId().equals(exit.getVehicleId())
                || !exit.isReliable() || !exit.getTimestamp().isAfter(hold.getTimestamp()) || zone.getGeofence() == null
                || !zone.getGeofence().contains(segment.getEntryPoint()) || zone.getGeofence().covers(exit.toPoint())) {
            throw new IllegalStateException("Exit must be a reliable observation after the hold and outside the entry zone");
        }
        var window = locations.findRepairWindow(segment.getVehicleId(), segment.getEntryTime(), exit.getTimestamp(), PageRequest.of(0, 1001));
        if (window.getTotalElements() > 1000) throw new IllegalStateException("Journey has too many observations for a preview");
        var points = window.getContent();
        var invalid = points.stream().filter(point -> !Boolean.TRUE.equals(point.getIsValid())).toList();
        if (invalid.isEmpty() || invalid.stream().noneMatch(point -> point.getLocationId().equals(hold.getLocationId()))
                || replacements.size() != invalid.size()) throw new IllegalStateException("Every untrusted observation must have exactly one replacement");
        var accepted = new ArrayList<>(points.stream().filter(point -> Boolean.TRUE.equals(point.getIsValid())).toList());
        var acceptedById = new HashMap<UUID, LocationData>();
        for (var point : accepted) {
            if (!point.isReliable()) throw new IllegalStateException("All observations used in the preview must be reliable");
            acceptedById.put(point.getLocationId(), point);
        }
        var used = new HashSet<UUID>();
        for (var original : invalid) {
            UUID replacementId = replacements.get(original.getLocationId());
            var replacement = acceptedById.get(replacementId);
            if (replacement == null && replacementId != null) {
                replacement = offlineEvidence.loadValidated(replacementId).point();
                if (!segment.getVehicleId().equals(replacement.getVehicleId())) throw new IllegalStateException("Replacement belongs to another vehicle");
                accepted.add(replacement);
            } else if (replacement != null && (replacement.getSequenceEpoch() == null || replacement.getSequenceNumber() == null
                    || vehicle.getDeviceId() == null || !vehicle.getDeviceId().equals(replacement.getReplayDeviceId())
                    || vehicle.getDeviceCredentialVersion() == null
                    || !inbox.existsByLocationIdAndVehicleIdAndDeviceIdAndCredentialVersionAndDeviceAuthenticatedTrueAndState(
                            replacementId, segment.getVehicleId(), vehicle.getDeviceId(), vehicle.getDeviceCredentialVersion(), OfflineGpsPoint.State.PROCESSED))) {
                throw new IllegalStateException("Each replacement must be an accepted sequenced point submitted by the currently registered device at the same timestamp");
            }
            if (replacement == null || !used.add(replacementId) || !replacement.getTimestamp().equals(original.getTimestamp())) {
                throw new IllegalStateException("Each untrusted observation requires a unique replacement at the same timestamp");
            }
        }
        accepted.sort(Comparator.comparing(LocationData::getTimestamp).thenComparing(LocationData::getLocationId));
        for (var replacementId : used) {
            int index = -1;
            for (int i = 0; i < accepted.size(); i++) if (replacementId.equals(accepted.get(i).getLocationId())) { index = i; break; }
            historicalValidation.validate(accepted, index);
        }
        if (accepted.size() < 2 || !accepted.get(0).getTimestamp().equals(segment.getEntryTime())
                || !accepted.get(accepted.size() - 1).getLocationId().equals(exitId)
                || accepted.get(0).toPoint().distance(segment.getEntryPoint()) > 0.0000001) {
            throw new IllegalStateException("Observations do not match the route entry and exit");
        }
        double km = 0;
        for (int i = 0; i < accepted.size(); i++) {
            var point = accepted.get(i);
            if (i < accepted.size() - 1 && !zone.getGeofence().contains(point.toPoint())) throw new IllegalStateException("An observation leaves the zone before the selected exit");
            if (i > 0) {
                if (!point.getTimestamp().isAfter(accepted.get(i - 1).getTimestamp())) throw new IllegalStateException("Accepted observations have ambiguous timestamps");
                km += point.calculateDistanceKm(accepted.get(i - 1));
            }
        }
        BigDecimal distance = BigDecimal.valueOf(km).setScale(3, RoundingMode.HALF_UP);
        if (distance.signum() <= 0) throw new IllegalStateException("Reconstructed distance must be positive");
        boolean pending = inbox.existsByVehicleIdAndStateIn(segment.getVehicleId(), List.of(OfflineGpsPoint.State.BUFFERED, OfflineGpsPoint.State.REVIEW_REQUIRED));
        return new Preview(segmentId, exitId, distance, accepted.size(), invalid.size(), pending, false);
    }

    public record Preview(UUID segmentId, UUID exitLocationId, BigDecimal distanceKm, int acceptedPoints,
                          int replacedPoints, boolean hasPendingOfflinePoints, boolean billable) {}
}
