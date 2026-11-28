package it.picus.requests.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record RequestEventView(UUID id, UUID requestId, long sequence, RequestEventType type, UUID entityId,
        String actorUsername, String actorRole, Instant occurredAt, Optional<String> reasonCode) {}
