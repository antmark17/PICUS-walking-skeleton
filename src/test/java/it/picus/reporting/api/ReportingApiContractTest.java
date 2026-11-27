
package it.picus.reporting.api;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReportingApiContractTest {

    private final BeneficiaryStatisticsDto statistics =
            new BeneficiaryStatisticsDto(
                    10, 1, 2, 3, 0,
                    null, null, null, null
            );

    @Test
    void saveCommandProtectsMutableLists() {

        var manualActivities =
                new ArrayList<ManualActivityInput>();

        manualActivities.add(
                new ManualActivityInput(
                        null,
                        LocalDate.of(2026, 11, 10),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        UUID.randomUUID(),
                        "Napoli",
                        ActivityMode.IN_PERSON,
                        null,
                        5,
                        BeneficiaryType.INDIVIDUAL
                )
        );

        var importedUpdates =
                new ArrayList<ImportedActivityUpdate>();

        importedUpdates.add(
                new ImportedActivityUpdate(
                        UUID.randomUUID(),
                        5,
                        BeneficiaryType.FAMILY
                )
        );

        var command = new SaveQuarterlyReportCommand(
                0,
                manualActivities,
                importedUpdates,
                statistics,
                null
        );

        manualActivities.clear();
        importedUpdates.clear();

        assertEquals(
                1,
                command.manualActivities().size()
        );

        assertEquals(
                1,
                command.importedActivityUpdates().size()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> command.manualActivities().clear()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> command.importedActivityUpdates().clear()
        );
    }

    @Test
    void rejectsNegativeExpectedVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SaveQuarterlyReportCommand(
                        -1,
                        List.of(),
                        List.of(),
                        statistics,
                        null
                )
        );
    }

    @Test
    void rejectsMissingStatistics() {

        assertThrows(
                NullPointerException.class,
                () -> new SaveQuarterlyReportCommand(
                        0,
                        List.of(),
                        List.of(),
                        null,
                        null
                )
        );
    }

    @Test
    void acceptsOptionalFilters() {

        var filter = new ReportFilter(
                2026,
                4,
                null,
                null,
                null
        );

        assertEquals(2026, filter.year());
        assertEquals(4, filter.quarter());

        assertNull(filter.operatorId());
        assertNull(filter.receiptState());
        assertNull(filter.status());
    }

    @Test
    void rejectsInvalidReportingPeriod() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportFilter(
                        2026, 5,
                        null, null, null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportFilter(
                        0, 4,
                        null, null, null
                )
        );
    }

    @Test
    void revisionDtoProtectsActivitySnapshot() {

        var activities =
                new ArrayList<ReportActivityDto>();

        activities.add(
                new ReportActivityDto(
                        UUID.randomUUID(),
                        LocalDate.of(2026, 11, 10),
                        LocalTime.of(9, 0),
                        LocalTime.of(10, 0),
                        UUID.randomUUID(),
                        "Misura dimostrativa",
                        "Napoli",
                        ActivityMode.IN_PERSON,
                        ActivityOrigin.DIRECT,
                        null,
                        null,
                        null,
                        5,
                        BeneficiaryType.INDIVIDUAL
                )
        );

        var revision = new ReportRevisionDto(
                UUID.randomUUID(),
                1,
                UUID.randomUUID(),
                Instant.parse("2026-11-27T10:00:00Z"),
                activities,
                statistics,
                true,
                null
        );

        activities.clear();

        assertEquals(
                1,
                revision.activities().size()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> revision.activities().clear()
        );
    }
}
