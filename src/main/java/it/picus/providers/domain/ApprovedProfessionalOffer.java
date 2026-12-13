package it.picus.providers.domain;

import it.picus.providers.api.*;
import java.time.Instant;
import java.util.*;

/** Versione professionale approvata preservata durante una proposta di modifica. */
public record ApprovedProfessionalOffer(String municipalityCode, Set<DeliveryMode> modes, String venue,
        List<WeeklyAvailability> availability, List<UnavailabilityPeriod> unavailability,
        Instant submittedAt, Instant decidedAt, String decidedBy) {
    public ApprovedProfessionalOffer {
        municipalityCode = municipalityCode == null ? "" : municipalityCode.strip().toUpperCase(Locale.ROOT);
        if (modes == null || modes.isEmpty()) throw new IllegalArgumentException("Modalita approvate mancanti");
        modes = Set.copyOf(modes);
        venue = venue == null ? "" : venue.strip();
        availability = AvailabilityRules.normalizeWeekly(availability);
        unavailability = AvailabilityRules.normalizeExceptions(unavailability);
        Objects.requireNonNull(submittedAt, "submittedAt");
        Objects.requireNonNull(decidedAt, "decidedAt");
        if (decidedBy == null || decidedBy.isBlank()) throw new IllegalArgumentException("Autore approvazione mancante");
        decidedBy = decidedBy.strip();
    }

    static ApprovedProfessionalOffer from(ProfessionalOffer offer) {
        if (offer.status() != ProviderOfferStatus.APPROVED) {
            throw new IllegalArgumentException("L'offerta non e approvata");
        }
        return new ApprovedProfessionalOffer(offer.municipalityCode(), offer.modes(), offer.venue(),
                offer.availability(), offer.unavailability(), offer.submittedAt(), offer.decidedAt(), offer.decidedBy());
    }
}
