package it.picus.providers.api;

import java.util.Optional;
import java.util.UUID;

public interface ProfessionalOfferSelectionLookup {
    Optional<ProfessionalOfferView> lockEligible(UUID offerId);
    void lockCalendar(UUID operatorId);
}
