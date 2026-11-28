package it.picus.providers.api;

import it.picus.providers.domain.AvailabilityRules;
import java.time.LocalDateTime;
import java.util.List;

/** Valore pubblico validato, condiviso con matching e futuri appuntamenti. */
public record DeclaredAvailability(List<WeeklyAvailability> weekly, List<UnavailabilityPeriod> exceptions) {
    public DeclaredAvailability {
        weekly = AvailabilityRules.normalizeWeekly(weekly);
        exceptions = AvailabilityRules.normalizeExceptions(exceptions);
    }
    public boolean covers(LocalDateTime start, LocalDateTime end) {
        return AvailabilityRules.covers(weekly, exceptions, start, end);
    }
    public boolean coversStart(LocalDateTime start) { return AvailabilityRules.coversStart(weekly, exceptions, start); }
}
