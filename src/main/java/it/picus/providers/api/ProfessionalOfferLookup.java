package it.picus.providers.api;

import it.picus.matching.api.ProviderKind;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfessionalOfferLookup {
    List<ProfessionalOfferView> findEligibleForMeasure(UUID measureId, ProviderKind kind);
    Optional<ProfessionalOfferView> findEligibleById(UUID offerId);
}
