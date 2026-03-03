package com.example.tollTool.service;

import com.example.tollTool.entity.GeofenceViolationType;
import com.example.tollTool.entity.LocationData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Component for validating GPS coordinates against geofences and restricted areas.
 * Provides methods for coordinate validation and teleportation detection.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GeofenceValidator {

    private final GeometryFactory geometryFactory = new GeometryFactory();
    private final VehiclePenaltyService penaltyService;

    @Value("${toll.geofence.max-speed-kmh:250.0}")
    private double maxRealisticSpeedKmh;

    @Value("${toll.geofence.coordinate-precision-threshold:0.000001}")
    private double coordinatePrecisionThreshold;

    @Value("${toll.geofence.road-network-tolerance-meters:100.0}")
    private double roadNetworkToleranceMeters;

    // Cache for coordinate validation results to improve performance
    private final Map<String, Boolean> coordinateValidationCache = new ConcurrentHashMap<>();

    // Restricted areas with names (military bases, airports, etc.)
    private static final Map<String, Polygon> RESTRICTED_AREAS = Map.of(
        "Delhi Airport Restricted Zone", createPolygon(new double[][]{{77.08, 28.55}, {77.12, 28.55}, {77.12, 28.58}, {77.08, 28.58}, {77.08, 28.55}}),
        "Mumbai Airport Restricted Zone", createPolygon(new double[][]{{72.86, 19.08}, {72.90, 19.08}, {72.90, 19.12}, {72.86, 19.12}, {72.86, 19.08}}),
        "Bangalore Airport Restricted Zone", createPolygon(new double[][]{{77.68, 13.18}, {77.72, 13.18}, {77.72, 13.22}, {77.68, 13.22}, {77.68, 13.18}}),
        "Military Base Delhi", createPolygon(new double[][]{{77.20, 28.60}, {77.25, 28.60}, {77.25, 28.65}, {77.20, 28.65}, {77.20, 28.60}}),
        "Naval Base Mumbai", createPolygon(new double[][]{{72.82, 18.92}, {72.87, 18.92}, {72.87, 18.97}, {72.82, 18.97}, {72.82, 18.92}})
    );

    /**
     * Validate GPS coordinates for accuracy and legitimacy with violation recording
     * @param vehicleId the vehicle ID for violation tracking
     * @param coordinates the coordinates to validate
     * @return true if coordinates are valid
     */
    public boolean validateCoordinates(String vehicleId, Coordinate coordinates) {
        if (coordinates == null) {
            log.warn("Null coordinates provided for validation");
            return false;
        }

        // Check if coordinates are within India's geographical bounds
        if (!isWithinIndiaBounds(coordinates)) {
            log.warn("Coordinates outside India bounds: vehicleId={}, coordinates={}", vehicleId, coordinates);
            recordViolation(vehicleId, GeofenceViolationType.INVALID_COORDINATES, coordinates, 
                    "GPS coordinates are outside India's geographical boundaries", null);
            return false;
        }

        // Check if coordinates are in restricted areas
        String restrictedAreaName = getRestrictedAreaName(coordinates);
        if (restrictedAreaName != null) {
            log.warn("Coordinates in restricted area: vehicleId={}, area={}, coordinates={}", 
                    vehicleId, restrictedAreaName, coordinates);
            recordViolation(vehicleId, GeofenceViolationType.RESTRICTED_AREA_ENTRY, coordinates, 
                    "Vehicle entered restricted area: " + restrictedAreaName, restrictedAreaName);
            return false;
        }

        // Check for impossible precision (indicating potential spoofing)
        if (hasImpossiblePrecision(coordinates)) {
            log.warn("Coordinates have impossible precision: vehicleId={}, coordinates={}", vehicleId, coordinates);
            recordViolation(vehicleId, GeofenceViolationType.SUSPICIOUS_PRECISION, coordinates, 
                    "GPS coordinates show impossible precision, indicating potential spoofing", null);
            return false;
        }

        // Check if coordinates are near road network
        if (!isNearRoadNetwork(coordinates)) {
            log.warn("Coordinates not near road network: vehicleId={}, coordinates={}", vehicleId, coordinates);
            recordViolation(vehicleId, GeofenceViolationType.OFF_ROAD_COORDINATES, coordinates, 
                    "GPS coordinates are not near any known road network", null);
            return false;
        }

        return true;
    }

    /**
     * Legacy method for backward compatibility
     */
    public boolean validateCoordinates(Coordinate coordinates) {
        return validateCoordinates(null, coordinates);
    }

    /**
     * Detect teleportation between two location points with violation recording
     * @param previous the previous location data
     * @param current the current location data
     * @return true if teleportation is detected
     */
    public boolean detectTeleportation(LocationData previous, LocationData current) {
        if (previous == null || current == null) {
            return false;
        }

        if (previous.getTimestamp() == null || current.getTimestamp() == null) {
            return false;
        }

        // Calculate distance between points
        double distanceKm = current.calculateDistanceKm(previous);
        
        // Calculate time difference in hours
        long timeDiffSeconds = ChronoUnit.SECONDS.between(previous.getTimestamp(), current.getTimestamp());
        if (timeDiffSeconds <= 0) {
            return false;
        }

        double timeDiffHours = timeDiffSeconds / 3600.0;
        double calculatedSpeedKmh = distanceKm / timeDiffHours;

        // Check if calculated speed exceeds realistic limits
        boolean isTeleportation = calculatedSpeedKmh > maxRealisticSpeedKmh;

        if (isTeleportation) {
            log.warn("Teleportation detected: vehicleId={}, distance={} km, time={} hours, speed={} km/h",
                    current.getVehicleId(), distanceKm, timeDiffHours, calculatedSpeedKmh);
            
            Coordinate currentCoord = new Coordinate(
                current.getLongitude().doubleValue(),
                current.getLatitude().doubleValue()
            );
            
            recordViolation(current.getVehicleId(), GeofenceViolationType.TELEPORTATION_DETECTED, 
                    currentCoord, 
                    String.format("Teleportation detected: %.2f km in %.2f hours (%.2f km/h)", 
                            distanceKm, timeDiffHours, calculatedSpeedKmh), 
                    null);
        }

        return isTeleportation;
    }

    /**
     * Check if coordinates are within India's geographical bounds
     * @param coordinates the coordinates to check
     * @return true if within bounds
     */
    public boolean isWithinIndiaBounds(Coordinate coordinates) {
        double lat = coordinates.y;
        double lon = coordinates.x;

        // India's approximate geographical bounds
        return lat >= 6.0 && lat <= 37.6 && lon >= 68.0 && lon <= 97.25;
    }

    /**
     * Check if coordinates are in a restricted area
     * @param coordinates the coordinates to check
     * @return true if in restricted area
     */
    public boolean isInRestrictedArea(Coordinate coordinates) {
        return getRestrictedAreaName(coordinates) != null;
    }

    /**
     * Get the name of the restricted area if coordinates are within one
     * @param coordinates the coordinates to check
     * @return name of restricted area or null if not in any restricted area
     */
    public String getRestrictedAreaName(Coordinate coordinates) {
        Point point = geometryFactory.createPoint(coordinates);
        
        for (Map.Entry<String, Polygon> entry : RESTRICTED_AREAS.entrySet()) {
            if (entry.getValue().contains(point)) {
                return entry.getKey();
            }
        }
        
        return null;
    }

    /**
     * Check if coordinates have impossible precision (indicating potential spoofing)
     * @param coordinates the coordinates to check
     * @return true if precision is suspiciously high
     */
    public boolean hasImpossiblePrecision(Coordinate coordinates) {
        // Check if coordinates are exactly on grid points (suspicious)
        double latFraction = coordinates.y - Math.floor(coordinates.y);
        double lonFraction = coordinates.x - Math.floor(coordinates.x);

        // Check for perfect decimal values (e.g., exactly 0.5, 0.25, etc.)
        double[] suspiciousValues = {0.0, 0.25, 0.5, 0.75, 1.0};
        
        for (double value : suspiciousValues) {
            if (Math.abs(latFraction - value) < coordinatePrecisionThreshold ||
                Math.abs(lonFraction - value) < coordinatePrecisionThreshold) {
                return true;
            }
        }

        return false;
    }

    /**
     * Validate a sequence of coordinates for consistency
     * @param locations list of location data points
     * @return true if sequence is consistent
     */
    public boolean validateCoordinateSequence(List<LocationData> locations) {
        if (locations == null || locations.size() < 2) {
            return true;
        }

        for (int i = 1; i < locations.size(); i++) {
            LocationData previous = locations.get(i - 1);
            LocationData current = locations.get(i);

            // Check for teleportation
            if (detectTeleportation(previous, current)) {
                return false;
            }

            // Check individual coordinate validity
            Coordinate currentCoord = new Coordinate(
                current.getLongitude().doubleValue(),
                current.getLatitude().doubleValue()
            );

            if (!validateCoordinates(currentCoord)) {
                return false;
            }
        }

        return true;
    }

    /**
     * Calculate the maximum realistic distance that could be traveled in the given time
     * @param timeDiffSeconds time difference in seconds
     * @return maximum realistic distance in kilometers
     */
    public double calculateMaxRealisticDistance(long timeDiffSeconds) {
        double timeDiffHours = timeDiffSeconds / 3600.0;
        return maxRealisticSpeedKmh * timeDiffHours;
    }

    /**
     * Check if a coordinate is near a known road network
     * This implementation uses caching and simplified road network validation
     * @param coordinates the coordinates to check
     * @return true if near a road
     */
    public boolean isNearRoadNetwork(Coordinate coordinates) {
        String cacheKey = String.format("%.6f,%.6f", coordinates.x, coordinates.y);
        
        // Check cache first
        Boolean cachedResult = coordinateValidationCache.get(cacheKey);
        if (cachedResult != null) {
            return cachedResult;
        }

        boolean isNearRoad = performRoadNetworkValidation(coordinates);
        
        // Cache the result (with size limit to prevent memory issues)
        if (coordinateValidationCache.size() < 10000) {
            coordinateValidationCache.put(cacheKey, isNearRoad);
        }
        
        return isNearRoad;
    }

    /**
     * Perform actual road network validation
     * In production, this would integrate with mapping services like Google Maps or OpenStreetMap
     */
    private boolean performRoadNetworkValidation(Coordinate coordinates) {
        // Simplified validation - check if coordinates are in known highway corridors
        // This is a basic implementation that would be replaced with actual mapping service integration
        
        // Major highway corridors in India (simplified bounding boxes)
        if (isInHighwayCorridor(coordinates, 77.0, 77.5, 28.4, 28.8)) { // Delhi-NCR
            return true;
        }
        if (isInHighwayCorridor(coordinates, 72.7, 73.1, 18.9, 19.3)) { // Mumbai
            return true;
        }
        if (isInHighwayCorridor(coordinates, 77.4, 77.8, 12.8, 13.2)) { // Bangalore
            return true;
        }
        if (isInHighwayCorridor(coordinates, 80.1, 80.4, 13.0, 13.2)) { // Chennai
            return true;
        }
        if (isInHighwayCorridor(coordinates, 88.2, 88.5, 22.4, 22.7)) { // Kolkata
            return true;
        }
        
        // For coordinates outside major cities, apply more lenient validation
        // In production, this would use actual road network data
        return isLikelyOnRoad(coordinates);
    }

    /**
     * Check if coordinates are within a highway corridor
     */
    private boolean isInHighwayCorridor(Coordinate coord, double minLon, double maxLon, double minLat, double maxLat) {
        return coord.x >= minLon && coord.x <= maxLon && coord.y >= minLat && coord.y <= maxLat;
    }

    /**
     * Apply heuristic to determine if coordinates are likely on a road
     * This is a simplified implementation for demonstration
     */
    private boolean isLikelyOnRoad(Coordinate coordinates) {
        // Basic heuristic: if coordinates are not in water bodies or extreme terrain
        // In production, this would use actual geographic data
        
        // Exclude obvious water bodies (simplified)
        if (isInWaterBody(coordinates)) {
            return false;
        }
        
        // Exclude extreme terrain (simplified)
        if (isInExtremeterrain(coordinates)) {
            return false;
        }
        
        // Default to true for other areas (would be more sophisticated in production)
        return true;
    }

    /**
     * Check if coordinates are in a water body (simplified implementation)
     */
    private boolean isInWaterBody(Coordinate coordinates) {
        // Simplified check for major water bodies
        // Arabian Sea
        if (coordinates.x >= 68.0 && coordinates.x <= 72.0 && coordinates.y >= 15.0 && coordinates.y <= 25.0) {
            return true;
        }
        // Bay of Bengal
        if (coordinates.x >= 85.0 && coordinates.x <= 95.0 && coordinates.y >= 10.0 && coordinates.y <= 22.0) {
            return true;
        }
        return false;
    }

    /**
     * Check if coordinates are in extreme terrain (simplified implementation)
     */
    private boolean isInExtremeterrain(Coordinate coordinates) {
        // Simplified check for extreme terrain like high mountains
        // Himalayas (very simplified)
        if (coordinates.y >= 30.0 && coordinates.y <= 37.0) {
            return false; // Assume roads exist even in mountainous areas
        }
        return false;
    }

    /**
     * Record a geofence violation
     */
    private void recordViolation(String vehicleId, GeofenceViolationType violationType, 
                                Coordinate coordinates, String description, String restrictedAreaName) {
        if (vehicleId != null && penaltyService != null) {
            try {
                penaltyService.recordViolation(vehicleId, violationType, 
                        BigDecimal.valueOf(coordinates.y), BigDecimal.valueOf(coordinates.x), 
                        description, restrictedAreaName);
            } catch (Exception e) {
                log.error("Failed to record violation for vehicle {}: {}", vehicleId, e.getMessage());
            }
        }
    }

    /**
     * Detect coordinate duplication (multiple vehicles reporting same coordinates)
     */
    public boolean detectCoordinateDuplication(String vehicleId, Coordinate coordinates, 
                                             List<LocationData> recentLocations) {
        if (recentLocations == null || recentLocations.isEmpty()) {
            return false;
        }

        int duplicateCount = 0;
        double tolerance = 0.00001; // ~1 meter tolerance

        for (LocationData location : recentLocations) {
            if (!location.getVehicleId().equals(vehicleId)) {
                double latDiff = Math.abs(location.getLatitude().doubleValue() - coordinates.y);
                double lonDiff = Math.abs(location.getLongitude().doubleValue() - coordinates.x);
                
                if (latDiff < tolerance && lonDiff < tolerance) {
                    duplicateCount++;
                }
            }
        }

        boolean isDuplicate = duplicateCount >= 2; // 2 or more other vehicles at same location

        if (isDuplicate) {
            log.warn("Coordinate duplication detected: vehicleId={}, coordinates={}, duplicates={}", 
                    vehicleId, coordinates, duplicateCount);
            recordViolation(vehicleId, GeofenceViolationType.COORDINATE_DUPLICATION, coordinates, 
                    String.format("Multiple vehicles (%d) reporting identical coordinates", duplicateCount + 1), 
                    null);
        }

        return isDuplicate;
    }

    /**
     * Validate vehicle access to specific toll zones
     */
    public boolean validateZoneAccess(String vehicleId, String zoneId, Coordinate coordinates) {
        // Check if vehicle is blacklisted
        if (penaltyService != null && penaltyService.isVehicleBlacklisted(vehicleId)) {
            log.warn("Blacklisted vehicle attempting zone access: vehicleId={}, zoneId={}", vehicleId, zoneId);
            recordViolation(vehicleId, GeofenceViolationType.UNAUTHORIZED_ZONE_ACCESS, coordinates, 
                    "Blacklisted vehicle attempting to access toll zone: " + zoneId, null);
            return false;
        }

        // Additional zone-specific validation could be added here
        return true;
    }

    /**
     * Clear coordinate validation cache
     */
    public void clearValidationCache() {
        coordinateValidationCache.clear();
        log.info("Coordinate validation cache cleared");
    }

    /**
     * Get cache statistics
     */
    public Map<String, Object> getCacheStatistics() {
        return Map.of(
            "cacheSize", coordinateValidationCache.size(),
            "maxCacheSize", 10000
        );
    }

    /**
     * Create a polygon from coordinate array
     * @param coords array of [longitude, latitude] pairs
     * @return Polygon geometry
     */
    private static Polygon createPolygon(double[][] coords) {
        GeometryFactory factory = new GeometryFactory();
        Coordinate[] coordinates = new Coordinate[coords.length];
        for (int i = 0; i < coords.length; i++) {
            coordinates[i] = new Coordinate(coords[i][0], coords[i][1]);
        }
        return factory.createPolygon(coordinates);
    }

    /**
     * Get distance between two coordinates using Haversine formula
     * @param coord1 first coordinate
     * @param coord2 second coordinate
     * @return distance in kilometers
     */
    public double calculateDistance(Coordinate coord1, Coordinate coord2) {
        double lat1Rad = Math.toRadians(coord1.y);
        double lon1Rad = Math.toRadians(coord1.x);
        double lat2Rad = Math.toRadians(coord2.y);
        double lon2Rad = Math.toRadians(coord2.x);

        double deltaLat = lat2Rad - lat1Rad;
        double deltaLon = lon2Rad - lon1Rad;

        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2) +
                   Math.cos(lat1Rad) * Math.cos(lat2Rad) *
                   Math.sin(deltaLon / 2) * Math.sin(deltaLon / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        
        // Earth's radius in kilometers
        return 6371.0 * c;
    }
}