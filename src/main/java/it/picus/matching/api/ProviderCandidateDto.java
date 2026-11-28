package it.picus.matching.api;

import it.picus.providers.api.*;
import java.util.*;

public record ProviderCandidateDto(UUID offerId, long offerVersion, ProviderKey provider, ProposalRecipient recipient,
        RankingTier tier, GeographicArea area, Optional<String> municipalityCode, OptionalLong activeAppointmentLoad,
        Set<DeliveryMode> modes, Optional<String> venue, List<WeeklyAvailability> availability,
        List<UnavailabilityPeriod> unavailability, List<String> eligibilityReasons) {
    public ProviderCandidateDto {
        modes = Set.copyOf(modes); availability = List.copyOf(availability);
        unavailability = List.copyOf(unavailability); eligibilityReasons = List.copyOf(eligibilityReasons);
        Objects.requireNonNull(activeAppointmentLoad, "activeAppointmentLoad");
    }
}
