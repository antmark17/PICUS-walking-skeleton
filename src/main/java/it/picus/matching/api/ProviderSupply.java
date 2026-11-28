package it.picus.matching.api;

import it.picus.providers.api.*;
import java.util.*;

/** Offerta candidata normalizzata da un adapter reale di identita/offerta. */
public record ProviderSupply(UUID offerId, long offerVersion, ProviderKey provider, ProposalRecipient recipient,
        UUID measureId, Optional<String> municipalityCode, boolean active, boolean approved,
        Set<DeliveryMode> modes, Optional<String> venue, List<WeeklyAvailability> availability,
        List<UnavailabilityPeriod> unavailability) {
    public ProviderSupply {
        Objects.requireNonNull(offerId, "offerId"); Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(recipient, "recipient"); Objects.requireNonNull(measureId, "measureId");
        Objects.requireNonNull(municipalityCode, "municipalityCode"); Objects.requireNonNull(venue, "venue");
        if (offerVersion < 0) throw new IllegalArgumentException("Versione offerta non valida");
        modes = Set.copyOf(modes); availability = List.copyOf(availability); unavailability = List.copyOf(unavailability);
    }
}
