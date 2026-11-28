package it.picus.requests.domain;

import it.picus.matching.api.*;
import it.picus.requests.api.*;
import java.time.*;
import java.util.*;

public record Appointment(UUID id, UUID requestId, UUID requestingOptId, UUID acceptedProposalId,
        ProviderKey provider, ProposalRecipient recipient, UUID measureId, String measureName,
        UUID offerId, long availabilityOfferVersion, AppointmentDetails details, String municipalityName,
        String zoneId, AppointmentStatus status, UUID predecessorId, Instant createdAt,
        Instant confirmedAt, Instant publishedAt, Long version, AppointmentClosure closure) {
    public Appointment {
        Objects.requireNonNull(id); Objects.requireNonNull(requestId); Objects.requireNonNull(requestingOptId);
        Objects.requireNonNull(acceptedProposalId); Objects.requireNonNull(provider); Objects.requireNonNull(recipient);
        Objects.requireNonNull(measureId); Objects.requireNonNull(measureName); Objects.requireNonNull(offerId);
        Objects.requireNonNull(details); Objects.requireNonNull(status); Objects.requireNonNull(createdAt);
        ZoneId zone = ZoneId.of(zoneId);
        at(details.date(), details.startTime(), zone);
        if (details.endTime() != null) at(details.date(), details.endTime(), zone);
        if (availabilityOfferVersion < 0 || (version != null && version < 0) || id.equals(predecessorId)) throw new IllegalArgumentException("Metadati appuntamento non validi");
        if (details.mode() == it.picus.providers.api.DeliveryMode.IN_PERSON && (municipalityName == null || municipalityName.isBlank())) throw new IllegalArgumentException("Comune appuntamento obbligatorio");
        if (publishedAt != null && confirmedAt == null) throw new IllegalArgumentException("Pubblicazione senza conferma");
        if (status == AppointmentStatus.PENDING_CONFIRMATION && (confirmedAt != null || publishedAt != null)) throw new IllegalArgumentException("Conferma da rinnovare");
        if (status == AppointmentStatus.CONFIRMED && (confirmedAt == null || publishedAt != null)) throw new IllegalArgumentException("Stato conferma incoerente");
        if ((status == AppointmentStatus.PUBLISHED || status == AppointmentStatus.PERFORMED) && publishedAt == null) throw new IllegalArgumentException("Appuntamento non pubblicato");
        boolean closed = status == AppointmentStatus.PERFORMED || status == AppointmentStatus.CANCELLED;
        if (closed != (closure != null)) throw new IllegalArgumentException("Esito appuntamento incoerente");
        if (closure != null && (status == AppointmentStatus.PERFORMED) != (closure.reason() == LifecycleReason.PERFORMANCE_VERIFIED)) throw new IllegalArgumentException("Motivo esito incoerente");
    }
    public static Appointment create(ServiceRequest request, ProviderProposal assignment, AppointmentDetails details,
            String municipalityName, long offerVersion, ZoneId zone, UUID predecessorId, Instant now) {
        return new Appointment(UUID.randomUUID(), request.getId(), request.getOrganizationId(), assignment.id(), assignment.provider(),
                assignment.recipient(), request.getMeasureId().orElseThrow(), request.getMisuraRichiesta(), assignment.offerId(), offerVersion,
                details, municipalityName, zone.getId(), AppointmentStatus.PENDING_CONFIRMATION, predecessorId, now, null, null, null, null);
    }
    public boolean active() { return status == AppointmentStatus.PENDING_CONFIRMATION || status == AppointmentStatus.CONFIRMED || status == AppointmentStatus.PUBLISHED; }
    public Instant startAt() { return at(details.date(), details.startTime(), ZoneId.of(zoneId)); }
    public Optional<Instant> endAt() { return Optional.ofNullable(details.endTime()).map(time -> at(details.date(), time, ZoneId.of(zoneId))); }
    public Appointment confirm(Instant now) {
        require(AppointmentStatus.PENDING_CONFIRMATION);
        return copy(details, municipalityName, availabilityOfferVersion, AppointmentStatus.CONFIRMED, now, null);
    }
    public Appointment publish(Instant now) {
        require(AppointmentStatus.CONFIRMED);
        return copy(details, municipalityName, availabilityOfferVersion, AppointmentStatus.PUBLISHED, confirmedAt, now);
    }
    public Appointment supersede() {
        if (!active()) throw new AppointmentConflictException("Appuntamento non piu attivo");
        return copy(details, municipalityName, availabilityOfferVersion, AppointmentStatus.SUPERSEDED, confirmedAt, publishedAt);
    }
    public Appointment editPending(AppointmentDetails details, String municipalityName, long offerVersion) {
        require(AppointmentStatus.PENDING_CONFIRMATION);
        var edited = copy(details, municipalityName, offerVersion, status, null, null);
        return edited.equals(this) ? this : edited;
    }
    public Appointment perform(Instant now, String actor) {
        require(AppointmentStatus.PUBLISHED);
        if (!now.isAfter(endAt().orElseGet(this::startAt))) throw new LifecycleConflictException("Data e ora della prestazione non ancora trascorse");
        return close(AppointmentStatus.PERFORMED, now, actor, LifecycleReason.PERFORMANCE_VERIFIED);
    }
    public Appointment cancel(Instant now, String actor, LifecycleReason reason) {
        if (!active()) throw new LifecycleConflictException("Appuntamento non piu attivo");
        if (reason == null || reason == LifecycleReason.PERFORMANCE_VERIFIED || reason == LifecycleReason.NO_SUITABLE_PROVIDER) throw new IllegalArgumentException("Motivo annullamento non valido");
        return close(AppointmentStatus.CANCELLED, now, actor, reason);
    }
    private Appointment close(AppointmentStatus next, Instant now, String actor, LifecycleReason reason) {
        return new Appointment(id, requestId, requestingOptId, acceptedProposalId, provider, recipient, measureId, measureName,
                offerId, availabilityOfferVersion, details, municipalityName, zoneId, next, predecessorId, createdAt, confirmedAt,
                publishedAt, version, new AppointmentClosure(now, actor, reason));
    }
    private Appointment copy(AppointmentDetails next, String municipality, long offerVersion, AppointmentStatus status, Instant confirmed, Instant published) {
        return new Appointment(id, requestId, requestingOptId, acceptedProposalId, provider, recipient, measureId, measureName,
                offerId, offerVersion, next, municipality, zoneId, status, predecessorId, createdAt, confirmed, published, version, closure);
    }
    private void require(AppointmentStatus expected) { if (status != expected) throw new AppointmentConflictException("Stato appuntamento non compatibile"); }
    private static Instant at(LocalDate date, LocalTime time, ZoneId zone) {
        LocalDateTime local = date.atTime(time);
        var offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() != 1) throw new IllegalArgumentException("Orario ambiguo o inesistente nel fuso " + zone.getId());
        return local.toInstant(offsets.getFirst());
    }
}
