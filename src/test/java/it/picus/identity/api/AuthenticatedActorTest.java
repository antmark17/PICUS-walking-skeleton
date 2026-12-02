
package it.picus.identity.api;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AuthenticatedActorTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID OPERATOR_ID = UUID.randomUUID();

    @Test
    void bancoHasNoOrganizationOrOperatorId() {

        AuthenticatedActor actor = new AuthenticatedActor(
                "banco",
                ActorRole.BANCO,
                Optional.empty(),
                Optional.empty()
        );

        assertTrue(actor.organizationId().isEmpty());
        assertTrue(actor.operatorId().isEmpty());
    }

    @Test
    void optHasOnlyOrganizationId() {

        AuthenticatedActor actor = new AuthenticatedActor(
                "opt_a",
                ActorRole.OPT,
                Optional.of(ORGANIZATION_ID),
                Optional.empty()
        );

        assertEquals(
                ORGANIZATION_ID,
                actor.organizationId().orElseThrow()
        );

        assertTrue(actor.operatorId().isEmpty());
    }

    @Test
    void operatorHasOnlyOperatorId() {

        AuthenticatedActor actor = new AuthenticatedActor(
                "operator",
                ActorRole.OPERATORE,
                Optional.empty(),
                Optional.of(OPERATOR_ID)
        );

        assertTrue(actor.organizationId().isEmpty());

        assertEquals(
                OPERATOR_ID,
                actor.operatorId().orElseThrow()
        );
    }

    @Test
    void bancoCannotHaveIdentifiers() {

        assertThrows(IllegalArgumentException.class, () ->
                new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.of(ORGANIZATION_ID),
                        Optional.empty()
                )
        );

        assertThrows(IllegalArgumentException.class, () ->
                new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.empty(),
                        Optional.of(OPERATOR_ID)
                )
        );
    }

    @Test
    void optRequiresOrganizationIdAndRejectsOperatorId() {

        assertThrows(IllegalArgumentException.class, () ->
                new AuthenticatedActor(
                        "opt_a",
                        ActorRole.OPT,
                        Optional.empty(),
                        Optional.empty()
                )
        );

        assertThrows(IllegalArgumentException.class, () ->
                new AuthenticatedActor(
                        "opt_a",
                        ActorRole.OPT,
                        Optional.of(ORGANIZATION_ID),
                        Optional.of(OPERATOR_ID)
                )
        );
    }

    @Test
    void operatorRequiresOperatorIdAndRejectsOrganizationId() {

        assertThrows(IllegalArgumentException.class, () ->
                new AuthenticatedActor(
                        "operator",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.empty()
                )
        );

        assertThrows(IllegalArgumentException.class, () ->
                new AuthenticatedActor(
                        "operator",
                        ActorRole.OPERATORE,
                        Optional.of(ORGANIZATION_ID),
                        Optional.of(OPERATOR_ID)
                )
        );
    }

    @Test
    void legacyConstructorRemainsCompatible() {

        AuthenticatedActor banco = new AuthenticatedActor(
                "banco",
                ActorRole.BANCO,
                Optional.empty()
        );

        AuthenticatedActor opt = new AuthenticatedActor(
                "opt_a",
                ActorRole.OPT,
                Optional.of(ORGANIZATION_ID)
        );

        assertTrue(banco.operatorId().isEmpty());
        assertTrue(opt.operatorId().isEmpty());

        assertEquals(
                ORGANIZATION_ID,
                opt.organizationId().orElseThrow()
        );
    }
}
