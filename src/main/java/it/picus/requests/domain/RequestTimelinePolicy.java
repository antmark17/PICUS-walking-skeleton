package it.picus.requests.domain;

import it.picus.requests.api.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Elenchi espliciti: nuovi tipi di evento restano privati finche non ne viene definita la visibilita. */
public final class RequestTimelinePolicy {
    private static final Set<RequestEventType> REQUEST_PUBLIC = EnumSet.of(RequestEventType.REQUEST_SUBMITTED,
            RequestEventType.PROCESSING_STARTED, RequestEventType.REQUEST_COMPLETED, RequestEventType.REQUEST_CANCELLED, RequestEventType.REQUEST_REJECTED);
    private static final Set<RequestEventType> APPOINTMENT_PUBLIC = EnumSet.of(RequestEventType.APPOINTMENT_PUBLISHED,
            RequestEventType.APPOINTMENT_SUPERSEDED, RequestEventType.APPOINTMENT_CANCELLED, RequestEventType.APPOINTMENT_PERFORMED);
    private static final Set<RequestEventType> APPOINTMENT_ASSIGNED = EnumSet.of(RequestEventType.APPOINTMENT_CREATED,
            RequestEventType.APPOINTMENT_DETAILS_UPDATED, RequestEventType.APPOINTMENT_CONFIRMED, RequestEventType.APPOINTMENT_PUBLISHED,
            RequestEventType.APPOINTMENT_SUPERSEDED, RequestEventType.APPOINTMENT_CANCELLED, RequestEventType.APPOINTMENT_PERFORMED);
    private static final Set<RequestEventType> PROPOSAL_ASSIGNED = EnumSet.of(RequestEventType.PROPOSAL_CREATED,
            RequestEventType.PROPOSAL_ACCEPTED, RequestEventType.PROPOSAL_DECLINED, RequestEventType.PROPOSAL_WITHDRAWN, RequestEventType.ASSIGNMENT_CLOSED);
    private static final Set<RequestEventType> CHANGES = EnumSet.of(RequestEventType.APPOINTMENT_CHANGE_REPORTED,
            RequestEventType.APPOINTMENT_CHANGE_RESOLVED, RequestEventType.APPOINTMENT_CHANGE_DISMISSED);

    /** Una segnalazione fatta come erogatore prima della pubblicazione non diventa pubblica retroattivamente. */
    public List<AppointmentChangeRequest> requesterChanges(List<RequestEvent> events, List<AppointmentChangeRequest> owned,
            List<Appointment> published) {
        var publications = new HashMap<UUID, Long>();
        var reports = new HashMap<UUID, Long>();
        Set<UUID> visible = appointmentIds(published);
        for (var event : events) {
            if (event.type() == RequestEventType.APPOINTMENT_PUBLISHED && visible.contains(event.entityId())) publications.putIfAbsent(event.entityId(), event.sequence());
            if (event.type() == RequestEventType.APPOINTMENT_CHANGE_REPORTED) reports.put(event.entityId(), event.sequence());
        }
        return owned.stream().filter(change -> publications.containsKey(change.appointmentId()) && reports.containsKey(change.id())
                && reports.get(change.id()) > publications.get(change.appointmentId())).toList();
    }
    public List<TimelineEventView> requester(List<RequestEvent> events, List<Appointment> published, List<AppointmentChangeRequest> visibleChanges) {
        var appointments = appointmentIds(published); var changes = changeIds(visibleChanges);
        return project(events, event -> REQUEST_PUBLIC.contains(event.type())
                || APPOINTMENT_PUBLIC.contains(event.type()) && appointments.contains(event.entityId())
                || CHANGES.contains(event.type()) && changes.contains(event.entityId()));
    }
    public List<TimelineEventView> provider(List<RequestEvent> events, List<ProviderProposal> assigned,
            List<Appointment> appointments, List<AppointmentChangeRequest> visibleChanges) {
        var proposals = assigned.stream().map(ProviderProposal::id).collect(Collectors.toSet());
        var appointmentIds = appointmentIds(appointments); var changes = changeIds(visibleChanges);
        return project(events, event -> PROPOSAL_ASSIGNED.contains(event.type()) && proposals.contains(event.entityId())
                || APPOINTMENT_ASSIGNED.contains(event.type()) && appointmentIds.contains(event.entityId())
                || CHANGES.contains(event.type()) && changes.contains(event.entityId()));
    }
    private List<TimelineEventView> project(List<RequestEvent> events, Predicate<RequestEvent> visible) {
        var result = new ArrayList<TimelineEventView>();
        for (var event : events) {
            if (!visible.test(event)) continue;
            String reason = event.type() == RequestEventType.PROPOSAL_CREATED ? null : event.reasonCode();
            result.add(new TimelineEventView(event.id(), result.size() + 1L, event.type(), event.entityId(), event.actorRole(),
                    event.occurredAt(), Optional.ofNullable(reason)));
        }
        return List.copyOf(result);
    }
    private Set<UUID> appointmentIds(List<Appointment> appointments) { return appointments.stream().map(Appointment::id).collect(Collectors.toSet()); }
    private Set<UUID> changeIds(List<AppointmentChangeRequest> changes) { return changes.stream().map(AppointmentChangeRequest::id).collect(Collectors.toSet()); }
}
