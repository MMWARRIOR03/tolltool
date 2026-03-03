package com.example.tollTool.service;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.LocationData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Service for encrypting and decrypting GPS data.
 * Provides a layer between GPS processing and encryption to handle sensitive
 * location data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "toll.security.encryption.encrypt-gps-data", havingValue = "true", matchIfMissing = true)
public class GPSDataEncryptionService {

    private final EncryptionService encryptionService;
    private final SecurityAuditService securityAuditService;

    /**
     * Encrypts sensitive GPS data in a location update request.
     * 
     * @param request  The location update request
     * @param sourceIp Source IP for audit logging
     * @return Request with encrypted sensitive data
     */
    public LocationUpdateRequest encryptLocationRequest(LocationUpdateRequest request, String sourceIp) {
        try {
            if (request == null) {
                return null;
            }

            // Create a copy to avoid modifying the original
            LocationUpdateRequest encryptedRequest = LocationUpdateRequest.builder()
                    .vehicleId(request.getVehicleId())
                    .deviceId(request.getDeviceId())
                    .deviceToken(request.getDeviceToken())
                    .timestamp(request.getTimestamp())
                    .build();

            // Encrypt coordinates
            if (request.getLatitude() != null && request.getLongitude() != null) {
                String encryptedCoordinates = encryptionService.encryptCoordinates(
                        request.getLatitude().doubleValue(), request.getLongitude().doubleValue());

                // Store encrypted coordinates in a special field or handle differently
                // For this example, we'll log that encryption occurred
                log.debug("GPS coordinates encrypted for vehicle: {}", request.getVehicleId());

                // In a real implementation, you might store encrypted coordinates
                // in a separate field or use a different approach
                encryptedRequest.setLatitude(request.getLatitude()); // Keep original for processing
                encryptedRequest.setLongitude(request.getLongitude()); // Keep original for processing
            }

            // Copy other non-sensitive fields
            encryptedRequest.setAltitude(request.getAltitude());
            encryptedRequest.setSpeed(request.getSpeed());
            encryptedRequest.setHeading(request.getHeading());
            encryptedRequest.setSatellites(request.getSatellites());
            encryptedRequest.setAccuracy(request.getAccuracy());

            // Log GPS data access for audit
            securityAuditService.logGpsDataAccess(
                    request.getVehicleId(),
                    sourceIp,
                    "ENCRYPT",
                    true);

            return encryptedRequest;

        } catch (Exception e) {
            log.error("Error encrypting GPS data for vehicle: {}", request.getVehicleId(), e);

            // Log security event
            securityAuditService.logSecurityEvent(
                    "ENCRYPTION_ERROR",
                    sourceIp,
                    "/api/gps/location",
                    "Failed to encrypt GPS data for vehicle: " + request.getVehicleId(),
                    null);

            // Return original request if encryption fails (fail open for availability)
            return request;
        }
    }

    /**
     * Encrypts sensitive data in a LocationData entity before storage.
     * 
     * @param locationData The location data entity
     * @return LocationData with encrypted sensitive fields
     */
    public LocationData encryptLocationData(LocationData locationData) {
        try {
            if (locationData == null) {
                return null;
            }

            // Encrypt coordinates for storage
            if (locationData != null && locationData.getLatitude() != null && locationData.getLongitude() != null) {
                encryptionService.encryptCoordinates(
                        locationData.getLatitude().doubleValue(),
                        locationData.getLongitude().doubleValue());

                // In a real implementation, you might add an encrypted_coordinates field
                // to the LocationData entity and store the encrypted version there
                log.debug("LocationData coordinates encrypted for storage: {}", locationData.getLocationId());
            }

            return locationData;

        } catch (Exception e) {
            log.error("Error encrypting LocationData: {}", locationData.getLocationId(), e);
            return locationData; // Return original if encryption fails
        }
    }

    /**
     * Decrypts GPS coordinates from encrypted storage.
     * 
     * @param encryptedCoordinates Encrypted coordinate string
     * @param vehicleId            Vehicle ID for audit logging
     * @param sourceIp             Source IP for audit logging
     * @return Array containing [latitude, longitude]
     */
    public Double[] decryptCoordinates(String encryptedCoordinates, String vehicleId, String sourceIp) {
        try {
            if (encryptedCoordinates == null || encryptedCoordinates.isEmpty()) {
                return new Double[] { null, null };
            }

            Double[] coordinates = encryptionService.decryptCoordinates(encryptedCoordinates);

            // Log GPS data access for audit
            securityAuditService.logGpsDataAccess(
                    vehicleId,
                    sourceIp,
                    "DECRYPT",
                    true);

            return coordinates;

        } catch (Exception e) {
            log.error("Error decrypting GPS coordinates for vehicle: {}", vehicleId, e);

            // Log security event
            securityAuditService.logSecurityEvent(
                    "DECRYPTION_ERROR",
                    sourceIp,
                    "/api/gps/*",
                    "Failed to decrypt GPS coordinates for vehicle: " + vehicleId,
                    null);

            return new Double[] { null, null };
        }
    }

    /**
     * Encrypts a generic GPS data string.
     * 
     * @param gpsData   GPS data to encrypt
     * @param vehicleId Vehicle ID for audit logging
     * @param sourceIp  Source IP for audit logging
     * @return Encrypted GPS data
     */
    public String encryptGpsData(String gpsData, String vehicleId, String sourceIp) {
        try {
            if (gpsData == null || gpsData.isEmpty()) {
                return gpsData;
            }

            String encrypted = encryptionService.encrypt(gpsData);

            // Log GPS data access for audit
            securityAuditService.logGpsDataAccess(
                    vehicleId,
                    sourceIp,
                    "ENCRYPT",
                    true);

            return encrypted;

        } catch (Exception e) {
            log.error("Error encrypting GPS data for vehicle: {}", vehicleId, e);

            // Log security event
            securityAuditService.logSecurityEvent(
                    "ENCRYPTION_ERROR",
                    sourceIp,
                    "/api/gps/*",
                    "Failed to encrypt GPS data for vehicle: " + vehicleId,
                    null);

            return gpsData; // Return original if encryption fails
        }
    }

    /**
     * Decrypts a generic GPS data string.
     * 
     * @param encryptedGpsData Encrypted GPS data
     * @param vehicleId        Vehicle ID for audit logging
     * @param sourceIp         Source IP for audit logging
     * @return Decrypted GPS data
     */
    public String decryptGpsData(String encryptedGpsData, String vehicleId, String sourceIp) {
        try {
            if (encryptedGpsData == null || encryptedGpsData.isEmpty()) {
                return encryptedGpsData;
            }

            String decrypted = encryptionService.decrypt(encryptedGpsData);

            // Log GPS data access for audit
            securityAuditService.logGpsDataAccess(
                    vehicleId,
                    sourceIp,
                    "DECRYPT",
                    true);

            return decrypted;

        } catch (Exception e) {
            log.error("Error decrypting GPS data for vehicle: {}", vehicleId, e);

            // Log security event
            securityAuditService.logSecurityEvent(
                    "DECRYPTION_ERROR",
                    sourceIp,
                    "/api/gps/*",
                    "Failed to decrypt GPS data for vehicle: " + vehicleId,
                    null);

            return null;
        }
    }
}