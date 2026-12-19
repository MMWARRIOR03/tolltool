package com.example.tollTool.service;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.OfflineGpsPoint;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.OfflineGpsPointRepository;
import com.example.tollTool.repository.VehicleRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.Collections;
import java.util.NoSuchElementException;
import java.util.UUID;

/** Validates quarantined device evidence without inserting it into the live GPS stream. */
@Service
@RequiredArgsConstructor
public class OfflineGpsEvidenceService {
    private final OfflineGpsPointRepository inbox;
    private final LocationDataRepository locations;
    private final VehicleRepository vehicles;
    private final ObjectMapper mapper;
    private final HistoricalGpsValidationService historical;

    @Transactional(readOnly = true)
    public Evidence validate(UUID id) {
        var checked = loadValidated(id);
        return new Evidence(id, checked.previousLocationId(), checked.nextLocationId(), false);
    }

    @Transactional(readOnly = true)
    public Validated loadValidated(UUID id) {
        var point = inbox.findById(id).orElseThrow(() -> new NoSuchElementException("Offline point not found"));
        var vehicle = vehicles.findById(point.getVehicleId()).orElseThrow(() -> new IllegalStateException("Vehicle not found"));
        if (point.getState() != OfflineGpsPoint.State.REVIEW_REQUIRED || !point.isDeviceAuthenticated()
                || !vehicle.isActive() || vehicle.getDeviceSecretHash() == null || !point.getDeviceId().equals(vehicle.getDeviceId())
                || !point.getCredentialVersion().equals(vehicle.getDeviceCredentialVersion())) {
            throw new IllegalStateException("Evidence must come from the currently registered device and be awaiting review");
        }
        final LocationUpdateRequest request;
        try {
            request = mapper.readValue(point.getPayload(), LocationUpdateRequest.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored GPS evidence cannot be decoded", e);
        }
        if (!point.getVehicleId().equals(request.getVehicleId()) || !point.getDeviceId().equals(request.getDeviceId())
                || !point.getSequenceEpoch().equals(request.getSequenceEpoch()) || !point.getSequenceNumber().equals(request.getSequenceNumber())
                || request.getTimestamp() == null || !point.getFingerprint().equals(GPSProcessingService.replayFingerprint(request))) {
            throw new IllegalStateException("Stored GPS evidence does not match its recorded identity");
        }
        if (locations.existsByVehicleIdAndIsValidTrueAndTimestamp(point.getVehicleId(), request.getTimestamp())) {
            throw new IllegalStateException("An accepted observation already exists at this timestamp");
        }
        var preceding = new ArrayList<>(locations.findTop5ByVehicleIdAndIsValidTrueAndTimestampBeforeOrderByTimestampDesc(
                point.getVehicleId(), request.getTimestamp()));
        Collections.reverse(preceding);
        var after = locations.findFirstByVehicleIdAndIsValidTrueAndTimestampAfterOrderByTimestampAsc(point.getVehicleId(), request.getTimestamp())
                .orElseThrow(() -> new IllegalStateException("No accepted observation after the candidate"));
        var candidate = LocationData.builder().vehicleId(request.getVehicleId()).latitude(request.getLatitude()).longitude(request.getLongitude())
                .altitude(request.getAltitude()).speed(request.getSpeed()).heading(request.getHeading()).satellites(request.getSatellites())
                .accuracy(request.getAccuracy()).timestamp(request.getTimestamp()).isValid(true).build();
        int candidateIndex = preceding.size();
        var beforeId = preceding.isEmpty() ? null : preceding.get(preceding.size() - 1).getLocationId();
        preceding.add(candidate);
        preceding.add(after);
        historical.validate(preceding, candidateIndex);
        candidate.setLocationId(id); // In-memory identifier only; this is not a persisted location.
        return new Validated(candidate, beforeId, after.getLocationId());
    }

    public record Evidence(UUID inboxId, UUID previousLocationId, UUID nextLocationId, boolean approvedForBilling) {}
    public record Validated(LocationData point, UUID previousLocationId, UUID nextLocationId) {}
}
