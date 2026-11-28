package it.picus.providers.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port interno per matching: solo offerte approvate e ancora compatibili. */
public interface ProviderOfferLookup {
    List<ProviderOfferView> findEligibleForMeasure(UUID measureId);
    Optional<ProviderOfferView> findEligibleById(UUID offerId);
}
