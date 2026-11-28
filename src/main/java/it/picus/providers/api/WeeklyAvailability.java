package it.picus.providers.api;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record WeeklyAvailability(DayOfWeek day, LocalTime start, LocalTime end) {
    public WeeklyAvailability {
        if (day == null || start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("Giorno e orari obbligatori; la fine deve seguire l'inizio nello stesso giorno");
        }
    }
}
