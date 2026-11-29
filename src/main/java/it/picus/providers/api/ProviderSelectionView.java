package it.picus.providers.api;

import it.picus.matching.api.*;
import java.util.*;

public record ProviderSelectionView(UUID offerId, long offerVersion, ProviderKey provider,
        ProposalRecipient recipient, UUID measureId, Optional<String> municipalityCode,
        Set<DeliveryMode> modes, Optional<String> venue, List<WeeklyAvailability> availability,
        List<UnavailabilityPeriod> unavailability) {
    public ProviderSelectionView {
        Objects.requireNonNull(offerId); Objects.requireNonNull(provider); Objects.requireNonNull(recipient);
        Objects.requireNonNull(measureId); municipalityCode = Objects.requireNonNull(municipalityCode);
        modes = Set.copyOf(modes); venue = Objects.requireNonNull(venue);
        availability = List.copyOf(availability); unavailability = List.copyOf(unavailability);
    }
}
