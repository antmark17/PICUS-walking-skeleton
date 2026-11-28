package it.picus.requests.api;

import java.time.Instant;
import java.util.UUID;
import java.util.Optional;
import java.util.Objects;
import it.picus.requests.domain.RequestStatus;

/** Dati restituiti alle viste: nessun identificativo degli assistiti. */
public record RequestView(UUID id, UUID organizationId, String misuraRichiesta,
                          RequestStatus status, Instant createdAt, Optional<UUID> measureId) {
    public RequestView {
        Objects.requireNonNull(measureId, "measureId");
    }

    /** Compatibilita sorgente con i view model della prima iterazione. */
    public RequestView(UUID id, UUID organizationId, String misuraRichiesta,
                       RequestStatus status, Instant createdAt) {
        this(id, organizationId, misuraRichiesta, status, createdAt, Optional.empty());
    }
}
