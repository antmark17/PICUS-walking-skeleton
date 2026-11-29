package it.picus.providers.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record ProfessionalOfferCommand(UUID measureId, String municipalityCode,
        Set<DeliveryMode> modes, String venue, List<WeeklyAvailability> availability,
        List<UnavailabilityPeriod> unavailability) {
    public ProfessionalOfferCommand {
        modes = modes == null ? Set.of() : Set.copyOf(modes);
        availability = availability == null ? List.of() : List.copyOf(availability);
        unavailability = unavailability == null ? List.of() : List.copyOf(unavailability);
        municipalityCode = municipalityCode == null ? null : municipalityCode.strip();
    }
}
