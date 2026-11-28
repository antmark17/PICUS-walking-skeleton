package it.picus.requests.domain;

import it.picus.requests.api.RequestEventType;
import java.time.Instant;
import java.util.UUID;

public record RequestEvent(UUID id, UUID requestId, long sequence, RequestEventType type, UUID entityId,
        String actorUsername, String actorRole, Instant occurredAt, String reasonCode) {
    public static RequestEvent create(UUID requestId, RequestEventType type, UUID entityId, String actorUsername,
            String actorRole, Instant occurredAt, String reasonCode) {
        return new RequestEvent(UUID.randomUUID(), requestId, 0, type, entityId, actorUsername, actorRole, occurredAt, reasonCode);
    }
}
