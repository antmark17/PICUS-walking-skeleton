package it.picus.requests.api;

import it.picus.matching.api.ProviderKey;
import java.util.Map;
import java.util.UUID;

/** Sola lettura aggregata: chi ha in carico (o ha concluso) ogni richiesta, se qualcuno l'ha accettata. */
public interface ServingProviderLookup {
    Map<UUID, ProviderKey> servingProviders();
}
