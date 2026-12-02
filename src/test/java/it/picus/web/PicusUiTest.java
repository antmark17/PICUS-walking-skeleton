package it.picus.web;

import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PicusUiTest {
    private final PicusUi ui = new PicusUi();

    @Test void translatesCodesWithoutChangingTheirValues() {
        assertEquals("Giovedì", ui.label(DayOfWeek.THURSDAY));
        assertEquals("In attesa di approvazione", ui.label("PENDING_APPROVAL"));
        assertEquals("Da remoto · In presenza", ui.modes(Set.of("IN_PERSON", "REMOTE")));
        assertEquals("Nuova verifica della disponibilità", ui.label("AVAILABILITY_RECHECK"));
        assertEquals("Erogatore consigliato", ui.label("FOLLOW_RECOMMENDATION"));
        assertEquals("—", ui.label(null));
    }

    @Test void formatsInItalianAndConvertsInstantToRome() {
        assertEquals("03/12/2026", ui.date(LocalDate.of(2026, 12, 3)));
        assertEquals("09:00", ui.time(LocalTime.of(9, 0, 0)));
        assertEquals("30/11/2026, 00:06", ui.dateTime(Instant.parse("2026-11-29T23:06:54Z")));
        assertEquals("01/07/2026, 14:30", ui.dateTime(Instant.parse("2026-07-01T12:30:00Z")));
    }

    @Test void preservesNonZeroSecondsInEditableFields() {
        assertEquals("09:00", ui.minuteInput("09:00:00"));
        assertEquals("09:00", ui.minuteInput("09:00"));
        assertEquals("2026-12-03T09:00", ui.minuteInput("2026-12-03T09:00:00"));
        assertEquals("09:00:15", ui.minuteInput("09:00:15"));
        assertEquals("any", ui.minuteStep("09:00:15"));
        assertEquals("60", ui.minuteStep("09:00:00"));
    }

    @Test void aliasesOnlyKnownDemoMunicipalities() {
        assertEquals("Vico Equense (demo)", ui.municipality("Comune demo centrale"));
        assertEquals("Castellammare di Stabia (demo)", ui.municipality("DEMO-NEIGHBOR"));
        assertEquals("Vico Equense", ui.municipality("Vico Equense"));
        assertEquals("Angri (demo)", ui.municipality("Comune F (demo)"));
        assertEquals("Demo 01", ui.municipalityCodeLabel("DEMO-CENTRE"));
        assertEquals("123456", ui.municipalityCodeLabel("123456"));
    }
}
