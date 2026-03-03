package com.example.tollTool.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for EncryptionService.
 * Tests AES-256-GCM encryption and decryption functionality.
 */
@ExtendWith(MockitoExtension.class)
class EncryptionServiceTest {

    private EncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        // Initialize with empty key to generate a new one for testing
        encryptionService = new EncryptionService("");
    }

    @Test
    void testEncryptDecryptString() {
        // Given
        String originalText = "Test GPS data: 12.9716,77.5946";

        // When
        String encrypted = encryptionService.encrypt(originalText);
        String decrypted = encryptionService.decrypt(encrypted);

        // Then
        assertNotNull(encrypted);
        assertNotEquals(originalText, encrypted);
        assertEquals(originalText, decrypted);
    }

    @Test
    void testEncryptDecryptCoordinates() {
        // Given
        Double latitude = 12.9716;
        Double longitude = 77.5946;

        // When
        String encrypted = encryptionService.encryptCoordinates(latitude, longitude);
        Double[] decrypted = encryptionService.decryptCoordinates(encrypted);

        // Then
        assertNotNull(encrypted);
        assertNotNull(decrypted);
        assertEquals(2, decrypted.length);
        assertEquals(latitude, decrypted[0]);
        assertEquals(longitude, decrypted[1]);
    }

    @Test
    void testEncryptNullString() {
        // When
        String encrypted = encryptionService.encrypt(null);

        // Then
        assertNull(encrypted);
    }

    @Test
    void testEncryptEmptyString() {
        // When
        String encrypted = encryptionService.encrypt("");

        // Then
        assertEquals("", encrypted);
    }

    @Test
    void testDecryptNullString() {
        // When
        String decrypted = encryptionService.decrypt(null);

        // Then
        assertNull(decrypted);
    }

    @Test
    void testEncryptDecryptNullCoordinates() {
        // When
        String encrypted = encryptionService.encryptCoordinates(null, null);
        Double[] decrypted = encryptionService.decryptCoordinates(null);

        // Then
        assertNull(encrypted);
        assertNotNull(decrypted);
        assertEquals(2, decrypted.length);
        assertNull(decrypted[0]);
        assertNull(decrypted[1]);
    }

    @Test
    void testEncryptDecryptLargeText() {
        // Given
        StringBuilder largeText = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            largeText.append("GPS data point ").append(i).append(": ")
                    .append(12.9716 + i * 0.001).append(",")
                    .append(77.5946 + i * 0.001).append(";");
        }
        String originalText = largeText.toString();

        // When
        String encrypted = encryptionService.encrypt(originalText);
        String decrypted = encryptionService.decrypt(encrypted);

        // Then
        assertNotNull(encrypted);
        assertNotEquals(originalText, encrypted);
        assertEquals(originalText, decrypted);
    }

    @Test
    void testEncryptionProducesUniqueResults() {
        // Given
        String text = "Same GPS coordinates: 12.9716,77.5946";

        // When
        String encrypted1 = encryptionService.encrypt(text);
        String encrypted2 = encryptionService.encrypt(text);

        // Then
        assertNotNull(encrypted1);
        assertNotNull(encrypted2);
        assertNotEquals(encrypted1, encrypted2); // Should be different due to random IV
        
        // But both should decrypt to the same original text
        assertEquals(text, encryptionService.decrypt(encrypted1));
        assertEquals(text, encryptionService.decrypt(encrypted2));
    }

    @Test
    void testInvalidEncryptedDataThrowsException() {
        // Given
        String invalidEncryptedData = "invalid-base64-data";

        // When & Then
        assertThrows(SecurityException.class, () -> {
            encryptionService.decrypt(invalidEncryptedData);
        });
    }

    @Test
    void testGetKeyAsBase64() {
        // When
        String keyBase64 = encryptionService.getKeyAsBase64();

        // Then
        assertNotNull(keyBase64);
        assertFalse(keyBase64.isEmpty());
        
        // Should be valid base64
        assertDoesNotThrow(() -> {
            java.util.Base64.getDecoder().decode(keyBase64);
        });
    }
}