package it.picus.reporting.api;

import java.time.LocalTime;
import java.util.UUID;

/**
 * Aggiornamento di una prestazione importata.
 *
 * L'orario finale puo' essere indicato per
 * completare una prestazione incompleta.
 *
 * Un endTime nullo indica che non e' richiesto
 * alcun aggiornamento dell'orario finale.
 */
public record ImportedActivityUpdate(

        UUID activityId,

        int beneficiariesCount,

        BeneficiaryType beneficiaryType,

        LocalTime endTime

) {

    /**
     * Costruttore compatibile con le integrazioni
     * e i test precedenti.
     */
    public ImportedActivityUpdate(

            UUID activityId,

            int beneficiariesCount,

            BeneficiaryType beneficiaryType

    ) {

        this(
                activityId,
                beneficiariesCount,
                beneficiaryType,
                null
        );
    }
}