
package it.picus.reporting.application;

import it.picus.identity.api.*;
import it.picus.operators.api.*;
import it.picus.organizations.api.OrganizationLookup;

import it.picus.reporting.api.*;
import it.picus.reporting.domain.*;

import it.picus.reporting.infrastructure.persistence.JpaQuarterlyReportRepositoryAdapter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import it.picus.reporting.infrastructure.export.DefaultQuarterlyReportExporter;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest
@Import({
                QuarterlyReportService.class,
                JpaQuarterlyReportRepositoryAdapter.class,
                ReportingClockConfiguration.class,
                DefaultQuarterlyReportExporter.class
})

class QuarterlyReportServiceTest {

        @Autowired
        private QuarterlyReportUseCases service;

        @Autowired
        private QuarterlyReportRepository repository;

        @MockitoBean
        private CurrentActorProvider actorProvider;

        @MockitoBean
        private OperatorDirectory operatorDirectory;

        @MockitoBean
        private OrganizationLookup organizationLookup;

        @MockitoBean
        private MeasureLookup measureLookup;

        @MockitoBean
        private MunicipalityLookup municipalityLookup;

        @MockitoBean
        private CompletedActivityLookup completedActivityLookup;

        @MockitoBean(name = "reportingClock")
        private Clock clock;

        private final UUID firstOperatorId = UUID.randomUUID();

        private final UUID secondOperatorId = UUID.randomUUID();

        private final UUID measureId = UUID.randomUUID();

        private final Instant now = Instant.parse("2026-11-27T10:00:00Z");

        private OperatorSummary firstOperator;

        private OperatorSummary secondOperator;

        @BeforeEach
        void setUp() {

                firstOperator = new OperatorSummary(
                                firstOperatorId,
                                "Operatore",
                                "Uno",
                                OperatorType.INTERNO_BANCO,
                                null,
                                null,
                                true,
                                Optional.empty(),
                                true);

                secondOperator = new OperatorSummary(
                                secondOperatorId,
                                "Operatore",
                                "Due",
                                OperatorType.ESTERNO_BANCO,
                                null,
                                null,
                                true,
                                Optional.empty(),
                                true);

                when(clock.instant()).thenReturn(now);

                when(operatorDirectory.findById(firstOperatorId))
                                .thenReturn(Optional.of(firstOperator));

                when(operatorDirectory.findById(secondOperatorId))
                                .thenReturn(Optional.of(secondOperator));

                when(operatorDirectory.listActive())
                                .thenReturn(List.of(
                                                firstOperator,
                                                secondOperator));

                when(measureLookup.findById(measureId))
                                .thenReturn(Optional.of(
                                                new MeasureSummaryDto(
                                                                measureId,
                                                                "Misura dimostrativa",
                                                                true)));

                when(municipalityLookup.findCanonicalName("napoli"))
                                .thenReturn(Optional.of("Napoli"));

                loginOperator(firstOperatorId);
        }

        // TEST 1 - Creazione e unicita'

        @Test
        void createsOnlyOneDraftPerOperatorAndPeriod() {

                ReportSummaryDto first = service.createDraft(2026, 4);

                ReportSummaryDto second = service.createDraft(2026, 4);

                assertEquals(first.id(), second.id());

                assertEquals(
                                firstOperatorId,
                                first.operatorId());

                assertEquals(
                                ReportStatus.BOZZA,
                                first.status());

                assertEquals(1, service.listMine().size());

                loginOperator(secondOperatorId);

                assertTrue(service.listMine().isEmpty());

                ReportSummaryDto other = service.createDraft(2026, 4);

                assertNotEquals(first.id(), other.id());

                assertEquals(
                                secondOperatorId,
                                other.operatorId());
        }

        // TEST 2 - Ownership

        @Test
        void rejectsAccessToAnotherOperatorsReport() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                loginOperator(secondOperatorId);

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.getMine(draft.id()));

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                emptyCommand(draft.version(), 5)));

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.submit(
                                                draft.id(),
                                                draft.version(),
                                                true));

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.listRevisions(draft.id()));
        }

        // TEST 3 - Separazione dei ruoli

        @Test
        void rejectsUnauthorizedRoles() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.getReceived(draft.id()));

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.verify(
                                                draft.id(),
                                                draft.version()));

                loginBanco();

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.createDraft(2026, 4));

                assertThrows(
                                AccessDeniedException.class,
                                service::listMine);

                loginOpt();

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.createDraft(2026, 4));

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.listReceived(filter()));

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.listRevisions(draft.id()));
        }

        // TEST 4 - Operatore disattivato

        @Test
        void rejectsInactiveOperator() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                OperatorSummary inactive = new OperatorSummary(
                                firstOperatorId,
                                "Operatore",
                                "Uno",
                                OperatorType.INTERNO_BANCO,
                                null,
                                null,
                                false,
                                Optional.empty(),
                                true);

                when(operatorDirectory.findById(firstOperatorId))
                                .thenReturn(Optional.of(inactive));

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.getMine(draft.id()));

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.submit(
                                                draft.id(),
                                                draft.version(),
                                                true));
        }

        // TEST 5 - Salvataggio delle attivita' manuali

        @Test
        void savesManualActivityUsingTrustedReferenceData() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                ManualActivityInput input = manualInput(null, measureId, "napoli");

                ReportDetailDto saved = service.saveDraft(
                                draft.id(),
                                new SaveQuarterlyReportCommand(
                                                draft.version(),
                                                List.of(input),
                                                List.of(),
                                                statistics(5),
                                                null));

                assertEquals(
                                1,
                                saved.summary().activityCount());

                assertEquals(
                                5400L,
                                saved.summary().totalDurationSeconds());

                assertEquals(
                                5L,
                                saved.summary().totalParticipations());

                assertEquals(
                                5,
                                saved.summary().totalDistinctBeneficiaries());

                ReportActivityDto activity = saved.activities().getFirst();

                assertNotNull(activity.id());

                assertEquals("Napoli", activity.municipality());

                assertEquals(
                                "Misura dimostrativa",
                                activity.measureDescription());

                assertEquals(
                                ActivityOrigin.DIRECT,
                                activity.origin());

                assertNull(activity.requestId());
                assertNull(activity.appointmentId());

                assertTrue(
                                saved.summary().version() > draft.version());
        }

        // TEST 6 - Riferimenti non validi

        @Test
        void rejectsUnknownMeasureMunicipalityAndActivityId() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                command(
                                                                draft.version(),
                                                                manualInput(
                                                                                null,
                                                                                UUID.randomUUID(),
                                                                                "napoli"))));

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                command(
                                                                draft.version(),
                                                                manualInput(
                                                                                null,
                                                                                measureId,
                                                                                "Comune non riconosciuto"))));

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                command(
                                                                draft.version(),
                                                                manualInput(
                                                                                UUID.randomUUID(),
                                                                                measureId,
                                                                                "napoli"))));
        }

        // TEST 7 - Protezione delle bozze e dashboard

        @Test
        void bancoDistinguishesMissingAndUnsubmittedReports() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                loginBanco();

                List<ReportInboxItemDto> inbox = service.listReceived(filter());

                assertEquals(2, inbox.size());

                ReportInboxItemDto first = findInboxItem(inbox, firstOperatorId);

                ReportInboxItemDto second = findInboxItem(inbox, secondOperatorId);

                assertEquals(
                                ReportInboxItemDto.ReceiptState.NOT_SUBMITTED,
                                first.receiptState());

                assertEquals(
                                ReportInboxItemDto.ReceiptState.MISSING,
                                second.receiptState());

                assertNull(first.version());
                assertNull(first.lastSubmittedAt());
                assertNull(second.reportId());

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.getReceived(draft.id()));

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.listRevisions(draft.id()));
        }

        // TEST 8 - Workflow e protezione delle correzioni

        @Test
        void protectsUnsubmittedCorrectionsAndPreservesHistory() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                ReportDetailDto saved = service.saveDraft(
                                draft.id(),
                                emptyCommand(draft.version(), 10));

                ReportDetailDto submitted = service.submit(
                                draft.id(),
                                saved.summary().version(),
                                true);

                loginBanco();

                ReportSummaryDto reviewing = service.startReview(
                                draft.id(),
                                submitted.summary().version());

                when(clock.instant())
                                .thenReturn(now.plusSeconds(60));

                ReportSummaryDto returned = service.returnForCorrection(
                                draft.id(),
                                reviewing.version(),
                                CorrectionReason.STATISTICHE_INCOERENTI);

                assertEquals(
                                ReportStatus.DA_CORREGGERE,
                                returned.status());

                assertNull(returned.version());

                loginOperator(firstOperatorId);

                ReportDetailDto current = service.getMine(draft.id());

                when(clock.instant())
                                .thenReturn(now.plusSeconds(120));

                ReportDetailDto corrected = service.saveDraft(
                                draft.id(),
                                emptyCommand(
                                                current.summary().version(),
                                                20));

                assertEquals(
                                20,
                                corrected.statistics()
                                                .totalDistinctBeneficiaries());

                loginBanco();

                ReportDetailDto visible = service.getReceived(draft.id());

                assertEquals(
                                10,
                                visible.statistics()
                                                .totalDistinctBeneficiaries());

                assertNull(visible.summary().version());

                assertEquals(
                                now.plusSeconds(60),
                                visible.summary().updatedAt());

                assertEquals(
                                1,
                                service.listRevisions(draft.id()).size());

                loginOperator(firstOperatorId);

                ReportDetailDto resubmitted = service.submit(
                                draft.id(),
                                corrected.summary().version(),
                                true);

                loginBanco();

                ReportSummaryDto secondReview = service.startReview(
                                draft.id(),
                                resubmitted.summary().version());

                ReportSummaryDto verified = service.verify(
                                draft.id(),
                                secondReview.version());

                assertEquals(
                                ReportStatus.VERIFICATA,
                                verified.status());

                List<ReportRevisionDto> revisions = service.listRevisions(draft.id());

                assertEquals(2, revisions.size());

                assertEquals(
                                10,
                                revisions.getFirst()
                                                .statistics()
                                                .totalDistinctBeneficiaries());

                assertEquals(
                                20,
                                revisions.getLast()
                                                .statistics()
                                                .totalDistinctBeneficiaries());

                assertEquals(
                                "banco",
                                service.getReceived(draft.id())
                                                .reviews()
                                                .getLast()
                                                .reviewerUsername());

                loginOperator(firstOperatorId);

                ReportDetailDto finalReport = service.getMine(draft.id());

                assertThrows(
                                IllegalStateException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                emptyCommand(
                                                                finalReport.summary().version(),
                                                                30)));
        }

        // TEST 9 - Versione obsoleta

        @Test
        void rejectsStaleExpectedVersion() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                service.saveDraft(
                                draft.id(),
                                emptyCommand(draft.version(), 10));

                assertThrows(
                                OptimisticLockingFailureException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                emptyCommand(draft.version(), 20)));
        }

        // TEST 10 - Protezione attivita' importate

        @Test
        void preservesImportedActivitiesAndTheirReferences() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                StoredQuarterlyReport stored = repository.findById(draft.id())
                                .orElseThrow();

                UUID appointmentId = UUID.randomUUID();

                UUID requestId = UUID.randomUUID();

                ReportActivity imported = new ReportActivity(
                                UUID.randomUUID(),
                                draft.id(),
                                LocalDate.of(2026, 11, 10),
                                LocalTime.of(9, 0),
                                LocalTime.of(10, 0),
                                measureId,
                                "Misura dimostrativa",
                                "Napoli",
                                ActivityMode.IN_PERSON,
                                ActivityOrigin.PICUS,
                                null,
                                requestId,
                                appointmentId,
                                2,
                                BeneficiaryType.INDIVIDUAL);

                StoredQuarterlyReport prepared = repository.save(
                                stored.report().saveDraft(
                                                List.of(imported),
                                                BeneficiaryStatistics.empty(),
                                                LocalDate.of(2026, 11, 27),
                                                now),
                                stored.version());

                ReportDetailDto unchanged = service.saveDraft(
                                draft.id(),
                                emptyCommand(prepared.version(), 5));

                assertEquals(1, unchanged.activities().size());

                ReportDetailDto updated = service.saveDraft(
                                draft.id(),
                                new SaveQuarterlyReportCommand(
                                                unchanged.summary().version(),
                                                List.of(),
                                                List.of(
                                                                new ImportedActivityUpdate(
                                                                                imported.id(),
                                                                                5,
                                                                                BeneficiaryType.FAMILY)),
                                                statistics(5),
                                                null));

                ReportActivityDto activity = updated.activities().getFirst();

                assertEquals(5, activity.beneficiariesCount());

                assertEquals(
                                BeneficiaryType.FAMILY,
                                activity.beneficiaryType());

                assertEquals(
                                appointmentId,
                                activity.appointmentId());

                assertEquals(
                                requestId,
                                activity.requestId());

                assertEquals(
                                ActivityOrigin.PICUS,
                                activity.origin());

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveDraft(
                                                draft.id(),
                                                command(
                                                                updated.summary().version(),
                                                                manualInput(
                                                                                imported.id(),
                                                                                measureId,
                                                                                "napoli"))));
        }

        // TEST 11 - Storico operatori non piu' attivi

        @Test
        void bancoRetainsReportsOfDeactivatedOperators() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                service.submit(
                                draft.id(),
                                draft.version(),
                                true);

                OperatorSummary inactive = new OperatorSummary(
                                firstOperatorId,
                                "Operatore",
                                "Uno",
                                OperatorType.INTERNO_BANCO,
                                null,
                                null,
                                false,
                                Optional.empty(),
                                true);

                when(operatorDirectory.listActive())
                                .thenReturn(List.of(secondOperator));

                when(operatorDirectory.findById(firstOperatorId))
                                .thenReturn(Optional.of(inactive));

                loginBanco();

                List<ReportInboxItemDto> received = service.listReceived(
                                new ReportFilter(
                                                2026,
                                                4,
                                                null,
                                                ReportInboxItemDto.ReceiptState.RECEIVED,
                                                null));

                assertEquals(1, received.size());

                assertEquals(
                                firstOperatorId,
                                received.getFirst().operatorId());
        }

        // TEST 12 - Conferma accuratezza obbligatoria

        @Test
        void rejectsSubmissionWithoutAccuracyConfirmation() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.submit(
                                                draft.id(),
                                                draft.version(),
                                                false));

                assertEquals(
                                ReportStatus.BOZZA,
                                service.getMine(draft.id())
                                                .summary()
                                                .status());
        }

        // TEST 13 - Appuntamenti dell'operatore e del trimestre

        @Test
        void listsOnlyAvailableAppointmentsWithinPeriod() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                CompletedActivityDto valid = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 11, 10),
                                Optional.of(LocalTime.of(10, 0)));

                CompletedActivityDto outsidePeriod = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 9, 15),
                                Optional.of(LocalTime.of(10, 0)));

                CompletedActivityDto future = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 12, 10),
                                Optional.of(LocalTime.of(10, 0)));

                mockCompletedActivities(
                                List.of(future, outsidePeriod, valid));

                List<CompletedActivityDto> available = service.listImportableActivities(draft.id());

                assertEquals(List.of(valid), available);

                verify(completedActivityLookup).listForOperator(
                                firstOperatorId,
                                LocalDate.of(2026, 10, 1),
                                LocalDate.of(2026, 11, 27));
        }

        // TEST 14 - Importazione e persistenza

        @Test
        void importsAppointmentPreservingOriginalReferences() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                ReportDetailDto prepared = service.saveDraft(
                                draft.id(),
                                emptyCommand(draft.version(), 8));

                CompletedActivityDto appointment = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 11, 10),
                                Optional.of(LocalTime.of(10, 0)));

                mockCompletedActivities(List.of(appointment));

                ImportResultDto result = service.importActivities(
                                draft.id(),
                                importCommand(
                                                prepared.summary().version(),
                                                appointment.appointmentId()));

                assertEquals(
                                List.of(appointment.appointmentId()),
                                result.importedAppointmentIds());

                assertTrue(
                                result.skippedAppointmentIds().isEmpty());

                ReportDetailDto loaded = service.getMine(draft.id());

                assertEquals(1, loaded.activities().size());

                ReportActivityDto activity = loaded.activities().getFirst();

                assertEquals(
                                appointment.appointmentId(),
                                activity.appointmentId());

                assertEquals(
                                appointment.requestId(),
                                activity.requestId());

                assertEquals(
                                appointment.measureId(),
                                activity.measureId());

                assertEquals(ActivityOrigin.PICUS, activity.origin());

                assertEquals("Napoli", activity.municipality());

                assertEquals(5, activity.beneficiariesCount());

                assertEquals(
                                BeneficiaryType.FAMILY,
                                activity.beneficiaryType());

                assertEquals(
                                3600L,
                                loaded.summary().totalDurationSeconds());

                // I beneficiari distinti dichiarati restano invariati.

                assertEquals(
                                8,
                                loaded.statistics().totalDistinctBeneficiaries());

                assertTrue(
                                loaded.summary().version() > prepared.summary().version());

                assertTrue(
                                service.listImportableActivities(draft.id())
                                                .isEmpty());
        }

        // TEST 15 - Importazione idempotente

        @Test
        void skipsAppointmentsAlreadyImportedWithoutChangingVersion() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                CompletedActivityDto appointment = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 11, 10),
                                Optional.of(LocalTime.of(10, 0)));

                mockCompletedActivities(List.of(appointment));

                ImportResultDto first = service.importActivities(
                                draft.id(),
                                importCommand(
                                                draft.version(),
                                                appointment.appointmentId()));

                long currentVersion = first.report().summary().version();

                ImportResultDto second = service.importActivities(
                                draft.id(),
                                importCommand(
                                                currentVersion,
                                                appointment.appointmentId()));

                assertTrue(
                                second.importedAppointmentIds().isEmpty());

                assertEquals(
                                List.of(appointment.appointmentId()),
                                second.skippedAppointmentIds());

                assertEquals(
                                1,
                                second.report().activities().size());

                assertEquals(
                                currentVersion,
                                second.report().summary().version().longValue());

                assertEquals(
                                first.report().activities().getFirst().id(),
                                second.report().activities().getFirst().id());
        }

        // TEST 16 - Importazione atomica e appuntamenti non disponibili

        @Test
        void rejectsEntireImportIfAnAppointmentIsUnavailable() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                CompletedActivityDto valid = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 11, 10),
                                Optional.of(LocalTime.of(10, 0)));

                mockCompletedActivities(List.of(valid));

                var command = new ImportActivitiesCommand(

                                draft.version(),

                                List.of(

                                                new ImportActivityInput(
                                                                valid.appointmentId(),
                                                                5,
                                                                BeneficiaryType.FAMILY),

                                                new ImportActivityInput(
                                                                UUID.randomUUID(),
                                                                2,
                                                                BeneficiaryType.INDIVIDUAL)));

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.importActivities(
                                                draft.id(),
                                                command));

                ReportDetailDto unchanged = service.getMine(draft.id());

                assertTrue(unchanged.activities().isEmpty());

                assertEquals(
                                draft.version(),
                                unchanged.summary().version());
        }

        // TEST 17 - Appuntamenti incompleti

        @Test
        void rejectsIncompleteAppointmentWithoutInventingEndTime() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                CompletedActivityDto incomplete = completedAppointment(
                                UUID.randomUUID(),
                                LocalDate.of(2026, 11, 10),
                                Optional.empty());

                mockCompletedActivities(List.of(incomplete));

                List<CompletedActivityDto> available = service.listImportableActivities(draft.id());

                assertEquals(1, available.size());

                assertFalse(
                                available.getFirst().hasRequiredDetails());

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.importActivities(
                                                draft.id(),
                                                importCommand(
                                                                draft.version(),
                                                                incomplete.appointmentId())));

                assertTrue(
                                service.getMine(draft.id())
                                                .activities()
                                                .isEmpty());
        }

        // TEST 18 - Ownership e ruoli

        @Test
        void rejectsImportForForeignReportsAndUnauthorizedRoles() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                UUID appointmentId = UUID.randomUUID();

                loginOperator(secondOperatorId);

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.listImportableActivities(
                                                draft.id()));

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.importActivities(
                                                draft.id(),
                                                importCommand(
                                                                draft.version(),
                                                                appointmentId)));

                loginBanco();

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.listImportableActivities(
                                                draft.id()));

                loginOpt();

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.importActivities(
                                                draft.id(),
                                                importCommand(
                                                                draft.version(),
                                                                appointmentId)));

                verifyNoInteractions(completedActivityLookup);
        }

        // TEST 19 - Versione obsoleta e scheda non modificabile

        @Test
        void rejectsStaleImportAndImportAfterSubmission() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                ReportDetailDto saved = service.saveDraft(
                                draft.id(),
                                emptyCommand(draft.version(), 5));

                UUID appointmentId = UUID.randomUUID();

                assertThrows(
                                OptimisticLockingFailureException.class,
                                () -> service.importActivities(
                                                draft.id(),
                                                importCommand(
                                                                draft.version(),
                                                                appointmentId)));

                ReportDetailDto submitted = service.submit(
                                draft.id(),
                                saved.summary().version(),
                                true);

                assertThrows(
                                IllegalStateException.class,
                                () -> service.importActivities(
                                                draft.id(),
                                                importCommand(
                                                                submitted.summary().version(),
                                                                appointmentId)));

                assertThrows(
                                IllegalStateException.class,
                                () -> service.listImportableActivities(
                                                draft.id()));

                verifyNoInteractions(completedActivityLookup);
        }

        // TEST 20 - Comando con appuntamenti duplicati

        @Test
        void rejectsDuplicateAppointmentsInImportCommand() {

                UUID appointmentId = UUID.randomUUID();

                var input = new ImportActivityInput(
                                appointmentId,
                                5,
                                BeneficiaryType.FAMILY);

                assertThrows(
                                IllegalArgumentException.class,
                                () -> new ImportActivitiesCommand(
                                                0,
                                                List.of(input, input)));
        }

        // TEST 21 - Generazione PDF

        @Test
        void exportsValidPdfForOwner() throws IOException {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                service.saveDraft(
                                draft.id(),
                                emptyCommand(draft.version(), 10));

                ExportedReport exported = service.export(
                                draft.id(),
                                ReportExportFormat.PDF);

                assertEquals(
                                "application/pdf",
                                exported.contentType());

                assertTrue(
                                exported.filename().endsWith("-bozza.pdf"));

                try (var document = Loader.loadPDF(exported.content())) {

                        assertTrue(
                                        document.getNumberOfPages() >= 1);

                        String text = new PDFTextStripper()
                                        .getText(document);

                        assertTrue(
                                        text.contains("PICUS - Rendicontazione trimestrale"));

                        assertTrue(
                                        text.contains("Beneficiari distinti: 10"));

                        assertTrue(
                                        text.contains("BOZZA NON INVIATA"));
                }
        }

        // TEST 22 - CSV e protezione dalle formule

        @Test
        void exportsCsvWithEscapingAndFormulaProtection() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                when(measureLookup.findById(measureId))
                                .thenReturn(Optional.of(
                                                new MeasureSummaryDto(
                                                                measureId,
                                                                "=1+1;\"test\"",
                                                                true)));

                service.saveDraft(
                                draft.id(),
                                command(
                                                draft.version(),
                                                manualInput(
                                                                null,
                                                                measureId,
                                                                "napoli")));

                ExportedReport exported = service.export(
                                draft.id(),
                                ReportExportFormat.CSV);

                String csv = new String(
                                exported.content(),
                                StandardCharsets.UTF_8);

                assertEquals(
                                "text/csv;charset=UTF-8",
                                exported.contentType());

                assertTrue(exported.filename().endsWith(".csv"));

                assertTrue(
                                csv.startsWith(
                                                "\uFEFFsezione;riferimento;campo;valore"));

                assertTrue(
                                csv.contains(
                                                "\"Misura\";\"'=1+1;\"\"test\"\"\""));

                assertTrue(
                                csv.contains(
                                                "\"Beneficiari distinti\";\"5\""));
        }

        // TEST 23 - Esportazioni non autorizzate

        @Test
        void rejectsExportForForeignOperatorsAndOpt() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                loginOperator(secondOperatorId);

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.export(
                                                draft.id(),
                                                ReportExportFormat.PDF));

                assertThrows(
                                ReportNotFoundException.class,
                                () -> service.export(
                                                draft.id(),
                                                ReportExportFormat.CSV));

                loginOpt();

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.export(
                                                draft.id(),
                                                ReportExportFormat.PDF));
        }

        // TEST 24 - Banco non puo' esportare bozze

        @Test
        void bancoCannotExportUnsubmittedDraft() {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                loginBanco();

                for (ReportExportFormat format : ReportExportFormat.values()) {

                        assertThrows(
                                        ReportNotFoundException.class,
                                        () -> service.export(
                                                        draft.id(),
                                                        format));
                }
        }

        // TEST 25 - Protezione delle correzioni

        @Test
        void bancoExportsOnlySubmittedSnapshot()
                        throws IOException {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                ReportDetailDto saved = service.saveDraft(
                                draft.id(),
                                emptyCommand(draft.version(), 10));

                ReportDetailDto submitted = service.submit(
                                draft.id(),
                                saved.summary().version(),
                                true);

                loginBanco();

                ReportSummaryDto reviewing = service.startReview(
                                draft.id(),
                                submitted.summary().version());

                service.returnForCorrection(
                                draft.id(),
                                reviewing.version(),
                                CorrectionReason.STATISTICHE_INCOERENTI);

                loginOperator(firstOperatorId);

                ReportDetailDto current = service.getMine(draft.id());

                service.saveDraft(
                                draft.id(),
                                emptyCommand(
                                                current.summary().version(),
                                                999));

                loginBanco();

                ExportedReport csv = service.export(
                                draft.id(),
                                ReportExportFormat.CSV);

                String csvText = new String(
                                csv.content(),
                                StandardCharsets.UTF_8);

                assertTrue(
                                csv.filename().endsWith("-rev-1.csv"));

                assertTrue(
                                csvText.contains(
                                                "\"Beneficiari distinti\";\"10\""));

                assertFalse(
                                csvText.contains(
                                                "\"Beneficiari distinti\";\"999\""));

                ExportedReport pdf = service.export(
                                draft.id(),
                                ReportExportFormat.PDF);

                assertTrue(
                                pdf.filename().endsWith("-rev-1.pdf"));

                try (var document = Loader.loadPDF(pdf.content())) {

                        String text = new PDFTextStripper()
                                        .getText(document);

                        assertTrue(
                                        text.contains("REVISIONE INVIATA 1"));

                        assertTrue(
                                        text.contains("Beneficiari distinti: 10"));

                        assertFalse(
                                        text.contains("Beneficiari distinti: 999"));
                }

                loginOperator(firstOperatorId);

                ExportedReport operatorCsv = service.export(
                                draft.id(),
                                ReportExportFormat.CSV);

                String currentText = new String(
                                operatorCsv.content(),
                                StandardCharsets.UTF_8);

                assertTrue(
                                operatorCsv.filename().endsWith("-bozza.csv"));

                assertTrue(
                                currentText.contains(
                                                "\"Beneficiari distinti\";\"999\""));
        }

        // TEST 26 - PDF multipagina

        @Test
        void exportsLongReportsWithoutLosingActivities()
                        throws IOException {

                ReportSummaryDto draft = service.createDraft(2026, 4);

                List<ManualActivityInput> inputs = java.util.Collections.nCopies(
                                12,
                                manualInput(
                                                null,
                                                measureId,
                                                "napoli"));

                service.saveDraft(
                                draft.id(),
                                new SaveQuarterlyReportCommand(
                                                draft.version(),
                                                inputs,
                                                List.of(),
                                                statistics(5),
                                                null));

                ExportedReport exported = service.export(
                                draft.id(),
                                ReportExportFormat.PDF);

                try (var document = Loader.loadPDF(exported.content())) {

                        assertTrue(
                                        document.getNumberOfPages() > 1);

                        String text = new PDFTextStripper()
                                        .getText(document);

                        assertTrue(
                                        text.contains("ATTIVITA 1"));

                        assertTrue(
                                        text.contains("ATTIVITA 12"));
                }
        }

// TEST 27 - Protezione della versione delle correzioni non inviate

@Test
void bancoCannotInferUnsubmittedCorrectionVersion() {

    loginOperator(firstOperatorId);

    ReportSummaryDto draft =
            service.createDraft(2026, 4);

    ReportDetailDto saved =
            service.saveDraft(
                    draft.id(),
                    emptyCommand(draft.version(), 10)
            );

    ReportDetailDto submitted =
            service.submit(
                    draft.id(),
                    saved.summary().version(),
                    true
            );

    loginBanco();

    ReportSummaryDto reviewing =
            service.startReview(
                    draft.id(),
                    submitted.summary().version()
            );

    service.returnForCorrection(
            draft.id(),
            reviewing.version(),
            CorrectionReason.STATISTICHE_INCOERENTI
    );

    // L'operatore modifica la scheda senza reinviarla.

    loginOperator(firstOperatorId);

    ReportDetailDto correction =
            service.getMine(draft.id());

    ReportDetailDto modified =
            service.saveDraft(
                    draft.id(),
                    emptyCommand(
                            correction.summary().version(),
                            999
                    )
            );

    long currentVersion =
            modified.summary().version();

    long wrongVersion =
            currentVersion + 100;

    loginBanco();

    ReportDetailDto visible =
            service.getReceived(draft.id());

    assertEquals(
            ReportStatus.DA_CORREGGERE,
            visible.summary().status()
    );

    assertNull(
            visible.summary().version()
    );

    assertEquals(
            10,
            visible.statistics()
                    .totalDistinctBeneficiaries()
    );

    // Nessuna transizione deve essere consentita,
    // indipendentemente dalla versione fornita.

    for (long version : new long[]{
            currentVersion,
            wrongVersion
    }) {

        assertThrowsExactly(
                IllegalStateException.class,
                () -> service.startReview(
                        draft.id(),
                        version
                )
        );

        assertThrowsExactly(
                IllegalStateException.class,
                () -> service.returnForCorrection(
                        draft.id(),
                        version,
                        CorrectionReason.STATISTICHE_INCOERENTI
                )
        );

        assertThrowsExactly(
                IllegalStateException.class,
                () -> service.verify(
                        draft.id(),
                        version
                )
        );
    }
}

        // =============================================
        // METODI DI SUPPORTO
        // =============================================

        private void loginOperator(UUID operatorId) {

                when(actorProvider.currentActor())
                                .thenReturn(
                                                new AuthenticatedActor(
                                                                "operator_test",
                                                                ActorRole.OPERATORE,
                                                                Optional.empty(),
                                                                Optional.of(operatorId)));
        }

        private void loginBanco() {

                when(actorProvider.currentActor())
                                .thenReturn(
                                                new AuthenticatedActor(
                                                                "banco",
                                                                ActorRole.BANCO,
                                                                Optional.empty(),
                                                                Optional.empty()));
        }

        private void loginOpt() {

                when(actorProvider.currentActor())
                                .thenReturn(
                                                new AuthenticatedActor(
                                                                "opt_a",
                                                                ActorRole.OPT,
                                                                Optional.of(UUID.randomUUID()),
                                                                Optional.empty()));
        }

        private BeneficiaryStatisticsDto statistics(int total) {

                return new BeneficiaryStatisticsDto(
                                total,
                                0,
                                0,
                                0,
                                0,
                                null,
                                null,
                                null,
                                null);
        }

        private SaveQuarterlyReportCommand emptyCommand(
                        long version,
                        int total) {

                return new SaveQuarterlyReportCommand(
                                version,
                                List.of(),
                                List.of(),
                                statistics(total),
                                null);
        }

        private SaveQuarterlyReportCommand command(
                        long version,
                        ManualActivityInput input) {

                return new SaveQuarterlyReportCommand(
                                version,
                                List.of(input),
                                List.of(),
                                statistics(5),
                                null);
        }

        private ManualActivityInput manualInput(
                        UUID activityId,
                        UUID selectedMeasureId,
                        String municipality) {

                return new ManualActivityInput(
                                activityId,
                                LocalDate.of(2026, 11, 10),
                                LocalTime.of(9, 0),
                                LocalTime.of(10, 30),
                                selectedMeasureId,
                                municipality,
                                ActivityMode.IN_PERSON,
                                null,
                                5,
                                BeneficiaryType.INDIVIDUAL);
        }

        private ReportFilter filter() {

                return new ReportFilter(
                                2026,
                                4,
                                null,
                                null,
                                null);
        }

        private ReportInboxItemDto findInboxItem(
                        List<ReportInboxItemDto> inbox,
                        UUID operatorId) {

                return inbox.stream()
                                .filter(item -> item.operatorId().equals(operatorId))
                                .findFirst()
                                .orElseThrow();
        }

        private CompletedActivityDto completedAppointment(
                        UUID appointmentId,
                        LocalDate date,
                        Optional<LocalTime> endTime) {

                return new CompletedActivityDto(

                                appointmentId,

                                UUID.randomUUID(),

                                measureId,

                                "Misura dimostrativa",

                                date,

                                LocalTime.of(9, 0),

                                endTime,

                                ActivityMode.IN_PERSON,

                                Optional.of("napoli"),

                                Optional.empty());
        }

        private void mockCompletedActivities(
                        List<CompletedActivityDto> activities) {

                when(completedActivityLookup.listForOperator(
                                firstOperatorId,
                                LocalDate.of(2026, 10, 1),
                                LocalDate.of(2026, 11, 27))).thenReturn(activities);
        }

        private ImportActivitiesCommand importCommand(
                        long version,
                        UUID appointmentId) {

                return new ImportActivitiesCommand(

                                version,

                                List.of(
                                                new ImportActivityInput(
                                                                appointmentId,
                                                                5,
                                                                BeneficiaryType.FAMILY)));
        }
}
