package com.example.tollTool.repository;

import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for User entity operations.
 * Provides data access methods for user management.
 */
@Repository
public interface UserRepository extends JpaRepository<User, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.userId = :userId")
    Optional<User> findByIdForUpdate(@Param("userId") String userId);

    /**
     * Find user by email address
     * @param email the email address
     * @return optional user
     */
    Optional<User> findByEmail(String email);

    /**
     * Find user by phone number
     * @param phoneNumber the phone number
     * @return optional user
     */
    Optional<User> findByPhoneNumber(String phoneNumber);

    /**
     * Find users by status
     * @param status the user status
     * @param pageable pagination information
     * @return page of users
     */
    Page<User> findByStatus(UserStatus status, Pageable pageable);

    /**
     * Find users with low balance
     * @param pageable pagination information
     * @return page of users with low balance
     */
    @Query("SELECT u FROM User u WHERE u.accountBalance < u.lowBalanceThreshold AND u.status = 'ACTIVE'")
    Page<User> findUsersWithLowBalance(Pageable pageable);

    /**
     * Find users with balance below a specific amount
     * @param amount the balance threshold
     * @param pageable pagination information
     * @return page of users
     */
    @Query("SELECT u FROM User u WHERE u.accountBalance < :amount AND u.status = 'ACTIVE'")
    Page<User> findByAccountBalanceLessThan(@Param("amount") BigDecimal amount, Pageable pageable);

    /**
     * Find users with balance above a specific amount
     * @param amount the balance threshold
     * @param pageable pagination information
     * @return page of users
     */
    @Query("SELECT u FROM User u WHERE u.accountBalance > :amount")
    Page<User> findByAccountBalanceGreaterThan(@Param("amount") BigDecimal amount, Pageable pageable);

    /**
     * Find users who haven't logged in since a specific date
     * @param date the cutoff date
     * @param pageable pagination information
     * @return page of inactive users
     */
    @Query("SELECT u FROM User u WHERE u.lastLoginAt < :date OR u.lastLoginAt IS NULL")
    Page<User> findInactiveUsersSince(@Param("date") LocalDateTime date, Pageable pageable);

    /**
     * Find users by name (first name or last name contains the search term)
     * @param searchTerm the search term
     * @param pageable pagination information
     * @return page of users
     */
    @Query("SELECT u FROM User u WHERE LOWER(u.firstName) LIKE LOWER(CONCAT('%', :searchTerm, '%')) " +
           "OR LOWER(u.lastName) LIKE LOWER(CONCAT('%', :searchTerm, '%'))")
    Page<User> findByNameContaining(@Param("searchTerm") String searchTerm, Pageable pageable);

    /**
     * Find users by city
     * @param city the city name
     * @param pageable pagination information
     * @return page of users
     */
    Page<User> findByCity(String city, Pageable pageable);

    /**
     * Find users by state
     * @param state the state name
     * @param pageable pagination information
     * @return page of users
     */
    Page<User> findByState(String state, Pageable pageable);

    /**
     * Find verified users
     * @param pageable pagination information
     * @return page of verified users
     */
    @Query("SELECT u FROM User u WHERE u.emailVerified = true AND u.phoneVerified = true")
    Page<User> findVerifiedUsers(Pageable pageable);

    /**
     * Find unverified users
     * @param pageable pagination information
     * @return page of unverified users
     */
    @Query("SELECT u FROM User u WHERE u.emailVerified = false OR u.phoneVerified = false")
    Page<User> findUnverifiedUsers(Pageable pageable);

    /**
     * Count users by status
     * @param status the user status
     * @return count of users
     */
    long countByStatus(UserStatus status);

    /**
     * Count users with low balance
     * @return count of users with low balance
     */
    @Query("SELECT COUNT(u) FROM User u WHERE u.accountBalance < u.lowBalanceThreshold AND u.status = 'ACTIVE'")
    long countUsersWithLowBalance();

    /**
     * Get total account balance across all active users
     * @return sum of all account balances
     */
    @Query("SELECT COALESCE(SUM(u.accountBalance), 0) FROM User u WHERE u.status = 'ACTIVE'")
    BigDecimal getTotalAccountBalance();

    /**
     * Get average account balance for active users
     * @return average account balance
     */
    @Query("SELECT COALESCE(AVG(u.accountBalance), 0) FROM User u WHERE u.status = 'ACTIVE'")
    BigDecimal getAverageAccountBalance();

    /**
     * Find users created within a date range
     * @param startDate the start date
     * @param endDate the end date
     * @param pageable pagination information
     * @return page of users
     */
    @Query("SELECT u FROM User u WHERE u.createdAt BETWEEN :startDate AND :endDate")
    Page<User> findByCreatedAtBetween(@Param("startDate") LocalDateTime startDate, 
                                     @Param("endDate") LocalDateTime endDate, 
                                     Pageable pageable);

    /**
     * Check if email exists
     * @param email the email address
     * @return true if email exists
     */
    boolean existsByEmail(String email);

    /**
     * Check if phone number exists
     * @param phoneNumber the phone number
     * @return true if phone number exists
     */
    boolean existsByPhoneNumber(String phoneNumber);

    /**
     * Find users who need balance top-up notifications
     * @return list of users with low balance who are active
     */
    @Query("SELECT u FROM User u WHERE u.accountBalance < u.lowBalanceThreshold " +
           "AND u.status = 'ACTIVE' AND u.emailVerified = true")
    List<User> findUsersNeedingBalanceNotification();

    /**
     * Update user's last login timestamp
     * @param userId the user ID
     * @param loginTime the login timestamp
     */
    @Query("UPDATE User u SET u.lastLoginAt = :loginTime WHERE u.userId = :userId")
    void updateLastLogin(@Param("userId") String userId, @Param("loginTime") LocalDateTime loginTime);

    /**
     * Find users with balance below threshold (for monitoring service)
     * @param threshold the balance threshold
     * @return list of users with low balance
     */
    @Query("SELECT u FROM User u WHERE u.accountBalance < :threshold AND u.status = 'ACTIVE'")
    List<User> findUsersWithLowBalance(@Param("threshold") BigDecimal threshold);

    /**
     * Find user by vehicle ID
     * @param vehicleId the vehicle ID
     * @return optional user who owns the vehicle
     */
    @Query("SELECT u FROM User u JOIN Vehicle v ON u.userId = v.ownerId WHERE v.vehicleId = :vehicleId")
    Optional<User> findByVehicleId(@Param("vehicleId") String vehicleId);
}
