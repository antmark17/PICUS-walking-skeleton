package it.picus.requests.domain;

import it.picus.matching.api.*;
import it.picus.requests.api.*;
import java.time.Instant;
import java.util.*;

public record ProviderProposal(UUID id, UUID requestId, long cycle, UUID offerId, long offerVersion,
        ProviderKey provider, ProposalRecipient recipient, ProposalStatus status, Instant createdAt,
        Instant answeredAt, Instant endedAt, ProposalReason reason, int selectedRank,
        ProposalSelectionReason selectionReason, Set<MatchingDependency> missingAtSelection,
        boolean incompleteSearchAcknowledged, Long version) {
    public ProviderProposal {
        Objects.requireNonNull(id, "id"); Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(offerId, "offerId"); Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(recipient, "recipient"); Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt"); Objects.requireNonNull(selectionReason, "selectionReason");
        missingAtSelection = Set.copyOf(missingAtSelection);
        if (cycle < 1 || offerVersion < 0 || selectedRank < 1 || (version != null && version < 0)) throw new IllegalArgumentException("Metadati proposta non validi");
        if (!missingAtSelection.isEmpty() && !incompleteSearchAcknowledged) throw new IllegalArgumentException("Ricerca parziale non confermata");
        switch (status) {
            case PENDING -> { if (answeredAt != null || endedAt != null || reason != null) throw new IllegalArgumentException("Proposta pendente gia risolta"); }
            case ACCEPTED -> { if (answeredAt == null || endedAt != null || reason != null) throw new IllegalArgumentException("Accettazione incoerente"); }
            case DECLINED, CLOSED -> { if (answeredAt == null || endedAt == null || reason == null) throw new IllegalArgumentException("Chiusura non motivata"); }
            case WITHDRAWN -> { if (answeredAt != null || endedAt == null || reason == null) throw new IllegalArgumentException("Ritiro incoerente"); }
        }
    }
    public static ProviderProposal pending(UUID requestId, long cycle, UUID offerId, long offerVersion,
            ProviderKey provider, ProposalRecipient recipient, int rank, ProposalSelectionReason selectionReason,
            Set<MatchingDependency> missing, boolean acknowledged, Instant now) {
        return new ProviderProposal(UUID.randomUUID(), requestId, cycle, offerId, offerVersion, provider, recipient,
                ProposalStatus.PENDING, now, null, null, null, rank, selectionReason, missing, acknowledged, null);
    }
    public boolean active() { return status == ProposalStatus.PENDING || status == ProposalStatus.ACCEPTED; }
    public ProviderProposal accept(Instant now) {
        require(ProposalStatus.PENDING);
        return transition(ProposalStatus.ACCEPTED, now, null, null);
    }
    public ProviderProposal decline(ProposalReason reason, Instant now) {
        require(ProposalStatus.PENDING);
        if (reason != ProposalReason.PROVIDER_UNAVAILABLE && reason != ProposalReason.SCHEDULE_NOT_COMPATIBLE
                && reason != ProposalReason.CANNOT_TAKE_ASSIGNMENT) throw new IllegalArgumentException("Motivo di rifiuto non valido");
        return transition(ProposalStatus.DECLINED, now, now, reason);
    }
    public ProviderProposal withdraw(ProposalReason reason, Instant now) {
        require(ProposalStatus.PENDING);
        if (reason != ProposalReason.NO_RESPONSE && reason != ProposalReason.OFFER_CHANGED && reason != ProposalReason.BANCO_REASSESSMENT
                && reason != ProposalReason.PROVIDER_UNAVAILABLE && reason != ProposalReason.REQUEST_CANCELLED) {
            throw new IllegalArgumentException("Motivo di ritiro non valido");
        }
        return transition(ProposalStatus.WITHDRAWN, null, now, reason);
    }
    /** Da usare nell'incremento appuntamenti, nella stessa transazione dell'esito/revoca. */
    public ProviderProposal close(ProposalReason reason, Instant now) {
        require(ProposalStatus.ACCEPTED);
        if (reason != ProposalReason.REQUEST_COMPLETED && reason != ProposalReason.PROVIDER_UNAVAILABLE && reason != ProposalReason.BANCO_REASSESSMENT
                && reason != ProposalReason.REQUEST_CANCELLED && reason != ProposalReason.NO_SHOW) {
            throw new IllegalArgumentException("Motivo di chiusura incarico non valido");
        }
        return transition(ProposalStatus.CLOSED, answeredAt, now, reason);
    }
    private void require(ProposalStatus expected) {
        if (status != expected) throw new ProposalConflictException("Stato proposta non compatibile con l'operazione");
    }
    private ProviderProposal transition(ProposalStatus next, Instant answered, Instant ended, ProposalReason reason) {
        return new ProviderProposal(id, requestId, cycle, offerId, offerVersion, provider, recipient, next, createdAt,
                answered, ended, reason, selectedRank, selectionReason, missingAtSelection, incompleteSearchAcknowledged, version);
    }
}
