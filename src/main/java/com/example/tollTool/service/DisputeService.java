package com.example.tollTool.service;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.DisputeRepository;
import com.example.tollTool.repository.TollTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service for managing disputes and customer service operations
 */
@Service
@Transactional
public class DisputeService {
    
    private static final Logger logger = LoggerFactory.getLogger(DisputeService.class);
    
    @Autowired
    private DisputeRepository disputeRepository;
    
    @Autowired
    private TollTransactionRepository tollTransactionRepository;
    
    @Autowired
    private GPSEvidenceService gpsEvidenceService;
    
    @Autowired
    private NotificationService notificationService;
    
    /**
     * Submit a new dispute
     */
    public DisputeResponse submitDispute(String userId, DisputeSubmissionRequest request) {
        logger.info("Submitting dispute for user: {} and transaction: {}", userId, request.getTransactionId());
        
        // Validate transaction exists and belongs to user
        Optional<TollTransaction> transaction = tollTransactionRepository.findByTransactionId(request.getTransactionId());
        if (transaction.isEmpty()) {
            throw new IllegalArgumentException("Transaction not found: " + request.getTransactionId());
        }
        
        // Check if dispute already exists for this transaction
        if (disputeRepository.existsByUserIdAndTransactionId(userId, request.getTransactionId())) {
            throw new IllegalStateException("Dispute already exists for this transaction");
        }
        
        // Create dispute
        Dispute dispute = new Dispute(userId, request.getTransactionId(), 
                                    request.getDisputeType(), request.getDescription());
        dispute.setDisputedAmount(request.getDisputedAmount());
        
        // Set priority based on dispute type and amount
        dispute.setPriority(calculatePriority(request.getDisputeType(), request.getDisputedAmount()));
        
        // Save dispute
        dispute = disputeRepository.save(dispute);
        
        // Process evidence if provided
        if (request.getEvidence() != null && !request.getEvidence().isEmpty()) {
            processEvidence(dispute, request.getEvidence(), userId);
        }
        
        // Add initial system comment
        DisputeComment systemComment = new DisputeComment(
            "Dispute submitted successfully. Our team will review your case within 48 hours.",
            "SYSTEM", "SYSTEM"
        );
        dispute.addComment(systemComment);
        
        // Send notification
        notificationService.sendDisputeSubmissionNotification(userId, dispute.getDisputeId());
        
        logger.info("Dispute submitted successfully with ID: {}", dispute.getDisputeId());
        return convertToResponse(dispute);
    }
    
    /**
     * Get dispute by ID
     */
    @Transactional(readOnly = true)
    public Optional<DisputeResponse> getDispute(String disputeId, String userId) {
        Optional<Dispute> dispute = disputeRepository.findById(disputeId);
        
        if (dispute.isPresent() && dispute.get().getUserId().equals(userId)) {
            return Optional.of(convertToResponse(dispute.get()));
        }
        
        return Optional.empty();
    }
    
    /**
     * Get user's disputes with pagination
     */
    @Transactional(readOnly = true)
    public Page<DisputeResponse> getUserDisputes(String userId, Pageable pageable) {
        Page<Dispute> disputes = disputeRepository.findByUserIdOrderBySubmittedAtDesc(userId, pageable);
        return disputes.map(this::convertToResponse);
    }
    
    /**
     * Get disputes by status (admin use)
     */
    @Transactional(readOnly = true)
    public Page<DisputeResponse> getDisputesByStatus(DisputeStatus status, Pageable pageable) {
        Page<Dispute> disputes = disputeRepository.findByStatusOrderBySubmittedAtDesc(status, pageable);
        return disputes.map(this::convertToResponse);
    }
    
    /**
     * Add comment to dispute
     */
    public DisputeResponse addComment(String disputeId, String userId, DisputeCommentRequest request) {
        Optional<Dispute> disputeOpt = disputeRepository.findById(disputeId);
        
        if (disputeOpt.isEmpty()) {
            throw new IllegalArgumentException("Dispute not found: " + disputeId);
        }
        
        Dispute dispute = disputeOpt.get();
        
        // Verify user owns the dispute
        if (!dispute.getUserId().equals(userId)) {
            throw new IllegalArgumentException("User not authorized to comment on this dispute");
        }
        
        DisputeComment comment = new DisputeComment(request.getCommentText(), userId, "USER");
        comment.setIsInternal(request.getIsInternal());
        dispute.addComment(comment);
        
        // Update dispute status if it was resolved and user is commenting
        if (dispute.isResolved()) {
            dispute.setStatus(DisputeStatus.UNDER_REVIEW);
            dispute.setResolvedAt(null);
        }
        
        disputeRepository.save(dispute);
        
        logger.info("Comment added to dispute: {} by user: {}", disputeId, userId);
        return convertToResponse(dispute);
    }
    
    /**
     * Resolve dispute (admin use)
     */
    public DisputeResponse resolveDispute(String disputeId, String adminId, DisputeResolutionRequest request) {
        Optional<Dispute> disputeOpt = disputeRepository.findById(disputeId);
        
        if (disputeOpt.isEmpty()) {
            throw new IllegalArgumentException("Dispute not found: " + disputeId);
        }
        
        Dispute dispute = disputeOpt.get();
        dispute.setStatus(request.getStatus());
        dispute.setResolutionNotes(request.getResolutionNotes());
        dispute.setResolvedAt(LocalDateTime.now());
        dispute.setAssignedTo(adminId);
        
        // Add resolution comment
        DisputeComment resolutionComment = new DisputeComment(
            "Dispute resolved: " + request.getResolutionNotes(),
            adminId, "ADMIN"
        );
        dispute.addComment(resolutionComment);
        
        disputeRepository.save(dispute);
        
        // Send notification to user
        notificationService.sendDisputeResolutionNotification(dispute.getUserId(), 
                                                             disputeId, request.getStatus());
        
        logger.info("Dispute resolved: {} by admin: {} with status: {}", 
                   disputeId, adminId, request.getStatus());
        return convertToResponse(dispute);
    }
    
    /**
     * Get overdue disputes (for admin monitoring)
     */
    @Transactional(readOnly = true)
    public List<DisputeResponse> getOverdueDisputes(int hoursThreshold) {
        LocalDateTime cutoffTime = LocalDateTime.now().minusHours(hoursThreshold);
        List<Dispute> overdueDisputes = disputeRepository.findUnresolvedDisputesOlderThan(cutoffTime);
        
        return overdueDisputes.stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }
    
    /**
     * Collect GPS evidence for dispute
     */
    public void collectGPSEvidence(String disputeId, String transactionId) {
        logger.info("Collecting GPS evidence for dispute: {} and transaction: {}", disputeId, transactionId);
        
        Optional<Dispute> disputeOpt = disputeRepository.findById(disputeId);
        if (disputeOpt.isEmpty()) {
            throw new IllegalArgumentException("Dispute not found: " + disputeId);
        }
        
        Dispute dispute = disputeOpt.get();
        
        // Collect GPS data from the transaction period
        String gpsEvidence = gpsEvidenceService.collectEvidenceForTransaction(transactionId);
        
        // Create evidence record
        DisputeEvidence evidence = new DisputeEvidence("GPS_DATA", "GPS tracking data for disputed transaction");
        evidence.setGpsData(gpsEvidence);
        evidence.setUploadedBy("SYSTEM");
        dispute.addEvidence(evidence);
        
        disputeRepository.save(dispute);
        
        logger.info("GPS evidence collected for dispute: {}", disputeId);
    }
    
    /**
     * Calculate priority based on dispute type and amount
     */
    private Integer calculatePriority(DisputeType disputeType, java.math.BigDecimal amount) {
        // High priority for payment issues or large amounts
        if (disputeType == DisputeType.PAYMENT_ISSUE || 
            (amount != null && amount.compareTo(java.math.BigDecimal.valueOf(1000)) > 0)) {
            return 3; // High
        }
        
        // Medium priority for incorrect calculations
        if (disputeType == DisputeType.INCORRECT_TOLL_AMOUNT || 
            disputeType == DisputeType.WRONG_ROUTE_CALCULATION) {
            return 2; // Medium
        }
        
        return 1; // Low
    }
    
    /**
     * Process evidence submissions
     */
    private void processEvidence(Dispute dispute, List<DisputeSubmissionRequest.EvidenceSubmission> evidenceList, String userId) {
        for (DisputeSubmissionRequest.EvidenceSubmission evidenceSubmission : evidenceList) {
            DisputeEvidence evidence = new DisputeEvidence(evidenceSubmission.getEvidenceType(), 
                                                         evidenceSubmission.getDescription());
            evidence.setGpsData(evidenceSubmission.getGpsData());
            evidence.setFileName(evidenceSubmission.getFileName());
            evidence.setUploadedBy(userId);
            
            // Handle file data if provided (would typically save to file storage)
            if (evidenceSubmission.getFileData() != null) {
                // In a real implementation, save file to storage and set file path
                evidence.setFilePath("/evidence/" + dispute.getDisputeId() + "/" + evidenceSubmission.getFileName());
            }
            
            dispute.addEvidence(evidence);
        }
    }
    
    /**
     * Convert Dispute entity to DisputeResponse DTO
     */
    private DisputeResponse convertToResponse(Dispute dispute) {
        DisputeResponse response = new DisputeResponse();
        response.setDisputeId(dispute.getDisputeId());
        response.setTransactionId(dispute.getTransactionId());
        response.setDisputeType(dispute.getDisputeType());
        response.setDescription(dispute.getDescription());
        response.setDisputedAmount(dispute.getDisputedAmount());
        response.setStatus(dispute.getStatus());
        response.setSubmittedAt(dispute.getSubmittedAt());
        response.setResolvedAt(dispute.getResolvedAt());
        response.setResolutionNotes(dispute.getResolutionNotes());
        response.setPriority(dispute.getPriority());
        
        // Convert evidence
        if (dispute.getEvidence() != null) {
            List<DisputeResponse.EvidenceResponse> evidenceResponses = dispute.getEvidence().stream()
                .map(this::convertEvidenceToResponse)
                .collect(Collectors.toList());
            response.setEvidence(evidenceResponses);
        }
        
        // Convert comments (exclude internal comments for user responses)
        if (dispute.getComments() != null) {
            List<DisputeResponse.CommentResponse> commentResponses = dispute.getComments().stream()
                .filter(comment -> !comment.getIsInternal())
                .map(this::convertCommentToResponse)
                .collect(Collectors.toList());
            response.setComments(commentResponses);
        }
        
        return response;
    }
    
    private DisputeResponse.EvidenceResponse convertEvidenceToResponse(DisputeEvidence evidence) {
        DisputeResponse.EvidenceResponse response = new DisputeResponse.EvidenceResponse();
        response.setEvidenceId(evidence.getEvidenceId());
        response.setEvidenceType(evidence.getEvidenceType());
        response.setFileName(evidence.getFileName());
        response.setDescription(evidence.getDescription());
        response.setUploadedAt(evidence.getUploadedAt());
        
        // Generate download URL if file exists
        if (evidence.getFilePath() != null) {
            response.setDownloadUrl("/api/disputes/evidence/" + evidence.getEvidenceId() + "/download");
        }
        
        return response;
    }
    
    private DisputeResponse.CommentResponse convertCommentToResponse(DisputeComment comment) {
        DisputeResponse.CommentResponse response = new DisputeResponse.CommentResponse();
        response.setCommentId(comment.getCommentId());
        response.setCommentText(comment.getCommentText());
        response.setAuthorType(comment.getAuthorType());
        response.setCreatedAt(comment.getCreatedAt());
        return response;
    }
}