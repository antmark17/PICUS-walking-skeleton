
package it.picus.reporting.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Rappresentazione pubblica delle statistiche
 * trimestrali di una organizzazione OPT.
 */
public record OptMeasureStatisticsDto(

        UUID id,

        UUID organizationId,

        UUID measureId,

        int year,

        int quarter,

        BeneficiaryStatisticsDto statistics,

        Instant updatedAt,

        long version

) {

    public OptMeasureStatisticsDto {

        Objects.requireNonNull(id, "id");

        Objects.requireNonNull(
                organizationId,
                "organizationId"
        );

        Objects.requireNonNull(
                measureId,
                "measureId"
        );

        Objects.requireNonNull(
                statistics,
                "statistics"
        );

        Objects.requireNonNull(
                updatedAt,
                "updatedAt"
        );

        if (year < 1 || year > 9999) {

            throw new IllegalArgumentException(
                    "Anno non valido"
            );
        }

        if (quarter < 1 || quarter > 4) {

            throw new IllegalArgumentException(
                    "Trimestre non valido"
            );
        }

        if (version < 0) {

            throw new IllegalArgumentException(
                    "Versione non valida"
            );
        }
    }
}
