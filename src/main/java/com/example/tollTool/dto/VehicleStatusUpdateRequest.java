package com.example.tollTool.dto;

import com.example.tollTool.entity.VehicleStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

/**
 * DTO for vehicle status update requests
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleStatusUpdateRequest {

    @NotNull(message = "Vehicle status cannot be null")
    private VehicleStatus status;

    @Size(max = 255, message = "Reason cannot exceed 255 characters")
    private String reason;
}