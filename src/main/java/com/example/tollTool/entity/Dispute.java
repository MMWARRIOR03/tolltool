package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Entity representing a dispute raised by a user for a toll transaction
 */
@Entity
@Table(name = "disputes")
public class Dispute {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "dispute_id")
    private String disputeId;
    
    @NotBlank
    @Column(name = "user_id", nullable = false)
    private String userId;
    
    @NotBlank
    @Column(name = "transaction_id", nullable = false)
    private String transactionId;
    
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "dispute_type", nullable = false)
    private DisputeType disputeType;
    
    @NotBlank
    @Size(max = 1000)
    @Column(name = "description", nullable = false, length = 1000)
    private String description;
    
    @Column(name = "disputed_amount", precision = 10, scale = 2)
    private BigDecimal disputedAmount;
    
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private DisputeStatus status = DisputeStatus.SUBMITTED;
    
    @Column(name = "submitted_at", nullable = false)
    private LocalDateTime submittedAt = LocalDateTime.now();
    
    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;
    
    @Column(name = "resolution_notes", length = 2000)
    private String resolutionNotes;
    
    @Column(name = "assigned_to")
    private String assignedTo;
    
    @Column(name = "priority")
    private Integer priority = 1; // 1 = Low, 2 = Medium, 3 = High
    
    @OneToMany(mappedBy = "dispute", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<DisputeEvidence> evidence = new ArrayList<>();
    
    @OneToMany(mappedBy = "dispute", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<DisputeComment> comments = new ArrayList<>();
    
    // Constructors
    public Dispute() {}
    
    public Dispute(String userId, String transactionId, DisputeType disputeType, String description) {
        this.userId = userId;
        this.transactionId = transactionId;
        this.disputeType = disputeType;
        this.description = description;
    }
    
    // Getters and Setters
    public String getDisputeId() {
        return disputeId;
    }
    
    public void setDisputeId(String disputeId) {
        this.disputeId = disputeId;
    }
    
    public String getUserId() {
        return userId;
    }
    
    public void setUserId(String userId) {
        this.userId = userId;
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
    
    public String getAssignedTo() {
        return assignedTo;
    }
    
    public void setAssignedTo(String assignedTo) {
        this.assignedTo = assignedTo;
    }
    
    public Integer getPriority() {
        return priority;
    }
    
    public void setPriority(Integer priority) {
        this.priority = priority;
    }
    
    public List<DisputeEvidence> getEvidence() {
        return evidence;
    }
    
    public void setEvidence(List<DisputeEvidence> evidence) {
        this.evidence = evidence;
    }
    
    public List<DisputeComment> getComments() {
        return comments;
    }
    
    public void setComments(List<DisputeComment> comments) {
        this.comments = comments;
    }
    
    // Helper methods
    public void addEvidence(DisputeEvidence evidence) {
        this.evidence.add(evidence);
        evidence.setDispute(this);
    }
    
    public void addComment(DisputeComment comment) {
        this.comments.add(comment);
        comment.setDispute(this);
    }
    
    public boolean isResolved() {
        return status == DisputeStatus.RESOLVED || status == DisputeStatus.REJECTED || status == DisputeStatus.CLOSED;
    }
}