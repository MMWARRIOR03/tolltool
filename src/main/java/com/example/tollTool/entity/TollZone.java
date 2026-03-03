package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.Point;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * TollZone entity representing geographical toll collection zones with geofencing support.
 * Maps to the toll_zones table in the database with spatial polygon data.
 */
@Entity
@Table(name = "toll_zones", indexes = {
    @Index(name = "idx_toll_zones_active", columnList = "isActive"),
    @Index(name = "idx_toll_zones_road_type", columnList = "roadType"),
    @Index(name = "idx_toll_zones_zone_name", columnList = "zoneName")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollZone {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "zone_id")
    private UUID zoneId;

    @Column(name = "zone_name", length = 100, nullable = false)
    @NotBlank(message = "Zone name cannot be blank")
    @Size(max = 100, message = "Zone name cannot exceed 100 characters")
    private String zoneName;

    @Column(name = "zone_code", length = 20, unique = true)
    @Size(max = 20, message = "Zone code cannot exceed 20 characters")
    @Pattern(regexp = "^[A-Z0-9_]+$", message = "Zone code must contain only uppercase letters, numbers, and underscores")
    private String zoneCode;

    @Column(name = "description", length = 500)
    @Size(max = 500, message = "Description cannot exceed 500 characters")
    private String description;

    @Column(name = "geofence", columnDefinition = "geometry(Polygon,4326)")
    @NotNull(message = "Geofence polygon cannot be null")
    private Polygon geofence;

    @Column(name = "base_rate", precision = 10, scale = 2, nullable = false)
    @NotNull(message = "Base rate cannot be null")
    @DecimalMin(value = "0.0", message = "Base rate cannot be negative")
    @DecimalMax(value = "1000.0", message = "Base rate cannot exceed ₹1000 per km")
    private BigDecimal baseRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "road_type", nullable = false)
    @NotNull(message = "Road type cannot be null")
    private RoadType roadType;

    @Column(name = "max_speed_limit")
    @Min(value = 20, message = "Speed limit cannot be below 20 km/h")
    @Max(value = 200, message = "Speed limit cannot exceed 200 km/h")
    private Integer maxSpeedLimit;

    @Column(name = "is_active", nullable = false)
    @NotNull(message = "Active status cannot be null")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "priority", nullable = false)
    @NotNull(message = "Priority cannot be null")
    @Min(value = 1, message = "Priority must be at least 1")
    @Max(value = 10, message = "Priority cannot exceed 10")
    @Builder.Default
    private Integer priority = 5;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "created_by", length = 50)
    @Size(max = 50, message = "Created by cannot exceed 50 characters")
    private String createdBy;

    @Column(name = "updated_by", length = 50)
    @Size(max = 50, message = "Updated by cannot exceed 50 characters")
    private String updatedBy;

    /**
     * Check if a point is within this toll zone's geofence
     * @param point the GPS point to check
     * @return true if the point is within the toll zone
     */
    public boolean containsPoint(Point point) {
        if (geofence == null || point == null || !isActive) {
            return false;
        }
        return geofence.contains(point);
    }

    /**
     * Check if coordinates are within this toll zone
     * @param latitude the latitude coordinate
     * @param longitude the longitude coordinate
     * @return true if the coordinates are within the toll zone
     */
    public boolean containsCoordinates(double latitude, double longitude) {
        if (geofence == null || !isActive) {
            return false;
        }
        
        org.locationtech.jts.geom.GeometryFactory geometryFactory = 
            new org.locationtech.jts.geom.GeometryFactory(new org.locationtech.jts.geom.PrecisionModel(), 4326);
        
        Point point = geometryFactory.createPoint(
            new org.locationtech.jts.geom.Coordinate(longitude, latitude)
        );
        
        return geofence.contains(point);
    }

    /**
     * Calculate the area of the toll zone in square kilometers
     * @return area in square kilometers
     */
    public double getAreaSquareKm() {
        if (geofence == null) {
            return 0.0;
        }
        
        // Convert from square degrees to square kilometers (approximate)
        // This is a rough approximation - for precise calculations, use proper projection
        double areaSquareDegrees = geofence.getArea();
        double kmPerDegree = 111.32; // Approximate km per degree at equator
        return areaSquareDegrees * kmPerDegree * kmPerDegree;
    }

    /**
     * Get the centroid point of the toll zone
     * @return centroid point of the geofence polygon
     */
    public Point getCentroid() {
        if (geofence == null) {
            return null;
        }
        return geofence.getCentroid();
    }

    /**
     * Check if this toll zone overlaps with another toll zone
     * @param otherZone the other toll zone to check
     * @return true if the zones overlap
     */
    public boolean overlapsWith(TollZone otherZone) {
        if (geofence == null || otherZone == null || otherZone.geofence == null) {
            return false;
        }
        return geofence.intersects(otherZone.geofence);
    }

    /**
     * Calculate distance from a point to the nearest edge of this toll zone
     * @param point the point to measure distance from
     * @return distance in meters (approximate)
     */
    public double distanceToPoint(Point point) {
        if (geofence == null || point == null) {
            return Double.MAX_VALUE;
        }
        
        // Distance in degrees, convert to approximate meters
        double distanceDegrees = geofence.distance(point);
        double metersPerDegree = 111320.0; // Approximate meters per degree
        return distanceDegrees * metersPerDegree;
    }

    /**
     * Activate the toll zone for toll collection
     */
    public void activate() {
        this.isActive = true;
    }

    /**
     * Deactivate the toll zone
     */
    public void deactivate() {
        this.isActive = false;
    }

    /**
     * Update the base toll rate
     * @param newRate the new base rate
     */
    public void updateBaseRate(BigDecimal newRate) {
        if (newRate != null && newRate.compareTo(BigDecimal.ZERO) >= 0) {
            this.baseRate = newRate;
        }
    }

    /**
     * Get formatted zone information
     * @return formatted string with zone details
     */
    public String getZoneInfo() {
        return String.format("%s (%s) - %s - ₹%.2f/km - %s", 
            zoneName, 
            zoneCode != null ? zoneCode : "N/A",
            roadType.getDisplayName(),
            baseRate,
            isActive ? "Active" : "Inactive"
        );
    }

    /**
     * Check if the toll zone has valid geofence data
     * @return true if geofence is valid
     */
    public boolean hasValidGeofence() {
        return geofence != null && geofence.isValid() && !geofence.isEmpty();
    }

    /**
     * Get the number of vertices in the geofence polygon
     * @return number of vertices
     */
    public int getGeofenceVertexCount() {
        if (geofence == null) {
            return 0;
        }
        return geofence.getNumPoints();
    }

    /**
     * Check if this is a high-priority toll zone
     * @return true if priority is above 7
     */
    public boolean isHighPriority() {
        return priority != null && priority > 7;
    }

    /**
     * Get the toll rate per kilometer for this zone
     * @return base rate per kilometer
     */
    public BigDecimal getRatePerKm() {
        return baseRate;
    }
}