package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Service for GPS data validation and accuracy checking.
 * Provides methods to validate location data integrity and detect anomalies.
 */
@Service
@Slf4j
public class GPSValidationService {

    // Constants for validation thresholds
    private static final BigDecimal MAX_ACCURACY_METERS = BigDecimal.valueOf(10.0);
    private static final int MIN_SATELLITES = 4;
    private static final BigDecimal MAX_HIGHWAY_SPEED_KMH = BigDecimal.valueOf(200.0);
    private static final BigDecimal MAX_REALISTIC_SPEED_KMH = BigDecimal.valueOf(300.0);
    private static final double MAX_TELEPORTATION_SPEED_KMH = 250.0;
    
    // India's geographical bounds
    private static final BigDecimal MIN_LATITUDE = BigDecimal.valueOf(6.0);
    private static final BigDecimal MAX_LATITUDE = BigDecimal.valueOf(37.6);
    private static final BigDecimal MIN_LONGITUDE = BigDecimal.valueOf(68.0);
    private static final BigDecimal MAX_LONGITUDE = BigDecimal.valueOf(97.25);

    /**
     * Comprehensive validation of GPS location data
     * @param locationData the location data to validate
     * @return validation result with details
     */
    public GPSValidationResult validateLocationData(LocationData locationData) {
        GPSValidationResult result = new GPSValidationResult();
        result.setLocationId(locationData.getLocationId());
        result.setVehicleId(locationData.getVehicleId());
        
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        // Validate coordinates
        if (!isValidCoordinates(locationData.getLatitude(), locationData.getLongitude())) {
            errors.add("Coordinates are outside India's geographical bounds");
        }

        // Validate timestamp
        if (!isValidTimestamp(locationData.getTimestamp())) {
            errors.add("Timestamp is invalid (future date or null)");
        }

        // Validate accuracy
        if (!hasAcceptableAccuracy(locationData)) {
            warnings.add("GPS accuracy is poor (>" + MAX_ACCURACY_METERS + " meters)");
        }

        // Validate satellite count
        if (!hasSufficientSatellites(locationData)) {
            warnings.add("Insufficient satellite coverage (<" + MIN_SATELLITES + " satellites)");
        }

        // Validate speed
        if (hasAnomalousSpeed(locationData)) {
            errors.add("Speed exceeds realistic limits (>" + MAX_REALISTIC_SPEED_KMH + " km/h)");
        } else if (hasHighwaySpeedViolation(locationData)) {
            warnings.add("Speed exceeds highway limits (>" + MAX_HIGHWAY_SPEED_KMH + " km/h)");
        }

        // Validate altitude if present
        if (locationData.getAltitude() != null && !isValidAltitude(locationData.getAltitude())) {
            warnings.add("Altitude is outside realistic range");
        }

        // Validate heading if present
        if (locationData.getHeading() != null && !isValidHeading(locationData.getHeading())) {
            errors.add("Heading is outside valid range (0-360 degrees)");
        }

        result.setErrors(errors);
        result.setWarnings(warnings);
        result.setValid(errors.isEmpty());
        result.setReliable(errors.isEmpty() && warnings.isEmpty());

        return result;
    }

    /**
     * Validate coordinates are within India's geographical bounds
     */
    public boolean isValidCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            return false;
        }

        return latitude.compareTo(MIN_LATITUDE) >= 0 && 
               latitude.compareTo(MAX_LATITUDE) <= 0 &&
               longitude.compareTo(MIN_LONGITUDE) >= 0 && 
               longitude.compareTo(MAX_LONGITUDE) <= 0;
    }

    /**
     * Check if timestamp is valid (not null and not in future)
     */
    public boolean isValidTimestamp(LocalDateTime timestamp) {
        if (timestamp == null) {
            return false;
        }
        return !timestamp.isAfter(LocalDateTime.now().plusMinutes(5)); // Allow 5 minutes tolerance
    }

    /**
     * Check if GPS accuracy is acceptable for toll calculation
     */
    public boolean hasAcceptableAccuracy(LocationData locationData) {
        return locationData.getAccuracy() != null && 
               locationData.getAccuracy().compareTo(MAX_ACCURACY_METERS) <= 0;
    }

    /**
     * Check if satellite coverage is sufficient
     */
    public boolean hasSufficientSatellites(LocationData locationData) {
        return locationData.getSatellites() != null && 
               locationData.getSatellites() >= MIN_SATELLITES;
    }

    /**
     * Check if speed indicates potential fraud (impossible speed)
     */
    public boolean hasAnomalousSpeed(LocationData locationData) {
        return locationData.getSpeed() != null && 
               locationData.getSpeed().compareTo(MAX_REALISTIC_SPEED_KMH) > 0;
    }

    /**
     * Check if speed exceeds highway speed limits
     */
    public boolean hasHighwaySpeedViolation(LocationData locationData) {
        return locationData.getSpeed() != null && 
               locationData.getSpeed().compareTo(MAX_HIGHWAY_SPEED_KMH) > 0;
    }

    /**
     * Validate altitude is within realistic range
     */
    public boolean isValidAltitude(BigDecimal altitude) {
        return altitude.compareTo(BigDecimal.valueOf(-500.0)) >= 0 && 
               altitude.compareTo(BigDecimal.valueOf(9000.0)) <= 0;
    }

    /**
     * Validate heading is within valid range (0-360 degrees)
     */
    public boolean isValidHeading(BigDecimal heading) {
        return heading.compareTo(BigDecimal.ZERO) >= 0 && 
               heading.compareTo(BigDecimal.valueOf(360.0)) <= 0;
    }

    /**
     * Detect potential teleportation between two location points
     */
    public boolean detectTeleportation(LocationData previousLocation, LocationData currentLocation) {
        if (previousLocation == null || currentLocation == null) {
            return false;
        }

        return currentLocation.detectTeleportation(previousLocation, MAX_TELEPORTATION_SPEED_KMH);
    }

    /**
     * Validate a sequence of location data points for consistency
     */
    public List<GPSValidationResult> validateLocationSequence(List<LocationData> locationSequence) {
        List<GPSValidationResult> results = new ArrayList<>();
        
        for (int i = 0; i < locationSequence.size(); i++) {
            LocationData current = locationSequence.get(i);
            GPSValidationResult result = validateLocationData(current);
            
            // Check for teleportation if not the first point
            if (i > 0) {
                LocationData previous = locationSequence.get(i - 1);
                if (detectTeleportation(previous, current)) {
                    result.getErrors().add("Potential teleportation detected from previous location");
                    result.setValid(false);
                }
                
                // Check for timestamp ordering
                if (current.getTimestamp().isBefore(previous.getTimestamp())) {
                    result.getErrors().add("Timestamp is earlier than previous location");
                    result.setValid(false);
                }
            }
            
            results.add(result);
        }
        
        return results;
    }

    /**
     * Calculate data quality score for location data
     * @param locationData the location data to score
     * @return quality score from 0.0 (poor) to 1.0 (excellent)
     */
    public double calculateDataQualityScore(LocationData locationData) {
        double score = 1.0;
        
        // Accuracy penalty
        if (locationData.getAccuracy() != null) {
            double accuracyMeters = locationData.getAccuracy().doubleValue();
            if (accuracyMeters > 10.0) {
                score -= Math.min(0.3, (accuracyMeters - 10.0) / 50.0);
            }
        } else {
            score -= 0.2; // No accuracy data
        }
        
        // Satellite count penalty
        if (locationData.getSatellites() != null) {
            int satellites = locationData.getSatellites();
            if (satellites < 4) {
                score -= 0.3;
            } else if (satellites < 6) {
                score -= 0.1;
            }
        } else {
            score -= 0.2; // No satellite data
        }
        
        // Speed validation
        if (hasAnomalousSpeed(locationData)) {
            score -= 0.4;
        } else if (hasHighwaySpeedViolation(locationData)) {
            score -= 0.1;
        }
        
        // Coordinate validation
        if (!isValidCoordinates(locationData.getLatitude(), locationData.getLongitude())) {
            score -= 0.5;
        }
        
        // Timestamp validation
        if (!isValidTimestamp(locationData.getTimestamp())) {
            score -= 0.3;
        }
        
        return Math.max(0.0, score);
    }

    /**
     * Check if location data meets minimum requirements for toll calculation
     */
    public boolean meetsMinimumRequirements(LocationData locationData) {
        return isValidCoordinates(locationData.getLatitude(), locationData.getLongitude()) &&
               isValidTimestamp(locationData.getTimestamp()) &&
               !hasAnomalousSpeed(locationData) &&
               locationData.getIsValid();
    }

    /**
     * Filter location data sequence to remove invalid points
     */
    public List<LocationData> filterValidLocationData(List<LocationData> locationSequence) {
        List<LocationData> validData = new ArrayList<>();
        
        for (LocationData location : locationSequence) {
            if (meetsMinimumRequirements(location)) {
                validData.add(location);
            } else {
                log.warn("Filtering out invalid location data for vehicle {}: {}", 
                        location.getVehicleId(), location.getLocationId());
            }
        }
        
        return validData;
    }

    /**
     * Calculate average data quality for a sequence of location data
     */
    public double calculateAverageDataQuality(List<LocationData> locationSequence) {
        if (locationSequence.isEmpty()) {
            return 0.0;
        }
        
        double totalScore = locationSequence.stream()
                .mapToDouble(this::calculateDataQualityScore)
                .sum();
        
        return totalScore / locationSequence.size();
    }

    /**
     * Result class for GPS validation
     */
    public static class GPSValidationResult {
        private Object locationId;
        private String vehicleId;
        private boolean valid;
        private boolean reliable;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();

        // Getters and setters
        public Object getLocationId() { return locationId; }
        public void setLocationId(Object locationId) { this.locationId = locationId; }
        
        public String getVehicleId() { return vehicleId; }
        public void setVehicleId(String vehicleId) { this.vehicleId = vehicleId; }
        
        public boolean isValid() { return valid; }
        public void setValid(boolean valid) { this.valid = valid; }
        
        public boolean isReliable() { return reliable; }
        public void setReliable(boolean reliable) { this.reliable = reliable; }
        
        public List<String> getErrors() { return errors; }
        public void setErrors(List<String> errors) { this.errors = errors; }
        
        public List<String> getWarnings() { return warnings; }
        public void setWarnings(List<String> warnings) { this.warnings = warnings; }
    }
}