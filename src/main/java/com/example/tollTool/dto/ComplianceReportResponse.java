package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.Map;

public class ComplianceReportResponse {

    @JsonProperty("success")
    private boolean success;

    @JsonProperty("response_code")
    private String responseCode;

    @JsonProperty("message")
    private String message;

    @JsonProperty("report_id")
    private String reportId;

    @JsonProperty("submission_id")
    private String submissionId;

    @JsonProperty("timestamp")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @JsonProperty("processing_status")
    private String processingStatus;

    @JsonProperty("validation_errors")
    private Map<String, String> validationErrors;

    @JsonProperty("acknowledgment_number")
    private String acknowledgmentNumber;

    @JsonProperty("next_submission_due")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime nextSubmissionDue;

    // Constructors
    public ComplianceReportResponse() {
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

    public String getReportId() {
        return reportId;
    }

    public void setReportId(String reportId) {
        this.reportId = reportId;
    }

    public String getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(String submissionId) {
        this.submissionId = submissionId;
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

    public Map<String, String> getValidationErrors() {
        return validationErrors;
    }

    public void setValidationErrors(Map<String, String> validationErrors) {
        this.validationErrors = validationErrors;
    }

    public String getAcknowledgmentNumber() {
        return acknowledgmentNumber;
    }

    public void setAcknowledgmentNumber(String acknowledgmentNumber) {
        this.acknowledgmentNumber = acknowledgmentNumber;
    }

    public LocalDateTime getNextSubmissionDue() {
        return nextSubmissionDue;
    }

    public void setNextSubmissionDue(LocalDateTime nextSubmissionDue) {
        this.nextSubmissionDue = nextSubmissionDue;
    }

    @Override
    public String toString() {
        return "ComplianceReportResponse{" +
                "success=" + success +
                ", responseCode='" + responseCode + '\'' +
                ", message='" + message + '\'' +
                ", reportId='" + reportId + '\'' +
                ", submissionId='" + submissionId + '\'' +
                ", timestamp=" + timestamp +
                ", processingStatus='" + processingStatus + '\'' +
                ", acknowledgmentNumber='" + acknowledgmentNumber + '\'' +
                ", nextSubmissionDue=" + nextSubmissionDue +
                '}';
    }
}