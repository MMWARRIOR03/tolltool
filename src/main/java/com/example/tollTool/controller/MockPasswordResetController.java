package com.example.tollTool.controller;

import com.example.tollTool.service.MockPasswordResetDelivery;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/testing")
@ConditionalOnProperty(name = "app.password-reset.mock-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MockPasswordResetController {
    private final MockPasswordResetDelivery delivery;

    @GetMapping("/password-reset-token")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> token(@RequestParam String email) {
        String token = delivery.getTokenForTesting(email);
        return token == null ? ResponseEntity.notFound().build() : ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()).body(token);
    }
}
