package it.picus.reporting.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface CompletedActivityLookup {

    /**
     * Restituisce esclusivamente gli appuntamenti completati
     * dall'operatore indicato, nell'intervallo inclusivo
     * compreso tra from e to.
     *
     * Non restituisce dati identificativi dei beneficiari.
     */
    List<CompletedActivityDto> listForOperator(
            UUID operatorId,
            LocalDate from,
            LocalDate to
    );
}