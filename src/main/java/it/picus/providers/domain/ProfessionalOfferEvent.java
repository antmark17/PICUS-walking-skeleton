package it.picus.providers.domain;

import it.picus.providers.api.*;
import java.time.Instant;
import java.util.UUID;

public record ProfessionalOfferEvent(UUID id, UUID offerId, long offerVersion, ProviderOfferStatus status,
        String actorUsername, String actorRole, Instant occurredAt, OfferReviewReason reason) {}
