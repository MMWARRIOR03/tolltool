package com.example.tollTool.service;

import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Service class for vehicle registration and management operations.
 * Handles vehicle registration, status management, and device pairing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final RtoIntegrationService rtoIntegrationService;
    private final GovernmentIntegrationService governmentIntegrationService;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    /**
     * Register a new vehicle in the system with RTO validation
     */
    public Vehicle registerVehicle(String registrationNumber, VehicleType vehicleType, String ownerId) {
        log.info("Registering new vehicle: {} for owner: {}", registrationNumber, ownerId);
        
        // Validate registration number format
        if (!isValidRegistrationNumber(registrationNumber)) {
            throw new IllegalArgumentException("Invalid registration number format: " + registrationNumber);
        }
        
        // Check if vehicle already exists
        if (vehicleRepository.existsByRegistrationNumber(registrationNumber)) {
            throw new IllegalArgumentException("Vehicle with registration number " + registrationNumber + " already exists");
        }
        
        // Generate unique vehicle ID
        String vehicleId = generateVehicleId();
        
        Vehicle vehicle = Vehicle.builder()
                .vehicleId(vehicleId)
                .registrationNumber(registrationNumber.toUpperCase())
                .vehicleType(vehicleType)
                .ownerId(ownerId)
                .status(VehicleStatus.INACTIVE) // Start as inactive until device is registered
                .build();
        
        // Validate with RTO database before saving
        if (!rtoIntegrationService.validateVehicleForRegistration(vehicle)) {
            throw new IllegalArgumentException("Vehicle registration validation failed with RTO database");
        }
        
        // Validate with government registry
        if (!governmentIntegrationService.validateVehicleWithGovernmentRegistry(registrationNumber)) {
            throw new IllegalArgumentException("Vehicle validation failed with government registry");
        }
        
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        log.info("Successfully registered vehicle: {} with ID: {} after RTO and government validation", 
            registrationNumber, vehicleId);
        
        return savedVehicle;
    }

    /**
     * Register GPS device for a vehicle
     */
    public Vehicle registerDevice(String vehicleId, String deviceId, String deviceImei, String deviceSecret) {
        log.info("Registering device {} (IMEI: {}) for vehicle: {}", deviceId, deviceImei, vehicleId);

        if (deviceSecret == null || !deviceSecret.matches("^[A-Za-z0-9_-]{32,72}$")) {
            throw new IllegalArgumentException("Device secret must be 32 to 72 URL-safe characters");
        }
        
        Vehicle vehicle = getVehicleById(vehicleId);
        
        // Check if device is already registered to another vehicle
        if (vehicleRepository.existsByDeviceId(deviceId)) {
            Optional<Vehicle> existingVehicle = vehicleRepository.findByDeviceId(deviceId);
            if (existingVehicle.isPresent() && !existingVehicle.get().getVehicleId().equals(vehicleId)) {
                throw new IllegalArgumentException("Device ID " + deviceId + " is already registered to another vehicle");
            }
        }
        
        if (vehicleRepository.existsByDeviceImei(deviceImei)) {
            Optional<Vehicle> existingVehicle = vehicleRepository.findByDeviceImei(deviceImei);
            if (existingVehicle.isPresent() && !existingVehicle.get().getVehicleId().equals(vehicleId)) {
                throw new IllegalArgumentException("Device IMEI " + deviceImei + " is already registered to another vehicle");
            }
        }
        
        vehicle.registerDevice(deviceId, deviceImei);
        vehicle.setDeviceSecretHash(passwordEncoder.encode(deviceSecret));
        vehicle.setDeviceCredentialVersion(java.util.UUID.randomUUID().toString());
        
        // Activate vehicle if it was inactive and now has a device
        if (vehicle.getStatus() == VehicleStatus.INACTIVE) {
            vehicle.activate();
            log.info("Activated vehicle {} after device registration", vehicleId);
        }
        
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        log.info("Successfully registered device for vehicle: {}", vehicleId);
        
        return savedVehicle;
    }

    /**
     * Update vehicle status
     */
    public Vehicle updateVehicleStatus(String vehicleId, VehicleStatus newStatus) {
        log.info("Updating vehicle {} status to: {}", vehicleId, newStatus);
        
        Vehicle vehicle = getVehicleById(vehicleId);
        VehicleStatus currentStatus = vehicle.getStatus();
        
        // Validate status transition
        if (!isValidStatusTransition(currentStatus, newStatus)) {
            throw new IllegalArgumentException(
                String.format("Invalid status transition from %s to %s for vehicle %s", 
                    currentStatus, newStatus, vehicleId));
        }
        
        vehicle.setStatus(newStatus);
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        
        log.info("Successfully updated vehicle {} status from {} to {}", 
            vehicleId, currentStatus, newStatus);
        
        return savedVehicle;
    }

    /**
     * Activate a vehicle
     */
    public Vehicle activateVehicle(String vehicleId) {
        Vehicle vehicle = getVehicleById(vehicleId);
        
        // Check if vehicle has registered device
        if (!vehicle.hasRegisteredDevice()) {
            throw new IllegalStateException("Cannot activate vehicle without registered GPS device");
        }
        
        vehicle.activate();
        return vehicleRepository.save(vehicle);
    }

    /**
     * Suspend a vehicle
     */
    public Vehicle suspendVehicle(String vehicleId, String reason) {
        log.info("Suspending vehicle {} for reason: {}", vehicleId, reason);
        
        Vehicle vehicle = getVehicleById(vehicleId);
        vehicle.suspend();
        
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        log.info("Successfully suspended vehicle: {}", vehicleId);
        
        return savedVehicle;
    }

    /**
     * Blacklist a vehicle (permanent action)
     */
    public Vehicle blacklistVehicle(String vehicleId, String reason) {
        log.info("Blacklisting vehicle {} for reason: {}", vehicleId, reason);
        
        Vehicle vehicle = getVehicleById(vehicleId);
        vehicle.blacklist();
        
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        log.info("Successfully blacklisted vehicle: {}", vehicleId);
        
        return savedVehicle;
    }

    /**
     * Get vehicle by ID
     */
    @Transactional(readOnly = true)
    public Vehicle getVehicleById(String vehicleId) {
        return vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found with ID: " + vehicleId));
    }

    /**
     * Get vehicle by registration number
     */
    @Transactional(readOnly = true)
    public Optional<Vehicle> getVehicleByRegistrationNumber(String registrationNumber) {
        return vehicleRepository.findByRegistrationNumber(registrationNumber.toUpperCase());
    }

    /**
     * Get all vehicles for an owner
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByOwner(String ownerId) {
        return vehicleRepository.findByOwnerIdOrderByRegisteredAtDesc(ownerId);
    }

    /**
     * Get all active vehicles
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getActiveVehicles() {
        return vehicleRepository.findByStatusOrderByRegisteredAtDesc(VehicleStatus.ACTIVE);
    }

    /**
     * Get vehicles eligible for toll collection
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getEligibleVehicles() {
        return vehicleRepository.findEligibleVehicles();
    }

    /**
     * Get vehicles without registered devices
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesWithoutDevices() {
        return vehicleRepository.findVehiclesWithoutDevices();
    }

    /**
     * Get recently registered vehicles (last 30 days)
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getRecentlyRegisteredVehicles() {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(30);
        return vehicleRepository.findRecentlyRegisteredVehicles(cutoffDate);
    }

    /**
     * Search vehicles by registration number pattern
     */
    @Transactional(readOnly = true)
    public List<Vehicle> searchVehicles(String pattern) {
        return vehicleRepository.searchByRegistrationNumberPattern(pattern);
    }

    /**
     * Get vehicle count by status
     */
    @Transactional(readOnly = true)
    public long getVehicleCountByStatus(VehicleStatus status) {
        return vehicleRepository.countByStatus(status);
    }

    /**
     * Get vehicle count by type
     */
    @Transactional(readOnly = true)
    public long getVehicleCountByType(VehicleType vehicleType) {
        return vehicleRepository.countByVehicleType(vehicleType);
    }

    /**
     * Get vehicles for review (suspended or blacklisted)
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesForReview() {
        return vehicleRepository.findVehiclesForReview();
    }

    /**
     * Get vehicles with registered devices
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesWithDevices() {
        return vehicleRepository.findVehiclesWithDevices();
    }

    /**
     * Get fleet statistics by type
     */
    @Transactional(readOnly = true)
    public Map<VehicleType, Long> getFleetStatisticsByType() {
        Map<VehicleType, Long> statistics = new HashMap<>();
        for (VehicleType type : VehicleType.values()) {
            statistics.put(type, vehicleRepository.countByVehicleType(type));
        }
        return statistics;
    }

    /**
     * Get fleet statistics by status
     */
    @Transactional(readOnly = true)
    public Map<VehicleStatus, Long> getFleetStatisticsByStatus() {
        Map<VehicleStatus, Long> statistics = new HashMap<>();
        for (VehicleStatus status : VehicleStatus.values()) {
            statistics.put(status, vehicleRepository.countByStatus(status));
        }
        return statistics;
    }

    /**
     * Get total vehicle count
     */
    @Transactional(readOnly = true)
    public long getTotalVehicleCount() {
        return vehicleRepository.count();
    }

    /**
     * Get vehicles by owner and status
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByOwnerAndStatus(String ownerId, VehicleStatus status) {
        return vehicleRepository.findByOwnerIdAndStatusOrderByRegisteredAtDesc(ownerId, status);
    }

    /**
     * Get recently updated vehicles
     */
    @Transactional(readOnly = true)
    public List<Vehicle> getRecentlyUpdatedVehicles(int days) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(days);
        return vehicleRepository.findRecentlyUpdatedVehicles(cutoffDate);
    }

    /**
     * Bulk update vehicle status for multiple vehicles
     */
    @Transactional
    public List<Vehicle> bulkUpdateVehicleStatus(List<String> vehicleIds, VehicleStatus newStatus, String reason) {
        log.info("Bulk updating {} vehicles to status: {} for reason: {}", vehicleIds.size(), newStatus, reason);
        
        List<Vehicle> updatedVehicles = new ArrayList<>();
        
        for (String vehicleId : vehicleIds) {
            try {
                Vehicle vehicle = updateVehicleStatus(vehicleId, newStatus);
                updatedVehicles.add(vehicle);
            } catch (Exception e) {
                log.error("Failed to update vehicle {} status: {}", vehicleId, e.getMessage());
            }
        }
        
        log.info("Successfully updated {} out of {} vehicles", updatedVehicles.size(), vehicleIds.size());
        return updatedVehicles;
    }

    /**
     * Validate Indian vehicle registration number format
     */
    private boolean isValidRegistrationNumber(String registrationNumber) {
        if (registrationNumber == null || registrationNumber.trim().isEmpty()) {
            return false;
        }
        
        // Indian vehicle registration format: XX00XX0000 or XX00X0000
        String pattern = "^[A-Z]{2}[0-9]{2}[A-Z]{1,2}[0-9]{4}$";
        return registrationNumber.toUpperCase().matches(pattern);
    }

    /**
     * Generate unique vehicle ID
     */
    private String generateVehicleId() {
        return "VH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /**
     * Validate status transition rules
     */
    private boolean isValidStatusTransition(VehicleStatus currentStatus, VehicleStatus newStatus) {
        if (currentStatus == newStatus) {
            return true;
        }
        
        // Blacklisted vehicles cannot change status
        if (currentStatus == VehicleStatus.BLACKLISTED) {
            return false;
        }
        
        // Any status can go to blacklisted
        if (newStatus == VehicleStatus.BLACKLISTED) {
            return true;
        }
        
        // Other valid transitions
        return switch (currentStatus) {
            case INACTIVE -> newStatus == VehicleStatus.ACTIVE || newStatus == VehicleStatus.SUSPENDED;
            case ACTIVE -> newStatus == VehicleStatus.INACTIVE || newStatus == VehicleStatus.SUSPENDED;
            case SUSPENDED -> newStatus == VehicleStatus.ACTIVE || newStatus == VehicleStatus.INACTIVE;
            default -> false;
        };
    }
}
