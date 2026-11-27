
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.BeneficiaryStatistics;
import it.picus.reporting.domain.OptMeasureStatistics;
import it.picus.reporting.domain.ReportingPeriod;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceException;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@DirtiesContext(
        classMode = DirtiesContext.ClassMode.AFTER_CLASS
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OptMeasureStatisticsConcurrencyTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    private final UUID organizationId =
            UUID.randomUUID();

    private final UUID measureId =
            UUID.randomUUID();

    private final ReportingPeriod period =
            new ReportingPeriod(2026, 4);

    // TEST 1 - Aggiornamenti concorrenti

    @Test
    void preventsConcurrentLostUpdate() {

        OptMeasureStatistics original =
                createStatistics(50);

        persist(original);

        EntityManager first =
                entityManagerFactory.createEntityManager();

        EntityManager second =
                entityManagerFactory.createEntityManager();

        try {

            first.getTransaction().begin();

            second.getTransaction().begin();

            OptMeasureStatisticsEntity firstEntity =
                    first.find(
                            OptMeasureStatisticsEntity.class,
                            original.id()
                    );

            OptMeasureStatisticsEntity secondEntity =
                    second.find(
                            OptMeasureStatisticsEntity.class,
                            original.id()
                    );

            assertEquals(
                    firstEntity.getVersion(),
                    secondEntity.getVersion()
            );

            firstEntity.updateCounts(
                    original.update(
                            counts(60),
                            now.plusSeconds(60)
                    )
            );

            secondEntity.updateCounts(
                    original.update(
                            counts(70),
                            now.plusSeconds(120)
                    )
            );

            first.getTransaction().commit();

            assertThrows(
                    OptimisticLockException.class,
                    second::flush
            );

        } finally {

            rollbackAndClose(second);

            rollbackAndClose(first);
        }

        EntityManager verification =
                entityManagerFactory.createEntityManager();

        try {

            OptMeasureStatisticsEntity loaded =
                    verification.find(
                            OptMeasureStatisticsEntity.class,
                            original.id()
                    );

            assertEquals(
                    60,
                    loaded.toDomain()
                            .statistics()
                            .totalDistinctBeneficiaries()
            );

            assertEquals(
                    Long.valueOf(1),
                    loaded.getVersion()
            );

        } finally {

            verification.close();

            deleteById(original.id());
        }
    }

    // TEST 2 - Inserimento duplicato concorrente

    @Test
    void preventsConcurrentDuplicateCreation() {

        OptMeasureStatistics firstStatistics =
                createStatistics(10);

        OptMeasureStatistics secondStatistics =
                createStatistics(20);

        EntityManager first =
                entityManagerFactory.createEntityManager();

        EntityManager second =
                entityManagerFactory.createEntityManager();

        try {

            first.getTransaction().begin();

            second.getTransaction().begin();

            // Entrambe le transazioni verificano
            // che la chiave logica non esista.

            assertEquals(
                    0L,
                    countMatchingStatistics(first)
            );

            assertEquals(
                    0L,
                    countMatchingStatistics(second)
            );

            first.persist(
                    OptMeasureStatisticsEntity.fromDomain(
                            firstStatistics
                    )
            );

            first.getTransaction().commit();

            second.persist(
                    OptMeasureStatisticsEntity.fromDomain(
                            secondStatistics
                    )
            );

            assertThrows(
                    PersistenceException.class,
                    second::flush
            );

        } finally {

            rollbackAndClose(second);

            rollbackAndClose(first);
        }

        EntityManager verification =
                entityManagerFactory.createEntityManager();

        try {

            assertEquals(
                    1L,
                    countMatchingStatistics(
                            verification
                    )
            );

            assertNotNull(
                    verification.find(
                            OptMeasureStatisticsEntity.class,
                            firstStatistics.id()
                    )
            );

            assertNull(
                    verification.find(
                            OptMeasureStatisticsEntity.class,
                            secondStatistics.id()
                    )
            );

        } finally {

            verification.close();

            deleteById(firstStatistics.id());

            deleteById(secondStatistics.id());
        }
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private long countMatchingStatistics(
            EntityManager entityManager
    ) {

        return entityManager.createQuery(
                """
                select count(s)
                from OptMeasureStatisticsEntity s
                where s.organizationId = :organizationId
                  and s.measureId = :measureId
                  and s.reportYear = :year
                  and s.reportQuarter = :quarter
                """,
                Long.class
        )
                .setParameter(
                        "organizationId",
                        organizationId
                )
                .setParameter(
                        "measureId",
                        measureId
                )
                .setParameter(
                        "year",
                        period.year()
                )
                .setParameter(
                        "quarter",
                        period.quarter()
                )
                .getSingleResult();
    }

    private void persist(
            OptMeasureStatistics statistics
    ) {

        EntityManager entityManager =
                entityManagerFactory.createEntityManager();

        try {

            entityManager.getTransaction().begin();

            entityManager.persist(
                    OptMeasureStatisticsEntity.fromDomain(
                            statistics
                    )
            );

            entityManager.getTransaction().commit();

        } finally {

            rollbackAndClose(entityManager);
        }
    }

    private void deleteById(UUID id) {

        EntityManager entityManager =
                entityManagerFactory.createEntityManager();

        try {

            entityManager.getTransaction().begin();

            OptMeasureStatisticsEntity entity =
                    entityManager.find(
                            OptMeasureStatisticsEntity.class,
                            id
                    );

            if (entity != null) {

                entityManager.remove(entity);
            }

            entityManager.getTransaction().commit();

        } finally {

            rollbackAndClose(entityManager);
        }
    }

    private void rollbackAndClose(
            EntityManager entityManager
    ) {

        try {

            if (entityManager.getTransaction()
                    .isActive()) {

                entityManager.getTransaction()
                        .rollback();
            }

        } finally {

            entityManager.close();
        }
    }

    private OptMeasureStatistics createStatistics(
            int total
    ) {

        return OptMeasureStatistics.create(
                UUID.randomUUID(),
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
