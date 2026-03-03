package com.example.tollTool.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.util.Map;

/**
 * DTO for fleet summary statistics
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FleetSummaryResponse {

    private long totalVehicles;
    private long activeVehicles;
    private long inactiveVehicles;
    private long suspendedVehicles;
    private long blacklistedVehicles;
    private long vehiclesWithDevices;
    private long vehiclesWithoutDevices;
    private long eligibleVehicles;
    private Map<String, Long> vehiclesByType;
    private Map<String, Long> vehiclesByStatus;
}