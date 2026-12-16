package com.example.tollTool.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.ToString;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * DTO for device registration requests
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeviceRegistrationRequest {

    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @NotBlank(message = "Device ID cannot be blank")
    @Size(max = 50, message = "Device ID cannot exceed 50 characters")
    private String deviceId;

    @NotBlank(message = "Device IMEI cannot be blank")
    @Size(max = 20, message = "Device IMEI cannot exceed 20 characters")
    @Pattern(regexp = "^[0-9]{15}$", message = "Device IMEI must be 15 digits")
    private String deviceImei;

    @NotBlank(message = "Device secret cannot be blank")
    @Size(min = 32, max = 72, message = "Device secret must be 32 to 72 characters")
    @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Device secret must use letters, digits, underscores or hyphens")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    private String deviceSecret;
}
