package com.example.tollTool.service;

import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TollUserPrincipalTest {
    @Test
    void privilegedLookingEmailAndIdDoNotGrantAdminRole() {
        User user = User.builder().userId("ADMIN_FORGED").email("attacker@tollsystem.gov.in").build();
        var principal = TollUserPrincipal.create(user);
        assertFalse(principal.isAdmin());
        assertEquals("USER", principal.getUserType());
    }

    @Test
    void explicitlyProvisionedAdminGetsAdminRole() {
        User user = User.builder().userId("ORDINARY_ID").email("admin@example.com").admin(true).build();
        var principal = TollUserPrincipal.create(user);
        assertTrue(principal.isAdmin());
        assertEquals("ADMIN", principal.getUserType());
    }

    @Test
    void suspendedAdminIsNotEnabled() {
        User user = User.builder().userId("ADMIN_001").email("admin@example.com")
                .admin(true).status(UserStatus.SUSPENDED).build();
        assertFalse(TollUserPrincipal.create(user).isEnabled());
    }
}
