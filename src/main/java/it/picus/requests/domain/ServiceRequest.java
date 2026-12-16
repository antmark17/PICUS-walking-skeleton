package it.picus.requests.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Modello iniziale da completare nel Gruppo 2, senza dati identificativi degli assistiti. */
public class ServiceRequest {
    private final UUID id;
    private final UUID organizationId;
    private final String misuraRichiesta;
    private final UUID measureId;
    private RequestStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    public static ServiceRequest create(UUID organizationId, String misuraRichiesta) {
        Instant now = Instant.now();
        return new ServiceRequest(
                UUID.randomUUID(),
                organizationId,
                misuraRichiesta,
                RequestStatus.DA_VALUTARE,
                now,
                now);
    }

    public ServiceRequest(UUID id, UUID organizationId, String misuraRichiesta,
                          RequestStatus status, Instant createdAt, Instant updatedAt) {
        this(id, organizationId, null, misuraRichiesta, status, createdAt, updatedAt);
    }

    public static ServiceRequest createForMeasure(UUID organizationId, UUID measureId, String measureName) {
        return createForMeasure(UUID.randomUUID(), organizationId, measureId, measureName);
    }

    public static ServiceRequest createForMeasure(UUID id, UUID organizationId, UUID measureId, String measureName) {
        Instant now = Instant.now();
        return new ServiceRequest(id, organizationId,
                Objects.requireNonNull(measureId, "measureId"), measureName,
                RequestStatus.DA_VALUTARE, now, now);
    }

    /** measureId puo essere assente soltanto per richieste storiche non riconciliate. */
    public ServiceRequest(UUID id, UUID organizationId, UUID measureId, String misuraRichiesta,
                          RequestStatus status, Instant createdAt, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.misuraRichiesta = requireValidMisura(misuraRichiesta);
        this.measureId = measureId;
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public String getMisuraRichiesta() { return misuraRichiesta; }
    public Optional<UUID> getMeasureId() { return Optional.ofNullable(measureId); }
    public RequestStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void startProcessing() {
        if (status != RequestStatus.DA_VALUTARE) {
            throw new InvalidRequestStateTransitionException(
                    status,
                    RequestStatus.IN_ELABORAZIONE);
        }

        status = RequestStatus.IN_ELABORAZIONE;
        updatedAt = Instant.now();
    }

    /** Le precondizioni su incarico, appuntamento e segnalazioni sono coordinate dal caso d'uso. */
    public void finish(RequestStatus target, Instant now) {
        if (target == null || !target.terminal() || status.terminal()
                || (target != RequestStatus.ANNULLATA && status != RequestStatus.IN_ELABORAZIONE)) {
            throw new InvalidRequestStateTransitionException(status, target);
        }
        status = target;
        updatedAt = Objects.requireNonNull(now, "now");
    }

    private static String requireValidMisura(String misuraRichiesta) {
        if (misuraRichiesta == null || misuraRichiesta.isBlank()) {
            throw new IllegalArgumentException("misuraRichiesta non puo essere vuota");
        }
        return misuraRichiesta;
    }
}
