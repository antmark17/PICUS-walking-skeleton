package it.picus.providers.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Identita OPT, stato e autore non arrivano dal chiamante. */
public record ProviderOfferCommand(UUID measureId, Set<DeliveryMode> modes, String venue,
                                   List<WeeklyAvailability> availability, List<UnavailabilityPeriod> unavailability) {
    public ProviderOfferCommand {
        modes = modes == null ? Set.of() : Set.copyOf(modes);
        availability = availability == null ? List.of() : List.copyOf(availability);
        unavailability = unavailability == null ? List.of() : List.copyOf(unavailability);
    }
}
