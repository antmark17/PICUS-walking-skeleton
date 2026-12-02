package it.picus.requests.domain;

import java.util.Objects;
import java.util.UUID;

public record SearchCycle(UUID requestId, long number, Long version) {
    public SearchCycle {
        Objects.requireNonNull(requestId, "requestId");
        if (number < 1 || (version != null && version < 0)) throw new IllegalArgumentException("Ciclo non valido");
    }
    public SearchCycle next() {
        if (number == Long.MAX_VALUE) throw new IllegalStateException("Limite cicli raggiunto");
        return new SearchCycle(requestId, number + 1, version);
    }
}
