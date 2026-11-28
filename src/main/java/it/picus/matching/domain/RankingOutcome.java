package it.picus.matching.domain;

import it.picus.matching.api.ProviderCandidateDto;
import java.util.List;

public record RankingOutcome(List<ProviderCandidateDto> candidates, List<ProviderCandidateDto> remoteFallback,
                             boolean loadOrderingComplete) {
    public RankingOutcome { candidates = List.copyOf(candidates); remoteFallback = List.copyOf(remoteFallback); }
}
