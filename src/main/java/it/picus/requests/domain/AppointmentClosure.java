package it.picus.requests.domain;

import it.picus.requests.api.LifecycleReason;
import java.time.Instant;
import java.util.Objects;

public record AppointmentClosure(Instant recordedAt, String recordedBy, LifecycleReason reason) {
    public AppointmentClosure {
        Objects.requireNonNull(recordedAt); Objects.requireNonNull(reason);
        if (recordedBy == null || recordedBy.isBlank()) throw new IllegalArgumentException("Autore della verifica obbligatorio");
    }
}
