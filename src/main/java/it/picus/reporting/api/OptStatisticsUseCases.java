
package it.picus.reporting.api;

import java.util.List;
import java.util.UUID;

/**
 * Casi d'uso pubblici della Sezione 1 OPT.
 *
 * Le autorizzazioni e l'ownership sono
 * verificate dal servizio applicativo.
 */
public interface OptStatisticsUseCases {

    /**
     * Crea o aggiorna le statistiche della OPT
     * autenticata per una misura e un periodo.
     */
    OptMeasureStatisticsDto saveForMeasure(

            UUID measureId,

            int year,

            int quarter,

            SaveOptStatisticsCommand command
    );

    /**
     * Restituisce esclusivamente le statistiche
     * dell'organizzazione OPT autenticata.
     */
    List<OptMeasureStatisticsDto> listMine();

    /**
     * Consultazione riservata al Banco.
     */
    List<OptMeasureStatisticsDto> listForBanco(
            OptStatisticsFilter filter
    );
}
