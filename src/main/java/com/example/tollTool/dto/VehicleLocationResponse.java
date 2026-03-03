package com.example.tollTool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response DTO for real-time vehicle location data
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VehicleLocationResponse {
    private String vehicleId;
    private String registrationNumber;
    private Double latitude;
    private Double longitude;
    private Double speed;
    private Double heading;
    private LocalDateTime lastUpdate;
    private String currentZone;
    private String status;
    private Boolean isActive;
}