package com.example.tollTool.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.util.UUID;

/**
 * Request DTO for toll estimation operations.
 * Used for estimating tolls for active route segments.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollEstimateRequest {

    @NotBlank(message = "Vehicle ID cannot be blank")
    private String vehicleId;

    @NotNull(message = "Route segment ID cannot be null")
    private UUID routeSegmentId;

    private boolean includeCurrentPricing;
}