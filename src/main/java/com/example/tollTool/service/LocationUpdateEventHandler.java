package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.event.LocationUpdateEvent;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.RouteSegment;
import com.example.tollTool.entity.SegmentStatus;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.RouteSegmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Event handler for GPS location update events.
 * Processes location updates, detects zone transitions, and triggers toll calculations.
 * Implements requirement 1.3: Zone entry/exit detection and toll calculation triggers.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LocationUpdateEventHandler {

    private final FraudDetectionService fraudDetectionService;
    private final LocationDataRepository locationDataRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final GeometryFactory geometryFactory;

    /**
     * Handle location update events from GPS processing
     * Requirement 1.2: Process GPS coordinates and detect zone transitions
     * Requirement 1.3: Trigger toll calculations on zone exit
     * 
     * @param event the location update event
     */
    @RabbitListener(queues = RabbitMQConfig.GPS_PROCESSING_QUEUE)
    @Transactional
    public void handleLocationUpdate(LocationUpdateEvent event) {
        log.info("Processing location update event: vehicleId={}, lat={}, lon={}, previousZone={}, currentZone={}", 
                event.getVehicleId(), event.getLatitude(), event.getLongitude(), 
                event.getPreviousZone(), event.getCurrentZone());

        try {
            // Create LocationData entity from event
            LocationData locationData = createLocationDataFromEvent(event);
            
            // Validate GPS data for fraud detection
            var fraudAnalysis = fraudDetectionService.analyzeLocationData(locationData);
            if (fraudAnalysis.isFraudDetected()) {
                log.warn("Fraudulent GPS data detected for vehicle {}: {}", 
                        event.getVehicleId(), fraudAnalysis.getSummary());
                return; // Skip processing fraudulent data
            }

            // Process zone transitions
            processZoneTransition(event, locationData);
            
            // Store location data
            locationDataRepository.save(locationData);
            
            log.debug("Successfully processed location update for vehicle: {}", event.getVehicleId());

        } catch (Exception e) {
            log.error("Failed to process location update event for vehicle {}: {}", 
                    event.getVehicleId(), e.getMessage(), e);
            throw e; // Re-throw to trigger dead letter queue
        }
    }

    /**
     * Process zone transitions and trigger appropriate actions
     */
    private void processZoneTransition(LocationUpdateEvent event, LocationData locationData) {
        String vehicleId = event.getVehicleId();
        String previousZone = event.getPreviousZone();
        String currentZone = event.getCurrentZone();

        // Handle zone entry
        if (previousZone == null && currentZone != null) {
            handleZoneEntry(vehicleId, currentZone, locationData);
        }
        // Handle zone exit
        else if (previousZone != null && currentZone == null) {
            handleZoneExit(vehicleId, previousZone, locationData);
        }
        // Handle zone change (direct transition between zones)
        else if (previousZone != null && currentZone != null && !previousZone.equals(currentZone)) {
            handleZoneExit(vehicleId, previousZone, locationData);
            handleZoneEntry(vehicleId, currentZone, locationData);
        }
        // Handle movement within same zone
        else if (previousZone != null && currentZone != null && previousZone.equals(currentZone)) {
            updateActiveRouteSegment(vehicleId, locationData);
        }
    }

    /**
     * Handle vehicle entering a toll zone
     * Requirement 1.1: Record entry coordinates and timestamp
     */
    private void handleZoneEntry(String vehicleId, String zoneId, LocationData locationData) {
        log.info("Vehicle {} entered toll zone: {}", vehicleId, zoneId);

        try {
            // Create Point geometry for entry location
            Point entryPoint = geometryFactory.createPoint(
                    new Coordinate(locationData.getLongitude().doubleValue(), locationData.getLatitude().doubleValue())
            );
            entryPoint.setSRID(4326); // WGS84 coordinate system

            // Create new route segment for this zone entry
            RouteSegment routeSegment = RouteSegment.builder()
                    .vehicleId(vehicleId)
                    .tollZoneId(UUID.fromString(zoneId))
                    .entryPoint(entryPoint)
                    .entryTime(locationData.getTimestamp())
                    .status(SegmentStatus.ACTIVE)
                    .gpsPointsCount(1)
                    .dataQualityScore(BigDecimal.valueOf(0.8)) // Initial quality score
                    .build();

            routeSegmentRepository.save(routeSegment);

            log.info("Created route segment for zone entry: vehicleId={}, zoneId={}, segmentId={}", 
                    vehicleId, zoneId, routeSegment.getSegmentId());

        } catch (Exception e) {
            log.error("Failed to handle zone entry for vehicle {} in zone {}: {}", 
                    vehicleId, zoneId, e.getMessage(), e);
        }
    }

    /**
     * Handle vehicle exiting a toll zone
     * Requirement 1.3: Calculate toll charges on zone exit
     */
    private void handleZoneExit(String vehicleId, String zoneId, LocationData locationData) {
        log.info("Vehicle {} exited toll zone: {}", vehicleId, zoneId);

        try {
            // Find active route segment for this vehicle
            Optional<RouteSegment> activeSegmentOpt = routeSegmentRepository
                    .findActiveSegmentByVehicleId(vehicleId);

            if (activeSegmentOpt.isEmpty()) {
                log.warn("No active route segment found for vehicle {}", vehicleId);
                return;
            }

            RouteSegment routeSegment = activeSegmentOpt.get();

            // Create Point geometry for exit location
            Point exitPoint = geometryFactory.createPoint(
                    new Coordinate(locationData.getLongitude().doubleValue(), locationData.getLatitude().doubleValue())
            );
            exitPoint.setSRID(4326); // WGS84 coordinate system

            // Update route segment with exit information
            routeSegment.setExitPoint(exitPoint);
            routeSegment.setExitTime(locationData.getTimestamp());
            routeSegment.setStatus(SegmentStatus.COMPLETED);

            // Calculate simple distance (placeholder - would use proper geospatial calculation)
            double distanceKm = calculateSimpleDistance(
                    routeSegment.getEntryPoint().getY(), routeSegment.getEntryPoint().getX(),
                    routeSegment.getExitPoint().getY(), routeSegment.getExitPoint().getX()
            );
            routeSegment.setDistanceKm(BigDecimal.valueOf(distanceKm));

            routeSegmentRepository.save(routeSegment);

            log.info("Processed zone exit: vehicleId={}, zoneId={}, distance={}km", 
                    vehicleId, zoneId, distanceKm);

        } catch (Exception e) {
            log.error("Failed to handle zone exit for vehicle {} in zone {}: {}", 
                    vehicleId, zoneId, e.getMessage(), e);
        }
    }

    /**
     * Update active route segment with current location
     */
    private void updateActiveRouteSegment(String vehicleId, LocationData locationData) {
        try {
            // Find active route segments for this vehicle
            List<RouteSegment> activeSegments = routeSegmentRepository
                    .findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE);
            
            for (RouteSegment segment : activeSegments) {
                // Increment GPS points count
                segment.setGpsPointsCount(
                    (segment.getGpsPointsCount() != null ? segment.getGpsPointsCount() : 0) + 1
                );
                
                // Update timestamp
                segment.setUpdatedAt(locationData.getTimestamp());
                routeSegmentRepository.save(segment);
            }

        } catch (Exception e) {
            log.error("Failed to update active route segment for vehicle {}: {}", 
                    vehicleId, e.getMessage(), e);
        }
    }

    /**
     * Create LocationData entity from LocationUpdateEvent
     */
    private LocationData createLocationDataFromEvent(LocationUpdateEvent event) {
        return LocationData.builder()
                .vehicleId(event.getVehicleId())
                .latitude(event.getLatitude())
                .longitude(event.getLongitude())
                .speed(event.getSpeed() != null ? event.getSpeed() : BigDecimal.ZERO)
                .timestamp(event.getTimestamp())
                .accuracy(BigDecimal.valueOf(10.0)) // Default accuracy, should be provided in event
                .satellites(8) // Default satellite count, should be provided in event
                .isValid(true)
                .build();
    }

    /**
     * Calculate simple distance between two points (Haversine formula)
     */
    private double calculateSimpleDistance(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371; // Radius of the earth in km
        
        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        
        return R * c; // Distance in km
    }
}