package it.picus.requests.api;

import java.util.List;
import java.util.UUID;

public interface ProposalUseCases {
    ProposalView propose(UUID requestId, ProposeCommand command);
    ProposalView accept(UUID proposalId, long expectedVersion);
    ProposalView decline(UUID proposalId, long expectedVersion, ProposalReason reason);
    ProposalView withdraw(UUID proposalId, long expectedVersion, ProposalReason reason);
    long restartSearch(UUID requestId, long expectedCycle, ProposalReason reason);
    List<ProposalView> listIncoming();
    long countPendingIncoming();
    ProposalView getProposal(UUID proposalId);
    List<RequestEventView> getProposalHistory(UUID proposalId);
    ProposalHistoryView getForRequest(UUID requestId);
}
