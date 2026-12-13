package it.picus.providers.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record OfferEventView(UUID id, UUID offerId, long offerVersion, ProviderOfferStatus status,
        String actorUsername, String actorRole, Instant occurredAt, Optional<OfferReviewReason> reason,
        boolean approvedVersionRetained) {}
