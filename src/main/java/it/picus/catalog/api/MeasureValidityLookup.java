package it.picus.catalog.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Contratto di sola lettura per la verifica
 * della validita storica delle misure.
 *
 * Non utilizza lo stato corrente della misura
 * come prova della sua validita passata.
 */
public interface MeasureValidityLookup {

    /**
     * Verifica se la misura risulta attiva
     * per almeno un intervallo di durata positiva
     * nel periodo indicato.
     *
     * L'estremo iniziale e incluso.
     * L'estremo finale e escluso.
     *
     * L'assenza di uno storico sufficiente
     * non costituisce prova di validita.
     */
    boolean wasActiveDuring(
            UUID measureId,
            Instant fromInclusive,
            Instant toExclusive
    );
}