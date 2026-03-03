package com.example.tollTool.service;

import com.example.tollTool.dto.event.LowBalanceEvent;
import com.example.tollTool.entity.User;
import com.example.tollTool.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Service for monitoring user account balances and triggering low balance alerts.
 * Runs periodic checks and publishes events when balances fall below threshold.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BalanceMonitoringService {

    private final UserRepository userRepository;
    private final RabbitTemplate rabbitTemplate;

    @Value("${toll.notifications.low-balance.threshold:100}")
    private BigDecimal lowBalanceThreshold;

    @Value("${toll.balance.monitoring.enabled:true}")
    private boolean balanceMonitoringEnabled;

    /**
     * Check for users with low balances and send notifications
     * Runs every 30 minutes
     */
    @Scheduled(fixedRate = 1800000) // 30 minutes
    public void checkLowBalances() {
        if (!balanceMonitoringEnabled) {
            log.debug("Balance monitoring is disabled");
            return;
        }

        log.info("Starting low balance check with threshold: ₹{}", lowBalanceThreshold);

        try {
            // Find users with balance below threshold
            List<User> lowBalanceUsers = userRepository.findUsersWithLowBalance(lowBalanceThreshold);
            
            log.info("Found {} users with low balance", lowBalanceUsers.size());

            for (User user : lowBalanceUsers) {
                // Check if we haven't sent a notification recently (within last 24 hours)
                if (shouldSendLowBalanceNotification(user)) {
                    publishLowBalanceEvent(user);
                }
            }

            log.info("Low balance check completed");

        } catch (Exception e) {
            log.error("Error during low balance check", e);
        }
    }

    /**
     * Check balance after a transaction and trigger notification if needed
     * @param userId the user ID
     * @param newBalance the new balance after transaction
     */
    public void checkBalanceAfterTransaction(String userId, BigDecimal newBalance) {
        if (!balanceMonitoringEnabled) {
            return;
        }

        log.debug("Checking balance after transaction: userId={}, newBalance={}", userId, newBalance);

        try {
            if (newBalance.compareTo(lowBalanceThreshold) < 0) {
                User user = userRepository.findById(userId).orElse(null);
                if (user != null && shouldSendLowBalanceNotification(user)) {
                    publishLowBalanceEvent(user);
                }
            }
        } catch (Exception e) {
            log.error("Error checking balance after transaction: userId={}", userId, e);
        }
    }

    /**
     * Publish low balance event to message queue
     * @param user the user with low balance
     */
    private void publishLowBalanceEvent(User user) {
        try {
            LowBalanceEvent event = LowBalanceEvent.builder()
                    .eventId(java.util.UUID.randomUUID().toString())
                    .timestamp(LocalDateTime.now())
                    .vehicleId(null) // Not applicable for balance events
                    .userId(user.getUserId())
                    .currentBalance(user.getAccountBalance())
                    .threshold(lowBalanceThreshold)
                    .userEmail(user.getEmail())
                    .userPhone(user.getPhoneNumber())
                    .phoneVerified(user.getPhoneVerified())
                    .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            // Update last notification timestamp
            user.setLastLowBalanceNotification(LocalDateTime.now());
            userRepository.save(user);

            log.info("Low balance event published: userId={}, balance={}", 
                    user.getUserId(), user.getAccountBalance());

        } catch (Exception e) {
            log.error("Failed to publish low balance event: userId={}", user.getUserId(), e);
        }
    }

    /**
     * Check if we should send a low balance notification
     * Prevents spam by limiting notifications to once per 24 hours
     * @param user the user to check
     * @return true if notification should be sent
     */
    private boolean shouldSendLowBalanceNotification(User user) {
        if (user.getLastLowBalanceNotification() == null) {
            return true;
        }

        // Don't send notification if we sent one in the last 24 hours
        LocalDateTime lastNotification = user.getLastLowBalanceNotification();
        LocalDateTime twentyFourHoursAgo = LocalDateTime.now().minusHours(24);
        
        return lastNotification.isBefore(twentyFourHoursAgo);
    }

    /**
     * Manually trigger low balance check for a specific user
     * @param userId the user ID to check
     */
    public void checkUserBalance(String userId) {
        log.info("Manual balance check requested for user: {}", userId);

        try {
            User user = userRepository.findById(userId).orElse(null);
            if (user == null) {
                log.warn("User not found for balance check: {}", userId);
                return;
            }

            if (user.getAccountBalance().compareTo(lowBalanceThreshold) < 0) {
                if (shouldSendLowBalanceNotification(user)) {
                    publishLowBalanceEvent(user);
                } else {
                    log.info("Low balance notification already sent recently for user: {}", userId);
                }
            } else {
                log.info("User balance is above threshold: userId={}, balance={}", 
                        userId, user.getAccountBalance());
            }

        } catch (Exception e) {
            log.error("Error during manual balance check: userId={}", userId, e);
        }
    }

    /**
     * Get current low balance threshold
     * @return the threshold amount
     */
    public BigDecimal getLowBalanceThreshold() {
        return lowBalanceThreshold;
    }

    /**
     * Update low balance threshold
     * @param newThreshold the new threshold amount
     */
    public void updateLowBalanceThreshold(BigDecimal newThreshold) {
        log.info("Updating low balance threshold from ₹{} to ₹{}", lowBalanceThreshold, newThreshold);
        this.lowBalanceThreshold = newThreshold;
    }
}