package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.TollTransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service for collecting and managing GPS evidence for disputes and investigations.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class GPSEvidenceService {

    private final LocationDataRepository locationDataRepository;
    private final TollTransactionRepository tollTransactionRepository;
    private final ObjectMapper objectMapper;

    /**
     * Collect GPS evidence for a specific transaction
     * @param transactionId the transaction ID
     * @return JSON string containing GPS evidence data
     */
    public String collectEvidenceForTransaction(String transactionId) {
        log.info("Collecting GPS evidence for transaction: {}", transactionId);

        try {
            // Find the transaction
            Optional<TollTransaction> transactionOpt = tollTransactionRepository.findByTransactionId(transactionId);
            if (transactionOpt.isEmpty()) {
                log.warn("Transaction not found for evidence collection: {}", transactionId);
                return createEmptyEvidenceResponse("Transaction not found");
            }

            TollTransaction transaction = transactionOpt.get();
            String vehicleId = transaction.getVehicleId();

            // Define time window for evidence collection (extend beyond transaction time)
            LocalDateTime startTime = transaction.getTransactionTime().minusMinutes(30);
            LocalDateTime endTime = transaction.getTransactionTime().plusMinutes(30);

            // Collect GPS data for the time period
            List<LocationData> gpsData = locationDataRepository
                    .findByVehicleIdAndTimestampBetween(vehicleId, startTime, endTime);

            // Build evidence object
            Map<String, Object> evidence = buildEvidenceMap(transaction, gpsData);

            // Convert to JSON
            String evidenceJson = objectMapper.writeValueAsString(evidence);
            
            log.info("GPS evidence collected successfully for transaction: {} ({} GPS points)", 
                    transactionId, gpsData.size());
            
            return evidenceJson;

        } catch (Exception e) {
            log.error("Failed to collect GPS evidence for transaction: {}", transactionId, e);
            return createEmptyEvidenceResponse("Error collecting evidence: " + e.getMessage());
        }
    }

    /**
     * Collect GPS evidence for a specific vehicle within a time range
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return JSON string containing GPS evidence data
     */
    public String collectEvidenceForVehicle(String vehicleId, LocalDateTime startTime, LocalDateTime endTime) {
        log.info("Collecting GPS evidence for vehicle: {} from {} to {}", vehicleId, startTime, endTime);

        try {
            // Collect GPS data for the time period
            List<LocationData> gpsData = locationDataRepository
                    .findByVehicleIdAndTimestampBetween(vehicleId, startTime, endTime);

            // Build evidence object
            Map<String, Object> evidence = buildVehicleEvidenceMap(vehicleId, startTime, endTime, gpsData);

            // Convert to JSON
            String evidenceJson = objectMapper.writeValueAsString(evidence);
            
            log.info("GPS evidence collected successfully for vehicle: {} ({} GPS points)", 
                    vehicleId, gpsData.size());
            
            return evidenceJson;

        } catch (Exception e) {
            log.error("Failed to collect GPS evidence for vehicle: {}", vehicleId, e);
            return createEmptyEvidenceResponse("Error collecting evidence: " + e.getMessage());
        }
    }

    /**
     * Analyze GPS data for potential fraud indicators
     * @param vehicleId the vehicle ID
     * @param startTime the start time
     * @param endTime the end time
     * @return analysis results as JSON string
     */
    public String analyzeGPSDataForFraud(String vehicleId, LocalDateTime startTime, LocalDateTime endTime) {
        log.info("Analyzing GPS data for fraud indicators: vehicle={}, period={} to {}", 
                vehicleId, startTime, endTime);

        try {
            List<LocationData> gpsData = locationDataRepository
                    .findByVehicleIdAndTimestampBetween(vehicleId, startTime, endTime);

            Map<String, Object> analysis = performFraudAnalysis(gpsData);
            
            String analysisJson = objectMapper.writeValueAsString(analysis);
            
            log.info("GPS fraud analysis completed for vehicle: {} ({} anomalies detected)", 
                    vehicleId, analysis.getOrDefault("anomalyCount", 0));
            
            return analysisJson;

        } catch (Exception e) {
            log.error("Failed to analyze GPS data for fraud: {}", vehicleId, e);
            return createEmptyEvidenceResponse("Error analyzing GPS data: " + e.getMessage());
        }
    }

    /**
     * Get GPS route summary for a transaction
     * @param transactionId the transaction ID
     * @return route summary as JSON string
     */
    public String getRouteSummary(String transactionId) {
        log.info("Getting route summary for transaction: {}", transactionId);

        try {
            Optional<TollTransaction> transactionOpt = tollTransactionRepository.findByTransactionId(transactionId);
            if (transactionOpt.isEmpty()) {
                return createEmptyEvidenceResponse("Transaction not found");
            }

            TollTransaction transaction = transactionOpt.get();
            String vehicleId = transaction.getVehicleId();

            // Get GPS data for the transaction period
            LocalDateTime startTime = transaction.getTransactionTime().minusMinutes(15);
            LocalDateTime endTime = transaction.getTransactionTime().plusMinutes(15);

            List<LocationData> gpsData = locationDataRepository
                    .findByVehicleIdAndTimestampBetween(vehicleId, startTime, endTime);

            Map<String, Object> routeSummary = buildRouteSummary(transaction, gpsData);
            
            return objectMapper.writeValueAsString(routeSummary);

        } catch (Exception e) {
            log.error("Failed to get route summary for transaction: {}", transactionId, e);
            return createEmptyEvidenceResponse("Error getting route summary: " + e.getMessage());
        }
    }

    // Private helper methods

    private Map<String, Object> buildEvidenceMap(TollTransaction transaction, List<LocationData> gpsData) {
        Map<String, Object> evidence = new HashMap<>();
        
        // Transaction information
        evidence.put("transactionId", transaction.getTransactionId());
        evidence.put("vehicleId", transaction.getVehicleId());
        evidence.put("transactionTime", transaction.getTransactionTime());
        evidence.put("amount", transaction.getTotalAmount());
        evidence.put("status", transaction.getPaymentStatus());
        
        // GPS data summary
        evidence.put("gpsPointCount", gpsData.size());
        evidence.put("collectionTimeRange", Map.of(
            "start", gpsData.isEmpty() ? null : gpsData.get(0).getTimestamp(),
            "end", gpsData.isEmpty() ? null : gpsData.get(gpsData.size() - 1).getTimestamp()
        ));
        
        // GPS points
        evidence.put("gpsPoints", gpsData.stream().map(this::convertLocationToMap).toList());
        
        // Route analysis
        if (!gpsData.isEmpty()) {
            evidence.put("routeAnalysis", analyzeRoute(gpsData));
        }
        
        // Evidence metadata
        evidence.put("evidenceCollectedAt", LocalDateTime.now());
        evidence.put("evidenceType", "GPS_TRACKING_DATA");
        evidence.put("dataSource", "VEHICLE_GPS_DEVICE");
        
        return evidence;
    }

    private Map<String, Object> buildVehicleEvidenceMap(String vehicleId, LocalDateTime startTime, 
                                                       LocalDateTime endTime, List<LocationData> gpsData) {
        Map<String, Object> evidence = new HashMap<>();
        
        // Vehicle and time range information
        evidence.put("vehicleId", vehicleId);
        evidence.put("timeRange", Map.of("start", startTime, "end", endTime));
        
        // GPS data summary
        evidence.put("gpsPointCount", gpsData.size());
        
        // GPS points
        evidence.put("gpsPoints", gpsData.stream().map(this::convertLocationToMap).toList());
        
        // Route analysis
        if (!gpsData.isEmpty()) {
            evidence.put("routeAnalysis", analyzeRoute(gpsData));
        }
        
        // Evidence metadata
        evidence.put("evidenceCollectedAt", LocalDateTime.now());
        evidence.put("evidenceType", "GPS_TRACKING_DATA");
        evidence.put("dataSource", "VEHICLE_GPS_DEVICE");
        
        return evidence;
    }

    private Map<String, Object> convertLocationToMap(LocationData location) {
        Map<String, Object> locationMap = new HashMap<>();
        locationMap.put("timestamp", location.getTimestamp());
        locationMap.put("latitude", location.getLatitude() != null ? location.getLatitude().doubleValue() : null);
        locationMap.put("longitude", location.getLongitude() != null ? location.getLongitude().doubleValue() : null);
        locationMap.put("altitude", location.getAltitude() != null ? location.getAltitude().doubleValue() : null);
        locationMap.put("speed", location.getSpeed() != null ? location.getSpeed().doubleValue() : null);
        locationMap.put("heading", location.getHeading() != null ? location.getHeading().doubleValue() : null);
        locationMap.put("accuracy", location.getAccuracy() != null ? location.getAccuracy().doubleValue() : null);
        locationMap.put("satellites", location.getSatellites());
        locationMap.put("isValid", location.getIsValid());
        return locationMap;
    }

    private Map<String, Object> analyzeRoute(List<LocationData> gpsData) {
        Map<String, Object> analysis = new HashMap<>();
        
        if (gpsData.isEmpty()) {
            return analysis;
        }
        
        // Calculate total distance
        double totalDistance = calculateTotalDistance(gpsData);
        analysis.put("totalDistanceKm", totalDistance);
        
        // Calculate average speed
        double avgSpeed = gpsData.stream()
                .filter(location -> location.getSpeed() != null)
                .mapToDouble(location -> location.getSpeed().doubleValue())
                .average()
                .orElse(0.0);
        analysis.put("averageSpeedKmh", avgSpeed);
        
        // Find max speed
        double maxSpeed = gpsData.stream()
                .filter(location -> location.getSpeed() != null)
                .mapToDouble(location -> location.getSpeed().doubleValue())
                .max()
                .orElse(0.0);
        analysis.put("maxSpeedKmh", maxSpeed);
        
        // Calculate duration
        LocalDateTime startTime = gpsData.get(0).getTimestamp();
        LocalDateTime endTime = gpsData.get(gpsData.size() - 1).getTimestamp();
        long durationMinutes = java.time.Duration.between(startTime, endTime).toMinutes();
        analysis.put("durationMinutes", durationMinutes);
        
        // Start and end points
        LocationData startPoint = gpsData.get(0);
        LocationData endPoint = gpsData.get(gpsData.size() - 1);
        
        analysis.put("startPoint", Map.of(
            "latitude", startPoint.getLatitude() != null ? startPoint.getLatitude().doubleValue() : 0.0,
            "longitude", startPoint.getLongitude() != null ? startPoint.getLongitude().doubleValue() : 0.0,
            "timestamp", startPoint.getTimestamp()
        ));
        
        analysis.put("endPoint", Map.of(
            "latitude", endPoint.getLatitude() != null ? endPoint.getLatitude().doubleValue() : 0.0,
            "longitude", endPoint.getLongitude() != null ? endPoint.getLongitude().doubleValue() : 0.0,
            "timestamp", endPoint.getTimestamp()
        ));
        
        return analysis;
    }

    private Map<String, Object> performFraudAnalysis(List<LocationData> gpsData) {
        Map<String, Object> analysis = new HashMap<>();
        int anomalyCount = 0;
        
        // Check for speed anomalies
        long speedAnomalies = gpsData.stream()
                .filter(location -> location.getSpeed() != null)
                .mapToDouble(location -> location.getSpeed().doubleValue())
                .filter(speed -> speed > 200) // Speed > 200 km/h is suspicious
                .count();
        
        if (speedAnomalies > 0) {
            anomalyCount++;
            analysis.put("speedAnomalies", speedAnomalies);
        }
        
        // Check for teleportation (impossible distance/time combinations)
        int teleportationCount = 0;
        for (int i = 1; i < gpsData.size(); i++) {
            LocationData prev = gpsData.get(i - 1);
            LocationData curr = gpsData.get(i);
            
            if (prev.getLatitude() != null && prev.getLongitude() != null && 
                curr.getLatitude() != null && curr.getLongitude() != null) {
                double distance = calculateDistance(prev.getLatitude().doubleValue(), prev.getLongitude().doubleValue(),
                                                  curr.getLatitude().doubleValue(), curr.getLongitude().doubleValue());
                long timeDiffSeconds = java.time.Duration.between(prev.getTimestamp(), curr.getTimestamp()).getSeconds();
                
                if (timeDiffSeconds > 0) {
                    double speedKmh = (distance / 1000.0) / (timeDiffSeconds / 3600.0);
                    if (speedKmh > 300) { // Impossible speed
                        teleportationCount++;
                    }
                }
            }
        }
        
        if (teleportationCount > 0) {
            anomalyCount++;
            analysis.put("teleportationAnomalies", teleportationCount);
        }
        
        // Check for coordinate validity
        long invalidCoordinates = gpsData.stream()
                .filter(location -> location.getLatitude() != null && location.getLongitude() != null)
                .filter(location -> !isValidIndianCoordinate(location.getLatitude().doubleValue(), location.getLongitude().doubleValue()))
                .count();
        
        if (invalidCoordinates > 0) {
            anomalyCount++;
            analysis.put("invalidCoordinates", invalidCoordinates);
        }
        
        analysis.put("anomalyCount", anomalyCount);
        analysis.put("totalPointsAnalyzed", gpsData.size());
        analysis.put("analysisTimestamp", LocalDateTime.now());
        
        return analysis;
    }

    private Map<String, Object> buildRouteSummary(TollTransaction transaction, List<LocationData> gpsData) {
        Map<String, Object> summary = new HashMap<>();
        
        summary.put("transactionId", transaction.getTransactionId());
        summary.put("vehicleId", transaction.getVehicleId());
        
        if (!gpsData.isEmpty()) {
            summary.put("routeAnalysis", analyzeRoute(gpsData));
            summary.put("gpsPointCount", gpsData.size());
        } else {
            summary.put("message", "No GPS data available for this transaction");
        }
        
        summary.put("generatedAt", LocalDateTime.now());
        
        return summary;
    }

    private double calculateTotalDistance(List<LocationData> gpsData) {
        double totalDistance = 0.0;
        
        for (int i = 1; i < gpsData.size(); i++) {
            LocationData prev = gpsData.get(i - 1);
            LocationData curr = gpsData.get(i);
            
            if (prev.getLatitude() != null && prev.getLongitude() != null && 
                curr.getLatitude() != null && curr.getLongitude() != null) {
                double distance = calculateDistance(prev.getLatitude().doubleValue(), prev.getLongitude().doubleValue(),
                                                  curr.getLatitude().doubleValue(), curr.getLongitude().doubleValue());
                totalDistance += distance;
            }
        }
        
        return totalDistance / 1000.0; // Convert to kilometers
    }

    private double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        // Haversine formula for calculating distance between two points
        final int R = 6371; // Radius of the earth in km
        
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        double distance = R * c * 1000; // Convert to meters
        
        return distance;
    }

    private boolean isValidIndianCoordinate(double latitude, double longitude) {
        // India's approximate bounding box
        return latitude >= 6.0 && latitude <= 37.0 && longitude >= 68.0 && longitude <= 97.0;
    }

    private String createEmptyEvidenceResponse(String message) {
        try {
            Map<String, Object> response = new HashMap<>();
            response.put("message", message);
            response.put("evidenceCollectedAt", LocalDateTime.now());
            response.put("gpsPointCount", 0);
            response.put("gpsPoints", List.of());
            
            return objectMapper.writeValueAsString(response);
        } catch (Exception e) {
            log.error("Failed to create empty evidence response", e);
            return "{\"message\":\"" + message + "\",\"error\":\"Failed to format response\"}";
        }
    }
}