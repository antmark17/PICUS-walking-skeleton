package it.picus.providers.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Contratto di sola lettura per la rendicontazione
 * storica delle misure erogate dalle OPT.
 *
 * Distinto dai lookup utilizzati per il matching
 * e per la selezione delle offerte correnti.
 */
public interface OptOfferHistoricalEligibilityLookup {

    /**
     * Verifica se l'organizzazione disponeva
     * di un'offerta approvata per la misura
     * durante un intervallo in cui la misura
     * risultava contemporaneamente attiva.
     *
     * L'estremo iniziale e incluso.
     * L'estremo finale e escluso.
     */
    boolean wasEligibleDuring(
            UUID organizationId,
            UUID measureId,
            Instant fromInclusive,
            Instant toExclusive
    );
}