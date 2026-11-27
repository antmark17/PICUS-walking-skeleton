
package it.picus.reporting.api;

import java.util.UUID;

/**
 * Filtri per la consultazione delle statistiche OPT.
 *
 * Anno e trimestre sono obbligatori.
 * Organizzazione e misura sono facoltative.
 */
public record OptStatisticsFilter(

        int year,

        int quarter,

        UUID organizationId,

        UUID measureId

) {

    public OptStatisticsFilter {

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
    }
}
