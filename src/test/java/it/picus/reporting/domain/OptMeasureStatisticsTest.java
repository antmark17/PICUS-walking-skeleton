
package it.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OptMeasureStatisticsTest {

    private final UUID id = UUID.randomUUID();

    private final UUID organizationId = UUID.randomUUID();

    private final UUID measureId = UUID.randomUUID();

    private final ReportingPeriod period =
            new ReportingPeriod(2026, 4);

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    // TEST 1 - Creazione valida

    @Test
    void createsStatisticsForOrganizationAndMeasure() {

        OptMeasureStatistics result =
                createStatistics(50);

        assertEquals(id, result.id());

        assertEquals(
                organizationId,
                result.organizationId()
        );

        assertEquals(
                measureId,
                result.measureId()
        );

        assertEquals(period, result.period());

        assertEquals(
                50,
                result.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(now, result.updatedAt());
    }

    // TEST 2 - Organizzazione obbligatoria

    @Test
    void rejectsMissingOrganization() {

        assertThrows(
                NullPointerException.class,
                () -> OptMeasureStatistics.create(
                        id,
                        null,
                        measureId,
                        period,
                        counts(10),
                        now
                )
        );
    }

    // TEST 3 - Misura obbligatoria

    @Test
    void rejectsMissingMeasure() {

        assertThrows(
                NullPointerException.class,
                () -> OptMeasureStatistics.create(
                        id,
                        organizationId,
                        null,
                        period,
                        counts(10),
                        now
                )
        );
    }

    // TEST 4 - Aggiornamento immutabile

    @Test
    void updatesCountsWithoutChangingIdentity() {

        OptMeasureStatistics original =
                createStatistics(10);

        OptMeasureStatistics updated =
                original.update(
                        counts(20),
                        now.plusSeconds(60)
                );

        assertNotSame(original, updated);

        assertEquals(
                original.id(),
                updated.id()
        );

        assertEquals(
                original.organizationId(),
                updated.organizationId()
        );

        assertEquals(
                original.measureId(),
                updated.measureId()
        );

        assertEquals(
                original.period(),
                updated.period()
        );

        assertEquals(
                10,
                original.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                20,
                updated.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                now.plusSeconds(60),
                updated.updatedAt()
        );
    }

    // TEST 5 - Timestamp non valido

    @Test
    void rejectsUpdateWithOlderTimestamp() {

        OptMeasureStatistics original =
                createStatistics(10);

        assertThrows(
                IllegalArgumentException.class,
                () -> original.update(
                        counts(20),
                        now.minusSeconds(1)
                )
        );
    }

    // TEST 6 - Versione valida

    @Test
    void acceptsValidStoredVersion() {

        OptMeasureStatistics statistics =
                createStatistics(10);

        StoredOptMeasureStatistics stored =
                new StoredOptMeasureStatistics(
                        statistics,
                        0
                );

        assertEquals(
                statistics,
                stored.statistics()
        );

        assertEquals(0L, stored.version());
    }

    // TEST 7 - Versione negativa

    @Test
    void rejectsNegativeVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new StoredOptMeasureStatistics(
                        createStatistics(10),
                        -1
                )
        );
    }

    // TEST 8 - Categorie sovrapposte ammesse

    @Test
    void acceptsOverlappingBeneficiaryCategories() {

        BeneficiaryStatistics statistics =
                new BeneficiaryStatistics(
                        10,
                        8,
                        7,
                        6,
                        3,
                        null,
                        null,
                        null,
                        null
                );

        OptMeasureStatistics result =
                OptMeasureStatistics.create(
                        id,
                        organizationId,
                        measureId,
                        period,
                        statistics,
                        now
                );

        assertEquals(
                10,
                result.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                8,
                result.statistics().withDisability()
        );
    }

    // TEST 9 - Conteggi negativi non ammessi

    @Test
    void rejectsNegativeBeneficiaryCounts() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createStatistics(-1)
        );
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private OptMeasureStatistics createStatistics(
            int total
    ) {

        return OptMeasureStatistics.create(
                id,
                organizationId,
                measureId,
                period,
                counts(total),
                now
        );
    }

    private BeneficiaryStatistics counts(int total) {

        return new BeneficiaryStatistics(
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
