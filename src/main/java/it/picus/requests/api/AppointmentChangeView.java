package it.picus.requests.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record AppointmentChangeView(UUID id, UUID appointmentId, AppointmentChangeType type,
        AppointmentChangeReason reason, AppointmentChangeStatus status, long version, Instant createdAt,
        Optional<Instant> decidedAt, Optional<ChangeDecisionReason> decisionReason) {}
