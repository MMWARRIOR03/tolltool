package com.example.tollTool.controller;

import com.example.tollTool.dto.*;
import com.example.tollTool.service.RtoIntegrationService;
import com.example.tollTool.service.GovernmentIntegrationService;
import com.example.tollTool.service.ApiKeyManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/external-auth")
@Tag(name = "External Authentication", description = "External system authentication and integration APIs")
public class ExternalAuthController {

    private static final Logger logger = LoggerFactory.getLogger(ExternalAuthController.class);

    @Autowired
    private RtoIntegrationService rtoIntegrationService;

    @Autowired
    private GovernmentIntegrationService governmentIntegrationService;

    @Autowired
    private ApiKeyManagementService apiKeyManagementService;

    @PostMapping("/rto/validate-vehicle")
    @Operation(summary = "Validate vehicle with RTO database")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<VehicleValidationResponse> validateVehicleWithRto(
            @Parameter(description = "Vehicle registration number") 
            @RequestParam String registrationNumber) {
        
        logger.info("Received RTO vehicle validation request for: {}", registrationNumber);
        
        try {
            VehicleValidationResponse response = rtoIntegrationService.validateVehicleRegistration(registrationNumber);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error validating vehicle with RTO: {}", registrationNumber, e);
            VehicleValidationResponse errorResponse = new VehicleValidationResponse();
            errorResponse.setValid(false);
            errorResponse.setMessage("RTO validation failed: " + e.getMessage());
            errorResponse.setResponseCode("ERROR");
            return ResponseEntity.ok(errorResponse);
        }
    }

    @PostMapping("/rto/verify-ownership")
    @Operation(summary = "Verify vehicle ownership with RTO database")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<VehicleValidationResponse> verifyVehicleOwnership(
            @Parameter(description = "Vehicle registration number") 
            @RequestParam String registrationNumber,
            @Parameter(description = "Owner ID") 
            @RequestParam String ownerId) {
        
        logger.info("Received RTO ownership verification request for: {} owner: {}", registrationNumber, ownerId);
        
        try {
            VehicleValidationResponse response = rtoIntegrationService.verifyVehicleOwnership(registrationNumber, ownerId);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error verifying vehicle ownership with RTO: {} owner: {}", registrationNumber, ownerId, e);
            VehicleValidationResponse errorResponse = new VehicleValidationResponse();
            errorResponse.setValid(false);
            errorResponse.setMessage("RTO ownership verification failed: " + e.getMessage());
            errorResponse.setResponseCode("ERROR");
            return ResponseEntity.ok(errorResponse);
        }
    }

    @PostMapping("/government/submit-compliance-report")
    @Operation(summary = "Submit compliance report to government database")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ComplianceReportResponse> submitComplianceReport(
            @Valid @RequestBody ComplianceReportRequest reportRequest) {
        
        logger.info("Received government compliance report submission: {}", reportRequest.getReportId());
        
        try {
            ComplianceReportResponse response = governmentIntegrationService.submitComplianceReport(reportRequest);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error submitting compliance report: {}", reportRequest.getReportId(), e);
            ComplianceReportResponse errorResponse = new ComplianceReportResponse();
            errorResponse.setSuccess(false);
            errorResponse.setMessage("Compliance report submission failed: " + e.getMessage());
            errorResponse.setResponseCode("ERROR");
            return ResponseEntity.ok(errorResponse);
        }
    }

    @PostMapping("/government/submit-audit-data")
    @Operation(summary = "Submit audit data to government database")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AuditDataSubmissionResponse> submitAuditData(
            @Valid @RequestBody AuditDataSubmissionRequest auditRequest) {
        
        logger.info("Received government audit data submission: {}", auditRequest.getSubmissionId());
        
        try {
            AuditDataSubmissionResponse response = governmentIntegrationService.submitAuditData(auditRequest);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error submitting audit data: {}", auditRequest.getSubmissionId(), e);
            AuditDataSubmissionResponse errorResponse = new AuditDataSubmissionResponse();
            errorResponse.setSuccess(false);
            errorResponse.setMessage("Audit data submission failed: " + e.getMessage());
            errorResponse.setResponseCode("ERROR");
            return ResponseEntity.ok(errorResponse);
        }
    }

    @PostMapping("/government/validate-vehicle-registry")
    @Operation(summary = "Validate vehicle with government registry")
    @PreAuthorize("hasRole('ADMIN') or hasRole('OPERATOR')")
    public ResponseEntity<Map<String, Object>> validateVehicleWithGovernmentRegistry(
            @Parameter(description = "Vehicle registration number") 
            @RequestParam String registrationNumber) {
        
        logger.info("Received government registry validation request for: {}", registrationNumber);
        
        try {
            boolean isValid = governmentIntegrationService.validateVehicleWithGovernmentRegistry(registrationNumber);
            return ResponseEntity.ok(Map.of(
                "registration_number", registrationNumber,
                "is_valid", isValid,
                "timestamp", LocalDateTime.now(),
                "message", isValid ? "Vehicle validated successfully" : "Vehicle validation failed"
            ));
        } catch (Exception e) {
            logger.error("Error validating vehicle with government registry: {}", registrationNumber, e);
            return ResponseEntity.ok(Map.of(
                "registration_number", registrationNumber,
                "is_valid", false,
                "timestamp", LocalDateTime.now(),
                "message", "Government registry validation failed: " + e.getMessage()
            ));
        }
    }

    @GetMapping("/system-status")
    @Operation(summary = "Check external system availability")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> getExternalSystemStatus() {
        
        logger.info("Checking external system status");
        
        try {
            boolean rtoAvailable = rtoIntegrationService.isRtoServiceAvailable();
            boolean governmentAvailable = governmentIntegrationService.isGovernmentServiceAvailable();
            
            return ResponseEntity.ok(Map.of(
                "rto_service", Map.of(
                    "available", rtoAvailable,
                    "status", rtoAvailable ? "ONLINE" : "OFFLINE"
                ),
                "government_service", Map.of(
                    "available", governmentAvailable,
                    "status", governmentAvailable ? "ONLINE" : "OFFLINE"
                ),
                "overall_status", (rtoAvailable && governmentAvailable) ? "HEALTHY" : "DEGRADED",
                "timestamp", LocalDateTime.now()
            ));
        } catch (Exception e) {
            logger.error("Error checking external system status", e);
            return ResponseEntity.ok(Map.of(
                "rto_service", Map.of("available", false, "status", "ERROR"),
                "government_service", Map.of("available", false, "status", "ERROR"),
                "overall_status", "ERROR",
                "timestamp", LocalDateTime.now(),
                "error", e.getMessage()
            ));
        }
    }

    @PostMapping("/api-keys/rotate")
    @Operation(summary = "Manually trigger API key rotation")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> rotateApiKeys() {
        
        logger.info("Manual API key rotation triggered");
        
        try {
            apiKeyManagementService.rotateApiKeys();
            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "API key rotation completed successfully",
                "timestamp", LocalDateTime.now()
            ));
        } catch (Exception e) {
            logger.error("Error during manual API key rotation", e);
            return ResponseEntity.ok(Map.of(
                "success", false,
                "message", "API key rotation failed: " + e.getMessage(),
                "timestamp", LocalDateTime.now()
            ));
        }
    }

    @PostMapping("/api-keys/validate")
    @Operation(summary = "Validate API key request signature")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> validateApiKeyRequest(
            @Parameter(description = "Service name") @RequestParam String serviceName,
            @Parameter(description = "Request signature") @RequestParam String signature,
            @Parameter(description = "Request timestamp") @RequestParam String timestamp) {
        
        logger.info("API key validation request for service: {}", serviceName);
        
        try {
            boolean isValid = apiKeyManagementService.validateApiKeyRequest(serviceName, signature, timestamp);
            return ResponseEntity.ok(Map.of(
                "service_name", serviceName,
                "is_valid", isValid,
                "timestamp", LocalDateTime.now(),
                "message", isValid ? "API key validation successful" : "API key validation failed"
            ));
        } catch (Exception e) {
            logger.error("Error validating API key request for service: {}", serviceName, e);
            return ResponseEntity.ok(Map.of(
                "service_name", serviceName,
                "is_valid", false,
                "timestamp", LocalDateTime.now(),
                "message", "API key validation error: " + e.getMessage()
            ));
        }
    }
}