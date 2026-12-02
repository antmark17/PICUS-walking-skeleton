package it.picus.requests.api;

import it.picus.requests.domain.RequestStatus;
import java.util.*;

/** Stato monotono della richiesta e versioni delle entita attive lette prima della decisione. */
public record LifecycleExpectation(UUID requestId, RequestStatus status,
        Optional<LifecycleEntityVersion> proposal, Optional<LifecycleEntityVersion> appointment) {
    public LifecycleExpectation {
        Objects.requireNonNull(requestId); Objects.requireNonNull(status);
        Objects.requireNonNull(proposal); Objects.requireNonNull(appointment);
    }
}
