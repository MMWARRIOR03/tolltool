package com.example.tollTool.service;

import com.example.tollTool.config.ExternalSystemProperties;
import com.example.tollTool.dto.VehicleValidationRequest;
import com.example.tollTool.dto.VehicleValidationResponse;
import com.example.tollTool.entity.Vehicle;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.*;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Map;

@Service
public class RtoIntegrationService {

    private static final Logger logger = LoggerFactory.getLogger(RtoIntegrationService.class);

    @Autowired
    @Qualifier("rtoRestTemplate")
    private RestTemplate restTemplate;

    @Autowired
    private ExternalSystemProperties externalSystemProperties;

    @Autowired
    private ApiKeyManagementService apiKeyManagementService;

    @Autowired
    private SecurityAuditService securityAuditService;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Validates vehicle registration with RTO database
     */
    @Retryable(value = {RestClientException.class}, 
               maxAttemptsExpression = "#{@externalSystemProperties.rto.maxRetryAttempts}",
               backoff = @Backoff(delayExpression = "#{@externalSystemProperties.rto.retryDelay.toMillis()}"))
    public VehicleValidationResponse validateVehicleRegistration(String registrationNumber) {
        if (!externalSystemProperties.getRto().isEnabled()) {
            logger.warn("RTO integration is disabled");
            return createDisabledResponse();
        }

        try {
            logger.info("Validating vehicle registration with RTO: {}", registrationNumber);

            VehicleValidationRequest request = new VehicleValidationRequest();
            request.setRegistrationNumber(registrationNumber);
            request.setRequestId(generateRequestId());
            request.setTimestamp(LocalDateTime.now());

            String url = externalSystemProperties.getRto().getBaseUrl() + 
                        externalSystemProperties.getRto().getVehicleValidationEndpoint();

            HttpHeaders headers = createRtoHeaders();
            HttpEntity<VehicleValidationRequest> entity = new HttpEntity<>(request, headers);

            ResponseEntity<VehicleValidationResponse> response = restTemplate.exchange(
                url, HttpMethod.POST, entity, VehicleValidationResponse.class);

            VehicleValidationResponse validationResponse = response.getBody();
            
            if (validationResponse != null) {
                logValidationResult(registrationNumber, validationResponse);
                return validationResponse;
            } else {
                logger.error("Empty response from RTO service for vehicle: {}", registrationNumber);
                return createErrorResponse("Empty response from RTO service");
            }

        } catch (Exception e) {
            logger.error("Error validating vehicle registration with RTO: {}", registrationNumber, e);
            securityAuditService.logSecurityEvent("RTO_VALIDATION_ERROR", 
                Map.of("registrationNumber", registrationNumber, "error", e.getMessage()));
            return createErrorResponse("RTO validation failed: " + e.getMessage());
        }
    }

    /**
     * Verifies vehicle ownership with RTO database
     */
    @Retryable(value = {RestClientException.class}, 
               maxAttemptsExpression = "#{@externalSystemProperties.rto.maxRetryAttempts}",
               backoff = @Backoff(delayExpression = "#{@externalSystemProperties.rto.retryDelay.toMillis()}"))
    public VehicleValidationResponse verifyVehicleOwnership(String registrationNumber, String ownerId) {
        if (!externalSystemProperties.getRto().isEnabled()) {
            logger.warn("RTO integration is disabled");
            return createDisabledResponse();
        }

        try {
            logger.info("Verifying vehicle ownership with RTO: {} for owner: {}", registrationNumber, ownerId);

            VehicleValidationRequest request = new VehicleValidationRequest();
            request.setRegistrationNumber(registrationNumber);
            request.setOwnerId(ownerId);
            request.setRequestId(generateRequestId());
            request.setTimestamp(LocalDateTime.now());

            String url = externalSystemProperties.getRto().getBaseUrl() + 
                        externalSystemProperties.getRto().getOwnershipVerificationEndpoint();

            HttpHeaders headers = createRtoHeaders();
            HttpEntity<VehicleValidationRequest> entity = new HttpEntity<>(request, headers);

            ResponseEntity<VehicleValidationResponse> response = restTemplate.exchange(
                url, HttpMethod.POST, entity, VehicleValidationResponse.class);

            VehicleValidationResponse validationResponse = response.getBody();
            
            if (validationResponse != null) {
                logOwnershipVerificationResult(registrationNumber, ownerId, validationResponse);
                return validationResponse;
            } else {
                logger.error("Empty response from RTO service for ownership verification: {}", registrationNumber);
                return createErrorResponse("Empty response from RTO service");
            }

        } catch (Exception e) {
            logger.error("Error verifying vehicle ownership with RTO: {} for owner: {}", 
                registrationNumber, ownerId, e);
            securityAuditService.logSecurityEvent("RTO_OWNERSHIP_VERIFICATION_ERROR", 
                Map.of("registrationNumber", registrationNumber, "ownerId", ownerId, "error", e.getMessage()));
            return createErrorResponse("RTO ownership verification failed: " + e.getMessage());
        }
    }

    /**
     * Validates vehicle details against RTO database during registration
     */
    public boolean validateVehicleForRegistration(Vehicle vehicle) {
        try {
            VehicleValidationResponse validationResponse = 
                validateVehicleRegistration(vehicle.getRegistrationNumber());

            if (!validationResponse.isValid()) {
                logger.warn("Vehicle registration validation failed: {}", vehicle.getRegistrationNumber());
                return false;
            }

            // Additional validation checks
            if (!validateVehicleType(vehicle, validationResponse)) {
                logger.warn("Vehicle type mismatch for: {}", vehicle.getRegistrationNumber());
                return false;
            }

            if (!validateVehicleStatus(validationResponse)) {
                logger.warn("Vehicle status invalid for: {}", vehicle.getRegistrationNumber());
                return false;
            }

            // Verify ownership if owner ID is provided
            if (vehicle.getOwnerId() != null) {
                VehicleValidationResponse ownershipResponse = 
                    verifyVehicleOwnership(vehicle.getRegistrationNumber(), vehicle.getOwnerId());
                
                if (!ownershipResponse.isValid()) {
                    logger.warn("Vehicle ownership verification failed: {}", vehicle.getRegistrationNumber());
                    return false;
                }
            }

            securityAuditService.logSecurityEvent("VEHICLE_RTO_VALIDATION_SUCCESS", 
                Map.of("registrationNumber", vehicle.getRegistrationNumber(), 
                       "vehicleType", vehicle.getVehicleType().toString()));

            return true;

        } catch (Exception e) {
            logger.error("Error validating vehicle for registration: {}", vehicle.getRegistrationNumber(), e);
            securityAuditService.logSecurityEvent("VEHICLE_RTO_VALIDATION_ERROR", 
                Map.of("registrationNumber", vehicle.getRegistrationNumber(), "error", e.getMessage()));
            return false;
        }
    }

    /**
     * Checks if RTO service is available
     */
    public boolean isRtoServiceAvailable() {
        if (!externalSystemProperties.getRto().isEnabled()) {
            return false;
        }

        try {
            String url = externalSystemProperties.getRto().getBaseUrl() + "/health";
            HttpHeaders headers = createRtoHeaders();
            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                url, HttpMethod.GET, entity, String.class);

            return response.getStatusCode() == HttpStatus.OK;

        } catch (Exception e) {
            logger.error("RTO service health check failed", e);
            return false;
        }
    }

    private HttpHeaders createRtoHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        
        Map<String, String> apiKeyHeaders = apiKeyManagementService.getApiKeyHeaders("rto");
        apiKeyHeaders.forEach(headers::set);
        
        return headers;
    }

    private String generateRequestId() {
        return "RTO_" + System.currentTimeMillis() + "_" + 
               (int)(Math.random() * 1000);
    }

    private VehicleValidationResponse createDisabledResponse() {
        VehicleValidationResponse response = new VehicleValidationResponse();
        response.setValid(true); // Allow validation when service is disabled
        response.setMessage("RTO integration is disabled - validation bypassed");
        response.setResponseCode("DISABLED");
        return response;
    }

    private VehicleValidationResponse createErrorResponse(String message) {
        VehicleValidationResponse response = new VehicleValidationResponse();
        response.setValid(false);
        response.setMessage(message);
        response.setResponseCode("ERROR");
        return response;
    }

    private void logValidationResult(String registrationNumber, VehicleValidationResponse response) {
        if (response.isValid()) {
            logger.info("RTO validation successful for vehicle: {}", registrationNumber);
            securityAuditService.logSecurityEvent("RTO_VALIDATION_SUCCESS", 
                Map.of("registrationNumber", registrationNumber, "responseCode", response.getResponseCode()));
        } else {
            logger.warn("RTO validation failed for vehicle: {} - {}", registrationNumber, response.getMessage());
            securityAuditService.logSecurityEvent("RTO_VALIDATION_FAILED", 
                Map.of("registrationNumber", registrationNumber, "reason", response.getMessage()));
        }
    }

    private void logOwnershipVerificationResult(String registrationNumber, String ownerId, 
                                              VehicleValidationResponse response) {
        if (response.isValid()) {
            logger.info("RTO ownership verification successful for vehicle: {} owner: {}", 
                registrationNumber, ownerId);
            securityAuditService.logSecurityEvent("RTO_OWNERSHIP_VERIFICATION_SUCCESS", 
                Map.of("registrationNumber", registrationNumber, "ownerId", ownerId));
        } else {
            logger.warn("RTO ownership verification failed for vehicle: {} owner: {} - {}", 
                registrationNumber, ownerId, response.getMessage());
            securityAuditService.logSecurityEvent("RTO_OWNERSHIP_VERIFICATION_FAILED", 
                Map.of("registrationNumber", registrationNumber, "ownerId", ownerId, 
                       "reason", response.getMessage()));
        }
    }

    private boolean validateVehicleType(Vehicle vehicle, VehicleValidationResponse response) {
        // Compare vehicle type from our system with RTO response
        if (response.getVehicleDetails() != null && response.getVehicleDetails().getVehicleType() != null) {
            return vehicle.getVehicleType().toString().equalsIgnoreCase(response.getVehicleDetails().getVehicleType());
        }
        return true; // Allow if RTO doesn't provide vehicle type
    }

    private boolean validateVehicleStatus(VehicleValidationResponse response) {
        // Check if vehicle is active and not blacklisted in RTO
        if (response.getVehicleDetails() != null) {
            String status = response.getVehicleDetails().getStatus();
            return "ACTIVE".equalsIgnoreCase(status) || "VALID".equalsIgnoreCase(status);
        }
        return true; // Allow if status is not provided
    }
}