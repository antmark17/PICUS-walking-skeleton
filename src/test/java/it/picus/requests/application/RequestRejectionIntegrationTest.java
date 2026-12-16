package it.picus.requests.application;

import it.picus.matching.api.*;
import it.picus.matching.application.MatchingService;
import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

/** La fonte completa e un contratto simulato solo nei test, in attesa dei dati G1 reali. */
@SpringBootTest
@Transactional
class RequestRejectionIntegrationTest extends AbstractLifecycleScenario {
    @org.springframework.beans.factory.annotation.Autowired RequestReadUseCases reads;
    @MockitoSpyBean MatchingService matching;
    @Test void completeSearchAndExplicitBancoReviewAllowRefusalWithHistoryAndTerminalGuards() {
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE);
        fullSearch(List.of(), List.of());
        var expected = expected();
        assertThrows(IllegalArgumentException.class, () -> lifecycle.rejectRequest(first.requestId(), expected, LifecycleReason.NO_SUITABLE_PROVIDER, false));
        assertEquals(RequestStatus.RIFIUTATA, lifecycle.rejectRequest(first.requestId(), expected, LifecycleReason.NO_SUITABLE_PROVIDER, true).status());
        assertEquals(1, proposals.getForRequest(first.requestId()).proposals().size());
        var last = proposals.getForRequest(first.requestId()).events().getLast();
        assertEquals(RequestEventType.REQUEST_REJECTED, last.type());
        assertEquals("NO_SUITABLE_PROVIDER", last.reasonCode().orElseThrow());
        assertThrows(ProposalConflictException.class, () -> proposals.restartSearch(first.requestId(), 1, ProposalReason.AVAILABILITY_RECHECK));
        assertThrows(LifecycleConflictException.class, () -> lifecycle.cancelRequest(first.requestId(), expected, LifecycleReason.OPT_WITHDRAWAL));
        optA(); assertEquals(RequestStatus.RIFIUTATA, requests.getMine(first.requestId()).status());
        var rejection = reads.timelineMine(first.requestId()).getLast();
        assertTrue(rejection.noSuitableProvider());
        optB();
        assertThrows(RequestNotFoundException.class, () -> reads.timelineMine(first.requestId()));
    }
    @Test void remainingDirectCandidatePreventsRefusal() {
        var candidate = matching.findCandidates(first.requestId()).candidates().getFirst();
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.BANCO_REASSESSMENT);
        fullSearch(List.of(candidate), List.of());
        assertThrows(LifecycleConflictException.class, () -> lifecycle.rejectRequest(first.requestId(), expected(), LifecycleReason.NO_SUITABLE_PROVIDER, true));
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
    }
    @Test void remainingCompatibleRemoteFallbackAlsoPreventsRefusal() {
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE);
        UUID operator = UUID.randomUUID();
        var remote = new ProviderCandidateDto(UUID.randomUUID(), 0, new ProviderKey(ProviderKind.PICUS_REMOTE, operator),
                new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, operator), RankingTier.PICUS_REMOTE, GeographicArea.REMOTE,
                Optional.empty(), OptionalLong.of(0), Set.of(DeliveryMode.REMOTE), Optional.empty(), first.offer().availability(), List.of(), List.of("Fixture contrattuale"));
        fullSearch(List.of(), List.of(remote));
        assertThrows(LifecycleConflictException.class, () -> lifecycle.rejectRequest(first.requestId(), expected(), LifecycleReason.NO_SUITABLE_PROVIDER, true));
    }
    @Test void acceptedAssignmentCannotBeRefusedEvenWithAnEmptySearchResult() {
        fullSearch(List.of(), List.of());
        assertThrows(LifecycleConflictException.class, () -> lifecycle.rejectRequest(first.requestId(), expected(), LifecycleReason.NO_SUITABLE_PROVIDER, true));
        assertEquals(ProposalStatus.ACCEPTED, proposals.getProposal(first.assignment().id()).status());
    }
    private void fullSearch(List<ProviderCandidateDto> candidates, List<ProviderCandidateDto> remote) {
        MatchingService target = AopTestUtils.getUltimateTargetObject(matching);
        doReturn(new MatchingResult(first.requestId(), first.measureId(), Instant.now(), candidates, remote, Set.of(), true))
                .when(target).findCandidates(first.requestId());
    }
}
