package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class AuditDataSubmissionResponse {

    @JsonProperty("success")
    private boolean success;

    @JsonProperty("response_code")
    private String responseCode;

    @JsonProperty("message")
    private String message;

    @JsonProperty("submission_id")
    private String submissionId;

    @JsonProperty("acknowledgment_id")
    private String acknowledgmentId;

    @JsonProperty("timestamp")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @JsonProperty("processing_status")
    private String processingStatus;

    @JsonProperty("validation_errors")
    private List<String> validationErrors;

    @JsonProperty("data_integrity_check")
    private boolean dataIntegrityCheck;

    @JsonProperty("records_processed")
    private Integer recordsProcessed;

    @JsonProperty("records_rejected")
    private Integer recordsRejected;

    @JsonProperty("next_audit_due")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime nextAuditDue;

    @JsonProperty("compliance_status")
    private String complianceStatus;

    @JsonProperty("additional_info")
    private Map<String, Object> additionalInfo;

    // Constructors
    public AuditDataSubmissionResponse() {
        this.timestamp = LocalDateTime.now();
    }

    // Getters and setters
    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getResponseCode() {
        return responseCode;
    }

    public void setResponseCode(String responseCode) {
        this.responseCode = responseCode;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(String submissionId) {
        this.submissionId = submissionId;
    }

    public String getAcknowledgmentId() {
        return acknowledgmentId;
    }

    public void setAcknowledgmentId(String acknowledgmentId) {
        this.acknowledgmentId = acknowledgmentId;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public String getProcessingStatus() {
        return processingStatus;
    }

    public void setProcessingStatus(String processingStatus) {
        this.processingStatus = processingStatus;
    }

    public List<String> getValidationErrors() {
        return validationErrors;
    }

    public void setValidationErrors(List<String> validationErrors) {
        this.validationErrors = validationErrors;
    }

    public boolean isDataIntegrityCheck() {
        return dataIntegrityCheck;
    }

    public void setDataIntegrityCheck(boolean dataIntegrityCheck) {
        this.dataIntegrityCheck = dataIntegrityCheck;
    }

    public Integer getRecordsProcessed() {
        return recordsProcessed;
    }

    public void setRecordsProcessed(Integer recordsProcessed) {
        this.recordsProcessed = recordsProcessed;
    }

    public Integer getRecordsRejected() {
        return recordsRejected;
    }

    public void setRecordsRejected(Integer recordsRejected) {
        this.recordsRejected = recordsRejected;
    }

    public LocalDateTime getNextAuditDue() {
        return nextAuditDue;
    }

    public void setNextAuditDue(LocalDateTime nextAuditDue) {
        this.nextAuditDue = nextAuditDue;
    }

    public String getComplianceStatus() {
        return complianceStatus;
    }

    public void setComplianceStatus(String complianceStatus) {
        this.complianceStatus = complianceStatus;
    }

    public Map<String, Object> getAdditionalInfo() {
        return additionalInfo;
    }

    public void setAdditionalInfo(Map<String, Object> additionalInfo) {
        this.additionalInfo = additionalInfo;
    }

    @Override
    public String toString() {
        return "AuditDataSubmissionResponse{" +
                "success=" + success +
                ", responseCode='" + responseCode + '\'' +
                ", message='" + message + '\'' +
                ", submissionId='" + submissionId + '\'' +
                ", acknowledgmentId='" + acknowledgmentId + '\'' +
                ", timestamp=" + timestamp +
                ", processingStatus='" + processingStatus + '\'' +
                ", dataIntegrityCheck=" + dataIntegrityCheck +
                ", recordsProcessed=" + recordsProcessed +
                ", recordsRejected=" + recordsRejected +
                ", nextAuditDue=" + nextAuditDue +
                ", complianceStatus='" + complianceStatus + '\'' +
                '}';
    }
}