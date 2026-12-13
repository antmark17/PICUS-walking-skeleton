
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.BeneficiaryStatistics;
import it.picus.reporting.domain.OptMeasureStatistics;
import it.picus.reporting.domain.OptMeasureStatisticsRepository;
import it.picus.reporting.domain.ReportingPeriod;
import it.picus.reporting.domain.StoredOptMeasureStatistics;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaOptMeasureStatisticsRepositoryAdapter.class)
class JpaOptMeasureStatisticsRepositoryAdapterTest {

    @Autowired
    private OptMeasureStatisticsRepository repository;

    @Autowired
    private SpringDataOptMeasureStatisticsRepository
            springDataRepository;

    @Autowired
    private EntityManager entityManager;

    private final UUID organizationId =
            UUID.randomUUID();

    private final UUID measureId =
            UUID.randomUUID();

    private final ReportingPeriod period =
            new ReportingPeriod(2026, 4);

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    @Test
    void persistsDetailedSection1CountsAndReloadsThem() {
        var counts = new BeneficiaryStatistics(10, 8, 7, 6, 5,
                2, null, null, 3, 6, 4, 2, 3, 2);
        var original = OptMeasureStatistics.create(UUID.randomUUID(), organizationId,
                measureId, period, counts, now);
        repository.create(original);
        entityManager.flush();
        entityManager.clear();
        assertEquals(counts, repository.findById(original.id()).orElseThrow().statistics().statistics());
    }

    @Test
    void historicalAgeBucketsSurviveWhenNewDetailsAreSaved() {
        var oldCounts = new BeneficiaryStatistics(10, 1, 1, 1, 0, 2, 5, 3, 3);
        var original = OptMeasureStatistics.create(UUID.randomUUID(), organizationId,
                measureId, period, oldCounts, now);
        var stored = repository.create(original);
        entityManager.clear();
        var loaded = repository.findById(original.id()).orElseThrow().statistics().statistics();
        assertEquals(oldCounts, loaded);
        assertNull(loaded.seniorsOver65());
        var detailed = new BeneficiaryStatistics(10, 1, 1, 1, 0,
                2, 5, 3, 3, 6, 4, 2, 3, 2);
        repository.save(stored.statistics().update(detailed, now.plusSeconds(60)), stored.version());
        entityManager.flush();
        entityManager.clear();
        assertEquals(detailed, repository.findById(original.id()).orElseThrow().statistics().statistics());
    }

    // TEST 1 - Salvataggio e recupero dal database

    @Test
    void persistsAndLoadsStatistics() {

        OptMeasureStatistics original =
                createStatistics(
                        organizationId,
                        measureId,
                        period,
                        50
                );

        StoredOptMeasureStatistics saved =
                repository.create(original);

        entityManager.clear();

        StoredOptMeasureStatistics loaded =
                repository.findById(original.id())
                        .orElseThrow();

        assertEquals(
                original,
                loaded.statistics()
        );

        assertEquals(
                saved.version(),
                loaded.version()
        );

        assertEquals(0L, loaded.version());

        assertEquals(
                loaded,
                repository.findByKey(
                        organizationId,
                        measureId,
                        period
                ).orElseThrow()
        );
    }

    // TEST 2 - Duplicati respinti dall'adapter

    @Test
    void rejectsDuplicateLogicalKey() {

        repository.create(
                createStatistics(
                        organizationId,
                        measureId,
                        period,
                        10
                )
        );

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.create(
                        createStatistics(
                                organizationId,
                                measureId,
                                period,
                                20
                        )
                )
        );
    }

    // TEST 3 - Vincolo UNIQUE nel database

    @Test
    void databaseRejectsDuplicateLogicalKey() {

        repository.create(
                createStatistics(
                        organizationId,
                        measureId,
                        period,
                        10
                )
        );

        OptMeasureStatistics duplicate =
                createStatistics(
                        organizationId,
                        measureId,
                        period,
                        20
                );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> springDataRepository.saveAndFlush(
                        OptMeasureStatisticsEntity.fromDomain(
                                duplicate
                        )
                )
        );
    }

    // TEST 4 - Chiavi logiche differenti ammesse

    @Test
    void acceptsDifferentOrganizationsMeasuresAndPeriods() {

        repository.create(
                createStatistics(
                        organizationId,
                        measureId,
                        period,
                        10
                )
        );

        repository.create(
                createStatistics(
                        UUID.randomUUID(),
                        measureId,
                        period,
                        20
                )
        );

        repository.create(
                createStatistics(
                        organizationId,
                        UUID.randomUUID(),
                        period,
                        30
                )
        );

        repository.create(
                createStatistics(
                        organizationId,
                        measureId,
                        new ReportingPeriod(2026, 3),
                        40
                )
        );

        assertEquals(
                4,
                repository.findAll().size()
        );
    }

    // TEST 5 - Ricerca per organizzazione

    @Test
    void loadsOnlyStatisticsOfRequestedOrganization() {

        UUID otherOrganization =
                UUID.randomUUID();

        repository.create(
                createStatistics(
                        organizationId,
                        measureId,
                        period,
                        10
                )
        );

        repository.create(
                createStatistics(
                        organizationId,
                        measureId,
                        new ReportingPeriod(2026, 3),
                        20
                )
        );

        repository.create(
                createStatistics(
                        otherOrganization,
                        measureId,
                        period,
                        30
                )
        );

        List<StoredOptMeasureStatistics> results =
                repository.findByOrganizationId(
                        organizationId
                );

        assertEquals(2, results.size());

        assertTrue(
                results.stream().allMatch(
                        result -> result.statistics()
                                .organizationId()
                                .equals(organizationId)
                )
        );

        assertEquals(
                4,
                results.getFirst()
                        .statistics()
                        .period()
                        .quarter()
        );
    }

    // TEST 6 - Aggiornamento e incremento versione

    @Test
    void updatesCountsAndIncrementsVersion() {

        StoredOptMeasureStatistics original =
                repository.create(
                        createStatistics(
                                organizationId,
                                measureId,
                                period,
                                10
                        )
                );

        OptMeasureStatistics updated =
                original.statistics().update(
                        counts(20),
                        now.plusSeconds(60)
                );

        StoredOptMeasureStatistics saved =
                repository.save(
                        updated,
                        original.version()
                );

        entityManager.clear();

        StoredOptMeasureStatistics loaded =
                repository.findById(updated.id())
                        .orElseThrow();

        assertEquals(
                20,
                loaded.statistics()
                        .statistics()
                        .totalDistinctBeneficiaries()
        );

        assertTrue(
                saved.version() > original.version()
        );

        assertEquals(
                saved.version(),
                loaded.version()
        );

        assertEquals(
                now.plusSeconds(60),
                loaded.statistics().updatedAt()
        );

        assertEquals(
                original.statistics().organizationId(),
                loaded.statistics().organizationId()
        );
    }

    // TEST 7 - Versione obsoleta respinta

    @Test
    void rejectsStaleVersion() {

        StoredOptMeasureStatistics original =
                repository.create(
                        createStatistics(
                                organizationId,
                                measureId,
                                period,
                                10
                        )
                );

        repository.save(
                original.statistics().update(
                        counts(20),
                        now.plusSeconds(60)
                ),
                original.version()
        );

        OptMeasureStatistics staleUpdate =
                original.statistics().update(
                        counts(30),
                        now.plusSeconds(120)
                );

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.save(
                        staleUpdate,
                        original.version()
                )
        );
    }

    // TEST 8 - Chiave logica immutabile

    @Test
    void rejectsChangeOfOwningOrganization() {

        StoredOptMeasureStatistics original =
                repository.create(
                        createStatistics(
                                organizationId,
                                measureId,
                                period,
                                10
                        )
                );

        OptMeasureStatistics invalidUpdate =
                new OptMeasureStatistics(
                        original.statistics().id(),
                        UUID.randomUUID(),
                        measureId,
                        period,
                        counts(20),
                        now.plusSeconds(60)
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.save(
                        invalidUpdate,
                        original.version()
                )
        );
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private OptMeasureStatistics createStatistics(

            UUID organization,

            UUID measure,

            ReportingPeriod reportingPeriod,

            int total

    ) {

        return OptMeasureStatistics.create(
                UUID.randomUUID(),
                organization,
                measure,
                reportingPeriod,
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
