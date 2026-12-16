package it.picus.requests.infrastructure;

import it.picus.matching.api.ProviderKey;
import it.picus.matching.api.ProviderKind;
import it.picus.requests.api.ProposalReason;
import it.picus.requests.api.ProposalStatus;
import it.picus.requests.api.ServingProviderLookup;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
public class JpaServingProviderLookup implements ServingProviderLookup {
    private final SpringDataProviderProposalRepository proposals;

    public JpaServingProviderLookup(SpringDataProviderProposalRepository proposals) {
        this.proposals = proposals;
    }

    @Override public Map<UUID, ProviderKey> servingProviders() {
        var result = new HashMap<UUID, ProviderKey>();
        for (var row : proposals.findServing(ProposalStatus.ACCEPTED, ProposalStatus.CLOSED, ProposalReason.REQUEST_COMPLETED)) {
            result.put((UUID) row[0], new ProviderKey((ProviderKind) row[1], (UUID) row[2]));
        }
        return result;
    }
}
