package com.example.tollTool.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO for vehicle fleet status monitoring response
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleFleetStatusResponse {

    private String ownerId;
    private long totalVehicles;
    private long activeVehicles;
    private long inactiveVehicles;
    private long suspendedVehicles;
    private long blacklistedVehicles;
    private long vehiclesWithDevices;
    private long vehiclesWithoutDevices;
    private List<VehicleResponse> recentlyUpdatedVehicles;
    private List<VehicleResponse> vehiclesNeedingAttention;
    private LocalDateTime lastUpdated;
}