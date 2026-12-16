package it.picus.matching.api;

import java.time.Instant;
import java.util.*;

/** Un elenco vuoto con dipendenze mancanti non dimostra l'esaurimento delle alternative. */
public record MatchingResult(UUID requestId, UUID measureId, Instant searchedAt,
        List<ProviderCandidateDto> candidates, List<ProviderCandidateDto> remoteFallback,
        Set<MatchingDependency> missingDependencies, boolean loadOrderingComplete,
        List<ProviderKey> excludedForAccount) {
    public MatchingResult {
        candidates = List.copyOf(candidates); remoteFallback = List.copyOf(remoteFallback);
        missingDependencies = Set.copyOf(missingDependencies);
        excludedForAccount = List.copyOf(excludedForAccount);
    }

    public MatchingResult(UUID requestId, UUID measureId, Instant searchedAt, List<ProviderCandidateDto> candidates,
            List<ProviderCandidateDto> remoteFallback, Set<MatchingDependency> missingDependencies,
            boolean loadOrderingComplete) {
        this(requestId, measureId, searchedAt, candidates, remoteFallback, missingDependencies, loadOrderingComplete, List.of());
    }
    public boolean complete() { return missingDependencies.isEmpty() && loadOrderingComplete; }
}
