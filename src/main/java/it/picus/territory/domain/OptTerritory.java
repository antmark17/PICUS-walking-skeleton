package it.picus.territory.domain;

import java.util.Objects;
import java.util.UUID;

public record OptTerritory(UUID organizationId, String municipalityCode, Long version) {
    public OptTerritory {
        Objects.requireNonNull(organizationId, "organizationId");
        municipalityCode = Municipality.canonicalCode(municipalityCode);
        if (version != null && version < 0) throw new IllegalArgumentException("Versione non valida");
    }
}
