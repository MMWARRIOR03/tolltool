package com.example.tollTool.controller;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.OfflineGpsPoint;
import com.example.tollTool.repository.OfflineGpsPointRepository;
import com.example.tollTool.service.OfflineGpsEvidenceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/admin/offline-gps")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class OfflineGpsAdminController {
    private final OfflineGpsPointRepository points;
    private final ObjectMapper mapper;
    private final OfflineGpsEvidenceService evidence;

    @GetMapping
    public ResponseEntity<?> pending(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) return ResponseEntity.badRequest().body(Map.of("error", "Invalid page or page size"));
        return ResponseEntity.ok(points.findByState(OfflineGpsPoint.State.REVIEW_REQUIRED,
                PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id"))))
                .map(p -> new Summary(p.getId(), p.getVehicleId(), p.getDeviceId(), p.getSequenceEpoch(), p.getSequenceNumber(), p.getReason(), p.getCreatedAt())));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> detail(@PathVariable UUID id) throws com.fasterxml.jackson.core.JsonProcessingException {
        var point = points.findById(id);
        if (point.isEmpty()) return ResponseEntity.notFound().build();
        var p = point.get();
        return ResponseEntity.ok(new Detail(p.getId(), p.getState(), p.getReason(), p.getLocationId(), p.getCreatedAt(), p.isDeviceAuthenticated(),
                mapper.readValue(p.getPayload(), LocationUpdateRequest.class)));
    }

    @GetMapping("/{id}/historical-validation")
    public ResponseEntity<?> historicalValidation(@PathVariable UUID id) {
        try {
            return ResponseEntity.ok(evidence.validate(id));
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        }
    }

    public record Summary(UUID id, String vehicleId, String deviceId, UUID sequenceEpoch, Long sequenceNumber, String reason, LocalDateTime createdAt) {}
    public record Detail(UUID id, OfflineGpsPoint.State state, String reason, UUID locationId, LocalDateTime createdAt, boolean deviceAuthenticated, LocationUpdateRequest point) {}
}
