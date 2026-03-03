package com.example.tollTool.service;

import com.example.tollTool.config.ExternalSystemProperties;
import com.example.tollTool.dto.ComplianceReportRequest;
import com.example.tollTool.dto.ComplianceReportResponse;
import com.example.tollTool.dto.AuditDataSubmissionRequest;
import com.example.tollTool.dto.AuditDataSubmissionResponse;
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
import java.util.List;
import java.util.Map;

@Service
public class GovernmentIntegrationService {

    private static final Logger logger = LoggerFactory.getLogger(GovernmentIntegrationService.class);

    @Autowired
    @Qualifier("governmentRestTemplate")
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
     * Submits compliance report to government database
     */
    @Retryable(value = {RestClientException.class}, 
               maxAttemptsExpression = "#{@externalSystemProperties.government.maxRetryAttempts}",
               backoff = @Backoff(delayExpression = "#{@externalSystemProperties.government.retryDelay.toMillis()}"))
    public ComplianceReportResponse submitComplianceReport(ComplianceReportRequest reportRequest) {
        if (!externalSystemProperties.getGovernment().isEnabled()) {
            logger.warn("Government integration is disabled");
            return createDisabledComplianceResponse();
        }

        try {
            logger.info("Submitting compliance report to government database: {}", reportRequest.getReportId());

            String url = externalSystemProperties.getGovernment().getBaseUrl() + 
                        externalSystemProperties.getGovernment().getComplianceReportingEndpoint();

            HttpHeaders headers = createGovernmentHeaders();
            HttpEntity<ComplianceReportRequest> entity = new HttpEntity<>(reportRequest, headers);

            ResponseEntity<ComplianceReportResponse> response = restTemplate.exchange(
                url, HttpMethod.POST, entity, ComplianceReportResponse.class);

            ComplianceReportResponse complianceResponse = response.getBody();
            
            if (complianceResponse != null) {
                logComplianceSubmissionResult(reportRequest.getReportId(), complianceResponse);
                return complianceResponse;
            } else {
                logger.error("Empty response from government service for compliance report: {}", 
                    reportRequest.getReportId());
                return createErrorComplianceResponse("Empty response from government service");
            }

        } catch (Exception e) {
            logger.error("Error submitting compliance report to government: {}", 
                reportRequest.getReportId(), e);
            securityAuditService.logSecurityEvent("GOVERNMENT_COMPLIANCE_SUBMISSION_ERROR", 
                Map.of("reportId", reportRequest.getReportId(), "error", e.getMessage()));
            return createErrorComplianceResponse("Government compliance submission failed: " + e.getMessage());
        }
    }

    /**
     * Submits audit data to government database
     */
    @Retryable(value = {RestClientException.class}, 
               maxAttemptsExpression = "#{@externalSystemProperties.government.maxRetryAttempts}",
               backoff = @Backoff(delayExpression = "#{@externalSystemProperties.government.retryDelay.toMillis()}"))
    public AuditDataSubmissionResponse submitAuditData(AuditDataSubmissionRequest auditRequest) {
        if (!externalSystemProperties.getGovernment().isEnabled()) {
            logger.warn("Government integration is disabled");
            return createDisabledAuditResponse();
        }

        try {
            logger.info("Submitting audit data to government database: {}", auditRequest.getSubmissionId());

            String url = externalSystemProperties.getGovernment().getBaseUrl() + 
                        externalSystemProperties.getGovernment().getAuditDataEndpoint();

            HttpHeaders headers = createGovernmentHeaders();
            HttpEntity<AuditDataSubmissionRequest> entity = new HttpEntity<>(auditRequest, headers);

            ResponseEntity<AuditDataSubmissionResponse> response = restTemplate.exchange(
                url, HttpMethod.POST, entity, AuditDataSubmissionResponse.class);

            AuditDataSubmissionResponse auditResponse = response.getBody();
            
            if (auditResponse != null) {
                logAuditSubmissionResult(auditRequest.getSubmissionId(), auditResponse);
                return auditResponse;
            } else {
                logger.error("Empty response from government service for audit data: {}", 
                    auditRequest.getSubmissionId());
                return createErrorAuditResponse("Empty response from government service");
            }

        } catch (Exception e) {
            logger.error("Error submitting audit data to government: {}", 
                auditRequest.getSubmissionId(), e);
            securityAuditService.logSecurityEvent("GOVERNMENT_AUDIT_SUBMISSION_ERROR", 
                Map.of("submissionId", auditRequest.getSubmissionId(), "error", e.getMessage()));
            return createErrorAuditResponse("Government audit submission failed: " + e.getMessage());
        }
    }

    /**
     * Validates vehicle against government registry
     */
    @Retryable(value = {RestClientException.class}, 
               maxAttemptsExpression = "#{@externalSystemProperties.government.maxRetryAttempts}",
               backoff = @Backoff(delayExpression = "#{@externalSystemProperties.government.retryDelay.toMillis()}"))
    public boolean validateVehicleWithGovernmentRegistry(String registrationNumber) {
        if (!externalSystemProperties.getGovernment().isEnabled()) {
            logger.warn("Government integration is disabled");
            return true; // Allow validation when service is disabled
        }

        try {
            logger.info("Validating vehicle with government registry: {}", registrationNumber);

            String url = externalSystemProperties.getGovernment().getBaseUrl() + 
                        externalSystemProperties.getGovernment().getVehicleRegistryEndpoint() + 
                        "/" + registrationNumber;

            HttpHeaders headers = createGovernmentHeaders();
            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<Map> response = restTemplate.exchange(
                url, HttpMethod.GET, entity, Map.class);

            if (response.getStatusCode() == HttpStatus.OK && response.getBody() != null) {
                Map<String, Object> responseBody = response.getBody();
                Boolean isValid = (Boolean) responseBody.get("is_valid");
                
                if (isValid != null && isValid) {
                    logger.info("Government registry validation successful for vehicle: {}", registrationNumber);
                    securityAuditService.logSecurityEvent("GOVERNMENT_REGISTRY_VALIDATION_SUCCESS", 
                        Map.of("registrationNumber", registrationNumber));
                    return true;
                } else {
                    logger.warn("Government registry validation failed for vehicle: {}", registrationNumber);
                    securityAuditService.logSecurityEvent("GOVERNMENT_REGISTRY_VALIDATION_FAILED", 
                        Map.of("registrationNumber", registrationNumber));
                    return false;
                }
            }

            return false;

        } catch (Exception e) {
            logger.error("Error validating vehicle with government registry: {}", registrationNumber, e);
            securityAuditService.logSecurityEvent("GOVERNMENT_REGISTRY_VALIDATION_ERROR", 
                Map.of("registrationNumber", registrationNumber, "error", e.getMessage()));
            return false;
        }
    }

    /**
     * Submits daily transaction summary to government for compliance
     */
    public ComplianceReportResponse submitDailyTransactionSummary(LocalDateTime reportDate, 
                                                                 Map<String, Object> summaryData) {
        try {
            ComplianceReportRequest reportRequest = new ComplianceReportRequest();
            reportRequest.setReportId(generateReportId("DAILY_SUMMARY", reportDate));
            reportRequest.setReportType("DAILY_TRANSACTION_SUMMARY");
            reportRequest.setReportDate(reportDate);
            reportRequest.setData(summaryData);
            reportRequest.setSubmitterId("TOLL_SYSTEM");
            reportRequest.setTimestamp(LocalDateTime.now());

            return submitComplianceReport(reportRequest);

        } catch (Exception e) {
            logger.error("Error submitting daily transaction summary for date: {}", reportDate, e);
            return createErrorComplianceResponse("Failed to submit daily transaction summary: " + e.getMessage());
        }
    }

    /**
     * Submits monthly revenue report to government
     */
    public ComplianceReportResponse submitMonthlyRevenueReport(LocalDateTime reportMonth, 
                                                              Map<String, Object> revenueData) {
        try {
            ComplianceReportRequest reportRequest = new ComplianceReportRequest();
            reportRequest.setReportId(generateReportId("MONTHLY_REVENUE", reportMonth));
            reportRequest.setReportType("MONTHLY_REVENUE_REPORT");
            reportRequest.setReportDate(reportMonth);
            reportRequest.setData(revenueData);
            reportRequest.setSubmitterId("TOLL_SYSTEM");
            reportRequest.setTimestamp(LocalDateTime.now());

            return submitComplianceReport(reportRequest);

        } catch (Exception e) {
            logger.error("Error submitting monthly revenue report for month: {}", reportMonth, e);
            return createErrorComplianceResponse("Failed to submit monthly revenue report: " + e.getMessage());
        }
    }

    /**
     * Checks if government service is available
     */
    public boolean isGovernmentServiceAvailable() {
        if (!externalSystemProperties.getGovernment().isEnabled()) {
            return false;
        }

        try {
            String url = externalSystemProperties.getGovernment().getBaseUrl() + "/health";
            HttpHeaders headers = createGovernmentHeaders();
            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<String> response = restTemplate.exchange(
                url, HttpMethod.GET, entity, String.class);

            return response.getStatusCode() == HttpStatus.OK;

        } catch (Exception e) {
            logger.error("Government service health check failed", e);
            return false;
        }
    }

    private HttpHeaders createGovernmentHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        
        Map<String, String> apiKeyHeaders = apiKeyManagementService.getApiKeyHeaders("government");
        apiKeyHeaders.forEach(headers::set);
        
        return headers;
    }

    private String generateReportId(String reportType, LocalDateTime date) {
        return reportType + "_" + date.toLocalDate().toString().replace("-", "") + 
               "_" + System.currentTimeMillis();
    }

    private ComplianceReportResponse createDisabledComplianceResponse() {
        ComplianceReportResponse response = new ComplianceReportResponse();
        response.setSuccess(true);
        response.setMessage("Government integration is disabled - compliance report bypassed");
        response.setResponseCode("DISABLED");
        return response;
    }

    private ComplianceReportResponse createErrorComplianceResponse(String message) {
        ComplianceReportResponse response = new ComplianceReportResponse();
        response.setSuccess(false);
        response.setMessage(message);
        response.setResponseCode("ERROR");
        return response;
    }

    private AuditDataSubmissionResponse createDisabledAuditResponse() {
        AuditDataSubmissionResponse response = new AuditDataSubmissionResponse();
        response.setSuccess(true);
        response.setMessage("Government integration is disabled - audit submission bypassed");
        response.setResponseCode("DISABLED");
        return response;
    }

    private AuditDataSubmissionResponse createErrorAuditResponse(String message) {
        AuditDataSubmissionResponse response = new AuditDataSubmissionResponse();
        response.setSuccess(false);
        response.setMessage(message);
        response.setResponseCode("ERROR");
        return response;
    }

    private void logComplianceSubmissionResult(String reportId, ComplianceReportResponse response) {
        if (response.isSuccess()) {
            logger.info("Government compliance report submission successful: {}", reportId);
            securityAuditService.logSecurityEvent("GOVERNMENT_COMPLIANCE_SUBMISSION_SUCCESS", 
                Map.of("reportId", reportId, "responseCode", response.getResponseCode()));
        } else {
            logger.warn("Government compliance report submission failed: {} - {}", reportId, response.getMessage());
            securityAuditService.logSecurityEvent("GOVERNMENT_COMPLIANCE_SUBMISSION_FAILED", 
                Map.of("reportId", reportId, "reason", response.getMessage()));
        }
    }

    private void logAuditSubmissionResult(String submissionId, AuditDataSubmissionResponse response) {
        if (response.isSuccess()) {
            logger.info("Government audit data submission successful: {}", submissionId);
            securityAuditService.logSecurityEvent("GOVERNMENT_AUDIT_SUBMISSION_SUCCESS", 
                Map.of("submissionId", submissionId, "responseCode", response.getResponseCode()));
        } else {
            logger.warn("Government audit data submission failed: {} - {}", submissionId, response.getMessage());
            securityAuditService.logSecurityEvent("GOVERNMENT_AUDIT_SUBMISSION_FAILED", 
                Map.of("submissionId", submissionId, "reason", response.getMessage()));
        }
    }
}