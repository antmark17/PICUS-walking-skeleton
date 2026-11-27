package it.picus.reporting.api;

import java.util.Objects;
import java.util.UUID;

public record MeasureSummaryDto(
        UUID id,
        String description,
        boolean active
) {

    public MeasureSummaryDto {

        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(description, "description");

        description = description.strip();

        if (description.isBlank()) {
            throw new IllegalArgumentException(
                    "Descrizione della misura obbligatoria"
            );
        }
    }
}