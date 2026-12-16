package com.example.tollTool.service;

import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentAuthorizationService {
    private final TollTransactionRepository transactions;
    private final VehicleRepository vehicles;

    public boolean canAccess(Authentication authentication, UUID transactionId) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TollUserPrincipal principal)
                || principal.getUserId() == null || transactionId == null) return false;
        return transactions.findById(transactionId)
                .map(transaction -> vehicles.existsByVehicleIdAndOwnerId(transaction.getVehicleId(), principal.getUserId()))
                .orElse(false);
    }

    public boolean canAccessVehicle(Authentication authentication, String vehicleId) {
        if (authentication == null || !(authentication.getPrincipal() instanceof TollUserPrincipal principal)
                || principal.getUserId() == null || vehicleId == null) return false;
        return vehicles.existsByVehicleIdAndOwnerId(vehicleId, principal.getUserId());
    }
}
