package it.picus.matching.application;

import it.picus.matching.api.ProviderKey;
import java.util.Set;
import java.util.UUID;

/** Port verso lo storico proposte: rifiuti e indisponibilita del ciclo corrente. */
public interface SearchAttemptLookup {
    Set<ProviderKey> excludedInCurrentCycle(UUID requestId);
}
