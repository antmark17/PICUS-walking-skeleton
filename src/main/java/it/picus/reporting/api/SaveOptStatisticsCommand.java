
package it.picus.reporting.api;

import java.util.Objects;

/**
 * Comando per creare o aggiornare i conteggi OPT.
 *
 * expectedVersion null: nuova registrazione.
 * expectedVersion valorizzata: aggiornamento.
 */
public record SaveOptStatisticsCommand(

        Long expectedVersion,

        BeneficiaryStatisticsDto statistics

) {

    public SaveOptStatisticsCommand {

        Objects.requireNonNull(
                statistics,
                "statistics"
        );

        if (expectedVersion != null
                && expectedVersion < 0) {

            throw new IllegalArgumentException(
                    "Versione non valida"
            );
        }
    }
}
