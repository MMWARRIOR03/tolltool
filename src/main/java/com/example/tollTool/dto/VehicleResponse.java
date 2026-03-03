package com.example.tollTool.dto;

import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * DTO for vehicle response data
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleResponse {

    private String vehicleId;
    private String registrationNumber;
    private VehicleType vehicleType;
    private String ownerId;
    private String deviceId;
    private String deviceImei;
    private VehicleStatus status;
    private LocalDateTime registeredAt;
    private LocalDateTime updatedAt;
    private boolean hasRegisteredDevice;
    private String deviceInfo;
}