package it.picus.providers.api;

import java.time.LocalDateTime;

/** Intervallo locale [from, to), eventualmente su piu giorni. */
public record UnavailabilityPeriod(LocalDateTime from, LocalDateTime to) {
    public UnavailabilityPeriod {
        if (from == null || to == null || !to.isAfter(from)) {
            throw new IllegalArgumentException("Intervallo di indisponibilita non valido");
        }
    }
}
