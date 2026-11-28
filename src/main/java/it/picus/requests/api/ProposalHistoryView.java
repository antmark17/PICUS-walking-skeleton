package it.picus.requests.api;

import java.util.*;

public record ProposalHistoryView(UUID requestId, long currentCycle, List<ProposalDecisionView> proposals,
        Optional<UUID> activeProposalId, List<RequestEventView> events) {
    public ProposalHistoryView { proposals = List.copyOf(proposals); events = List.copyOf(events); }
}
