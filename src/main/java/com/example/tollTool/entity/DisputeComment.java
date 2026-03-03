package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Entity representing comments/communications on a dispute
 */
@Entity
@Table(name = "dispute_comments")
public class DisputeComment {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "comment_id")
    private String commentId;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispute_id", nullable = false)
    private Dispute dispute;
    
    @NotBlank
    @Size(max = 2000)
    @Column(name = "comment_text", nullable = false, length = 2000)
    private String commentText;
    
    @NotBlank
    @Column(name = "author_id", nullable = false)
    private String authorId;
    
    @NotBlank
    @Column(name = "author_type", nullable = false)
    private String authorType; // USER, ADMIN, SYSTEM
    
    @NotNull
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(name = "is_internal")
    private Boolean isInternal = false; // Internal comments not visible to users
    
    // Constructors
    public DisputeComment() {}
    
    public DisputeComment(String commentText, String authorId, String authorType) {
        this.commentText = commentText;
        this.authorId = authorId;
        this.authorType = authorType;
    }
    
    // Getters and Setters
    public String getCommentId() {
        return commentId;
    }
    
    public void setCommentId(String commentId) {
        this.commentId = commentId;
    }
    
    public Dispute getDispute() {
        return dispute;
    }
    
    public void setDispute(Dispute dispute) {
        this.dispute = dispute;
    }
    
    public String getCommentText() {
        return commentText;
    }
    
    public void setCommentText(String commentText) {
        this.commentText = commentText;
    }
    
    public String getAuthorId() {
        return authorId;
    }
    
    public void setAuthorId(String authorId) {
        this.authorId = authorId;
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
    
    public Boolean getIsInternal() {
        return isInternal;
    }
    
    public void setIsInternal(Boolean isInternal) {
        this.isInternal = isInternal;
    }
}