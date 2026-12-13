package it.picus.organizations.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Anagrafica di un'organizzazione OPT.
 * Non contiene dati identificativi delle persone assistite.
 */
public record Organization(
        UUID id,
        String name,
        String address,
        String taxCode,
        String city,
        String facilityCode,
        Integer assistedCount,
        String activityType
) {

    public Organization {

        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");

        if (name.isBlank()) {
            throw new IllegalArgumentException(
                    "Il nome dell'organizzazione non puo' essere vuoto"
            );
        }

        if (assistedCount != null && assistedCount < 0) {
            throw new IllegalArgumentException(
                    "Il numero di assistiti non puo' essere negativo"
            );
        }
    }

    /**
     * Costruttore compatibile con la baseline V34.
     */
    public Organization(UUID id, String name) {

        this(
                id,
                name,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }
}