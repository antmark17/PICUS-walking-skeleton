package it.picus.providers.domain;

import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.*;
import java.time.Instant;
import java.util.*;

public record ProfessionalOffer(UUID id, ProviderKind kind, UUID operatorId, UUID measureId,
        String municipalityCode, Set<DeliveryMode> modes, String venue,
        List<WeeklyAvailability> availability, List<UnavailabilityPeriod> unavailability,
        ProviderOfferStatus status, Instant submittedAt, Instant decidedAt, String decidedBy,
        OfferReviewReason reason, Long version, Long approvedContentVersion, ApprovedProfessionalOffer approvedVersion) {
    public ProfessionalOffer {
        Objects.requireNonNull(id, "id");
        if (kind != ProviderKind.PROGRAM_OPERATOR && kind != ProviderKind.PICUS_REMOTE) {
            throw new IllegalArgumentException("Tipo professionista non valido");
        }
        Objects.requireNonNull(operatorId, "operatorId");
        Objects.requireNonNull(measureId, "measureId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(submittedAt, "submittedAt");
        if (modes == null || modes.isEmpty()) throw new IllegalArgumentException("Modalita obbligatoria");
        modes = Set.copyOf(modes);
        municipalityCode = municipalityCode == null ? "" : municipalityCode.strip().toUpperCase(Locale.ROOT);
        venue = venue == null ? "" : venue.strip();
        if (kind == ProviderKind.PICUS_REMOTE && !modes.equals(Set.of(DeliveryMode.REMOTE))) {
            throw new IllegalArgumentException("Il Centro PICUS eroga esclusivamente da remoto");
        }
        if (kind == ProviderKind.PICUS_REMOTE && !municipalityCode.isEmpty()) {
            throw new IllegalArgumentException("Il Centro PICUS remoto non ha un comune di erogazione");
        }
        if (kind == ProviderKind.PROGRAM_OPERATOR && municipalityCode.isEmpty()) {
            throw new IllegalArgumentException("Comune professionista obbligatorio per il matching territoriale");
        }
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
            if (decidedAt == null || decidedBy == null || decidedBy.isBlank()) throw new IllegalArgumentException("Decisione incompleta");
            if (status == ProviderOfferStatus.APPROVED ? reason != null : reason == null) throw new IllegalArgumentException("Motivazione incoerente");
        }
    }

    public static ProfessionalOffer submit(ProviderKind kind, UUID operatorId, ProfessionalOfferCommand command, Instant now) {
        return new ProfessionalOffer(UUID.randomUUID(), kind, operatorId, command.measureId(), command.municipalityCode(),
                command.modes(), command.venue(), command.availability(), command.unavailability(),
                ProviderOfferStatus.PENDING_APPROVAL, now, null, null, null, null, null, null);
    }

    public ProfessionalOffer resubmit(ProfessionalOfferCommand command, Instant now) {
        if (!measureId.equals(command.measureId())) throw new IllegalArgumentException("La misura dell'offerta non puo cambiare");
        ApprovedProfessionalOffer preserved = status == ProviderOfferStatus.APPROVED
                ? ApprovedProfessionalOffer.from(this) : approvedVersion;
        var next = new ProfessionalOffer(id, kind, operatorId, measureId, command.municipalityCode(), command.modes(),
                command.venue(), command.availability(), command.unavailability(), ProviderOfferStatus.PENDING_APPROVAL,
                now, null, null, null, version, approvedContentVersion, preserved);
        if ((status == ProviderOfferStatus.APPROVED || status == ProviderOfferStatus.PENDING_APPROVAL)
                && sameDetails(next)) return this;
        return next;
    }

    public ProfessionalOffer decide(ProviderOfferStatus target, String username, OfferReviewReason reason, Instant now) {
        if (target == ProviderOfferStatus.PENDING_APPROVAL
                || (target != ProviderOfferStatus.SUSPENDED && status != ProviderOfferStatus.PENDING_APPROVAL)) {
            throw new ProviderOfferConflictException("Transizione offerta non consentita");
        }
        if (target == ProviderOfferStatus.SUSPENDED && status == ProviderOfferStatus.SUSPENDED) return this;
        if (target == ProviderOfferStatus.REJECTED && approvedVersion != null) return restoreApproved(version);
        if (target == ProviderOfferStatus.SUSPENDED && approvedVersion != null) {
            return new ProfessionalOffer(id, kind, operatorId, measureId, approvedVersion.municipalityCode(),
                    approvedVersion.modes(), approvedVersion.venue(), approvedVersion.availability(),
                    approvedVersion.unavailability(), target, approvedVersion.submittedAt(), now, username, reason,
                    version, approvedContentVersion, null);
        }
        Long nextApprovedContentVersion = target == ProviderOfferStatus.APPROVED
                ? Long.valueOf(version == null ? 0L : version + 1L) : approvedContentVersion;
        return new ProfessionalOffer(id, kind, operatorId, measureId, municipalityCode, modes, venue,
                availability, unavailability, target, submittedAt, now, username, reason, version,
                nextApprovedContentVersion, null);
    }

    public boolean hasApprovedVersion() {
        return status == ProviderOfferStatus.APPROVED || approvedVersion != null;
    }

    public Optional<ProfessionalOffer> approvedForSelection() {
        if (status == ProviderOfferStatus.APPROVED) return Optional.of(selectionCopy());
        return approvedVersion == null ? Optional.empty() : Optional.of(restoreApproved(approvedContentVersion));
    }

    private ProfessionalOffer restoreApproved(Long restoredVersion) {
        return new ProfessionalOffer(id, kind, operatorId, measureId,
                approvedVersion.municipalityCode(),
                approvedVersion.modes(), approvedVersion.venue(),
                approvedVersion.availability(), approvedVersion.unavailability(),
                ProviderOfferStatus.APPROVED,
                approvedVersion.submittedAt(), approvedVersion.decidedAt(),
                approvedVersion.decidedBy(), null, restoredVersion,
                approvedContentVersion, null);
    }

    private ProfessionalOffer selectionCopy() {
        return new ProfessionalOffer(id, kind, operatorId, measureId,
                municipalityCode, modes, venue, availability, unavailability,
                status, submittedAt, decidedAt, decidedBy, reason,
                approvedContentVersion, approvedContentVersion, null);
    }

    private boolean sameDetails(ProfessionalOffer other) {
        return municipalityCode.equals(other.municipalityCode) && modes.equals(other.modes)
                && venue.equals(other.venue) && availability.equals(other.availability)
                && unavailability.equals(other.unavailability);
    }
}
