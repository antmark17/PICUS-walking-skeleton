package it.picus.providers.domain;

import it.picus.providers.api.OfferReviewReason;
import it.picus.providers.api.ProviderOfferStatus;
import java.time.Instant;
import java.util.UUID;

public record ProviderOfferEvent(UUID id, UUID offerId, long offerVersion, ProviderOfferStatus status,
        String actorUsername, String actorRole, Instant occurredAt, OfferReviewReason reason,
        boolean approvedVersionRetained) {
    public ProviderOfferEvent(UUID id, UUID offerId, long offerVersion, ProviderOfferStatus status,
            String actorUsername, String actorRole, Instant occurredAt, OfferReviewReason reason) {
        this(id, offerId, offerVersion, status, actorUsername, actorRole, occurredAt, reason, false);
    }
}
