package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.ReportStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class QuarterlyReportSchemaTest {

    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsQuarterlyReport() {

        UUID operatorId = UUID.randomUUID();

        QuarterlyReportEntity entity =
                createEntity(operatorId);

        entityManager.persist(entity);
        entityManager.flush();

        UUID reportId = entity.id;

        entityManager.clear();

        QuarterlyReportEntity loaded =
                entityManager.find(
                        QuarterlyReportEntity.class,
                        reportId
                );

        assertNotNull(loaded);
        assertEquals(reportId, loaded.id);
        assertEquals(operatorId, loaded.operatorId);
        assertEquals(2026, loaded.reportYear);
        assertEquals(4, loaded.reportQuarter);
        assertEquals(ReportStatus.BOZZA, loaded.status);
        assertNotNull(loaded.version);
        assertEquals(0, loaded.statistics.totalDistinctBeneficiaries);
        assertTrue(loaded.activities.isEmpty());
        assertTrue(loaded.revisions.isEmpty());
        assertTrue(loaded.reviews.isEmpty());
    }

    @Test
    void rejectsDuplicateQuarterForSameOperator() {

        UUID operatorId = UUID.randomUUID();

        QuarterlyReportEntity first =
                createEntity(operatorId);

        entityManager.persist(first);
        entityManager.flush();

        QuarterlyReportEntity second =
                createEntity(operatorId);

        assertThrows(
                PersistenceException.class,
                () -> {
                    entityManager.persist(second);
                    entityManager.flush();
                }
        );
    }

    @Test
    void incrementsVersionAfterUpdate() {

        QuarterlyReportEntity entity =
                createEntity(UUID.randomUUID());

        entityManager.persist(entity);
        entityManager.flush();

        long previousVersion = entity.version;

        entity.updatedAt =
                entity.updatedAt.plusSeconds(60);

        entity.writeSequence++;

        entityManager.flush();

        assertTrue(entity.version > previousVersion);
    }

    private QuarterlyReportEntity createEntity(UUID operatorId) {

        QuarterlyReportEntity entity =
                new QuarterlyReportEntity();

        entity.id = UUID.randomUUID();
        entity.operatorId = operatorId;
        entity.reportYear = 2026;
        entity.reportQuarter = 4;
        entity.status = ReportStatus.BOZZA;

        entity.statistics =
                new BeneficiaryStatisticsEmbeddable();

        entity.accuracyConfirmed = false;

        entity.createdAt =
                Instant.parse("2026-11-27T10:00:00Z");

        entity.updatedAt = entity.createdAt;
        entity.writeSequence = 0;

        return entity;
    }
}
