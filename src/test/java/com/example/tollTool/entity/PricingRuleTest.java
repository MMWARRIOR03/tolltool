package com.example.tollTool.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for PricingRule entity.
 * Tests entity behavior, validation, and business logic methods.
 */
class PricingRuleTest {

    private PricingRule pricingRule;
    private UUID ruleId;
    private UUID tollZoneId;

    @BeforeEach
    void setUp() {
        ruleId = UUID.randomUUID();
        tollZoneId = UUID.randomUUID();
        
        Set<DayOfWeek> weekdays = new HashSet<>();
        weekdays.add(DayOfWeek.MONDAY);
        weekdays.add(DayOfWeek.TUESDAY);
        weekdays.add(DayOfWeek.WEDNESDAY);
        weekdays.add(DayOfWeek.THURSDAY);
        weekdays.add(DayOfWeek.FRIDAY);
        
        Set<VehicleType> vehicleTypes = new HashSet<>();
        vehicleTypes.add(VehicleType.CAR);
        vehicleTypes.add(VehicleType.BUS);
        
        pricingRule = PricingRule.builder()
                .ruleId(ruleId)
                .ruleName("Peak Hour Surge")
                .ruleCode("PEAK_SURGE")
                .description("Increase rates during peak hours")
                .tollZoneId(tollZoneId)
                .pricingType(PricingType.TIME_BASED)
                .multiplier(BigDecimal.valueOf(1.5))
                .startTime(LocalTime.of(7, 0))
                .endTime(LocalTime.of(9, 0))
                .applicableDays(weekdays)
                .effectiveFrom(LocalDateTime.now().minusDays(1))
                .effectiveTo(LocalDateTime.now().plusDays(30))
                .priority(80)
                .isActive(true)
                .applicableVehicleTypes(vehicleTypes)
                .usageCount(0L)
                .totalRevenueImpact(BigDecimal.ZERO)
                .build();
    }

    @Test
    @DisplayName("Should create pricing rule with valid data")
    void shouldCreatePricingRuleWithValidData() {
        assertNotNull(pricingRule);
        assertEquals(ruleId, pricingRule.getRuleId());
        assertEquals("Peak Hour Surge", pricingRule.getRuleName());
        assertEquals("PEAK_SURGE", pricingRule.getRuleCode());
        assertEquals("Increase rates during peak hours", pricingRule.getDescription());
        assertEquals(tollZoneId, pricingRule.getTollZoneId());
        assertEquals(PricingType.TIME_BASED, pricingRule.getPricingType());
        assertEquals(BigDecimal.valueOf(1.5), pricingRule.getMultiplier());
        assertEquals(LocalTime.of(7, 0), pricingRule.getStartTime());
        assertEquals(LocalTime.of(9, 0), pricingRule.getEndTime());
        assertEquals(80, pricingRule.getPriority());
        assertTrue(pricingRule.getIsActive());
        assertEquals(5, pricingRule.getApplicableDays().size());
        assertEquals(2, pricingRule.getApplicableVehicleTypes().size());
    }

    @Test
    @DisplayName("Should check if rule is currently effective")
    void shouldCheckIfRuleIsCurrentlyEffective() {
        // Test active rule within effective period
        assertTrue(pricingRule.isCurrentlyEffective());
        
        // Test inactive rule
        pricingRule.setIsActive(false);
        assertFalse(pricingRule.isCurrentlyEffective());
        
        // Test rule before effective period
        pricingRule.setIsActive(true);
        pricingRule.setEffectiveFrom(LocalDateTime.now().plusDays(1));
        assertFalse(pricingRule.isCurrentlyEffective());
        
        // Test rule after effective period
        pricingRule.setEffectiveFrom(LocalDateTime.now().minusDays(10));
        pricingRule.setEffectiveTo(LocalDateTime.now().minusDays(1));
        assertFalse(pricingRule.isCurrentlyEffective());
    }

    @Test
    @DisplayName("Should check if rule applies to current time")
    void shouldCheckIfRuleAppliesToCurrentTime() {
        // Mock current time to be within the rule's time range on a weekday
        // This test assumes the test is run during a weekday between 7-9 AM
        // In a real scenario, you might want to use a time mocking library
        
        // Test with rule that has no time restrictions
        pricingRule.setStartTime(null);
        pricingRule.setEndTime(null);
        pricingRule.getApplicableDays().clear(); // No day restrictions
        
        assertTrue(pricingRule.appliesToCurrentTime());
    }

    @Test
    @DisplayName("Should check if rule applies to vehicle type")
    void shouldCheckIfRuleAppliesToVehicleType() {
        // Test with vehicle type in the applicable list
        assertTrue(pricingRule.appliesToVehicleType(VehicleType.CAR));
        assertTrue(pricingRule.appliesToVehicleType(VehicleType.BUS));
        
        // Test with vehicle type not in the applicable list
        assertFalse(pricingRule.appliesToVehicleType(VehicleType.TRUCK));
        
        // Test with empty applicable vehicle types (should apply to all)
        pricingRule.getApplicableVehicleTypes().clear();
        assertTrue(pricingRule.appliesToVehicleType(VehicleType.TRUCK));
    }

    @Test
    @DisplayName("Should check if rule applies to traffic density")
    void shouldCheckIfRuleAppliesToTrafficDensity() {
        // Test with no traffic density restrictions
        assertTrue(pricingRule.appliesToTrafficDensity(50));
        
        // Test with traffic density restrictions
        pricingRule.setMinTrafficDensity(30);
        pricingRule.setMaxTrafficDensity(80);
        
        assertTrue(pricingRule.appliesToTrafficDensity(50)); // Within range
        assertFalse(pricingRule.appliesToTrafficDensity(20)); // Below minimum
        assertFalse(pricingRule.appliesToTrafficDensity(90)); // Above maximum
        assertTrue(pricingRule.appliesToTrafficDensity(30)); // At minimum
        assertTrue(pricingRule.appliesToTrafficDensity(80)); // At maximum
    }

    @Test
    @DisplayName("Should check if rule applies to weather conditions")
    void shouldCheckIfRuleAppliesToWeather() {
        // Test with no weather restrictions
        assertTrue(pricingRule.appliesToWeather("sunny"));
        
        // Test with weather restrictions
        pricingRule.setWeatherConditions("rain,storm,fog");
        
        assertTrue(pricingRule.appliesToWeather("rain"));
        assertTrue(pricingRule.appliesToWeather("heavy rain"));
        assertTrue(pricingRule.appliesToWeather("storm"));
        assertFalse(pricingRule.appliesToWeather("sunny"));
        assertFalse(pricingRule.appliesToWeather(null));
    }

    @Test
    @DisplayName("Should record usage correctly")
    void shouldRecordUsageCorrectly() {
        BigDecimal revenueImpact = BigDecimal.valueOf(25.50);
        Long initialUsageCount = pricingRule.getUsageCount();
        
        pricingRule.recordUsage(revenueImpact);
        
        assertEquals(initialUsageCount + 1, pricingRule.getUsageCount());
        assertEquals(revenueImpact, pricingRule.getTotalRevenueImpact());
        assertNotNull(pricingRule.getLastAppliedAt());
        
        // Record another usage
        BigDecimal additionalImpact = BigDecimal.valueOf(15.25);
        pricingRule.recordUsage(additionalImpact);
        
        assertEquals(initialUsageCount + 2, pricingRule.getUsageCount());
        assertEquals(revenueImpact.add(additionalImpact), pricingRule.getTotalRevenueImpact());
    }

    @Test
    @DisplayName("Should calculate average revenue impact correctly")
    void shouldCalculateAverageRevenueImpactCorrectly() {
        // Test with no usage
        assertEquals(BigDecimal.ZERO, pricingRule.getAverageRevenueImpact());
        
        // Test with usage
        pricingRule.setUsageCount(4L);
        pricingRule.setTotalRevenueImpact(BigDecimal.valueOf(100.00));
        
        assertEquals(0, BigDecimal.valueOf(25.00).compareTo(pricingRule.getAverageRevenueImpact()));
    }

    @Test
    @DisplayName("Should check priority levels correctly")
    void shouldCheckPriorityLevelsCorrectly() {
        // Test high priority
        pricingRule.setPriority(85);
        assertTrue(pricingRule.isHighPriority());
        
        // Test normal priority
        pricingRule.setPriority(70);
        assertFalse(pricingRule.isHighPriority());
    }

    @Test
    @DisplayName("Should check if rule increases toll rates")
    void shouldCheckIfRuleIncreasesTollRates() {
        // Test multiplier > 1.0
        pricingRule.setMultiplier(BigDecimal.valueOf(1.5));
        assertTrue(pricingRule.increasesTollRates());
        assertFalse(pricingRule.decreasesTollRates());
        
        // Test multiplier < 1.0
        pricingRule.setMultiplier(BigDecimal.valueOf(0.8));
        assertFalse(pricingRule.increasesTollRates());
        assertTrue(pricingRule.decreasesTollRates());
        
        // Test multiplier = 1.0
        pricingRule.setMultiplier(BigDecimal.ONE);
        assertFalse(pricingRule.increasesTollRates());
        assertFalse(pricingRule.decreasesTollRates());
    }

    @Test
    @DisplayName("Should calculate percentage change correctly")
    void shouldCalculatePercentageChangeCorrectly() {
        // Test 50% increase
        pricingRule.setMultiplier(BigDecimal.valueOf(1.5));
        assertEquals(0, BigDecimal.valueOf(50).compareTo(pricingRule.getPercentageChange()));
        
        // Test 20% decrease
        pricingRule.setMultiplier(BigDecimal.valueOf(0.8));
        assertEquals(0, BigDecimal.valueOf(-20).compareTo(pricingRule.getPercentageChange()));
        
        // Test no change
        pricingRule.setMultiplier(BigDecimal.ONE);
        assertEquals(BigDecimal.ZERO, pricingRule.getPercentageChange());
    }

    @Test
    @DisplayName("Should activate and deactivate rule correctly")
    void shouldActivateAndDeactivateRuleCorrectly() {
        // Test activation
        pricingRule.setIsActive(false);
        pricingRule.activate();
        assertTrue(pricingRule.getIsActive());
        
        // Test deactivation
        pricingRule.deactivate();
        assertFalse(pricingRule.getIsActive());
    }

    @Test
    @DisplayName("Should extend effective period correctly")
    void shouldExtendEffectivePeriodCorrectly() {
        LocalDateTime originalEndDate = pricingRule.getEffectiveTo();
        LocalDateTime newEndDate = originalEndDate.plusDays(10);
        
        pricingRule.extendEffectivePeriod(newEndDate);
        
        assertEquals(newEndDate, pricingRule.getEffectiveTo());
        
        // Test with earlier date (should not change)
        LocalDateTime earlierDate = originalEndDate.minusDays(5);
        pricingRule.extendEffectivePeriod(earlierDate);
        
        assertEquals(newEndDate, pricingRule.getEffectiveTo());
    }

    @Test
    @DisplayName("Should manage applicable days correctly")
    void shouldManageApplicableDaysCorrectly() {
        // Test adding a day
        pricingRule.addApplicableDay(DayOfWeek.SATURDAY);
        assertTrue(pricingRule.getApplicableDays().contains(DayOfWeek.SATURDAY));
        
        // Test removing a day
        pricingRule.removeApplicableDay(DayOfWeek.MONDAY);
        assertFalse(pricingRule.getApplicableDays().contains(DayOfWeek.MONDAY));
    }

    @Test
    @DisplayName("Should manage applicable vehicle types correctly")
    void shouldManageApplicableVehicleTypesCorrectly() {
        // Test adding a vehicle type
        pricingRule.addApplicableVehicleType(VehicleType.TRUCK);
        assertTrue(pricingRule.getApplicableVehicleTypes().contains(VehicleType.TRUCK));
        
        // Test removing a vehicle type
        pricingRule.removeApplicableVehicleType(VehicleType.CAR);
        assertFalse(pricingRule.getApplicableVehicleTypes().contains(VehicleType.CAR));
    }

    @Test
    @DisplayName("Should check if rule has expired")
    void shouldCheckIfRuleHasExpired() {
        // Test active rule
        assertFalse(pricingRule.hasExpired());
        
        // Test expired rule
        pricingRule.setEffectiveTo(LocalDateTime.now().minusDays(1));
        assertTrue(pricingRule.hasExpired());
        
        // Test rule with no end date
        pricingRule.setEffectiveTo(null);
        assertFalse(pricingRule.hasExpired());
    }

    @Test
    @DisplayName("Should check if rule is scheduled for future")
    void shouldCheckIfRuleIsScheduledForFuture() {
        // Test current rule
        assertFalse(pricingRule.isScheduledForFuture());
        
        // Test future rule
        pricingRule.setEffectiveFrom(LocalDateTime.now().plusDays(1));
        assertTrue(pricingRule.isScheduledForFuture());
    }

    @Test
    @DisplayName("Should add notes correctly")
    void shouldAddNotesCorrectly() {
        // Add first note
        pricingRule.addNote("First note");
        assertEquals("First note", pricingRule.getNotes());
        
        // Add second note
        pricingRule.addNote("Second note");
        assertEquals("First note; Second note", pricingRule.getNotes());
        
        // Try to add empty note
        pricingRule.addNote("");
        assertEquals("First note; Second note", pricingRule.getNotes());
    }

    @Test
    @DisplayName("Should generate rule info string correctly")
    void shouldGenerateRuleInfoStringCorrectly() {
        String info = pricingRule.getRuleInfo();
        
        assertTrue(info.contains("Peak Hour Surge"));
        assertTrue(info.contains("PEAK_SURGE"));
        assertTrue(info.contains("Time Based"));
        assertTrue(info.contains("50.0% increase"));
        assertTrue(info.contains("Priority 80"));
        assertTrue(info.contains("Active"));
    }

    @Test
    @DisplayName("Should check conflicts with other rules")
    void shouldCheckConflictsWithOtherRules() {
        // Create another rule for the same zone and overlapping time
        PricingRule conflictingRule = PricingRule.builder()
                .ruleId(UUID.randomUUID())
                .ruleName("Another Peak Rule")
                .tollZoneId(tollZoneId) // Same zone
                .pricingType(PricingType.TIME_BASED)
                .multiplier(BigDecimal.valueOf(1.3))
                .startTime(LocalTime.of(8, 0)) // Overlapping time
                .endTime(LocalTime.of(10, 0))
                .effectiveFrom(LocalDateTime.now().minusDays(1))
                .effectiveTo(LocalDateTime.now().plusDays(30))
                .isActive(true)
                .applicableDays(new HashSet<>(pricingRule.getApplicableDays()))
                .build();
        
        assertTrue(pricingRule.conflictsWith(conflictingRule));
        
        // Test with different zone
        conflictingRule.setTollZoneId(UUID.randomUUID());
        assertFalse(pricingRule.conflictsWith(conflictingRule));
        
        // Test with inactive rule
        conflictingRule.setTollZoneId(tollZoneId);
        conflictingRule.setIsActive(false);
        assertFalse(pricingRule.conflictsWith(conflictingRule));
    }
}
