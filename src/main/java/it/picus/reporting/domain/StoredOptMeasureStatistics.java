package it.picus.reporting.domain;

import java.util.Objects;

public record StoredOptMeasureStatistics(

        OptMeasureStatistics statistics,

        long version

) {

    public StoredOptMeasureStatistics {

        Objects.requireNonNull(
                statistics,
                "statistics"
        );

        if (version < 0) {

            throw new IllegalArgumentException(
                    "Versione non valida"
            );
        }
    }
}