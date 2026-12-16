package it.picus.identity.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.domain.OptAccount;
import it.picus.identity.infrastructure.persistence.OptAccountService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OptAccountManagementServiceTest {

    private static final UUID OPT_ID =
            UUID.randomUUID();

    private static final String USERNAME =
            "opt_test";

    private static final String PASSWORD =
            "password-sintetica-test";

    private OptAccountService accounts;
    private CurrentActorProvider actorProvider;
    private OptAccountManagementService service;

    @BeforeEach
    void setUp() {

        accounts = mock(OptAccountService.class);

        actorProvider =
                mock(CurrentActorProvider.class);

        service = new OptAccountManagementService(
                accounts,
                actorProvider
        );
    }

    @Test
    void bancoCanCreateAccount() {

        authenticateBanco();

        service.createAccount(
                OPT_ID,
                USERNAME,
                PASSWORD
        );

        verify(accounts).create(
                OPT_ID,
                USERNAME,
                PASSWORD
        );
    }

    @Test
    void bancoCanReadAccountStatus() {

        authenticateBanco();

        when(accounts.findByOrganizationId(OPT_ID))
                .thenReturn(Optional.of(
                        new OptAccount(
                                OPT_ID,
                                USERNAME,
                                "synthetic-hash",
                                true
                        )
                ));

        OptAccountManagementService.AccountStatus status =
                service.findAccount(OPT_ID)
                        .orElseThrow();

        assertEquals(OPT_ID, status.organizationId());
        assertEquals(USERNAME, status.username());
        assertTrue(status.enabled());

        assertFalse(
                status.toString()
                        .contains("synthetic-hash")
        );
    }

    @Test
    void bancoCanReadDisabledAccountStatus() {

        authenticateBanco();

        when(accounts.findByOrganizationId(OPT_ID))
                .thenReturn(Optional.of(
                        new OptAccount(
                                OPT_ID,
                                USERNAME,
                                "synthetic-hash",
                                false
                        )
                ));

        assertFalse(
                service.findAccount(OPT_ID)
                        .orElseThrow()
                        .enabled()
        );
    }

    @Test
    void bancoCanResetPassword() {

        authenticateBanco();

        service.resetPassword(
                OPT_ID,
                PASSWORD
        );

        verify(accounts).resetPassword(
                OPT_ID,
                PASSWORD
        );
    }

    @Test
    void bancoCanDisableAccount() {

        authenticateBanco();

        service.disableAccount(OPT_ID);

        verify(accounts).disable(OPT_ID);
    }

    @Test
    void returnsEmptyForMissingAccount() {

        authenticateBanco();

        when(accounts.findByOrganizationId(OPT_ID))
                .thenReturn(Optional.empty());

        assertTrue(
                service.findAccount(OPT_ID)
                        .isEmpty()
        );
    }

    @Test
    void optCannotManageAccountsIncludingItsOwn() {

        when(actorProvider.currentActor())
                .thenReturn(new AuthenticatedActor(
                        USERNAME,
                        ActorRole.OPT,
                        Optional.of(OPT_ID)
                ));

        assertAllOperationsDenied();
    }

    @Test
    void operatorCannotManageOptAccounts() {

        when(actorProvider.currentActor())
                .thenReturn(new AuthenticatedActor(
                        "operator_test",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(UUID.randomUUID())
                ));

        assertAllOperationsDenied();
    }

    @Test
    void unauthenticatedActorCannotManageAccounts() {

        when(actorProvider.currentActor())
                .thenThrow(new AccessDeniedException(
                        "Nessun attore autenticato"
                ));

        assertAllOperationsDenied();
    }

    private void assertAllOperationsDenied() {

        assertThrows(
                AccessDeniedException.class,
                () -> service.createAccount(
                        OPT_ID,
                        USERNAME,
                        PASSWORD
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.findAccount(OPT_ID)
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.resetPassword(
                        OPT_ID,
                        PASSWORD
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.disableAccount(OPT_ID)
        );

        verifyNoInteractions(accounts);
    }

    private void authenticateBanco() {

        when(actorProvider.currentActor())
                .thenReturn(new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.empty()
                ));
    }
}