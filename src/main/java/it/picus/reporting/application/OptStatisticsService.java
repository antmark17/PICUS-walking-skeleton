
package it.picus.reporting.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;

import it.picus.organizations.api.OrganizationLookup;

import it.picus.reporting.api.*;
import it.picus.reporting.domain.*;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class OptStatisticsService
                implements OptStatisticsUseCases {

        private final OptMeasureStatisticsRepository repository;

        private final CurrentActorProvider actorProvider;

        private final OrganizationLookup organizationLookup;

        private final ObjectProvider<MeasureLookup> measureLookups;

        private final ObjectProvider<OptMeasureEligibilityLookup> eligibilityLookups;

        private final Clock clock;

        public OptStatisticsService(

                        OptMeasureStatisticsRepository repository,

                        CurrentActorProvider actorProvider,

                        OrganizationLookup organizationLookup,

                        ObjectProvider<MeasureLookup> measureLookups,

                        ObjectProvider<OptMeasureEligibilityLookup> eligibilityLookups,

                        @Qualifier("reportingClock") Clock clock

        ) {

                this.repository = repository;

                this.actorProvider = actorProvider;

                this.organizationLookup = organizationLookup;

                this.measureLookups = measureLookups;

                this.eligibilityLookups = eligibilityLookups;

                this.clock = clock;
        }

        // =============================================
        // CREAZIONE E AGGIORNAMENTO STATISTICHE OPT
        // =============================================

        @Override
        @Transactional
        public OptMeasureStatisticsDto saveForMeasure(

                        UUID measureId,

                        int year,

                        int quarter,

                        SaveOptStatisticsCommand command

        ) {

                UUID organizationId = requireOptOrganization();

                Objects.requireNonNull(
                                measureId,
                                "measureId");

                Objects.requireNonNull(
                                command,
                                "command");

                ReportingPeriod period = new ReportingPeriod(
                                year,
                                quarter);

                Instant now = now();

                validatePeriod(period, now);

                BeneficiaryStatistics counts = ReportingDtoMapper.toDomain(
                                command.statistics());

                requireReportableMeasure(
                                organizationId,
                                measureId,
                                period);

                Optional<StoredOptMeasureStatistics> existing = repository.findByKey(
                                organizationId,
                                measureId,
                                period);

                Long expectedVersion = command.expectedVersion();

                // NUOVA REGISTRAZIONE

                if (existing.isEmpty()) {

                        if (expectedVersion != null) {

                                throw new OptimisticLockingFailureException(
                                                "Registrazione non disponibile per l'aggiornamento");
                        }

                        OptMeasureStatistics created = OptMeasureStatistics.create(
                                        UUID.randomUUID(),
                                        organizationId,
                                        measureId,
                                        period,
                                        counts,
                                        now);

                        return OptStatisticsDtoMapper.toDto(
                                        repository.create(created));
                }

                // AGGIORNAMENTO REGISTRAZIONE ESISTENTE

                StoredOptMeasureStatistics current = existing.orElseThrow();

                if (expectedVersion == null
                                || expectedVersion.longValue() != current.version()) {

                        throw new OptimisticLockingFailureException(
                                        "Statistiche gia presenti o versione obsoleta");
                }

                OptMeasureStatistics updated = current.statistics().update(
                                counts,
                                now);

                return OptStatisticsDtoMapper.toDto(
                                repository.save(
                                                updated,
                                                expectedVersion.longValue()));
        }

        // =============================================
        // CONSULTAZIONE DELLA OPT AUTENTICATA
        // =============================================

        @Override
        public List<OptMeasureStatisticsDto> listMine() {

                UUID organizationId = requireOptOrganization();

                OptMeasureEligibilityLookup eligibilityLookup = eligibilityLookups.getIfAvailable();

                if (eligibilityLookup == null) {

                        return List.of();
                }

                return repository
                                .findByOrganizationId(organizationId)
                                .stream()

                                .filter(stored -> {

                                        var statistics = stored.statistics();

                                        var period = statistics.period();

                                        return eligibilityLookup.isReportable(

                                                        organizationId,

                                                        statistics.measureId(),

                                                        period.year(),

                                                        period.quarter());
                                })

                                .map(OptStatisticsDtoMapper::toDto)

                                .toList();
        }
        // =============================================
        // CONSULTAZIONE RISERVATA AL BANCO
        // =============================================

        @Override
        public List<OptMeasureStatisticsDto> listForBanco(
                        OptStatisticsFilter filter) {

                requireRole(ActorRole.BANCO);

                Objects.requireNonNull(
                                filter,
                                "filter");

                ReportingPeriod period = new ReportingPeriod(
                                filter.year(),
                                filter.quarter());

                return repository.findAll()
                                .stream()

                                .filter(stored -> stored.statistics()
                                                .period()
                                                .equals(period))

                                .filter(stored -> filter.organizationId() == null
                                                || stored.statistics()
                                                                .organizationId()
                                                                .equals(
                                                                                filter.organizationId()))

                                .filter(stored -> filter.measureId() == null
                                                || stored.statistics()
                                                                .measureId()
                                                                .equals(
                                                                                filter.measureId()))

                                .map(OptStatisticsDtoMapper::toDto)

                                .toList();
        }

        // =============================================
        // AUTORIZZAZIONE PER RUOLO
        // =============================================

        private AuthenticatedActor requireRole(
                        ActorRole requiredRole) {

                AuthenticatedActor actor = actorProvider.currentActor();

                if (actor == null
                                || actor.role() != requiredRole) {

                        throw new AccessDeniedException(
                                        "Operazione non consentita");
                }

                return actor;
        }

        // =============================================
        // IDENTIFICAZIONE OPT AUTENTICATA
        // =============================================

        private UUID requireOptOrganization() {

                AuthenticatedActor actor = requireRole(ActorRole.OPT);

                UUID organizationId = actor.organizationId()
                                .orElseThrow(
                                                () -> new AccessDeniedException(
                                                                "Organizzazione non disponibile"));

                if (!organizationLookup.existsById(
                                organizationId)) {

                        throw new AccessDeniedException(
                                        "Organizzazione non disponibile");
                }

                return organizationId;
        }

        // =============================================
        // VALIDAZIONE MISURA
        // =============================================

        private void requireReportableMeasure(

                        UUID organizationId,

                        UUID measureId,

                        ReportingPeriod period

        ) {

                MeasureLookup measureLookup = measureLookups.getIfAvailable();

                if (measureLookup == null) {

                        throw new IllegalStateException(
                                        "Catalogo misure non disponibile");
                }

                if (measureLookup.findById(measureId)
                                .isEmpty()) {

                        throw new IllegalArgumentException(
                                        "Misura non disponibile");
                }

                OptMeasureEligibilityLookup eligibilityLookup = eligibilityLookups.getIfAvailable();

                if (eligibilityLookup == null) {

                        throw new IllegalStateException(
                                        "Verifica delle misure OPT non disponibile");
                }

                if (!eligibilityLookup.isReportable(
                                organizationId,
                                measureId,
                                period.year(),
                                period.quarter())) {

                        throw new AccessDeniedException(
                                        "Misura non rendicontabile dalla OPT");
                }
        }

        // =============================================
        // VALIDAZIONE DEL PERIODO
        // =============================================

        private void validatePeriod(

                        ReportingPeriod period,

                        Instant now

        ) {

                LocalDate today = LocalDate.ofInstant(
                                now,
                                ZoneId.of("Europe/Rome"));

                if (period.startDate().isAfter(today)) {

                        throw new IllegalArgumentException(
                                        "Non e possibile rendicontare un trimestre futuro");
                }
        }

        // =============================================
        // TIMESTAMP
        // =============================================

        private Instant now() {

                return clock.instant()
                                .truncatedTo(ChronoUnit.MICROS);
        }
}
