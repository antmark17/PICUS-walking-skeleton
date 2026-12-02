package it.picus.providers.api;

import it.picus.matching.api.ProviderKind;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public record ProfessionalOfferView(UUID id, ProviderKind kind, UUID operatorId, UUID measureId,
        Optional<String> municipalityCode, Set<DeliveryMode> modes, Optional<String> venue,
        List<WeeklyAvailability> availability, List<UnavailabilityPeriod> unavailability,
        ProviderOfferStatus status, boolean eligible, long version, Instant submittedAt,
        Optional<Instant> decidedAt, Optional<String> decidedBy, Optional<OfferReviewReason> reason) {
    public ProfessionalOfferView {
        modes = Set.copyOf(modes);
        availability = List.copyOf(availability);
        unavailability = List.copyOf(unavailability);
    }
}
