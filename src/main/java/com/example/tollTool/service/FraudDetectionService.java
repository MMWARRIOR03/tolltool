package com.example.tollTool.service;

import com.example.tollTool.dto.FraudAnalysisResult;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.FraudAlertRepository;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for detecting fraud in GPS location data and vehicle behavior.
 * Implements various anomaly detection algorithms to identify suspicious patterns.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FraudDetectionService {

    private final FraudAlertRepository fraudAlertRepository;
    private final LocationDataRepository locationDataRepository;
    private final VehicleRepository vehicleRepository;
    private final FraudEventPublisher fraudEventPublisher;

    // Configuration parameters
    @Value("${toll.fraud.max-highway-speed:200.0}")
    private double maxHighwaySpeedKmh;

    @Value("${toll.fraud.max-city-speed:80.0}")
    private double maxCitySpeedKmh;

    @Value("${toll.fraud.teleportation-threshold:50.0}")
    private double teleportationThresholdKm;

    @Value("${toll.fraud.duplicate-coordinate-threshold:10}")
    private int duplicateCoordinateThreshold;

    @Value("${toll.fraud.analysis-window-hours:24}")
    private int analysisWindowHours;

    @Value("${toll.fraud.min-reporting-interval-seconds:5}")
    private int minReportingIntervalSeconds;

    @Value("${toll.fraud.max-reporting-interval-seconds:300}")
    private int maxReportingIntervalSeconds;

    /**
     * Analyze location data for potential fraud
     * @param locationData the GPS location data to analyze
     * @return fraud analysis result
     */
    @Transactional
    public FraudAnalysisResult analyzeLocationData(LocationData locationData) {
        log.debug("Analyzing location data for fraud: vehicleId={}, coordinates={}", 
                 locationData.getVehicleId(), locationData.getCoordinatesString());

        FraudAnalysisResult.FraudAnalysisResultBuilder resultBuilder = FraudAnalysisResult.builder()
                .fraudDetected(false)
                .detectedFraudTypes(new ArrayList<>())
                .analysisDetails(new HashMap<>())
                .metadata(new HashMap<>());

        List<FraudType> detectedFrauds = new ArrayList<>();
        Map<FraudType, String> analysisDetails = new HashMap<>();
        int maxSeverity = 1;

        // 1. Speed anomaly detection
        if (detectSpeedAnomaly(locationData)) {
            detectedFrauds.add(FraudType.SPEED_ANOMALY);
            analysisDetails.put(FraudType.SPEED_ANOMALY, 
                String.format("Speed %.2f km/h exceeds maximum allowed %.2f km/h", 
                             locationData.getSpeed().doubleValue(), maxHighwaySpeedKmh));
            maxSeverity = Math.max(maxSeverity, 8);
        }

        // 2. Teleportation detection
        List<LocationData> recentLocations = getRecentLocationHistory(locationData.getVehicleId(), 5);
        if (!recentLocations.isEmpty()) {
            LocationData previousLocation = recentLocations.get(0);
            if (detectTeleportation(previousLocation, locationData)) {
                detectedFrauds.add(FraudType.TELEPORTATION);
                double distance = locationData.calculateDistanceKm(previousLocation);
                analysisDetails.put(FraudType.TELEPORTATION,
                    String.format("Vehicle moved %.2f km in impossible time frame", distance));
                maxSeverity = Math.max(maxSeverity, 9);
            }
        }

        // 3. GPS spoofing detection
        if (detectGPSSpoofing(locationData, recentLocations)) {
            detectedFrauds.add(FraudType.GPS_SPOOFING);
            analysisDetails.put(FraudType.GPS_SPOOFING,
                "GPS coordinates show patterns consistent with spoofing");
            maxSeverity = Math.max(maxSeverity, 10);
        }

        // 4. Coordinate duplication detection
        if (detectCoordinateDuplication(locationData)) {
            detectedFrauds.add(FraudType.COORDINATE_DUPLICATION);
            analysisDetails.put(FraudType.COORDINATE_DUPLICATION,
                "Multiple vehicles reporting identical coordinates");
            maxSeverity = Math.max(maxSeverity, 7);
        }

        // 5. Invalid coordinates detection
        if (detectInvalidCoordinates(locationData)) {
            detectedFrauds.add(FraudType.INVALID_COORDINATES);
            analysisDetails.put(FraudType.INVALID_COORDINATES,
                "Coordinates are outside valid geographical bounds");
            maxSeverity = Math.max(maxSeverity, 6);
        }

        // 6. Reporting anomaly detection
        if (detectReportingAnomaly(locationData, recentLocations)) {
            detectedFrauds.add(FraudType.REPORTING_ANOMALY);
            analysisDetails.put(FraudType.REPORTING_ANOMALY,
                "Suspicious patterns in location reporting frequency");
            maxSeverity = Math.max(maxSeverity, 5);
        }

        // Build final result
        boolean fraudDetected = !detectedFrauds.isEmpty();
        BigDecimal confidence = calculateConfidence(detectedFrauds, analysisDetails);

        FraudAnalysisResult result = resultBuilder
                .fraudDetected(fraudDetected)
                .detectedFraudTypes(detectedFrauds)
                .severityScore(maxSeverity)
                .analysisDetails(analysisDetails)
                .confidence(confidence)
                .evidence(buildEvidence(locationData, analysisDetails))
                .recommendedAction(determineRecommendedAction(detectedFrauds, maxSeverity))
                .build();

        // Create fraud alert if fraud is detected
        if (fraudDetected) {
            createFraudAlert(locationData, result);
        }

        log.info("Fraud analysis completed: vehicleId={}, fraudDetected={}, severity={}", 
                locationData.getVehicleId(), fraudDetected, maxSeverity);

        return result;
    }

    /**
     * Detect speed anomalies in location data
     * @param locationData the location data to check
     * @return true if speed anomaly is detected
     */
    public boolean detectSpeedAnomaly(LocationData locationData) {
        if (locationData.getSpeed() == null) {
            return false;
        }

        double speed = locationData.getSpeed().doubleValue();
        
        // Check against maximum highway speed
        if (speed > maxHighwaySpeedKmh) {
            log.warn("Speed anomaly detected: vehicleId={}, speed={} km/h", 
                    locationData.getVehicleId(), speed);
            return true;
        }

        return false;
    }

    /**
     * Detect teleportation between two location points
     * @param previousLocation the previous location
     * @param currentLocation the current location
     * @return true if teleportation is detected
     */
    public boolean detectTeleportation(LocationData previousLocation, LocationData currentLocation) {
        if (previousLocation == null || currentLocation == null) {
            return false;
        }

        double distance = currentLocation.calculateDistanceKm(previousLocation);
        long timeDiffSeconds = ChronoUnit.SECONDS.between(
            previousLocation.getTimestamp(), currentLocation.getTimestamp());

        if (timeDiffSeconds <= 0) {
            return false;
        }

        double timeDiffHours = timeDiffSeconds / 3600.0;
        double calculatedSpeed = distance / timeDiffHours;

        boolean isTeleportation = distance > teleportationThresholdKm && 
                                 calculatedSpeed > maxHighwaySpeedKmh;

        if (isTeleportation) {
            log.warn("Teleportation detected: vehicleId={}, distance={} km, time={} seconds, speed={} km/h",
                    currentLocation.getVehicleId(), distance, timeDiffSeconds, calculatedSpeed);
        }

        return isTeleportation;
    }

    /**
     * Detect GPS spoofing patterns
     * @param locationData current location data
     * @param recentLocations recent location history
     * @return true if GPS spoofing is detected
     */
    public boolean detectGPSSpoofing(LocationData locationData, List<LocationData> recentLocations) {
        if (recentLocations.size() < 3) {
            return false;
        }

        // Check for perfect straight line movement (unlikely in real driving)
        if (detectPerfectLinearMovement(locationData, recentLocations)) {
            return true;
        }

        // Check for impossible precision in coordinates
        if (detectImpossiblePrecision(locationData)) {
            return true;
        }

        // Check for satellite count anomalies
        if (detectSatelliteAnomalies(locationData, recentLocations)) {
            return true;
        }

        return false;
    }

    /**
     * Detect coordinate duplication across multiple vehicles
     * @param locationData the location data to check
     * @return true if coordinate duplication is detected
     */
    public boolean detectCoordinateDuplication(LocationData locationData) {
        LocalDateTime timeWindow = locationData.getTimestamp().minusMinutes(5);
        
        List<LocationData> duplicateLocations = locationDataRepository
            .findByLatitudeAndLongitudeAndTimestampAfter(
                locationData.getLatitude(), 
                locationData.getLongitude(), 
                timeWindow);

        // Remove the current location from the list
        duplicateLocations = duplicateLocations.stream()
            .filter(loc -> !loc.getVehicleId().equals(locationData.getVehicleId()))
            .collect(Collectors.toList());

        boolean isDuplicate = duplicateLocations.size() >= duplicateCoordinateThreshold;

        if (isDuplicate) {
            log.warn("Coordinate duplication detected: coordinates={}, duplicateCount={}", 
                    locationData.getCoordinatesString(), duplicateLocations.size());
        }

        return isDuplicate;
    }

    /**
     * Detect invalid coordinates
     * @param locationData the location data to check
     * @return true if coordinates are invalid
     */
    public boolean detectInvalidCoordinates(LocationData locationData) {
        if (locationData.getLatitude() == null || locationData.getLongitude() == null) {
            return true;
        }

        double lat = locationData.getLatitude().doubleValue();
        double lon = locationData.getLongitude().doubleValue();

        // Check India's geographical bounds
        boolean isOutOfBounds = lat < 6.0 || lat > 37.6 || lon < 68.0 || lon > 97.25;

        if (isOutOfBounds) {
            log.warn("Invalid coordinates detected: vehicleId={}, coordinates={}", 
                    locationData.getVehicleId(), locationData.getCoordinatesString());
        }

        return isOutOfBounds;
    }

    /**
     * Detect reporting anomalies in location data frequency
     * @param locationData current location data
     * @param recentLocations recent location history
     * @return true if reporting anomaly is detected
     */
    public boolean detectReportingAnomaly(LocationData locationData, List<LocationData> recentLocations) {
        if (recentLocations.size() < 2) {
            return false;
        }

        // Calculate reporting intervals
        List<Long> intervals = new ArrayList<>();
        for (int i = 0; i < recentLocations.size() - 1; i++) {
            long interval = ChronoUnit.SECONDS.between(
                recentLocations.get(i + 1).getTimestamp(),
                recentLocations.get(i).getTimestamp());
            intervals.add(interval);
        }

        // Check for too frequent reporting (potential spam)
        boolean tooFrequent = intervals.stream()
            .anyMatch(interval -> interval < minReportingIntervalSeconds);

        // Check for too infrequent reporting (potential data loss)
        boolean tooInfrequent = intervals.stream()
            .anyMatch(interval -> interval > maxReportingIntervalSeconds);

        return tooFrequent || tooInfrequent;
    }

    /**
     * Flag a vehicle as suspicious for manual review
     * @param vehicleId the vehicle ID to flag
     * @param fraudType the type of fraud detected
     */
    @Transactional
    public void flagSuspiciousVehicle(String vehicleId, FraudType fraudType) {
        log.warn("Flagging suspicious vehicle: vehicleId={}, fraudType={}", vehicleId, fraudType);

        // Check if vehicle exists and update status if needed
        vehicleRepository.findById(vehicleId).ifPresent(vehicle -> {
            if (fraudType == FraudType.GPS_SPOOFING || fraudType == FraudType.TELEPORTATION) {
                // Suspend vehicle for serious fraud types
                vehicle.suspend();
                vehicleRepository.save(vehicle);
                log.info("Vehicle suspended due to fraud: vehicleId={}", vehicleId);
            }
        });

        // Create a general fraud alert
        FraudAlert alert = FraudAlert.builder()
            .vehicleId(vehicleId)
            .fraudType(fraudType)
            .severity(8)
            .description("Vehicle flagged for suspicious activity")
            .detectedAt(LocalDateTime.now())
            .build();

        fraudAlertRepository.save(alert);
    }

    // Helper methods

    private List<LocationData> getRecentLocationHistory(String vehicleId, int limit) {
        return locationDataRepository.findByVehicleIdOrderByTimestampDesc(
            vehicleId, PageRequest.of(0, limit)).getContent();
    }

    private boolean detectPerfectLinearMovement(LocationData current, List<LocationData> recent) {
        if (recent.size() < 3) return false;

        // Check if last 3 points form a perfect straight line
        LocationData p1 = recent.get(2);
        LocationData p2 = recent.get(1);
        LocationData p3 = current;

        // Calculate cross product to check collinearity
        double crossProduct = (p2.getLatitude().doubleValue() - p1.getLatitude().doubleValue()) *
                             (p3.getLongitude().doubleValue() - p1.getLongitude().doubleValue()) -
                             (p2.getLongitude().doubleValue() - p1.getLongitude().doubleValue()) *
                             (p3.getLatitude().doubleValue() - p1.getLatitude().doubleValue());

        // If cross product is very close to zero, points are collinear
        return Math.abs(crossProduct) < 0.000001;
    }

    private boolean detectImpossiblePrecision(LocationData locationData) {
        // Check if coordinates have too many decimal places (indicating artificial precision)
        String latStr = locationData.getLatitude().toString();
        String lonStr = locationData.getLongitude().toString();

        int latDecimals = latStr.contains(".") ? latStr.split("\\.")[1].length() : 0;
        int lonDecimals = lonStr.contains(".") ? lonStr.split("\\.")[1].length() : 0;

        // GPS typically provides 6-8 decimal places of meaningful precision
        return latDecimals > 10 || lonDecimals > 10;
    }

    private boolean detectSatelliteAnomalies(LocationData current, List<LocationData> recent) {
        if (current.getSatellites() == null) return false;

        // Check for impossible satellite count
        if (current.getSatellites() > 32 || current.getSatellites() < 0) {
            return true;
        }

        // Check for sudden dramatic changes in satellite count
        if (!recent.isEmpty() && recent.get(0).getSatellites() != null) {
            int satelliteDiff = Math.abs(current.getSatellites() - recent.get(0).getSatellites());
            return satelliteDiff > 15; // Sudden loss/gain of many satellites is suspicious
        }

        return false;
    }

    private BigDecimal calculateConfidence(List<FraudType> fraudTypes, Map<FraudType, String> details) {
        if (fraudTypes.isEmpty()) {
            return BigDecimal.ZERO;
        }

        // Base confidence on number and severity of fraud types detected
        double confidence = 0.5; // Base confidence
        
        for (FraudType fraudType : fraudTypes) {
            switch (fraudType) {
                case GPS_SPOOFING:
                case TELEPORTATION:
                    confidence += 0.3;
                    break;
                case SPEED_ANOMALY:
                    confidence += 0.2;
                    break;
                case COORDINATE_DUPLICATION:
                    confidence += 0.15;
                    break;
                default:
                    confidence += 0.1;
                    break;
            }
        }

        return BigDecimal.valueOf(Math.min(confidence, 1.0));
    }

    private String buildEvidence(LocationData locationData, Map<FraudType, String> analysisDetails) {
        StringBuilder evidence = new StringBuilder();
        evidence.append("Location: ").append(locationData.getCoordinatesString()).append("\n");
        evidence.append("Timestamp: ").append(locationData.getTimestamp()).append("\n");
        evidence.append("Speed: ").append(locationData.getSpeed()).append(" km/h\n");
        evidence.append("Satellites: ").append(locationData.getSatellites()).append("\n");
        evidence.append("Accuracy: ").append(locationData.getAccuracy()).append(" m\n");
        
        analysisDetails.forEach((fraudType, detail) -> 
            evidence.append(fraudType).append(": ").append(detail).append("\n"));

        return evidence.toString();
    }

    private String determineRecommendedAction(List<FraudType> fraudTypes, int severity) {
        if (severity >= 9) {
            return "IMMEDIATE_SUSPENSION";
        } else if (severity >= 7) {
            return "MANUAL_REVIEW";
        } else if (severity >= 5) {
            return "MONITOR_CLOSELY";
        } else {
            return "LOG_ONLY";
        }
    }

    private void createFraudAlert(LocationData locationData, FraudAnalysisResult result) {
        for (FraudType fraudType : result.getDetectedFraudTypes()) {
            FraudAlert alert = FraudAlert.builder()
                .vehicleId(locationData.getVehicleId())
                .fraudType(fraudType)
                .severity(result.getSeverityScore())
                .description(result.getAnalysisDetails().get(fraudType))
                .evidence(result.getEvidence())
                .latitude(locationData.getLatitude())
                .longitude(locationData.getLongitude())
                .detectedAt(LocalDateTime.now())
                .build();

            fraudAlertRepository.save(alert);
            log.info("Fraud alert created: {}", alert.getSummary());

            // Publish fraud detected event for the first alert (to avoid duplicate events)
            if (fraudType == result.getDetectedFraudTypes().get(0)) {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("locationAccuracy", locationData.getAccuracy());
                metadata.put("satellites", locationData.getSatellites());
                metadata.put("speed", locationData.getSpeed());
                
                fraudEventPublisher.publishFraudDetectedEvent(
                    alert, result.getDetectedFraudTypes(), 
                    result.getRecommendedAction(), metadata);
            }
        }
    }
}