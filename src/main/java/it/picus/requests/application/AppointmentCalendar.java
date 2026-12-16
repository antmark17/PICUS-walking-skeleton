package it.picus.requests.application;

import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.AppointmentDetails;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Evento iCalendar di un appuntamento. Contiene solo cio che serve all'agenda: nessun dato di assistiti
 * e nessun recapito del referente.
 */
public final class AppointmentCalendar {
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final int LINE_OCTETS = 75;

    private AppointmentCalendar() {}

    public static String write(UUID id, long version, String measureName, AppointmentDetails details,
            String municipalityName, ZoneId zone, Instant now) {
        var lines = new ArrayList<String>(List.of("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//PICUS//Appuntamenti//IT",
                "CALSCALE:GREGORIAN", "METHOD:PUBLISH", "BEGIN:VEVENT", "UID:" + id + "@picus", "DTSTAMP:" + UTC.format(now),
                "SEQUENCE:" + version, "DTSTART:" + UTC.format(ZonedDateTime.of(details.date(), details.startTime(), zone))));
        var description = new StringBuilder();
        if (details.endTime() != null) {
            lines.add("DTEND:" + UTC.format(ZonedDateTime.of(details.date(), details.endTime(), zone)));
        } else {
            lines.add("DURATION:PT1H");
            description.append("Ora finale non indicata: durata indicativa di un'ora.\n");
        }
        lines.add("SUMMARY:" + text("PICUS · " + measureName));
        if (details.mode() == DeliveryMode.REMOTE) {
            lines.add("LOCATION:" + text(details.videoUrl()));
            lines.add("URL:" + details.videoUrl());
            description.append("Videochiamata: ").append(details.videoUrl()).append('\n');
        } else {
            boolean named = municipalityName != null && !municipalityName.isBlank();
            lines.add("LOCATION:" + text(details.venue() + (named ? ", " + municipalityName : "")));
            if (details.position() != null) {
                lines.add(String.format(Locale.ROOT, "GEO:%.6f;%.6f", details.position().latitude(), details.position().longitude()));
            }
        }
        description.append("Le informazioni aggiornate sono in PICUS.");
        lines.add("DESCRIPTION:" + text(description.toString()));
        lines.add("END:VEVENT");
        lines.add("END:VCALENDAR");
        var out = new StringBuilder();
        lines.forEach(line -> fold(line, out));
        return out.toString();
    }

    private static String text(String value) {
        return value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r", "").replace("\n", "\\n");
    }

    private static void fold(String line, StringBuilder out) {
        int used = 0;
        for (int i = 0; i < line.length(); ) {
            int point = line.codePointAt(i);
            int size = new String(Character.toChars(point)).getBytes(StandardCharsets.UTF_8).length;
            if (used + size > LINE_OCTETS) {
                out.append("\r\n ");
                used = 1;
            }
            out.appendCodePoint(point);
            used += size;
            i += Character.charCount(point);
        }
        out.append("\r\n");
    }
}
