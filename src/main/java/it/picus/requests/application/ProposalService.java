package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.providers.api.ProviderSelectionLookup;
import it.picus.providers.api.ProviderSelectionView;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProposalService implements ProposalUseCases {
    private final ServiceRequestRepository requests;
    private final ProposalRepository proposals;
    private final RequestEventRepository events;
    private final CurrentActorProvider actors;
    private final CurrentProposalRecipientProvider recipients;
    private final MatchingUseCases matching;
    private final ProviderSelectionLookup offers;
    private final ProposalQueryService queries;
    private final Clock clock;
    public ProposalService(ServiceRequestRepository requests, ProposalRepository proposals, RequestEventRepository events,
            CurrentActorProvider actors, CurrentProposalRecipientProvider recipients, MatchingUseCases matching,
            ProviderSelectionLookup offers, ProposalQueryService queries, @Qualifier("proposalClock") Clock clock) {
        this.requests = requests; this.proposals = proposals; this.events = events; this.actors = actors;
        this.recipients = recipients; this.matching = matching; this.offers = offers; this.queries = queries; this.clock = clock;
    }

    @org.springframework.beans.factory.annotation.Autowired private org.springframework.context.ApplicationEventPublisher publisher;
    @Override @Transactional public ProposalView propose(UUID requestId, ProposeCommand command) {
        var actor = requireBanco();
        Objects.requireNonNull(command, "command");
        ServiceRequest request = lockRequest(requestId);
        requireNoActive(requestId);
        SearchCycle cycle = requireCycle(requestId, command.expectedCycle());
        if (command.offerId() == null || command.expectedOfferVersion() < 0 || command.selectionReason() == null) {
            throw new IllegalArgumentException("Selezione offerta non valida");
        }
        MatchingResult result = matching.findCandidates(requestId);
        if (result.missingDependencies().contains(MatchingDependency.SEARCH_ATTEMPTS)) {
            throw new ProposalIntegrationException("Storico dei tentativi non collegato");
        }
        if (!result.complete() && !command.incompleteSearchAcknowledged()) {
            throw new ProposalIntegrationException("Il Banco deve confermare esplicitamente la ricerca parziale");
        }
        var ordered = new ArrayList<>(result.candidates()); ordered.addAll(result.remoteFallback());
        int position = -1;
        for (int index = 0; index < ordered.size(); index++) if (ordered.get(index).offerId().equals(command.offerId())) position = index;
        if (position < 0) throw new ProposalConflictException("Offerta non piu candidabile nel ciclo corrente");
        ProviderCandidateDto candidate = ordered.get(position);
        // Difesa aggiuntiva: anche un risultato di matching obsoleto o incoerente non autorizza l'autoassegnazione.
        if ((candidate.provider().kind() == ProviderKind.OPT && candidate.provider().id().equals(request.getOrganizationId()))
                || (candidate.recipient().type() == ProposalRecipient.Type.OPT_ORGANIZATION
                && candidate.recipient().id().equals(request.getOrganizationId()))) {
            throw new ProposalConflictException("La OPT richiedente non puo essere anche l'erogatrice della stessa richiesta");
        }
        if (position > 0 && command.selectionReason() != ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE) {
            throw new ProposalConflictException("Scelta fuori ordine da confermare e motivare esplicitamente");
        }
        ProviderSelectionView offer = lockOffer(command.offerId(), command.expectedOfferVersion(), candidate.provider());
        if (candidate.offerVersion() != command.expectedOfferVersion() || !offer.measureId().equals(request.getMeasureId().orElseThrow())
                || !candidate.provider().equals(offer.provider()) || !candidate.recipient().equals(offer.recipient())) {
            throw new ProposalConflictException("La selezione e cambiata: ripetere la ricerca");
        }
        long currentNumber = cycle == null ? 0 : cycle.number();
        if (proposals.findForRequest(requestId).stream().anyMatch(previous -> previous.cycle() == currentNumber
                && !previous.active() && previous.provider().equals(candidate.provider()))) {
            throw new ProposalConflictException("Erogatore gia tentato: serve un nuovo ciclo esplicito del Banco");
        }
        if (cycle == null) {
            cycle = saveCycle(new SearchCycle(requestId, 1, null));
            append(requestId, RequestEventType.SEARCH_CYCLE_STARTED, requestId, actor, null);
        }
        ProviderProposal proposal = ProviderProposal.pending(requestId, cycle.number(), offer.offerId(), offer.offerVersion(),
                offer.provider(), offer.recipient(), position + 1, command.selectionReason(),
                result.missingDependencies(), command.incompleteSearchAcknowledged(), clock.instant());
        var saved = save(proposal, RequestEventType.PROPOSAL_CREATED, actor, command.selectionReason().name());
        publisher.publishEvent(new ProposalSubmitted(saved.id(), saved.recipient(), request.getMisuraRichiesta()));
        return ProposalViews.proposal(saved);
    }
    @Override @Transactional public ProposalView accept(UUID proposalId, long expectedVersion) {
        var recipient = recipients.currentRecipient();
        var actor = actors.currentActor();
        ProviderProposal proposal = lockProposal(proposalId, expectedVersion, recipient);
        requirePending(proposal);
        ProviderSelectionView offer = lockOffer(proposal.offerId(), proposal.offerVersion(), proposal.provider());
        if (!proposal.recipient().equals(offer.recipient())) {
            throw new ProposalConflictException("Destinatario dell'offerta modificato");
        }
        return ProposalViews.proposal(save(proposal.accept(clock.instant()), RequestEventType.PROPOSAL_ACCEPTED, actor, null));
    }
    @Override @Transactional public ProposalView decline(UUID proposalId, long expectedVersion, ProposalReason reason) {
        var recipient = recipients.currentRecipient();
        var actor = actors.currentActor();
        ProviderProposal proposal = lockProposal(proposalId, expectedVersion, recipient);
        ProviderProposal declined = proposal.decline(reason, clock.instant());
        return ProposalViews.proposal(save(declined, RequestEventType.PROPOSAL_DECLINED, actor, reason.name()));
    }
    @Override @Transactional public ProposalView withdraw(UUID proposalId, long expectedVersion, ProposalReason reason) {
        var actor = requireBanco();
        if (reason == ProposalReason.REQUEST_CANCELLED) throw new IllegalArgumentException("Usare l'annullamento coordinato della richiesta");
        ProviderProposal proposal = lockProposal(proposalId, expectedVersion, null);
        ProviderProposal withdrawn = proposal.withdraw(reason, clock.instant());
        return ProposalViews.proposal(save(withdrawn, RequestEventType.PROPOSAL_WITHDRAWN, actor, reason.name()));
    }
    @Override @Transactional public long restartSearch(UUID requestId, long expectedCycle, ProposalReason reason) {
        var actor = requireBanco();
        lockRequest(requestId); requireNoActive(requestId);
        SearchCycle cycle = requireCycle(requestId, expectedCycle);
        if (reason != ProposalReason.BANCO_REASSESSMENT && reason != ProposalReason.AVAILABILITY_RECHECK) {
            throw new IllegalArgumentException("Motivo di riavvio ricerca obbligatorio");
        }
        SearchCycle next = saveCycle(cycle == null ? new SearchCycle(requestId, 1, null) : cycle.next());
        append(requestId, cycle == null ? RequestEventType.SEARCH_CYCLE_STARTED : RequestEventType.SEARCH_CYCLE_RESTARTED,
                requestId, actor, reason.name());
        return next.number();
    }
    @Override public List<ProposalView> listIncoming() { return queries.listIncoming(); }
    @Override public long countPendingIncoming() { return queries.countPendingIncoming(); }
    @Override public ProposalView getProposal(UUID id) { return queries.getProposal(id); }
    @Override public List<RequestEventView> getProposalHistory(UUID id) { return queries.getProposalHistory(id); }
    @Override public ProposalHistoryView getForRequest(UUID id) { return queries.getForRequest(id); }

    private ServiceRequest lockRequest(UUID id) {
        Objects.requireNonNull(id, "requestId");
        ServiceRequest request;
        try { request = requests.findByIdForUpdate(id).orElseThrow(() -> new RequestNotFoundException(id)); }
        catch (ConcurrencyFailureException ex) { throw new ProposalConflictException("Richiesta modificata contemporaneamente: riprovare", ex); }
        if (request.getStatus() != RequestStatus.IN_ELABORAZIONE) throw new ProposalConflictException("Richiesta non in elaborazione");
        return request;
    }
    private ProviderProposal lockProposal(UUID id, long expectedVersion, ProposalRecipient recipient) {
        if (id == null) throw new ProposalNotFoundException();
        ProviderProposal initial = proposals.findById(id).orElseThrow(ProposalNotFoundException::new);
        if (recipient != null && !initial.recipient().equals(recipient)) throw new ProposalNotFoundException();
        lockRequest(initial.requestId());
        ProviderProposal current;
        try { current = proposals.findByIdForUpdate(id).orElseThrow(ProposalNotFoundException::new); }
        catch (ConcurrencyFailureException ex) { throw new ProposalConflictException("Proposta modificata contemporaneamente: aggiornare i dati", ex); }
        if (recipient != null && !current.recipient().equals(recipient)) throw new ProposalNotFoundException();
        if (expectedVersion < 0 || current.version() == null || current.version() != expectedVersion) {
            throw new ProposalConflictException("Proposta modificata: aggiornare i dati");
        }
        return current;
    }
    private void requireNoActive(UUID requestId) {
        if (proposals.findActive(requestId).isPresent()) throw new ProposalConflictException("Proposta o incarico gia attivo per la richiesta");
    }
    private void requirePending(ProviderProposal proposal) {
        if (proposal.status() != ProposalStatus.PENDING) throw new ProposalConflictException("Proposta non piu pendente");
    }
    private SearchCycle requireCycle(UUID requestId, long expected) {
        var cycle = proposals.findCycle(requestId).orElse(null);
        if (expected < 0 || (cycle == null ? 0 : cycle.number()) != expected) throw new ProposalConflictException("Ciclo ricerca cambiato: aggiornare i dati");
        return cycle;
    }
    private ProviderSelectionView lockOffer(UUID id, long expectedVersion, ProviderKey provider) {
        ProviderSelectionView offer;
        try { offer = offers.lockEligible(id, provider).orElseThrow(() -> new ProposalConflictException("Offerta non piu attiva e approvata")); }
        catch (ConcurrencyFailureException ex) { throw new ProposalConflictException("Offerta modificata contemporaneamente: aggiornare i dati", ex); }
        if (offer.offerVersion() != expectedVersion) throw new ProposalConflictException("Offerta modificata: il Banco deve rinnovare la proposta");
        return offer;
    }
    private SearchCycle saveCycle(SearchCycle cycle) {
        try { return proposals.saveCycle(cycle); }
        catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) { throw new ProposalConflictException("Ciclo ricerca modificato contemporaneamente", ex); }
    }
    private ProviderProposal save(ProviderProposal proposal, RequestEventType type, AuthenticatedActor actor, String reason) {
        try {
            var saved = proposals.save(proposal);
            append(saved.requestId(), type, saved.id(), actor, reason);
            return saved;
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) { throw new ProposalConflictException("Proposta o incarico modificato contemporaneamente", ex); }
    }
    private void append(UUID requestId, RequestEventType type, UUID entityId, AuthenticatedActor actor, String reason) {
        events.append(RequestEvent.create(requestId, type, entityId, actor.username(), actor.role().name(), clock.instant(), reason));
    }
    private AuthenticatedActor requireBanco() {
        var actor = actors.currentActor();
        if (actor.role() != ActorRole.BANCO) throw new AccessDeniedException("Operazione riservata al Banco");
        return actor;
    }
}
