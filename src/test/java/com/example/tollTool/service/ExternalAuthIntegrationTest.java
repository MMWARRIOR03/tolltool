package com.example.tollTool.service;

import com.example.tollTool.config.ExternalSystemProperties;
import com.example.tollTool.dto.VehicleValidationResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExternalAuthIntegrationTest {

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private ExternalSystemProperties externalSystemProperties;

    @Mock
    private ApiKeyManagementService apiKeyManagementService;

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private RtoIntegrationService rtoIntegrationService;

    @Test
    void testValidateVehicleRegistration_Success() {
        // Arrange
        String registrationNumber = "MH12AB1234";
        
        ExternalSystemProperties.Rto rtoConfig = new ExternalSystemProperties.Rto();
        rtoConfig.setEnabled(true);
        rtoConfig.setBaseUrl("https://api.rto.gov.in");
        rtoConfig.setVehicleValidationEndpoint("/api/v1/vehicle/validate");
        
        when(externalSystemProperties.getRto()).thenReturn(rtoConfig);
        when(apiKeyManagementService.getApiKeyHeaders("rto")).thenReturn(java.util.Map.of("X-API-Key", "test-key"));
        
        VehicleValidationResponse mockResponse = new VehicleValidationResponse();
        mockResponse.setValid(true);
        mockResponse.setResponseCode("SUCCESS");
        mockResponse.setMessage("Vehicle validation successful");
        
        ResponseEntity<VehicleValidationResponse> responseEntity = 
            new ResponseEntity<>(mockResponse, HttpStatus.OK);
        
        when(restTemplate.exchange(anyString(), any(), any(), eq(VehicleValidationResponse.class)))
            .thenReturn(responseEntity);

        // Act
        VehicleValidationResponse result = rtoIntegrationService.validateVehicleRegistration(registrationNumber);

        // Assert
        assertNotNull(result);
        assertTrue(result.isValid());
        assertEquals("SUCCESS", result.getResponseCode());
        assertEquals("Vehicle validation successful", result.getMessage());
        
        verify(restTemplate).exchange(anyString(), any(), any(), eq(VehicleValidationResponse.class));
        verify(apiKeyManagementService).getApiKeyHeaders("rto");
    }

    @Test
    void testValidateVehicleRegistration_ServiceDisabled() {
        // Arrange
        String registrationNumber = "MH12AB1234";
        
        ExternalSystemProperties.Rto rtoConfig = new ExternalSystemProperties.Rto();
        rtoConfig.setEnabled(false);
        
        when(externalSystemProperties.getRto()).thenReturn(rtoConfig);

        // Act
        VehicleValidationResponse result = rtoIntegrationService.validateVehicleRegistration(registrationNumber);

        // Assert
        assertNotNull(result);
        assertTrue(result.isValid()); // Should allow validation when disabled
        assertEquals("DISABLED", result.getResponseCode());
        assertTrue(result.getMessage().contains("RTO integration is disabled"));
        
        verify(restTemplate, never()).exchange(anyString(), any(), any(), eq(VehicleValidationResponse.class));
    }

    @Test
    void testValidateVehicleRegistration_Error() {
        // Arrange
        String registrationNumber = "MH12AB1234";
        
        ExternalSystemProperties.Rto rtoConfig = new ExternalSystemProperties.Rto();
        rtoConfig.setEnabled(true);
        rtoConfig.setBaseUrl("https://api.rto.gov.in");
        rtoConfig.setVehicleValidationEndpoint("/api/v1/vehicle/validate");
        
        when(externalSystemProperties.getRto()).thenReturn(rtoConfig);
        when(apiKeyManagementService.getApiKeyHeaders("rto")).thenReturn(java.util.Map.of("X-API-Key", "test-key"));
        
        when(restTemplate.exchange(anyString(), any(), any(), eq(VehicleValidationResponse.class)))
            .thenThrow(new RuntimeException("Network error"));

        // Act
        VehicleValidationResponse result = rtoIntegrationService.validateVehicleRegistration(registrationNumber);

        // Assert
        assertNotNull(result);
        assertFalse(result.isValid());
        assertEquals("ERROR", result.getResponseCode());
        assertTrue(result.getMessage().contains("RTO validation failed"));
        
        verify(securityAuditService).logSecurityEvent(eq("RTO_VALIDATION_ERROR"), any());
    }
}