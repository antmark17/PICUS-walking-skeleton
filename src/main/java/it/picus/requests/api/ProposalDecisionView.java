package it.picus.requests.api;

import it.picus.matching.api.MatchingDependency;
import java.util.Set;

/** Dettagli della scelta Banco, non inclusi nell'inbox del destinatario. */
public record ProposalDecisionView(ProposalView proposal, int selectedRank, ProposalSelectionReason selectionReason,
        Set<MatchingDependency> missingAtSelection, boolean incompleteSearchAcknowledged) {
    public ProposalDecisionView { missingAtSelection = Set.copyOf(missingAtSelection); }
}
