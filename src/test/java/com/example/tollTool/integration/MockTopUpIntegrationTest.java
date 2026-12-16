package com.example.tollTool.integration;

import com.example.tollTool.dto.AccountBalanceTopUpRequest;
import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.repository.UserRepository;
import com.example.tollTool.service.PaymentService;
import com.example.tollTool.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@TestPropertySource(properties = "app.payment.simulation-enabled=true")
class MockTopUpIntegrationTest extends BaseIntegrationTest {
    @Autowired UserRepository users;
    @Autowired UserService userService;
    @Autowired PaymentService payments;

    @AfterEach
    void resetOutcome() { ReflectionTestUtils.setField(payments, "mockOutcome", "SUCCESS"); }

    @Test
    void successfulTopUpChangesBalanceAndDeclinedTopUpDoesNot() {
        createUser("TOPUP_USER", "topup@example.com", "+919876543214");
        var success = userService.topUpBalance("TOPUP_USER", topUp("25.00"));
        assertTrue(success.getSuccessful());
        assertEquals(0, new BigDecimal("125.00").compareTo(users.findById("TOPUP_USER").orElseThrow().getAccountBalance()));
        ReflectionTestUtils.setField(payments, "mockOutcome", "DECLINED");
        var declined = userService.topUpBalance("TOPUP_USER", topUp("20.00"));
        assertFalse(declined.getSuccessful());
        assertEquals(0, new BigDecimal("125.00").compareTo(users.findById("TOPUP_USER").orElseThrow().getAccountBalance()));
    }

    @Test
    void concurrentTopUpsDoNotLoseBalanceUpdates() throws Exception {
        createUser("TOPUP_RACE", "topup-race@example.com", "+919876543215");
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return userService.topUpBalance("TOPUP_RACE", topUp("10.00")); });
            var second = pool.submit(() -> { start.await(); return userService.topUpBalance("TOPUP_RACE", topUp("20.00")); });
            start.countDown();
            assertTrue(first.get(20, TimeUnit.SECONDS).getSuccessful());
            assertTrue(second.get(20, TimeUnit.SECONDS).getSuccessful());
            assertEquals(0, new BigDecimal("130.00").compareTo(users.findById("TOPUP_RACE").orElseThrow().getAccountBalance()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentRetriesWithSameKeyCreditOnlyOnceAndRejectChangedAmount() throws Exception {
        createUser("TOPUP_RETRY", "topup-retry@example.com", "+919876543216");
        var request = topUp("25.00");
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> { start.await(); return userService.topUpBalance("TOPUP_RETRY", request); });
            var second = pool.submit(() -> { start.await(); return userService.topUpBalance("TOPUP_RETRY", request); });
            start.countDown();
            var firstResult = first.get(20, TimeUnit.SECONDS);
            var secondResult = second.get(20, TimeUnit.SECONDS);
            assertTrue(firstResult.getSuccessful());
            assertEquals(firstResult.getTransactionId(), secondResult.getTransactionId());
            assertEquals(firstResult.getTransactionTime(), secondResult.getTransactionTime());
            assertEquals(0, new BigDecimal("125.00").compareTo(users.findById("TOPUP_RETRY").orElseThrow().getAccountBalance()));
            var changed = topUp("30.00");
            changed.setIdempotencyKey(request.getIdempotencyKey());
            assertThrows(IllegalArgumentException.class, () -> userService.topUpBalance("TOPUP_RETRY", changed));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void retryOfDeclinedRequestReturnsOriginalResult() {
        createUser("TOPUP_DECLINED", "topup-declined@example.com", "+919876543217");
        var request = topUp("25.00");
        ReflectionTestUtils.setField(payments, "mockOutcome", "DECLINED");
        var declined = userService.topUpBalance("TOPUP_DECLINED", request);
        ReflectionTestUtils.setField(payments, "mockOutcome", "SUCCESS");
        var retry = userService.topUpBalance("TOPUP_DECLINED", request);
        assertFalse(retry.getSuccessful());
        assertEquals(declined.getTransactionId(), retry.getTransactionId());
        assertEquals(0, new BigDecimal("100.00").compareTo(users.findById("TOPUP_DECLINED").orElseThrow().getAccountBalance()));
    }

    @Test
    void refusesTopUpThatWouldExceedAccountLimit() {
        createUser("TOPUP_LIMIT", "topup-limit@example.com", "+919876543218");
        var user = users.findById("TOPUP_LIMIT").orElseThrow();
        user.setAccountBalance(new BigDecimal("99990.00"));
        users.saveAndFlush(user);
        assertThrows(IllegalArgumentException.class, () -> userService.topUpBalance("TOPUP_LIMIT", topUp("25.00")));
        assertEquals(0, new BigDecimal("99990.00").compareTo(users.findById("TOPUP_LIMIT").orElseThrow().getAccountBalance()));
    }

    private void createUser(String id, String email, String phone) {
        users.saveAndFlush(User.builder().userId(id).email(email).phoneNumber(phone).firstName("Test").lastName("User")
                .status(UserStatus.ACTIVE).accountBalance(new BigDecimal("100.00")).build());
    }

    private AccountBalanceTopUpRequest topUp(String amount) {
        return AccountBalanceTopUpRequest.builder().amount(new BigDecimal(amount))
                .idempotencyKey(UUID.randomUUID().toString()).paymentMethod(PaymentMethod.UPI).upiId("tester@example.com").build();
    }
}
