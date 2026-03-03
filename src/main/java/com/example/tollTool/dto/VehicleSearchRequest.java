package com.example.tollTool.dto;

import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

/**
 * DTO for vehicle search requests
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleSearchRequest {

    private String registrationPattern;
    private String ownerId;
    private VehicleType vehicleType;
    private VehicleStatus status;
    private Boolean hasDevice;
    private Integer page;
    private Integer size;
    private String sortBy;
    private String sortDirection;
}