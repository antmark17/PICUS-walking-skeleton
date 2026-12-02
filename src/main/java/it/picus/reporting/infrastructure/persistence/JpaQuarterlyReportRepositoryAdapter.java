
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.ReportStatus;
import it.picus.reporting.domain.*;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.hibernate.exception.ConstraintViolationException;


import java.time.LocalDate;
import java.time.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.Locale;

@Repository
@Transactional(readOnly = true)
public class JpaQuarterlyReportRepositoryAdapter
        implements QuarterlyReportRepository {

    private final SpringDataQuarterlyReportRepository
            repository;

    public JpaQuarterlyReportRepositoryAdapter(
            SpringDataQuarterlyReportRepository repository
    ) {

        this.repository = repository;
    }

    // Creazione

    @Override
    @Transactional
    public StoredQuarterlyReport create(
            QuarterlyReport report
    ) {

        Objects.requireNonNull(report, "report");

        QuarterlyReport emptyDraft =
                QuarterlyReport.createDraft(
                        report.id(),
                        report.operatorId(),
                        report.period(),
                        report.createdAt()
                );

        if (!sameState(emptyDraft, report)) {

            throw new IllegalArgumentException(
                    "E' possibile creare soltanto una nuova bozza"
            );
        }

        if (repository.existsById(report.id())) {

            throw new IllegalArgumentException(
                    "Identificativo della scheda gia' esistente"
            );
        }

        if (findByOperatorAndPeriod(
                report.operatorId(),
                report.period()
        ).isPresent()) {

            throw new IllegalArgumentException(
                    "Scheda trimestrale gia' esistente"
            );
        }

        QuarterlyReportEntity entity =
                QuarterlyReportMapper.toNewEntity(
                        report
                );

        QuarterlyReportEntity saved =
                repository.saveAndFlush(entity);

        return toStored(saved);
    }

    // Ricerca tramite UUID

    @Override
    public Optional<StoredQuarterlyReport> findById(
            UUID reportId
    ) {

        Objects.requireNonNull(reportId, "reportId");

        return repository.findById(reportId)
                .map(this::toStored);
    }

    // Ricerca per operatore e trimestre

    @Override
    public Optional<StoredQuarterlyReport>
    findByOperatorAndPeriod(
            UUID operatorId,
            ReportingPeriod period
    ) {

        Objects.requireNonNull(
                operatorId,
                "operatorId"
        );

        Objects.requireNonNull(period, "period");

        return repository

                .findByOperatorIdAndReportYearAndReportQuarter(
                        operatorId,
                        period.year(),
                        period.quarter()
                )

                .map(this::toStored);
    }

    // Schede appartenenti a un operatore

    @Override
    public List<StoredQuarterlyReport> findByOperatorId(
            UUID operatorId
    ) {

        Objects.requireNonNull(
                operatorId,
                "operatorId"
        );

        return repository

                .findByOperatorIdOrderByReportYearDescReportQuarterDesc(
                        operatorId
                )

                .stream()

                .map(this::toStored)

                .toList();
    }

    // Tutte le schede

    @Override
    public List<StoredQuarterlyReport> findAll() {

        return repository

                .findAllByOrderByReportYearDescReportQuarterDesc()

                .stream()

                .map(this::toStored)

                .toList();
    }

    // Aggiornamento con controllo concorrente

    @Override
    @Transactional
    public StoredQuarterlyReport save(
            QuarterlyReport report,
            long expectedVersion
    ) {

        Objects.requireNonNull(report, "report");

        QuarterlyReportEntity entity =
                repository.findById(report.id())

                        .orElseThrow(
                                () -> new IllegalArgumentException(
                                        "Scheda trimestrale inesistente"
                                )
                        );

        if (entity.version.longValue()
                != expectedVersion) {

            throw new ObjectOptimisticLockingFailureException(
                    QuarterlyReportEntity.class,
                    report.id()
            );
        }

        QuarterlyReport previous =
                QuarterlyReportMapper.toDomain(entity);

        validateUpdate(previous, report);

        QuarterlyReportMapper.appendHistory(
                entity,
                report
        );

        QuarterlyReportMapper.updateCurrentData(
                entity,
                report
        );

        entity.writeSequence++;

        
try {

    repository.flush();

} catch (DataIntegrityViolationException exception) {

    Throwable cause = exception;

    while (cause != null) {

        if (cause instanceof ConstraintViolationException violation) {

            String constraint = violation.getConstraintName();

            if (constraint != null) {

                String normalized =
                        constraint.toUpperCase(Locale.ROOT);

                if ("23505".equals(violation.getSQLState())
                        && (normalized.contains("UK_REPORT_REVISION_NUMBER")
                        || normalized.contains("UK_REVIEW_REPORT_REVISION"))) {

                    throw new OptimisticLockingFailureException(
                            "La scheda e' stata modificata da un'altra transazione",
                            exception
                    );
                }
            }
        }

        cause = cause.getCause();
    }

    throw exception;
}


        return toStored(entity);
    }

    // Verifica della transizione richiesta

    private void validateUpdate(
            QuarterlyReport previous,
            QuarterlyReport incoming
    ) {

        if (!previous.operatorId().equals(
                incoming.operatorId()
        )
                || !previous.period().equals(
                        incoming.period()
                )
                || !previous.createdAt().equals(
                        incoming.createdAt()
                )) {

            throw new IllegalArgumentException(
                    "I dati identificativi della scheda non sono modificabili"
            );
        }

        QuarterlyReport expected;

        if (previous.status() == ReportStatus.BOZZA
                || previous.status()
                        == ReportStatus.DA_CORREGGERE) {

            if (previous.status()
                    == incoming.status()) {

                LocalDate date = LocalDate.ofInstant(
                        incoming.updatedAt(),
                        ZoneId.of("Europe/Rome")
                );

                expected = previous.saveDraft(

                        incoming.activities(),

                        incoming.statistics(),

                        incoming.note(),

                        date,

                        incoming.updatedAt()

                );

            } else if (incoming.status()
                    == ReportStatus.INVIATA) {

                expected = previous.submit(
                        incoming.accuracyConfirmed(),
                        incoming.updatedAt()
                );

            } else {

                throw invalidTransition();
            }

        } else if (previous.status()
                == ReportStatus.INVIATA
                && incoming.status()
                        == ReportStatus.IN_VERIFICA) {

            expected = previous.startReview(
                    incoming.updatedAt()
            );

        } else if (previous.status()
                == ReportStatus.IN_VERIFICA) {

            if (incoming.reviews().size()
                    != previous.reviews().size() + 1) {

                throw invalidTransition();
            }

            ReportReview decision =
                    incoming.reviews().getLast();

            if (incoming.status()
                    == ReportStatus.DA_CORREGGERE) {

                expected = previous.returnForCorrection(

                        decision.reviewerUsername(),

                        decision.correctionReason(),

                        incoming.updatedAt()

                );

            } else if (incoming.status()
                    == ReportStatus.VERIFICATA) {

                expected = previous.verify(

                        decision.reviewerUsername(),

                        incoming.updatedAt()

                );

            } else {

                throw invalidTransition();
            }

        } else {

            throw invalidTransition();
        }

        if (!sameState(expected, incoming)) {

            throw new IllegalStateException(
                    "Aggiornamento della scheda non coerente con il dominio"
            );
        }
    }

    private IllegalStateException invalidTransition() {

        return new IllegalStateException(
                "Transizione della scheda non consentita"
        );
    }

    // Confronto dello stato completo

    private static boolean sameState(
            QuarterlyReport first,
            QuarterlyReport second
    ) {

        return first.id().equals(second.id())

                && first.operatorId().equals(
                        second.operatorId()
                )

                && first.period().equals(
                        second.period()
                )

                && first.status() == second.status()

                && first.activities().equals(
                        second.activities()
                )

                && first.statistics().equals(
                        second.statistics()
                )

                && first.accuracyConfirmed()
                        == second.accuracyConfirmed()

                && Objects.equals(
                        first.note(),
                        second.note()
                )

                && first.revisions().equals(
                        second.revisions()
                )

                && first.reviews().equals(
                        second.reviews()
                )

                && first.createdAt().equals(
                        second.createdAt()
                )

                && first.updatedAt().equals(
                        second.updatedAt()
                );
    }

    private StoredQuarterlyReport toStored(
            QuarterlyReportEntity entity
    ) {

        return new StoredQuarterlyReport(

                QuarterlyReportMapper.toDomain(entity),

                entity.version

        );
    }
}
