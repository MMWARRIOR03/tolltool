package com.example.tollTool.service;

import com.example.tollTool.dto.*;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service class for user account and trip management operations.
 * Handles user registration, account management, and trip history.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final TopUpRecordRepository topUpRecordRepository;
    private final VehicleRepository vehicleRepository;
    private final TollTransactionRepository tollTransactionRepository;
    private final RouteSegmentRepository routeSegmentRepository;
    private final PaymentService paymentService;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;

    /**
     * Register a new user account
     */
    @Transactional
    public UserAccountResponse registerUser(UserRegistrationRequest request) {
        log.info("Registering new user with email: {}", request.getEmail());

        // Check if email or phone already exists
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already registered");
        }
        if (userRepository.existsByPhoneNumber(request.getPhoneNumber())) {
            throw new IllegalArgumentException("Phone number already registered");
        }

        // Generate user ID
        String userId = "USER_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();

        // Create user entity
        User user = User.builder()
                .userId(userId)
                .email(request.getEmail())
                .phoneNumber(request.getPhoneNumber())
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .accountBalance(request.getInitialBalance() != null ? request.getInitialBalance() : BigDecimal.ZERO)
                .lowBalanceThreshold(request.getLowBalanceThreshold() != null ? request.getLowBalanceThreshold() : BigDecimal.valueOf(100.0))
                .address(request.getAddress())
                .city(request.getCity())
                .state(request.getState())
                .pincode(request.getPincode())
                .status(UserStatus.ACTIVE)
                .emailVerified(false)
                .phoneVerified(false)
                .build();

        user = userRepository.save(user);
        log.info("User registered successfully with ID: {}", userId);

        // Send welcome notification
        try {
            notificationService.sendWelcomeNotification(user);
        } catch (Exception e) {
            log.warn("Failed to send welcome notification to user {}: {}", userId, e.getMessage());
        }

        return mapToUserAccountResponse(user);
    }

    /**
     * Get user account information
     */
    public UserAccountResponse getUserAccount(String userId) {
        log.debug("Retrieving account information for user: {}", userId);
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        return mapToUserAccountResponse(user);
    }

    /**
     * Update user account information
     */
    @Transactional
    public UserAccountResponse updateUserAccount(String userId, UserRegistrationRequest request) {
        log.info("Updating account information for user: {}", userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        // Update fields
        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName());
        }
        if (request.getAddress() != null) {
            user.setAddress(request.getAddress());
        }
        if (request.getCity() != null) {
            user.setCity(request.getCity());
        }
        if (request.getState() != null) {
            user.setState(request.getState());
        }
        if (request.getPincode() != null) {
            user.setPincode(request.getPincode());
        }
        if (request.getLowBalanceThreshold() != null) {
            user.setLowBalanceThreshold(request.getLowBalanceThreshold());
        }

        user = userRepository.save(user);
        log.info("User account updated successfully: {}", userId);

        return mapToUserAccountResponse(user);
    }

    /**
     * Get current trip status for a user's vehicle
     */
    public CurrentTripStatusResponse getCurrentTripStatus(String userId, String vehicleId) {
        log.debug("Getting current trip status for user: {}, vehicle: {}", userId, vehicleId);

        // Verify vehicle belongs to user
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new IllegalArgumentException("Vehicle not found: " + vehicleId));

        if (!vehicle.getOwnerId().equals(userId)) {
            throw new IllegalArgumentException("Vehicle does not belong to user");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        // Find active route segment
        Optional<RouteSegment> activeSegment = routeSegmentRepository
                .findActiveSegmentByVehicleId(vehicleId);

        if (activeSegment.isEmpty()) {
            return CurrentTripStatusResponse.noActiveTrip(vehicleId, vehicle.getRegistrationNumber(), 
                    user.getAccountBalance());
        }

        RouteSegment segment = activeSegment.get();
        
        // Calculate trip metrics
        Duration tripDuration = segment.getJourneyDuration();
        long durationMinutes = tripDuration != null ? tripDuration.toMinutes() : 0;

        // Estimate toll amount (simplified calculation)
        BigDecimal estimatedToll = estimateTollAmount(segment);

        return CurrentTripStatusResponse.builder()
                .vehicleId(vehicleId)
                .registrationNumber(vehicle.getRegistrationNumber())
                .segmentId(segment.getSegmentId().toString())
                .tollZoneId(segment.getTollZoneId().toString())
                .tollZoneName(segment.getTollZone() != null ? segment.getTollZone().getZoneName() : "Unknown")
                .hasActiveTrip(true)
                .tripStatus(segment.getStatus())
                .tripStatusDisplayName(segment.getStatus().getDisplayName())
                .entryLatitude(segment.getEntryPoint() != null ? segment.getEntryPoint().getY() : null)
                .entryLongitude(segment.getEntryPoint() != null ? segment.getEntryPoint().getX() : null)
                .entryCoordinatesString(segment.getEntryCoordinatesString())
                .entryTime(segment.getEntryTime())
                .currentDistanceKm(segment.getDistanceKm())
                .formattedDistance(segment.getDistanceKm() != null ? 
                        String.format("%.2f km", segment.getDistanceKm().doubleValue()) : "N/A")
                .tripDurationMinutes(durationMinutes)
                .formattedDuration(formatDuration(durationMinutes))
                .averageSpeed(segment.getAverageSpeed())
                .maxSpeed(segment.getMaxSpeed())
                .estimatedTollAmount(estimatedToll)
                .formattedEstimatedToll(String.format("₹%.2f", estimatedToll.doubleValue()))
                .dataQualityScore(segment.getDataQualityScore())
                .gpsPointsCount(segment.getGpsPointsCount())
                .hasFraudIndicators(segment.hasFraudIndicators())
                .fraudFlags(segment.getFraudFlags())
                .accountBalance(user.getAccountBalance())
                .formattedAccountBalance(user.getFormattedBalance())
                .hasSufficientBalance(user.hasSufficientBalance(estimatedToll))
                .hasLowBalance(user.hasLowBalance())
                .lastUpdated(LocalDateTime.now())
                .build();
    }

    /**
     * Get trip history for a user
     */
    @Transactional(readOnly = true)
    public TripHistoryResponse getTripHistory(String userId, TripHistoryRequest request) {
        log.debug("Getting trip history for user: {} with filters: {}", userId, request);

        // Set default date range if not provided
        request.setDefaultDateRange();

        // Create pageable
        String sortField = switch (request.getValidSortBy()) {
            case "entryTime" -> "routeSegment.entryTime";
            case "exitTime" -> "routeSegment.exitTime";
            default -> request.getValidSortBy();
        };
        Sort sort = Sort.by(
                "desc".equalsIgnoreCase(request.getSortDirection()) ? 
                        Sort.Direction.DESC : Sort.Direction.ASC,
                sortField
        );
        Pageable pageable = PageRequest.of(request.getPage(), request.getSize(), sort);

        // Get user's vehicles
        List<String> userVehicleIds = vehicleRepository.findByOwnerId(userId)
                .stream()
                .map(Vehicle::getVehicleId)
                .collect(Collectors.toList());

        if (userVehicleIds.isEmpty()) {
            return TripHistoryResponse.builder()
                    .currentPage(0)
                    .totalPages(0)
                    .totalElements(0L)
                    .pageSize(request.getSize())
                    .hasNext(false)
                    .hasPrevious(false)
                    .trips(List.of())
                    .summary(createEmptySummary())
                    .build();
        }

        // Filter by specific vehicle if requested
        if (request.getVehicleId() != null) {
            if (!userVehicleIds.contains(request.getVehicleId())) {
                throw new IllegalArgumentException("Vehicle does not belong to user");
            }
            userVehicleIds = List.of(request.getVehicleId());
        }

        // Get transactions with filters
        List<String> selectedVehicleIds = userVehicleIds;
        UUID zoneId = request.getTollZoneId() == null ? null : UUID.fromString(request.getTollZoneId());
        Page<TollTransaction> transactionPage = tollTransactionRepository.findAll((root, query, cb) -> {
            var filters = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            filters.add(root.get("vehicleId").in(selectedVehicleIds));
            filters.add(cb.greaterThanOrEqualTo(root.get("transactionTime"), request.getStartDate()));
            filters.add(cb.lessThanOrEqualTo(root.get("transactionTime"), request.getEndDate()));
            if (request.getMinDistance() != null) filters.add(cb.greaterThanOrEqualTo(root.get("distanceKm"), request.getMinDistance()));
            if (request.getMaxDistance() != null) filters.add(cb.lessThanOrEqualTo(root.get("distanceKm"), request.getMaxDistance()));
            if (request.getMinAmount() != null) filters.add(cb.greaterThanOrEqualTo(root.get("totalAmount"), request.getMinAmount()));
            if (request.getMaxAmount() != null) filters.add(cb.lessThanOrEqualTo(root.get("totalAmount"), request.getMaxAmount()));
            if (zoneId != null) filters.add(cb.equal(root.get("tollZoneId"), zoneId));
            if (!Boolean.TRUE.equals(request.getIncludeDisputed())) filters.add(cb.isFalse(root.get("isDisputed")));
            if (!Boolean.TRUE.equals(request.getIncludeRefunded())) filters.add(cb.notEqual(root.get("paymentStatus"), PaymentStatus.REFUNDED));
            if (!Boolean.TRUE.equals(request.getIncludeFailed())) filters.add(cb.notEqual(root.get("paymentStatus"), PaymentStatus.FAILED));
            return cb.and(filters.toArray(jakarta.persistence.criteria.Predicate[]::new));
        }, pageable);

        // Map to response DTOs
        List<TripHistoryResponse.TripHistoryItem> tripItems = transactionPage.getContent()
                .stream()
                .map(this::mapToTripHistoryItem)
                .collect(Collectors.toList());

        // Calculate summary statistics
        TripHistoryResponse.TripSummaryStats summary = calculateTripSummary(userVehicleIds, 
                request.getStartDate(), request.getEndDate());

        return TripHistoryResponse.builder()
                .currentPage(transactionPage.getNumber())
                .totalPages(transactionPage.getTotalPages())
                .totalElements(transactionPage.getTotalElements())
                .pageSize(transactionPage.getSize())
                .hasNext(transactionPage.hasNext())
                .hasPrevious(transactionPage.hasPrevious())
                .trips(tripItems)
                .summary(summary)
                .build();
    }

    /**
     * Top up user account balance
     */
    @Transactional
    public AccountBalanceTopUpResponse topUpBalance(String userId, AccountBalanceTopUpRequest request) {
        log.info("Processing balance top-up for user: {}, amount: {}", userId, request.getAmount());

        if (request.getIdempotencyKey() == null || !request.getIdempotencyKey().matches("[A-Za-z0-9._:-]{1,128}")
                || request.getAmount() == null || request.getAmount().scale() > 2 || request.getPaymentMethod() == null) {
            throw new IllegalArgumentException("A valid idempotency key, amount and payment method are required");
        }

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        if (!user.isActive()) {
            throw new IllegalArgumentException("User account is not active");
        }

        var existing = topUpRecordRepository.findByUserIdAndIdempotencyKey(userId, request.getIdempotencyKey());
        if (existing.isPresent()) {
            var record = existing.get();
            if (record.getAmount().compareTo(request.getAmount()) != 0 || record.getPaymentMethod() != request.getPaymentMethod()) {
                throw new IllegalArgumentException("Idempotency key was already used with a different amount or payment method");
            }
            return topUpResponse(record);
        }

        // Validate payment method specific fields
        if (!request.isValidForPaymentMethod()) {
            throw new IllegalArgumentException("Invalid payment details for selected payment method");
        }

        if (user.getAccountBalance().add(request.getAmount()).compareTo(new BigDecimal("100000.00")) > 0) {
            throw new IllegalArgumentException("Top-up would exceed the maximum account balance");
        }

        BigDecimal previousBalance = user.getAccountBalance();
        UUID transactionUuid = UUID.randomUUID();
        String transactionId = "TOPUP_" + transactionUuid.toString().replace("-", "").toUpperCase();

        {
            // The account lock serializes same-user keys and balance updates.
            PaymentResult paymentResult = paymentService.processTopUpPayment(user, request, transactionUuid, transactionId);

            TopUpRecord record = TopUpRecord.builder().id(transactionUuid).transactionId(transactionId)
                    .userId(userId).idempotencyKey(request.getIdempotencyKey()).amount(request.getAmount())
                    .paymentMethod(request.getPaymentMethod()).successful(paymentResult.isSuccessful())
                    .paymentReference(paymentResult.getPaymentReference()).gatewayTransactionId(paymentResult.getGatewayTransactionId())
                    .failureReason(paymentResult.getFailureReason()).canRetry(paymentResult.canRetry())
                    .createdAt(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS)).build();

            if (paymentResult.isSuccessful()) {
                // Update user balance
                user.addBalance(request.getAmount());
                userRepository.save(user);
                record.setPreviousBalance(previousBalance);
                record.setNewBalance(user.getAccountBalance());
                topUpRecordRepository.save(record);

                log.info("Balance top-up successful for user: {}, new balance: {}", userId, user.getAccountBalance());

                // Send notification
                try {
                    notificationService.sendBalanceTopUpNotification(user, request.getAmount(), 
                            previousBalance, user.getAccountBalance());
                } catch (Exception e) {
                    log.warn("Failed to send top-up notification to user {}: {}", userId, e.getMessage());
                }

                return topUpResponse(record);
            } else {
                log.warn("Balance top-up failed for user: {}, reason: {}", userId, paymentResult.getFailureReason());
                
                topUpRecordRepository.save(record);
                return topUpResponse(record);
            }
        }
    }

    private AccountBalanceTopUpResponse topUpResponse(TopUpRecord record) {
        AccountBalanceTopUpResponse response = record.isSuccessful()
                ? AccountBalanceTopUpResponse.success(record.getTransactionId(), record.getUserId(), record.getAmount(),
                    record.getPaymentMethod(), record.getPreviousBalance(), record.getNewBalance(),
                    record.getPaymentReference(), record.getGatewayTransactionId())
                : AccountBalanceTopUpResponse.failure(record.getTransactionId(), record.getUserId(), record.getAmount(),
                    record.getPaymentMethod(), record.getFailureReason(), record.isCanRetry());
        response.setTransactionTime(record.getCreatedAt());
        if (record.isSuccessful()) response.setProcessedAt(record.getCreatedAt());
        return response;
    }

    /**
     * Get account balance
     */
    public BigDecimal getAccountBalance(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        return user.getAccountBalance();
    }

    /**
     * Check if user has low balance
     */
    public boolean hasLowBalance(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        return user.hasLowBalance();
    }

    // Private helper methods

    private UserAccountResponse mapToUserAccountResponse(User user) {
        // Count user's vehicles
        List<Vehicle> vehicles = vehicleRepository.findByOwnerId(user.getUserId());
        int totalVehicles = vehicles.size();
        int activeVehicles = (int) vehicles.stream().filter(Vehicle::isActive).count();

        return UserAccountResponse.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .maskedEmail(user.getMaskedEmail())
                .phoneNumber(user.getPhoneNumber())
                .maskedPhoneNumber(user.getMaskedPhoneNumber())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .fullName(user.getFullName())
                .accountBalance(user.getAccountBalance())
                .formattedBalance(user.getFormattedBalance())
                .lowBalanceThreshold(user.getLowBalanceThreshold())
                .status(user.getStatus())
                .statusDisplayName(user.getStatusDisplayName())
                .emailVerified(user.getEmailVerified())
                .phoneVerified(user.getPhoneVerified())
                .fullyVerified(user.isFullyVerified())
                .hasLowBalance(user.hasLowBalance())
                .canMakePayments(user.canMakePayments())
                .profileImageUrl(user.getProfileImageUrl())
                .address(user.getAddress())
                .city(user.getCity())
                .state(user.getState())
                .pincode(user.getPincode())
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .totalVehicles(totalVehicles)
                .activeVehicles(activeVehicles)
                .build();
    }

    private BigDecimal estimateTollAmount(RouteSegment segment) {
        // Simplified toll estimation - in real implementation, this would use
        // the toll calculation service with current pricing rules
        if (segment.getDistanceKm() == null) {
            return BigDecimal.ZERO;
        }
        
        // Base rate of ₹2 per km (this should come from pricing rules)
        BigDecimal baseRate = BigDecimal.valueOf(2.0);
        return segment.getDistanceKm().multiply(baseRate);
    }

    private String formatDuration(long minutes) {
        if (minutes <= 0) {
            return "0m";
        }
        
        long hours = minutes / 60;
        long remainingMinutes = minutes % 60;
        
        if (hours > 0) {
            return String.format("%dh %dm", hours, remainingMinutes);
        } else {
            return String.format("%dm", remainingMinutes);
        }
    }

    private TripHistoryResponse.TripHistoryItem mapToTripHistoryItem(TollTransaction transaction) {
        RouteSegment segment = transaction.getRouteSegment();
        Vehicle vehicle = transaction.getVehicle();
        
        Long durationMinutes = null;
        if (segment != null && segment.getJourneyDuration() != null) {
            durationMinutes = segment.getJourneyDuration().toMinutes();
        }

        return TripHistoryResponse.TripHistoryItem.builder()
                .transactionId(transaction.getTransactionId().toString())
                .segmentId(transaction.getRouteSegmentId().toString())
                .vehicleId(transaction.getVehicleId())
                .registrationNumber(vehicle != null ? vehicle.getRegistrationNumber() : "Unknown")
                .tollZoneId(transaction.getTollZoneId().toString())
                .tollZoneName(transaction.getTollZone() != null ? transaction.getTollZone().getZoneName() : "Unknown")
                .entryTime(segment != null ? segment.getEntryTime() : null)
                .exitTime(segment != null ? segment.getExitTime() : null)
                .durationMinutes(durationMinutes)
                .formattedDuration(durationMinutes != null ? formatDuration(durationMinutes) : "N/A")
                .distanceKm(transaction.getDistanceKm())
                .formattedDistance(String.format("%.2f km", transaction.getDistanceKm().doubleValue()))
                .entryLatitude(segment != null && segment.getEntryPoint() != null ? segment.getEntryPoint().getY() : null)
                .entryLongitude(segment != null && segment.getEntryPoint() != null ? segment.getEntryPoint().getX() : null)
                .exitLatitude(segment != null && segment.getExitPoint() != null ? segment.getExitPoint().getY() : null)
                .exitLongitude(segment != null && segment.getExitPoint() != null ? segment.getExitPoint().getX() : null)
                .entryCoordinatesString(segment != null ? segment.getEntryCoordinatesString() : "N/A")
                .exitCoordinatesString(segment != null ? segment.getExitCoordinatesString() : "N/A")
                .averageSpeed(segment != null ? segment.getAverageSpeed() : null)
                .maxSpeed(segment != null ? segment.getMaxSpeed() : null)
                .baseAmount(transaction.getBaseAmount())
                .dynamicMultiplier(transaction.getDynamicMultiplier())
                .totalAmount(transaction.getTotalAmount())
                .formattedAmount(String.format("₹%.2f", transaction.getTotalAmount().doubleValue()))
                .ratePerKm(transaction.getRatePerKm())
                .paymentStatus(transaction.getPaymentStatus())
                .paymentStatusDisplayName(transaction.getPaymentStatus().getDisplayName())
                .paymentMethod(transaction.getPaymentMethod() != null ? transaction.getPaymentMethod().getDisplayName() : null)
                .paymentReference(transaction.getPaymentReference())
                .paymentProcessedAt(transaction.getPaymentProcessedAt())
                .tripStatus(segment != null ? segment.getStatus() : null)
                .tripStatusDisplayName(segment != null ? segment.getStatus().getDisplayName() : "Unknown")
                .dataQualityScore(segment != null ? segment.getDataQualityScore() : null)
                .gpsPointsCount(segment != null ? segment.getGpsPointsCount() : null)
                .hasFraudIndicators(segment != null ? segment.hasFraudIndicators() : false)
                .fraudFlags(segment != null ? segment.getFraudFlags() : null)
                .isDisputed(transaction.getIsDisputed())
                .disputeReason(transaction.getDisputeReason())
                .pricingContext(transaction.getPricingContext())
                .isDiscounted(transaction.isDiscounted())
                .isSurgePrice(transaction.isSurgePrice())
                .surchargeAmount(transaction.getSurchargeAmount())
                .percentageChange(transaction.getPercentageChange())
                .notes(transaction.getNotes())
                .createdAt(transaction.getCreatedAt())
                .build();
    }

    private TripHistoryResponse.TripSummaryStats calculateTripSummary(List<String> vehicleIds, 
                                                                     LocalDateTime startDate, 
                                                                     LocalDateTime endDate) {
        // Get summary statistics from repository
        List<TollTransaction> allTransactions = tollTransactionRepository
                .findByVehicleIdInAndTransactionTimeBetween(vehicleIds, startDate, endDate);

        if (allTransactions.isEmpty()) {
            return createEmptySummary();
        }

        int totalTrips = allTransactions.size();
        int successfulTrips = (int) allTransactions.stream().filter(TollTransaction::isPaymentSuccessful).count();
        int failedTrips = (int) allTransactions.stream().filter(TollTransaction::isPaymentFailed).count();
        int disputedTrips = (int) allTransactions.stream().filter(t -> t.getIsDisputed()).count();

        BigDecimal totalDistance = allTransactions.stream()
                .map(TollTransaction::getDistanceKm)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalAmount = allTransactions.stream()
                .filter(TollTransaction::isPaymentSuccessful)
                .map(TollTransaction::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal averageAmount = totalTrips > 0 ? 
                totalAmount.divide(BigDecimal.valueOf(totalTrips), 2, BigDecimal.ROUND_HALF_UP) : BigDecimal.ZERO;

        BigDecimal averageRate = totalDistance.compareTo(BigDecimal.ZERO) > 0 ?
                totalAmount.divide(totalDistance, 2, BigDecimal.ROUND_HALF_UP) : BigDecimal.ZERO;

        BigDecimal totalSavings = allTransactions.stream()
                .filter(TollTransaction::isDiscounted)
                .map(t -> t.getBaseAmount().subtract(t.getTotalAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalSurcharges = allTransactions.stream()
                .filter(TollTransaction::isSurgePrice)
                .map(t -> t.getTotalAmount().subtract(t.getBaseAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int discountedTrips = (int) allTransactions.stream().filter(TollTransaction::isDiscounted).count();
        int surgeTrips = (int) allTransactions.stream().filter(TollTransaction::isSurgePrice).count();

        return TripHistoryResponse.TripSummaryStats.builder()
                .totalTrips(totalTrips)
                .successfulTrips(successfulTrips)
                .failedTrips(failedTrips)
                .disputedTrips(disputedTrips)
                .totalDistanceKm(totalDistance)
                .formattedTotalDistance(String.format("%.2f km", totalDistance.doubleValue()))
                .totalAmountPaid(totalAmount)
                .formattedTotalAmount(String.format("₹%.2f", totalAmount.doubleValue()))
                .averageAmountPerTrip(averageAmount)
                .averageRatePerKm(averageRate)
                .totalSavings(totalSavings)
                .totalSurcharges(totalSurcharges)
                .formattedSavings(String.format("₹%.2f", totalSavings.doubleValue()))
                .formattedSurcharges(String.format("₹%.2f", totalSurcharges.doubleValue()))
                .discountedTrips(discountedTrips)
                .surgeTrips(surgeTrips)
                .build();
    }

    private TripHistoryResponse.TripSummaryStats createEmptySummary() {
        return TripHistoryResponse.TripSummaryStats.builder()
                .totalTrips(0)
                .successfulTrips(0)
                .failedTrips(0)
                .disputedTrips(0)
                .totalDistanceKm(BigDecimal.ZERO)
                .formattedTotalDistance("0.00 km")
                .totalAmountPaid(BigDecimal.ZERO)
                .formattedTotalAmount("₹0.00")
                .averageAmountPerTrip(BigDecimal.ZERO)
                .averageRatePerKm(BigDecimal.ZERO)
                .totalSavings(BigDecimal.ZERO)
                .totalSurcharges(BigDecimal.ZERO)
                .formattedSavings("₹0.00")
                .formattedSurcharges("₹0.00")
                .discountedTrips(0)
                .surgeTrips(0)
                .build();
    }

    /**
     * Register FCM token for push notifications
     */
    @Transactional
    public void registerFCMToken(String userId, String fcmToken) {
        log.info("Registering FCM token for user: {}", userId);

        if (fcmToken == null || fcmToken.trim().isEmpty()) {
            throw new IllegalArgumentException("FCM token cannot be empty");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        // Register token with notification service
        notificationService.registerFCMToken(userId, fcmToken);

        log.info("FCM token registered successfully for user: {}", userId);
    }

    /**
     * Unregister FCM token
     */
    @Transactional
    public void unregisterFCMToken(String userId) {
        log.info("Unregistering FCM token for user: {}", userId);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        // Unregister token with notification service
        notificationService.unregisterFCMToken(userId);

        log.info("FCM token unregistered successfully for user: {}", userId);
    }
}
