package it.picus.matching.application;

import it.picus.identity.api.ProviderAccountLookup;
import it.picus.catalog.api.MeasureLookup;
import it.picus.catalog.api.MeasureUnavailableException;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.matching.api.*;
import it.picus.matching.domain.*;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.domain.RequestStatus;
import it.picus.territory.api.TerritoryLookup;
import java.time.Clock;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MatchingService implements MatchingUseCases {
    private final CurrentActorProvider actors;
    private final RequestUseCases requests;
    private final MeasureLookup measures;
    private final TerritoryLookup territories;
    private final List<ProviderCandidateSource> sources;
    private final ObjectProvider<ProviderWorkloadLookup> workloads;
    private final ObjectProvider<SearchAttemptLookup> attempts;
    private final ProviderRankingPolicy policy;
    private final Clock clock;
    private final ProviderAccountLookup accounts;
    public MatchingService(CurrentActorProvider actors, RequestUseCases requests, MeasureLookup measures,
            TerritoryLookup territories, List<ProviderCandidateSource> sources,
            ObjectProvider<ProviderWorkloadLookup> workloads, ObjectProvider<SearchAttemptLookup> attempts,
            ProviderRankingPolicy policy, @Qualifier("matchingClock") Clock clock,
            ProviderAccountLookup accounts) {
        this.actors = actors; this.requests = requests; this.measures = measures; this.territories = territories;
        this.accounts = accounts; this.sources = List.copyOf(sources); this.workloads = workloads; this.attempts = attempts; this.policy = policy; this.clock = clock;
    }

    private boolean canRespond(ProviderSupply supply) {
        return supply.recipient().type() == ProposalRecipient.Type.OPT_ORGANIZATION
                ? accounts.organizationHasActiveAccount(supply.recipient().id())
                : accounts.operatorHasActiveAccount(supply.recipient().id());
    }
    private String canonicalTown(String code) { return Objects.requireNonNullElse(territories.canonicalCode(code), code); }

    private ProviderSupply canonical(ProviderSupply s) {
        return new ProviderSupply(s.offerId(), s.offerVersion(), s.provider(), s.recipient(), s.measureId(),
                s.municipalityCode().map(this::canonicalTown), s.active(), s.approved(), s.modes(), s.venue(),
                s.availability(), s.unavailability());
    }

    @Override public MatchingResult findCandidates(UUID requestId) {
        if (Objects.requireNonNull(actors.currentActor(), "currentActor").role() != ActorRole.BANCO) {
            throw new AccessDeniedException("Ricerca erogatori riservata al Banco");
        }
        var request = requests.getForBanco(Objects.requireNonNull(requestId, "requestId"));
        if (request.status() != RequestStatus.IN_ELABORAZIONE) throw new MatchingPreconditionException("Prendere in carico la richiesta prima della ricerca");
        UUID measureId = request.measureId().orElseThrow(() -> new MatchingPreconditionException("Richiesta storica da associare esplicitamente al catalogo"));
        var measure = measures.findById(measureId).filter(value -> value.active()).orElseThrow(MeasureUnavailableException::new);
        String requesterCode = territories.findOptMunicipalityCode(request.organizationId())
                .orElseThrow(() -> new MatchingPreconditionException("Comune della OPT richiedente da configurare"));
        if (territories.findMunicipality(requesterCode).isEmpty()) throw new MatchingPreconditionException("Comune richiedente non registrato");
        requesterCode = canonicalTown(requesterCode);
        Set<String> neighbors = territories.adjacentCodes(requesterCode);
        String requester = requesterCode;
        var searchedAt = clock.instant();
        var missing = EnumSet.noneOf(MatchingDependency.class);
        var byKind = new EnumMap<ProviderKind, ProviderCandidateSource>(ProviderKind.class);
        for (ProviderCandidateSource source : sources) {
            ProviderKind kind = Objects.requireNonNull(source.kind(), "Tipo fonte erogatori mancante");
            if (byKind.putIfAbsent(kind, source) != null) throw new IllegalStateException("Piu fonti configurate per lo stesso tipo di erogatore");
        }
        var supplies = new ArrayList<ProviderSupply>();
        for (ProviderKind kind : ProviderKind.values()) {
            if (kind == ProviderKind.PICUS_REMOTE && !measure.remoteAllowed()) continue;
            ProviderCandidateSource source = byKind.get(kind);
            if (source == null) {
                missing.add(switch (kind) {
                    case OPT -> MatchingDependency.OPT_OFFERS;
                    case PROGRAM_OPERATOR -> MatchingDependency.PROGRAM_OPERATOR_OFFERS;
                    case PICUS_REMOTE -> MatchingDependency.PICUS_REMOTE_OFFERS;
                });
                continue;
            }
            for (ProviderSupply supply : Objects.requireNonNull(source.findForMeasure(measureId), "Risposta fonte erogatori mancante")) {
                if (supply.provider().kind() != kind) throw new IllegalStateException("Tipo erogatore diverso dalla fonte dichiarata");
                if (kind != ProviderKind.PICUS_REMOTE && (supply.municipalityCode().isEmpty()
                        || territories.findMunicipality(supply.municipalityCode().get()).isEmpty())) continue;
                // Una richiesta deve essere indirizzata a un erogatore distinto dalla OPT richiedente.
                if (kind == ProviderKind.OPT && supply.provider().id().equals(request.organizationId())) continue;
                supplies.add(canonical(supply));
            }
        }
        var seen = new HashSet<ProviderKey>();
        for (ProviderSupply supply : supplies) {
            if (!seen.add(supply.provider())) throw new IllegalStateException("Piu offerte correnti per lo stesso erogatore e misura");
        }
        ProviderWorkloadLookup workloadLookup = workloads.getIfAvailable();
        Set<ProviderKey> keys = supplies.stream().map(ProviderSupply::provider).collect(Collectors.toUnmodifiableSet());
        Map<ProviderKey, Long> load = workloadLookup == null ? Map.of()
                : Objects.requireNonNull(workloadLookup.activeAssignedAppointments(keys, searchedAt), "Carico non restituito");
        SearchAttemptLookup attemptLookup = attempts.getIfAvailable();
        Set<ProviderKey> excluded = attemptLookup == null ? Set.of()
                : Set.copyOf(Objects.requireNonNull(attemptLookup.excludedInCurrentCycle(requestId), "Storico tentativi non restituito"));
        if (attemptLookup == null) missing.add(MatchingDependency.SEARCH_ATTEMPTS);
        var inputs = supplies.stream().map(supply -> new RankableProvider(supply,
                load.get(supply.provider()) == null ? OptionalLong.empty() : OptionalLong.of(load.get(supply.provider())))).toList();
        var active = inputs.stream().filter(input -> canRespond(input.supply())).toList();
        var ranked = policy.rank(measureId, measure.remoteAllowed(), requester, neighbors, active, excluded);
        // Chi ha perso l'account e segnalato a parte, solo se altrimenti sarebbe stato candidabile.
        var revoked = policy.rank(measureId, measure.remoteAllowed(), requester, neighbors,
                inputs.stream().filter(input -> !canRespond(input.supply())).toList(), excluded);
        var excludedForAccount = Stream.concat(revoked.candidates().stream(), revoked.remoteFallback().stream())
                .map(ProviderCandidateDto::provider).toList();
        boolean loadOrderComplete = workloadLookup != null && ranked.loadOrderingComplete();
        if (!loadOrderComplete) missing.add(MatchingDependency.PROVIDER_WORKLOAD);
        return new MatchingResult(requestId, measureId, searchedAt, ranked.candidates(), ranked.remoteFallback(), missing, loadOrderComplete, excludedForAccount);
    }
}
