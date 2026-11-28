package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AppointmentQueryService {
    private final AppointmentRepository repository;
    private final CurrentActorProvider actors;
    private final CurrentProposalRecipientProvider recipients;
    private final AppointmentSchedulingPolicy policy;
    public AppointmentQueryService(AppointmentRepository repository, CurrentActorProvider actors,
            CurrentProposalRecipientProvider recipients, AppointmentSchedulingPolicy policy) {
        this.repository = repository; this.actors = actors; this.recipients = recipients; this.policy = policy;
    }
    public AppointmentResult getForBanco(UUID id) { requireBanco(); return result(require(id)); }
    public List<AppointmentView> listForBanco() { requireBanco(); return repository.findAll().stream().map(AppointmentViews::full).toList(); }
    public AppointmentView getAssigned(UUID id) {
        var recipient = recipients.currentRecipient(); var appointment = require(id);
        if (!appointment.recipient().equals(recipient)) throw new AppointmentNotFoundException();
        return AppointmentViews.full(appointment);
    }
    public List<AppointmentView> listAssigned() {
        return repository.findAssigned(recipients.currentRecipient()).stream().map(AppointmentViews::full).toList();
    }
    public PublishedAppointmentView getPublished(UUID id) {
        UUID organization = requester(); var appointment = require(id);
        if (!appointment.requestingOptId().equals(organization) || appointment.publishedAt() == null) throw new AppointmentNotFoundException();
        return AppointmentViews.published(appointment);
    }
    public List<PublishedAppointmentView> listPublishedMine() {
        return repository.findPublishedForOpt(requester()).stream().map(AppointmentViews::published).toList();
    }
    public List<AppointmentChangeView> listChangesForBanco(UUID id) {
        requireBanco(); require(id);
        return repository.findChanges(id).stream().map(AppointmentViews::change).toList();
    }
    public List<AppointmentChangeView> listMyChanges(UUID id) {
        var recipient = recipients.currentRecipient(); var appointment = require(id);
        if (!participant(appointment, recipient)) throw new AppointmentNotFoundException();
        return repository.findChanges(id).stream().filter(change -> recipient.equals(change.authorRecipient())).map(AppointmentViews::change).toList();
    }
    AppointmentResult result(Appointment appointment) {
        return new AppointmentResult(AppointmentViews.full(appointment), policy.warnings(appointment, repository.findActiveForProvider(appointment.provider())));
    }
    static boolean participant(Appointment appointment, ProposalRecipient recipient) {
        return appointment.recipient().equals(recipient) || (recipient.type() == ProposalRecipient.Type.OPT_ORGANIZATION
                && recipient.id().equals(appointment.requestingOptId()) && appointment.publishedAt() != null);
    }
    private UUID requester() {
        var recipient = recipients.currentRecipient();
        if (recipient.type() != ProposalRecipient.Type.OPT_ORGANIZATION) throw new AccessDeniedException("Operazione riservata alla OPT richiedente");
        return recipient.id();
    }
    private Appointment require(UUID id) {
        if (id == null) throw new AppointmentNotFoundException();
        return repository.findById(id).orElseThrow(AppointmentNotFoundException::new);
    }
    private void requireBanco() {
        if (actors.currentActor().role() != ActorRole.BANCO) throw new AccessDeniedException("Consultazione riservata al Banco");
    }
}
