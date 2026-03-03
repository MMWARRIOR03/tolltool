package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDateTime;

public class VehicleValidationRequest {

    @NotBlank(message = "Registration number is required")
    @Pattern(regexp = "^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$", 
             message = "Invalid registration number format")
    @JsonProperty("registration_number")
    private String registrationNumber;

    @JsonProperty("owner_id")
    private String ownerId;

    @JsonProperty("request_id")
    private String requestId;

    @JsonProperty("timestamp")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @JsonProperty("validation_type")
    private String validationType = "REGISTRATION";

    @JsonProperty("requester_id")
    private String requesterId = "TOLL_SYSTEM";

    // Constructors
    public VehicleValidationRequest() {}

    public VehicleValidationRequest(String registrationNumber) {
        this.registrationNumber = registrationNumber;
        this.timestamp = LocalDateTime.now();
        this.requestId = generateRequestId();
    }

    public VehicleValidationRequest(String registrationNumber, String ownerId) {
        this.registrationNumber = registrationNumber;
        this.ownerId = ownerId;
        this.timestamp = LocalDateTime.now();
        this.requestId = generateRequestId();
        this.validationType = "OWNERSHIP";
    }

    // Getters and setters
    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    public String getValidationType() {
        return validationType;
    }

    public void setValidationType(String validationType) {
        this.validationType = validationType;
    }

    public String getRequesterId() {
        return requesterId;
    }

    public void setRequesterId(String requesterId) {
        this.requesterId = requesterId;
    }

    private String generateRequestId() {
        return "VVR_" + System.currentTimeMillis() + "_" + (int)(Math.random() * 1000);
    }

    @Override
    public String toString() {
        return "VehicleValidationRequest{" +
                "registrationNumber='" + registrationNumber + '\'' +
                ", ownerId='" + ownerId + '\'' +
                ", requestId='" + requestId + '\'' +
                ", timestamp=" + timestamp +
                ", validationType='" + validationType + '\'' +
                ", requesterId='" + requesterId + '\'' +
                '}';
    }
}