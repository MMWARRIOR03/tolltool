package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Point;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * LocationData entity representing GPS tracking data for vehicles.
 * Maps to the location_data table in the database with spatial data support.
 */
@Entity
@Table(name = "location_data", uniqueConstraints = @UniqueConstraint(name = "uk_location_replay_identity", columnNames = {"vehicle_id", "replay_device_id", "sequence_epoch", "sequence_number"}), indexes = {
    @Index(name = "idx_location_data_vehicle_timestamp", columnList = "vehicleId, timestamp"),
    @Index(name = "idx_location_data_timestamp", columnList = "timestamp"),
    @Index(name = "idx_location_data_valid", columnList = "isValid")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LocationData {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "location_id")
    private UUID locationId;

    @Column(name = "vehicle_id", length = 50, nullable = false)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Column(name = "replay_device_id", length = 50)
    private String replayDeviceId;

    @Column(name = "sequence_epoch")
    private UUID sequenceEpoch;

    @Column(name = "sequence_number")
    private Long sequenceNumber;

    @Column(name = "replay_fingerprint", length = 64)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String replayFingerprint;

    @Column(name = "replay_toll_zone", length = 255)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String replayTollZone;

    @Column(name = "latitude", precision = 10, scale = 8, nullable = false)
    @NotNull(message = "Latitude cannot be null")
    @DecimalMin(value = "6.0", message = "Latitude must be within India's geographical bounds (6.0 to 37.6)")
    @DecimalMax(value = "37.6", message = "Latitude must be within India's geographical bounds (6.0 to 37.6)")
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 11, scale = 8, nullable = false)
    @NotNull(message = "Longitude cannot be null")
    @DecimalMin(value = "68.0", message = "Longitude must be within India's geographical bounds (68.0 to 97.25)")
    @DecimalMax(value = "97.25", message = "Longitude must be within India's geographical bounds (68.0 to 97.25)")
    private BigDecimal longitude;

    @Column(name = "altitude", precision = 8, scale = 2)
    @DecimalMin(value = "-500.0", message = "Altitude cannot be below -500 meters")
    @DecimalMax(value = "9000.0", message = "Altitude cannot exceed 9000 meters")
    private BigDecimal altitude;

    @Column(name = "speed", precision = 6, scale = 2)
    @DecimalMin(value = "0.0", message = "Speed cannot be negative")
    @DecimalMax(value = "300.0", message = "Speed cannot exceed 300 km/h")
    private BigDecimal speed;

    @Column(name = "heading", precision = 6, scale = 2)
    @DecimalMin(value = "0.0", message = "Heading must be between 0 and 360 degrees")
    @DecimalMax(value = "360.0", message = "Heading must be between 0 and 360 degrees")
    private BigDecimal heading;

    @Column(name = "satellites")
    @Min(value = 0, message = "Number of satellites cannot be negative")
    @Max(value = 50, message = "Number of satellites cannot exceed 50")
    private Integer satellites;

    @Column(name = "accuracy", precision = 6, scale = 2)
    @DecimalMin(value = "0.0", message = "Accuracy cannot be negative")
    @DecimalMax(value = "1000.0", message = "Accuracy cannot exceed 1000 meters")
    private BigDecimal accuracy;

    @Column(name = "timestamp", nullable = false)
    @NotNull(message = "Timestamp cannot be null")
    @PastOrPresent(message = "Timestamp cannot be in the future")
    private LocalDateTime timestamp;

    @Column(name = "is_valid", nullable = false)
    @NotNull(message = "Valid flag cannot be null")
    @Builder.Default
    private Boolean isValid = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Relationship with Vehicle entity
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", referencedColumnName = "vehicle_id", insertable = false, updatable = false)
    private Vehicle vehicle;

    /**
     * Check if GPS data has sufficient accuracy for toll calculation
     * @return true if accuracy is within acceptable limits (≤ 10 meters)
     */
    public boolean hasAcceptableAccuracy() {
        return accuracy != null && accuracy.compareTo(BigDecimal.valueOf(10.0)) <= 0;
    }

    /**
     * Check if GPS data has sufficient satellite coverage
     * @return true if satellite count is adequate (≥ 4 satellites)
     */
    public boolean hasSufficientSatellites() {
        return satellites != null && satellites >= 4;
    }

    /**
     * Check if the location data is considered reliable for toll calculation
     * @return true if data meets all reliability criteria
     */
    public boolean isReliable() {
        return isValid && hasAcceptableAccuracy() && hasSufficientSatellites();
    }

    /**
     * Check if the speed indicates a stationary vehicle
     * @return true if speed is below 1 km/h
     */
    public boolean isStationary() {
        return speed != null && speed.compareTo(BigDecimal.valueOf(1.0)) < 0;
    }

    /**
     * Check if the speed indicates potential fraud (impossible speed)
     * @return true if speed exceeds 200 km/h on highways
     */
    public boolean hasAnomalousSpeed() {
        return speed != null && speed.compareTo(BigDecimal.valueOf(200.0)) > 0;
    }

    /**
     * Get coordinates as a formatted string
     * @return formatted coordinate string
     */
    public String getCoordinatesString() {
        return String.format("%.6f, %.6f", latitude.doubleValue(), longitude.doubleValue());
    }

    /**
     * Calculate distance from another location using Haversine formula
     * @param other the other location data point
     * @return distance in kilometers
     */
    public double calculateDistanceKm(LocationData other) {
        if (other == null) {
            return 0.0;
        }

        double lat1Rad = Math.toRadians(this.latitude.doubleValue());
        double lon1Rad = Math.toRadians(this.longitude.doubleValue());
        double lat2Rad = Math.toRadians(other.latitude.doubleValue());
        double lon2Rad = Math.toRadians(other.longitude.doubleValue());

        double deltaLat = lat2Rad - lat1Rad;
        double deltaLon = lon2Rad - lon1Rad;

        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2) +
                   Math.cos(lat1Rad) * Math.cos(lat2Rad) *
                   Math.sin(deltaLon / 2) * Math.sin(deltaLon / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        
        // Earth's radius in kilometers
        double earthRadiusKm = 6371.0;
        
        return earthRadiusKm * c;
    }

    /**
     * Check if this location indicates potential teleportation from previous location
     * @param previousLocation the previous location data point
     * @param maxSpeedKmh maximum realistic speed in km/h
     * @return true if teleportation is detected
     */
    public boolean detectTeleportation(LocationData previousLocation, double maxSpeedKmh) {
        if (previousLocation == null || this.timestamp == null || previousLocation.timestamp == null) {
            return false;
        }

        double distanceKm = calculateDistanceKm(previousLocation);
        long timeDiffSeconds = java.time.Duration.between(previousLocation.timestamp, this.timestamp).getSeconds();
        
        if (timeDiffSeconds <= 0) {
            return false;
        }

        double timeDiffHours = timeDiffSeconds / 3600.0;
        double calculatedSpeedKmh = distanceKm / timeDiffHours;

        return calculatedSpeedKmh > maxSpeedKmh;
    }

    /**
     * Validate GPS data integrity and set validity flag
     */
    public void validateAndSetValidity() {
        boolean valid = true;

        // Check coordinate bounds
        if (latitude == null || longitude == null) {
            valid = false;
        } else {
            double lat = latitude.doubleValue();
            double lon = longitude.doubleValue();
            
            // India's geographical bounds
            if (lat < 6.0 || lat > 37.6 || lon < 68.0 || lon > 97.25) {
                valid = false;
            }
        }

        // Check timestamp validity
        if (timestamp == null || timestamp.isAfter(LocalDateTime.now())) {
            valid = false;
        }

        // Check for anomalous speed
        if (hasAnomalousSpeed()) {
            valid = false;
        }

        this.isValid = valid;
    }

    /**
     * Create a JTS Point geometry from latitude and longitude
     * @return Point geometry for spatial operations
     */
    public Point toPoint() {
        if (latitude == null || longitude == null) {
            return null;
        }
        
        org.locationtech.jts.geom.GeometryFactory geometryFactory = 
            new org.locationtech.jts.geom.GeometryFactory(new org.locationtech.jts.geom.PrecisionModel(), 4326);
        
        return geometryFactory.createPoint(
            new org.locationtech.jts.geom.Coordinate(longitude.doubleValue(), latitude.doubleValue())
        );
    }
}
