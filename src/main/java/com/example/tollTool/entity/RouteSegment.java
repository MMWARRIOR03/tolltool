package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.LineString;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.UUID;

/**
 * RouteSegment entity representing a vehicle's journey through a toll zone.
 * Maps to the route_segments table in the database with spatial data support.
 */
@Entity
@Table(name = "route_segments", indexes = {
    @Index(name = "idx_route_segments_vehicle_time", columnList = "vehicleId, entryTime"),
    @Index(name = "idx_route_segments_toll_zone", columnList = "tollZoneId"),
    @Index(name = "idx_route_segments_status", columnList = "status"),
    @Index(name = "idx_route_segments_entry_time", columnList = "entryTime"),
    @Index(name = "idx_route_segments_exit_time", columnList = "exitTime")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RouteSegment {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "segment_id")
    private UUID segmentId;

    @Column(name = "vehicle_id", length = 50, nullable = false)
    @NotBlank(message = "Vehicle ID cannot be blank")
    @Size(max = 50, message = "Vehicle ID cannot exceed 50 characters")
    private String vehicleId;

    @Column(name = "toll_zone_id", nullable = false)
    @NotNull(message = "Toll zone ID cannot be null")
    private UUID tollZoneId;

    @Column(name = "entry_point", columnDefinition = "geometry(Point,4326)", nullable = false)
    @NotNull(message = "Entry point cannot be null")
    private Point entryPoint;

    @Column(name = "exit_point", columnDefinition = "geometry(Point,4326)")
    private Point exitPoint;

    @Column(name = "route_path", columnDefinition = "geometry(LineString,4326)")
    private LineString routePath;

    @Column(name = "entry_time", nullable = false)
    @NotNull(message = "Entry time cannot be null")
    private LocalDateTime entryTime;

    @Column(name = "exit_time")
    private LocalDateTime exitTime;

    @Column(name = "distance_km", precision = 10, scale = 3)
    @DecimalMin(value = "0.0", message = "Distance cannot be negative")
    @DecimalMax(value = "10000.0", message = "Distance cannot exceed 10,000 km")
    private BigDecimal distanceKm;

    @Column(name = "average_speed", precision = 6, scale = 2)
    @DecimalMin(value = "0.0", message = "Average speed cannot be negative")
    @DecimalMax(value = "300.0", message = "Average speed cannot exceed 300 km/h")
    private BigDecimal averageSpeed;

    @Column(name = "max_speed", precision = 6, scale = 2)
    @DecimalMin(value = "0.0", message = "Max speed cannot be negative")
    @DecimalMax(value = "300.0", message = "Max speed cannot exceed 300 km/h")
    private BigDecimal maxSpeed;

    @Column(name = "min_speed", precision = 6, scale = 2)
    @DecimalMin(value = "0.0", message = "Min speed cannot be negative")
    @DecimalMax(value = "300.0", message = "Min speed cannot exceed 300 km/h")
    private BigDecimal minSpeed;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @NotNull(message = "Segment status cannot be null")
    @Builder.Default
    private SegmentStatus status = SegmentStatus.ACTIVE;

    @Column(name = "gps_points_count")
    @Min(value = 0, message = "GPS points count cannot be negative")
    private Integer gpsPointsCount;

    @Column(name = "data_quality_score", precision = 3, scale = 2)
    @DecimalMin(value = "0.0", message = "Data quality score cannot be negative")
    @DecimalMax(value = "1.0", message = "Data quality score cannot exceed 1.0")
    private BigDecimal dataQualityScore;

    @Column(name = "fraud_flags")
    private String fraudFlags;

    @Column(name = "hold_location_id")
    private UUID holdLocationId;

    @Column(name = "notes", length = 500)
    @Size(max = 500, message = "Notes cannot exceed 500 characters")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // Relationships
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", referencedColumnName = "vehicle_id", insertable = false, updatable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "toll_zone_id", referencedColumnName = "zone_id", insertable = false, updatable = false)
    private TollZone tollZone;

    /**
     * Calculate the duration of the journey in this segment
     * @return duration of the journey, or null if not completed
     */
    public Duration getJourneyDuration() {
        if (entryTime == null || exitTime == null) {
            return null;
        }
        return Duration.between(entryTime, exitTime);
    }

    /**
     * Calculate the duration in hours as a decimal
     * @return duration in hours, or null if not completed
     */
    public Double getJourneyDurationHours() {
        Duration duration = getJourneyDuration();
        if (duration == null) {
            return null;
        }
        return duration.toSeconds() / 3600.0;
    }

    /**
     * Check if the route segment is currently active (vehicle still in zone)
     * @return true if the segment is active
     */
    public boolean isActive() {
        return status == SegmentStatus.ACTIVE && exitTime == null;
    }

    /**
     * Check if the route segment is completed
     * @return true if the segment is completed
     */
    public boolean isCompleted() {
        return (status == SegmentStatus.COMPLETED || status == SegmentStatus.VALIDATED) && exitTime != null;
    }

    /**
     * Complete the route segment with exit information
     * @param exitPoint the GPS point where vehicle exited
     * @param exitTime the time when vehicle exited
     */
    public void completeSegment(Point exitPoint, LocalDateTime exitTime) {
        this.exitPoint = exitPoint;
        this.exitTime = exitTime;
        this.status = SegmentStatus.COMPLETED;
        
        // Calculate distance if both points are available
        if (entryPoint != null && exitPoint != null) {
            this.distanceKm = BigDecimal.valueOf(calculateDistanceKm());
        }
        
        // Calculate average speed if duration is available
        if (this.distanceKm != null && getJourneyDurationHours() != null && getJourneyDurationHours() > 0) {
            this.averageSpeed = this.distanceKm.divide(
                BigDecimal.valueOf(getJourneyDurationHours()), 
                2, 
                BigDecimal.ROUND_HALF_UP
            );
        }
    }

    /**
     * Calculate straight-line distance between entry and exit points
     * @return distance in kilometers
     */
    public double calculateDistanceKm() {
        if (entryPoint == null || exitPoint == null) {
            return 0.0;
        }

        double lat1Rad = Math.toRadians(entryPoint.getY());
        double lon1Rad = Math.toRadians(entryPoint.getX());
        double lat2Rad = Math.toRadians(exitPoint.getY());
        double lon2Rad = Math.toRadians(exitPoint.getX());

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
     * Calculate the actual route distance if route path is available
     * @return route distance in kilometers, or straight-line distance if route path is not available
     */
    public double calculateRouteDistanceKm() {
        if (routePath != null && !routePath.isEmpty()) {
            // Convert length from degrees to kilometers (approximate)
            double lengthDegrees = routePath.getLength();
            double kmPerDegree = 111.32; // Approximate km per degree
            return lengthDegrees * kmPerDegree;
        }
        return calculateDistanceKm();
    }

    /**
     * Check if the journey shows signs of potential fraud
     * @return true if fraud indicators are present
     */
    public boolean hasFraudIndicators() {
        if (fraudFlags != null && !fraudFlags.trim().isEmpty()) {
            return true;
        }
        
        // Check for impossible speeds
        if (averageSpeed != null && averageSpeed.compareTo(BigDecimal.valueOf(200.0)) > 0) {
            return true;
        }
        
        if (maxSpeed != null && maxSpeed.compareTo(BigDecimal.valueOf(250.0)) > 0) {
            return true;
        }
        
        // Check for teleportation (very high average speed over short time)
        Double durationHours = getJourneyDurationHours();
        if (durationHours != null && durationHours < 0.01 && // Less than 36 seconds
            distanceKm != null && distanceKm.compareTo(BigDecimal.valueOf(1.0)) > 0) { // More than 1 km
            return true;
        }
        
        return false;
    }

    /**
     * Add a fraud flag to this segment
     * @param flag the fraud flag to add
     */
    public void addFraudFlag(String flag) {
        if (fraudFlags == null || fraudFlags.trim().isEmpty()) {
            fraudFlags = flag;
        } else {
            fraudFlags += "," + flag;
        }
    }

    /**
     * Clear all fraud flags
     */
    public void clearFraudFlags() {
        fraudFlags = null;
    }

    /**
     * Check if the segment has good data quality
     * @return true if data quality score is above 0.8
     */
    public boolean hasGoodDataQuality() {
        return dataQualityScore != null && dataQualityScore.compareTo(BigDecimal.valueOf(0.8)) >= 0;
    }

    /**
     * Update data quality score based on GPS points and other factors
     */
    public void calculateDataQualityScore() {
        double score = 1.0;
        
        // Reduce score if insufficient GPS points
        if (gpsPointsCount != null) {
            if (gpsPointsCount < 5) {
                score -= 0.3;
            } else if (gpsPointsCount < 10) {
                score -= 0.1;
            }
        } else {
            score -= 0.2;
        }
        
        // Reduce score if journey duration is too short or too long
        Double durationHours = getJourneyDurationHours();
        if (durationHours != null) {
            if (durationHours < 0.01) { // Less than 36 seconds
                score -= 0.3;
            } else if (durationHours > 24) { // More than 24 hours
                score -= 0.2;
            }
        }
        
        // Reduce score if speed data is inconsistent
        if (averageSpeed != null && maxSpeed != null && minSpeed != null) {
            double speedRange = maxSpeed.subtract(minSpeed).doubleValue();
            if (speedRange > 100) { // Speed varies by more than 100 km/h
                score -= 0.2;
            }
        }
        
        // Ensure score is between 0 and 1
        score = Math.max(0.0, Math.min(1.0, score));
        this.dataQualityScore = BigDecimal.valueOf(score);
    }

    /**
     * Get formatted segment information
     * @return formatted string with segment details
     */
    public String getSegmentInfo() {
        return String.format("Segment %s: Vehicle %s in Zone %s - %s (%.2f km, %.1f min)", 
            segmentId != null ? segmentId.toString().substring(0, 8) : "NEW",
            vehicleId,
            tollZoneId != null ? tollZoneId.toString().substring(0, 8) : "UNKNOWN",
            status.getDisplayName(),
            distanceKm != null ? distanceKm.doubleValue() : 0.0,
            getJourneyDurationHours() != null ? getJourneyDurationHours() * 60 : 0.0
        );
    }

    /**
     * Cancel the route segment (mark as cancelled)
     */
    public void cancel() {
        this.status = SegmentStatus.CANCELLED;
    }

    /**
     * Mark the segment as having errors
     */
    public void markAsError() {
        this.status = SegmentStatus.ERROR;
    }

    /**
     * Get entry coordinates as a formatted string
     * @return formatted coordinate string
     */
    public String getEntryCoordinatesString() {
        if (entryPoint == null) {
            return "N/A";
        }
        return String.format("%.6f, %.6f", entryPoint.getY(), entryPoint.getX());
    }

    /**
     * Get exit coordinates as a formatted string
     * @return formatted coordinate string
     */
    public String getExitCoordinatesString() {
        if (exitPoint == null) {
            return "N/A";
        }
        return String.format("%.6f, %.6f", exitPoint.getY(), exitPoint.getX());
    }
}
