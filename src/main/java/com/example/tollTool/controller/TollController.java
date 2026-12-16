package com.example.tollTool.controller;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.RouteSegment;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.repository.RouteSegmentRepository;
import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.repository.TollZoneRepository;
import com.example.tollTool.service.TollCalculationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * REST Controller for toll calculation and transaction management.
 * Provides endpoints for toll calculations, estimates, transaction history, and reporting.
 */
@RestController
@RequestMapping("/api/toll")
@RequiredArgsConstructor
@Slf4j
@Validated
public class TollController {

    private final TollCalculationService tollCalculationService;
    private final TollTransactionRepository tollTransactionRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final TollZoneRepository tollZoneRepository;

    /**
     * Calculate toll for a completed route segment
     */
    @PostMapping("/calculate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SYSTEM')")
    public ResponseEntity<TollCalculationResponse> calculateToll(
            @Valid @RequestBody TollCalculationRequest request) {
        
        log.info("Calculating toll for vehicle: {} and route segment: {}", 
                request.getVehicleId(), request.getRouteSegmentId());
        
        try {
            TollTransaction transaction;
            
            if (request.isForceRecalculation()) {
                // Check if transaction already exists and recalculate
                Optional<TollTransaction> existingTransaction = tollTransactionRepository
                    .findByRouteSegmentIdOrderByTransactionTimeDesc(request.getRouteSegmentId())
                    .stream()
                    .findFirst();
                
                if (existingTransaction.isPresent()) {
                    if (!request.getVehicleId().equals(existingTransaction.get().getVehicleId())) {
                        throw new IllegalArgumentException("Route segment does not belong to vehicle: " + request.getVehicleId());
                    }
                    transaction = tollCalculationService.recalculateToll(existingTransaction.get().getTransactionId());
                    log.info("Recalculated toll for existing transaction: {}", transaction.getTransactionId());
                } else {
                    transaction = tollCalculationService.calculateTollByIds(
                        request.getVehicleId(), request.getRouteSegmentId());
                }
            } else {
                transaction = tollCalculationService.calculateTollByIds(
                    request.getVehicleId(), request.getRouteSegmentId());
            }
            
            TollCalculationResponse response = buildCalculationResponse(transaction, false);
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid toll calculation request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Error calculating toll for vehicle: {} and route segment: {}", 
                     request.getVehicleId(), request.getRouteSegmentId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Estimate toll for an active route segment
     */
    @PostMapping("/estimate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SYSTEM') or (hasRole('USER') and @paymentAuthorizationService.canAccessVehicle(authentication, #request.vehicleId))")
    public ResponseEntity<TollCalculationResponse> estimateToll(
            @Valid @RequestBody TollEstimateRequest request) {
        
        log.debug("Estimating toll for vehicle: {} and route segment: {}", 
                request.getVehicleId(), request.getRouteSegmentId());
        
        try {
            RouteSegment routeSegment = routeSegmentRepository.findById(request.getRouteSegmentId())
                .orElseThrow(() -> new IllegalArgumentException("Route segment not found: " + request.getRouteSegmentId()));
            
            if (!routeSegment.getVehicleId().equals(request.getVehicleId())) {
                return ResponseEntity.badRequest().build();
            }
            
            BigDecimal estimatedAmount = tollCalculationService.estimateToll(routeSegment);
            
            TollZone tollZone = tollZoneRepository.findById(routeSegment.getTollZoneId())
                .orElse(null);
            
            TollCalculationResponse response = TollCalculationResponse.builder()
                .vehicleId(request.getVehicleId())
                .routeSegmentId(request.getRouteSegmentId())
                .tollZoneId(routeSegment.getTollZoneId())
                .tollZoneName(tollZone != null ? tollZone.getZoneName() : "Unknown")
                .totalAmount(estimatedAmount)
                .distanceKm(routeSegment.getDistanceKm())
                .isEstimate(true)
                .calculationMessage("Toll estimate calculated for active trip")
                .build();
            
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.warn("Invalid toll estimate request: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Error estimating toll for vehicle: {} and route segment: {}", 
                     request.getVehicleId(), request.getRouteSegmentId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get toll transaction history with filtering and pagination
     */
    @PostMapping("/history")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccessVehicle(authentication, #request.vehicleId))")
    public ResponseEntity<TollTransactionHistoryResponse> getTransactionHistory(
            @Valid @RequestBody TollTransactionHistoryRequest request) {
        
        log.debug("Retrieving toll transaction history with filters: {}", request);
        
        try {
            // Build pageable with sorting
            Sort sort = Sort.by(
                "DESC".equalsIgnoreCase(request.getSortDirection()) ? 
                Sort.Direction.DESC : Sort.Direction.ASC,
                request.getSortBy()
            );
            Pageable pageable = PageRequest.of(request.getPage(), request.getSize(), sort);
            
            // Get transactions based on filters
            List<TollTransaction> transactions = getFilteredTransactions(request);
            
            // Calculate pagination manually since we're using custom filtering
            int start = request.getPage() * request.getSize();
            int end = Math.min(start + request.getSize(), transactions.size());
            List<TollTransaction> pageTransactions = transactions.subList(start, end);
            
            // Convert to summary DTOs
            List<TollTransactionHistoryResponse.TollTransactionSummary> summaries = 
                pageTransactions.stream()
                    .map(this::buildTransactionSummary)
                    .collect(Collectors.toList());
            
            // Calculate summary statistics
            BigDecimal totalAmount = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(TollTransaction::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            
            BigDecimal totalDistance = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .map(TollTransaction::getDistanceKm)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            
            long completedCount = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .count();
            
            long pendingCount = transactions.stream()
                .filter(t -> t.getPaymentStatus().isInProgress())
                .count();
            
            long failedCount = transactions.stream()
                .filter(t -> t.getPaymentStatus().isFailed())
                .count();
            
            TollTransactionHistoryResponse response = TollTransactionHistoryResponse.builder()
                .transactions(summaries)
                .page(request.getPage())
                .size(request.getSize())
                .totalElements(transactions.size())
                .totalPages((int) Math.ceil((double) transactions.size() / request.getSize()))
                .hasNext(end < transactions.size())
                .hasPrevious(request.getPage() > 0)
                .totalAmount(totalAmount)
                .totalDistance(totalDistance)
                .completedTransactions(completedCount)
                .pendingTransactions(pendingCount)
                .failedTransactions(failedCount)
                .build();
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error retrieving transaction history", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get transaction details by ID
     */
    @GetMapping("/transaction/{transactionId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccess(authentication, #transactionId))")
    public ResponseEntity<TollCalculationResponse> getTransactionDetails(
            @PathVariable UUID transactionId) {
        
        log.debug("Retrieving transaction details for: {}", transactionId);
        
        try {
            Optional<TollTransaction> transaction = tollTransactionRepository.findById(transactionId);
            
            if (transaction.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            
            TollCalculationResponse response = buildCalculationResponse(transaction.get(), false);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error retrieving transaction details for: {}", transactionId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get current active trip toll estimate for a vehicle
     */
    @GetMapping("/active-trip/{vehicleId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccessVehicle(authentication, #vehicleId))")
    public ResponseEntity<TollCalculationResponse> getActiveTripEstimate(
            @PathVariable String vehicleId) {
        
        log.debug("Getting active trip estimate for vehicle: {}", vehicleId);
        
        try {
            // Find active route segment for the vehicle
            List<RouteSegment> activeSegments = routeSegmentRepository
                .findByVehicleIdAndStatus(vehicleId, com.example.tollTool.entity.SegmentStatus.ACTIVE);
            
            if (activeSegments.isEmpty()) {
                return ResponseEntity.noContent().build();
            }
            
            // Get the most recent active segment
            RouteSegment activeSegment = activeSegments.get(0);
            
            BigDecimal estimatedAmount = tollCalculationService.estimateToll(activeSegment);
            
            TollZone tollZone = tollZoneRepository.findById(activeSegment.getTollZoneId())
                .orElse(null);
            
            TollCalculationResponse response = TollCalculationResponse.builder()
                .vehicleId(vehicleId)
                .routeSegmentId(activeSegment.getSegmentId())
                .tollZoneId(activeSegment.getTollZoneId())
                .tollZoneName(tollZone != null ? tollZone.getZoneName() : "Unknown")
                .totalAmount(estimatedAmount)
                .distanceKm(activeSegment.getDistanceKm())
                .isEstimate(true)
                .calculationMessage("Current active trip toll estimate")
                .build();
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error getting active trip estimate for vehicle: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get toll summary for a vehicle in a time period
     */
    @GetMapping("/summary/{vehicleId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccessVehicle(authentication, #vehicleId))")
    public ResponseEntity<TollCalculationService.TollCalculationSummary> getTollSummary(
            @PathVariable String vehicleId,
            @RequestParam LocalDateTime startDate,
            @RequestParam LocalDateTime endDate) {
        
        log.debug("Getting toll summary for vehicle: {} from {} to {}", vehicleId, startDate, endDate);
        
        try {
            TollCalculationService.TollCalculationSummary summary = 
                tollCalculationService.getTollSummary(vehicleId, startDate, endDate);
            
            return ResponseEntity.ok(summary);
            
        } catch (Exception e) {
            log.error("Error getting toll summary for vehicle: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Generate toll collection reports
     */
    @PostMapping("/reports")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TollReportResponse> generateReport(
            @Valid @RequestBody TollReportRequest request) {
        
        log.info("Generating toll report: {} from {} to {}", 
                request.getReportType(), request.getStartDate(), request.getEndDate());
        
        try {
            TollReportResponse report = generateTollReport(request);
            
            return ResponseEntity.ok(report);
            
        } catch (Exception e) {
            log.error("Error generating toll report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get recent transactions for a vehicle
     */
    @GetMapping("/recent/{vehicleId}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and @paymentAuthorizationService.canAccessVehicle(authentication, #vehicleId))")
    public ResponseEntity<List<TollTransactionHistoryResponse.TollTransactionSummary>> getRecentTransactions(
            @PathVariable String vehicleId,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        
        log.debug("Getting recent transactions for vehicle: {} with limit: {}", vehicleId, limit);
        
        try {
            List<TollTransaction> transactions = tollTransactionRepository
                .findByVehicleIdOrderByTransactionTimeDesc(vehicleId)
                .stream()
                .limit(limit)
                .collect(Collectors.toList());
            
            List<TollTransactionHistoryResponse.TollTransactionSummary> summaries = 
                transactions.stream()
                    .map(this::buildTransactionSummary)
                    .collect(Collectors.toList());
            
            return ResponseEntity.ok(summaries);
            
        } catch (Exception e) {
            log.error("Error getting recent transactions for vehicle: {}", vehicleId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Toll Calculation Service is healthy");
    }

    // Helper methods

    private TollCalculationResponse buildCalculationResponse(TollTransaction transaction, boolean isEstimate) {
        TollZone tollZone = tollZoneRepository.findById(transaction.getTollZoneId()).orElse(null);
        
        return TollCalculationResponse.builder()
            .transactionId(transaction.getTransactionId())
            .vehicleId(transaction.getVehicleId())
            .routeSegmentId(transaction.getRouteSegmentId())
            .tollZoneId(transaction.getTollZoneId())
            .tollZoneName(tollZone != null ? tollZone.getZoneName() : "Unknown")
            .baseAmount(transaction.getBaseAmount())
            .dynamicMultiplier(transaction.getDynamicMultiplier())
            .totalAmount(transaction.getTotalAmount())
            .distanceKm(transaction.getDistanceKm())
            .paymentStatus(transaction.getPaymentStatus())
            .transactionTime(transaction.getTransactionTime())
            .fraudScore(transaction.getFraudScore())
            .pricingContext(transaction.getPricingContext())
            .isEstimate(isEstimate)
            .calculationMessage(isEstimate ? "Toll estimate" : "Toll calculated successfully")
            .build();
    }

    private TollTransactionHistoryResponse.TollTransactionSummary buildTransactionSummary(TollTransaction transaction) {
        TollZone tollZone = tollZoneRepository.findById(transaction.getTollZoneId()).orElse(null);
        
        return TollTransactionHistoryResponse.TollTransactionSummary.builder()
            .transactionId(transaction.getTransactionId())
            .vehicleId(transaction.getVehicleId())
            .tollZoneId(transaction.getTollZoneId())
            .tollZoneName(tollZone != null ? tollZone.getZoneName() : "Unknown")
            .totalAmount(transaction.getTotalAmount())
            .distanceKm(transaction.getDistanceKm())
            .paymentStatus(transaction.getPaymentStatus())
            .transactionTime(transaction.getTransactionTime())
            .paymentProcessedAt(transaction.getPaymentProcessedAt())
            .fraudScore(transaction.getFraudScore())
            .isDisputed(transaction.getIsDisputed())
            .paymentReference(transaction.getPaymentReference())
            .notes(transaction.getNotes())
            .build();
    }

    private List<TollTransaction> getFilteredTransactions(TollTransactionHistoryRequest request) {
        List<TollTransaction> transactions;
        
        if (request.getVehicleId() != null) {
            if (request.getStartDate() != null && request.getEndDate() != null) {
                transactions = tollTransactionRepository.findByVehicleIdAndTransactionTimeBetween(
                    request.getVehicleId(), request.getStartDate(), request.getEndDate());
            } else {
                transactions = tollTransactionRepository.findByVehicleIdOrderByTransactionTimeDesc(
                    request.getVehicleId());
            }
        } else if (request.getStartDate() != null && request.getEndDate() != null) {
            transactions = tollTransactionRepository.findTransactionsBetween(
                request.getStartDate(), request.getEndDate());
        } else {
            // Get all transactions (limited for performance)
            transactions = tollTransactionRepository.findAll()
                .stream()
                .sorted((t1, t2) -> t2.getTransactionTime().compareTo(t1.getTransactionTime()))
                .limit(1000)
                .collect(Collectors.toList());
        }
        
        // Apply additional filters
        if (request.getPaymentStatuses() != null && !request.getPaymentStatuses().isEmpty()) {
            transactions = transactions.stream()
                .filter(t -> request.getPaymentStatuses().contains(t.getPaymentStatus()))
                .collect(Collectors.toList());
        }
        
        if (request.getTollZoneId() != null) {
            transactions = transactions.stream()
                .filter(t -> request.getTollZoneId().equals(t.getTollZoneId()))
                .collect(Collectors.toList());
        }
        
        if (request.isIncludeDisputed()) {
            transactions = transactions.stream()
                .filter(TollTransaction::getIsDisputed)
                .collect(Collectors.toList());
        }
        
        if (request.isIncludeHighFraudRisk()) {
            transactions = transactions.stream()
                .filter(TollTransaction::hasHighFraudRisk)
                .collect(Collectors.toList());
        }
        
        return transactions;
    }

    private TollReportResponse generateTollReport(TollReportRequest request) {
        // This is a simplified implementation - in a real system, this would be more comprehensive
        List<TollTransaction> transactions = tollTransactionRepository
            .findTransactionsBetween(request.getStartDate(), request.getEndDate());
        
        BigDecimal totalRevenue = transactions.stream()
            .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
            .map(TollTransaction::getTotalAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        
        BigDecimal totalDistance = transactions.stream()
            .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
            .map(TollTransaction::getDistanceKm)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        
        long uniqueVehicles = transactions.stream()
            .map(TollTransaction::getVehicleId)
            .distinct()
            .count();
        
        long activeTollZones = transactions.stream()
            .map(TollTransaction::getTollZoneId)
            .distinct()
            .count();
        
        return TollReportResponse.builder()
            .reportType(request.getReportType())
            .startDate(request.getStartDate())
            .endDate(request.getEndDate())
            .generatedAt(LocalDateTime.now())
            .totalRevenue(totalRevenue)
            .totalDistance(totalDistance)
            .totalTransactions(transactions.size())
            .uniqueVehicles(uniqueVehicles)
            .activeTollZones(activeTollZones)
            .build();
    }
}
