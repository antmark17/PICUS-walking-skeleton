
package it.picus.reporting.domain;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.ActivityOrigin;
import it.picus.reporting.api.BeneficiaryType;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReportActivityTest {

    private final UUID reportId =
            UUID.randomUUID();

    private final LocalDate activityDate =
            LocalDate.of(2026, 11, 10);

    @Test
    void createsValidActivityAndCalculatesDuration() {

        var activity = createActivity(
                ActivityMode.IN_PERSON,
                ActivityOrigin.DIRECT,
                "Napoli",
                LocalTime.of(9, 0),
                LocalTime.of(10, 30),
                5,
                null,
                null
        );

        assertEquals(
                Duration.ofMinutes(90),
                activity.duration()
        );

        assertEquals(5, activity.beneficiariesCount());

        assertEquals(reportId, activity.reportId());
    }

    @Test
    void acceptsRemoteActivityWithoutMunicipality() {

        var activity = createActivity(
                ActivityMode.REMOTE,
                ActivityOrigin.DIRECT,
                null,
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                2,
                null,
                null
        );

        assertNull(activity.municipality());
    }

    @Test
    void rejectsInPersonActivityWithoutMunicipality() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createActivity(
                        ActivityMode.IN_PERSON,
                        ActivityOrigin.DIRECT,
                        " ",
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        2,
                        null,
                        null
                )
        );
    }

    @Test
    void rejectsNonPositiveDuration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createActivity(
                        ActivityMode.REMOTE,
                        ActivityOrigin.DIRECT,
                        null,
                        LocalTime.of(10, 0),
                        LocalTime.of(9, 0),
                        2,
                        null,
                        null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> createActivity(
                        ActivityMode.REMOTE,
                        ActivityOrigin.DIRECT,
                        null,
                        LocalTime.of(10, 0),
                        LocalTime.of(10, 0),
                        2,
                        null,
                        null
                )
        );
    }

    @Test
    void rejectsNegativeBeneficiaryCount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createActivity(
                        ActivityMode.REMOTE,
                        ActivityOrigin.DIRECT,
                        null,
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        -1,
                        null,
                        null
                )
        );
    }

    @Test
    void validatesOriginAndAppointmentReferences() {

        UUID requestId = UUID.randomUUID();

        UUID appointmentId = UUID.randomUUID();

        var imported = createActivity(
                ActivityMode.REMOTE,
                ActivityOrigin.PICUS,
                null,
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                2,
                requestId,
                appointmentId
        );

        assertEquals(
                appointmentId,
                imported.appointmentId()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> createActivity(
                        ActivityMode.REMOTE,
                        ActivityOrigin.PICUS,
                        null,
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        2,
                        requestId,
                        null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> createActivity(
                        ActivityMode.REMOTE,
                        ActivityOrigin.DIRECT,
                        null,
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        2,
                        requestId,
                        appointmentId
                )
        );
    }

    @Test
    void validatesQuarterAndRejectsFutureDates() {

        var activity = createActivity(
                ActivityMode.REMOTE,
                ActivityOrigin.DIRECT,
                null,
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                2,
                null,
                null
        );

        assertDoesNotThrow(
                () -> activity.validateFor(
                        new ReportingPeriod(2026, 4),
                        LocalDate.of(2026, 11, 27)
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> activity.validateFor(
                        new ReportingPeriod(2026, 3),
                        LocalDate.of(2026, 11, 27)
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> activity.validateFor(
                        new ReportingPeriod(2026, 4),
                        LocalDate.of(2026, 11, 1)
                )
        );
    }

    private ReportActivity createActivity(

            ActivityMode mode,
            ActivityOrigin origin,
            String municipality,
            LocalTime start,
            LocalTime end,
            int beneficiaries,
            UUID requestId,
            UUID appointmentId

    ) {

        return new ReportActivity(

                UUID.randomUUID(),
                reportId,
                activityDate,
                start,
                end,
                UUID.randomUUID(),
                "Misura dimostrativa",
                municipality,
                mode,
                origin,
                null,
                requestId,
                appointmentId,
                beneficiaries,
                BeneficiaryType.INDIVIDUAL

        );
    }
}

