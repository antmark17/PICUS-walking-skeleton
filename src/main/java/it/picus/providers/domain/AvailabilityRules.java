package it.picus.providers.domain;

import it.picus.providers.api.UnavailabilityPeriod;
import it.picus.providers.api.WeeklyAvailability;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Regole pure: disponibilita dichiarata, non accettazione di un incarico. */
public final class AvailabilityRules {
    private AvailabilityRules() {}

    public static List<WeeklyAvailability> normalizeWeekly(List<WeeklyAvailability> input) {
        if (input == null || input.isEmpty() || input.stream().anyMatch(slot -> slot == null)) {
            throw new IllegalArgumentException("Almeno un giorno e intervallo orario sono obbligatori");
        }
        var sorted = input.stream().sorted(Comparator.comparing(WeeklyAvailability::day)
                .thenComparing(WeeklyAvailability::start)).toList();
        var result = new ArrayList<WeeklyAvailability>();
        for (WeeklyAvailability slot : sorted) {
            if (!result.isEmpty()) {
                WeeklyAvailability previous = result.getLast();
                if (previous.day() == slot.day()) {
                    if (previous.end().isAfter(slot.start())) throw new IllegalArgumentException("Intervalli settimanali sovrapposti");
                    if (previous.end().equals(slot.start())) {
                        result.set(result.size() - 1, new WeeklyAvailability(slot.day(), previous.start(), slot.end()));
                        continue;
                    }
                }
            }
            result.add(slot);
        }
        return List.copyOf(result);
    }

    public static List<UnavailabilityPeriod> normalizeExceptions(List<UnavailabilityPeriod> input) {
        if (input == null) return List.of();
        if (input.stream().anyMatch(period -> period == null)) throw new IllegalArgumentException("Indisponibilita mancante");
        var sorted = input.stream().sorted(Comparator.comparing(UnavailabilityPeriod::from)).toList();
        for (int index = 1; index < sorted.size(); index++) {
            if (sorted.get(index - 1).to().isAfter(sorted.get(index).from())) {
                throw new IllegalArgumentException("Indisponibilita sovrapposte");
            }
        }
        return List.copyOf(sorted);
    }

    public static boolean covers(List<WeeklyAvailability> weekly, List<UnavailabilityPeriod> exceptions,
                                 LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !end.isAfter(start)) throw new IllegalArgumentException("Orari da verificare non validi");
        if (!start.toLocalDate().equals(end.toLocalDate())) return false;
        boolean covered = normalizeWeekly(weekly).stream().anyMatch(slot -> slot.day() == start.getDayOfWeek()
                && !start.toLocalTime().isBefore(slot.start()) && !end.toLocalTime().isAfter(slot.end()));
        return covered && normalizeExceptions(exceptions).stream()
                .noneMatch(period -> period.from().isBefore(end) && start.isBefore(period.to()));
    }

    public static boolean coversStart(List<WeeklyAvailability> weekly, List<UnavailabilityPeriod> exceptions, LocalDateTime start) {
        if (start == null) throw new IllegalArgumentException("Inizio da verificare obbligatorio");
        return normalizeWeekly(weekly).stream().anyMatch(slot -> slot.day() == start.getDayOfWeek()
                && !start.toLocalTime().isBefore(slot.start()) && start.toLocalTime().isBefore(slot.end()))
                && normalizeExceptions(exceptions).stream().noneMatch(period -> !start.isBefore(period.from()) && start.isBefore(period.to()));
    }
}
