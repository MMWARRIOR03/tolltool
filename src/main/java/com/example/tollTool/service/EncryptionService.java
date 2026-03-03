package com.example.tollTool.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Service for AES-256-GCM encryption/decryption of sensitive GPS data.
 * Uses Galois/Counter Mode for authenticated encryption.
 */
@Service
@Slf4j
public class EncryptionService {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12; // 96 bits
    private static final int GCM_TAG_LENGTH = 16; // 128 bits
    private static final int KEY_LENGTH = 256; // 256 bits

    private final SecretKey secretKey;
    private final SecureRandom secureRandom;

    public EncryptionService(@Value("${toll.security.encryption.key:}") String encryptionKey) {
        this.secureRandom = new SecureRandom();
        
        if (encryptionKey != null && !encryptionKey.isEmpty()) {
            // Use provided key (base64 encoded)
            byte[] keyBytes = Base64.getDecoder().decode(encryptionKey);
            this.secretKey = new SecretKeySpec(keyBytes, ALGORITHM);
            log.info("Encryption service initialized with provided key");
        } else {
            // Generate a new key (for development/testing)
            this.secretKey = generateKey();
            log.warn("Encryption service initialized with generated key - not suitable for production");
        }
    }

    /**
     * Encrypts sensitive GPS data using AES-256-GCM.
     * 
     * @param plaintext The data to encrypt
     * @return Base64 encoded encrypted data with IV prepended
     */
    public String encrypt(String plaintext) {
        try {
            if (plaintext == null || plaintext.isEmpty()) {
                return plaintext;
            }

            // Generate random IV
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);

            // Initialize cipher
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH * 8, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec);

            // Encrypt the data
            byte[] encryptedData = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            // Combine IV and encrypted data
            byte[] encryptedWithIv = new byte[GCM_IV_LENGTH + encryptedData.length];
            System.arraycopy(iv, 0, encryptedWithIv, 0, GCM_IV_LENGTH);
            System.arraycopy(encryptedData, 0, encryptedWithIv, GCM_IV_LENGTH, encryptedData.length);

            return Base64.getEncoder().encodeToString(encryptedWithIv);

        } catch (Exception e) {
            log.error("Error encrypting data", e);
            throw new SecurityException("Failed to encrypt data", e);
        }
    }

    /**
     * Decrypts GPS data encrypted with AES-256-GCM.
     * 
     * @param encryptedData Base64 encoded encrypted data with IV prepended
     * @return Decrypted plaintext
     */
    public String decrypt(String encryptedData) {
        try {
            if (encryptedData == null || encryptedData.isEmpty()) {
                return encryptedData;
            }

            // Decode from Base64
            byte[] encryptedWithIv = Base64.getDecoder().decode(encryptedData);

            // Extract IV and encrypted data
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] encrypted = new byte[encryptedWithIv.length - GCM_IV_LENGTH];
            System.arraycopy(encryptedWithIv, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(encryptedWithIv, GCM_IV_LENGTH, encrypted, 0, encrypted.length);

            // Initialize cipher for decryption
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH * 8, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec);

            // Decrypt the data
            byte[] decryptedData = cipher.doFinal(encrypted);

            return new String(decryptedData, StandardCharsets.UTF_8);

        } catch (Exception e) {
            log.error("Error decrypting data", e);
            throw new SecurityException("Failed to decrypt data", e);
        }
    }

    /**
     * Encrypts GPS coordinates as a single string.
     * 
     * @param latitude GPS latitude
     * @param longitude GPS longitude
     * @return Encrypted coordinate string
     */
    public String encryptCoordinates(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return null;
        }
        String coordinates = latitude + "," + longitude;
        return encrypt(coordinates);
    }

    /**
     * Decrypts GPS coordinates from encrypted string.
     * 
     * @param encryptedCoordinates Encrypted coordinate string
     * @return Array containing [latitude, longitude]
     */
    public Double[] decryptCoordinates(String encryptedCoordinates) {
        if (encryptedCoordinates == null || encryptedCoordinates.isEmpty()) {
            return new Double[]{null, null};
        }
        
        String decrypted = decrypt(encryptedCoordinates);
        String[] parts = decrypted.split(",");
        if (parts.length != 2) {
            throw new SecurityException("Invalid encrypted coordinate format");
        }
        
        return new Double[]{Double.parseDouble(parts[0]), Double.parseDouble(parts[1])};
    }

    /**
     * Generates a new AES-256 key.
     * 
     * @return Generated secret key
     */
    private SecretKey generateKey() {
        try {
            KeyGenerator keyGenerator = KeyGenerator.getInstance(ALGORITHM);
            keyGenerator.init(KEY_LENGTH);
            return keyGenerator.generateKey();
        } catch (NoSuchAlgorithmException e) {
            throw new SecurityException("Failed to generate encryption key", e);
        }
    }

    /**
     * Generates HMAC signature for API request authentication.
     * 
     * @param data The data to sign
     * @param key The signing key
     * @param algorithm The HMAC algorithm (e.g., "HMAC-SHA256")
     * @return Base64 encoded HMAC signature
     */
    public String generateHmacSignature(String data, String key, String algorithm) {
        try {
            if (data == null || key == null || algorithm == null) {
                throw new IllegalArgumentException("Data, key, and algorithm cannot be null");
            }

            // Create HMAC key
            SecretKeySpec signingKey = new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), algorithm);
            
            // Initialize MAC
            Mac mac = Mac.getInstance(algorithm);
            mac.init(signingKey);
            
            // Generate signature
            byte[] signature = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            
            return Base64.getEncoder().encodeToString(signature);
            
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("Error generating HMAC signature with algorithm: {}", algorithm, e);
            throw new SecurityException("Failed to generate HMAC signature", e);
        }
    }

    /**
     * Verifies HMAC signature for API request authentication.
     * 
     * @param data The original data
     * @param signature The signature to verify
     * @param key The signing key
     * @param algorithm The HMAC algorithm
     * @return true if signature is valid
     */
    public boolean verifyHmacSignature(String data, String signature, String key, String algorithm) {
        try {
            String expectedSignature = generateHmacSignature(data, key, algorithm);
            return signature.equals(expectedSignature);
        } catch (Exception e) {
            log.error("Error verifying HMAC signature", e);
            return false;
        }
    }

    /**
     * Gets the current encryption key as Base64 string (for configuration).
     * WARNING: Only use this for initial setup/configuration.
     * 
     * @return Base64 encoded key
     */
    public String getKeyAsBase64() {
        return Base64.getEncoder().encodeToString(secretKey.getEncoded());
    }
}