package com.example.tollTool.repository;

import com.example.tollTool.entity.Dispute;
import com.example.tollTool.entity.DisputeStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for Dispute entity operations
 */
@Repository
public interface DisputeRepository extends JpaRepository<Dispute, String> {
    
    /**
     * Find disputes by user ID
     */
    Page<Dispute> findByUserIdOrderBySubmittedAtDesc(String userId, Pageable pageable);
    
    /**
     * Find disputes by status
     */
    Page<Dispute> findByStatusOrderBySubmittedAtDesc(DisputeStatus status, Pageable pageable);
    
    /**
     * Find disputes by transaction ID
     */
    Optional<Dispute> findByTransactionId(String transactionId);
    
    /**
     * Find disputes assigned to a specific admin
     */
    Page<Dispute> findByAssignedToOrderBySubmittedAtDesc(String assignedTo, Pageable pageable);
    
    /**
     * Find disputes by priority
     */
    Page<Dispute> findByPriorityOrderBySubmittedAtDesc(Integer priority, Pageable pageable);
    
    /**
     * Find disputes submitted within a date range
     */
    @Query("SELECT d FROM Dispute d WHERE d.submittedAt BETWEEN :startDate AND :endDate ORDER BY d.submittedAt DESC")
    Page<Dispute> findBySubmittedAtBetween(@Param("startDate") LocalDateTime startDate, 
                                          @Param("endDate") LocalDateTime endDate, 
                                          Pageable pageable);
    
    /**
     * Find unresolved disputes older than specified hours
     */
    @Query("SELECT d FROM Dispute d WHERE d.status NOT IN ('RESOLVED', 'REJECTED', 'CLOSED') " +
           "AND d.submittedAt < :cutoffTime ORDER BY d.submittedAt ASC")
    List<Dispute> findUnresolvedDisputesOlderThan(@Param("cutoffTime") LocalDateTime cutoffTime);
    
    /**
     * Count disputes by status
     */
    long countByStatus(DisputeStatus status);
    
    /**
     * Count disputes by user ID
     */
    long countByUserId(String userId);
    
    /**
     * Find disputes by user ID and status
     */
    Page<Dispute> findByUserIdAndStatusOrderBySubmittedAtDesc(String userId, DisputeStatus status, Pageable pageable);
    
    /**
     * Check if user has existing dispute for transaction
     */
    boolean existsByUserIdAndTransactionId(String userId, String transactionId);
}