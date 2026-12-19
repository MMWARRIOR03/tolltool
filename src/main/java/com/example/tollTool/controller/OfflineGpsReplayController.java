package com.example.tollTool.controller;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.service.OfflineGpsReplayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/gps/replay")
@RequiredArgsConstructor
public class OfflineGpsReplayController {
    private final OfflineGpsReplayService replay;

    @GetMapping("/inbox/{id}")
    @PreAuthorize("hasRole('ADMIN') or @offlineGpsAccessService.canRead(authentication, #id)")
    public ResponseEntity<OfflineGpsReplayService.Receipt> receipt(@PathVariable UUID id) {
        return ResponseEntity.of(replay.receipt(id));
    }

    @PostMapping("/inbox")
    @PreAuthorize("hasRole('ADMIN') or @deviceAuthorizationService.canSubmit(authentication, #request)")
    public ResponseEntity<?> submit(@Valid @RequestBody LocationUpdateRequest request) {
        try {
            var receipt = replay.submit(request);
            return ResponseEntity.status(receipt.state() == com.example.tollTool.entity.OfflineGpsPoint.State.PROCESSED ? HttpStatus.OK : HttpStatus.ACCEPTED).body(receipt);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        }
    }
}
