package it.picus.identity.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.domain.OptAccount;
import it.picus.identity.infrastructure.persistence.OptAccountService;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Gestione amministrativa degli account organizzativi OPT.
 * Tutte le operazioni sono riservate al Banco.
 */
@Service
@Transactional(readOnly = true)
public class OptAccountManagementService {

    private final OptAccountService accounts;
    private final CurrentActorProvider actorProvider;

    public OptAccountManagementService(
            OptAccountService accounts,
            CurrentActorProvider actorProvider
    ) {

        this.accounts = accounts;
        this.actorProvider = actorProvider;
    }

    /**
     * Rappresentazione amministrativa dell'account.
     * Non espone password o hash delle credenziali.
     */
    public record AccountStatus(
            UUID organizationId,
            String username,
            boolean enabled
    ) {
    }

    @Transactional
    public void createAccount(
            UUID organizationId,
            String username,
            String password
    ) {

        requireBanco();

        accounts.create(
                organizationId,
                username,
                password
        );
    }

    public Optional<AccountStatus> findAccount(
            UUID organizationId
    ) {

        requireBanco();

        return accounts
                .findByOrganizationId(organizationId)
                .map(this::toStatus);
    }

    @Transactional
    public void resetPassword(
            UUID organizationId,
            String newPassword
    ) {

        requireBanco();

        accounts.resetPassword(
                organizationId,
                newPassword
        );
    }

    @Transactional
    public void disableAccount(
            UUID organizationId
    ) {

        requireBanco();

        accounts.disable(organizationId);
    }

    private void requireBanco() {

        AuthenticatedActor actor =
                actorProvider.currentActor();

        if (actor.role() != ActorRole.BANCO) {

            throw new AccessDeniedException(
                    "Gestione account riservata al Banco"
            );
        }
    }

    private AccountStatus toStatus(
            OptAccount account
    ) {

        return new AccountStatus(
                account.organizationId(),
                account.username(),
                account.enabled()
        );
    }
}