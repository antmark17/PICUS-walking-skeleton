package it.picus.requests.api;

import it.picus.matching.api.ProviderKey;
import java.util.Set;
import java.util.UUID;

/** Lettura interna per l'adapter matching, senza nuovi cicli o altre scritture. */
public interface ProposalSearchHistoryLookup {
    Set<ProviderKey> excludedInCurrentCycle(UUID requestId);
}
