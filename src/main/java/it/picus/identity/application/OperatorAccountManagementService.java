package it.picus.identity.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Operazioni amministrative riservate al Banco. Nessun hash esposto. */
@Service
@Transactional(readOnly = true)
public class OperatorAccountManagementService {
    private final OperatorAccountService accounts;
    private final CurrentActorProvider actors;

    public OperatorAccountManagementService(OperatorAccountService accounts,
                                            CurrentActorProvider actors) {
        this.accounts = accounts;
        this.actors = actors;
    }

    public record AccountStatus(UUID operatorId, String username, boolean enabled) {}

    public Optional<AccountStatus> findAccount(UUID operatorId) {
        requireBanco();
        return accounts.findByOperatorId(operatorId).map(account ->
                new AccountStatus(account.operatorId(), account.username(), account.enabled()));
    }

    @Transactional
    public void createAccount(UUID operatorId, String username, String password) {
        requireBanco();
        accounts.create(operatorId, username, password);
    }

    @Transactional
    public void resetPassword(UUID operatorId, String password) {
        requireBanco();
        accounts.resetPassword(operatorId, password);
    }

    @Transactional
    public void disableAccount(UUID operatorId) {
        requireBanco();
        accounts.disable(operatorId);
    }

    @Transactional
    public void restoreAccess(UUID operatorId, String newPassword) {
        requireBanco();
        accounts.restoreAccess(operatorId, newPassword);
    }

    private void requireBanco() {
        if (actors.currentActor().role() != ActorRole.BANCO) {
            throw new AccessDeniedException("Gestione account riservata al Banco");
        }
    }
}
