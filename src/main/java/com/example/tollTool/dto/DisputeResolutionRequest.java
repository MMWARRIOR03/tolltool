package com.example.tollTool.dto;

import com.example.tollTool.entity.DisputeStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO for resolving a dispute (admin use)
 */
public class DisputeResolutionRequest {
    
    @NotNull(message = "Status is required")
    private DisputeStatus status;
    
    @NotBlank(message = "Resolution notes are required")
    @Size(max = 2000, message = "Resolution notes cannot exceed 2000 characters")
    private String resolutionNotes;
    
    // Constructors
    public DisputeResolutionRequest() {}
    
    public DisputeResolutionRequest(DisputeStatus status, String resolutionNotes) {
        this.status = status;
        this.resolutionNotes = resolutionNotes;
    }
    
    // Getters and Setters
    public DisputeStatus getStatus() {
        return status;
    }
    
    public void setStatus(DisputeStatus status) {
        this.status = status;
    }
    
    public String getResolutionNotes() {
        return resolutionNotes;
    }
    
    public void setResolutionNotes(String resolutionNotes) {
        this.resolutionNotes = resolutionNotes;
    }
}