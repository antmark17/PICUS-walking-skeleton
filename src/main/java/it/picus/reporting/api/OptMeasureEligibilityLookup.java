
package it.picus.reporting.api;

import java.util.UUID;

/**
 * Contratto di sola lettura verso il modulo
 * responsabile delle misure erogate dalle OPT.
 *
 * L'implementazione reale sara fornita
 * durante l'integrazione con il Gruppo 2.
 */
public interface OptMeasureEligibilityLookup {

    /**
     * Verifica se l'organizzazione puo rendicontare
     * la misura nel periodo indicato, secondo
     * le regole condivise di erogazione.
     */
    boolean isReportable(

            UUID organizationId,

            UUID measureId,

            int year,

            int quarter
    );
}
