
package it.picus.reporting.api;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OptStatisticsApiContractTest {

    private final UUID organizationId =
            UUID.randomUUID();

    private final UUID measureId =
            UUID.randomUUID();

    // TEST 1 - Comando di creazione

    @Test
    void acceptsCreateCommandWithoutVersion() {

        SaveOptStatisticsCommand command =
                new SaveOptStatisticsCommand(
                        null,
                        counts(10)
                );

        assertNull(command.expectedVersion());

        assertEquals(
                10,
                command.statistics()
                        .totalDistinctBeneficiaries()
        );
    }

    // TEST 2 - Comando di aggiornamento

    @Test
    void acceptsUpdateCommandWithVersion() {

        SaveOptStatisticsCommand command =
                new SaveOptStatisticsCommand(
                        0L,
                        counts(20)
                );

        assertEquals(
                Long.valueOf(0),
                command.expectedVersion()
        );
    }

    // TEST 3 - Versione negativa

    @Test
    void rejectsNegativeVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new SaveOptStatisticsCommand(
                        -1L,
                        counts(10)
                )
        );
    }

    // TEST 4 - Statistiche obbligatorie

    @Test
    void rejectsMissingStatistics() {

        assertThrows(
                NullPointerException.class,
                () -> new SaveOptStatisticsCommand(
                        null,
                        null
                )
        );
    }

    // TEST 5 - Filtri facoltativi

    @Test
    void acceptsFilterWithoutOrganizationAndMeasure() {

        OptStatisticsFilter filter =
                new OptStatisticsFilter(
                        2026,
                        4,
                        null,
                        null
                );

        assertEquals(2026, filter.year());

        assertEquals(4, filter.quarter());

        assertNull(filter.organizationId());

        assertNull(filter.measureId());
    }

    // TEST 6 - Anno non valido

    @Test
    void rejectsInvalidYear() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new OptStatisticsFilter(
                        0,
                        4,
                        null,
                        null
                )
        );
    }

    // TEST 7 - Trimestre non valido

    @Test
    void rejectsInvalidQuarter() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new OptStatisticsFilter(
                        2026,
                        5,
                        null,
                        null
                )
        );
    }

    // TEST 8 - DTO valido

    @Test
    void exposesStatisticsWithIdentityAndVersion() {

        UUID id = UUID.randomUUID();

        Instant now =
                Instant.parse("2026-11-27T10:00:00Z");

        OptMeasureStatisticsDto dto =
                new OptMeasureStatisticsDto(
                        id,
                        organizationId,
                        measureId,
                        2026,
                        4,
                        counts(50),
                        now,
                        1L
                );

        assertEquals(id, dto.id());

        assertEquals(
                organizationId,
                dto.organizationId()
        );

        assertEquals(measureId, dto.measureId());

        assertEquals(2026, dto.year());

        assertEquals(4, dto.quarter());

        assertEquals(
                50,
                dto.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(now, dto.updatedAt());

        assertEquals(1L, dto.version());
    }

    // =============================================
    // METODO DI SUPPORTO
    // =============================================

    private BeneficiaryStatisticsDto counts(
            int total
    ) {

        return new BeneficiaryStatisticsDto(
                total,
                0,
                0,
                0,
                0,
                null,
                null,
                null,
                null
        );
    }
}
