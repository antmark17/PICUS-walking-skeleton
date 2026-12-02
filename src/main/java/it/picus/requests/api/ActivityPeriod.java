package it.picus.requests.api;

import java.time.*;
import java.util.Objects;

/** Periodo della data della prestazione, con estremo superiore escluso. */
public record ActivityPeriod(LocalDate fromInclusive, LocalDate toExclusive) {
    public ActivityPeriod {
        Objects.requireNonNull(fromInclusive, "fromInclusive"); Objects.requireNonNull(toExclusive, "toExclusive");
        if (!toExclusive.isAfter(fromInclusive)) throw new IllegalArgumentException("Periodo vuoto o invertito");
    }
    public static ActivityPeriod quarter(int year, int quarter) {
        if (year < 1 || quarter < 1 || quarter > 4) throw new IllegalArgumentException("Anno o trimestre non valido");
        try {
            LocalDate start = LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
            return new ActivityPeriod(start, start.plusMonths(3));
        } catch (DateTimeException ex) { throw new IllegalArgumentException("Periodo non rappresentabile", ex); }
    }
}
