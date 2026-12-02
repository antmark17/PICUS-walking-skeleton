
package it.picus.reporting.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;

import it.picus.organizations.api.OrganizationLookup;

import it.picus.reporting.api.*;
import it.picus.reporting.infrastructure.persistence.JpaOptMeasureStatisticsRepositoryAdapter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest
@Import({

                OptStatisticsService.class,

                JpaOptMeasureStatisticsRepositoryAdapter.class,

                ReportingClockConfiguration.class

})
class OptStatisticsServiceTest {

        @Autowired
        private OptStatisticsUseCases service;

        @MockitoBean
        private CurrentActorProvider actorProvider;

        @MockitoBean
        private OrganizationLookup organizationLookup;

        @MockitoBean
        private MeasureLookup measureLookup;

        @MockitoBean
        private OptMeasureEligibilityLookup eligibilityLookup;

        @MockitoBean(name = "reportingClock")
        private Clock clock;

        private final UUID optA = UUID.randomUUID();

        private final UUID optB = UUID.randomUUID();

        private final UUID measureId = UUID.randomUUID();

        private final Instant now = Instant.parse("2026-11-27T10:00:00Z");

        @BeforeEach
        void setUp() {

                when(clock.instant())
                                .thenReturn(now);

                when(organizationLookup.existsById(optA))
                                .thenReturn(true);

                when(organizationLookup.existsById(optB))
                                .thenReturn(true);

                when(measureLookup.findById(measureId))
                                .thenReturn(
                                                Optional.of(
                                                                new MeasureSummaryDto(
                                                                                measureId,
                                                                                "Misura dimostrativa",
                                                                                true)));

                when(eligibilityLookup.isReportable(
                                optA,
                                measureId,
                                2026,
                                4)).thenReturn(true);

                when(eligibilityLookup.isReportable(
                                optB,
                                measureId,
                                2026,
                                4)).thenReturn(true);

                loginOpt(optA);
        }

        // TEST 1 - Creazione delle statistiche

        @Test
        void createsStatisticsForAuthenticatedOpt() {

                OptMeasureStatisticsDto result = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 50));

                assertNotNull(result.id());

                assertEquals(
                                optA,
                                result.organizationId());

                assertEquals(
                                measureId,
                                result.measureId());

                assertEquals(2026, result.year());

                assertEquals(4, result.quarter());

                assertEquals(
                                50,
                                result.statistics()
                                                .totalDistinctBeneficiaries());

                assertEquals(0L, result.version());

                assertEquals(
                                result,
                                service.listMine().getFirst());
        }

        // TEST 2 - Aggiornamento con versione corretta

        @Test
        void updatesExistingStatistics() {

                OptMeasureStatisticsDto original = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 10));

                OptMeasureStatisticsDto updated = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(
                                                original.version(),
                                                20));

                assertEquals(
                                original.id(),
                                updated.id());

                assertEquals(
                                20,
                                updated.statistics()
                                                .totalDistinctBeneficiaries());

                assertTrue(
                                updated.version() > original.version());

                assertEquals(
                                1,
                                service.listMine().size());
        }

        // TEST 3 - Doppia creazione respinta

        @Test
        void rejectsDuplicateCreation() {

                service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 10));

                assertThrows(
                                OptimisticLockingFailureException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(null, 20)));
        }

        // TEST 4 - Aggiornamento inesistente

        @Test
        void rejectsUpdateOfMissingStatistics() {

                assertThrows(
                                OptimisticLockingFailureException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(0L, 10)));
        }

        // TEST 5 - Versione obsoleta

        @Test
        void rejectsStaleVersion() {

                OptMeasureStatisticsDto original = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 10));

                service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(
                                                original.version(),
                                                20));

                assertThrows(
                                OptimisticLockingFailureException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(
                                                                original.version(),
                                                                30)));
        }

        // TEST 6 - Misura non rendicontabile

        @Test
        void rejectsMeasureNotReportableByOpt() {

                when(eligibilityLookup.isReportable(
                                optA,
                                measureId,
                                2026,
                                4)).thenReturn(false);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(null, 10)));
        }

        // TEST 7 - Misura sconosciuta

        @Test
        void rejectsUnknownMeasure() {

                UUID unknownMeasure = UUID.randomUUID();

                when(measureLookup.findById(
                                unknownMeasure)).thenReturn(Optional.empty());

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveForMeasure(
                                                unknownMeasure,
                                                2026,
                                                4,
                                                command(null, 10)));
        }

        // TEST 8 - Conteggi incoerenti

        @Test
        void rejectsInvalidBeneficiaryCounts() {

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                new SaveOptStatisticsCommand(
                                                                null,
                                                                new BeneficiaryStatisticsDto(
                                                                                10,
                                                                                11,
                                                                                0,
                                                                                0,
                                                                                0,
                                                                                null,
                                                                                null,
                                                                                null,
                                                                                null))));
        }

        // TEST 9 - Periodo futuro

        @Test
        void rejectsFutureReportingPeriod() {

                assertThrows(
                                IllegalArgumentException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2027,
                                                1,
                                                command(null, 10)));
        }

        // TEST 10 - Ownership tra OPT

        @Test
        void isolatesStatisticsOfDifferentOrganizations() {

                loginOpt(optA);

                OptMeasureStatisticsDto first = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 50));

                loginOpt(optB);

                assertTrue(
                                service.listMine().isEmpty());

                OptMeasureStatisticsDto second = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 30));

                assertNotEquals(
                                first.id(),
                                second.id());

                assertEquals(
                                optB,
                                second.organizationId());

                assertEquals(
                                List.of(second),
                                service.listMine());

                loginOpt(optA);

                assertEquals(
                                List.of(first),
                                service.listMine());
        }

        // TEST 11 - Tentativo di aggiornamento di altra OPT

        @Test
        void cannotUpdateAnotherOrganizationsStatistics() {

                loginOpt(optA);

                OptMeasureStatisticsDto first = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 50));

                loginOpt(optB);

                assertThrows(
                                OptimisticLockingFailureException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(
                                                                first.version(),
                                                                999)));

                loginOpt(optA);

                assertEquals(
                                first,
                                service.listMine().getFirst());
        }

        // TEST 12 - Consultazione Banco e filtri

        @Test
        void bancoCanConsultAndFilterStatistics() {

                loginOpt(optA);

                OptMeasureStatisticsDto first = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 50));

                loginOpt(optB);

                service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 30));

                loginBanco();

                assertEquals(
                                2,
                                service.listForBanco(
                                                new OptStatisticsFilter(
                                                                2026,
                                                                4,
                                                                null,
                                                                null))
                                                .size());

                assertEquals(
                                List.of(first),
                                service.listForBanco(
                                                new OptStatisticsFilter(
                                                                2026,
                                                                4,
                                                                optA,
                                                                measureId)));

                assertTrue(
                                service.listForBanco(
                                                new OptStatisticsFilter(
                                                                2026,
                                                                3,
                                                                null,
                                                                null))
                                                .isEmpty());

                assertTrue(
                                service.listForBanco(
                                                new OptStatisticsFilter(
                                                                2026,
                                                                4,
                                                                null,
                                                                UUID.randomUUID()))
                                                .isEmpty());
        }

        // TEST 13 - Ruoli non autorizzati

        @Test
        void rejectsOperationsForUnauthorizedRoles() {

                OptStatisticsFilter filter = new OptStatisticsFilter(
                                2026,
                                4,
                                null,
                                null);

                loginOpt(optA);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.listForBanco(filter));

                loginBanco();

                assertThrows(
                                AccessDeniedException.class,
                                service::listMine);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(null, 10)));

                loginOperator();

                assertThrows(
                                AccessDeniedException.class,
                                service::listMine);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.listForBanco(filter));

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(null, 10)));
        }

        // TEST 14 - Organizzazione inesistente

        @Test
        void rejectsUnknownAuthenticatedOrganization() {

                when(organizationLookup.existsById(optA))
                                .thenReturn(false);

                assertThrows(
                                AccessDeniedException.class,
                                service::listMine);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(null, 10)));
        }

        // TEST 15 - Consultazione basata sull'idoneita storica

        @Test
        void optCannotConsultStatisticsWithoutHistoricalEligibility() {

                loginOpt(optA);

                OptMeasureStatisticsDto saved = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 50));

                assertEquals(
                                List.of(saved),
                                service.listMine());

                when(eligibilityLookup.isReportable(
                                optA,
                                measureId,
                                2026,
                                4)).thenReturn(false);

                assertTrue(
                                service.listMine().isEmpty());

                loginBanco();

                assertEquals(
                                List.of(saved),
                                service.listForBanco(
                                                new OptStatisticsFilter(
                                                                2026,
                                                                4,
                                                                optA,
                                                                measureId)));
        }

        // TEST 16 - Aggiornamento senza idoneita storica

        @Test
        void rejectsUpdateWithoutHistoricalEligibility() {

                loginOpt(optA);

                OptMeasureStatisticsDto original = service.saveForMeasure(
                                measureId,
                                2026,
                                4,
                                command(null, 50));

                when(eligibilityLookup.isReportable(
                                optA,
                                measureId,
                                2026,
                                4)).thenReturn(false);

                assertThrows(
                                AccessDeniedException.class,
                                () -> service.saveForMeasure(
                                                measureId,
                                                2026,
                                                4,
                                                command(original.version(), 999)));

                loginBanco();

                assertEquals(
                                List.of(original),
                                service.listForBanco(
                                                new OptStatisticsFilter(
                                                                2026,
                                                                4,
                                                                optA,
                                                                measureId)));
        }

        // =============================================
        // METODI DI SUPPORTO
        // =============================================

        private void loginOpt(UUID organizationId) {

                when(actorProvider.currentActor())
                                .thenReturn(
                                                new AuthenticatedActor(
                                                                "opt_test",
                                                                ActorRole.OPT,
                                                                Optional.of(organizationId),
                                                                Optional.empty()));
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

        private void loginOperator() {

                when(actorProvider.currentActor())
                                .thenReturn(
                                                new AuthenticatedActor(
                                                                "operator_test",
                                                                ActorRole.OPERATORE,
                                                                Optional.empty(),
                                                                Optional.of(
                                                                                UUID.randomUUID())));
        }

        private SaveOptStatisticsCommand command(

                        Long version,

                        int total

        ) {

                return new SaveOptStatisticsCommand(

                                version,

                                new BeneficiaryStatisticsDto(
                                                total,
                                                0,
                                                0,
                                                0,
                                                0,
                                                null,
                                                null,
                                                null,
                                                null));
        }
}
