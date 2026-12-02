package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.ProviderKey;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProposalQueryService implements ProposalSearchHistoryLookup, AcceptedAssignmentLookup {
    private final ProposalRepository repository;
    private final ServiceRequestRepository requests;
    private final RequestEventRepository events;
    private final CurrentActorProvider actors;
    private final CurrentProposalRecipientProvider recipients;
    public ProposalQueryService(ProposalRepository repository, ServiceRequestRepository requests, RequestEventRepository events,
            CurrentActorProvider actors, CurrentProposalRecipientProvider recipients) {
        this.repository = repository; this.requests = requests; this.events = events; this.actors = actors; this.recipients = recipients;
    }
    public List<ProposalView> listIncoming() {
        return repository.findIncoming(recipients.currentRecipient()).stream().map(ProposalViews::proposal).toList();
    }
    public long countPendingIncoming() { return listIncoming().stream().filter(proposal -> proposal.status() == ProposalStatus.PENDING).count(); }
    public ProposalView getProposal(UUID id) { return ProposalViews.proposal(visible(id)); }
    public List<RequestEventView> getProposalHistory(UUID id) {
        ProviderProposal proposal = visible(id);
        boolean banco = actors.currentActor().role() == ActorRole.BANCO;
        return events.findForRequest(proposal.requestId()).stream().filter(event -> event.entityId().equals(proposal.id()))
                .map(event -> ProposalViews.event(event, banco)).toList();
    }
    public ProposalHistoryView getForRequest(UUID requestId) {
        if (actors.currentActor().role() != ActorRole.BANCO) throw new AccessDeniedException("Storico richiesta riservato al Banco");
        requests.findById(Objects.requireNonNull(requestId, "requestId")).orElseThrow(() -> new RequestNotFoundException(requestId));
        return new ProposalHistoryView(requestId, repository.findCycle(requestId).map(SearchCycle::number).orElse(0L),
                repository.findForRequest(requestId).stream().map(ProposalViews::decision).toList(),
                repository.findActive(requestId).map(ProviderProposal::id),
                events.findForRequest(requestId).stream().map(event -> ProposalViews.event(event, true)).toList());
    }
    @Override public Set<ProviderKey> excludedInCurrentCycle(UUID requestId) {
        long cycle = repository.findCycle(requestId).map(SearchCycle::number).orElse(0L);
        return repository.findForRequest(requestId).stream().filter(proposal -> proposal.cycle() == cycle && !proposal.active())
                .map(ProviderProposal::provider).collect(Collectors.toUnmodifiableSet());
    }
    @Override public Optional<ProposalView> findAccepted(UUID requestId) {
        return repository.findActive(requestId).filter(proposal -> proposal.status() == ProposalStatus.ACCEPTED).map(ProposalViews::proposal);
    }
    private ProviderProposal visible(UUID id) {
        var actor = actors.currentActor();
        var recipient = actor.role() == ActorRole.BANCO ? null : recipients.currentRecipient();
        if (id == null) throw new ProposalNotFoundException();
        ProviderProposal proposal = repository.findById(id).orElseThrow(ProposalNotFoundException::new);
        if (recipient != null && !proposal.recipient().equals(recipient)) throw new ProposalNotFoundException();
        return proposal;
    }
}
