package it.picus.requests.application;

import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.util.Optional;

final class ProposalViews {
    private ProposalViews() {}
    static ProposalView proposal(ProviderProposal proposal) {
        return new ProposalView(proposal.id(), proposal.requestId(), proposal.cycle(), proposal.offerId(), proposal.offerVersion(),
                proposal.provider(), proposal.recipient(), proposal.status(), proposal.version(), proposal.createdAt(),
                Optional.ofNullable(proposal.answeredAt()), Optional.ofNullable(proposal.endedAt()), Optional.ofNullable(proposal.reason()));
    }
    static ProposalDecisionView decision(ProviderProposal proposal) {
        return new ProposalDecisionView(proposal(proposal), proposal.selectedRank(), proposal.selectionReason(),
                proposal.missingAtSelection(), proposal.incompleteSearchAcknowledged());
    }
    static RequestEventView event(RequestEvent event, boolean banco) {
        String reason = !banco && event.type() == RequestEventType.PROPOSAL_CREATED ? null : event.reasonCode();
        return new RequestEventView(event.id(), event.requestId(), event.sequence(), event.type(), event.entityId(),
                banco ? event.actorUsername() : "", event.actorRole(), event.occurredAt(), Optional.ofNullable(reason));
    }
}
