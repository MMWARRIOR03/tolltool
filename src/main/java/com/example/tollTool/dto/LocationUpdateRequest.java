package com.example.tollTool.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Request DTO for GPS location updates from vehicle units.
 * Contains all necessary GPS data for toll processing.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LocationUpdateRequest {

    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @NotBlank(message = "Device ID cannot be blank")
    @Size(max = 50, message = "Device ID cannot exceed 50 characters")
    private String deviceId;

    @NotNull(message = "Latitude cannot be null")
    @DecimalMin(value = "6.0", message = "Latitude must be within India's geographical bounds (6.0 to 37.6)")
    @DecimalMax(value = "37.6", message = "Latitude must be within India's geographical bounds (6.0 to 37.6)")
    private BigDecimal latitude;

    @NotNull(message = "Longitude cannot be null")
    @DecimalMin(value = "68.0", message = "Longitude must be within India's geographical bounds (68.0 to 97.25)")
    @DecimalMax(value = "97.25", message = "Longitude must be within India's geographical bounds (68.0 to 97.25)")
    private BigDecimal longitude;

    @DecimalMin(value = "-500.0", message = "Altitude cannot be below -500 meters")
    @DecimalMax(value = "9000.0", message = "Altitude cannot exceed 9000 meters")
    private BigDecimal altitude;

    @DecimalMin(value = "0.0", message = "Speed cannot be negative")
    @DecimalMax(value = "300.0", message = "Speed cannot exceed 300 km/h")
    private BigDecimal speed;

    @DecimalMin(value = "0.0", message = "Heading must be between 0 and 360 degrees")
    @DecimalMax(value = "360.0", message = "Heading must be between 0 and 360 degrees")
    private BigDecimal heading;

    @Min(value = 0, message = "Number of satellites cannot be negative")
    @Max(value = 50, message = "Number of satellites cannot exceed 50")
    private Integer satellites;

    @DecimalMin(value = "0.0", message = "Accuracy cannot be negative")
    @DecimalMax(value = "1000.0", message = "Accuracy cannot exceed 1000 meters")
    private BigDecimal accuracy;

    @NotNull(message = "Timestamp cannot be null")
    @PastOrPresent(message = "Timestamp cannot be in the future")
    private LocalDateTime timestamp;

    // Legacy field; authentication uses the Authorization bearer token.
    @Size(max = 255, message = "Device token cannot exceed 255 characters")
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    @lombok.ToString.Exclude
    private String deviceToken;

    // The epoch identifies one persistent device sequence; retain it across retries.
    private UUID sequenceEpoch;

    @Min(value = 0, message = "Sequence number cannot be negative")
    private Long sequenceNumber;

    @AssertTrue(message = "Sequence epoch and sequence number must be supplied together")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isReplayIdentityComplete() {
        return (sequenceEpoch == null) == (sequenceNumber == null);
    }
}
