package it.picus.requests.application;

import static org.junit.jupiter.api.Assertions.*;

import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.AppointmentDetails;
import it.picus.requests.api.AppointmentPosition;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** US-INT-03: evento iCalendar (RFC 5545) senza dati degli assistiti ne del referente. */
class AppointmentCalendarTest {
    private static final UUID ID = UUID.fromString("11111111-2222-4333-8444-555555555555");
    private static final Instant NOW = Instant.parse("2027-01-01T10:00:00Z");

    private static String event(AppointmentDetails details) {
        return AppointmentCalendar.write(ID, 3, "Sostegno scolastico", details, "Salerno", ZoneId.of("Europe/Rome"), NOW);
    }

    @Test void inPersonEventCarriesTitleTimesAddressAndPositionButNoContact() {
        var ics = event(new AppointmentDetails(LocalDate.of(2027, 1, 11), LocalTime.of(10, 0), LocalTime.of(11, 30),
                DeliveryMode.IN_PERSON, "065116", "Via Roma 1; piano 2, interno", "Mario Referente", "+39 089 123456", null,
                new AppointmentPosition(40.68, 14.76, false)));
        var unfolded = ics.replace("\r\n ", "");
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n"));
        assertTrue(ics.endsWith("END:VEVENT\r\nEND:VCALENDAR\r\n"));
        assertTrue(unfolded.contains("UID:" + ID + "@picus\r\n"));
        assertTrue(unfolded.contains("SEQUENCE:3\r\n"));
        assertTrue(unfolded.contains("SUMMARY:PICUS · Sostegno scolastico\r\n"));
        assertTrue(unfolded.contains("DTSTART:20270111T090000Z\r\n"), "ora di Roma convertita in UTC");
        assertTrue(unfolded.contains("DTEND:20270111T103000Z\r\n"));
        assertTrue(unfolded.contains("LOCATION:Via Roma 1\\; piano 2\\, interno\\, Salerno\r\n"));
        assertTrue(unfolded.contains("GEO:40.680000;14.760000\r\n"));
        assertFalse(unfolded.contains("Referente"));
        assertFalse(unfolded.contains("123456"));
    }

    @Test void remoteEventCarriesTheVideoLinkAndAMissingEndIsDeclaredAsIndicative() {
        var ics = event(new AppointmentDetails(LocalDate.of(2027, 7, 5), LocalTime.of(10, 0), null, DeliveryMode.REMOTE,
                null, null, null, null, "https://video.example.test/room?x=1,2"));
        var unfolded = ics.replace("\r\n ", "");
        assertTrue(unfolded.contains("DTSTART:20270705T080000Z\r\n"), "ora legale");
        assertTrue(unfolded.contains("DURATION:PT1H\r\n"));
        assertTrue(unfolded.contains("URL:https://video.example.test/room?x=1,2\r\n"));
        assertTrue(unfolded.contains("Videochiamata: https://video.example.test/room?x=1\\,2"));
        assertTrue(unfolded.contains("durata indicativa"));
        assertFalse(unfolded.contains("DTEND"));
        assertFalse(unfolded.contains("GEO:"));
    }

    @Test void linesAreFoldedAtSeventyFiveOctetsWithoutSplittingCharacters() {
        var ics = event(new AppointmentDetails(LocalDate.of(2027, 1, 11), LocalTime.of(10, 0), null, DeliveryMode.IN_PERSON,
                "065116", "Città ".repeat(40), "R", "+39 089 123456", null));
        for (String line : ics.split("\r\n")) {
            assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= 75, line);
        }
        assertTrue(ics.replace("\r\n ", "").contains("Città Città"));
    }
}
