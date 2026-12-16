package it.picus.matching.application;

import it.picus.catalog.api.*;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.domain.ServiceRequest;
import it.picus.requests.domain.ServiceRequestRepository;
import java.time.*;
import java.util.*;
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
class MatchingOptIntegrationTest {
    @Autowired MatchingUseCases matching;
    @Autowired RequestUseCases requests;
    @Autowired ServiceRequestRepository repository;
    @Autowired ProviderOfferUseCases offers;
    @Autowired CatalogUseCases catalog;
    @Autowired MeasureLookup measures;
    @MockitoBean CurrentActorProvider actors;
    @Autowired it.picus.identity.infrastructure.persistence.OptAccountService optAccounts;

    @org.junit.jupiter.api.BeforeEach void providerAccounts() {
        it.picus.requests.application.TestProviderAccounts.forOpts(optAccounts,
                DemoOrganizationIds.OPT_A, DemoOrganizationIds.OPT_B);
    }

    @Test void realApprovedOptIsRankedWithAllProviderSourcesAvailable() {
        UUID requestId = request(true);
        opt(DemoOrganizationIds.OPT_B);
        var pending = offers.submitOffer(command(9, 12));
        banco();
        assertTrue(matching.findCandidates(requestId).candidates().isEmpty());
        var approved = offers.approve(pending.id(), pending.version());
        var before = requests.getForBanco(requestId);
        int count = repository.findAll().size();
        var result = matching.findCandidates(requestId);
        assertEquals(1, result.candidates().size());
        var candidate = result.candidates().getFirst();
        assertEquals(approved.id(), candidate.offerId());
        assertEquals(DemoOrganizationIds.OPT_B, candidate.provider().id());
        assertEquals(new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, DemoOrganizationIds.OPT_B), candidate.recipient());
        assertEquals(RankingTier.LOCAL_OPT, candidate.tier());
        assertEquals(GeographicArea.ADJACENT_MUNICIPALITY, candidate.area());
        assertEquals(0, candidate.activeAppointmentLoad().orElseThrow());
        assertTrue(result.complete());
        assertTrue(result.loadOrderingComplete());
        assertTrue(result.missingDependencies().isEmpty());
        assertTrue(result.remoteFallback().isEmpty());
        assertEquals(before, requests.getForBanco(requestId));
        assertEquals(count, repository.findAll().size());
    }
    @Test void approvedRequesterOfferIsNotEligibleForItsOwnRequest() {
        UUID requestId = request(true);
        opt(DemoOrganizationIds.OPT_A); var own = offers.submitOffer(command(9, 12));
        banco(); var approvedOwn = offers.approve(own.id(), own.version());
        assertTrue(matching.findCandidates(requestId).candidates().isEmpty());
        opt(DemoOrganizationIds.OPT_B); var other = offers.submitOffer(command(9, 12));
        banco(); var approvedOther = offers.approve(other.id(), other.version());
        var result = matching.findCandidates(requestId);
        assertTrue(result.complete());
        assertEquals(List.of(approvedOther.id()), result.candidates().stream().map(ProviderCandidateDto::offerId).toList());
        assertTrue(result.candidates().stream().noneMatch(c -> c.offerId().equals(approvedOwn.id())));
    }
    @Test void previousApprovedOfferRemainsSelectableUntilBancoApprovesRevision() {
        UUID requestId = request(true);
        opt(DemoOrganizationIds.OPT_B);
        var pending = offers.submitOffer(command(9, 12));
        banco();
        var approved = offers.approve(pending.id(), pending.version());
        assertEquals(1, matching.findCandidates(requestId).candidates().size());
        opt(DemoOrganizationIds.OPT_B);
        var changed = offers.updateMine(approved.id(), approved.version(), command(14, 16));
        banco();
        var retained = matching.findCandidates(requestId).candidates();
        assertEquals(1, retained.size());
        assertEquals(approved.id(), retained.getFirst().offerId());
        assertEquals(approved.version(), retained.getFirst().offerVersion());
        assertEquals(LocalTime.of(9, 0), retained.getFirst().availability().getFirst().start());
        var reapproved = offers.approve(changed.id(), changed.version());
        var updated = matching.findCandidates(requestId).candidates().getFirst();
        assertEquals(reapproved.version(), updated.offerVersion());
        assertEquals(LocalTime.of(14, 0), updated.availability().getFirst().start());
    }
    @Test void roleStateHistoricalMeasureAndCatalogActivityAreCheckedServerSide() {
        UUID requestId = request(false);
        opt(DemoOrganizationIds.OPT_A);
        assertThrows(AccessDeniedException.class, () -> matching.findCandidates(UUID.randomUUID()));
        banco();
        assertThrows(MatchingPreconditionException.class, () -> matching.findCandidates(requestId));
        requests.startProcessing(requestId);
        var legacy = repository.save(ServiceRequest.create(DemoOrganizationIds.OPT_A, "Sostegno psicologico"));
        requests.startProcessing(legacy.getId());
        assertThrows(MatchingPreconditionException.class, () -> matching.findCandidates(legacy.getId()));
        assertTrue(repository.findById(legacy.getId()).orElseThrow().getMeasureId().isEmpty());
        var measure = measures.findById(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT).orElseThrow();
        catalog.setMeasureActive(measure.id(), measure.version(), false);
        assertThrows(MeasureUnavailableException.class, () -> matching.findCandidates(requestId));
    }
    @Test void nonRemoteMeasureDoesNotRequireOrInventRemoteFallback() {
        opt(DemoOrganizationIds.OPT_A);
        UUID requestId = requests.submitRequestForMeasure(DemoCatalogSeed.SCHOOL_SUPPORT);
        banco(); requests.startProcessing(requestId);
        var result = matching.findCandidates(requestId);
        assertFalse(result.missingDependencies().contains(MatchingDependency.PICUS_REMOTE_OFFERS));
        assertTrue(result.remoteFallback().isEmpty());
        assertTrue(result.complete());
    }
    private UUID request(boolean start) {
        opt(DemoOrganizationIds.OPT_A);
        UUID id = requests.submitRequestForMeasure(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT);
        banco(); if (start) requests.startProcessing(id);
        return id;
    }
    private ProviderOfferCommand command(int start, int end) {
        return new ProviderOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(start, 0), LocalTime.of(end, 0))), List.of());
    }
    private void opt(UUID id) { when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt", ActorRole.OPT, Optional.of(id))); }
    private void banco() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty())); }
}
