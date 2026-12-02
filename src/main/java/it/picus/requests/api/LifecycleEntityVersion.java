package it.picus.requests.api;

import java.util.*;

public record LifecycleEntityVersion(UUID id, long version) {
    public LifecycleEntityVersion { Objects.requireNonNull(id); if (version < 0) throw new IllegalArgumentException("Versione non valida"); }
}
