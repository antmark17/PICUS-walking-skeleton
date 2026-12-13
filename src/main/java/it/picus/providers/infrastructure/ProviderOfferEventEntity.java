package it.picus.providers.infrastructure;

import it.picus.providers.api.*;
import it.picus.providers.domain.ProviderOfferEvent;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "provider_offer_events", uniqueConstraints =
        @UniqueConstraint(name = "uk_offer_event_version", columnNames = {"offer_id", "offer_version"}))
public class ProviderOfferEventEntity implements Persistable<UUID> {
    @Id private UUID id;
    @Column(name = "offer_id", nullable = false, updatable = false) private UUID offerId;
    @Column(name = "offer_version", nullable = false, updatable = false) private long offerVersion;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32, updatable = false) private ProviderOfferStatus status;
    @Column(name = "actor_username", nullable = false, updatable = false) private String actorUsername;
    @Column(name = "actor_role", nullable = false, length = 32, updatable = false) private String actorRole;
    @Column(name = "occurred_at", nullable = false, updatable = false) private Instant occurredAt;
    @Enumerated(EnumType.STRING) @Column(length = 32, updatable = false) private OfferReviewReason reason;
    @Column(name = "approved_version_retained", nullable = false, updatable = false,
            columnDefinition = "boolean default false")
    private boolean approvedVersionRetained;
    protected ProviderOfferEventEntity() {}
    @Override public UUID getId() { return id; }
    /** Gli eventi si inseriscono sempre: anche un ID gia esistente deve generare conflitto. */
    @Override @Transient public boolean isNew() { return true; }
    ProviderOfferEventEntity(ProviderOfferEvent event) {
        id = event.id(); offerId = event.offerId(); offerVersion = event.offerVersion(); status = event.status();
        actorUsername = event.actorUsername(); actorRole = event.actorRole(); occurredAt = event.occurredAt(); reason = event.reason();
        approvedVersionRetained = event.approvedVersionRetained();
    }
    ProviderOfferEvent toDomain() {
        return new ProviderOfferEvent(id, offerId, offerVersion, status, actorUsername, actorRole, occurredAt, reason,
                approvedVersionRetained);
    }
}
