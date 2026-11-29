
package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OperatorActorProviderTest {

    private final SpringSecurityActorProvider provider =
            new SpringSecurityActorProvider();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void retrievesAuthenticatedOperator() {

        UUID operatorId = UUID.randomUUID();

        PicusUserPrincipal principal =
                new PicusUserPrincipal(
                        "operator_test",
                        "synthetic-hash",
                        ActorRole.OPERATORE,
                        null,
                        operatorId,
                        true
                );

        authenticate(principal);

        AuthenticatedActor actor =
                provider.currentActor();

        assertEquals("operator_test", actor.username());
        assertEquals(ActorRole.OPERATORE, actor.role());

        assertEquals(
                operatorId,
                actor.operatorId().orElseThrow()
        );

        assertTrue(actor.organizationId().isEmpty());
    }

    @Test
    void rejectsDisabledOperatorPrincipal() {

        PicusUserPrincipal principal =
                new PicusUserPrincipal(
                        "operator_test",
                        "synthetic-hash",
                        ActorRole.OPERATORE,
                        null,
                        UUID.randomUUID(),
                        false
                );

        authenticate(principal);

        assertThrows(
                AccessDeniedException.class,
                () -> provider.currentActor()
        );
    }

    private void authenticate(
            PicusUserPrincipal principal
    ) {

        var authentication =
                UsernamePasswordAuthenticationToken
                        .authenticated(
                                principal,
                                null,
                                principal.getAuthorities()
                        );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);
    }
}
