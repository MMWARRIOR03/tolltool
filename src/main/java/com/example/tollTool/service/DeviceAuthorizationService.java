package com.example.tollTool.service;

import com.example.tollTool.dto.BatchLocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** Binds device tokens to the current registration, including credential rotation. */
@Service
@RequiredArgsConstructor
public class DeviceAuthorizationService {
    private final VehicleRepository vehicles;

    public boolean isCurrentDevice(TollUserPrincipal principal) {
        if (principal == null || !"DEVICE".equals(principal.getUserType()) ||
                principal.getUserId() == null || principal.getVehicleId() == null ||
                principal.getDeviceCredentialVersion() == null) return false;
        return vehicles.findById(principal.getVehicleId())
                .filter(vehicle -> vehicle.isActive() && vehicle.getDeviceSecretHash() != null)
                .filter(vehicle -> principal.getUserId().equals(vehicle.getDeviceId()))
                .filter(vehicle -> principal.getDeviceCredentialVersion().equals(vehicle.getDeviceCredentialVersion()))
                .isPresent();
    }

    public boolean canSubmit(Authentication authentication, LocationUpdateRequest request) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TollUserPrincipal principal)
                || request == null || !isCurrentDevice(principal)) return false;
        return principal.getVehicleId().equals(request.getVehicleId()) && principal.getUserId().equals(request.getDeviceId());
    }

    public boolean canSubmitBatch(Authentication authentication, BatchLocationUpdateRequest request) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TollUserPrincipal principal)
                || request == null || request.getLocationUpdates() == null || !isCurrentDevice(principal)) return false;
        return request.getLocationUpdates().stream().allMatch(location -> location != null &&
                principal.getVehicleId().equals(location.getVehicleId()) && principal.getUserId().equals(location.getDeviceId()));
    }
}
