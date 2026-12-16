package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/** Device credentials are submitted in the request body and never returned. */
@Data
public class DeviceAuthenticationRequest {
    @NotBlank @Size(max = 50)
    private String deviceId;
    @NotBlank @Size(max = 50)
    private String vehicleId;
    @NotBlank @Size(min = 32, max = 72)
    @Pattern(regexp = "^[A-Za-z0-9_-]+$")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @ToString.Exclude
    private String deviceSecret;
}
