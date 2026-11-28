package it.picus.providers.domain;

import it.picus.providers.api.*;
import java.time.Instant;
import java.util.*;

public record ProviderOffer(UUID id, UUID organizationId, UUID measureId, Set<DeliveryMode> modes,
        String venue, List<WeeklyAvailability> availability, List<UnavailabilityPeriod> unavailability,
        ProviderOfferStatus status, Instant submittedAt, Instant decidedAt, String decidedBy,
        OfferReviewReason reason, Long version) {
    public ProviderOffer {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(organizationId, "organizationId");
        Objects.requireNonNull(measureId, "measureId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(submittedAt, "submittedAt");
        if (modes == null || modes.isEmpty()) throw new IllegalArgumentException("Modalita obbligatoria");
        modes = Set.copyOf(modes);
        venue = venue == null ? "" : venue.strip();
        if (venue.length() > 255 || (modes.contains(DeliveryMode.IN_PERSON) && venue.isEmpty())) {
            throw new IllegalArgumentException("Luogo obbligatorio in presenza, massimo 255 caratteri");
        }
        availability = AvailabilityRules.normalizeWeekly(availability);
        unavailability = AvailabilityRules.normalizeExceptions(unavailability);
        if (version != null && version < 0) throw new IllegalArgumentException("Versione non valida");
        if (status == ProviderOfferStatus.PENDING_APPROVAL) {
            if (decidedAt != null || decidedBy != null || reason != null) throw new IllegalArgumentException("Offerta ancora da approvare");
        } else {
            if (decidedAt == null || decidedBy == null || decidedBy.isBlank()) throw new IllegalArgumentException("Decisione priva di autore o data");
            if (status == ProviderOfferStatus.APPROVED ? reason != null : reason == null) {
                throw new IllegalArgumentException("Motivazione incoerente con lo stato");
            }
        }
    }

    public static ProviderOffer submit(UUID organizationId, UUID measureId, Set<DeliveryMode> modes,
            String venue, List<WeeklyAvailability> weekly, List<UnavailabilityPeriod> exceptions, Instant now) {
        return new ProviderOffer(UUID.randomUUID(), organizationId, measureId, modes, venue, weekly, exceptions,
                ProviderOfferStatus.PENDING_APPROVAL, now, null, null, null, null);
    }

    public ProviderOffer resubmit(Set<DeliveryMode> modes, String venue, List<WeeklyAvailability> weekly,
            List<UnavailabilityPeriod> exceptions, Instant now) {
        var next = new ProviderOffer(id, organizationId, measureId, modes, venue, weekly, exceptions,
                ProviderOfferStatus.PENDING_APPROVAL, now, null, null, null, version);
        if (status == ProviderOfferStatus.PENDING_APPROVAL && this.modes.equals(next.modes)
                && this.venue.equals(next.venue) && availability.equals(next.availability) && unavailability.equals(next.unavailability)) return this;
        return next;
    }

    public ProviderOffer decide(ProviderOfferStatus target, String username, OfferReviewReason reason, Instant now) {
        if (target == ProviderOfferStatus.PENDING_APPROVAL
                || (target != ProviderOfferStatus.SUSPENDED && status != ProviderOfferStatus.PENDING_APPROVAL)) {
            throw new ProviderOfferConflictException("Transizione offerta non consentita");
        }
        if (target == ProviderOfferStatus.SUSPENDED && status == ProviderOfferStatus.SUSPENDED) return this;
        return new ProviderOffer(id, organizationId, measureId, modes, venue, availability, unavailability,
                target, submittedAt, now, username, reason, version);
    }
}
