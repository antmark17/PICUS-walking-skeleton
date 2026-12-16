package it.picus.matching.application;

import it.picus.identity.api.ProviderAccountLookup;
import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.matching.domain.ProviderRankingPolicy;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.territory.api.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** I moduli futuri sono simulati esclusivamente in questo test dei port. */
class MatchingServiceContractTest {
    private final CurrentActorProvider actors = mock(CurrentActorProvider.class);
    private final RequestUseCases requests = mock(RequestUseCases.class);
    private final MeasureLookup measures = mock(MeasureLookup.class);
    private final TerritoryLookup territories = mock(TerritoryLookup.class);
    private final ProviderCandidateSource optSource = mock(ProviderCandidateSource.class);
    private final ProviderCandidateSource operatorSource = mock(ProviderCandidateSource.class);
    private final ProviderCandidateSource remoteSource = mock(ProviderCandidateSource.class);
    @SuppressWarnings("unchecked") private final ObjectProvider<ProviderWorkloadLookup> workloadProvider = mock(ObjectProvider.class);
    @SuppressWarnings("unchecked") private final ObjectProvider<SearchAttemptLookup> attemptProvider = mock(ObjectProvider.class);
    private final ProviderWorkloadLookup workloads = mock(ProviderWorkloadLookup.class);
    private final SearchAttemptLookup attempts = mock(SearchAttemptLookup.class);
    private final UUID requestId = UUID.randomUUID();
    private final UUID requester = UUID.randomUUID();
    private final UUID measureId = UUID.randomUUID();
    private final Instant asOf = Instant.parse("2026-11-28T08:00:00Z");
    private MatchingService service;
    private final ProviderAccountLookup accountLookup = mock(ProviderAccountLookup.class);

    @BeforeEach void prepare() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
        when(requests.getForBanco(requestId)).thenReturn(new RequestView(requestId, requester, "Misura", RequestStatus.IN_ELABORAZIONE,
                Instant.EPOCH, Optional.of(measureId)));
        when(measures.findById(measureId)).thenReturn(Optional.of(new MeasureView(measureId, "Misura", "Test", true, true, 0)));
        when(territories.findOptMunicipalityCode(requester)).thenReturn(Optional.of("HOME"));
        when(territories.findMunicipality(anyString())).thenAnswer(call -> Optional.of(new MunicipalityView(call.getArgument(0), "Comune test")));
        when(territories.adjacentCodes("HOME")).thenReturn(Set.of("NEIGHBOR"));
        when(optSource.kind()).thenReturn(ProviderKind.OPT);
        when(operatorSource.kind()).thenReturn(ProviderKind.PROGRAM_OPERATOR);
        when(remoteSource.kind()).thenReturn(ProviderKind.PICUS_REMOTE);
        when(optSource.findForMeasure(measureId)).thenReturn(List.of());
        when(operatorSource.findForMeasure(measureId)).thenReturn(List.of());
        when(remoteSource.findForMeasure(measureId)).thenReturn(List.of());
        when(workloadProvider.getIfAvailable()).thenReturn(workloads);
        when(attemptProvider.getIfAvailable()).thenReturn(attempts);
        when(attempts.excludedInCurrentCycle(requestId)).thenReturn(Set.of());
        when(workloads.activeAssignedAppointments(anySet(), eq(asOf))).thenAnswer(call -> {
            Set<ProviderKey> keys = call.getArgument(0);
            return keys.stream().collect(Collectors.toMap(key -> key, key -> 0L));
        });
        when(accountLookup.organizationHasActiveAccount(any())).thenReturn(true);
        when(accountLookup.operatorHasActiveAccount(any())).thenReturn(true);
        service = new MatchingService(actors, requests, measures, territories, List.of(optSource, operatorSource, remoteSource),
                workloadProvider, attemptProvider, new ProviderRankingPolicy(), Clock.fixed(asOf, ZoneOffset.UTC), accountLookup);
    }
    @Test void integratesAllPortsAndKeepsOnlyReachableProvidersWithoutRemoteFallback() {
        var farOpt = supply(ProviderKind.OPT, "FAR");
        var localOperator = supply(ProviderKind.PROGRAM_OPERATOR, "NEIGHBOR");
        var remote = supply(ProviderKind.PICUS_REMOTE, null);
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(farOpt));
        when(operatorSource.findForMeasure(measureId)).thenReturn(List.of(localOperator));
        when(remoteSource.findForMeasure(measureId)).thenReturn(List.of(remote));
        when(workloads.activeAssignedAppointments(anySet(), eq(asOf))).thenReturn(Map.of(farOpt.provider(), 0L, localOperator.provider(), 40L, remote.provider(), 2L));
        var result = service.findCandidates(requestId);
        assertTrue(result.complete());
        assertTrue(result.loadOrderingComplete());
        assertEquals(asOf, result.searchedAt());
        assertEquals(List.of(localOperator.provider()), result.candidates().stream().map(ProviderCandidateDto::provider).toList());
        assertEquals(40, result.candidates().getFirst().activeAppointmentLoad().orElseThrow());
        assertTrue(result.remoteFallback().isEmpty(), "con un erogatore nel territorio il Centro PICUS non e proposto");
        verify(workloads).activeAssignedAppointments(Set.of(farOpt.provider(), localOperator.provider(), remote.provider()), asOf);
        verify(attempts).excludedInCurrentCycle(requestId);
    }
    @Test void providersWithoutAnActiveAccountAreNeverCandidatesAndAreReported() {
        var revokedOperator = supply(ProviderKind.PROGRAM_OPERATOR, "HOME");
        var revokedOpt = supply(ProviderKind.OPT, "NEIGHBOR");
        var activeOpt = supply(ProviderKind.OPT, "HOME");
        var farRevoked = supply(ProviderKind.OPT, "FAR");
        when(operatorSource.findForMeasure(measureId)).thenReturn(List.of(revokedOperator));
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(revokedOpt, activeOpt, farRevoked));
        when(accountLookup.operatorHasActiveAccount(revokedOperator.provider().id())).thenReturn(false);
        when(accountLookup.organizationHasActiveAccount(revokedOpt.provider().id())).thenReturn(false);
        when(accountLookup.organizationHasActiveAccount(farRevoked.provider().id())).thenReturn(false);
        var result = service.findCandidates(requestId);
        assertEquals(List.of(activeOpt.provider()), result.candidates().stream().map(ProviderCandidateDto::provider).toList());
        // Riportati solo quelli che, con un account attivo, sarebbero stati candidabili.
        assertEquals(List.of(revokedOperator.provider(), revokedOpt.provider()), result.excludedForAccount());
    }
    @Test void remoteCentreReturnsWhenTheOnlyTerritorialProviderLostItsAccount() {
        var revoked = supply(ProviderKind.OPT, "HOME");
        var remote = supply(ProviderKind.PICUS_REMOTE, null);
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(revoked));
        when(remoteSource.findForMeasure(measureId)).thenReturn(List.of(remote));
        when(accountLookup.organizationHasActiveAccount(revoked.provider().id())).thenReturn(false);
        var result = service.findCandidates(requestId);
        assertTrue(result.candidates().isEmpty());
        assertEquals(List.of(remote.provider()), result.remoteFallback().stream().map(ProviderCandidateDto::provider).toList());
    }
    @Test void requesterOptIsExcludedWithoutExcludingOtherProviderKinds() {
        var own = supply(ProviderKind.OPT, "HOME", requester);
        var other = supply(ProviderKind.OPT, "NEIGHBOR");
        var professional = supply(ProviderKind.PROGRAM_OPERATOR, "HOME", requester);
        var remote = supply(ProviderKind.PICUS_REMOTE, null, requester);
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(own, other));
        when(operatorSource.findForMeasure(measureId)).thenReturn(List.of(professional));
        when(remoteSource.findForMeasure(measureId)).thenReturn(List.of(remote));
        var result = service.findCandidates(requestId);
        assertTrue(result.complete());
        assertEquals(List.of(professional.provider(), other.provider()), result.candidates().stream().map(ProviderCandidateDto::provider).toList());
        assertTrue(result.remoteFallback().isEmpty());
        verify(workloads).activeAssignedAppointments(Set.of(other.provider(), professional.provider(), remote.provider()), asOf);
    }
    @Test void historyExcludesDeclinedOrUnavailableProviderUsingStableIdentity() {
        var a = supply(ProviderKind.OPT, "HOME");
        var b = supply(ProviderKind.OPT, "HOME");
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(a, b));
        when(attempts.excludedInCurrentCycle(requestId)).thenReturn(Set.of(a.provider()));
        var result = service.findCandidates(requestId);
        assertTrue(result.complete());
        assertEquals(List.of(b.provider()), result.candidates().stream().map(ProviderCandidateDto::provider).toList());
    }
    @Test void incompleteLoadMapIsReportedAndMissingValuesAreNeverZero() {
        var a = supply(ProviderKind.OPT, "HOME");
        var b = supply(ProviderKind.OPT, "HOME");
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(a, b));
        when(workloads.activeAssignedAppointments(anySet(), eq(asOf))).thenReturn(Map.of(a.provider(), 0L));
        var result = service.findCandidates(requestId);
        assertFalse(result.complete());
        assertEquals(Set.of(MatchingDependency.PROVIDER_WORKLOAD), result.missingDependencies());
        assertTrue(result.candidates().stream().filter(value -> value.provider().equals(b.provider())).findFirst().orElseThrow().activeAppointmentLoad().isEmpty());
    }
    @Test void missingAttemptPortDoesNotPretendHistoryWasChecked() {
        when(attemptProvider.getIfAvailable()).thenReturn(null);
        var result = service.findCandidates(requestId);
        assertFalse(result.complete());
        assertEquals(Set.of(MatchingDependency.SEARCH_ATTEMPTS), result.missingDependencies());
        verifyNoInteractions(attempts);
    }
    @Test void actualDependencyFailureIsNotConvertedToAnEmptySuccessfulSearch() {
        when(operatorSource.findForMeasure(measureId)).thenThrow(new IllegalStateException("Directory non disponibile nel test"));
        assertThrows(IllegalStateException.class, () -> service.findCandidates(requestId));
    }
    @Test void deniesOptBeforeLookingAtAnyRequestOrCandidate() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt", ActorRole.OPT, Optional.of(requester)));
        assertThrows(AccessDeniedException.class, () -> service.findCandidates(requestId));
        verifyNoInteractions(requests, optSource, operatorSource, remoteSource, workloads, attempts);
    }
    @Test void missingRequesterTerritoryAndAmbiguousSourcesAreRejected() {
        when(territories.findOptMunicipalityCode(requester)).thenReturn(Optional.empty());
        assertThrows(MatchingPreconditionException.class, () -> service.findCandidates(requestId));
        when(territories.findOptMunicipalityCode(requester)).thenReturn(Optional.of("HOME"));
        when(operatorSource.kind()).thenReturn(ProviderKind.OPT);
        assertThrows(IllegalStateException.class, () -> service.findCandidates(requestId));
    }
    @Test void duplicateCurrentOffersAndWrongSourceKindsDoNotCreateMisleadingCandidates() {
        var supply = supply(ProviderKind.OPT, "HOME");
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(supply, supply));
        assertThrows(IllegalStateException.class, () -> service.findCandidates(requestId));
        when(optSource.findForMeasure(measureId)).thenReturn(List.of(supply(ProviderKind.PROGRAM_OPERATOR, "HOME")));
        assertThrows(IllegalStateException.class, () -> service.findCandidates(requestId));
    }
    private ProviderSupply supply(ProviderKind kind, String code) {
        return supply(kind, code, UUID.randomUUID());
    }
    private ProviderSupply supply(ProviderKind kind, String code, UUID id) {
        return new ProviderSupply(UUID.randomUUID(), 0, new ProviderKey(kind, id),
                new ProposalRecipient(kind == ProviderKind.OPT ? ProposalRecipient.Type.OPT_ORGANIZATION : ProposalRecipient.Type.PROGRAM_OPERATOR, id),
                measureId, Optional.ofNullable(code), true, true,
                Set.of(kind == ProviderKind.PICUS_REMOTE ? DeliveryMode.REMOTE : DeliveryMode.IN_PERSON),
                kind == ProviderKind.PICUS_REMOTE ? Optional.empty() : Optional.of("Sede demo"),
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of());
    }
}
