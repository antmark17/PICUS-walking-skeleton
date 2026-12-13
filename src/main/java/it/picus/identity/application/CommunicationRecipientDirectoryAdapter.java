package it.picus.identity.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorDirectory;
import it.picus.organizations.api.OrganizationLookup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CommunicationRecipientDirectoryAdapter implements CommunicationRecipientDirectory {
    private final OrganizationLookup organizations;
    private final OperatorDirectory operators;
    private final OptAccountService optAccounts;
    private final OperatorAccountService operatorAccounts;

    public CommunicationRecipientDirectoryAdapter(OrganizationLookup organizations, OperatorDirectory operators,
            OptAccountService optAccounts, OperatorAccountService operatorAccounts) {
        this.organizations = organizations;
        this.operators = operators;
        this.optAccounts = optAccounts;
        this.operatorAccounts = operatorAccounts;
    }

    @Override public List<Recipient> listEligible(ActorRole role) {
        var ids = switch (role) {
            case OPT -> organizations.listKnown().stream().map(o -> o.id());
            case OPERATORE -> operators.listActive().stream().map(o -> o.id());
            default -> throw new IllegalArgumentException("Categoria destinatari non valida");
        };
        return ids.distinct().map(id -> findEligible(role, id)).flatMap(Optional::stream)
                .sorted(Comparator.comparing(Recipient::displayName).thenComparing(Recipient::id)).toList();
    }

    @Override public Optional<Recipient> findEligible(ActorRole role, UUID id) {
        if (id == null) return Optional.empty();
        return switch (role) {
            case OPT -> organizations.lookup(id).flatMap(o -> optAccounts.findByOrganizationId(id)
                    .filter(a -> a.enabled()).map(a -> new Recipient(role, id, a.username(), o.name())));
            case OPERATORE -> operators.findById(id).filter(o -> o.active() && o.personalAccountEligible())
                    .flatMap(o -> operatorAccounts.findByOperatorId(id).filter(a -> a.enabled())
                            .map(a -> new Recipient(role, id, a.username(), o.firstName() + " " + o.lastName())));
            default -> Optional.empty();
        };
    }
}
