
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.*;
import it.picus.reporting.api.ReportStatus;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaQuarterlyReportRepositoryAdapter.class)
@DirtiesContext(
        classMode = DirtiesContext.ClassMode.AFTER_CLASS
)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class QuarterlyReportConcurrentSubmissionTest {

    @Autowired
    private QuarterlyReportRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void preventsConcurrentSubmissionOfSameReport() {

        UUID reportId = UUID.randomUUID();

        UUID operatorId = UUID.randomUUID();

        Instant now =
                Instant.parse("2026-11-27T10:00:00Z");

        ReportingPeriod period =
                new ReportingPeriod(2026, 4);

        TransactionTemplate transaction =
                new TransactionTemplate(
                        transactionManager
                );

        transaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        // Creazione della scheda iniziale.

        repository.create(
                QuarterlyReport.createDraft(
                        reportId,
                        operatorId,
                        period,
                        now
                )
        );

        // Due transazioni indipendenti tentano
        // di inviare la stessa versione.

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> transaction.executeWithoutResult(
                        outerStatus -> {

                            StoredQuarterlyReport first =
                                    repository.findById(reportId)
                                            .orElseThrow();

                            QuarterlyReport firstSubmission =
                                    first.report().submit(
                                            true,
                                            now.plusSeconds(60)
                                    );

                            transaction.executeWithoutResult(
                                    innerStatus -> {

                                        StoredQuarterlyReport second =
                                                repository.findById(
                                                        reportId
                                                ).orElseThrow();

                                        assertEquals(
                                                first.version(),
                                                second.version()
                                        );

                                        QuarterlyReport secondSubmission =
                                                second.report().submit(
                                                        true,
                                                        now.plusSeconds(60)
                                                );

                                        repository.save(
                                                secondSubmission,
                                                second.version()
                                        );
                                    }
                            );

                            // La transazione interna ha gia'
                            // salvato e confermato l'invio.
                            // Questo aggiornamento deve fallire.

                            repository.save(
                                    firstSubmission,
                                    first.version()
                            );
                        }
                )
        );

        // Verifica dello stato finale persistito.

        StoredQuarterlyReport persisted =
                repository.findById(reportId)
                        .orElseThrow();

        QuarterlyReport report =
                persisted.report();

        assertEquals(
                ReportStatus.INVIATA,
                report.status()
        );

        assertEquals(
                1,
                report.revisions().size()
        );

        assertEquals(
                1,
                report.latestSubmittedRevision()
                        .orElseThrow()
                        .revisionNumber()
        );

        assertTrue(
                report.accuracyConfirmed()
        );
    }
}
