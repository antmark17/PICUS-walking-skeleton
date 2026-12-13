
package it.picus.identity.infrastructure.persistence;

import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorType;
import it.picus.operators.application.OperatorDirectoryService;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.operators.infrastructure.persistence.JpaOperatorRepositoryAdapter;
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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import({
        OperatorAccountService.class,
        OperatorDirectoryService.class,
        JpaOperatorRepositoryAdapter.class,
        OperatorAccountServiceTest.TestConfig.class
})
class OperatorAccountServiceTest {

    private static final UUID OPT_ID =
            UUID.randomUUID();

    @Autowired
    private OperatorAccountService accounts;

    @Autowired
    private OperatorRepository operators;

    @Autowired
    private OperatorDirectory directory;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    @Test
    void createsAccountWithEncodedPassword() {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String password = UUID.randomUUID().toString();

        accounts.create(
                operator.id(),
                "operator_internal",
                password
        );

        entityManager.flush();
        entityManager.clear();

        var account = accounts.findByUsername(
                "operator_internal"
        ).orElseThrow();

        assertEquals(operator.id(), account.operatorId());

        assertNotEquals(
                password,
                account.passwordHash()
        );

        assertTrue(
                passwordEncoder.matches(
                        password,
                        account.passwordHash()
                )
        );

        assertFalse(
                account.toString().contains(
                        account.passwordHash()
                )
        );
    }

    @Test
    void externalBancoOperatorCanHaveAccount() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_BANCO,
                true
        );

        accounts.create(
                operator.id(),
                "operator_external",
                UUID.randomUUID().toString()
        );

        assertTrue(
                accounts.findByOperatorId(
                        operator.id()
                ).isPresent()
        );
    }

    @Test
    void externalOptOperatorCannotHaveAccount() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_OPT,
                true
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accounts.create(
                        operator.id(),
                        "operator_opt",
                        UUID.randomUUID().toString()
                )
        );

        assertTrue(
                accounts.findByOperatorId(
                        operator.id()
                ).isEmpty()
        );
    }

    @Test
    void rejectsUnknownOperator() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accounts.create(
                        UUID.randomUUID(),
                        "operator_unknown",
                        UUID.randomUUID().toString()
                )
        );
    }

    @Test
    void rejectsSecondAccountForSameOperator() {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        accounts.create(
                operator.id(),
                "operator_first",
                UUID.randomUUID().toString()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accounts.create(
                        operator.id(),
                        "operator_second",
                        UUID.randomUUID().toString()
                )
        );
    }

    @Test
    void rejectsDuplicateUsername() {

        Operator first = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        Operator second = createOperator(
                OperatorType.ESTERNO_BANCO,
                true
        );

        accounts.create(
                first.id(),
                "operator_duplicate",
                UUID.randomUUID().toString()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accounts.create(
                        second.id(),
                        "operator_duplicate",
                        UUID.randomUUID().toString()
                )
        );
    }

    @Test
    void rejectsInvalidUsernameAndPassword() {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accounts.create(
                        operator.id(),
                        "banco",
                        UUID.randomUUID().toString()
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accounts.create(
                        operator.id(),
                        "operator_invalid",
                        ""
                )
        );
    }

    @Test
    void directoryReturnsOnlyActiveOperatorsInList() {

        Operator active = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        Operator inactive = createOperator(
                OperatorType.ESTERNO_BANCO,
                false
        );

        assertTrue(
                directory.listActive().stream()
                        .anyMatch(item ->
                                item.id().equals(active.id())
                        )
        );

        assertFalse(
                directory.listActive().stream()
                        .anyMatch(item ->
                                item.id().equals(inactive.id())
                        )
        );

        assertFalse(
                directory.findById(inactive.id())
                        .orElseThrow()
                        .active()
        );
    }

    @Test
    void resetsPasswordAndPreservesAccountIdentity() {
        Operator op = createOperator(OperatorType.INTERNO_BANCO, true);
        String oldPassword = "password-sintetica-originale";
        String newPassword = "password-sintetica-nuova";
        accounts.create(op.id(), "operator_reset", oldPassword);
        accounts.resetPassword(op.id(), newPassword);
        entityManager.flush();
        entityManager.clear();
        var account = accounts.findByOperatorId(op.id()).orElseThrow();
        assertEquals("operator_reset", account.username());
        assertTrue(account.enabled());
        assertTrue(passwordEncoder.matches(newPassword, account.passwordHash()));
        assertFalse(passwordEncoder.matches(oldPassword, account.passwordHash()));
    }

    @Test
    void rejectsInvalidReplacementPasswords() {
        Operator op = createOperator(OperatorType.ESTERNO_BANCO, true);
        String password = "password-sintetica-originale";
        accounts.create(op.id(), "operator_invalid_reset", password);
        for (String invalid : new String[]{null, "short", "a".repeat(73), password}) {
            assertThrows(IllegalArgumentException.class, () -> accounts.resetPassword(op.id(), invalid));
        }
        assertTrue(passwordEncoder.matches(password, accounts.findByOperatorId(op.id()).orElseThrow().passwordHash()));
    }

    @Test
    void revocationPreservesProfileAndIsNotUndoneByReset() {
        Operator op = createOperator(OperatorType.INTERNO_BANCO, true);
        accounts.create(op.id(), "operator_revoked", "password-sintetica-originale");
        accounts.disable(op.id());
        accounts.disable(op.id());
        accounts.resetPassword(op.id(), "password-sintetica-nuova");
        entityManager.flush();
        entityManager.clear();
        var account = accounts.findByOperatorId(op.id()).orElseThrow();
        assertFalse(account.enabled());
        assertEquals(op.id(), account.operatorId());
        assertTrue(operators.findById(op.id()).orElseThrow().active());
        assertTrue(passwordEncoder.matches("password-sintetica-nuova", account.passwordHash()));
    }

    @Test
    void legacyAccountWithNullRevokedFlagRemainsEnabled() {
        Operator op = createOperator(OperatorType.INTERNO_BANCO, true);
        accounts.create(op.id(), "operator_legacy", "password-sintetica-originale");
        entityManager.createQuery("update OperatorAccountEntity a set a.revoked = null where a.operatorId = :id")
                .setParameter("id", op.id()).executeUpdate();
        entityManager.clear();
        assertTrue(accounts.findByOperatorId(op.id()).orElseThrow().enabled());
    }

    @Test
    void rejectsLifecycleOperationsForMissingAccount() {
        UUID missing = UUID.randomUUID();
        assertThrows(java.util.NoSuchElementException.class, () -> accounts.disable(missing));
        assertThrows(java.util.NoSuchElementException.class, () -> accounts.resetPassword(missing, "password-sintetica-nuova"));
    }

    private Operator createOperator(
            OperatorType type,
            boolean active
    ) {

        UUID organizationId =
                type == OperatorType.ESTERNO_OPT
                        ? OPT_ID
                        : null;

        Operator operator = new Operator(
                UUID.randomUUID(),
                "Operatore",
                "Demo",
                type,
                null,
                null,
                active,
                organizationId
        );

        return operators.create(operator);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        OrganizationLookup testOrganizationLookup() {

            return organizationId ->
                    OPT_ID.equals(organizationId);
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder();
        }
    }
}
