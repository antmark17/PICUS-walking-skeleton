package it.picus.identity.infrastructure.persistence;

import it.picus.identity.domain.OptAccount;
import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import it.picus.identity.application.DemoOptAccountSeed;

import java.util.NoSuchElementException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import({
        OptAccountService.class,
        OptAccountServiceTest.TestConfig.class
})
class OptAccountServiceTest {

    private static final UUID OPT_A = DemoOrganizationIds.OPT_A;

    private static final UUID OPT_B = DemoOrganizationIds.OPT_B;

    private static final String PASSWORD = "password-sintetica-test";

    @Autowired
    private OptAccountService service;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private EntityManager entityManager;

    @Test
    void createsAndRetrievesPersistentAccount() {

        service.create(
                OPT_A,
                "opt_test_a",
                PASSWORD);

        entityManager.flush();
        entityManager.clear();

        OptAccount account = service
                .findByUsername("opt_test_a")
                .orElseThrow();

        assertEquals(OPT_A, account.organizationId());
        assertEquals("opt_test_a", account.username());
        assertTrue(account.enabled());

        assertNotEquals(
                PASSWORD,
                account.passwordHash());

        assertTrue(
                encoder.matches(
                        PASSWORD,
                        account.passwordHash()));

        assertEquals(
                account,
                service.findByOrganizationId(OPT_A)
                        .orElseThrow());
    }

    @Test
    void rejectsUnknownOrganization() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        UUID.randomUUID(),
                        "opt_unknown",
                        PASSWORD));

        assertTrue(
                service.findByUsername("opt_unknown")
                        .isEmpty());
    }

    @Test
    void rejectsSecondAccountForSameOrganization() {

        service.create(
                OPT_A,
                "opt_first",
                PASSWORD);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        OPT_A,
                        "opt_second",
                        PASSWORD));

        assertTrue(
                service.findByUsername("opt_first")
                        .isPresent());

        assertTrue(
                service.findByUsername("opt_second")
                        .isEmpty());
    }

    @Test
    void rejectsDuplicateUsername() {

        service.create(
                OPT_A,
                "opt_shared",
                PASSWORD);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        OPT_B,
                        "opt_shared",
                        PASSWORD));

        assertTrue(
                service.findByOrganizationId(OPT_B)
                        .isEmpty());
    }

    @Test
    void rejectsInvalidUsernames() {

        String[] invalidUsernames = {
                null,
                "",
                "banco",
                "operator_test",
                "opt_",
                "opt_TEST",
                "opt_test space"
        };

        for (String username : invalidUsernames) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.create(
                            OPT_A,
                            username,
                            PASSWORD));
        }

        assertTrue(
                service.findByOrganizationId(OPT_A)
                        .isEmpty());
    }

    @Test
    void rejectsInvalidPasswords() {

        String[] invalidPasswords = {
                null,
                "",
                "short",
                "            "
        };

        for (String password : invalidPasswords) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.create(
                            OPT_A,
                            "opt_test",
                            password));
        }

        assertTrue(
                service.findByOrganizationId(OPT_A)
                        .isEmpty());
    }

    @Test
    void rejectsPasswordsExceedingBcryptByteLimit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        OPT_A,
                        "opt_test",
                        "a".repeat(73)));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.create(
                        OPT_A,
                        "opt_test",
                        "\u00e0".repeat(37)));
    }

    @Test
    void returnsEmptyForUnknownAccounts() {

        assertTrue(
                service.findByUsername("opt_missing")
                        .isEmpty());

        assertTrue(
                service.findByOrganizationId(UUID.randomUUID())
                        .isEmpty());
    }

    @Test
    void handlesNullLookupParameters() {

        assertTrue(
                service.findByUsername(null)
                        .isEmpty());

        assertTrue(
                service.findByOrganizationId(null)
                        .isEmpty());
    }

    @Test
    void accountToStringDoesNotExposePasswordHash() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        OptAccount account = service
                .findByOrganizationId(OPT_A)
                .orElseThrow();

        assertFalse(
                account.toString()
                        .contains(account.passwordHash()));

        assertFalse(
                account.toString()
                        .contains(PASSWORD));
    }

    @Test
    void seedCreatesBothDemoOptAccounts() {

        DemoOptAccountSeed seed = new DemoOptAccountSeed(service, PASSWORD);

        seed.run(null);

        entityManager.flush();
        entityManager.clear();

        OptAccount accountA = service
                .findByUsername("opt_a")
                .orElseThrow();

        OptAccount accountB = service
                .findByUsername("opt_b")
                .orElseThrow();

        assertEquals(OPT_A, accountA.organizationId());
        assertEquals(OPT_B, accountB.organizationId());

        assertTrue(accountA.enabled());
        assertTrue(accountB.enabled());

        assertTrue(
                encoder.matches(
                        PASSWORD,
                        accountA.passwordHash()));

        assertTrue(
                encoder.matches(
                        PASSWORD,
                        accountB.passwordHash()));
    }

    @Test
    void seedDoesNotOverwriteExistingCredentials() {

        DemoOptAccountSeed firstSeed = new DemoOptAccountSeed(service, PASSWORD);

        firstSeed.run(null);

        OptAccount originalA = service
                .findByOrganizationId(OPT_A)
                .orElseThrow();

        OptAccount originalB = service
                .findByOrganizationId(OPT_B)
                .orElseThrow();

        DemoOptAccountSeed secondSeed = new DemoOptAccountSeed(
                service,
                "nuova-password-sintetica");

        secondSeed.run(null);

        entityManager.flush();
        entityManager.clear();

        assertEquals(
                originalA,
                service.findByOrganizationId(OPT_A)
                        .orElseThrow());

        assertEquals(
                originalB,
                service.findByOrganizationId(OPT_B)
                        .orElseThrow());
    }

    @Test
    void seedPreservesExistingOrganizationAccount() {

        service.create(
                OPT_A,
                "opt_personalizzato",
                PASSWORD);

        DemoOptAccountSeed seed = new DemoOptAccountSeed(service, PASSWORD);

        seed.run(null);

        assertEquals(
                "opt_personalizzato",
                service.findByOrganizationId(OPT_A)
                        .orElseThrow().username());

        assertTrue(
                service.findByUsername("opt_a")
                        .isEmpty());

        assertTrue(
                service.findByUsername("opt_b")
                        .isPresent());
    }

    @Test
    void seedDoesNotCreateAccountsWithoutPassword() {

        DemoOptAccountSeed seed = new DemoOptAccountSeed(service, "");

        seed.run(null);

        assertTrue(
                service.findByOrganizationId(OPT_A)
                        .isEmpty());

        assertTrue(
                service.findByOrganizationId(OPT_B)
                        .isEmpty());
    }

    @Test
    void resetsPasswordAndInvalidatesPreviousPassword() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        String newPassword = "nuova-password-sintetica";

        service.resetPassword(OPT_A, newPassword);

        entityManager.flush();
        entityManager.clear();

        OptAccount account = service
                .findByOrganizationId(OPT_A)
                .orElseThrow();

        assertTrue(
                encoder.matches(
                        newPassword,
                        account.passwordHash()));

        assertFalse(
                encoder.matches(
                        PASSWORD,
                        account.passwordHash()));

        assertEquals(OPT_A, account.organizationId());
        assertEquals("opt_test", account.username());
        assertTrue(account.enabled());
    }

    @Test
    void rejectsResetWithSamePassword() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resetPassword(
                        OPT_A,
                        PASSWORD));
    }

    @Test
    void rejectsInvalidReplacementPassword() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.resetPassword(
                        OPT_A,
                        "short"));

        OptAccount account = service
                .findByOrganizationId(OPT_A)
                .orElseThrow();

        assertTrue(
                encoder.matches(
                        PASSWORD,
                        account.passwordHash()));
    }

    @Test
    void disablesAccountWithoutDeletingIdentity() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        service.disable(OPT_A);

        entityManager.flush();
        entityManager.clear();

        OptAccount account = service
                .findByOrganizationId(OPT_A)
                .orElseThrow();

        assertFalse(account.enabled());
        assertEquals(OPT_A, account.organizationId());
        assertEquals("opt_test", account.username());

        assertTrue(
                service.findByUsername("opt_test")
                        .isPresent());
    }

    @Test
    void disablingAnAlreadyDisabledAccountIsSafe() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        service.disable(OPT_A);
        service.disable(OPT_A);

        assertFalse(
                service.findByOrganizationId(OPT_A)
                        .orElseThrow()
                        .enabled());
    }

    @Test
    void resettingPasswordDoesNotReactivateAccount() {

        service.create(
                OPT_A,
                "opt_test",
                PASSWORD);

        service.disable(OPT_A);

        service.resetPassword(
                OPT_A,
                "nuova-password-sintetica");

        entityManager.flush();
        entityManager.clear();

        assertFalse(
                service.findByOrganizationId(OPT_A)
                        .orElseThrow()
                        .enabled());
    }

    @Test
    void rejectsOperationsOnUnknownAccounts() {

        UUID unknownId = UUID.randomUUID();

        assertThrows(
                NoSuchElementException.class,
                () -> service.disable(unknownId));

        assertThrows(
                NoSuchElementException.class,
                () -> service.resetPassword(
                        unknownId,
                        PASSWORD));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        OrganizationLookup testOrganizationLookup() {

            return organizationId -> OPT_A.equals(organizationId)
                    || OPT_B.equals(organizationId);
        }

        @Bean
        PasswordEncoder passwordEncoder() {

            return new BCryptPasswordEncoder();
        }
    }
}