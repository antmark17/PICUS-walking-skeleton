package it.picus.identity.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.domain.OperatorAccount;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperatorAccountManagementServiceTest {
    private final UUID id = UUID.randomUUID();
    private final String username = "operator_test";
    private final String password = "password-sintetica-test";
    private OperatorAccountService accounts;
    private CurrentActorProvider actors;
    private OperatorAccountManagementService service;

    @BeforeEach
    void setup() {
        accounts = mock(OperatorAccountService.class);
        actors = mock(CurrentActorProvider.class);
        service = new OperatorAccountManagementService(accounts, actors);
    }

    @Test
    void bancoCanManageCredentials() {
        authenticateBanco();
        service.createAccount(id, username, password);
        service.resetPassword(id, password);
        service.disableAccount(id);
        service.restoreAccess(id, password);
        verify(accounts).create(id, username, password);
        verify(accounts).resetPassword(id, password);
        verify(accounts).disable(id);
        verify(accounts).restoreAccess(id, password);
    }

    @Test
    void accountStatusDoesNotExposeHash() {
        authenticateBanco();
        when(accounts.findByOperatorId(id)).thenReturn(Optional.of(
                new OperatorAccount(id, username, "synthetic-hash", false)));
        var result = service.findAccount(id).orElseThrow();
        assertEquals(id, result.operatorId());
        assertEquals(username, result.username());
        assertFalse(result.enabled());
        assertFalse(result.toString().contains("synthetic-hash"));
        assertTrue(service.findAccount(UUID.randomUUID()).isEmpty());
    }

    @Test
    void nonBancoAndAnonymousActorsCannotManageCredentials() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor(
                "opt_test", ActorRole.OPT, Optional.of(UUID.randomUUID())));
        assertAllDenied();
        when(actors.currentActor()).thenReturn(new AuthenticatedActor(
                username, ActorRole.OPERATORE, Optional.empty(), Optional.of(id)));
        assertAllDenied();
        when(actors.currentActor()).thenThrow(new AccessDeniedException("Non autenticato"));
        assertAllDenied();
        verifyNoInteractions(accounts);
    }

    private void authenticateBanco() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor(
                "banco", ActorRole.BANCO, Optional.empty()));
    }

    private void assertAllDenied() {
        assertThrows(AccessDeniedException.class, () -> service.createAccount(id, username, password));
        assertThrows(AccessDeniedException.class, () -> service.findAccount(id));
        assertThrows(AccessDeniedException.class, () -> service.resetPassword(id, password));
        assertThrows(AccessDeniedException.class, () -> service.disableAccount(id));
        assertThrows(AccessDeniedException.class, () -> service.restoreAccess(id, password));
    }
}
