package it.picus.integration;

import it.picus.identity.api.*;
import it.picus.matching.api.ProposalRecipient;
import it.picus.operators.api.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.requests.infrastructure.OptProposalRecipientProvider;

import java.util.*;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IntegratedRecipientTest {

    private final CurrentActorProvider actors =
            mock(CurrentActorProvider.class);

    private final OrganizationLookup organizations =
            mock(OrganizationLookup.class);

    private final OperatorDirectory operators =
            mock(OperatorDirectory.class);

    private final OptProposalRecipientProvider recipients =
            new OptProposalRecipientProvider(
                    actors,
                    organizations,
                    operators
            );

    private final UUID id = UUID.randomUUID();

    @Test
    void resolvesOnlyActivePersonalOperators() {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "op",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(id)
                )
        );

        when(operators.findById(id)).thenReturn(
                Optional.of(
                        operator(
                                OperatorType.INTERNO_BANCO,
                                true,
                                true
                        )
                )
        );

        assertEquals(
                new ProposalRecipient(
                        ProposalRecipient.Type.PROGRAM_OPERATOR,
                        id
                ),
                recipients.currentRecipient()
        );

        when(operators.findById(id)).thenReturn(
                Optional.of(
                        operator(
                                OperatorType.ESTERNO_BANCO,
                                true,
                                true
                        )
                )
        );

        assertEquals(
                new ProposalRecipient(
                        ProposalRecipient.Type.PROGRAM_OPERATOR,
                        id
                ),
                recipients.currentRecipient()
        );

        when(operators.findById(id)).thenReturn(
                Optional.of(
                        operator(
                                OperatorType.INTERNO_BANCO,
                                false,
                                true
                        )
                )
        );

        assertThrows(
                AccessDeniedException.class,
                recipients::currentRecipient
        );

        when(operators.findById(id)).thenReturn(
                Optional.of(
                        operator(
                                OperatorType.ESTERNO_OPT,
                                true,
                                false
                        )
                )
        );

        assertThrows(
                AccessDeniedException.class,
                recipients::currentRecipient
        );

        when(operators.findById(id))
                .thenReturn(Optional.empty());

        assertThrows(
                AccessDeniedException.class,
                recipients::currentRecipient
        );
    }

    @Test
    void optKeepsItsOwnIdentityAndBancoCannotActAsRecipient() {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "opt",
                        ActorRole.OPT,
                        Optional.of(id)
                )
        );

        when(organizations.existsById(id))
                .thenReturn(true);

        assertEquals(
                new ProposalRecipient(
                        ProposalRecipient.Type.OPT_ORGANIZATION,
                        id
                ),
                recipients.currentRecipient()
        );

        when(organizations.existsById(id))
                .thenReturn(false);

        assertThrows(
                AccessDeniedException.class,
                recipients::currentRecipient
        );

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.empty()
                )
        );

        assertThrows(
                AccessDeniedException.class,
                recipients::currentRecipient
        );

        verifyNoInteractions(operators);
    }

    // G1 - Operatore Banco attivo ma non idoneo

    @Test
    void rejectsActiveBancoOperatorsWithoutPersonalEligibility() {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "op",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(id)
                )
        );

        for (OperatorType type : List.of(
                OperatorType.INTERNO_BANCO,
                OperatorType.ESTERNO_BANCO
        )) {

            when(operators.findById(id)).thenReturn(
                    Optional.of(
                            operator(type, true, false)
                    )
            );

            assertThrows(
                    AccessDeniedException.class,
                    recipients::currentRecipient
            );
        }

        verifyNoInteractions(organizations);
    }

    // G1 - Protezione contro dati incoerenti della directory

    @Test
    void rejectsExternalOptEvenWithIncorrectEligibilityFlag() {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "op",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(id)
                )
        );

        when(operators.findById(id)).thenReturn(
                Optional.of(
                        operator(
                                OperatorType.ESTERNO_OPT,
                                true,
                                true
                        )
                )
        );

        assertThrows(
                AccessDeniedException.class,
                recipients::currentRecipient
        );

        verifyNoInteractions(organizations);
    }

    private OperatorSummary operator(
            OperatorType type,
            boolean active,
            boolean personal
    ) {

        return new OperatorSummary(
                id,
                "Nome",
                "Cognome",
                type,
                null,
                null,
                active,
                Optional.empty(),
                personal
        );
    }
}