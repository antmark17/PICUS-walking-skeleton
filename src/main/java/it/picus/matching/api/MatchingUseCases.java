package it.picus.matching.api;

import java.util.UUID;

public interface MatchingUseCases {
    /** Solo Banco, richiesta in elaborazione; nessuna assegnazione o rifiuto automatico. */
    MatchingResult findCandidates(UUID requestId);
}
