
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.*;
import it.picus.reporting.domain.*;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaQuarterlyReportRepositoryAdapter.class)
class JpaQuarterlyReportRepositoryAdapterTest {

    @Autowired
    private QuarterlyReportRepository repository;

    @Autowired
    private EntityManager entityManager;

    private final UUID operatorId =
            UUID.randomUUID();

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    private final LocalDate today =
            LocalDate.of(2026, 11, 27);

    // TEST 1

    @Test
    void createsAndReloadsDraft() {

        StoredQuarterlyReport created =
                createDraft();

        entityManager.clear();

        StoredQuarterlyReport loaded =
                reload(created);

        assertEquals(
                created.report().id(),
                loaded.report().id()
        );

        assertEquals(
                operatorId,
                loaded.report().operatorId()
        );

        assertEquals(
                new ReportingPeriod(2026, 4),
                loaded.report().period()
        );

        assertEquals(
                ReportStatus.BOZZA,
                loaded.report().status()
        );

        assertEquals(
                created.version(),
                loaded.version()
        );

        assertTrue(
                loaded.report().activities().isEmpty()
        );

        assertTrue(
                loaded.report().revisions().isEmpty()
        );
    }

    // TEST 2

    @Test
    void persistsActivitiesStatisticsAndNotes() {

        StoredQuarterlyReport stored =
                createDraft();

        ReportActivity first =
                createActivity(
                        stored.report().id(),
                        null
                );

        ReportActivity second =
                createActivity(
                        stored.report().id(),
                        UUID.randomUUID()
                );

        BeneficiaryStatistics statistics =
                createStatistics(10);

        QuarterlyReport updated =
                stored.report().saveDraft(

                        List.of(first, second),

                        statistics,

                        ReportNote.DATI_AGGREGATI_DA_REGISTRI,

                        today,

                        now.plusSeconds(60)

                );

        StoredQuarterlyReport saved =
                repository.save(
                        updated,
                        stored.version()
                );

        entityManager.clear();

        StoredQuarterlyReport loaded =
                reload(saved);

        assertEquals(
                List.of(first, second),
                loaded.report().activities()
        );

        assertEquals(
                statistics,
                loaded.report().statistics()
        );

        assertEquals(
                ReportNote.DATI_AGGREGATI_DA_REGISTRI,
                loaded.report().note()
        );

        assertTrue(
                loaded.version() > stored.version()
        );
    }

    // TEST 3

    @Test
    void findsReportsByOperatorAndPeriod() {

        StoredQuarterlyReport first =
                createDraft();

        repository.create(
                QuarterlyReport.createDraft(

                        UUID.randomUUID(),

                        operatorId,

                        new ReportingPeriod(2026, 3),

                        now

                )
        );

        repository.create(
                QuarterlyReport.createDraft(

                        UUID.randomUUID(),

                        UUID.randomUUID(),

                        new ReportingPeriod(2026, 4),

                        now

                )
        );

        entityManager.clear();

        StoredQuarterlyReport found =
                repository.findByOperatorAndPeriod(

                        operatorId,

                        new ReportingPeriod(2026, 4)

                ).orElseThrow();

        assertEquals(
                first.report().id(),
                found.report().id()
        );

        List<StoredQuarterlyReport> reports =
                repository.findByOperatorId(
                        operatorId
                );

        assertEquals(2, reports.size());

        assertEquals(
                4,
                reports.getFirst()
                        .report()
                        .period()
                        .quarter()
        );

        assertEquals(
                3,
                reports.getLast()
                        .report()
                        .period()
                        .quarter()
        );

        assertTrue(
                repository.findById(
                        UUID.randomUUID()
                ).isEmpty()
        );

        assertTrue(
                repository.findByOperatorAndPeriod(
                        operatorId,
                        new ReportingPeriod(2026, 1)
                ).isEmpty()
        );
    }

    // TEST 4

    @Test
    void rejectsDuplicateQuarterlyReport() {

        createDraft();

        QuarterlyReport duplicate =
                QuarterlyReport.createDraft(

                        UUID.randomUUID(),

                        operatorId,

                        new ReportingPeriod(2026, 4),

                        now

                );

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.create(duplicate)
        );
    }

    // TEST 5

    @Test
    void rejectsStaleVersion() {

        StoredQuarterlyReport initial =
                createDraft();

        QuarterlyReport firstUpdate =
                initial.report().saveDraft(

                        List.of(),

                        createStatistics(10),

                        today,

                        now.plusSeconds(60)

                );

        StoredQuarterlyReport saved =
                repository.save(
                        firstUpdate,
                        initial.version()
                );

        entityManager.clear();

        QuarterlyReport secondUpdate =
                initial.report().saveDraft(

                        List.of(),

                        createStatistics(20),

                        today,

                        now.plusSeconds(120)

                );

        assertTrue(
                saved.version() > initial.version()
        );

        assertThrows(

                ObjectOptimisticLockingFailureException.class,

                () -> repository.save(
                        secondUpdate,
                        initial.version()
                )

        );
    }

    // TEST 6

    @Test
    void persistsCompleteWorkflowAndPreservesHistory() {

        StoredQuarterlyReport stored =
                createDraft();

        ReportActivity originalActivity =
                createActivity(
                        stored.report().id(),
                        UUID.randomUUID()
                );

        stored = repository.save(

                stored.report().saveDraft(

                        List.of(originalActivity),

                        createStatistics(10),

                        today,

                        now.plusSeconds(60)

                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        // Primo invio

        stored = repository.save(

                stored.report().submit(
                        true,
                        now.plusSeconds(120)
                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        ReportRevision firstRevision =
                stored.report().revisions().getFirst();

        QuarterlyReportEntity persistedEntity =
                entityManager.find(
                        QuarterlyReportEntity.class,
                        stored.report().id()
                );

        UUID firstRevisionEntityId =
                persistedEntity.revisions
                        .getFirst().id;

        // Presa in carico

        stored = repository.save(

                stored.report().startReview(
                        now.plusSeconds(180)
                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        // Richiesta di correzione

        stored = repository.save(

                stored.report().returnForCorrection(

                        "banco",

                        CorrectionReason.STATISTICHE_INCOERENTI,

                        now.plusSeconds(240)

                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        // Correzione della scheda

        ReportActivity correctedActivity =
                createActivity(
                        stored.report().id(),
                        null
                );

        stored = repository.save(

                stored.report().saveDraft(

                        List.of(correctedActivity),

                        createStatistics(15),

                        today,

                        now.plusSeconds(300)

                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        assertEquals(
                ReportStatus.DA_CORREGGERE,
                stored.report().status()
        );

        assertEquals(
                15,
                stored.report().statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                firstRevision,
                stored.report().latestSubmittedRevision()
                        .orElseThrow()
        );

        // Secondo invio

        stored = repository.save(

                stored.report().submit(
                        true,
                        now.plusSeconds(360)
                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        assertEquals(
                2,
                stored.report().revisions().size()
        );

        // Seconda presa in carico

        stored = repository.save(

                stored.report().startReview(
                        now.plusSeconds(420)
                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        // Verifica definitiva

        stored = repository.save(

                stored.report().verify(
                        "banco",
                        now.plusSeconds(480)
                ),

                stored.version()

        );

        entityManager.clear();
        stored = reload(stored);

        QuarterlyReport verified =
                stored.report();

        assertEquals(
                ReportStatus.VERIFICATA,
                verified.status()
        );

        assertEquals(2, verified.revisions().size());

        assertEquals(2, verified.reviews().size());

        assertEquals(
                firstRevision,
                verified.revisions().getFirst()
        );

        assertEquals(
                List.of(originalActivity),
                verified.revisions()
                        .getFirst()
                        .activities()
        );

        assertEquals(
                List.of(correctedActivity),
                verified.revisions()
                        .getLast()
                        .activities()
        );

        assertEquals(
                10,
                verified.revisions()
                        .getFirst()
                        .statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                15,
                verified.revisions()
                        .getLast()
                        .statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                CorrectionReason.STATISTICHE_INCOERENTI,
                verified.reviews()
                        .getFirst()
                        .correctionReason()
        );

        assertEquals(
                ReportStatus.VERIFICATA,
                verified.reviews()
                        .getLast()
                        .outcome()
        );

        QuarterlyReportEntity finalEntity =
                entityManager.find(
                        QuarterlyReportEntity.class,
                        verified.id()
                );

        ReportRevisionEntity originalRevisionEntity =
                finalEntity.revisions.stream()

                        .filter(
                                revision ->
                                        revision.revisionNumber == 1
                        )

                        .findFirst()

                        .orElseThrow();

        assertEquals(
                firstRevisionEntityId,
                originalRevisionEntity.id
        );
    }

    // TEST 7

    @Test
    void rejectsHistoryManipulation() {

        StoredQuarterlyReport stored =
                createDraft();

        stored = repository.save(

                stored.report().submit(
                        true,
                        now.plusSeconds(60)
                ),

                stored.version()

        );

        entityManager.clear();

        StoredQuarterlyReport loaded =
                reload(stored);

        QuarterlyReport original =
                loaded.report();

        // Simulazione di una ricostruzione non valida

        QuarterlyReport manipulated =
                QuarterlyReport.restore(

                        original.id(),

                        original.operatorId(),

                        original.period(),

                        ReportStatus.IN_VERIFICA,

                        original.activities(),

                        original.statistics(),

                        original.accuracyConfirmed(),

                        original.note(),

                        List.of(),

                        original.reviews(),

                        original.createdAt(),

                        now.plusSeconds(120)

                );

        assertThrows(
                IllegalStateException.class,
                () -> repository.save(
                        manipulated,
                        loaded.version()
                )
        );
    }

    // TEST 8

    @Test
    void rejectsChangesToVerifiedReport() {

        StoredQuarterlyReport stored =
                createDraft();

        stored = repository.save(

                stored.report().submit(
                        true,
                        now.plusSeconds(60)
                ),

                stored.version()

        );

        stored = repository.save(

                stored.report().startReview(
                        now.plusSeconds(120)
                ),

                stored.version()

        );

        stored = repository.save(

                stored.report().verify(
                        "banco",
                        now.plusSeconds(180)
                ),

                stored.version()

        );

        entityManager.clear();

        StoredQuarterlyReport verified =
                reload(stored);

        assertThrows(
                IllegalStateException.class,
                () -> repository.save(
                        verified.report(),
                        verified.version()
                )
        );
    }

    // Metodi di supporto

    private StoredQuarterlyReport createDraft() {

        return repository.create(

                QuarterlyReport.createDraft(

                        UUID.randomUUID(),

                        operatorId,

                        new ReportingPeriod(2026, 4),

                        now

                )

        );
    }

    private StoredQuarterlyReport reload(
            StoredQuarterlyReport stored
    ) {

        return repository.findById(
                stored.report().id()
        ).orElseThrow();
    }

    private BeneficiaryStatistics createStatistics(
            int total
    ) {

        return new BeneficiaryStatistics(

                total,

                1,

                2,

                3,

                0,

                null,

                null,

                null,

                null

        );
    }

    private ReportActivity createActivity(
            UUID reportId,
            UUID appointmentId
    ) {

        return new ReportActivity(

                UUID.randomUUID(),

                reportId,

                LocalDate.of(2026, 11, 10),

                LocalTime.of(9, 0),

                LocalTime.of(10, 0),

                UUID.randomUUID(),

                "Misura dimostrativa",

                "Napoli",

                ActivityMode.IN_PERSON,

                appointmentId == null
                        ? ActivityOrigin.DIRECT
                        : ActivityOrigin.PICUS,

                null,

                appointmentId == null
                        ? null
                        : UUID.randomUUID(),

                appointmentId,

                5,

                BeneficiaryType.INDIVIDUAL

        );
    }
}
