package it.picus.providers.infrastructure;

import it.picus.providers.api.*;
import it.picus.providers.domain.ProfessionalOfferEvent;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "professional_offer_events", indexes = @Index(name = "idx_prof_offer_event", columnList = "offer_id,offer_version"))
public class ProfessionalOfferEventEntity {
    @Id private UUID id;
    @Column(name = "offer_id", nullable = false) private UUID offerId;
    @Column(name = "offer_version", nullable = false) private long offerVersion;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ProviderOfferStatus status;
    @Column(name = "actor_username", nullable = false) private String actorUsername;
    @Column(name = "actor_role", nullable = false, length = 32) private String actorRole;
    @Column(name = "occurred_at", nullable = false) private Instant occurredAt;
    @Enumerated(EnumType.STRING) @Column(length = 32) private OfferReviewReason reason;
    @Column(name = "approved_version_retained", nullable = false,
            columnDefinition = "boolean default false") private boolean approvedVersionRetained;
    protected ProfessionalOfferEventEntity() {}
    ProfessionalOfferEventEntity(ProfessionalOfferEvent event) {
        id = event.id(); offerId = event.offerId(); offerVersion = event.offerVersion(); status = event.status();
        actorUsername = event.actorUsername(); actorRole = event.actorRole(); occurredAt = event.occurredAt(); reason = event.reason();
        approvedVersionRetained = event.approvedVersionRetained();
    }
    ProfessionalOfferEvent toDomain() {
        return new ProfessionalOfferEvent(id, offerId, offerVersion, status, actorUsername, actorRole, occurredAt, reason,
                approvedVersionRetained);
    }
}
