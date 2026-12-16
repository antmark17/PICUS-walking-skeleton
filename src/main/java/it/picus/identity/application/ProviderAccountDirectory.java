package it.picus.identity.application;

import it.picus.identity.api.ProviderAccountLookup;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.operators.api.OperatorDirectory;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProviderAccountDirectory implements ProviderAccountLookup {
    private final OptAccountService optAccounts;
    private final OperatorAccountService operatorAccounts;
    private final OperatorDirectory operators;

    public ProviderAccountDirectory(OptAccountService optAccounts, OperatorAccountService operatorAccounts,
            OperatorDirectory operators) {
        this.optAccounts = optAccounts;
        this.operatorAccounts = operatorAccounts;
        this.operators = operators;
    }

    @Override public boolean organizationHasActiveAccount(UUID organizationId) {
        return organizationId != null
                && optAccounts.findByOrganizationId(organizationId).filter(a -> a.enabled()).isPresent();
    }

    @Override public boolean operatorHasActiveAccount(UUID operatorId) {
        return operatorId != null
                && operators.findById(operatorId).filter(o -> o.active() && o.personalAccountEligible()).isPresent()
                && operatorAccounts.findByOperatorId(operatorId).filter(a -> a.enabled()).isPresent();
    }
}
