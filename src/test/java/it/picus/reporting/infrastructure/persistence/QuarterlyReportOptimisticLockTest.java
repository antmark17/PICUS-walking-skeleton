
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.QuarterlyReport;
import it.picus.reporting.domain.ReportingPeriod;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class QuarterlyReportOptimisticLockTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rejectsConcurrentUpdates() {

        UUID reportId = UUID.randomUUID();

        Instant now =
                Instant.parse("2026-11-27T10:00:00Z");

        QuarterlyReport draft =
                QuarterlyReport.createDraft(

                        reportId,

                        UUID.randomUUID(),

                        new ReportingPeriod(2026, 4),

                        now

                );

        EntityManager setup =
                entityManagerFactory.createEntityManager();

        try {

            setup.getTransaction().begin();

            setup.persist(
                    QuarterlyReportMapper.toNewEntity(
                            draft
                    )
            );

            setup.getTransaction().commit();

        } finally {

            closeManager(setup);
        }

        EntityManager first =
                entityManagerFactory.createEntityManager();

        EntityManager second =
                entityManagerFactory.createEntityManager();

        try {

            first.getTransaction().begin();

            second.getTransaction().begin();

            QuarterlyReportEntity firstCopy =
                    first.find(
                            QuarterlyReportEntity.class,
                            reportId
                    );

            QuarterlyReportEntity secondCopy =
                    second.find(
                            QuarterlyReportEntity.class,
                            reportId
                    );

            assertEquals(
                    firstCopy.version,
                    secondCopy.version
            );

            // Prima transazione: salvataggio riuscito

            firstCopy.writeSequence++;

            firstCopy.updatedAt =
                    now.plusSeconds(60);

            first.getTransaction().commit();

            // Seconda transazione: versione obsoleta

            secondCopy.writeSequence++;

            secondCopy.updatedAt =
                    now.plusSeconds(120);

            assertThrows(
                    OptimisticLockException.class,
                    second::flush
            );

        } finally {

            closeManager(first);

            closeManager(second);

            verifyAndRemove(
                    reportId,
                    now.plusSeconds(60)
            );
        }
    }

    private void verifyAndRemove(
            UUID reportId,
            Instant expectedTimestamp
    ) {

        EntityManager manager =
                entityManagerFactory.createEntityManager();

        try {

            manager.getTransaction().begin();

            QuarterlyReportEntity entity =
                    manager.find(
                            QuarterlyReportEntity.class,
                            reportId
                    );

            assertNotNull(entity);

            assertEquals(
                    expectedTimestamp,
                    entity.updatedAt
            );

            assertEquals(1L, entity.writeSequence);

            manager.remove(entity);

            manager.getTransaction().commit();

        } finally {

            closeManager(manager);
        }
    }

    private void closeManager(
            EntityManager manager
    ) {

        if (manager.getTransaction().isActive()) {

            manager.getTransaction().rollback();
        }

        manager.close();
    }
}
