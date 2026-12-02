package it.picus.integration;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;

import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;

import it.picus.organizations.domain.DemoOrganizationIds;

import it.picus.reporting.api.CompletedActivityLookup;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class ReportingOwnershipIntegrationTest {

    @Autowired
    private CompletedActivityLookup completedActivities;

    @Autowired
    private OperatorRepository operators;

    @MockitoBean
    private CurrentActorProvider actors;

    private final UUID operatorA = UUID.randomUUID();

    private final UUID operatorB = UUID.randomUUID();

    private final LocalDate from =
            LocalDate.of(2026, 10, 1);

    private final LocalDate to =
            LocalDate.of(2026, 12, 31);

    @BeforeEach
    void setUp() {

        operators.create(
                new Operator(
                        operatorA,
                        "Mario",
                        "Test",
                        OperatorType.INTERNO_BANCO,
                        null,
                        null,
                        true,
                        null
                )
        );

        operators.create(
                new Operator(
                        operatorB,
                        "Luca",
                        "Test",
                        OperatorType.ESTERNO_BANCO,
                        null,
                        null,
                        true,
                        null
                )
        );
    }

    @Test
    void operatorCanOnlyReadOwnCompletedActivities() {

        loginOperator(operatorA);

        assertTrue(
                completedActivities.listForOperator(
                        operatorA, from, to
                ).isEmpty()
        );

        assertThrows(
                AccessDeniedException.class,
                () -> completedActivities.listForOperator(
                        operatorB, from, to
                )
        );

        loginOperator(operatorB);

        assertTrue(
                completedActivities.listForOperator(
                        operatorB, from, to
                ).isEmpty()
        );

        assertThrows(
                AccessDeniedException.class,
                () -> completedActivities.listForOperator(
                        operatorA, from, to
                )
        );
    }

    @Test
    void bancoCanConsultBothOperators() {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.empty(),
                        Optional.empty()
                )
        );

        assertDoesNotThrow(
                () -> completedActivities.listForOperator(
                        operatorA, from, to
                )
        );

        assertDoesNotThrow(
                () -> completedActivities.listForOperator(
                        operatorB, from, to
                )
        );
    }

    @Test
    void optCannotAccessPersonalOperatorActivities() {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "opt_a",
                        ActorRole.OPT,
                        Optional.of(DemoOrganizationIds.OPT_A),
                        Optional.empty()
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> completedActivities.listForOperator(
                        operatorA, from, to
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> completedActivities.listForOperator(
                        operatorB, from, to
                )
        );
    }

    private void loginOperator(UUID operatorId) {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "operator_test",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(operatorId)
                )
        );
    }
}