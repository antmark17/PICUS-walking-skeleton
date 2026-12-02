package it.picus.requests.infrastructure;

import it.picus.matching.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.ProviderProposal;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "provider_proposals", uniqueConstraints =
        @UniqueConstraint(name = "uk_proposal_active_request", columnNames = "active_request_id"), indexes = {
        @Index(name = "ix_proposal_request_cycle", columnList = "request_id,cycle_number"),
        @Index(name = "ix_proposal_recipient", columnList = "recipient_type,recipient_id")})
@Check(constraints = "((status in ('PENDING','ACCEPTED')) and active_request_id is not null and active_request_id = request_id) "
        + "or ((status in ('DECLINED','WITHDRAWN','CLOSED')) and active_request_id is null)")
public class ProviderProposalEntity {
    @Id private UUID id;
    @Column(name = "request_id", nullable = false) private UUID requestId;
    @Column(name = "cycle_number", nullable = false) private long cycleNumber;
    @Column(name = "offer_id", nullable = false) private UUID offerId;
    @Column(name = "offer_version", nullable = false) private long offerVersion;
    @Enumerated(EnumType.STRING) @Column(name = "provider_kind", nullable = false, length = 32) private ProviderKind providerKind;
    @Column(name = "provider_id", nullable = false) private UUID providerId;
    @Enumerated(EnumType.STRING) @Column(name = "recipient_type", nullable = false, length = 32) private ProposalRecipient.Type recipientType;
    @Column(name = "recipient_id", nullable = false) private UUID recipientId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ProposalStatus status;
    @Column(name = "active_request_id") private UUID activeRequestId;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "answered_at") private Instant answeredAt;
    @Column(name = "ended_at") private Instant endedAt;
    @Enumerated(EnumType.STRING) @Column(length = 32) private ProposalReason reason;
    @Column(name = "selected_rank", nullable = false) private int selectedRank;
    @Enumerated(EnumType.STRING) @Column(name = "selection_reason", nullable = false, length = 40) private ProposalSelectionReason selectionReason;
    @ElementCollection
    @CollectionTable(name = "proposal_selection_gaps", joinColumns = @JoinColumn(name = "proposal_id"))
    @Enumerated(EnumType.STRING) @Column(name = "dependency", nullable = false, length = 40)
    private Set<MatchingDependency> missingAtSelection = new HashSet<>();
    @Column(name = "partial_search_acknowledged", nullable = false) private boolean incompleteSearchAcknowledged;
    @Version private Long version;
    protected ProviderProposalEntity() {}
    static ProviderProposalEntity from(ProviderProposal proposal) {
        var entity = new ProviderProposalEntity();
        entity.id = proposal.id(); entity.requestId = proposal.requestId(); entity.cycleNumber = proposal.cycle();
        entity.offerId = proposal.offerId(); entity.offerVersion = proposal.offerVersion();
        entity.providerKind = proposal.provider().kind(); entity.providerId = proposal.provider().id();
        entity.recipientType = proposal.recipient().type(); entity.recipientId = proposal.recipient().id();
        entity.status = proposal.status(); entity.activeRequestId = proposal.active() ? proposal.requestId() : null;
        entity.createdAt = proposal.createdAt(); entity.answeredAt = proposal.answeredAt(); entity.endedAt = proposal.endedAt(); entity.reason = proposal.reason();
        entity.selectedRank = proposal.selectedRank(); entity.selectionReason = proposal.selectionReason();
        entity.missingAtSelection = new HashSet<>(proposal.missingAtSelection()); entity.incompleteSearchAcknowledged = proposal.incompleteSearchAcknowledged();
        entity.version = proposal.version();
        return entity;
    }
    ProviderProposal toDomain() {
        return new ProviderProposal(id, requestId, cycleNumber, offerId, offerVersion, new ProviderKey(providerKind, providerId),
                new ProposalRecipient(recipientType, recipientId), status, createdAt, answeredAt, endedAt, reason,
                selectedRank, selectionReason, missingAtSelection, incompleteSearchAcknowledged, version);
    }
}
