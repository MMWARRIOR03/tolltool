package com.example.tollTool.controller;

import com.example.tollTool.entity.RouteReview;
import com.example.tollTool.service.RouteReviewService;
import com.example.tollTool.service.RouteRepairPreviewService;
import com.example.tollTool.service.TollUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/route-reviews")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class RouteReviewController {
    private final RouteReviewService service;
    private final RouteRepairPreviewService repairPreview;

    @GetMapping
    public ResponseEntity<?> pending(@RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        try {
            return ResponseEntity.ok(service.pending(page, size).map(segment -> new PendingRoute(segment.getSegmentId(), segment.getVehicleId(),
                    segment.getTollZoneId(), segment.getEntryTime(), segment.getExitTime(), segment.getDistanceKm(), segment.getFraudFlags())));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{segmentId}")
    public ResponseEntity<RouteReview> decision(@PathVariable UUID segmentId) {
        return ResponseEntity.of(service.findDecision(segmentId));
    }

    @GetMapping("/{segmentId}/evidence")
    public ResponseEntity<?> evidence(@PathVariable UUID segmentId, @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        try {
            return ResponseEntity.ok(service.evidence(segmentId, page, size));
        } catch (java.util.NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{segmentId}/repair-candidates")
    public ResponseEntity<?> candidates(@PathVariable UUID segmentId, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        try {
            return ResponseEntity.ok(service.repairCandidates(segmentId, page, size));
        } catch (java.util.NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{segmentId}/approve")
    public ResponseEntity<?> approve(@PathVariable UUID segmentId, @Valid @RequestBody ReviewRequest request,
                                              @AuthenticationPrincipal TollUserPrincipal principal) {
        return decide(segmentId, request, principal, RouteReview.Decision.APPROVED);
    }

    @PostMapping("/{segmentId}/repair-preview")
    public ResponseEntity<?> preview(@PathVariable UUID segmentId, @Valid @RequestBody RepairPreviewRequest request) {
        try {
            return ResponseEntity.ok(repairPreview.preview(segmentId, request.exitLocationId(), request.replacements()));
        } catch (java.util.NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{segmentId}/cancel")
    public ResponseEntity<?> cancel(@PathVariable UUID segmentId, @Valid @RequestBody ReviewRequest request,
                                             @AuthenticationPrincipal TollUserPrincipal principal) {
        return decide(segmentId, request, principal, RouteReview.Decision.CANCELLED);
    }

    private ResponseEntity<?> decide(UUID id, ReviewRequest request, TollUserPrincipal principal, RouteReview.Decision decision) {
        if (principal == null) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        try {
            return ResponseEntity.ok(service.decide(id, principal.getUserId(), decision, request.reason()));
        } catch (java.util.NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", e.getMessage()));
        }
    }

    public record ReviewRequest(@NotBlank @Size(max = 1000) String reason) {}
    public record RepairPreviewRequest(@jakarta.validation.constraints.NotNull UUID exitLocationId,
                                       @jakarta.validation.constraints.NotNull java.util.Map<UUID, UUID> replacements) {}
    public record PendingRoute(UUID segmentId, String vehicleId, UUID tollZoneId, LocalDateTime entryTime,
                               LocalDateTime exitTime, BigDecimal distanceKm, String fraudFlags) {}
}
