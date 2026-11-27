
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.OrganizationLookup;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import({
        JpaOperatorRepositoryAdapter.class,
        JpaOperatorRepositoryAdapterTest.TestConfig.class
})
class JpaOperatorRepositoryAdapterTest {

    private static final UUID OPT_ID =
            UUID.fromString(
                    "88000000-0000-4000-8000-00000000000a"
            );

    @Autowired
    private OperatorRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesAndRetrievesOperator() {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true,
                null
        );

        repository.create(operator);

        entityManager.flush();
        entityManager.clear();

        Operator loaded = repository.findById(operator.id())
                .orElseThrow();

        assertEquals(operator, loaded);
    }

    @Test
    void savesExternalOptOperatorWithValidOrganization() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_OPT,
                true,
                OPT_ID
        );

        repository.create(operator);

        entityManager.flush();
        entityManager.clear();

        Operator loaded = repository.findById(operator.id())
                .orElseThrow();

        assertEquals(OPT_ID, loaded.organizationId());
        assertFalse(loaded.canLogin());
    }

    @Test
    void rejectsUnknownOrganization() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_OPT,
                true,
                UUID.randomUUID()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.create(operator)
        );
    }

    @Test
    void rejectsDuplicateOperatorId() {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true,
                null
        );

        repository.create(operator);

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.create(operator)
        );
    }

    @Test
    void deactivationIsPersistedAndIncrementsVersion() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_BANCO,
                true,
                null
        );

        repository.create(operator);

        entityManager.clear();

        Long initialVersion = entityManager.find(
                OperatorEntity.class,
                operator.id()
        ).version;

        repository.setActive(operator.id(), false)
                .orElseThrow();

        entityManager.flush();
        entityManager.clear();

        Operator loaded = repository.findById(operator.id())
                .orElseThrow();

        Long updatedVersion = entityManager.find(
                OperatorEntity.class,
                operator.id()
        ).version;

        assertFalse(loaded.active());
        assertFalse(loaded.canLogin());

        assertTrue(updatedVersion > initialVersion);

        assertTrue(
                repository.findActive()
                        .stream()
                        .noneMatch(item ->
                                item.id().equals(operator.id())
                        )
        );
    }

    @Test
    void listsOnlyActiveOperators() {

        Operator active = createOperator(
                OperatorType.INTERNO_BANCO,
                true,
                null
        );

        Operator inactive = createOperator(
                OperatorType.ESTERNO_BANCO,
                false,
                null
        );

        repository.create(active);
        repository.create(inactive);

        entityManager.flush();
        entityManager.clear();

        var operators = repository.findActive();

        assertTrue(operators.contains(active));
        assertFalse(operators.contains(inactive));

        assertTrue(
                operators.stream().allMatch(Operator::active)
        );
    }

    private Operator createOperator(
            OperatorType type,
            boolean active,
            UUID organizationId
    ) {

        return new Operator(
                UUID.randomUUID(),
                "Operatore",
                "Demo",
                type,
                "operatore@example.test",
                null,
                active,
                organizationId
        );
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        OrganizationLookup testOrganizationLookup() {
            return organizationId ->
                    OPT_ID.equals(organizationId);
        }
    }
}
