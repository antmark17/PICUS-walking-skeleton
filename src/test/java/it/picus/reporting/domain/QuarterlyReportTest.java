
package it.picus.reporting.domain;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.ActivityOrigin;
import it.picus.reporting.api.BeneficiaryType;
import it.picus.reporting.api.ReportStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuarterlyReportTest {

    private final UUID reportId =
            UUID.randomUUID();

    private final UUID operatorId =
            UUID.randomUUID();

    private final ReportingPeriod period =
            new ReportingPeriod(2026, 4);

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    private final LocalDate today =
            LocalDate.of(2026, 11, 27);

    @Test
    void createsEmptyDraft() {

        QuarterlyReport report = createReport();

        assertEquals(reportId, report.id());

        assertEquals(operatorId, report.operatorId());

        assertEquals(period, report.period());

        assertEquals(
                ReportStatus.BOZZA,
                report.status()
        );

        assertTrue(report.activities().isEmpty());

        assertEquals(
                0,
                report.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(now, report.createdAt());
        assertEquals(now, report.updatedAt());
    }

    @Test
    void savesDraftWithoutMutatingOriginal() {

        QuarterlyReport original = createReport();

        List<ReportActivity> activities =
                new ArrayList<>();

        activities.add(
                createActivity(
                        reportId,
                        UUID.randomUUID(),
                        null
                )
        );

        var statistics = new BeneficiaryStatistics(
                5, 1, 2, 2, 0,
                null, null, null, null
        );

        Instant updatedAt = now.plusSeconds(60);

        QuarterlyReport updated = original.saveDraft(
                activities,
                statistics,
                today,
                updatedAt
        );

        assertTrue(original.activities().isEmpty());

        assertEquals(1, updated.activities().size());

        assertEquals(statistics, updated.statistics());

        assertEquals(original.id(), updated.id());

        assertEquals(now, updated.createdAt());

        assertEquals(updatedAt, updated.updatedAt());

        activities.clear();

        assertEquals(1, updated.activities().size());

        assertThrows(
                UnsupportedOperationException.class,
                () -> updated.activities().clear()
        );
    }

    @Test
    void rejectsActivityBelongingToAnotherReport() {

        QuarterlyReport report = createReport();

        var foreignActivity = createActivity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> report.saveDraft(
                        List.of(foreignActivity),
                        BeneficiaryStatistics.empty(),
                        today,
                        now
                )
        );
    }

    @Test
    void rejectsDuplicateActivity() {

        QuarterlyReport report = createReport();

        var activity = createActivity(
                reportId,
                UUID.randomUUID(),
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> report.saveDraft(
                        List.of(activity, activity),
                        BeneficiaryStatistics.empty(),
                        today,
                        now
                )
        );
    }

    @Test
    void rejectsDuplicateAppointmentImport() {

        QuarterlyReport report = createReport();

        UUID appointmentId = UUID.randomUUID();

        var first = createActivity(
                reportId,
                UUID.randomUUID(),
                appointmentId
        );

        var second = createActivity(
                reportId,
                UUID.randomUUID(),
                appointmentId
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> report.saveDraft(
                        List.of(first, second),
                        BeneficiaryStatistics.empty(),
                        today,
                        now
                )
        );
    }

    @Test
    void rejectsInvalidDatesAndTimestamps() {

        QuarterlyReport report = createReport();

        var activity = createActivity(
                reportId,
                UUID.randomUUID(),
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> report.saveDraft(
                        List.of(activity),
                        BeneficiaryStatistics.empty(),
                        LocalDate.of(2026, 11, 1),
                        now
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> report.saveDraft(
                        List.of(),
                        BeneficiaryStatistics.empty(),
                        today,
                        now.minusSeconds(60)
                )
        );
    }

    private QuarterlyReport createReport() {

        return QuarterlyReport.createDraft(
                reportId,
                operatorId,
                period,
                now
        );
    }

    private ReportActivity createActivity(

            UUID ownerReportId,
            UUID activityId,
            UUID appointmentId

    ) {

        ActivityOrigin origin =
                appointmentId == null
                        ? ActivityOrigin.DIRECT
                        : ActivityOrigin.PICUS;

        UUID requestId =
                appointmentId == null
                        ? null
                        : UUID.randomUUID();

        return new ReportActivity(

                activityId,
                ownerReportId,
                LocalDate.of(2026, 11, 10),
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                UUID.randomUUID(),
                "Misura dimostrativa",
                "Napoli",
                ActivityMode.IN_PERSON,
                origin,
                null,
                requestId,
                appointmentId,
                5,
                BeneficiaryType.INDIVIDUAL

        );
    }
}
