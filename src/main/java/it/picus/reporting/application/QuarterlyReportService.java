
package it.picus.reporting.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;

import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorSummary;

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
import java.time.LocalTime;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class QuarterlyReportService implements QuarterlyReportUseCases {

        private static final ZoneId REPORTING_ZONE = ZoneId.of("Europe/Rome");

        private final QuarterlyReportRepository repository;

        private final CurrentActorProvider actorProvider;

        private final OperatorDirectory operatorDirectory;

        private final OrganizationLookup organizationLookup;

        private final ObjectProvider<MeasureLookup> measureLookups;

        private final ObjectProvider<MunicipalityLookup> municipalityLookups;

        private final ObjectProvider<CompletedActivityLookup> completedActivityLookups;

        private final QuarterlyReportExporter reportExporter;

        private final Clock clock;

        public QuarterlyReportService(
                        QuarterlyReportRepository repository,
                        CurrentActorProvider actorProvider,
                        OperatorDirectory operatorDirectory,
                        OrganizationLookup organizationLookup,
                        ObjectProvider<MeasureLookup> measureLookups,
                        ObjectProvider<MunicipalityLookup> municipalityLookups,
                        ObjectProvider<CompletedActivityLookup> completedActivityLookups,
                        QuarterlyReportExporter reportExporter,
                        @Qualifier("reportingClock") Clock clock) {

                this.repository = repository;
                this.actorProvider = actorProvider;
                this.operatorDirectory = operatorDirectory;
                this.organizationLookup = organizationLookup;
                this.measureLookups = measureLookups;
                this.municipalityLookups = municipalityLookups;
                this.completedActivityLookups = completedActivityLookups;
                this.reportExporter = reportExporter;
                this.clock = clock;
        }

        // =============================================
        // OPERATORE - CREAZIONE SCHEDA
        // =============================================

        @Override
        @Transactional
        public ReportSummaryDto createDraft(
                        int year,
                        int quarter) {

                UUID operatorId = requireOperator();

                ReportingPeriod period = new ReportingPeriod(year, quarter);

                Optional<StoredQuarterlyReport> existing = repository.findByOperatorAndPeriod(
                                operatorId,
                                period);

                if (existing.isPresent()) {
                        return ReportingDtoMapper.operatorSummary(
                                        existing.get());
                }

                QuarterlyReport draft = QuarterlyReport.createDraft(
                                UUID.randomUUID(),
                                operatorId,
                                period,
                                now());

                return ReportingDtoMapper.operatorSummary(
                                repository.create(draft));
        }

        // =============================================
        // OPERATORE - ELENCO E DETTAGLIO
        // =============================================

        @Override
        public List<ReportSummaryDto> listMine() {

                UUID operatorId = requireOperator();

                return repository.findByOperatorId(operatorId)
                                .stream()
                                .map(ReportingDtoMapper::operatorSummary)
                                .toList();
        }

        @Override
        public ReportDetailDto getMine(UUID reportId) {

                UUID operatorId = requireOperator();

                return ReportingDtoMapper.operatorDetail(
                                requireOwnedReport(reportId, operatorId));
        }

        // =============================================
        // OPERATORE - SALVATAGGIO BOZZA
        // =============================================

        @Override
        @Transactional
        public ReportDetailDto saveDraft(
                        UUID reportId,
                        SaveQuarterlyReportCommand command) {

                UUID operatorId = requireOperator();

                StoredQuarterlyReport stored = requireOwnedReport(reportId, operatorId);

                Objects.requireNonNull(command, "command");

                requireVersion(stored, command.expectedVersion());

                QuarterlyReport report = stored.report();

                requireEditable(report);

                Map<UUID, ReportActivity> existingActivities = new HashMap<>();

                for (ReportActivity activity : report.activities()) {
                        existingActivities.put(
                                        activity.id(),
                                        activity);
                }

                List<ReportActivity> updatedActivities = new ArrayList<>();

                Set<UUID> manualIds = new HashSet<>();

                // Attivita' registrate manualmente

                for (ManualActivityInput input : command.manualActivities()) {

                        ReportActivity existing = null;

                        if (input.id() != null) {

                                existing = existingActivities.get(
                                                input.id());

                                if (existing == null
                                                || existing.origin() != ActivityOrigin.DIRECT) {

                                        throw new IllegalArgumentException(
                                                        "Attivita' manuale non valida");
                                }

                                if (!manualIds.add(input.id())) {

                                        throw new IllegalArgumentException(
                                                        "Attivita' manuale duplicata");
                                }
                        }

                        updatedActivities.add(
                                        createManualActivity(
                                                        report.id(),
                                                        input,
                                                        existing));
                }

                // Aggiornamenti delle attivita' importate

                Map<UUID, ImportedActivityUpdate> importedUpdates = new HashMap<>();

                for (ImportedActivityUpdate update : command.importedActivityUpdates()) {

                        ReportActivity existing = existingActivities.get(
                                        update.activityId());

                        if (existing == null
                                        || existing.origin() != ActivityOrigin.PICUS) {

                                throw new IllegalArgumentException(
                                                "Attivita' importata non valida");
                        }

                        if (importedUpdates.putIfAbsent(
                                        update.activityId(),
                                        update) != null) {

                                throw new IllegalArgumentException(
                                                "Aggiornamento attivita' duplicata");
                        }
                }

                // Le attivita' importate non vengono eliminate
                // semplicemente perche' assenti dal comando

                for (ReportActivity activity : report.activities()) {

                        if (activity.origin() == ActivityOrigin.PICUS) {

                                ImportedActivityUpdate update = importedUpdates.get(activity.id());

                                updatedActivities.add(
                                                update == null
                                                                ? activity
                                                                : updateImportedActivity(
                                                                                activity,
                                                                                update));
                        }
                }

                Instant timestamp = now();

                QuarterlyReport updated = report.saveDraft(
                                updatedActivities,
                                ReportingDtoMapper.toDomain(
                                                command.statistics()),
                                command.note(),
                                today(timestamp),
                                timestamp);

                return ReportingDtoMapper.operatorDetail(
                                repository.save(
                                                updated,
                                                stored.version()));
        }

        // =============================================
        // OPERATORE - IMPORTAZIONE APPUNTAMENTI PICUS
        // =============================================

        @Override
        public List<CompletedActivityDto> listImportableActivities(
                        UUID reportId) {

                UUID operatorId = requireOperator();

                StoredQuarterlyReport stored = requireOwnedReport(reportId, operatorId);

                QuarterlyReport report = stored.report();

                requireEditable(report);

                Set<UUID> existingAppointments = existingAppointmentIds(report);

                return availableCompletedActivities(report, now())
                                .stream()
                                .filter(activity -> !existingAppointments.contains(
                                                activity.appointmentId()))
                                .toList();
        }

        @Override
        @Transactional
        public ImportResultDto importActivities(
                        UUID reportId,
                        ImportActivitiesCommand command) {

                UUID operatorId = requireOperator();

                StoredQuarterlyReport stored = requireOwnedReport(reportId, operatorId);

                Objects.requireNonNull(command, "command");

                requireVersion(stored, command.expectedVersion());

                QuarterlyReport report = stored.report();

                requireEditable(report);

                Instant timestamp = now();

                Set<UUID> existingAppointments = existingAppointmentIds(report);

                List<UUID> imported = new ArrayList<>();

                List<UUID> skipped = new ArrayList<>();

                List<ImportActivityInput> pending = new ArrayList<>();

                for (ImportActivityInput selection : command.activities()) {

                        if (existingAppointments.contains(
                                        selection.appointmentId())) {

                                skipped.add(selection.appointmentId());

                        } else {

                                pending.add(selection);
                        }
                }

                // Nessuna modifica se tutti gli appuntamenti
                // risultano gia' importati.

                if (pending.isEmpty()) {

                        return new ImportResultDto(
                                        ReportingDtoMapper.operatorDetail(stored),
                                        imported,
                                        skipped);
                }

                Map<UUID, CompletedActivityDto> available = new HashMap<>();

                for (CompletedActivityDto activity : availableCompletedActivities(
                                report,
                                timestamp)) {

                        available.put(
                                        activity.appointmentId(),
                                        activity);
                }

                List<ReportActivity> updatedActivities = new ArrayList<>(report.activities());

                for (ImportActivityInput selection : pending) {

                        CompletedActivityDto appointment = available.get(selection.appointmentId());

                        if (appointment == null) {

                                throw new IllegalArgumentException(
                                                "Appuntamento non disponibile per l'importazione");
                        }

                        ReportActivity activity = createImportedActivity(
                                        report.id(),
                                        appointment,
                                        selection);

                        updatedActivities.add(activity);

                        imported.add(appointment.appointmentId());
                }

                QuarterlyReport updated = report.saveDraft(
                                updatedActivities,
                                report.statistics(),
                                report.note(),
                                today(timestamp),
                                timestamp);

                StoredQuarterlyReport saved = repository.save(
                                updated,
                                stored.version());

                return new ImportResultDto(
                                ReportingDtoMapper.operatorDetail(saved),
                                imported,
                                skipped);
        }

        // =============================================
        // OPERATORE - INVIO E REINVIO
        // =============================================

        @Override
        @Transactional
        public ReportDetailDto submit(
                        UUID reportId,
                        long expectedVersion,
                        boolean accuracyConfirmed) {

                UUID operatorId = requireOperator();

                StoredQuarterlyReport stored = requireOwnedReport(reportId, operatorId);

                requireVersion(stored, expectedVersion);

                QuarterlyReport submitted = stored.report().submit(
                                accuracyConfirmed,
                                now());

                return ReportingDtoMapper.operatorDetail(
                                repository.save(
                                                submitted,
                                                expectedVersion));
        }

        // =============================================
        // BANCO - ELENCO RENDICONTAZIONI
        // =============================================

        @Override
        public List<ReportInboxItemDto> listReceived(
                        ReportFilter filter) {

                requireRole(ActorRole.BANCO);

                Objects.requireNonNull(filter, "filter");

                ReportingPeriod period = new ReportingPeriod(
                                filter.year(),
                                filter.quarter());

                Map<UUID, StoredQuarterlyReport> periodReports = new HashMap<>();

                for (StoredQuarterlyReport stored : repository.findAll()) {

                        if (stored.report().period().equals(period)) {

                                periodReports.put(
                                                stored.report().operatorId(),
                                                stored);
                        }
                }

                Map<UUID, OperatorSummary> operators = new HashMap<>();

                // Operatori attivi abilitabili alla rendicontazione

                for (OperatorSummary operator : operatorDirectory.listActive()) {

                        if (operator.active()
                                        && operator.personalAccountEligible()) {

                                operators.put(operator.id(), operator);
                        }
                }

                // Mantiene visibili le schede gia' inviate
                // anche da operatori successivamente disattivati

                for (StoredQuarterlyReport stored : periodReports.values()) {

                        if (stored.report()
                                        .latestSubmittedRevision()
                                        .isPresent()) {

                                UUID operatorId = stored.report().operatorId();

                                operatorDirectory.findById(operatorId)
                                                .ifPresent(operator -> operators.putIfAbsent(
                                                                operatorId,
                                                                operator));
                        }
                }

                List<ReportInboxItemDto> result = new ArrayList<>();

                for (OperatorSummary operator : operators.values()) {

                        if (filter.operatorId() != null
                                        && !filter.operatorId().equals(operator.id())) {

                                continue;
                        }

                        ReportInboxItemDto item = toInboxItem(
                                        operator,
                                        period,
                                        periodReports.get(operator.id()));

                        if (filter.receiptState() != null
                                        && filter.receiptState() != item.receiptState()) {

                                continue;
                        }

                        if (filter.status() != null
                                        && filter.status() != item.reportStatus()) {

                                continue;
                        }

                        result.add(item);
                }

                return result.stream()
                                .sorted(
                                                Comparator
                                                                .comparing((ReportInboxItemDto item) -> item
                                                                                .operatorLastName())
                                                                .thenComparing(item -> item.operatorFirstName())
                                                                .thenComparing(item -> item.operatorId()))
                                .toList();
        }

        // =============================================
        // BANCO - DETTAGLIO REVISIONE INVIATA
        // =============================================

        @Override
        public ReportDetailDto getReceived(UUID reportId) {

                requireRole(ActorRole.BANCO);

                StoredQuarterlyReport stored = requireSubmittedReport(reportId);

                return ReportingDtoMapper.bancoDetail(stored);
        }

        // =============================================
        // OPERATORE / BANCO - STORICO REVISIONI
        // =============================================

        @Override
        public List<ReportRevisionDto> listRevisions(
                        UUID reportId) {

                AuthenticatedActor actor = actorProvider.currentActor();

                StoredQuarterlyReport stored;

                if (actor.role() == ActorRole.OPERATORE) {

                        stored = requireOwnedReport(
                                        reportId,
                                        requireOperator());

                } else if (actor.role() == ActorRole.BANCO) {

                        stored = requireSubmittedReport(reportId);

                } else {

                        throw new AccessDeniedException(
                                        "Accesso allo storico non consentito");
                }

                return stored.report().revisions()
                                .stream()
                                .map(ReportingDtoMapper::toDto)
                                .toList();
        }

        // =============================================
        // BANCO - PRESA IN CARICO
        // =============================================

        @Override
        @Transactional
        public ReportSummaryDto startReview(
                        UUID reportId,
                        long expectedVersion) {

                requireRole(ActorRole.BANCO);

                StoredQuarterlyReport stored = requireSubmittedReport(reportId);

                requireReviewState(stored, ReportStatus.INVIATA);

                requireVersion(stored, expectedVersion);

                QuarterlyReport updated = stored.report().startReview(now());

                return ReportingDtoMapper.bancoSummary(
                                repository.save(
                                                updated,
                                                expectedVersion));
        }

        // =============================================
        // BANCO - RICHIESTA DI CORREZIONE
        // =============================================

        @Override
        @Transactional
        public ReportSummaryDto returnForCorrection(
                        UUID reportId,
                        long expectedVersion,
                        CorrectionReason reason) {

                AuthenticatedActor actor = requireRole(ActorRole.BANCO);

                StoredQuarterlyReport stored = requireSubmittedReport(reportId);

                requireReviewState(stored, ReportStatus.IN_VERIFICA);

                requireVersion(stored, expectedVersion);

                QuarterlyReport updated = stored.report().returnForCorrection(
                                actor.username(),
                                reason,
                                now());

                return ReportingDtoMapper.bancoSummary(
                                repository.save(
                                                updated,
                                                expectedVersion));
        }

        // =============================================
        // BANCO - VERIFICA DEFINITIVA
        // =============================================

        @Override
        @Transactional
        public ReportSummaryDto verify(
                        UUID reportId,
                        long expectedVersion) {

                AuthenticatedActor actor = requireRole(ActorRole.BANCO);

                StoredQuarterlyReport stored = requireSubmittedReport(reportId);

                requireReviewState(stored, ReportStatus.IN_VERIFICA);

                requireVersion(stored, expectedVersion);

                QuarterlyReport verified = stored.report().verify(
                                actor.username(),
                                now());

                return ReportingDtoMapper.bancoSummary(
                                repository.save(
                                                verified,
                                                expectedVersion));
        }

        // =============================================
        // OPERATORE / BANCO - ESPORTAZIONE
        // =============================================

        @Override
        public ExportedReport export(
                        UUID reportId,
                        ReportExportFormat format) {

                AuthenticatedActor actor = actorProvider.currentActor();

                StoredQuarterlyReport stored;

                ReportDetailDto detail;

                Integer revisionNumber;

                if (actor.role() == ActorRole.OPERATORE) {

                        stored = requireOwnedReport(
                                        reportId,
                                        requireOperator());

                        detail = ReportingDtoMapper.operatorDetail(
                                        stored);

                        boolean editable = stored.report().status() == ReportStatus.BOZZA
                                        || stored.report().status() == ReportStatus.DA_CORREGGERE;

                        revisionNumber = editable
                                        ? null
                                        : stored.report()
                                                        .latestSubmittedRevision()
                                                        .orElseThrow()
                                                        .revisionNumber();

                } else if (actor.role() == ActorRole.BANCO) {

                        stored = requireSubmittedReport(reportId);

                        detail = ReportingDtoMapper.bancoDetail(
                                        stored);

                        revisionNumber = stored.report()
                                        .latestSubmittedRevision()
                                        .orElseThrow()
                                        .revisionNumber();

                } else {

                        throw new AccessDeniedException(
                                        "Esportazione non consentita");
                }

                UUID operatorId = stored.report().operatorId();

                String operatorName = operatorDirectory
                                .findById(operatorId)
                                .map(operator -> operator.firstName()
                                                + " "
                                                + operator.lastName())
                                .orElse(operatorId.toString());

                return reportExporter.export(
                                detail,
                                operatorName,
                                revisionNumber,
                                format);
        }

        // =============================================
        // SUPPORTO - AUTORIZZAZIONE E OWNERSHIP
        // =============================================

        private AuthenticatedActor requireRole(
                        ActorRole expectedRole) {

                AuthenticatedActor actor = actorProvider.currentActor();

                if (actor.role() != expectedRole) {

                        throw new AccessDeniedException(
                                        "Ruolo non autorizzato");
                }

                return actor;
        }

        private UUID requireOperator() {

                AuthenticatedActor actor = requireRole(ActorRole.OPERATORE);

                UUID operatorId = actor.operatorId()
                                .orElseThrow(() -> new AccessDeniedException(
                                                "Operatore non identificato"));

                operatorDirectory.findById(operatorId)
                                .filter(operator -> operator != null
                                                && operator.active()
                                                && operator.personalAccountEligible())
                                .orElseThrow(() -> new AccessDeniedException(
                                                "Operatore non abilitato"));

                return operatorId;
        }

        private StoredQuarterlyReport requireOwnedReport(
                        UUID reportId,
                        UUID operatorId) {

                return repository.findById(reportId)
                                .filter(stored -> stored.report()
                                                .operatorId()
                                                .equals(operatorId))
                                .orElseThrow(ReportNotFoundException::new);
        }

        private StoredQuarterlyReport requireSubmittedReport(
                        UUID reportId) {

                return repository.findById(reportId)
                                .filter(stored -> stored.report()
                                                .latestSubmittedRevision()
                                                .isPresent())
                                .orElseThrow(ReportNotFoundException::new);
        }

        private void requireReviewState(
                        StoredQuarterlyReport stored,
                        ReportStatus expectedStatus) {

                if (stored.report().status() != expectedStatus) {

                        throw new IllegalStateException(
                                        "Operazione non consentita nello stato corrente della scheda");
                }
        }

        private void requireVersion(
                        StoredQuarterlyReport stored,
                        long expectedVersion) {

                if (expectedVersion < 0) {

                        throw new IllegalArgumentException(
                                        "Versione non valida");
                }

                if (stored.version() != expectedVersion) {

                        throw new OptimisticLockingFailureException(
                                        "La scheda e' stata modificata. Ricaricare i dati.");
                }
        }

        private void requireEditable(
                        QuarterlyReport report) {

                if (report.status() != ReportStatus.BOZZA
                                && report.status() != ReportStatus.DA_CORREGGERE) {

                        throw new IllegalStateException(
                                        "La scheda non e' modificabile");
                }
        }

        // =============================================
        // SUPPORTO - ATTIVITA' MANUALI
        // =============================================

        private ReportActivity createManualActivity(
                        UUID reportId,
                        ManualActivityInput input,
                        ReportActivity existing) {

                UUID activityId = existing == null
                                ? UUID.randomUUID()
                                : existing.id();

                UUID measureId = Objects.requireNonNull(
                                input.measureId(),
                                "measureId");

                String measureDescription;

                if (existing != null
                                && existing.measureId().equals(measureId)) {

                        measureDescription = existing.measureDescription();

                } else {

                        measureDescription = requireMeasure(measureId).description();
                }

                String municipality = resolveMunicipality(
                                input.municipality(),
                                existing);

                UUID organizationId = input.organizationId();

                if (organizationId != null
                                && !organizationLookup.existsById(
                                                organizationId)) {

                        throw new IllegalArgumentException(
                                        "Organizzazione non valida");
                }

                return new ReportActivity(
                                activityId,
                                reportId,
                                input.date(),
                                Objects.requireNonNull(input.startTime())
                                                .truncatedTo(ChronoUnit.SECONDS),
                                Objects.requireNonNull(input.endTime())
                                                .truncatedTo(ChronoUnit.SECONDS),
                                measureId,
                                measureDescription,
                                municipality,
                                input.mode(),
                                ActivityOrigin.DIRECT,
                                organizationId,
                                null,
                                null,
                                input.beneficiariesCount(),
                                input.beneficiaryType());
        }

        private MeasureSummaryDto requireMeasure(UUID measureId) {

                MeasureLookup lookup = measureLookups.getIfAvailable();

                if (lookup == null) {

                        throw new IllegalStateException(
                                        "Catalogo delle misure non disponibile");
                }

                return lookup.findById(measureId)
                                .filter(measure -> measure != null
                                                && measure.id().equals(measureId)
                                                && measure.active())
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Misura inesistente o non attiva"));
        }

        private String resolveMunicipality(
                        String municipality,
                        ReportActivity existing) {

                if (municipality == null || municipality.isBlank()) {

                        return null;
                }

                if (existing != null
                                && existing.municipality() != null
                                && existing.municipality()
                                                .equals(municipality.strip())) {

                        return existing.municipality();
                }

                MunicipalityLookup lookup = municipalityLookups.getIfAvailable();

                if (lookup == null) {

                        throw new IllegalStateException(
                                        "Elenco dei comuni non disponibile");
                }

                return lookup.findCanonicalName(municipality)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Comune non riconosciuto"));
        }

        // =============================================
        // SUPPORTO - ATTIVITA' IMPORTATE
        // =============================================

        private ReportActivity updateImportedActivity(

                ReportActivity existing,

                ImportedActivityUpdate update

        ) {

            LocalTime endTime = existing.endTime();

            // Un orario nullo nel comando indica
            // che non e' richiesta alcuna modifica.

            if (update.endTime() != null) {

                LocalTime requestedEndTime =
                        update.endTime()
                                .truncatedTo(ChronoUnit.SECONDS);

                if (!requestedEndTime.isAfter(
                        existing.startTime())) {

                    throw new IllegalArgumentException(
                            "L'orario finale deve essere successivo a quello iniziale"
                    );
                }

                // Protezione degli orari gia' acquisiti.

                if (endTime != null
                        && !endTime.equals(requestedEndTime)) {

                    throw new IllegalArgumentException(
                            "Non e' consentito modificare un orario finale gia' registrato"
                    );
                }

                endTime = requestedEndTime;
            }

            return new ReportActivity(

                    existing.id(),

                    existing.reportId(),

                    existing.date(),

                    existing.startTime(),

                    endTime,

                    existing.measureId(),

                    existing.measureDescription(),

                    existing.municipality(),

                    existing.mode(),

                    existing.origin(),

                    existing.organizationId(),

                    existing.requestId(),

                    existing.appointmentId(),

                    update.beneficiariesCount(),

                    update.beneficiaryType()
            );
        }
        // =============================================
        // SUPPORTO - DASHBOARD BANCO
        // =============================================

        private ReportInboxItemDto toInboxItem(
                        OperatorSummary operator,
                        ReportingPeriod period,
                        StoredQuarterlyReport stored) {

                if (stored == null) {

                        return new ReportInboxItemDto(
                                        operator.id(),
                                        operator.firstName(),
                                        operator.lastName(),
                                        period.year(),
                                        period.quarter(),
                                        ReportInboxItemDto.ReceiptState.MISSING,
                                        null,
                                        null,
                                        null,
                                        null);
                }

                QuarterlyReport report = stored.report();

                Optional<ReportRevision> revision = report.latestSubmittedRevision();

                if (revision.isEmpty()) {

                        return new ReportInboxItemDto(
                                        operator.id(),
                                        operator.firstName(),
                                        operator.lastName(),
                                        period.year(),
                                        period.quarter(),
                                        ReportInboxItemDto.ReceiptState.NOT_SUBMITTED,
                                        report.id(),
                                        ReportStatus.BOZZA,
                                        null,
                                        null);
                }

                Long visibleVersion = report.status() == ReportStatus.DA_CORREGGERE
                                ? null
                                : stored.version();

                return new ReportInboxItemDto(
                                operator.id(),
                                operator.firstName(),
                                operator.lastName(),
                                period.year(),
                                period.quarter(),
                                ReportInboxItemDto.ReceiptState.RECEIVED,
                                report.id(),
                                report.status(),
                                revision.get().submittedAt(),
                                visibleVersion);
        }

        // =============================================
        // SUPPORTO - IMPORTAZIONE APPUNTAMENTI PICUS
        // =============================================

        private Set<UUID> existingAppointmentIds(
                        QuarterlyReport report) {

                Set<UUID> result = new HashSet<>();

                for (ReportActivity activity : report.activities()) {

                        if (activity.appointmentId() != null) {

                                result.add(activity.appointmentId());
                        }
                }

                return result;
        }

        private List<CompletedActivityDto> availableCompletedActivities(
                        QuarterlyReport report,
                        Instant timestamp) {

                LocalDate from = report.period().startDate();

                LocalDate to = report.period().endDate();

                LocalDate currentDate = today(timestamp);

                if (currentDate.isBefore(from)) {

                        return List.of();
                }

                if (currentDate.isBefore(to)) {

                        to = currentDate;
                }

                CompletedActivityLookup lookup = completedActivityLookups.getIfAvailable();

                if (lookup == null) {

                        throw new IllegalStateException(
                                        "Servizio appuntamenti non disponibile");
                }

                List<CompletedActivityDto> completed = lookup.listForOperator(
                                report.operatorId(),
                                from,
                                to);

                List<CompletedActivityDto> result = new ArrayList<>();

                Set<UUID> seen = new HashSet<>();

                for (CompletedActivityDto activity : completed) {

                        if (!report.period().contains(activity.date())
                                        || activity.date().isAfter(currentDate)) {

                                continue;
                        }

                        if (!seen.add(activity.appointmentId())) {

                                throw new IllegalStateException(
                                                "Il servizio appuntamenti ha restituito duplicati");
                        }

                        result.add(activity);
                }

                return result.stream()
                                .sorted(
                                                Comparator
                                                                .comparing((CompletedActivityDto activity) -> activity
                                                                                .date())
                                                                .thenComparing(activity -> activity.startTime())
                                                                .thenComparing(activity -> activity.appointmentId()))
                                .toList();
        }

        private ReportActivity createImportedActivity(

                        UUID reportId,

                        CompletedActivityDto appointment,

                        ImportActivityInput selection

        ) {

                // L'orario finale puo' essere assente in bozza.
                // Gli altri requisiti di importazione restano obbligatori.

                if (!appointment.isImportableInDraft()) {

                        throw new IllegalArgumentException(
                                        "L'appuntamento contiene informazioni non valide per l'importazione");
                }

                String municipality = resolveMunicipality(
                                appointment.municipality().orElse(null),
                                null);

                UUID organizationId = appointment.requestingOptId().orElse(null);

                if (organizationId != null
                                && !organizationLookup.existsById(
                                                organizationId)) {

                        throw new IllegalArgumentException(
                                        "Organizzazione dell'appuntamento non valida");
                }

                return new ReportActivity(

                                UUID.randomUUID(),

                                reportId,

                                appointment.date(),

                                appointment.startTime()
                                                .truncatedTo(ChronoUnit.SECONDS),

                                appointment.endTime()
                                                .map(end -> end.truncatedTo(
                                                                ChronoUnit.SECONDS))
                                                .orElse(null),

                                appointment.measureId(),

                                appointment.measureDescription(),

                                municipality,

                                appointment.mode(),

                                ActivityOrigin.PICUS,

                                organizationId,

                                appointment.requestId(),

                                appointment.appointmentId(),

                                selection.beneficiariesCount(),

                                selection.beneficiaryType());
        }
        // =============================================
        // SUPPORTO - DATE E TIMESTAMP
        // =============================================

        private Instant now() {

                return clock.instant()
                                .truncatedTo(ChronoUnit.MICROS);
        }

        private LocalDate today(Instant timestamp) {

                return LocalDate.ofInstant(
                                timestamp,
                                REPORTING_ZONE);
        }
}
