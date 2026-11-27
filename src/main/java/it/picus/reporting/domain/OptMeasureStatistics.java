
package it.picus.reporting.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Statistiche aggregate di una organizzazione OPT
 * per una misura e un periodo trimestrale.
 *
 * Non contiene dati identificativi dei beneficiari.
 */
public record OptMeasureStatistics(

        UUID id,

        UUID organizationId,

        UUID measureId,

        ReportingPeriod period,

        BeneficiaryStatistics statistics,

        Instant updatedAt

) {

    public OptMeasureStatistics {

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
                period,
                "period"
        );

        Objects.requireNonNull(
                statistics,
                "statistics"
        );

        Objects.requireNonNull(
                updatedAt,
                "updatedAt"
        );
    }

    // =============================================
    // CREAZIONE DELLE STATISTICHE
    // =============================================

    public static OptMeasureStatistics create(

            UUID id,

            UUID organizationId,

            UUID measureId,

            ReportingPeriod period,

            BeneficiaryStatistics statistics,

            Instant now

    ) {

        return new OptMeasureStatistics(

                id,

                organizationId,

                measureId,

                period,

                statistics,

                now
        );
    }

    // =============================================
    // AGGIORNAMENTO DEI CONTEGGI
    // =============================================

    public OptMeasureStatistics update(

            BeneficiaryStatistics newStatistics,

            Instant now

    ) {

        Objects.requireNonNull(
                newStatistics,
                "newStatistics"
        );

        Objects.requireNonNull(now, "now");

        if (now.isBefore(updatedAt)) {

            throw new IllegalArgumentException(
                    "Timestamp di aggiornamento non valido"
            );
        }

        return new OptMeasureStatistics(

                id,

                organizationId,

                measureId,

                period,

                newStatistics,

                now
        );
    }
}
