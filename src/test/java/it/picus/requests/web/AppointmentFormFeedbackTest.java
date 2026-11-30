package it.picus.requests.web;

import it.picus.providers.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AppointmentFormFeedbackTest {
    private static final DeclaredAvailability AVAILABILITY = new DeclaredAvailability(
            List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(11, 0))), List.of());

    private static BancoWorkflowController.AppointmentForm form(String date, String start, String end, String phone) {
        return new BancoWorkflowController.AppointmentForm(date, start, end, "IN_PERSON", "DEMO-CENTRE",
                "Sede sintetica", "Referente sintetico", phone, "");
    }

    @Test void phoneErrorDoesNotMaskWrongDayOrTimes() {
        var invalid = form("2026-12-15", "22:20", "23:00", "sssss");
        var failure = assertThrows(IllegalArgumentException.class, invalid::details);
        var errors = invalid.errors(failure, AVAILABILITY, Set.of(DeliveryMode.IN_PERSON));
        assertEquals(Set.of("date", "startTime", "endTime", "contactPhone"), errors.keySet());
    }

    @Test void validTimesOnWrongDayDoNotGetFalseErrors() {
        var invalid = form("2026-12-15", "09:00", "10:00", "sssss");
        var failure = assertThrows(IllegalArgumentException.class, invalid::details);
        var errors = invalid.errors(failure, AVAILABILITY, Set.of(DeliveryMode.IN_PERSON));
        assertEquals(Set.of("date", "contactPhone"), errors.keySet());
    }

    @Test void validDateAndTimesLeaveOnlyPhoneError() {
        var invalid = form("2026-12-14", "09:00", "11:00", "sssss");
        var failure = assertThrows(IllegalArgumentException.class, invalid::details);
        assertEquals(Set.of("contactPhone"), invalid.errors(failure, AVAILABILITY, Set.of(DeliveryMode.IN_PERSON)).keySet());
    }

    @Test void exceptionOverlappingIntervalIsReportedAlongsidePhone() {
        var unavailable = new DeclaredAvailability(AVAILABILITY.weekly(), List.of(new UnavailabilityPeriod(
                LocalDateTime.of(2026, 12, 14, 10, 0), LocalDateTime.of(2026, 12, 14, 11, 0))));
        var invalid = form("2026-12-14", "09:00", "11:00", "sssss");
        var failure = assertThrows(IllegalArgumentException.class, invalid::details);
        assertEquals(Set.of("endTime", "contactPhone"), invalid.errors(failure, unavailable, Set.of(DeliveryMode.IN_PERSON)).keySet());
    }
}
