package it.picus.requests.domain;

import it.picus.matching.api.ProposalRecipient;
import java.util.*;

public interface ProposalRepository {
    ProviderProposal save(ProviderProposal proposal);
    Optional<ProviderProposal> findById(UUID id);
    Optional<ProviderProposal> findByIdForUpdate(UUID id);
    Optional<ProviderProposal> findActive(UUID requestId);
    List<ProviderProposal> findForRequest(UUID requestId);
    List<ProviderProposal> findIncoming(ProposalRecipient recipient);
    Optional<SearchCycle> findCycle(UUID requestId);
    SearchCycle saveCycle(SearchCycle cycle);
}
