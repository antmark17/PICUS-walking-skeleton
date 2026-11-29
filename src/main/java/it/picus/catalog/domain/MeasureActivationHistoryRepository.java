package it.picus.catalog.domain;

import java.util.List;
import java.util.UUID;

/**
 * Repository di dominio per lo storico
 * degli stati di attivazione delle misure.
 */
public interface MeasureActivationHistoryRepository {

    /**
     * Inserisce un nuovo evento storico.
     *
     * Gli eventi precedenti non devono
     * essere sovrascritti.
     */
    void append(
            MeasureActivationEvent event
    );

    /**
     * Restituisce gli eventi della misura
     * ordinati per versione crescente.
     */
    List<MeasureActivationEvent> history(
            UUID measureId
    );
}