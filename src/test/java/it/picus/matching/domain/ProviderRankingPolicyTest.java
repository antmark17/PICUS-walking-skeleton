package it.picus.matching.domain;

import it.picus.matching.api.*;
import it.picus.providers.api.*;
import java.time.*;
import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class ProviderRankingPolicyTest {
    private final ProviderRankingPolicy policy = new ProviderRankingPolicy();
    private static final UUID MEASURE = UUID.fromString("77000000-0000-4000-8000-000000000001");

    @Test void ranksByGeographyThenProviderTypeAndKeepsRemoteSeparate() {
        var optLocal = candidate(5, ProviderKind.OPT, "HOME", 90);
        var operatorLocal = candidate(4, ProviderKind.PROGRAM_OPERATOR, "NEIGHBOR", 20);
        var optOther = candidate(3, ProviderKind.OPT, "FAR", 0);
        var operatorOther = candidate(2, ProviderKind.PROGRAM_OPERATOR, "FAR", 0);
        var remote = candidate(1, ProviderKind.PICUS_REMOTE, null, 0);
        var result = rank(List.of(remote, operatorOther, optOther, operatorLocal, optLocal), Set.of());
        assertEquals(List.of(optLocal.supply().provider(), operatorLocal.supply().provider(),
                        operatorOther.supply().provider(), optOther.supply().provider()),
                result.candidates().stream().map(ProviderCandidateDto::provider).toList());
        assertEquals(RankingTier.PICUS_REMOTE, result.remoteFallback().getFirst().tier());
        assertTrue(result.loadOrderingComplete());
    }
    @Test void sameTownOperatorWithOneAppointmentBeatsNeighbouringOptWithFive() {
        var neighbourOpt = candidate(1, ProviderKind.OPT, "NEIGHBOR", 5);
        var homeOperator = candidate(2, ProviderKind.PROGRAM_OPERATOR, "HOME", 1);
        var result = rank(List.of(neighbourOpt, homeOperator), Set.of()).candidates();
        assertEquals(homeOperator.supply().provider(), result.getFirst().provider());
        assertEquals(RankingTier.LOCAL_PROGRAM_OPERATOR, result.getFirst().tier());
        assertEquals(ProviderRankingPolicy.Criterion.TERRITORY, ProviderRankingPolicy.decidedBy(result.get(0), result.get(1), true));
    }
    @Test void typeThenWorkloadNeverOvertakeTerritory() {
        var homeOptBusy = candidate(1, ProviderKind.OPT, "HOME", 50);
        var homeOperatorBusy = candidate(2, ProviderKind.PROGRAM_OPERATOR, "HOME", 60);
        var neighbourOperatorFree = candidate(3, ProviderKind.PROGRAM_OPERATOR, "NEIGHBOR", 0);
        var homeOptFree = candidate(4, ProviderKind.OPT, "HOME", 2);
        var result = rank(List.of(neighbourOperatorFree, homeOptBusy, homeOptFree, homeOperatorBusy), Set.of()).candidates();
        assertEquals(List.of(homeOperatorBusy.supply().provider(), homeOptFree.supply().provider(),
                        homeOptBusy.supply().provider(), neighbourOperatorFree.supply().provider()),
                result.stream().map(ProviderCandidateDto::provider).toList());
        assertEquals(ProviderRankingPolicy.Criterion.PROVIDER_TYPE, ProviderRankingPolicy.decidedBy(result.get(0), result.get(1), true));
        assertEquals(ProviderRankingPolicy.Criterion.WORKLOAD, ProviderRankingPolicy.decidedBy(result.get(1), result.get(2), true));
        assertTrue(RankingTier.LOCAL_PROGRAM_OPERATOR.priority() < RankingTier.LOCAL_OPT.priority());
    }
    @Test void sameMunicipalityPrecedesNeighborThenLoadAndStableIdBreakTies() {
        var sameHighLoad = candidate(4, ProviderKind.OPT, "HOME", 99);
        var neighbor = candidate(1, ProviderKind.OPT, "NEIGHBOR", 0);
        var sameLowB = candidate(3, ProviderKind.OPT, "HOME", 2);
        var sameLowA = candidate(2, ProviderKind.OPT, "HOME", 2);
        var input = List.of(sameHighLoad, neighbor, sameLowB, sameLowA);
        var result = rank(input, Set.of());
        assertEquals(List.of(sameLowA.supply().provider(), sameLowB.supply().provider(), sameHighLoad.supply().provider(), neighbor.supply().provider()),
                result.candidates().stream().map(ProviderCandidateDto::provider).toList());
        var reverse = new ArrayList<>(input); Collections.reverse(reverse);
        assertEquals(result, rank(reverse, Set.of()));
    }
    @Test void onlyDirectNeighborsAreLocalAndNoDistanceIsInventedForOthers() {
        var farther = candidate(1, ProviderKind.OPT, "NEIGHBOR-OF-NEIGHBOR", 0);
        var result = rank(List.of(farther), Set.of());
        assertEquals(RankingTier.OTHER_OPT, result.candidates().getFirst().tier());
        assertEquals(GeographicArea.OTHER_MUNICIPALITY, result.candidates().getFirst().area());
    }
    @Test void excludesInactiveUnapprovedWrongMeasureAndPreviouslyDeclinedProvider() {
        var active = candidate(1, ProviderKind.OPT, "HOME", 0);
        var base = candidate(2, ProviderKind.OPT, "HOME", 0).supply();
        var inactive = change(base, false, true, MEASURE, base.recipient(), base.municipalityCode(), base.availability());
        var unapproved = change(base, true, false, MEASURE, base.recipient(), base.municipalityCode(), base.availability());
        var wrongMeasure = change(base, true, true, UUID.randomUUID(), base.recipient(), base.municipalityCode(), base.availability());
        assertTrue(rank(List.of(active, loaded(inactive, 0), loaded(unapproved, 0), loaded(wrongMeasure, 0)),
                Set.of(active.supply().provider())).candidates().isEmpty());
        var changedOfferId = new ProviderSupply(UUID.randomUUID(), 5, active.supply().provider(), active.supply().recipient(), MEASURE,
                Optional.of("HOME"), true, true, active.supply().modes(), active.supply().venue(), active.supply().availability(), List.of());
        assertTrue(rank(List.of(loaded(changedOfferId, 0)), Set.of(active.supply().provider())).candidates().isEmpty());
    }
    @Test void doesNotOfferRemoteForIncompatibleMeasureOrWithoutRemoteMode() {
        var remote = candidate(1, ProviderKind.PICUS_REMOTE, null, 0);
        var result = policy.rank(MEASURE, false, "HOME", Set.of("NEIGHBOR"), List.of(remote), Set.of());
        assertTrue(result.remoteFallback().isEmpty());
        var base = remote.supply();
        var inPersonCentre = new ProviderSupply(base.offerId(), 0, base.provider(), base.recipient(), MEASURE, Optional.empty(), true, true,
                Set.of(DeliveryMode.IN_PERSON), Optional.of("Sede"), base.availability(), List.of());
        assertTrue(rank(List.of(loaded(inPersonCentre, 0)), Set.of()).remoteFallback().isEmpty());
    }
    @Test void refusesMissingAvailabilityTerritoryAndMisroutedRecipients() {
        var base = candidate(1, ProviderKind.OPT, "HOME", 0).supply();
        var wrongRecipient = new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, base.provider().id());
        assertTrue(rank(List.of(loaded(change(base, true, true, MEASURE, base.recipient(), Optional.empty(), base.availability()), 0),
                loaded(change(base, true, true, MEASURE, base.recipient(), base.municipalityCode(), List.of()), 0),
                loaded(change(base, true, true, MEASURE, wrongRecipient, base.municipalityCode(), base.availability()), 0)), Set.of()).candidates().isEmpty());
    }
    @Test void unavailableLoadIsNotZeroAndProvisionalOrderingRemainsTransitive() {
        var a = candidate(1, ProviderKind.OPT, "HOME", 80);
        var b = candidate(2, ProviderKind.OPT, "HOME", 0);
        var c = new RankableProvider(candidate(3, ProviderKind.OPT, "HOME", 1).supply(), OptionalLong.empty());
        var result = rank(List.of(c, b, a), Set.of());
        assertFalse(result.loadOrderingComplete());
        assertEquals(List.of(a.supply().provider(), b.supply().provider(), c.supply().provider()), result.candidates().stream().map(ProviderCandidateDto::provider).toList());
        assertTrue(result.candidates().getLast().activeAppointmentLoad().isEmpty());
        assertTrue(result.candidates().getFirst().eligibilityReasons().stream().anyMatch(reason -> reason.contains("provvisorio")));
        assertThrows(IllegalArgumentException.class, () -> new RankableProvider(a.supply(), OptionalLong.of(-1)));
    }
    @Test void explicitZeroLoadIsValidAndListsAreImmutable() {
        var result = rank(List.of(candidate(1, ProviderKind.OPT, "HOME", 0)), Set.of());
        assertTrue(result.loadOrderingComplete());
        assertEquals(0, result.candidates().getFirst().activeAppointmentLoad().orElseThrow());
        assertThrows(UnsupportedOperationException.class, () -> result.candidates().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.candidates().getFirst().availability().clear());
    }

    @ParameterizedTest(name = "scenario {index}: rank {0} versus {1}")
    @MethodSource("twentyFiveDeterministicRankingScenarios")
    void appliesGeographyThenProviderTypeInTwentyFiveDeterministicScenarios(int leftRank, int rightRank) {
        var left = candidateForRank(100 + leftRank, leftRank);
        var right = candidateForRank(200 + rightRank, rightRank);

        var result = rank(List.of(right, left), Set.of());

        var expectedFirst = leftRank <= rightRank ? left.supply().provider() : right.supply().provider();
        assertEquals(expectedFirst, result.candidates().getFirst().provider());
        assertEquals(result, rank(List.of(left, right), Set.of()), "L'ordine non deve dipendere dall'input");
    }

    static Stream<Arguments> twentyFiveDeterministicRankingScenarios() {
        return IntStream.range(0, 5).boxed().flatMap(left ->
                IntStream.range(0, 5).mapToObj(right -> Arguments.of(left, right)));
    }

    private RankableProvider candidateForRank(int number, int rank) {
        return switch (rank) {
            case 0 -> candidate(number, ProviderKind.PROGRAM_OPERATOR, "HOME", 0);
            case 1 -> candidate(number, ProviderKind.OPT, "HOME", 0);
            case 2 -> candidate(number, ProviderKind.PROGRAM_OPERATOR, "NEIGHBOR", 0);
            case 3 -> candidate(number, ProviderKind.OPT, "NEIGHBOR", 0);
            case 4 -> candidate(number, ProviderKind.PROGRAM_OPERATOR, "FAR", 0);
            default -> throw new IllegalArgumentException("Rank di test non valido");
        };
    }

    private RankingOutcome rank(List<RankableProvider> providers, Set<ProviderKey> excluded) {
        return policy.rank(MEASURE, true, "HOME", Set.of("NEIGHBOR"), providers, excluded);
    }
    private RankableProvider candidate(int number, ProviderKind kind, String code, long load) {
        UUID id = UUID.fromString("99000000-0000-4000-8000-" + String.format(Locale.ROOT, "%012d", number));
        var recipient = new ProposalRecipient(kind == ProviderKind.OPT ? ProposalRecipient.Type.OPT_ORGANIZATION
                : ProposalRecipient.Type.PROGRAM_OPERATOR, id);
        return loaded(new ProviderSupply(UUID.nameUUIDFromBytes(("offer-" + number).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                0, new ProviderKey(kind, id), recipient, MEASURE, Optional.ofNullable(code), true, true,
                Set.of(kind == ProviderKind.PICUS_REMOTE ? DeliveryMode.REMOTE : DeliveryMode.IN_PERSON),
                kind == ProviderKind.PICUS_REMOTE ? Optional.empty() : Optional.of("Sede demo"),
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of()), load);
    }
    private RankableProvider loaded(ProviderSupply supply, long load) { return new RankableProvider(supply, OptionalLong.of(load)); }
    private ProviderSupply change(ProviderSupply value, boolean active, boolean approved, UUID measure,
            ProposalRecipient recipient, Optional<String> code, List<WeeklyAvailability> weekly) {
        return new ProviderSupply(value.offerId(), value.offerVersion(), value.provider(), recipient, measure, code,
                active, approved, value.modes(), value.venue(), weekly, value.unavailability());
    }
}
