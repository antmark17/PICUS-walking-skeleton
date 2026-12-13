package it.picus.providers.application;

import it.picus.catalog.api.*;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class ProviderOfferIntegrationTest {
    @Autowired ProviderOfferUseCases offers;
    @Autowired ProviderOfferLookup lookup;
    @Autowired OptMeasureReportingLookup reporting;
    @Autowired CatalogUseCases catalog;
    @Autowired MeasureLookup measures;
    @MockitoBean CurrentActorProvider actors;
    @BeforeEach void optA() { opt(DemoOrganizationIds.OPT_A); }

    @Test void submitRequiresBancoApprovalAndRecordsServerSideIdentity() {
        var pending = offers.submitOffer(command(9, 12));
        assertEquals(DemoOrganizationIds.OPT_A, pending.organizationId());
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, pending.status());
        assertFalse(pending.eligible());
        assertTrue(lookup.findEligibleForMeasure(pending.measureId()).isEmpty());
        assertEquals(1, offers.listMine().size());
        banco();
        assertEquals(1, offers.listForBanco().size());
        var approved = offers.approve(pending.id(), pending.version());
        assertTrue(approved.eligible());
        assertEquals(1, lookup.findEligibleForMeasure(approved.measureId()).size());
        var history = offers.getHistory(approved.id());
        assertEquals(List.of(ProviderOfferStatus.PENDING_APPROVAL, ProviderOfferStatus.APPROVED), history.stream().map(OfferEventView::status).toList());
        assertEquals("OPT", history.getFirst().actorRole());
        assertEquals("BANCO", history.getLast().actorRole());
        assertEquals("banco-test", approved.decidedBy().orElseThrow());
    }
    @Test void everyActualEditNeedsNewApprovalAndStaleBancoDecisionCannotWin() {
        var pending = offers.submitOffer(command(9, 12));
        banco();
        var approved = offers.approve(pending.id(), pending.version());
        optA();
        var changed = offers.updateMine(approved.id(), approved.version(), command(14, 16));
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, changed.status());
        assertTrue(changed.eligible(), "La versione gia approvata deve restare operativa");
        assertTrue(changed.decidedBy().isEmpty());
        var stillApproved = lookup.findEligibleById(changed.id()).orElseThrow();
        assertEquals(ProviderOfferStatus.APPROVED, stillApproved.status());
        assertEquals(approved.version(), stillApproved.version());
        assertEquals(LocalTime.of(9, 0), stillApproved.availability().getFirst().start());
        banco();
        assertThrows(ProviderOfferConflictException.class, () -> offers.approve(changed.id(), approved.version()));
        var reapproved = offers.approve(changed.id(), changed.version());
        assertTrue(reapproved.eligible());
        assertEquals(LocalTime.of(14, 0), reapproved.availability().getFirst().start());
        assertEquals(4, offers.getHistory(changed.id()).size());
    }
    @Test void rejectingARevisionKeepsThePreviousApprovedOfferUnchanged() {
        var pending = offers.submitOffer(command(9, 12));
        banco(); var approved = offers.approve(pending.id(), pending.version());
        optA(); var revision = offers.updateMine(approved.id(), approved.version(), command(14, 16));
        banco(); var restored = offers.reject(revision.id(), revision.version(), OfferReviewReason.DETAILS_TO_REVIEW);

        assertEquals(ProviderOfferStatus.APPROVED, restored.status());
        assertTrue(restored.version() > revision.version(), "Persistence version must advance after rejection");
        assertTrue(restored.eligible());
        assertEquals(LocalTime.of(9, 0), restored.availability().getFirst().start());
        assertEquals(LocalTime.of(9, 0), lookup.findEligibleById(restored.id()).orElseThrow()
                .availability().getFirst().start());
        assertEquals(approved.version(), lookup.findEligibleById(restored.id()).orElseThrow().version());
        var lastEvent = offers.getHistory(restored.id()).getLast();
        assertEquals(ProviderOfferStatus.REJECTED, lastEvent.status());
        assertTrue(lastEvent.approvedVersionRetained());
        assertEquals(OfferReviewReason.DETAILS_TO_REVIEW, lastEvent.reason().orElseThrow());
    }
    @Test void identicalPendingRetryDoesNotDuplicateHistoryOrChangeVersion() {
        var pending = offers.submitOffer(command(9, 12));
        var retry = offers.updateMine(pending.id(), pending.version(), command(9, 12));
        assertEquals(pending.version(), retry.version());
        assertEquals(1, offers.getHistory(pending.id()).size());
    }
    @Test void foreignOptCannotReadChangeOrSuspendOfferOrHistory() {
        var pending = offers.submitOffer(command(9, 12));
        opt(DemoOrganizationIds.OPT_B);
        assertTrue(offers.listMine().isEmpty());
        assertThrows(ProviderOfferNotFoundException.class, () -> offers.getOffer(pending.id()));
        assertThrows(ProviderOfferNotFoundException.class, () -> offers.getHistory(pending.id()));
        assertThrows(ProviderOfferNotFoundException.class, () -> offers.updateMine(pending.id(), pending.version(), command(14, 16)));
        assertThrows(ProviderOfferNotFoundException.class, () -> offers.suspendMine(pending.id(), pending.version()));
    }
    @Test void optCannotDecideAndBancoCannotPretendToBeAnOpt() {
        var pending = offers.submitOffer(command(9, 12));
        assertThrows(AccessDeniedException.class, offers::listForBanco);
        assertThrows(AccessDeniedException.class, () -> offers.approve(pending.id(), pending.version()));
        assertThrows(AccessDeniedException.class, () -> offers.reject(pending.id(), pending.version(), OfferReviewReason.DETAILS_TO_REVIEW));
        assertThrows(AccessDeniedException.class, () -> offers.suspendForBanco(pending.id(), pending.version()));
        banco();
        assertThrows(AccessDeniedException.class, () -> offers.submitOffer(command(9, 12)));
    }
    @Test void rejectsMissingAvailabilityOverlapsModesAndInPersonVenue() {
        assertThrows(MeasureUnavailableException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                null, Set.of(DeliveryMode.REMOTE), null, command(9, 12).availability(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(DeliveryMode.REMOTE), null, List.of(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(), null, command(9, 12).availability(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(DeliveryMode.IN_PERSON), " ", command(9, 12).availability(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(DeliveryMode.REMOTE), null,
                List.of(command(9, 12).availability().getFirst(), command(11, 14).availability().getFirst()), List.of())));
        assertTrue(offers.listMine().isEmpty());
    }
    @Test void rejectsIncompatibleRemoteAndInactiveMeasuresOnSubmissionAndApproval() {
        assertThrows(IllegalArgumentException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                DemoCatalogSeed.SCHOOL_SUPPORT, Set.of(DeliveryMode.REMOTE), null, command(9, 12).availability(), List.of())));
        var pending = offers.submitOffer(command(9, 12));
        banco();
        var measure = measures.findById(pending.measureId()).orElseThrow();
        catalog.setMeasureActive(measure.id(), measure.version(), false);
        assertThrows(MeasureUnavailableException.class, () -> offers.approve(pending.id(), pending.version()));
        assertEquals(1, offers.getHistory(pending.id()).size());
        optA();
        assertThrows(MeasureUnavailableException.class, () -> offers.submitOffer(new ProviderOfferCommand(
                measure.id(), Set.of(DeliveryMode.REMOTE), null, command(9, 12).availability(), List.of())));
    }
    @Test void catalogChangesExcludeEvenPreviouslyApprovedOffers() {
        var pending = offers.submitOffer(command(9, 12));
        banco();
        var approved = offers.approve(pending.id(), pending.version());
        var measure = measures.findById(pending.measureId()).orElseThrow();
        catalog.updateMeasure(measure.id(), measure.version(), new MeasureCommand(measure.name(), measure.description(), false));
        assertTrue(lookup.findEligibleById(approved.id()).isEmpty());
        assertEquals(ProviderOfferStatus.APPROVED, offers.getOffer(approved.id()).status());
        assertFalse(offers.getOffer(approved.id()).eligible());
    }
    @Test void withdrawalExcludesImmediatelyAndReactivationNeedsFreshApproval() {
        var pending = offers.submitOffer(command(9, 12));
        banco();
        var approved = offers.approve(pending.id(), pending.version());
        optA();
        var suspended = offers.suspendMine(approved.id(), approved.version());
        assertFalse(suspended.eligible());
        assertEquals(OfferReviewReason.OPT_WITHDRAWAL, suspended.reason().orElseThrow());
        banco();
        assertThrows(ProviderOfferConflictException.class, () -> offers.approve(suspended.id(), suspended.version()));
        optA();
        var resubmitted = offers.updateMine(suspended.id(), suspended.version(), command(9, 12));
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, resubmitted.status());
        assertFalse(resubmitted.eligible());
        banco();
        assertTrue(offers.approve(resubmitted.id(), resubmitted.version()).eligible());
    }
    @Test void quarterlyEligibilityUsesApprovalHistoryInsteadOfCurrentStatus() {
        var pending = offers.submitOffer(command(9, 12));
        banco(); var approved = offers.approve(pending.id(), pending.version());
        optA(); offers.suspendMine(approved.id(), approved.version());
        LocalDate today = LocalDate.now(ZoneId.of("Europe/Rome"));
        LocalDate quarterStart = LocalDate.of(today.getYear(), ((today.getMonthValue() - 1) / 3) * 3 + 1, 1);
        assertTrue(reporting.wasApprovedDuring(DemoOrganizationIds.OPT_A, approved.measureId(),
                quarterStart, quarterStart.plusMonths(3)));
        assertFalse(reporting.wasApprovedDuring(DemoOrganizationIds.OPT_A, approved.measureId(),
                quarterStart.minusYears(1), quarterStart.minusYears(1).plusMonths(3)));
    }
    @Test void rejectionRequiresPertinentReasonAndCanBeResubmitted() {
        var pending = offers.submitOffer(command(9, 12));
        banco();
        assertThrows(IllegalArgumentException.class, () -> offers.reject(pending.id(), pending.version(), null));
        assertThrows(IllegalArgumentException.class, () -> offers.reject(pending.id(), pending.version(), OfferReviewReason.OPT_WITHDRAWAL));
        var rejected = offers.reject(pending.id(), pending.version(), OfferReviewReason.DETAILS_TO_REVIEW);
        assertFalse(rejected.eligible());
        optA();
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, offers.updateMine(rejected.id(), rejected.version(), command(10, 12)).status());
    }
    @Test void oneOfferPerOptAndMeasureAndMeasureIdentityCannotBeChanged() {
        var pending = offers.submitOffer(command(9, 12));
        assertThrows(ProviderOfferConflictException.class, () -> offers.submitOffer(command(14, 16)));
        assertThrows(IllegalArgumentException.class, () -> offers.updateMine(pending.id(), pending.version(),
                new ProviderOfferCommand(DemoCatalogSeed.SERVICE_GUIDANCE, Set.of(DeliveryMode.REMOTE), null,
                        command(9, 12).availability(), List.of())));
    }
    @Test void exceptionsAndProfessionalVenueSurviveDatabaseMapping() {
        var period = new UnavailabilityPeriod(LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 3, 0, 0));
        var saved = offers.submitOffer(new ProviderOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT,
                Set.of(DeliveryMode.IN_PERSON, DeliveryMode.REMOTE), "Sede dimostrativa OPT", command(9, 12).availability(), List.of(period)));
        var loaded = offers.getOffer(saved.id());
        assertEquals("Sede dimostrativa OPT", loaded.venue().orElseThrow());
        assertEquals(List.of(period), loaded.unavailability());
        assertTrue(loaded.municipalityCode().isPresent());
        assertThrows(UnsupportedOperationException.class, () -> loaded.availability().clear());
    }
    @Test void unknownOrganizationIsDeniedBeforeAnOfferIsSaved() {
        opt(UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () -> offers.submitOffer(command(9, 12)));
    }
    private ProviderOfferCommand command(int from, int to) {
        return new ProviderOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(from, 0), LocalTime.of(to, 0))), List.of());
    }
    private void opt(UUID id) { when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt-test", ActorRole.OPT, Optional.of(id))); }
    private void banco() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco-test", ActorRole.BANCO, Optional.empty())); }
}
