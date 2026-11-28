package it.picus.matching.api;

import java.util.Objects;
import java.util.UUID;

/** Identita stabile dell'erogatore: cambiare offerta non azzera i tentativi. */
public record ProviderKey(ProviderKind kind, UUID id) {
    public ProviderKey { Objects.requireNonNull(kind, "kind"); Objects.requireNonNull(id, "id"); }
}
