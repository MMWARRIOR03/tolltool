package com.example.tollTool.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public class VehicleValidationResponse {

    @JsonProperty("is_valid")
    private boolean valid;

    @JsonProperty("response_code")
    private String responseCode;

    @JsonProperty("message")
    private String message;

    @JsonProperty("request_id")
    private String requestId;

    @JsonProperty("timestamp")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @JsonProperty("vehicle_details")
    private VehicleDetails vehicleDetails;

    @JsonProperty("owner_details")
    private OwnerDetails ownerDetails;

    @JsonProperty("validation_score")
    private Double validationScore;

    // Constructors
    public VehicleValidationResponse() {
        this.timestamp = LocalDateTime.now();
    }

    // Getters and setters
    public boolean isValid() {
        return valid;
    }

    public void setValid(boolean valid) {
        this.valid = valid;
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

    public VehicleDetails getVehicleDetails() {
        return vehicleDetails;
    }

    public void setVehicleDetails(VehicleDetails vehicleDetails) {
        this.vehicleDetails = vehicleDetails;
    }

    public OwnerDetails getOwnerDetails() {
        return ownerDetails;
    }

    public void setOwnerDetails(OwnerDetails ownerDetails) {
        this.ownerDetails = ownerDetails;
    }

    public Double getValidationScore() {
        return validationScore;
    }

    public void setValidationScore(Double validationScore) {
        this.validationScore = validationScore;
    }

    // Inner classes for nested data
    public static class VehicleDetails {
        @JsonProperty("registration_number")
        private String registrationNumber;

        @JsonProperty("vehicle_type")
        private String vehicleType;

        @JsonProperty("make")
        private String make;

        @JsonProperty("model")
        private String model;

        @JsonProperty("year")
        private Integer year;

        @JsonProperty("engine_number")
        private String engineNumber;

        @JsonProperty("chassis_number")
        private String chassisNumber;

        @JsonProperty("status")
        private String status;

        @JsonProperty("registration_date")
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDateTime registrationDate;

        @JsonProperty("expiry_date")
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDateTime expiryDate;

        @JsonProperty("rto_code")
        private String rtoCode;

        @JsonProperty("fuel_type")
        private String fuelType;

        // Getters and setters
        public String getRegistrationNumber() { return registrationNumber; }
        public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }

        public String getVehicleType() { return vehicleType; }
        public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }

        public String getMake() { return make; }
        public void setMake(String make) { this.make = make; }

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }

        public Integer getYear() { return year; }
        public void setYear(Integer year) { this.year = year; }

        public String getEngineNumber() { return engineNumber; }
        public void setEngineNumber(String engineNumber) { this.engineNumber = engineNumber; }

        public String getChassisNumber() { return chassisNumber; }
        public void setChassisNumber(String chassisNumber) { this.chassisNumber = chassisNumber; }

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }

        public LocalDateTime getRegistrationDate() { return registrationDate; }
        public void setRegistrationDate(LocalDateTime registrationDate) { this.registrationDate = registrationDate; }

        public LocalDateTime getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDateTime expiryDate) { this.expiryDate = expiryDate; }

        public String getRtoCode() { return rtoCode; }
        public void setRtoCode(String rtoCode) { this.rtoCode = rtoCode; }

        public String getFuelType() { return fuelType; }
        public void setFuelType(String fuelType) { this.fuelType = fuelType; }
    }

    public static class OwnerDetails {
        @JsonProperty("owner_id")
        private String ownerId;

        @JsonProperty("owner_name")
        private String ownerName;

        @JsonProperty("father_name")
        private String fatherName;

        @JsonProperty("address")
        private String address;

        @JsonProperty("mobile_number")
        private String mobileNumber;

        @JsonProperty("email")
        private String email;

        @JsonProperty("aadhar_number")
        private String aadharNumber;

        @JsonProperty("pan_number")
        private String panNumber;

        @JsonProperty("license_number")
        private String licenseNumber;

        @JsonProperty("license_expiry")
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDateTime licenseExpiry;

        // Getters and setters
        public String getOwnerId() { return ownerId; }
        public void setOwnerId(String ownerId) { this.ownerId = ownerId; }

        public String getOwnerName() { return ownerName; }
        public void setOwnerName(String ownerName) { this.ownerName = ownerName; }

        public String getFatherName() { return fatherName; }
        public void setFatherName(String fatherName) { this.fatherName = fatherName; }

        public String getAddress() { return address; }
        public void setAddress(String address) { this.address = address; }

        public String getMobileNumber() { return mobileNumber; }
        public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }

        public String getAadharNumber() { return aadharNumber; }
        public void setAadharNumber(String aadharNumber) { this.aadharNumber = aadharNumber; }

        public String getPanNumber() { return panNumber; }
        public void setPanNumber(String panNumber) { this.panNumber = panNumber; }

        public String getLicenseNumber() { return licenseNumber; }
        public void setLicenseNumber(String licenseNumber) { this.licenseNumber = licenseNumber; }

        public LocalDateTime getLicenseExpiry() { return licenseExpiry; }
        public void setLicenseExpiry(LocalDateTime licenseExpiry) { this.licenseExpiry = licenseExpiry; }
    }

    @Override
    public String toString() {
        return "VehicleValidationResponse{" +
                "valid=" + valid +
                ", responseCode='" + responseCode + '\'' +
                ", message='" + message + '\'' +
                ", requestId='" + requestId + '\'' +
                ", timestamp=" + timestamp +
                ", validationScore=" + validationScore +
                '}';
    }
}