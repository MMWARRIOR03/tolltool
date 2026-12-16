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

    private void createUser(String id, String email, String phone) {
        users.saveAndFlush(User.builder().userId(id).email(email).phoneNumber(phone).firstName("Test").lastName("User")
                .status(UserStatus.ACTIVE).accountBalance(new BigDecimal("100.00")).build());
    }

    private AccountBalanceTopUpRequest topUp(String amount) {
        return AccountBalanceTopUpRequest.builder().amount(new BigDecimal(amount))
                .paymentMethod(PaymentMethod.UPI).upiId("tester@example.com").build();
    }
}
