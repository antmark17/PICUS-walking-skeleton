package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import it.picus.territory.api.*;
import java.time.*;
import java.util.*;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AppointmentService implements AppointmentUseCases {
    private final ServiceRequestRepository requests;
    private final ProposalRepository proposals;
    private final AppointmentRepository appointments;
    private final RequestEventRepository events;
    private final CurrentActorProvider actors;
    private final CurrentProposalRecipientProvider recipients;
    private final ProviderOfferSelectionLookup offers;
    private final TerritoryLookup territories;
    private final TerritorySchedulingLookup calendars;
    private final AppointmentQueryService queries;
    private final Clock clock;
    private final ZoneId zone;
    public AppointmentService(ServiceRequestRepository requests, ProposalRepository proposals, AppointmentRepository appointments,
            RequestEventRepository events, CurrentActorProvider actors, CurrentProposalRecipientProvider recipients,
            ProviderOfferSelectionLookup offers, TerritoryLookup territories, TerritorySchedulingLookup calendars,
            AppointmentQueryService queries, @Qualifier("appointmentClock") Clock clock, @Qualifier("appointmentZone") ZoneId zone) {
        this.requests = requests; this.proposals = proposals; this.appointments = appointments; this.events = events;
        this.actors = actors; this.recipients = recipients; this.offers = offers; this.territories = territories;
        this.calendars = calendars; this.queries = queries; this.clock = clock; this.zone = zone;
    }
    @Override @Transactional public AppointmentResult create(UUID requestId, CreateAppointmentCommand command) {
        var actor = requireBanco();
        if (command == null || command.expectedAssignmentId() == null || command.details() == null) throw new IllegalArgumentException("Incarico e dettagli appuntamento obbligatori");
        ServiceRequest request = lockRequest(requestId);
        if (appointments.findActive(requestId).isPresent()) throw new AppointmentConflictException("Appuntamento gia attivo per la richiesta");
        ProviderProposal assignment = requireAssignment(requestId, command.expectedAssignmentId());
        lockCalendar(assignment.provider());
        var validated = validate(request, assignment, command.details());
        Appointment created = Appointment.create(request, assignment, command.details(), validated.municipalityName(),
                validated.offerVersion(), zone, null, clock.instant());
        return queries.result(save(created, RequestEventType.APPOINTMENT_CREATED, actor));
    }
    @Override @Transactional public AppointmentResult updateDetails(UUID id, long version, AppointmentDetails details) {
        var actor = requireBanco();
        var locked = lock(id, version, value -> true);
        return queries.result(revise(locked, details, actor));
    }
    @Override @Transactional public AppointmentView confirm(UUID id, long version) {
        var recipient = recipients.currentRecipient(); var actor = actors.currentActor();
        var locked = lock(id, version, value -> value.recipient().equals(recipient));
        // La conferma dei dettagli e distinta dalle successive modifiche della disponibilita generale.
        return AppointmentViews.full(save(locked.appointment().confirm(clock.instant()), RequestEventType.APPOINTMENT_CONFIRMED, actor));
    }
    @Override @Transactional public AppointmentResult publish(UUID id, long version) {
        var actor = requireBanco(); var locked = lock(id, version, value -> true);
        return queries.result(save(locked.appointment().publish(clock.instant()), RequestEventType.APPOINTMENT_PUBLISHED, actor));
    }
    @Override @Transactional public AppointmentChangeView signalChange(UUID id, long version, AppointmentChangeType type, AppointmentChangeReason reason) {
        var actor = actors.currentActor();
        var author = actor.role() == ActorRole.BANCO ? null : recipients.currentRecipient();
        if (type == null || reason == null) throw new IllegalArgumentException("Tipo e motivo della segnalazione obbligatori");
        var locked = lock(id, version, value -> author == null || AppointmentQueryService.participant(value, author));
        if (!locked.appointment().active()) throw new AppointmentConflictException("Segnalazione ammessa solo su appuntamento attivo");
        var duplicate = appointments.findChanges(id).stream().filter(change -> change.status() == AppointmentChangeStatus.OPEN
                && change.type() == type && change.reason() == reason && Objects.equals(change.authorRecipient(), author)
                && (author != null || change.authorUsername().equals(actor.username()))).findFirst();
        if (duplicate.isPresent()) return AppointmentViews.change(duplicate.get());
        var change = AppointmentChangeRequest.open(locked.appointment(), type, reason, author, actor.username(), clock.instant());
        return AppointmentViews.change(saveChange(change, RequestEventType.APPOINTMENT_CHANGE_REPORTED, actor));
    }
    @Override @Transactional public AppointmentResult reviseForChange(UUID changeId, long changeVersion, long appointmentVersion, AppointmentDetails details) {
        var actor = requireBanco(); var initial = requireChange(changeId);
        var locked = lock(initial.appointmentId(), appointmentVersion, value -> true);
        var change = lockChange(changeId, changeVersion);
        if (change.status() != AppointmentChangeStatus.OPEN || change.type() != AppointmentChangeType.RESCHEDULE) throw new AppointmentConflictException("Segnalazione non compatibile con la revisione dei dettagli");
        if (locked.appointment().details().equals(details)) throw new IllegalArgumentException("Nessun dettaglio modificato: usare il rigetto motivato");
        var revised = revise(locked, details, actor, true);
        saveChange(change.decide(AppointmentChangeStatus.RESOLVED, ChangeDecisionReason.DETAILS_REVISED, clock.instant()),
                RequestEventType.APPOINTMENT_CHANGE_RESOLVED, actor);
        return queries.result(revised);
    }
    @Override @Transactional public AppointmentChangeView dismissChange(UUID changeId, long version, ChangeDecisionReason reason) {
        var actor = requireBanco(); var initial = requireChange(changeId); lockRequest(initial.requestId());
        if (reason != ChangeDecisionReason.NO_CHANGE_NEEDED && reason != ChangeDecisionReason.DUPLICATE_SIGNAL) throw new IllegalArgumentException("Motivo di rigetto obbligatorio");
        var change = lockChange(changeId, version);
        return AppointmentViews.change(saveChange(change.decide(AppointmentChangeStatus.DISMISSED, reason, clock.instant()),
                RequestEventType.APPOINTMENT_CHANGE_DISMISSED, actor));
    }

    @Override public AppointmentResult getForBanco(UUID id) { return queries.getForBanco(id); }
    @Override public List<AppointmentView> listForBanco() { return queries.listForBanco(); }
    @Override public AppointmentView getAssigned(UUID id) { return queries.getAssigned(id); }
    @Override public List<AppointmentView> listAssigned() { return queries.listAssigned(); }
    @Override public PublishedAppointmentView getPublished(UUID id) { return queries.getPublished(id); }
    @Override public List<PublishedAppointmentView> listPublishedMine() { return queries.listPublishedMine(); }
    @Override public List<AppointmentChangeView> listChangesForBanco(UUID id) { return queries.listChangesForBanco(id); }
    @Override public List<AppointmentChangeView> listMyChanges(UUID id) { return queries.listMyChanges(id); }

    private Appointment revise(Locked locked, AppointmentDetails details, AuthenticatedActor actor) {
        return revise(locked, details, actor, false);
    }

    private Appointment revise(Locked locked, AppointmentDetails details, AuthenticatedActor actor, boolean forceReplacement) {
        if (details == null) throw new IllegalArgumentException("Dettagli obbligatori");
        Appointment current = locked.appointment();
        if (!current.active()) throw new AppointmentConflictException("Appuntamento sostituito o non piu attivo");
        var validated = validate(locked.request(), locked.assignment(), details);
        if (current.details().equals(details)) return current;
        if (current.status() == AppointmentStatus.PENDING_CONFIRMATION && !forceReplacement) {
            return save(current.editPending(details, validated.municipalityName(), validated.offerVersion()), RequestEventType.APPOINTMENT_DETAILS_UPDATED, actor);
        }
        Appointment next = Appointment.create(locked.request(), locked.assignment(), details, validated.municipalityName(),
                validated.offerVersion(), ZoneId.of(current.zoneId()), current.id(), clock.instant());
        save(current.supersede(), RequestEventType.APPOINTMENT_SUPERSEDED, actor);
        return save(next, RequestEventType.APPOINTMENT_CREATED, actor);
    }
    private Validated validate(ServiceRequest request, ProviderProposal assignment, AppointmentDetails details) {
        ProviderOfferView offer;
        try { offer = offers.lockEligible(assignment.offerId()).orElseThrow(() -> new AppointmentConflictException("Offerta non piu attiva e approvata")); }
        catch (ConcurrencyFailureException ex) { throw new AppointmentConflictException("Offerta cambiata: aggiornare i dati", ex); }
        if (!offer.organizationId().equals(assignment.provider().id()) || !offer.measureId().equals(request.getMeasureId().orElse(null))) throw new AppointmentConflictException("Offerta non coerente con l'incarico");
        if (!offer.modes().contains(details.mode())) throw new IllegalArgumentException("Modalita non dichiarata dall'erogatore");
        var availability = new DeclaredAvailability(offer.availability(), offer.unavailability());
        var start = details.date().atTime(details.startTime());
        boolean covered = details.endTime() == null ? availability.coversStart(start) : availability.covers(start, details.date().atTime(details.endTime()));
        if (!covered) throw new IllegalArgumentException("Appuntamento fuori dalla disponibilita dichiarata");
        String municipality = details.mode() == DeliveryMode.REMOTE ? null : territories.findMunicipality(details.municipalityCode())
                .orElseThrow(() -> new IllegalArgumentException("Comune appuntamento non registrato")).name();
        return new Validated(municipality, offer.version());
    }
    private Locked lock(UUID id, long version, Predicate<Appointment> visible) {
        Appointment initial = require(id);
        if (!visible.test(initial)) throw new AppointmentNotFoundException();
        ServiceRequest request = lockRequest(initial.requestId()); lockCalendar(initial.provider());
        Appointment current;
        try { current = appointments.findByIdForUpdate(id).orElseThrow(AppointmentNotFoundException::new); }
        catch (ConcurrencyFailureException ex) { throw new AppointmentConflictException("Appuntamento modificato contemporaneamente", ex); }
        if (!visible.test(current)) throw new AppointmentNotFoundException();
        if (version < 0 || current.version() == null || current.version() != version) throw new AppointmentConflictException("Appuntamento modificato: aggiornare i dati");
        ProviderProposal assignment = requireAssignment(request.getId(), current.acceptedProposalId());
        if (!assignment.provider().equals(current.provider()) || !assignment.recipient().equals(current.recipient())) throw new AppointmentConflictException("Incarico dell'appuntamento cambiato");
        return new Locked(request, assignment, current);
    }
    private ServiceRequest lockRequest(UUID id) {
        if (id == null) throw new IllegalArgumentException("Richiesta obbligatoria");
        ServiceRequest request;
        try { request = requests.findByIdForUpdate(id).orElseThrow(() -> new RequestNotFoundException(id)); }
        catch (ConcurrencyFailureException ex) { throw new AppointmentConflictException("Richiesta modificata contemporaneamente", ex); }
        if (request.getStatus() != RequestStatus.IN_ELABORAZIONE || request.getMeasureId().isEmpty()) throw new AppointmentConflictException("Richiesta non compatibile con l'appuntamento");
        return request;
    }
    private ProviderProposal requireAssignment(UUID requestId, UUID expected) {
        return proposals.findActive(requestId).filter(proposal -> proposal.status() == ProposalStatus.ACCEPTED && proposal.id().equals(expected))
                .orElseThrow(() -> new AppointmentConflictException("Incarico accettato e attivo obbligatorio"));
    }
    private void lockCalendar(ProviderKey provider) {
        if (provider.kind() != ProviderKind.OPT) throw new AppointmentIntegrationException("Calendario operatore da collegare ai contratti G1 reali");
        try { calendars.lockOptTerritory(provider.id()); }
        catch (ConcurrencyFailureException ex) { throw new AppointmentConflictException("Calendario erogatore modificato contemporaneamente", ex); }
    }
    private Appointment require(UUID id) {
        if (id == null) throw new AppointmentNotFoundException();
        return appointments.findById(id).orElseThrow(AppointmentNotFoundException::new);
    }
    private AppointmentChangeRequest requireChange(UUID id) {
        if (id == null) throw new AppointmentNotFoundException();
        return appointments.findChange(id).orElseThrow(AppointmentNotFoundException::new);
    }
    private AppointmentChangeRequest lockChange(UUID id, long version) {
        AppointmentChangeRequest change;
        try { change = appointments.findChangeForUpdate(id).orElseThrow(AppointmentNotFoundException::new); }
        catch (ConcurrencyFailureException ex) { throw new AppointmentConflictException("Segnalazione modificata contemporaneamente", ex); }
        if (version < 0 || change.version() == null || change.version() != version) throw new AppointmentConflictException("Segnalazione modificata: aggiornare i dati");
        return change;
    }
    private Appointment save(Appointment value, RequestEventType type, AuthenticatedActor actor) {
        try {
            var saved = appointments.save(value); append(saved.requestId(), type, saved.id(), actor, null); return saved;
        } catch (ConcurrencyFailureException | DataIntegrityViolationException ex) { throw new AppointmentConflictException("Appuntamento modificato o duplicato", ex); }
    }
    private AppointmentChangeRequest saveChange(AppointmentChangeRequest value, RequestEventType type, AuthenticatedActor actor) {
        try {
            var saved = appointments.saveChange(value);
            append(saved.requestId(), type, saved.id(), actor, saved.decisionReason() == null ? saved.reason().name() : saved.decisionReason().name());
            return saved;
        } catch (ConcurrencyFailureException | DataIntegrityViolationException ex) { throw new AppointmentConflictException("Segnalazione modificata contemporaneamente", ex); }
    }
    private void append(UUID requestId, RequestEventType type, UUID entityId, AuthenticatedActor actor, String reason) {
        events.append(RequestEvent.create(requestId, type, entityId, actor.username(), actor.role().name(), clock.instant(), reason));
    }
    private AuthenticatedActor requireBanco() {
        var actor = actors.currentActor();
        if (actor.role() != ActorRole.BANCO) throw new AccessDeniedException("Operazione riservata al Banco");
        return actor;
    }
    private record Locked(ServiceRequest request, ProviderProposal assignment, Appointment appointment) {}
    private record Validated(String municipalityName, long offerVersion) {}
}
