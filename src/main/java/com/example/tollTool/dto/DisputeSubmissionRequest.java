package com.example.tollTool.dto;

import com.example.tollTool.entity.DisputeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * DTO for dispute submission request
 */
public class DisputeSubmissionRequest {
    
    @NotBlank(message = "Transaction ID is required")
    private String transactionId;
    
    @NotNull(message = "Dispute type is required")
    private DisputeType disputeType;
    
    @NotBlank(message = "Description is required")
    @Size(max = 1000, message = "Description cannot exceed 1000 characters")
    private String description;
    
    private BigDecimal disputedAmount;
    
    private List<EvidenceSubmission> evidence;
    
    // Constructors
    public DisputeSubmissionRequest() {}
    
    public DisputeSubmissionRequest(String transactionId, DisputeType disputeType, String description) {
        this.transactionId = transactionId;
        this.disputeType = disputeType;
        this.description = description;
    }
    
    // Getters and Setters
    public String getTransactionId() {
        return transactionId;
    }
    
    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }
    
    public DisputeType getDisputeType() {
        return disputeType;
    }
    
    public void setDisputeType(DisputeType disputeType) {
        this.disputeType = disputeType;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    public BigDecimal getDisputedAmount() {
        return disputedAmount;
    }
    
    public void setDisputedAmount(BigDecimal disputedAmount) {
        this.disputedAmount = disputedAmount;
    }
    
    public List<EvidenceSubmission> getEvidence() {
        return evidence;
    }
    
    public void setEvidence(List<EvidenceSubmission> evidence) {
        this.evidence = evidence;
    }
    
    /**
     * Inner class for evidence submission
     */
    public static class EvidenceSubmission {
        @NotBlank
        private String evidenceType;
        
        private String description;
        
        private String gpsData; // JSON format
        
        private String fileName;
        
        private String fileData; // Base64 encoded file data
        
        // Constructors
        public EvidenceSubmission() {}
        
        public EvidenceSubmission(String evidenceType, String description) {
            this.evidenceType = evidenceType;
            this.description = description;
        }
        
        // Getters and Setters
        public String getEvidenceType() {
            return evidenceType;
        }
        
        public void setEvidenceType(String evidenceType) {
            this.evidenceType = evidenceType;
        }
        
        public String getDescription() {
            return description;
        }
        
        public void setDescription(String description) {
            this.description = description;
        }
        
        public String getGpsData() {
            return gpsData;
        }
        
        public void setGpsData(String gpsData) {
            this.gpsData = gpsData;
        }
        
        public String getFileName() {
            return fileName;
        }
        
        public void setFileName(String fileName) {
            this.fileName = fileName;
        }
        
        public String getFileData() {
            return fileData;
        }
        
        public void setFileData(String fileData) {
            this.fileData = fileData;
        }
    }
}