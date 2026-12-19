package com.example.tollTool.service;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.dto.LocationUpdateResponse;
import com.example.tollTool.dto.BatchLocationUpdateRequest;
import com.example.tollTool.dto.BatchLocationUpdateResponse;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.RouteSegment;
import com.example.tollTool.entity.SegmentStatus;
import com.example.tollTool.repository.LocationDataRepository;
import com.example.tollTool.repository.VehicleRepository;
import com.example.tollTool.repository.TollZoneRepository;
import com.example.tollTool.repository.RouteSegmentRepository;
import com.example.tollTool.repository.OfflineGpsPointRepository;
import com.example.tollTool.entity.OfflineGpsPoint;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;

/**
 * Service for processing GPS location data from vehicle units.
 * Handles location validation, toll zone detection, and data persistence.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GPSProcessingService {

    private final LocationDataRepository locationDataRepository;
    private final OfflineGpsPointRepository offlineGpsPoints;
    private final VehicleRepository vehicleRepository;
    private final TollZoneRepository tollZoneRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final GPSValidationService gpsValidationService;
    private final LocationDataCacheService cacheService;
    private final BatchLocationDataService batchLocationDataService;
    private final FraudDetectionService fraudDetectionService;
    private final EncryptionService encryptionService;
    private final MetricsService metricsService;
    private final SecurityAuditService securityAuditService;
    private final TollCalculationService tollCalculationService;
    
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
    
    // Constants for GPS processing
    private static final double MAX_REASONABLE_SPEED_KMH = 200.0;
    private static final double TELEPORTATION_THRESHOLD_KMH = 300.0;
    private static final int MIN_TIME_BETWEEN_UPDATES_SECONDS = 5;
    private static final double ZONE_ENTRY_EXIT_BUFFER_METERS = 50.0;

    /**
     * Process a single location update from a vehicle unit with enhanced geo-fencing and route detection
     */
    @Transactional
    public LocationUpdateResponse processBufferedLocationUpdate(LocationUpdateRequest request, String expectedCredentialVersion) {
        var vehicle = vehicleRepository.findByIdForUpdate(request.getVehicleId());
        if (vehicle.isEmpty() || expectedCredentialVersion == null
                || !expectedCredentialVersion.equals(vehicle.get().getDeviceCredentialVersion())) {
            return LocationUpdateResponse.validationError(request.getVehicleId(),
                    List.of("Device registration changed after this point was buffered"), List.of());
        }
        return processLocationUpdate(request);
    }

    @Transactional
    public LocationUpdateResponse processLocationUpdate(LocationUpdateRequest request) {
        log.debug("Processing location update for vehicle: {}", request.getVehicleId());
        
        // Start metrics tracking
        var sample = metricsService.startGpsProcessingTimer();
        metricsService.incrementGpsDataPointsCount(request.getVehicleId());
        
        try {
            // Step 1: Validate vehicle and device
            LocationUpdateResponse validationResponse = validateVehicleAndDevice(request);
            if (validationResponse != null) {
                return validationResponse;
            }

            if (!request.isReplayIdentityComplete() || (request.getSequenceNumber() != null && request.getSequenceNumber() < 0)) {
                return LocationUpdateResponse.validationError(request.getVehicleId(),
                        List.of("Sequence epoch and non-negative sequence number must be supplied together"), List.of());
            }
            String replayFingerprint = request.getSequenceEpoch() == null ? null : replayFingerprint(request);
            if (replayFingerprint != null) {
                var existing = locationDataRepository.findByVehicleIdAndReplayDeviceIdAndSequenceEpochAndSequenceNumber(
                        request.getVehicleId(), request.getDeviceId(), request.getSequenceEpoch(), request.getSequenceNumber());
                if (existing.isPresent()) {
                    var point = existing.get();
                    if (!replayFingerprint.equals(point.getReplayFingerprint())) {
                        return LocationUpdateResponse.validationError(request.getVehicleId(),
                                List.of("Sequence identity was already used for a different location update"), List.of());
                    }
                    var response = LocationUpdateResponse.success(point.getLocationId(), point.getVehicleId(), point.getReplayTollZone());
                    response.setMessage(Boolean.TRUE.equals(point.getIsValid()) ? "Location already processed" :
                            "Location already held for review; active journeys will not be billed automatically");
                    return response;
                }
                var latestSequence = locationDataRepository.findTopByVehicleIdAndReplayDeviceIdAndSequenceEpochOrderBySequenceNumberDesc(
                        request.getVehicleId(), request.getDeviceId(), request.getSequenceEpoch());
                long sequence = request.getSequenceNumber();
                if ((latestSequence.isEmpty() && sequence > 1)
                        || (latestSequence.isPresent() && (latestSequence.get().getSequenceNumber() == Long.MAX_VALUE
                        || sequence != latestSequence.get().getSequenceNumber() + 1))) {
                    return LocationUpdateResponse.validationError(request.getVehicleId(),
                            List.of("GPS sequence has a gap or is out of order; submit the missing points first"), List.of());
                }
                if (latestSequence.isPresent() && (request.getTimestamp() == null
                        || !request.getTimestamp().isAfter(latestSequence.get().getTimestamp()))) {
                    return LocationUpdateResponse.validationError(request.getVehicleId(),
                            List.of("GPS timestamps must increase with sequence numbers, including held points"), List.of());
                }
            }

            var pendingStates = List.of(OfflineGpsPoint.State.BUFFERED, OfflineGpsPoint.State.REVIEW_REQUIRED);
            if (replayFingerprint != null) {
                var staged = offlineGpsPoints.findByVehicleIdAndDeviceIdAndSequenceEpochAndSequenceNumber(
                        request.getVehicleId(), request.getDeviceId(), request.getSequenceEpoch(), request.getSequenceNumber());
                if (staged.isPresent() && !replayFingerprint.equals(staged.get().getFingerprint())) {
                    return LocationUpdateResponse.validationError(request.getVehicleId(),
                            List.of("A buffered point has different data for this sequence identity"), List.of());
                }
                if (offlineGpsPoints.hasEarlierOrConflictingPending(request.getVehicleId(), request.getDeviceId(),
                        request.getSequenceEpoch(), request.getSequenceNumber(), pendingStates, OfflineGpsPoint.State.REVIEW_REQUIRED)) {
                    return LocationUpdateResponse.validationError(request.getVehicleId(),
                            List.of("Earlier or conflicting buffered GPS points must be resolved first"), List.of());
                }
            } else if (offlineGpsPoints.existsByVehicleIdAndStateIn(request.getVehicleId(), pendingStates)) {
                return LocationUpdateResponse.validationError(request.getVehicleId(),
                        List.of("Buffered GPS points must be resolved before unsequenced updates"), List.of());
            }
            
            // Step 2: Convert and validate GPS data
            LocationData locationData = convertToLocationData(request);
            if (replayFingerprint != null) {
                locationData.setReplayDeviceId(request.getDeviceId());
                locationData.setSequenceEpoch(request.getSequenceEpoch());
                locationData.setSequenceNumber(request.getSequenceNumber());
                locationData.setReplayFingerprint(replayFingerprint);
            }
            GPSValidationService.GPSValidationResult validationResult = 
                gpsValidationService.validateLocationData(locationData);
            
            if (!validationResult.isValid()) {
                log.warn("Location update validation failed for vehicle: {} - errors: {}", 
                        request.getVehicleId(), validationResult.getErrors());
                return LocationUpdateResponse.validationError(
                    request.getVehicleId(), 
                    validationResult.getErrors(), 
                    validationResult.getWarnings()
                );
            }
            
            // Step 3: Get previous location for fraud detection
            LocationData previousLocation = locationDataRepository
                .findTopByVehicleIdAndIsValidTrueOrderByTimestampDesc(request.getVehicleId());

            if (previousLocation != null && !locationData.getTimestamp().isAfter(previousLocation.getTimestamp())) {
                return LocationUpdateResponse.validationError(request.getVehicleId(),
                        List.of("Location timestamp must be later than the last accepted update"), List.of());
            }
            
            // Step 4: Enhanced fraud detection using FraudDetectionService
            try {
                var fraudAnalysisResult = fraudDetectionService.analyzeLocationData(locationData);
                if (fraudAnalysisResult.isFraudDetected()) {
                    locationData.setIsValid(false);
                    log.warn("Fraud detected for vehicle: {} - Types: {}, Severity: {}", 
                            request.getVehicleId(), 
                            fraudAnalysisResult.getDetectedFraudTypes(),
                            fraudAnalysisResult.getSeverityScore());
                    
                    // For high-severity fraud, flag the vehicle for immediate review
                    if (fraudAnalysisResult.isHighRisk()) {
                        for (var fraudType : fraudAnalysisResult.getDetectedFraudTypes()) {
                            fraudDetectionService.flagSuspiciousVehicle(request.getVehicleId(), fraudType);
                        }
                    }
                }
            } catch (Exception e) {
                log.error("Error in fraud detection for vehicle: {}; holding the update for review", request.getVehicleId(), e);
                locationData.setIsValid(false);
            }
            
            // Step 5: Save location data - THIS MUST SUCCEED
            LocationData savedLocation = locationDataRepository.save(locationData);
            log.debug("Location data saved with ID: {}", savedLocation.getLocationId());

            if (!Boolean.TRUE.equals(savedLocation.getIsValid())) {
                List<RouteSegment> activeSegments = routeSegmentRepository
                        .findByVehicleIdAndStatus(savedLocation.getVehicleId(), SegmentStatus.ACTIVE);
                for (RouteSegment segment : activeSegments) {
                    segment.addFraudFlag("UNTRUSTED_GPS_UPDATE");
                    segment.setHoldLocationId(savedLocation.getLocationId());
                    segment.setStatus(SegmentStatus.FRAUD_SUSPECTED);
                }
                routeSegmentRepository.saveAll(activeSegments);
                LocationUpdateResponse response = LocationUpdateResponse.success(savedLocation.getLocationId(), savedLocation.getVehicleId(), null);
                response.setMessage("Location held for review; active journeys will not be billed automatically");
                return response;
            }
            
            // Step 6: Cache the latest location data (non-critical, catch errors)
            try {
                cacheService.cacheLatestLocationForVehicle(savedLocation.getVehicleId(), savedLocation);
            } catch (Exception e) {
                log.error("Error caching location data for vehicle: {}", request.getVehicleId(), e);
                // Continue processing even if caching fails
            }
            
            // Step 7: Zone transitions and toll creation must succeed with the location update.
            TollZoneDetectionResult zoneResult = null;
            try {
                zoneResult = performEnhancedTollZoneDetectionWithCache(savedLocation, previousLocation);
                
                // Step 8: Process route entry/exit events
                processRouteEntryExitEvents(savedLocation, zoneResult, previousLocation);
                if (replayFingerprint != null && zoneResult != null) {
                    savedLocation.setReplayTollZone(zoneResult.getCurrentZoneId());
                }
            } catch (Exception e) {
                log.error("Error in toll zone detection/route processing for vehicle: {}", request.getVehicleId(), e);
                throw e;
            }
            
            // Step 9: Record GPS accuracy metrics (non-critical)
            try {
                metricsService.recordGpsAccuracy(request.getVehicleId(), savedLocation.getAccuracy().doubleValue());
            } catch (Exception e) {
                log.error("Error recording GPS accuracy metrics for vehicle: {}", request.getVehicleId(), e);
            }
            
            return LocationUpdateResponse.success(
                savedLocation.getLocationId(), 
                request.getVehicleId(), 
                zoneResult != null ? zoneResult.getCurrentZoneId() : null
            );
            
        } catch (Exception e) {
            log.error("Error processing location update for vehicle: {}", request.getVehicleId(), e);
            metricsService.incrementGpsValidationError(e.getClass().getSimpleName());
            // Re-throw to trigger transaction rollback
            throw new RuntimeException("Failed to process location update: " + e.getMessage(), e);
        } finally {
            // Record processing time
            metricsService.recordGpsProcessingTime(sample);
        }
    }

    /**
     * Process multiple location updates in a batch (delegates to BatchLocationDataService)
     */
    public List<LocationUpdateResponse> processBatchLocationUpdate(List<LocationUpdateRequest> requests) {
        log.debug("Processing batch location update with {} locations", requests.size());
        
        // For backward compatibility, convert to batch request and delegate
        BatchLocationUpdateRequest batchRequest = BatchLocationUpdateRequest.builder()
            .batchId(UUID.randomUUID().toString())
            .locationUpdates(requests)
            .timestamp(LocalDateTime.now())
            .build();
        
        BatchLocationUpdateResponse batchResponse = batchLocationDataService.processBatchLocationUpdate(batchRequest);
        
        return batchResponse.getResponses() != null ? batchResponse.getResponses() : List.of();
    }

    /**
     * Initialize toll zone cache on startup
     */
    public void initializeTollZoneCache() {
        try {
            log.info("Initializing toll zone cache");
            cacheService.cacheActiveTollZones();
            log.info("Toll zone cache initialization completed");
        } catch (Exception e) {
            log.error("Error initializing toll zone cache", e);
        }
    }

    /**
     * Validate vehicle and device authentication
     */
    private LocationUpdateResponse validateVehicleAndDevice(LocationUpdateRequest request) {
        // Serialize each vehicle's point acceptance, including replay checks and route updates.
        Optional<Vehicle> vehicleOpt = vehicleRepository.findByIdForUpdate(request.getVehicleId());
        if (vehicleOpt.isEmpty()) {
            log.warn("Location update rejected - vehicle not found: {}", request.getVehicleId());
            return LocationUpdateResponse.processingError(
                request.getVehicleId(), 
                "Vehicle not found or not registered"
            );
        }
        
        Vehicle vehicle = vehicleOpt.get();
        if (!vehicle.isActive()) {
            log.warn("Location update rejected - vehicle not active: {}", request.getVehicleId());
            return LocationUpdateResponse.processingError(
                request.getVehicleId(), 
                "Vehicle is not active for toll collection"
            );
        }
        
        // Validate device ID matches registered device
        if (vehicle.getDeviceId() != null && !vehicle.getDeviceId().equals(request.getDeviceId())) {
            log.warn("Location update rejected - device ID mismatch for vehicle: {}", request.getVehicleId());
            return LocationUpdateResponse.processingError(
                request.getVehicleId(), 
                "Device ID does not match registered device"
            );
        }
        
        return null; // No validation errors
    }
    
    /**
     * Perform advanced fraud detection on GPS data
     */
    private boolean performAdvancedFraudDetection(LocationData currentLocation, LocationData previousLocation) {
        if (previousLocation == null) {
            return false; // No previous data to compare
        }
        
        try {
            // Check for teleportation
            if (detectTeleportation(previousLocation, currentLocation)) {
                log.warn("Teleportation detected for vehicle: {}", currentLocation.getVehicleId());
                return true;
            }
            
            // Check for impossible speed
            if (detectImpossibleSpeed(previousLocation, currentLocation)) {
                log.warn("Impossible speed detected for vehicle: {}", currentLocation.getVehicleId());
                return true;
            }
            
            // Check for GPS coordinate manipulation
            if (detectCoordinateManipulation(previousLocation, currentLocation)) {
                log.warn("Coordinate manipulation detected for vehicle: {}", currentLocation.getVehicleId());
                return true;
            }
            
            // Check for time manipulation
            if (detectTimeManipulation(previousLocation, currentLocation)) {
                log.warn("Time manipulation detected for vehicle: {}", currentLocation.getVehicleId());
                return true;
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Error in fraud detection for vehicle: {}", currentLocation.getVehicleId(), e);
            return false;
        }
    }
    
    /**
     * Enhanced toll zone detection with caching support
     */
    private TollZoneDetectionResult performEnhancedTollZoneDetectionWithCache(LocationData locationData, LocationData previousLocation) {
        try {
            Point currentPoint = locationData.toPoint();
            if (currentPoint == null) {
                log.debug("Current point is null for location: {}", locationData.getLocationId());
                return new TollZoneDetectionResult(null, Set.of(), Set.of());
            }
            
            log.debug("Performing zone detection for coordinates: {}, {}", 
                locationData.getLatitude().doubleValue(), locationData.getLongitude().doubleValue());
            
            // Try to get zone lookup from cache first
            List<UUID> cachedZoneIds = cacheService.getCachedZoneLookup(
                locationData.getLatitude().doubleValue(), 
                locationData.getLongitude().doubleValue()
            );
            
            Set<String> currentZoneIds;
            if (cachedZoneIds != null) {
                // Use cached result
                currentZoneIds = cachedZoneIds.stream()
                    .map(UUID::toString)
                    .collect(HashSet::new, HashSet::add, HashSet::addAll);
                log.debug("Used cached zone lookup for location: {} zones found", cachedZoneIds.size());
            } else {
                // Perform database lookup and cache result
                log.debug("Performing database zone lookup for coordinates: {}, {}", 
                    locationData.getLatitude().doubleValue(), locationData.getLongitude().doubleValue());
                
                List<TollZone> currentZones = tollZoneRepository.findZonesContainingPoint(
                    locationData.getLatitude().doubleValue(), 
                    locationData.getLongitude().doubleValue()
                );
                
                log.debug("Database zone lookup returned {} zones", currentZones.size());
                for (TollZone zone : currentZones) {
                    log.debug("Found zone: {} - {}", zone.getZoneId(), zone.getZoneName());
                }
                
                currentZoneIds = currentZones.stream()
                    .map(zone -> zone.getZoneId().toString())
                    .collect(HashSet::new, HashSet::add, HashSet::addAll);
                
                // Cache the lookup result
                List<UUID> zoneIds = currentZones.stream()
                    .map(TollZone::getZoneId)
                    .toList();
                cacheService.cacheZoneLookup(
                    locationData.getLatitude().doubleValue(),
                    locationData.getLongitude().doubleValue(),
                    zoneIds
                );
                log.debug("Performed database zone lookup and cached result: {} zones found", currentZones.size());
            }
            
            // Find previous zones if previous location exists
            Set<String> previousZoneIds = new HashSet<>();
            if (previousLocation != null) {
                Point previousPoint = previousLocation.toPoint();
                if (previousPoint != null) {
                    // Try cache first for previous location too
                    List<UUID> cachedPreviousZoneIds = cacheService.getCachedZoneLookup(
                        previousLocation.getLatitude().doubleValue(),
                        previousLocation.getLongitude().doubleValue()
                    );
                    
                    if (cachedPreviousZoneIds != null) {
                        previousZoneIds = cachedPreviousZoneIds.stream()
                            .map(UUID::toString)
                            .collect(HashSet::new, HashSet::add, HashSet::addAll);
                    } else {
                        List<TollZone> previousZones = tollZoneRepository.findZonesContainingPoint(
                            previousLocation.getLatitude().doubleValue(),
                            previousLocation.getLongitude().doubleValue()
                        );
                        previousZoneIds = previousZones.stream()
                            .map(zone -> zone.getZoneId().toString())
                            .collect(HashSet::new, HashSet::add, HashSet::addAll);
                        
                        // Cache previous location lookup too
                        List<UUID> previousZoneIdsList = previousZones.stream()
                            .map(TollZone::getZoneId)
                            .toList();
                        cacheService.cacheZoneLookup(
                            previousLocation.getLatitude().doubleValue(),
                            previousLocation.getLongitude().doubleValue(),
                            previousZoneIdsList
                        );
                    }
                }
            }
            
            // Determine primary zone (highest priority if multiple zones)
            String primaryZoneId = null;
            if (!currentZoneIds.isEmpty()) {
                // Get cached toll zones or fetch from database
                primaryZoneId = determinePrimaryZoneWithCache(currentZoneIds);
            }
            
            // Cache current zone for vehicle
            UUID primaryZoneUUID = primaryZoneId != null ? UUID.fromString(primaryZoneId) : null;
            cacheService.cacheCurrentZoneForVehicle(locationData.getVehicleId(), primaryZoneUUID);
            
            return new TollZoneDetectionResult(primaryZoneId, currentZoneIds, previousZoneIds);
            
        } catch (Exception e) {
            log.error("Error in enhanced toll zone detection with cache for location: {}", locationData.getLocationId(), e);
            return performEnhancedTollZoneDetection(locationData, previousLocation);
        }
    }

    /**
     * Enhanced toll zone detection with multiple zone support (original method for compatibility)
     */
    private TollZoneDetectionResult performEnhancedTollZoneDetection(LocationData locationData, LocationData previousLocation) {
        try {
            Point currentPoint = locationData.toPoint();
            if (currentPoint == null) {
                return new TollZoneDetectionResult(null, Set.of(), Set.of());
            }
            
            // Find all toll zones containing the current location
            List<TollZone> currentZones = tollZoneRepository.findZonesContainingPoint(
                locationData.getLatitude().doubleValue(), 
                locationData.getLongitude().doubleValue()
            );
            Set<String> currentZoneIds = currentZones.stream()
                .map(zone -> zone.getZoneId().toString())
                .collect(HashSet::new, HashSet::add, HashSet::addAll);
            
            // Find previous zones if previous location exists
            Set<String> previousZoneIds = new HashSet<>();
            if (previousLocation != null) {
                Point previousPoint = previousLocation.toPoint();
                if (previousPoint != null) {
                    List<TollZone> previousZones = tollZoneRepository.findZonesContainingPoint(
                        previousLocation.getLatitude().doubleValue(),
                        previousLocation.getLongitude().doubleValue()
                    );
                    previousZoneIds = previousZones.stream()
                        .map(zone -> zone.getZoneId().toString())
                        .collect(HashSet::new, HashSet::add, HashSet::addAll);
                }
            }
            
            // Determine primary zone (highest priority if multiple zones)
            String primaryZoneId = null;
            if (!currentZones.isEmpty()) {
                primaryZoneId = currentZones.stream()
                    .max((z1, z2) -> Integer.compare(z1.getPriority(), z2.getPriority()))
                    .map(zone -> zone.getZoneId().toString())
                    .orElse(null);
            }
            
            return new TollZoneDetectionResult(primaryZoneId, currentZoneIds, previousZoneIds);
            
        } catch (Exception e) {
            log.error("Error in enhanced toll zone detection for location: {}", locationData.getLocationId(), e);
            throw e;
        }
    }
    
    /**
     * Process route entry and exit events based on zone changes
     */
    private void processRouteEntryExitEvents(LocationData currentLocation, TollZoneDetectionResult zoneResult, LocationData previousLocation) {
        try {
            String vehicleId = currentLocation.getVehicleId();
            
            // Find zones entered (in current but not in previous)
            Set<String> enteredZones = new HashSet<>(zoneResult.getCurrentZoneIds());
            enteredZones.removeAll(zoneResult.getPreviousZoneIds());
            
            // Find zones exited (in previous but not in current)
            Set<String> exitedZones = new HashSet<>(zoneResult.getPreviousZoneIds());
            exitedZones.removeAll(zoneResult.getCurrentZoneIds());
            
            // Process zone entries
            for (String zoneId : enteredZones) {
                processZoneEntry(vehicleId, UUID.fromString(zoneId), currentLocation);
            }
            
            // Process zone exits
            for (String zoneId : exitedZones) {
                processZoneExit(vehicleId, UUID.fromString(zoneId), currentLocation);
            }
            
            // Update existing active segments with current location
            updateActiveRouteSegments(vehicleId, currentLocation);
            
        } catch (Exception e) {
            log.error("Error processing route entry/exit events for vehicle: {}", currentLocation.getVehicleId(), e);
            throw e;
        }
    }
    
    /**
     * Process vehicle entry into a toll zone
     */
    private void processZoneEntry(String vehicleId, UUID tollZoneId, LocationData entryLocation) {
        try {
            // Check if there's already an active segment for this zone
            Optional<RouteSegment> existingSegment = routeSegmentRepository
                .findByVehicleIdAndStatusOrderByEntryTimeDesc(vehicleId, SegmentStatus.ACTIVE);
            
            if (existingSegment.isPresent() && existingSegment.get().getTollZoneId().equals(tollZoneId)) {
                log.debug("Vehicle {} already has active segment in zone {}", vehicleId, tollZoneId);
                return;
            }
            
            // Create new route segment
            RouteSegment newSegment = RouteSegment.builder()
                .vehicleId(vehicleId)
                .tollZoneId(tollZoneId)
                .entryPoint(entryLocation.toPoint())
                .entryTime(entryLocation.getTimestamp())
                .status(SegmentStatus.ACTIVE)
                .gpsPointsCount(1)
                .dataQualityScore(BigDecimal.valueOf(1.0))
                .build();
            
            routeSegmentRepository.save(newSegment);
            log.info("Vehicle {} entered toll zone {} at {}", vehicleId, tollZoneId, entryLocation.getTimestamp());
            
        } catch (Exception e) {
            log.error("Error processing zone entry for vehicle {} in zone {}", vehicleId, tollZoneId, e);
            throw e;
        }
    }
    
    /**
     * Process vehicle exit from a toll zone
     */
    private void processZoneExit(String vehicleId, UUID tollZoneId, LocationData exitLocation) {
        try {
            // Find active segment for this zone
            List<RouteSegment> activeSegments = routeSegmentRepository
                .findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE);
            
            Optional<RouteSegment> segmentToComplete = activeSegments.stream()
                .filter(segment -> segment.getTollZoneId().equals(tollZoneId))
                .findFirst();
            
            if (segmentToComplete.isPresent()) {
                RouteSegment segment = segmentToComplete.get();
                segment.completeSegment(exitLocation.toPoint(), exitLocation.getTimestamp());
                List<LocationData> points = locationDataRepository.findByVehicleIdAndTimestampBetween(
                        vehicleId, segment.getEntryTime(), exitLocation.getTimestamp());
                if (points.size() < 2 || points.stream().anyMatch(point -> !Boolean.TRUE.equals(point.getIsValid()))) {
                    throw new IllegalStateException("Route does not have enough trusted GPS points for billing");
                }
                double distanceKm = 0;
                for (int i = 1; i < points.size(); i++) {
                    distanceKm += points.get(i).calculateDistanceKm(points.get(i - 1));
                }
                segment.setDistanceKm(BigDecimal.valueOf(distanceKm));
                if (segment.getJourneyDurationHours() != null && segment.getJourneyDurationHours() > 0) {
                    segment.setAverageSpeed(segment.getDistanceKm().divide(
                            BigDecimal.valueOf(segment.getJourneyDurationHours()), 2, java.math.RoundingMode.HALF_UP));
                }
                segment.calculateDataQualityScore();

                if (segment.hasFraudIndicators()) {
                    segment.addFraudFlag("ROUTE_FRAUD_INDICATORS");
                    segment.setHoldLocationId(exitLocation.getLocationId());
                    segment.setStatus(SegmentStatus.FRAUD_SUSPECTED);
                    routeSegmentRepository.save(segment);
                    log.warn("Holding route segment {} for fraud review", segment.getSegmentId());
                    return;
                }

                routeSegmentRepository.save(segment);
                tollCalculationService.calculateTollByIds(vehicleId, segment.getSegmentId());
                log.info("Vehicle {} exited toll zone {} at {} - Distance: {} km, Duration: {} minutes", 
                    vehicleId, tollZoneId, exitLocation.getTimestamp(),
                    segment.getDistanceKm(), 
                    segment.getJourneyDurationHours() != null ? segment.getJourneyDurationHours() * 60 : 0);
            } else {
                log.warn("No active segment found for vehicle {} exiting zone {}", vehicleId, tollZoneId);
            }
            
        } catch (Exception e) {
            log.error("Error processing zone exit for vehicle {} from zone {}", vehicleId, tollZoneId, e);
            throw e;
        }
    }
    
    /**
     * Update active route segments with current location data
     */
    private void updateActiveRouteSegments(String vehicleId, LocationData currentLocation) {
        try {
            List<RouteSegment> activeSegments = routeSegmentRepository
                .findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE);
            
            for (RouteSegment segment : activeSegments) {
                // Increment GPS points count
                segment.setGpsPointsCount(
                    segment.getGpsPointsCount() != null ? segment.getGpsPointsCount() + 1 : 1
                );
                
                // Update speed statistics if available
                if (currentLocation.getSpeed() != null) {
                    updateSegmentSpeedStatistics(segment, currentLocation.getSpeed());
                }
                
                // Recalculate data quality score
                segment.calculateDataQualityScore();
                
                routeSegmentRepository.save(segment);
            }
            
        } catch (Exception e) {
            log.error("Error updating active route segments for vehicle: {}", vehicleId, e);
        }
    }
    
    /**
     * Update speed statistics for a route segment
     */
    private void updateSegmentSpeedStatistics(RouteSegment segment, BigDecimal currentSpeed) {
        // Update max speed
        if (segment.getMaxSpeed() == null || currentSpeed.compareTo(segment.getMaxSpeed()) > 0) {
            segment.setMaxSpeed(currentSpeed);
        }
        
        // Update min speed
        if (segment.getMinSpeed() == null || currentSpeed.compareTo(segment.getMinSpeed()) < 0) {
            segment.setMinSpeed(currentSpeed);
        }
        
        // Calculate running average speed (simplified approach)
        if (segment.getAverageSpeed() == null) {
            segment.setAverageSpeed(currentSpeed);
        } else {
            // Simple moving average approximation
            BigDecimal currentAvg = segment.getAverageSpeed();
            BigDecimal newAvg = currentAvg.add(currentSpeed).divide(BigDecimal.valueOf(2), 2, BigDecimal.ROUND_HALF_UP);
            segment.setAverageSpeed(newAvg);
        }
    }

    /**
     * Detect teleportation between two GPS points
     */
    private boolean detectTeleportation(LocationData previousLocation, LocationData currentLocation) {
        if (previousLocation == null || currentLocation == null) {
            return false;
        }
        
        try {
            double distanceKm = currentLocation.calculateDistanceKm(previousLocation);
            Duration timeDiff = Duration.between(previousLocation.getTimestamp(), currentLocation.getTimestamp());
            
            if (timeDiff.getSeconds() <= 0) {
                return false; // Invalid time sequence
            }
            
            double timeHours = timeDiff.getSeconds() / 3600.0;
            double calculatedSpeedKmh = distanceKm / timeHours;
            
            return calculatedSpeedKmh > TELEPORTATION_THRESHOLD_KMH;
            
        } catch (Exception e) {
            log.error("Error detecting teleportation for vehicle: {}", currentLocation.getVehicleId(), e);
            return false;
        }
    }
    
    /**
     * Detect impossible speed based on GPS data
     */
    private boolean detectImpossibleSpeed(LocationData previousLocation, LocationData currentLocation) {
        if (previousLocation == null || currentLocation == null) {
            return false;
        }
        
        try {
            // Check reported speed vs calculated speed
            if (currentLocation.getSpeed() != null && 
                currentLocation.getSpeed().compareTo(BigDecimal.valueOf(MAX_REASONABLE_SPEED_KMH)) > 0) {
                return true;
            }
            
            // Check calculated speed between points
            double distanceKm = currentLocation.calculateDistanceKm(previousLocation);
            Duration timeDiff = Duration.between(previousLocation.getTimestamp(), currentLocation.getTimestamp());
            
            if (timeDiff.getSeconds() > 0) {
                double timeHours = timeDiff.getSeconds() / 3600.0;
                double calculatedSpeedKmh = distanceKm / timeHours;
                
                return calculatedSpeedKmh > MAX_REASONABLE_SPEED_KMH;
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Error detecting impossible speed for vehicle: {}", currentLocation.getVehicleId(), e);
            return false;
        }
    }
    
    /**
     * Detect coordinate manipulation (GPS spoofing)
     */
    private boolean detectCoordinateManipulation(LocationData previousLocation, LocationData currentLocation) {
        if (previousLocation == null || currentLocation == null) {
            return false;
        }
        
        try {
            // Check for identical coordinates (suspicious if repeated)
            if (previousLocation.getLatitude().equals(currentLocation.getLatitude()) &&
                previousLocation.getLongitude().equals(currentLocation.getLongitude())) {
                
                Duration timeDiff = Duration.between(previousLocation.getTimestamp(), currentLocation.getTimestamp());
                // Suspicious if same coordinates for more than 5 minutes while reporting movement
                if (timeDiff.getSeconds() > 300 && 
                    currentLocation.getSpeed() != null && 
                    currentLocation.getSpeed().compareTo(BigDecimal.valueOf(5.0)) > 0) {
                    return true;
                }
            }
            
            // Check for coordinate precision anomalies (too precise coordinates might indicate spoofing)
            String latStr = currentLocation.getLatitude().toString();
            String lonStr = currentLocation.getLongitude().toString();
            
            // Suspicious if coordinates have more than 8 decimal places (unrealistic GPS precision)
            if (latStr.contains(".") && latStr.substring(latStr.indexOf(".") + 1).length() > 8) {
                return true;
            }
            if (lonStr.contains(".") && lonStr.substring(lonStr.indexOf(".") + 1).length() > 8) {
                return true;
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Error detecting coordinate manipulation for vehicle: {}", currentLocation.getVehicleId(), e);
            return false;
        }
    }
    
    /**
     * Detect time manipulation in GPS data
     */
    private boolean detectTimeManipulation(LocationData previousLocation, LocationData currentLocation) {
        if (previousLocation == null || currentLocation == null) {
            return false;
        }
        
        try {
            Duration timeDiff = Duration.between(previousLocation.getTimestamp(), currentLocation.getTimestamp());
            
            // Check for negative time difference (time going backwards)
            if (timeDiff.getSeconds() < 0) {
                return true;
            }
            
            // Check for unreasonably short time intervals
            if (timeDiff.getSeconds() < MIN_TIME_BETWEEN_UPDATES_SECONDS) {
                return true;
            }
            
            // Check for future timestamps
            if (currentLocation.getTimestamp().isAfter(LocalDateTime.now().plusMinutes(5))) {
                return true;
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Error detecting time manipulation for vehicle: {}", currentLocation.getVehicleId(), e);
            return false;
        }
    }
    
    /**
     * Check if a location is within a specific toll zone (legacy method for compatibility)
     */
    private boolean isLocationInTollZone(LocationData locationData, TollZone tollZone) {
        if (tollZone.getGeofence() == null) {
            return false;
        }
        
        try {
            Point locationPoint = locationData.toPoint();
            if (locationPoint == null) {
                return false;
            }
            
            return tollZone.getGeofence().contains(locationPoint);
            
        } catch (Exception e) {
            log.error("Error checking if location is in toll zone: {}", tollZone.getZoneId(), e);
            return false;
        }
    }

    /**
     * Convert LocationUpdateRequest to LocationData entity
     */
    private LocationData convertToLocationData(LocationUpdateRequest request) {
        LocationData locationData = LocationData.builder()
                .vehicleId(request.getVehicleId())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .altitude(request.getAltitude())
                .speed(request.getSpeed())
                .heading(request.getHeading())
                .satellites(request.getSatellites())
                .accuracy(request.getAccuracy())
                .timestamp(request.getTimestamp())
                .isValid(true)
                .build();
        
        // Validate and set validity flag
        locationData.validateAndSetValidity();
        
        return locationData;
    }

    static String replayFingerprint(LocationUpdateRequest request) {
        String payload = java.util.stream.Stream.of(request.getLatitude(), request.getLongitude(), request.getAltitude(),
                        request.getSpeed(), request.getHeading(), request.getSatellites(), request.getAccuracy(), request.getTimestamp())
                .map(value -> value instanceof BigDecimal number ? number.stripTrailingZeros().toPlainString() : String.valueOf(value))
                .collect(java.util.stream.Collectors.joining("|"));
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * Get recent location history for a vehicle
     */
    public List<LocationData> getRecentLocationHistory(String vehicleId, int limit) {
        return locationDataRepository.findTopNByVehicleIdOrderByTimestampDesc(vehicleId, limit);
    }

    /**
     * Check if a vehicle is currently in any toll zone
     */
    public Optional<String> getCurrentTollZone(String vehicleId) {
        LocationData latestLocation = locationDataRepository
            .findTopByVehicleIdOrderByTimestampDesc(vehicleId);
        
        if (latestLocation == null || !latestLocation.getIsValid()) {
            return Optional.empty();
        }
        
        TollZoneDetectionResult zoneResult = performEnhancedTollZoneDetection(latestLocation, null);
        return Optional.ofNullable(zoneResult.getCurrentZoneId());
    }

    /**
     * Determine primary zone from multiple zones using cached toll zone data
     */
    private String determinePrimaryZoneWithCache(Set<String> zoneIds) {
        if (zoneIds.isEmpty()) {
            return null;
        }
        
        if (zoneIds.size() == 1) {
            return zoneIds.iterator().next();
        }
        
        // Multiple zones - find highest priority
        String primaryZoneId = null;
        int highestPriority = 0;
        
        for (String zoneIdStr : zoneIds) {
            try {
                UUID zoneId = UUID.fromString(zoneIdStr);
                
                // Try to get from cache first
                LocationDataCacheService.TollZoneCacheData cachedZone = cacheService.getCachedTollZone(zoneId);
                
                if (cachedZone != null) {
                    if (cachedZone.getPriority() != null && cachedZone.getPriority() > highestPriority) {
                        highestPriority = cachedZone.getPriority();
                        primaryZoneId = zoneIdStr;
                    }
                } else {
                    // Fallback to database lookup
                    Optional<TollZone> zoneOpt = tollZoneRepository.findById(zoneId);
                    if (zoneOpt.isPresent()) {
                        TollZone zone = zoneOpt.get();
                        if (zone.getPriority() != null && zone.getPriority() > highestPriority) {
                            highestPriority = zone.getPriority();
                            primaryZoneId = zoneIdStr;
                        }
                        
                        // Cache the zone for future use
                        cacheService.cacheTollZone(zone);
                    }
                }
            } catch (Exception e) {
                log.warn("Error processing zone ID: {}", zoneIdStr, e);
            }
        }
        
        return primaryZoneId;
    }

    /**
     * Get all toll zones containing a specific location
     */
    public List<TollZone> getTollZonesContainingLocation(LocationData locationData) {
        try {
            Point locationPoint = locationData.toPoint();
            if (locationPoint == null) {
                return List.of();
            }
            
            return tollZoneRepository.findZonesContainingPoint(
                locationData.getLatitude().doubleValue(),
                locationData.getLongitude().doubleValue()
            );
            
        } catch (Exception e) {
            log.error("Error getting toll zones for location: {}", locationData.getLocationId(), e);
            return List.of();
        }
    }
    
    /**
     * Check if a vehicle is currently within any toll zone
     */
    public boolean isVehicleInAnyTollZone(String vehicleId) {
        try {
            LocationData latestLocation = locationDataRepository
                .findTopByVehicleIdOrderByTimestampDesc(vehicleId);
            
            if (latestLocation == null || !latestLocation.getIsValid()) {
                return false;
            }
            
            Point locationPoint = latestLocation.toPoint();
            if (locationPoint == null) {
                return false;
            }
            
            List<TollZone> containingZones = tollZoneRepository.findZonesContainingPoint(
                latestLocation.getLatitude().doubleValue(),
                latestLocation.getLongitude().doubleValue()
            );
            return !containingZones.isEmpty();
            
        } catch (Exception e) {
            log.error("Error checking if vehicle {} is in any toll zone", vehicleId, e);
            return false;
        }
    }
    
    /**
     * Get active route segments for a vehicle
     */
    public List<RouteSegment> getActiveRouteSegments(String vehicleId) {
        return routeSegmentRepository.findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE);
    }
    
    /**
     * Force complete all active segments for a vehicle (emergency use)
     */
    @Transactional
    public void forceCompleteActiveSegments(String vehicleId, String reason) {
        try {
            List<RouteSegment> activeSegments = routeSegmentRepository
                .findByVehicleIdAndStatus(vehicleId, SegmentStatus.ACTIVE);
            
            LocationData latestLocation = locationDataRepository
                .findTopByVehicleIdOrderByTimestampDesc(vehicleId);
            
            for (RouteSegment segment : activeSegments) {
                if (latestLocation != null) {
                    segment.completeSegment(latestLocation.toPoint(), LocalDateTime.now());
                } else {
                    segment.setStatus(SegmentStatus.ERROR);
                }
                
                segment.setNotes("Force completed: " + reason);
                segment.addFraudFlag("FORCE_COMPLETED");
                routeSegmentRepository.save(segment);
            }
            
            log.info("Force completed {} active segments for vehicle {} - Reason: {}", 
                activeSegments.size(), vehicleId, reason);
            
        } catch (Exception e) {
            log.error("Error force completing active segments for vehicle: {}", vehicleId, e);
        }
    }
    
    /**
     * Result class for toll zone detection
     */
    public static class TollZoneDetectionResult {
        private final String currentZoneId;
        private final Set<String> currentZoneIds;
        private final Set<String> previousZoneIds;
        
        public TollZoneDetectionResult(String currentZoneId, Set<String> currentZoneIds, Set<String> previousZoneIds) {
            this.currentZoneId = currentZoneId;
            this.currentZoneIds = currentZoneIds != null ? currentZoneIds : Set.of();
            this.previousZoneIds = previousZoneIds != null ? previousZoneIds : Set.of();
        }
        
        public String getCurrentZoneId() {
            return currentZoneId;
        }
        
        public Set<String> getCurrentZoneIds() {
            return currentZoneIds;
        }
        
        public Set<String> getPreviousZoneIds() {
            return previousZoneIds;
        }
        
        public boolean hasZoneChange() {
            return !currentZoneIds.equals(previousZoneIds);
        }
        
        public boolean hasEnteredAnyZone() {
            return !currentZoneIds.isEmpty() && previousZoneIds.isEmpty();
        }
        
        public boolean hasExitedAllZones() {
            return currentZoneIds.isEmpty() && !previousZoneIds.isEmpty();
        }
    }
}
