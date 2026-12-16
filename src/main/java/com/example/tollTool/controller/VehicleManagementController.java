package com.example.tollTool.controller;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.Vehicle;
import com.example.tollTool.entity.VehicleStatus;
import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.service.VehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * REST Controller for vehicle and fleet management operations.
 * Provides CRUD operations for vehicles, device pairing, and fleet monitoring.
 */
@RestController
@RequestMapping("/api/admin/vehicles")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Vehicle Management", description = "APIs for vehicle registration, device pairing, and fleet management")
@PreAuthorize("hasRole('ADMIN') or hasRole('FLEET_MANAGER')")
public class VehicleManagementController {

    private final VehicleService vehicleService;

    /**
     * Register a new vehicle in the system
     */
    @PostMapping("/register")
    @Operation(summary = "Register a new vehicle", description = "Register a new vehicle in the toll system")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "201", description = "Vehicle registered successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid vehicle data or vehicle already exists"),
        @ApiResponse(responseCode = "403", description = "Access denied")
    })
    public ResponseEntity<VehicleResponse> registerVehicle(
            @Valid @RequestBody VehicleRegistrationRequest request) {
        
        log.info("Registering new vehicle: {}", request.getRegistrationNumber());
        
        try {
            Vehicle vehicle = vehicleService.registerVehicle(
                request.getRegistrationNumber(),
                request.getVehicleType(),
                request.getOwnerId()
            );
            
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
            
        } catch (IllegalArgumentException e) {
            log.error("Failed to register vehicle: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * Register GPS device for a vehicle
     */
    @PostMapping("/device/register")
    @Operation(summary = "Register GPS device", description = "Register GPS device for a vehicle")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Device registered successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid device data or device already registered"),
        @ApiResponse(responseCode = "404", description = "Vehicle not found")
    })
    public ResponseEntity<VehicleResponse> registerDevice(
            @Valid @RequestBody DeviceRegistrationRequest request) {
        
        log.info("Registering device {} for vehicle: {}", request.getDeviceId(), request.getVehicleId());
        
        try {
            Vehicle vehicle = vehicleService.registerDevice(
                request.getVehicleId(),
                request.getDeviceId(),
                request.getDeviceImei(),
                request.getDeviceSecret()
            );
            
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.error("Failed to register device: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * Get vehicle by ID
     */
    @GetMapping("/{vehicleId}")
    @Operation(summary = "Get vehicle by ID", description = "Retrieve vehicle details by vehicle ID")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle found"),
        @ApiResponse(responseCode = "404", description = "Vehicle not found")
    })
    public ResponseEntity<VehicleResponse> getVehicle(
            @Parameter(description = "Vehicle ID") @PathVariable String vehicleId) {
        
        try {
            Vehicle vehicle = vehicleService.getVehicleById(vehicleId);
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Update vehicle status
     */
    @PutMapping("/{vehicleId}/status")
    @Operation(summary = "Update vehicle status", description = "Update the status of a vehicle")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle status updated successfully"),
        @ApiResponse(responseCode = "400", description = "Invalid status transition"),
        @ApiResponse(responseCode = "404", description = "Vehicle not found")
    })
    public ResponseEntity<VehicleResponse> updateVehicleStatus(
            @Parameter(description = "Vehicle ID") @PathVariable String vehicleId,
            @Valid @RequestBody VehicleStatusUpdateRequest request) {
        
        log.info("Updating vehicle {} status to: {}", vehicleId, request.getStatus());
        
        try {
            Vehicle vehicle = vehicleService.updateVehicleStatus(vehicleId, request.getStatus());
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            log.error("Failed to update vehicle status: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * Activate a vehicle
     */
    @PostMapping("/{vehicleId}/activate")
    @Operation(summary = "Activate vehicle", description = "Activate a vehicle for toll collection")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle activated successfully"),
        @ApiResponse(responseCode = "400", description = "Cannot activate vehicle without device"),
        @ApiResponse(responseCode = "404", description = "Vehicle not found")
    })
    public ResponseEntity<VehicleResponse> activateVehicle(
            @Parameter(description = "Vehicle ID") @PathVariable String vehicleId) {
        
        try {
            Vehicle vehicle = vehicleService.activateVehicle(vehicleId);
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.ok(response);
            
        } catch (IllegalStateException | IllegalArgumentException e) {
            log.error("Failed to activate vehicle: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * Suspend a vehicle
     */
    @PostMapping("/{vehicleId}/suspend")
    @Operation(summary = "Suspend vehicle", description = "Suspend a vehicle from toll collection")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle suspended successfully"),
        @ApiResponse(responseCode = "404", description = "Vehicle not found")
    })
    public ResponseEntity<VehicleResponse> suspendVehicle(
            @Parameter(description = "Vehicle ID") @PathVariable String vehicleId,
            @RequestParam(required = false) String reason) {
        
        try {
            Vehicle vehicle = vehicleService.suspendVehicle(vehicleId, reason);
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Blacklist a vehicle
     */
    @PostMapping("/{vehicleId}/blacklist")
    @Operation(summary = "Blacklist vehicle", description = "Permanently blacklist a vehicle")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle blacklisted successfully"),
        @ApiResponse(responseCode = "404", description = "Vehicle not found")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VehicleResponse> blacklistVehicle(
            @Parameter(description = "Vehicle ID") @PathVariable String vehicleId,
            @RequestParam(required = false) String reason) {
        
        try {
            Vehicle vehicle = vehicleService.blacklistVehicle(vehicleId, reason);
            VehicleResponse response = mapToVehicleResponse(vehicle);
            return ResponseEntity.ok(response);
            
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * Get all vehicles for an owner
     */
    @GetMapping("/owner/{ownerId}")
    @Operation(summary = "Get vehicles by owner", description = "Retrieve all vehicles for a specific owner")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicles retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getVehiclesByOwner(
            @Parameter(description = "Owner ID") @PathVariable String ownerId) {
        
        List<Vehicle> vehicles = vehicleService.getVehiclesByOwner(ownerId);
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Search vehicles with filters
     */
    @PostMapping("/search")
    @Operation(summary = "Search vehicles", description = "Search vehicles with various filters")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Search completed successfully")
    })
    public ResponseEntity<List<VehicleResponse>> searchVehicles(
            @RequestBody VehicleSearchRequest searchRequest) {
        
        List<Vehicle> vehicles;
        
        // Apply different search criteria
        if (searchRequest.getRegistrationPattern() != null) {
            vehicles = vehicleService.searchVehicles(searchRequest.getRegistrationPattern());
        } else if (searchRequest.getOwnerId() != null) {
            vehicles = vehicleService.getVehiclesByOwner(searchRequest.getOwnerId());
        } else if (searchRequest.getStatus() != null) {
            vehicles = vehicleService.getActiveVehicles(); // This would need to be enhanced for other statuses
        } else {
            vehicles = vehicleService.getActiveVehicles();
        }
        
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get active vehicles
     */
    @GetMapping("/active")
    @Operation(summary = "Get active vehicles", description = "Retrieve all active vehicles")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Active vehicles retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getActiveVehicles() {
        
        List<Vehicle> vehicles = vehicleService.getActiveVehicles();
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get vehicles eligible for toll collection
     */
    @GetMapping("/eligible")
    @Operation(summary = "Get eligible vehicles", description = "Retrieve vehicles eligible for toll collection")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Eligible vehicles retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getEligibleVehicles() {
        
        List<Vehicle> vehicles = vehicleService.getEligibleVehicles();
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get vehicles without registered devices
     */
    @GetMapping("/without-devices")
    @Operation(summary = "Get vehicles without devices", description = "Retrieve vehicles that need device registration")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicles without devices retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getVehiclesWithoutDevices() {
        
        List<Vehicle> vehicles = vehicleService.getVehiclesWithoutDevices();
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get recently registered vehicles
     */
    @GetMapping("/recent")
    @Operation(summary = "Get recently registered vehicles", description = "Retrieve vehicles registered in the last 30 days")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Recent vehicles retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getRecentlyRegisteredVehicles() {
        
        List<Vehicle> vehicles = vehicleService.getRecentlyRegisteredVehicles();
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get fleet summary statistics
     */
    @GetMapping("/fleet/summary")
    @Operation(summary = "Get fleet summary", description = "Retrieve fleet statistics and summary information")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Fleet summary retrieved successfully")
    })
    public ResponseEntity<FleetSummaryResponse> getFleetSummary() {
        
        // Collect various statistics
        long totalVehicles = vehicleService.getVehicleCountByStatus(VehicleStatus.ACTIVE) +
                           vehicleService.getVehicleCountByStatus(VehicleStatus.INACTIVE) +
                           vehicleService.getVehicleCountByStatus(VehicleStatus.SUSPENDED) +
                           vehicleService.getVehicleCountByStatus(VehicleStatus.BLACKLISTED);
        
        long activeVehicles = vehicleService.getVehicleCountByStatus(VehicleStatus.ACTIVE);
        long inactiveVehicles = vehicleService.getVehicleCountByStatus(VehicleStatus.INACTIVE);
        long suspendedVehicles = vehicleService.getVehicleCountByStatus(VehicleStatus.SUSPENDED);
        long blacklistedVehicles = vehicleService.getVehicleCountByStatus(VehicleStatus.BLACKLISTED);
        
        long vehiclesWithDevices = vehicleService.getEligibleVehicles().size();
        long vehiclesWithoutDevices = vehicleService.getVehiclesWithoutDevices().size();
        long eligibleVehicles = vehicleService.getEligibleVehicles().size();
        
        // Vehicle type statistics
        Map<String, Long> vehiclesByType = new HashMap<>();
        for (VehicleType type : VehicleType.values()) {
            vehiclesByType.put(type.name(), vehicleService.getVehicleCountByType(type));
        }
        
        // Vehicle status statistics
        Map<String, Long> vehiclesByStatus = new HashMap<>();
        vehiclesByStatus.put("ACTIVE", activeVehicles);
        vehiclesByStatus.put("INACTIVE", inactiveVehicles);
        vehiclesByStatus.put("SUSPENDED", suspendedVehicles);
        vehiclesByStatus.put("BLACKLISTED", blacklistedVehicles);
        
        FleetSummaryResponse summary = FleetSummaryResponse.builder()
                .totalVehicles(totalVehicles)
                .activeVehicles(activeVehicles)
                .inactiveVehicles(inactiveVehicles)
                .suspendedVehicles(suspendedVehicles)
                .blacklistedVehicles(blacklistedVehicles)
                .vehiclesWithDevices(vehiclesWithDevices)
                .vehiclesWithoutDevices(vehiclesWithoutDevices)
                .eligibleVehicles(eligibleVehicles)
                .vehiclesByType(vehiclesByType)
                .vehiclesByStatus(vehiclesByStatus)
                .build();
        
        return ResponseEntity.ok(summary);
    }

    /**
     * Get vehicle count by status
     */
    @GetMapping("/count/status/{status}")
    @Operation(summary = "Get vehicle count by status", description = "Get the count of vehicles with a specific status")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle count retrieved successfully")
    })
    public ResponseEntity<Long> getVehicleCountByStatus(
            @Parameter(description = "Vehicle status") @PathVariable VehicleStatus status) {
        
        long count = vehicleService.getVehicleCountByStatus(status);
        return ResponseEntity.ok(count);
    }

    /**
     * Get vehicle count by type
     */
    @GetMapping("/count/type/{type}")
    @Operation(summary = "Get vehicle count by type", description = "Get the count of vehicles with a specific type")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicle count retrieved successfully")
    })
    public ResponseEntity<Long> getVehicleCountByType(
            @Parameter(description = "Vehicle type") @PathVariable VehicleType type) {
        
        long count = vehicleService.getVehicleCountByType(type);
        return ResponseEntity.ok(count);
    }

    /**
     * Bulk update vehicle status
     */
    @PostMapping("/bulk/status")
    @Operation(summary = "Bulk update vehicle status", description = "Update status for multiple vehicles at once")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Bulk update completed"),
        @ApiResponse(responseCode = "400", description = "Invalid request data")
    })
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<VehicleResponse>> bulkUpdateVehicleStatus(
            @Valid @RequestBody BulkVehicleStatusUpdateRequest request) {
        
        log.info("Bulk updating {} vehicles to status: {}", request.getVehicleIds().size(), request.getStatus());
        
        List<Vehicle> updatedVehicles = vehicleService.bulkUpdateVehicleStatus(
            request.getVehicleIds(), 
            request.getStatus(), 
            request.getReason()
        );
        
        List<VehicleResponse> responses = updatedVehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get vehicles for review (suspended or blacklisted)
     */
    @GetMapping("/review")
    @Operation(summary = "Get vehicles for review", description = "Retrieve vehicles that need administrative review")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Vehicles for review retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getVehiclesForReview() {
        
        List<Vehicle> vehicles = vehicleService.getVehiclesForReview();
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get recently updated vehicles
     */
    @GetMapping("/recent-updates")
    @Operation(summary = "Get recently updated vehicles", description = "Retrieve vehicles updated in the last N days")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Recently updated vehicles retrieved successfully")
    })
    public ResponseEntity<List<VehicleResponse>> getRecentlyUpdatedVehicles(
            @RequestParam(defaultValue = "7") int days) {
        
        List<Vehicle> vehicles = vehicleService.getRecentlyUpdatedVehicles(days);
        List<VehicleResponse> responses = vehicles.stream()
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        return ResponseEntity.ok(responses);
    }

    /**
     * Get fleet status for a specific owner
     */
    @GetMapping("/fleet/owner/{ownerId}")
    @Operation(summary = "Get fleet status by owner", description = "Retrieve fleet status and statistics for a specific owner")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Fleet status retrieved successfully")
    })
    public ResponseEntity<VehicleFleetStatusResponse> getFleetStatusByOwner(
            @Parameter(description = "Owner ID") @PathVariable String ownerId) {
        
        List<Vehicle> ownerVehicles = vehicleService.getVehiclesByOwner(ownerId);
        
        long totalVehicles = ownerVehicles.size();
        long activeVehicles = ownerVehicles.stream()
                .mapToLong(v -> v.getStatus() == VehicleStatus.ACTIVE ? 1 : 0)
                .sum();
        long inactiveVehicles = ownerVehicles.stream()
                .mapToLong(v -> v.getStatus() == VehicleStatus.INACTIVE ? 1 : 0)
                .sum();
        long suspendedVehicles = ownerVehicles.stream()
                .mapToLong(v -> v.getStatus() == VehicleStatus.SUSPENDED ? 1 : 0)
                .sum();
        long blacklistedVehicles = ownerVehicles.stream()
                .mapToLong(v -> v.getStatus() == VehicleStatus.BLACKLISTED ? 1 : 0)
                .sum();
        long vehiclesWithDevices = ownerVehicles.stream()
                .mapToLong(v -> v.hasRegisteredDevice() ? 1 : 0)
                .sum();
        long vehiclesWithoutDevices = totalVehicles - vehiclesWithDevices;
        
        // Get recently updated vehicles for this owner
        List<VehicleResponse> recentlyUpdated = vehicleService.getRecentlyUpdatedVehicles(7).stream()
                .filter(v -> v.getOwnerId().equals(ownerId))
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        // Get vehicles needing attention (inactive or without devices)
        List<VehicleResponse> needingAttention = ownerVehicles.stream()
                .filter(v -> v.getStatus() == VehicleStatus.INACTIVE || !v.hasRegisteredDevice())
                .map(this::mapToVehicleResponse)
                .collect(Collectors.toList());
        
        VehicleFleetStatusResponse fleetStatus = VehicleFleetStatusResponse.builder()
                .ownerId(ownerId)
                .totalVehicles(totalVehicles)
                .activeVehicles(activeVehicles)
                .inactiveVehicles(inactiveVehicles)
                .suspendedVehicles(suspendedVehicles)
                .blacklistedVehicles(blacklistedVehicles)
                .vehiclesWithDevices(vehiclesWithDevices)
                .vehiclesWithoutDevices(vehiclesWithoutDevices)
                .recentlyUpdatedVehicles(recentlyUpdated)
                .vehiclesNeedingAttention(needingAttention)
                .lastUpdated(LocalDateTime.now())
                .build();
        
        return ResponseEntity.ok(fleetStatus);
    }

    /**
     * Get vehicle statistics by type and status
     */
    @GetMapping("/statistics")
    @Operation(summary = "Get vehicle statistics", description = "Retrieve comprehensive vehicle statistics")
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Statistics retrieved successfully")
    })
    public ResponseEntity<Map<String, Object>> getVehicleStatistics() {
        
        Map<String, Object> statistics = new HashMap<>();
        
        // Overall counts
        statistics.put("totalVehicles", vehicleService.getTotalVehicleCount());
        statistics.put("eligibleVehicles", vehicleService.getEligibleVehicles().size());
        statistics.put("vehiclesWithDevices", vehicleService.getVehiclesWithDevices().size());
        statistics.put("vehiclesWithoutDevices", vehicleService.getVehiclesWithoutDevices().size());
        
        // Status breakdown
        Map<String, Long> statusBreakdown = new HashMap<>();
        for (VehicleStatus status : VehicleStatus.values()) {
            statusBreakdown.put(status.name(), vehicleService.getVehicleCountByStatus(status));
        }
        statistics.put("statusBreakdown", statusBreakdown);
        
        // Type breakdown
        Map<String, Long> typeBreakdown = new HashMap<>();
        for (VehicleType type : VehicleType.values()) {
            typeBreakdown.put(type.name(), vehicleService.getVehicleCountByType(type));
        }
        statistics.put("typeBreakdown", typeBreakdown);
        
        // Recent activity
        statistics.put("recentRegistrations", vehicleService.getRecentlyRegisteredVehicles().size());
        statistics.put("recentUpdates", vehicleService.getRecentlyUpdatedVehicles(7).size());
        statistics.put("vehiclesForReview", vehicleService.getVehiclesForReview().size());
        
        return ResponseEntity.ok(statistics);
    }

    /**
     * Map Vehicle entity to VehicleResponse DTO
     */
    private VehicleResponse mapToVehicleResponse(Vehicle vehicle) {
        return VehicleResponse.builder()
                .vehicleId(vehicle.getVehicleId())
                .registrationNumber(vehicle.getRegistrationNumber())
                .vehicleType(vehicle.getVehicleType())
                .ownerId(vehicle.getOwnerId())
                .deviceId(vehicle.getDeviceId())
                .deviceImei(vehicle.getDeviceImei())
                .status(vehicle.getStatus())
                .registeredAt(vehicle.getRegisteredAt())
                .updatedAt(vehicle.getUpdatedAt())
                .hasRegisteredDevice(vehicle.hasRegisteredDevice())
                .deviceInfo(vehicle.getDeviceInfo())
                .build();
    }
}
