package it.picus.requests.domain;

import static org.junit.jupiter.api.Assertions.*;

import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.AppointmentDetails;
import it.picus.requests.api.AppointmentPosition;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class AppointmentPositionTest {
    private static final LocalDate DAY = LocalDate.of(2027, 1, 11);

    private static AppointmentDetails details(DeliveryMode mode, AppointmentPosition position) {
        return new AppointmentDetails(DAY, LocalTime.of(9, 0), null, mode, "065116", "Via Roma 1", "Referente", "+39 089 000000",
                "https://video.example.test/x", position);
    }

    @Test void positionIsKeptInPersonAndDroppedForRemoteAppointments() {
        var here = new AppointmentPosition(40.68, 14.76, false);
        assertEquals(here, details(DeliveryMode.IN_PERSON, here).position());
        assertNull(details(DeliveryMode.REMOTE, here).position(), "un appuntamento da remoto non ha luogo");
        assertNull(details(DeliveryMode.IN_PERSON, null).position(), "l'indirizzo manuale resta valido senza posizione");
    }

    @Test void impossibleCoordinatesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AppointmentPosition(91, 14, false));
        assertThrows(IllegalArgumentException.class, () -> new AppointmentPosition(40, -181, false));
        assertThrows(IllegalArgumentException.class, () -> new AppointmentPosition(Double.NaN, 14, false));
    }

    @Test void formValuesBecomeAPositionOnlyWhenBothCoordinatesArePresent() {
        assertNull(AppointmentPosition.parse("", "", null));
        assertNull(AppointmentPosition.parse(null, null, "true"));
        assertTrue(AppointmentPosition.parse("40.68", "14.76", "true").approximate());
        assertThrows(IllegalArgumentException.class, () -> AppointmentPosition.parse("40.68", "", null));
        assertThrows(IllegalArgumentException.class, () -> AppointmentPosition.parse("abc", "14.76", null));
    }
}
