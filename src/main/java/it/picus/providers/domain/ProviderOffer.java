package it.picus.providers.domain;

import it.picus.providers.api.*;
import java.time.Instant;
import java.util.*;

public record ProviderOffer(UUID id, UUID organizationId, UUID measureId, Set<DeliveryMode> modes,
        String venue, List<WeeklyAvailability> availability, List<UnavailabilityPeriod> unavailability,
        ProviderOfferStatus status, Instant submittedAt, Instant decidedAt, String decidedBy,
        OfferReviewReason reason, Long version, Long approvedContentVersion, ApprovedProviderOffer approvedVersion) {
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
        if (approvedContentVersion != null && approvedContentVersion < 0) {
            throw new IllegalArgumentException("Versione approvata non valida");
        }
        if (status == ProviderOfferStatus.APPROVED && approvedContentVersion == null) {
            approvedContentVersion = version;
        }
        if (approvedVersion != null && status != ProviderOfferStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Versione approvata separata ammessa solo durante una revisione");
        }
        if (approvedVersion != null && approvedContentVersion == null) {
            throw new IllegalArgumentException("Identificativo della versione approvata mancante");
        }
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
                ProviderOfferStatus.PENDING_APPROVAL, now, null, null, null, null, null, null);
    }

    public ProviderOffer resubmit(Set<DeliveryMode> modes, String venue, List<WeeklyAvailability> weekly,
            List<UnavailabilityPeriod> exceptions, Instant now) {
        ApprovedProviderOffer preserved = status == ProviderOfferStatus.APPROVED
                ? ApprovedProviderOffer.from(this) : approvedVersion;
        var next = new ProviderOffer(id, organizationId, measureId, modes, venue, weekly, exceptions,
                ProviderOfferStatus.PENDING_APPROVAL, now, null, null, null, version, approvedContentVersion, preserved);
        if ((status == ProviderOfferStatus.APPROVED || status == ProviderOfferStatus.PENDING_APPROVAL)
                && sameDetails(next)) return this;
        return next;
    }

    public ProviderOffer decide(ProviderOfferStatus target, String username, OfferReviewReason reason, Instant now) {
        if (target == ProviderOfferStatus.PENDING_APPROVAL
                || (target != ProviderOfferStatus.SUSPENDED && status != ProviderOfferStatus.PENDING_APPROVAL)) {
            throw new ProviderOfferConflictException("Transizione offerta non consentita");
        }
        if (target == ProviderOfferStatus.SUSPENDED && status == ProviderOfferStatus.SUSPENDED) return this;
        if (target == ProviderOfferStatus.REJECTED && approvedVersion != null) {
            return restoreApproved(version);
        }
        if (target == ProviderOfferStatus.SUSPENDED && approvedVersion != null) {
            return new ProviderOffer(id, organizationId, measureId, approvedVersion.modes(), approvedVersion.venue(),
                    approvedVersion.availability(), approvedVersion.unavailability(), target,
                    approvedVersion.submittedAt(), now, username, reason, version, approvedContentVersion, null);
        }
        Long nextApprovedContentVersion = target == ProviderOfferStatus.APPROVED
                ? Long.valueOf(version == null ? 0L : version + 1L) : approvedContentVersion;
        return new ProviderOffer(id, organizationId, measureId, modes, venue, availability, unavailability,
                target, submittedAt, now, username, reason, version, nextApprovedContentVersion, null);
    }

    public boolean hasApprovedVersion() {
        return status == ProviderOfferStatus.APPROVED || approvedVersion != null;
    }

    public Optional<ProviderOffer> approvedForSelection() {
        if (status == ProviderOfferStatus.APPROVED) return Optional.of(selectionCopy());
        return approvedVersion == null ? Optional.empty() : Optional.of(restoreApproved(approvedContentVersion));
    }

    private ProviderOffer restoreApproved(Long restoredVersion) {
        return new ProviderOffer(id, organizationId, measureId, approvedVersion.modes(), approvedVersion.venue(),
                approvedVersion.availability(), approvedVersion.unavailability(), ProviderOfferStatus.APPROVED,
                approvedVersion.submittedAt(), approvedVersion.decidedAt(), approvedVersion.decidedBy(), null,
                restoredVersion, approvedContentVersion, null);
    }

    private ProviderOffer selectionCopy() {
        return new ProviderOffer(id, organizationId, measureId, modes, venue, availability, unavailability,
                status, submittedAt, decidedAt, decidedBy, reason, approvedContentVersion,
                approvedContentVersion, null);
    }

    private boolean sameDetails(ProviderOffer other) {
        return modes.equals(other.modes) && venue.equals(other.venue)
                && availability.equals(other.availability) && unavailability.equals(other.unavailability);
    }
}
