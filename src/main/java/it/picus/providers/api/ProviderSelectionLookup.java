package it.picus.providers.api;

import it.picus.matching.api.ProviderKey;
import java.util.Optional;
import java.util.UUID;

public interface ProviderSelectionLookup {
    Optional<ProviderSelectionView> lockEligible(UUID offerId, ProviderKey expectedProvider);
}
