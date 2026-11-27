
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.OptMeasureStatistics;
import it.picus.reporting.domain.OptMeasureStatisticsRepository;
import it.picus.reporting.domain.ReportingPeriod;
import it.picus.reporting.domain.StoredOptMeasureStatistics;
import org.springframework.dao.DataIntegrityViolationException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
@Transactional(readOnly = true)
public class JpaOptMeasureStatisticsRepositoryAdapter
        implements OptMeasureStatisticsRepository {

    private final SpringDataOptMeasureStatisticsRepository repository;

    public JpaOptMeasureStatisticsRepositoryAdapter(
            SpringDataOptMeasureStatisticsRepository repository) {

        this.repository = repository;
    }

    // =============================================
    // CREAZIONE
    // =============================================

    @Override
    @Transactional
    public StoredOptMeasureStatistics create(
            OptMeasureStatistics statistics) {

        Objects.requireNonNull(
                statistics,
                "statistics");

        if (repository.existsById(statistics.id())) {

            throw new OptimisticLockingFailureException(
                    "Identificativo statistiche gia esistente");
        }

        if (findByKey(
                statistics.organizationId(),
                statistics.measureId(),
                statistics.period()).isPresent()) {

            throw new OptimisticLockingFailureException(
                    "Statistiche gia esistenti per OPT, misura e periodo");
        }

        OptMeasureStatisticsEntity entity = OptMeasureStatisticsEntity.fromDomain(
                statistics);

        try {

            return toStored(
                    repository.saveAndFlush(entity));

        } catch (DataIntegrityViolationException exception) {

            throw new OptimisticLockingFailureException(
                    "Conflitto di integrita durante la creazione delle statistiche",
                    exception);
        }
    }

    // =============================================
    // RICERCA PER ID
    // =============================================

    @Override
    public Optional<StoredOptMeasureStatistics> findById(
            UUID id) {

        Objects.requireNonNull(id, "id");

        return repository.findById(id)
                .map(this::toStored);
    }

    // =============================================
    // RICERCA PER CHIAVE LOGICA
    // =============================================

    @Override
    public Optional<StoredOptMeasureStatistics> findByKey(

            UUID organizationId,

            UUID measureId,

            ReportingPeriod period

    ) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        Objects.requireNonNull(
                measureId,
                "measureId");

        Objects.requireNonNull(
                period,
                "period");

        return repository
                .findByOrganizationIdAndMeasureIdAndReportYearAndReportQuarter(
                        organizationId,
                        measureId,
                        period.year(),
                        period.quarter())
                .map(this::toStored);
    }

    // =============================================
    // ELENCO STATISTICHE DI UNA OPT
    // =============================================

    @Override
    public List<StoredOptMeasureStatistics> findByOrganizationId(UUID organizationId) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        return repository
                .findByOrganizationIdOrderByReportYearDescReportQuarterDescIdAsc(
                        organizationId)
                .stream()
                .map(this::toStored)
                .toList();
    }

    // =============================================
    // ELENCO COMPLETO
    // =============================================

    @Override
    public List<StoredOptMeasureStatistics> findAll() {

        return repository
                .findAllByOrderByReportYearDescReportQuarterDescIdAsc()
                .stream()
                .map(this::toStored)
                .toList();
    }

    // =============================================
    // AGGIORNAMENTO CON OPTIMISTIC LOCKING
    // =============================================

    @Override
    @Transactional
    public StoredOptMeasureStatistics save(

            OptMeasureStatistics statistics,

            long expectedVersion

    ) {

        Objects.requireNonNull(
                statistics,
                "statistics");

        if (expectedVersion < 0) {

            throw new IllegalArgumentException(
                    "Versione non valida");
        }

        OptMeasureStatisticsEntity entity = repository.findById(statistics.id())
                .orElseThrow(
                        () -> new IllegalStateException(
                                "Statistiche non trovate"));

        Long currentVersion = entity.getVersion();

        if (currentVersion == null
                || currentVersion.longValue() != expectedVersion) {

            throw new OptimisticLockingFailureException(
                    "Statistiche modificate da un altro aggiornamento");
        }

        OptMeasureStatistics current = entity.toDomain();

        // La chiave logica non deve cambiare.

        if (!current.organizationId().equals(
                statistics.organizationId())
                || !current.measureId().equals(
                        statistics.measureId())
                || !current.period().equals(
                        statistics.period())) {

            throw new IllegalArgumentException(
                    "Non e possibile modificare OPT, misura o periodo");
        }

        // Il timestamp non puo tornare indietro.

        if (statistics.updatedAt().isBefore(
                current.updatedAt())) {

            throw new IllegalArgumentException(
                    "Timestamp di aggiornamento non valido");
        }

        entity.updateCounts(statistics);

        return toStored(
                repository.saveAndFlush(entity));
    }

    // =============================================
    // CONVERSIONE ENTITY -> DOMINIO CON VERSIONE
    // =============================================

    private StoredOptMeasureStatistics toStored(
            OptMeasureStatisticsEntity entity) {

        return new StoredOptMeasureStatistics(

                entity.toDomain(),

                Objects.requireNonNull(
                        entity.getVersion(),
                        "version"));
    }
}
