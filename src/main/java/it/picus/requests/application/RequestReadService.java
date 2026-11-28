package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RequestReadService implements RequestReadUseCases {
    private final ServiceRequestRepository requests;
    private final ProposalRepository proposals;
    private final AppointmentRepository appointments;
    private final RequestEventRepository events;
    private final CurrentActorProvider actors;
    private final CurrentProposalRecipientProvider recipients;
    private final RequestTimelinePolicy timeline = new RequestTimelinePolicy();
    public RequestReadService(ServiceRequestRepository requests, ProposalRepository proposals, AppointmentRepository appointments,
            RequestEventRepository events, CurrentActorProvider actors, CurrentProposalRecipientProvider recipients) {
        this.requests = requests; this.proposals = proposals; this.appointments = appointments;
        this.events = events; this.actors = actors; this.recipients = recipients;
    }
    @Override public BancoRequestDetailView getForBanco(UUID id) {
        if (actors.currentActor().role() != ActorRole.BANCO) throw new AccessDeniedException("Dettaglio completo riservato al Banco");
        var request = require(id);
        return new BancoRequestDetailView(RequestService.toView(request), proposals.findCycle(id).map(SearchCycle::number).orElse(0L),
                proposals.findForRequest(id).stream().map(ProposalViews::decision).toList(),
                appointments.findForRequest(id).stream().map(AppointmentViews::full).toList(),
                appointments.findChangesForRequest(id).stream().map(AppointmentViews::change).toList(),
                events.findForRequest(id).stream().map(event -> ProposalViews.event(event, true)).toList());
    }
    @Override public OptRequestDetailView getMine(UUID id) {
        var recipient = recipients.currentRecipient();
        if (recipient.type() != ProposalRecipient.Type.OPT_ORGANIZATION) throw new AccessDeniedException("Dettaglio riservato alla OPT richiedente");
        requireId(id);
        var request = requests.findByIdAndOrganizationId(id, recipient.id()).orElseThrow(() -> new RequestNotFoundException(id));
        var published = appointments.findForRequest(id).stream().filter(value -> value.publishedAt() != null).toList();
        var audit = events.findForRequest(id);
        var owned = appointments.findChangesForRequest(id).stream().filter(value -> recipient.equals(value.authorRecipient())).toList();
        var changes = timeline.requesterChanges(audit, owned, published);
        return new OptRequestDetailView(RequestService.toView(request), published.stream().map(AppointmentViews::published).toList(),
                changes.stream().map(AppointmentViews::change).toList(), timeline.requester(audit, published, changes));
    }
    @Override public ProviderRequestDetailView getAssigned(UUID id) {
        var recipient = recipients.currentRecipient(); var request = require(id);
        var assigned = proposals.findForRequest(id).stream().filter(value -> value.recipient().equals(recipient)).toList();
        if (assigned.isEmpty()) throw new RequestNotFoundException(id);
        var proposalIds = assigned.stream().map(ProviderProposal::id).collect(Collectors.toSet());
        var scheduled = appointments.findForRequest(id).stream().filter(value -> value.recipient().equals(recipient)
                && proposalIds.contains(value.acceptedProposalId())).toList();
        var appointmentIds = scheduled.stream().map(Appointment::id).collect(Collectors.toSet());
        var changes = appointments.findChangesForRequest(id).stream().filter(value -> recipient.equals(value.authorRecipient())
                && appointmentIds.contains(value.appointmentId())).toList();
        return new ProviderRequestDetailView(id, request.getMeasureId(), request.getMisuraRichiesta(),
                assigned.stream().map(ProposalViews::proposal).toList(), scheduled.stream().map(AppointmentViews::full).toList(),
                changes.stream().map(AppointmentViews::change).toList(), timeline.provider(events.findForRequest(id), assigned, scheduled, changes));
    }
    @Override public List<RequestEventView> timelineForBanco(UUID id) { return getForBanco(id).timeline(); }
    @Override public List<TimelineEventView> timelineMine(UUID id) { return getMine(id).timeline(); }
    @Override public List<TimelineEventView> timelineAssigned(UUID id) { return getAssigned(id).timeline(); }
    private ServiceRequest require(UUID id) {
        requireId(id); return requests.findById(id).orElseThrow(() -> new RequestNotFoundException(id));
    }
    private void requireId(UUID id) { if (id == null) throw new RequestNotFoundException(id); }
}
