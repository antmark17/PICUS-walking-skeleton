package it.picus.requests.domain;

import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.api.*;
import java.time.Instant;
import java.util.*;

public record AppointmentChangeRequest(UUID id, UUID requestId, UUID appointmentId, AppointmentChangeType type,
        AppointmentChangeReason reason, AppointmentChangeStatus status, ProposalRecipient authorRecipient,
        String authorUsername, Instant createdAt, Instant decidedAt, ChangeDecisionReason decisionReason, Long version) {
    public AppointmentChangeRequest {
        Objects.requireNonNull(id); Objects.requireNonNull(requestId); Objects.requireNonNull(appointmentId);
        Objects.requireNonNull(type); Objects.requireNonNull(reason); Objects.requireNonNull(status);
        Objects.requireNonNull(authorUsername); Objects.requireNonNull(createdAt);
        if (status == AppointmentChangeStatus.OPEN ? decidedAt != null || decisionReason != null : decidedAt == null || decisionReason == null) throw new IllegalArgumentException("Decisione segnalazione incoerente");
        if (type == AppointmentChangeType.PROVIDER_UNAVAILABLE && reason != AppointmentChangeReason.PROVIDER_UNAVAILABLE) throw new IllegalArgumentException("Motivo indisponibilita non valido");
        if (version != null && version < 0) throw new IllegalArgumentException("Versione non valida");
    }
    public static AppointmentChangeRequest open(Appointment appointment, AppointmentChangeType type, AppointmentChangeReason reason,
            ProposalRecipient author, String username, Instant now) {
        return new AppointmentChangeRequest(UUID.randomUUID(), appointment.requestId(), appointment.id(), type, reason,
                AppointmentChangeStatus.OPEN, author, username, now, null, null, null);
    }
    public AppointmentChangeRequest decide(AppointmentChangeStatus target, ChangeDecisionReason reason, Instant now) {
        if (status != AppointmentChangeStatus.OPEN || target == AppointmentChangeStatus.OPEN) throw new AppointmentConflictException("Segnalazione gia gestita");
        return new AppointmentChangeRequest(id, requestId, appointmentId, type, this.reason, target, authorRecipient, authorUsername, createdAt, now, reason, version);
    }
}
