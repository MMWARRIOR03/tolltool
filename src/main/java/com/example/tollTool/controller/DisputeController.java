package com.example.tollTool.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST Controller for handling toll transaction disputes
 */
@RestController
@RequestMapping("/api/disputes")
@CrossOrigin(origins = "*")
public class DisputeController {

    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Dispute Controller is healthy");
    }

    @PostMapping("/submit")
    public ResponseEntity<String> submitDispute(@RequestBody String disputeRequest) {
        // Placeholder implementation
        return ResponseEntity.ok("Dispute submitted successfully");
    }

    @GetMapping("/{disputeId}")
    public ResponseEntity<String> getDispute(@PathVariable String disputeId) {
        // Placeholder implementation
        return ResponseEntity.ok("Dispute details for ID: " + disputeId);
    }

    @PutMapping("/{disputeId}/status")
    public ResponseEntity<String> updateDisputeStatus(
            @PathVariable String disputeId,
            @RequestParam String status) {
        // Placeholder implementation
        return ResponseEntity.ok("Dispute " + disputeId + " status updated to: " + status);
    }
}