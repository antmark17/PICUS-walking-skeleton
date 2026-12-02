package it.picus.requests.api;

import java.util.Optional;
import java.util.UUID;

/** Contratto interno per il prossimo incremento appuntamenti. */
public interface AcceptedAssignmentLookup {
    Optional<ProposalView> findAccepted(UUID requestId);
}
