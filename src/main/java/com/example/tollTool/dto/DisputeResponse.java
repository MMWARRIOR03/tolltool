package com.example.tollTool.dto;

import com.example.tollTool.entity.DisputeStatus;
import com.example.tollTool.entity.DisputeType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO for dispute response
 */
public class DisputeResponse {
    
    private String disputeId;
    private String transactionId;
    private DisputeType disputeType;
    private String description;
    private BigDecimal disputedAmount;
    private DisputeStatus status;
    private LocalDateTime submittedAt;
    private LocalDateTime resolvedAt;
    private String resolutionNotes;
    private Integer priority;
    private List<EvidenceResponse> evidence;
    private List<CommentResponse> comments;
    
    // Constructors
    public DisputeResponse() {}
    
    // Getters and Setters
    public String getDisputeId() {
        return disputeId;
    }
    
    public void setDisputeId(String disputeId) {
        this.disputeId = disputeId;
    }
    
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
    
    public DisputeStatus getStatus() {
        return status;
    }
    
    public void setStatus(DisputeStatus status) {
        this.status = status;
    }
    
    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }
    
    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }
    
    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }
    
    public void setResolvedAt(LocalDateTime resolvedAt) {
        this.resolvedAt = resolvedAt;
    }
    
    public String getResolutionNotes() {
        return resolutionNotes;
    }
    
    public void setResolutionNotes(String resolutionNotes) {
        this.resolutionNotes = resolutionNotes;
    }
    
    public Integer getPriority() {
        return priority;
    }
    
    public void setPriority(Integer priority) {
        this.priority = priority;
    }
    
    public List<EvidenceResponse> getEvidence() {
        return evidence;
    }
    
    public void setEvidence(List<EvidenceResponse> evidence) {
        this.evidence = evidence;
    }
    
    public List<CommentResponse> getComments() {
        return comments;
    }
    
    public void setComments(List<CommentResponse> comments) {
        this.comments = comments;
    }
    
    /**
     * Inner class for evidence response
     */
    public static class EvidenceResponse {
        private String evidenceId;
        private String evidenceType;
        private String fileName;
        private String description;
        private LocalDateTime uploadedAt;
        private String downloadUrl;
        
        // Constructors
        public EvidenceResponse() {}
        
        // Getters and Setters
        public String getEvidenceId() {
            return evidenceId;
        }
        
        public void setEvidenceId(String evidenceId) {
            this.evidenceId = evidenceId;
        }
        
        public String getEvidenceType() {
            return evidenceType;
        }
        
        public void setEvidenceType(String evidenceType) {
            this.evidenceType = evidenceType;
        }
        
        public String getFileName() {
            return fileName;
        }
        
        public void setFileName(String fileName) {
            this.fileName = fileName;
        }
        
        public String getDescription() {
            return description;
        }
        
        public void setDescription(String description) {
            this.description = description;
        }
        
        public LocalDateTime getUploadedAt() {
            return uploadedAt;
        }
        
        public void setUploadedAt(LocalDateTime uploadedAt) {
            this.uploadedAt = uploadedAt;
        }
        
        public String getDownloadUrl() {
            return downloadUrl;
        }
        
        public void setDownloadUrl(String downloadUrl) {
            this.downloadUrl = downloadUrl;
        }
    }
    
    /**
     * Inner class for comment response
     */
    public static class CommentResponse {
        private String commentId;
        private String commentText;
        private String authorType;
        private LocalDateTime createdAt;
        
        // Constructors
        public CommentResponse() {}
        
        // Getters and Setters
        public String getCommentId() {
            return commentId;
        }
        
        public void setCommentId(String commentId) {
            this.commentId = commentId;
        }
        
        public String getCommentText() {
            return commentText;
        }
        
        public void setCommentText(String commentText) {
            this.commentText = commentText;
        }
        
        public String getAuthorType() {
            return authorType;
        }
        
        public void setAuthorType(String authorType) {
            this.authorType = authorType;
        }
        
        public LocalDateTime getCreatedAt() {
            return createdAt;
        }
        
        public void setCreatedAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
        }
    }
}