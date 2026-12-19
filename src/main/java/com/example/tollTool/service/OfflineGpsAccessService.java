package com.example.tollTool.service;

import com.example.tollTool.repository.OfflineGpsPointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OfflineGpsAccessService {
    private final OfflineGpsPointRepository points;
    private final DeviceAuthorizationService devices;

    public boolean canRead(Authentication authentication, UUID id) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TollUserPrincipal principal)
                || !devices.isCurrentDevice(principal)) return false;
        return points.findById(id).filter(point -> point.getVehicleId().equals(principal.getVehicleId())
                && point.getDeviceId().equals(principal.getUserId())).isPresent();
    }
}
