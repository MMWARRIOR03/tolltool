package com.example.tollTool.service;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.OfflineGpsPoint;
import com.example.tollTool.repository.OfflineGpsPointRepository;
import com.example.tollTool.repository.VehicleRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OfflineGpsStorageService {
    private final OfflineGpsPointRepository points;
    private final VehicleRepository vehicles;
    private final ObjectMapper mapper;

    @Transactional
    public UUID enqueue(LocationUpdateRequest request) {
        if (request.getSequenceEpoch() == null || request.getSequenceNumber() == null || request.getSequenceNumber() < 0) {
            throw new IllegalArgumentException("A sequence epoch and non-negative sequence number are required");
        }
        var vehicle = vehicles.findByIdForUpdate(request.getVehicleId())
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found"));
        if (!vehicle.isActive() || vehicle.getDeviceId() == null || !vehicle.getDeviceId().equals(request.getDeviceId())
                || vehicle.getDeviceSecretHash() == null || vehicle.getDeviceCredentialVersion() == null) {
            throw new IllegalArgumentException("Device is not registered for an active vehicle");
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean deviceAuthenticated = false;
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof TollUserPrincipal principal
                && "DEVICE".equals(principal.getUserType())) {
            if (!principal.isDevice() || !vehicle.getVehicleId().equals(principal.getVehicleId())
                    || !vehicle.getDeviceId().equals(principal.getUserId())
                    || !vehicle.getDeviceCredentialVersion().equals(principal.getDeviceCredentialVersion())) {
                throw new IllegalStateException("Device registration changed before the point was stored");
            }
            deviceAuthenticated = true;
        }
        String fingerprint = GPSProcessingService.replayFingerprint(request);
        var existing = points.findByVehicleIdAndDeviceIdAndSequenceEpochAndSequenceNumber(request.getVehicleId(), request.getDeviceId(), request.getSequenceEpoch(), request.getSequenceNumber());
        if (existing.isPresent()) {
            if (!existing.get().getFingerprint().equals(fingerprint)) throw new IllegalStateException("Sequence identity already contains different data");
            return existing.get().getId();
        }
        if (points.countByVehicleIdAndStateIn(request.getVehicleId(), List.of(OfflineGpsPoint.State.BUFFERED, OfflineGpsPoint.State.REVIEW_REQUIRED)) >= 10000) {
            throw new IllegalStateException("Offline inbox is full; resolve pending points before submitting more");
        }
        try {
            var point = OfflineGpsPoint.builder().id(UUID.randomUUID()).vehicleId(request.getVehicleId()).deviceId(request.getDeviceId())
                    .credentialVersion(vehicle.getDeviceCredentialVersion())
                    .deviceAuthenticated(deviceAuthenticated)
                    .sequenceEpoch(request.getSequenceEpoch()).sequenceNumber(request.getSequenceNumber()).fingerprint(fingerprint)
                    .payload(mapper.writeValueAsString(request)).state(OfflineGpsPoint.State.BUFFERED).createdAt(LocalDateTime.now()).build();
            points.saveAndFlush(point);
            return point.getId();
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to encode GPS point", e);
        }
    }
}
