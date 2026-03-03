package com.example.tollTool.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * Entity representing evidence attached to a dispute (GPS data, screenshots, etc.)
 */
@Entity
@Table(name = "dispute_evidence")
public class DisputeEvidence {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "evidence_id")
    private String evidenceId;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispute_id", nullable = false)
    private Dispute dispute;
    
    @NotBlank
    @Column(name = "evidence_type", nullable = false)
    private String evidenceType; // GPS_DATA, SCREENSHOT, DOCUMENT, VIDEO
    
    @Column(name = "file_path")
    private String filePath;
    
    @Column(name = "file_name")
    private String fileName;
    
    @Column(name = "file_size")
    private Long fileSize;
    
    @Column(name = "mime_type")
    private String mimeType;
    
    @Column(name = "description", length = 500)
    private String description;
    
    @Column(name = "gps_data", columnDefinition = "TEXT")
    private String gpsData; // JSON format for GPS coordinates and timestamps
    
    @NotNull
    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt = LocalDateTime.now();
    
    @Column(name = "uploaded_by")
    private String uploadedBy;
    
    // Constructors
    public DisputeEvidence() {}
    
    public DisputeEvidence(String evidenceType, String description) {
        this.evidenceType = evidenceType;
        this.description = description;
    }
    
    // Getters and Setters
    public String getEvidenceId() {
        return evidenceId;
    }
    
    public void setEvidenceId(String evidenceId) {
        this.evidenceId = evidenceId;
    }
    
    public Dispute getDispute() {
        return dispute;
    }
    
    public void setDispute(Dispute dispute) {
        this.dispute = dispute;
    }
    
    public String getEvidenceType() {
        return evidenceType;
    }
    
    public void setEvidenceType(String evidenceType) {
        this.evidenceType = evidenceType;
    }
    
    public String getFilePath() {
        return filePath;
    }
    
    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }
    
    public String getFileName() {
        return fileName;
    }
    
    public void setFileName(String fileName) {
        this.fileName = fileName;
    }
    
    public Long getFileSize() {
        return fileSize;
    }
    
    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }
    
    public String getMimeType() {
        return mimeType;
    }
    
    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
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
    
    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }
    
    public void setUploadedAt(LocalDateTime uploadedAt) {
        this.uploadedAt = uploadedAt;
    }
    
    public String getUploadedBy() {
        return uploadedBy;
    }
    
    public void setUploadedBy(String uploadedBy) {
        this.uploadedBy = uploadedBy;
    }
}