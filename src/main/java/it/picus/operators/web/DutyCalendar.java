package it.picus.operators.web;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Stream;

/** Griglia mensile lunedi-domenica, gia pronta per il template. */
public record DutyCalendar(YearMonth month, String title, String previous, String next, List<Day> days) {
    public record Slot(String time, String who) {}
    public record Day(LocalDate date, boolean inMonth, boolean today, String label, List<Slot> slots) {}

    static DutyCalendar of(YearMonth month, Map<LocalDate, List<Slot>> slots) {
        var first = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        var today = LocalDate.now(ZoneId.of("Europe/Rome"));
        var label = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN);
        var days = Stream.iterate(first, d -> !d.isAfter(last), d -> d.plusDays(1))
                .map(d -> new Day(d, YearMonth.from(d).equals(month), d.equals(today), label.format(d),
                        slots.getOrDefault(d, List.of())))
                .toList();
        var title = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ITALIAN).format(month.atDay(1));
        return new DutyCalendar(month, Character.toUpperCase(title.charAt(0)) + title.substring(1),
                month.minusMonths(1).toString(), month.plusMonths(1).toString(), days);
    }
}
