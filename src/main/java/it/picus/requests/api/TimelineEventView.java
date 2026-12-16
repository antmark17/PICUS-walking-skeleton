package it.picus.requests.api;

import java.time.Instant;
import java.util.*;

/** Posizione locale alla vista: non rivela quanti eventi privati sono stati esclusi. */
public record TimelineEventView(UUID id, long position, RequestEventType type, UUID entityId,
        String actorRole, Instant occurredAt, Optional<String> reasonCode) {
    public boolean noSuitableProvider() {
        return type == RequestEventType.REQUEST_REJECTED
                && reasonCode.filter(LifecycleReason.NO_SUITABLE_PROVIDER.name()::equals).isPresent();
    }
}
