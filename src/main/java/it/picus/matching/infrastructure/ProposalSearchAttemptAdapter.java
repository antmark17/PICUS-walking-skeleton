package it.picus.matching.infrastructure;

import it.picus.matching.api.ProviderKey;
import it.picus.matching.application.SearchAttemptLookup;
import it.picus.requests.api.ProposalSearchHistoryLookup;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ProposalSearchAttemptAdapter implements SearchAttemptLookup {
    private final ProposalSearchHistoryLookup history;
    public ProposalSearchAttemptAdapter(ProposalSearchHistoryLookup history) { this.history = history; }
    @Override public Set<ProviderKey> excludedInCurrentCycle(UUID requestId) { return history.excludedInCurrentCycle(requestId); }
}
