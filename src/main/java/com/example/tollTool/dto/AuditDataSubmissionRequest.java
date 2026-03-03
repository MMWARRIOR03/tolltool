package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class AuditDataSubmissionRequest {

    @NotBlank(message = "Submission ID is required")
    @JsonProperty("submission_id")
    private String submissionId;

    @NotBlank(message = "Audit type is required")
    @JsonProperty("audit_type")
    private String auditType;

    @NotNull(message = "Audit period start is required")
    @JsonProperty("audit_period_start")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime auditPeriodStart;

    @NotNull(message = "Audit period end is required")
    @JsonProperty("audit_period_end")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime auditPeriodEnd;

    @JsonProperty("audit_data")
    private List<Map<String, Object>> auditData;

    @JsonProperty("submitter_id")
    private String submitterId;

    @JsonProperty("timestamp")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @JsonProperty("data_hash")
    private String dataHash;

    @JsonProperty("digital_signature")
    private String digitalSignature;

    @JsonProperty("audit_version")
    private String auditVersion = "1.0";

    @JsonProperty("system_version")
    private String systemVersion = "1.0.0";

    // Constructors
    public AuditDataSubmissionRequest() {
        this.timestamp = LocalDateTime.now();
    }

    public AuditDataSubmissionRequest(String submissionId, String auditType, 
                                    LocalDateTime auditPeriodStart, LocalDateTime auditPeriodEnd) {
        this.submissionId = submissionId;
        this.auditType = auditType;
        this.auditPeriodStart = auditPeriodStart;
        this.auditPeriodEnd = auditPeriodEnd;
        this.timestamp = LocalDateTime.now();
    }

    // Getters and setters
    public String getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(String submissionId) {
        this.submissionId = submissionId;
    }

    public String getAuditType() {
        return auditType;
    }

    public void setAuditType(String auditType) {
        this.auditType = auditType;
    }

    public LocalDateTime getAuditPeriodStart() {
        return auditPeriodStart;
    }

    public void setAuditPeriodStart(LocalDateTime auditPeriodStart) {
        this.auditPeriodStart = auditPeriodStart;
    }

    public LocalDateTime getAuditPeriodEnd() {
        return auditPeriodEnd;
    }

    public void setAuditPeriodEnd(LocalDateTime auditPeriodEnd) {
        this.auditPeriodEnd = auditPeriodEnd;
    }

    public List<Map<String, Object>> getAuditData() {
        return auditData;
    }

    public void setAuditData(List<Map<String, Object>> auditData) {
        this.auditData = auditData;
    }

    public String getSubmitterId() {
        return submitterId;
    }

    public void setSubmitterId(String submitterId) {
        this.submitterId = submitterId;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public String getDataHash() {
        return dataHash;
    }

    public void setDataHash(String dataHash) {
        this.dataHash = dataHash;
    }

    public String getDigitalSignature() {
        return digitalSignature;
    }

    public void setDigitalSignature(String digitalSignature) {
        this.digitalSignature = digitalSignature;
    }

    public String getAuditVersion() {
        return auditVersion;
    }

    public void setAuditVersion(String auditVersion) {
        this.auditVersion = auditVersion;
    }

    public String getSystemVersion() {
        return systemVersion;
    }

    public void setSystemVersion(String systemVersion) {
        this.systemVersion = systemVersion;
    }

    @Override
    public String toString() {
        return "AuditDataSubmissionRequest{" +
                "submissionId='" + submissionId + '\'' +
                ", auditType='" + auditType + '\'' +
                ", auditPeriodStart=" + auditPeriodStart +
                ", auditPeriodEnd=" + auditPeriodEnd +
                ", submitterId='" + submitterId + '\'' +
                ", timestamp=" + timestamp +
                ", auditVersion='" + auditVersion + '\'' +
                ", systemVersion='" + systemVersion + '\'' +
                '}';
    }
}