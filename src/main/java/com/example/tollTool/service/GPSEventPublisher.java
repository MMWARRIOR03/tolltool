package com.example.tollTool.service;

import com.example.tollTool.dto.event.LocationUpdateEvent;
import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollZone;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Specialized service for publishing GPS-related events to RabbitMQ.
 * Handles location updates, zone transitions, and GPS validation events.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GPSEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publish a location update event when GPS coordinates are received
     * @param locationData the GPS location data
     * @param previousZone the previous toll zone (null if none)
     * @param currentZone the current toll zone (null if none)
     */
    public void publishLocationUpdate(LocationData locationData, TollZone previousZone, TollZone currentZone) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("LOCATION_UPDATE")
                .vehicleId(locationData.getVehicleId())
                .source("GPSProcessingService")
                .latitude(locationData.getLatitude())
                .longitude(locationData.getLongitude())
                .speed(locationData.getSpeed() != null ? locationData.getSpeed() : BigDecimal.ZERO)
                .previousZone(previousZone != null ? previousZone.getZoneName() : null)
                .currentZone(currentZone != null ? currentZone.getZoneName() : null)
                .timestamp(locationData.getTimestamp())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.debug("Published GPS location update: vehicleId={}, lat={}, lon={}, zone transition: {} -> {}", 
                    locationData.getVehicleId(), locationData.getLatitude(), locationData.getLongitude(),
                    previousZone != null ? previousZone.getZoneName() : "none",
                    currentZone != null ? currentZone.getZoneName() : "none");

        } catch (Exception e) {
            log.error("Failed to publish GPS location update for vehicle: {}", locationData.getVehicleId(), e);
        }
    }

    /**
     * Publish a zone entry event when a vehicle enters a toll zone
     * @param vehicleId the vehicle ID
     * @param tollZone the toll zone being entered
     * @param entryCoordinates the entry coordinates
     * @param timestamp the entry timestamp
     */
    public void publishZoneEntryEvent(String vehicleId, TollZone tollZone, LocationData entryCoordinates, LocalDateTime timestamp) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("ZONE_ENTRY")
                .vehicleId(vehicleId)
                .source("GPSProcessingService")
                .latitude(entryCoordinates.getLatitude())
                .longitude(entryCoordinates.getLongitude())
                .speed(entryCoordinates.getSpeed() != null ? entryCoordinates.getSpeed() : BigDecimal.ZERO)
                .previousZone(null)
                .currentZone(tollZone.getZoneName())
                .timestamp(timestamp)
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.zone.entry",
                event
            );

            log.info("Published zone entry event: vehicleId={}, zone={}, coordinates=[{}, {}]", 
                    vehicleId, tollZone.getZoneName(), entryCoordinates.getLatitude(), entryCoordinates.getLongitude());

        } catch (Exception e) {
            log.error("Failed to publish zone entry event for vehicle: {} in zone: {}", vehicleId, tollZone.getZoneName(), e);
        }
    }

    /**
     * Publish a zone exit event when a vehicle exits a toll zone
     * @param vehicleId the vehicle ID
     * @param tollZone the toll zone being exited
     * @param exitCoordinates the exit coordinates
     * @param timestamp the exit timestamp
     */
    public void publishZoneExitEvent(String vehicleId, TollZone tollZone, LocationData exitCoordinates, LocalDateTime timestamp) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("ZONE_EXIT")
                .vehicleId(vehicleId)
                .source("GPSProcessingService")
                .latitude(exitCoordinates.getLatitude())
                .longitude(exitCoordinates.getLongitude())
                .speed(exitCoordinates.getSpeed() != null ? exitCoordinates.getSpeed() : BigDecimal.ZERO)
                .previousZone(tollZone.getZoneName())
                .currentZone(null)
                .timestamp(timestamp)
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.zone.exit",
                event
            );

            log.info("Published zone exit event: vehicleId={}, zone={}, coordinates=[{}, {}]", 
                    vehicleId, tollZone.getZoneName(), exitCoordinates.getLatitude(), exitCoordinates.getLongitude());

        } catch (Exception e) {
            log.error("Failed to publish zone exit event for vehicle: {} from zone: {}", vehicleId, tollZone.getZoneName(), e);
        }
    }

    /**
     * Publish a batch GPS processing event for multiple location updates
     * @param vehicleId the vehicle ID
     * @param locationDataList list of location data processed
     * @param processingTimeMs time taken to process the batch
     * @param validLocations number of valid locations in the batch
     * @param invalidLocations number of invalid locations in the batch
     */
    public void publishBatchGPSProcessingEvent(String vehicleId, List<LocationData> locationDataList, 
                                             long processingTimeMs, int validLocations, int invalidLocations) {
        try {
            // Use the first valid location for event coordinates, or zeros if none
            LocationData firstLocation = locationDataList.stream()
                .filter(LocationData::getIsValid)
                .findFirst()
                .orElse(null);

            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("BATCH_GPS_PROCESSED")
                .vehicleId(vehicleId)
                .source("BatchLocationDataService")
                .latitude(firstLocation != null ? firstLocation.getLatitude() : BigDecimal.ZERO)
                .longitude(firstLocation != null ? firstLocation.getLongitude() : BigDecimal.ZERO)
                .speed(BigDecimal.ZERO)
                .previousZone("BATCH_PROCESSING")
                .currentZone(String.format("PROCESSED_%d_LOCATIONS", locationDataList.size()))
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.batch.processed",
                event
            );

            log.info("Published batch GPS processing event: vehicleId={}, totalLocations={}, valid={}, invalid={}, processingTime={}ms", 
                    vehicleId, locationDataList.size(), validLocations, invalidLocations, processingTimeMs);

        } catch (Exception e) {
            log.error("Failed to publish batch GPS processing event for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Publish a GPS validation failure event
     * @param vehicleId the vehicle ID
     * @param locationData the invalid location data
     * @param validationErrors list of validation error messages
     */
    public void publishGPSValidationFailureEvent(String vehicleId, LocationData locationData, List<String> validationErrors) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("GPS_VALIDATION_FAILURE")
                .vehicleId(vehicleId)
                .source("GPSValidationService")
                .latitude(locationData.getLatitude())
                .longitude(locationData.getLongitude())
                .speed(locationData.getSpeed() != null ? locationData.getSpeed() : BigDecimal.ZERO)
                .previousZone("VALIDATION_FAILED")
                .currentZone(String.join(", ", validationErrors))
                .timestamp(locationData.getTimestamp())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.validation.failed",
                event
            );

            log.warn("Published GPS validation failure event: vehicleId={}, errors={}, coordinates=[{}, {}]", 
                    vehicleId, validationErrors, locationData.getLatitude(), locationData.getLongitude());

        } catch (Exception e) {
            log.error("Failed to publish GPS validation failure event for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Publish a GPS signal lost event when GPS signal is lost for extended period
     * @param vehicleId the vehicle ID
     * @param lastKnownLocation the last known valid location
     * @param signalLostDurationSeconds duration of signal loss in seconds
     */
    public void publishGPSSignalLostEvent(String vehicleId, LocationData lastKnownLocation, long signalLostDurationSeconds) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("GPS_SIGNAL_LOST")
                .vehicleId(vehicleId)
                .source("GPSProcessingService")
                .latitude(lastKnownLocation.getLatitude())
                .longitude(lastKnownLocation.getLongitude())
                .speed(BigDecimal.ZERO)
                .previousZone("GPS_ACTIVE")
                .currentZone("SIGNAL_LOST")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.signal.lost",
                event
            );

            log.warn("Published GPS signal lost event: vehicleId={}, duration={}s, lastKnownLocation=[{}, {}]", 
                    vehicleId, signalLostDurationSeconds, lastKnownLocation.getLatitude(), lastKnownLocation.getLongitude());

        } catch (Exception e) {
            log.error("Failed to publish GPS signal lost event for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Publish a GPS signal restored event when GPS signal is restored after being lost
     * @param vehicleId the vehicle ID
     * @param restoredLocation the first valid location after restoration
     * @param signalLostDurationSeconds duration of signal loss in seconds
     */
    public void publishGPSSignalRestoredEvent(String vehicleId, LocationData restoredLocation, long signalLostDurationSeconds) {
        try {
            LocationUpdateEvent event = LocationUpdateEvent.builder()
                .eventType("GPS_SIGNAL_RESTORED")
                .vehicleId(vehicleId)
                .source("GPSProcessingService")
                .latitude(restoredLocation.getLatitude())
                .longitude(restoredLocation.getLongitude())
                .speed(restoredLocation.getSpeed() != null ? restoredLocation.getSpeed() : BigDecimal.ZERO)
                .previousZone("SIGNAL_LOST")
                .currentZone("GPS_RESTORED")
                .timestamp(restoredLocation.getTimestamp())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "gps.signal.restored",
                event
            );

            log.info("Published GPS signal restored event: vehicleId={}, outage={}s, restoredLocation=[{}, {}]", 
                    vehicleId, signalLostDurationSeconds, restoredLocation.getLatitude(), restoredLocation.getLongitude());

        } catch (Exception e) {
            log.error("Failed to publish GPS signal restored event for vehicle: {}", vehicleId, e);
        }
    }
}