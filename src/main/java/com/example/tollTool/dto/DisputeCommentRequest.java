package com.example.tollTool.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO for adding comments to a dispute
 */
public class DisputeCommentRequest {
    
    @NotBlank(message = "Comment text is required")
    @Size(max = 2000, message = "Comment cannot exceed 2000 characters")
    private String commentText;
    
    private Boolean isInternal = false;
    
    // Constructors
    public DisputeCommentRequest() {}
    
    public DisputeCommentRequest(String commentText) {
        this.commentText = commentText;
    }
    
    // Getters and Setters
    public String getCommentText() {
        return commentText;
    }
    
    public void setCommentText(String commentText) {
        this.commentText = commentText;
    }
    
    public Boolean getIsInternal() {
        return isInternal;
    }
    
    public void setIsInternal(Boolean isInternal) {
        this.isInternal = isInternal;
    }
}