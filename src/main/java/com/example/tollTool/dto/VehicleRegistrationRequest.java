package com.example.tollTool.dto;

import com.example.tollTool.entity.VehicleType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

/**
 * DTO for vehicle registration requests
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VehicleRegistrationRequest {

    @NotBlank(message = "Registration number cannot be blank")
    @Size(max = 20, message = "Registration number cannot exceed 20 characters")
    @Pattern(regexp = "^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$", 
             message = "Registration number must follow Indian vehicle registration format")
    private String registrationNumber;

    @NotNull(message = "Vehicle type cannot be null")
    private VehicleType vehicleType;

    @NotBlank(message = "Owner ID cannot be blank")
    @Size(max = 50, message = "Owner ID cannot exceed 50 characters")
    private String ownerId;
}