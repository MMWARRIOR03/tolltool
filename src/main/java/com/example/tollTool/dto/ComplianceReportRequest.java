package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.Map;

public class ComplianceReportRequest {

    @NotBlank(message = "Report ID is required")
    @JsonProperty("report_id")
    private String reportId;

    @NotBlank(message = "Report type is required")
    @JsonProperty("report_type")
    private String reportType;

    @NotNull(message = "Report date is required")
    @JsonProperty("report_date")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime reportDate;

    @JsonProperty("data")
    private Map<String, Object> data;

    @JsonProperty("submitter_id")
    private String submitterId;

    @JsonProperty("timestamp")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @JsonProperty("compliance_version")
    private String complianceVersion = "1.0";

    @JsonProperty("system_version")
    private String systemVersion = "1.0.0";

    // Constructors
    public ComplianceReportRequest() {
        this.timestamp = LocalDateTime.now();
    }

    public ComplianceReportRequest(String reportId, String reportType, LocalDateTime reportDate) {
        this.reportId = reportId;
        this.reportType = reportType;
        this.reportDate = reportDate;
        this.timestamp = LocalDateTime.now();
    }

    // Getters and setters
    public String getReportId() {
        return reportId;
    }

    public void setReportId(String reportId) {
        this.reportId = reportId;
    }

    public String getReportType() {
        return reportType;
    }

    public void setReportType(String reportType) {
        this.reportType = reportType;
    }

    public LocalDateTime getReportDate() {
        return reportDate;
    }

    public void setReportDate(LocalDateTime reportDate) {
        this.reportDate = reportDate;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public void setData(Map<String, Object> data) {
        this.data = data;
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

    public String getComplianceVersion() {
        return complianceVersion;
    }

    public void setComplianceVersion(String complianceVersion) {
        this.complianceVersion = complianceVersion;
    }

    public String getSystemVersion() {
        return systemVersion;
    }

    public void setSystemVersion(String systemVersion) {
        this.systemVersion = systemVersion;
    }

    @Override
    public String toString() {
        return "ComplianceReportRequest{" +
                "reportId='" + reportId + '\'' +
                ", reportType='" + reportType + '\'' +
                ", reportDate=" + reportDate +
                ", submitterId='" + submitterId + '\'' +
                ", timestamp=" + timestamp +
                ", complianceVersion='" + complianceVersion + '\'' +
                ", systemVersion='" + systemVersion + '\'' +
                '}';
    }
}