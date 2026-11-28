package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import it.picus.territory.api.TerritorySchedulingLookup;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordina l'esito dei tre aggregati del modulo Requests nella stessa transazione. */
@Service
@Transactional(readOnly = true)
public class RequestLifecycleService implements RequestLifecycleUseCases {
    private final ServiceRequestRepository requests;
    private final ProposalRepository proposals;
    private final AppointmentRepository appointments;
    private final RequestEventRepository events;
    private final CurrentActorProvider actors;
    private final TerritorySchedulingLookup calendars;
    private final MatchingUseCases matching;
    private final Clock clock;
    public RequestLifecycleService(ServiceRequestRepository requests, ProposalRepository proposals, AppointmentRepository appointments,
            RequestEventRepository events, CurrentActorProvider actors, TerritorySchedulingLookup calendars,
            MatchingUseCases matching, @Qualifier("appointmentClock") Clock clock) {
        this.requests = requests; this.proposals = proposals; this.appointments = appointments; this.events = events;
        this.actors = actors; this.calendars = calendars; this.matching = matching; this.clock = clock;
    }

    @Override public RequestLifecycleView getForBanco(UUID requestId) {
        requireBanco();
        var request = requests.findById(Objects.requireNonNull(requestId)).orElseThrow(() -> new RequestNotFoundException(requestId));
        return new RequestLifecycleView(RequestService.toView(request), expectation(request, proposals.findActive(requestId).orElse(null),
                appointments.findActive(requestId).orElse(null)),
                appointments.findOpenChangesForRequest(requestId).stream().map(AppointmentViews::change).toList());
    }

    @Override @Transactional public RequestView confirmPerformed(UUID appointmentId, long expectedVersion, boolean operationalVerificationConfirmed) {
        var actor = requireBanco();
        if (!operationalVerificationConfirmed) throw new IllegalArgumentException("Conferma esplicita della verifica operativa obbligatoria");
        return mutate(() -> {
            var state = lockAppointment(appointmentId, expectedVersion);
            if (state.appointment().status() != AppointmentStatus.PUBLISHED) throw new LifecycleConflictException("Verificare solo appuntamenti pubblicati");
            if (!appointments.findOpenChangesForRequest(state.request().getId()).isEmpty()) throw new LifecycleConflictException("Risolvere le segnalazioni aperte prima della verifica");
            Instant now = clock.instant();
            saveAppointment(state.appointment().perform(now, actor.username()), RequestEventType.APPOINTMENT_PERFORMED, actor, now, LifecycleReason.PERFORMANCE_VERIFIED);
            closeAssignment(state.proposal(), ProposalReason.REQUEST_COMPLETED, actor, now);
            return finish(state.request(), RequestStatus.COMPLETATA, RequestEventType.REQUEST_COMPLETED, actor, now, LifecycleReason.PERFORMANCE_VERIFIED);
        });
    }

    @Override @Transactional public AppointmentView cancelAppointment(UUID appointmentId, long expectedVersion, LifecycleReason reason) {
        var actor = requireBanco();
        requireReason(reason, LifecycleReason.SCHEDULE_REPLAN, LifecycleReason.NO_SHOW);
        return mutate(() -> {
            var state = lockAppointment(appointmentId, expectedVersion);
            Instant now = clock.instant();
            var saved = saveAppointment(state.appointment().cancel(now, actor.username(), reason), RequestEventType.APPOINTMENT_CANCELLED, actor, now, reason);
            resolveChanges(state.request().getId(), ChangeDecisionReason.APPOINTMENT_CANCELLED, actor, now,
                    change -> change.appointmentId().equals(appointmentId) && change.type() != AppointmentChangeType.PROVIDER_UNAVAILABLE);
            return AppointmentViews.full(saved);
        });
    }

    @Override @Transactional public RequestView replaceProvider(UUID requestId, LifecycleExpectation expected, LifecycleReason reason) {
        var actor = requireBanco();
        requireReason(reason, LifecycleReason.PROVIDER_UNAVAILABLE, LifecycleReason.BANCO_REASSESSMENT, LifecycleReason.NO_SHOW);
        return mutate(() -> {
            var state = lockExpected(requestId, expected);
            requireProcessing(state.request());
            if (state.proposal() == null || state.proposal().status() != ProposalStatus.ACCEPTED) throw new LifecycleConflictException("Incarico accettato obbligatorio per sostituire l'erogatore");
            Instant now = clock.instant();
            if (state.appointment() != null) saveAppointment(state.appointment().cancel(now, actor.username(), reason), RequestEventType.APPOINTMENT_CANCELLED, actor, now, reason);
            ProposalReason assignmentReason = switch (reason) {
                case PROVIDER_UNAVAILABLE -> ProposalReason.PROVIDER_UNAVAILABLE;
                case NO_SHOW -> ProposalReason.NO_SHOW;
                default -> ProposalReason.BANCO_REASSESSMENT;
            };
            closeAssignment(state.proposal(), assignmentReason, actor, now);
            resolveChanges(requestId, ChangeDecisionReason.ASSIGNMENT_REVOKED, actor, now, change -> true);
            // Stesso ciclo: il candidato revocato resta escluso fino a un riavvio esplicito del Banco.
            append(requestId, RequestEventType.SEARCH_REOPENED, requestId, actor, now, reason.name());
            return RequestService.toView(state.request());
        });
    }

    @Override @Transactional public RequestView cancelRequest(UUID requestId, LifecycleExpectation expected, LifecycleReason reason) {
        var actor = requireBanco();
        requireReason(reason, LifecycleReason.MEASURE_NO_LONGER_NEEDED, LifecycleReason.OPT_WITHDRAWAL);
        return mutate(() -> {
            var state = lockExpected(requestId, expected);
            Instant now = clock.instant();
            if (state.appointment() != null) saveAppointment(state.appointment().cancel(now, actor.username(), reason), RequestEventType.APPOINTMENT_CANCELLED, actor, now, reason);
            if (state.proposal() != null) {
                if (state.proposal().status() == ProposalStatus.ACCEPTED) closeAssignment(state.proposal(), ProposalReason.REQUEST_CANCELLED, actor, now);
                else {
                    var withdrawn = proposals.save(state.proposal().withdraw(ProposalReason.REQUEST_CANCELLED, now));
                    append(requestId, RequestEventType.PROPOSAL_WITHDRAWN, withdrawn.id(), actor, now, ProposalReason.REQUEST_CANCELLED.name());
                }
            }
            resolveChanges(requestId, ChangeDecisionReason.REQUEST_CANCELLED, actor, now, change -> true);
            return finish(state.request(), RequestStatus.ANNULLATA, RequestEventType.REQUEST_CANCELLED, actor, now, reason);
        });
    }

    @Override @Transactional public RequestView rejectRequest(UUID requestId, LifecycleExpectation expected, LifecycleReason reason, boolean alternativesReviewed) {
        var actor = requireBanco();
        requireReason(reason, LifecycleReason.NO_SUITABLE_PROVIDER);
        if (!alternativesReviewed) throw new IllegalArgumentException("Il Banco deve verificare esplicitamente tutte le alternative");
        return mutate(() -> {
            var state = lockExpected(requestId, expected); requireProcessing(state.request());
            if (state.proposal() != null || state.appointment() != null) throw new LifecycleConflictException("Proposta, incarico o appuntamento ancora attivo");
            if (!appointments.findOpenChangesForRequest(requestId).isEmpty()) throw new LifecycleConflictException("Segnalazioni ancora aperte");
            MatchingResult result = matching.findCandidates(requestId);
            if (!result.complete()) throw new LifecycleIntegrationException("Ricerca incompleta: impossibile attestare l'esaurimento di tutte le alternative");
            if (!result.candidates().isEmpty() || !result.remoteFallback().isEmpty()) throw new LifecycleConflictException("Esistono ancora candidati compatibili da valutare");
            return finish(state.request(), RequestStatus.RIFIUTATA, RequestEventType.REQUEST_REJECTED, actor, clock.instant(), reason);
        });
    }

    private State lockAppointment(UUID id, long version) {
        if (id == null) throw new AppointmentNotFoundException();
        var initial = appointments.findById(id).orElseThrow(AppointmentNotFoundException::new);
        var request = lockRequest(initial.requestId()); requireProcessing(request);
        var state = lockState(request);
        if (state.appointment() == null || !state.appointment().id().equals(id) || version < 0 || state.appointment().version() != version) {
            throw new LifecycleConflictException("Appuntamento modificato o non piu attivo: aggiornare i dati");
        }
        return state;
    }
    private State lockExpected(UUID id, LifecycleExpectation expected) {
        if (expected == null) throw new IllegalArgumentException("Stato atteso obbligatorio");
        var state = lockState(lockRequest(id));
        if (!expectation(state.request(), state.proposal(), state.appointment()).equals(expected)) throw new LifecycleConflictException("Pratica modificata: aggiornare i dati prima della decisione");
        return state;
    }
    private ServiceRequest lockRequest(UUID id) {
        if (id == null) throw new IllegalArgumentException("Richiesta obbligatoria");
        var request = requests.findByIdForUpdate(id).orElseThrow(() -> new RequestNotFoundException(id));
        if (request.getStatus().terminal()) throw new LifecycleConflictException("Richiesta gia chiusa");
        return request;
    }
    private State lockState(ServiceRequest request) {
        var proposal = proposals.findActive(request.getId()).orElse(null);
        var appointment = appointments.findActive(request.getId()).orElse(null);
        ProviderKey provider = proposal != null ? proposal.provider() : appointment == null ? null : appointment.provider();
        if (provider != null) {
            if (provider.kind() != ProviderKind.OPT) throw new LifecycleIntegrationException("Calendario operatore da collegare ai contratti G1 reali");
            calendars.lockOptTerritory(provider.id());
        }
        if (proposal != null) proposal = proposals.findByIdForUpdate(proposal.id()).orElseThrow(() -> new LifecycleConflictException("Incarico non piu presente"));
        if (appointment != null) appointment = appointments.findByIdForUpdate(appointment.id()).orElseThrow(() -> new LifecycleConflictException("Appuntamento non piu presente"));
        if (appointment != null && (proposal == null || proposal.status() != ProposalStatus.ACCEPTED
                || !appointment.acceptedProposalId().equals(proposal.id()) || !appointment.provider().equals(proposal.provider())
                || !appointment.recipient().equals(proposal.recipient()))) throw new LifecycleConflictException("Appuntamento e incarico non coerenti");
        return new State(request, proposal, appointment);
    }
    private LifecycleExpectation expectation(ServiceRequest request, ProviderProposal proposal, Appointment appointment) {
        return new LifecycleExpectation(request.getId(), request.getStatus(),
                Optional.ofNullable(proposal).map(value -> new LifecycleEntityVersion(value.id(), value.version())),
                Optional.ofNullable(appointment).map(value -> new LifecycleEntityVersion(value.id(), value.version())));
    }
    private void closeAssignment(ProviderProposal proposal, ProposalReason reason, AuthenticatedActor actor, Instant now) {
        var saved = proposals.save(proposal.close(reason, now));
        append(saved.requestId(), RequestEventType.ASSIGNMENT_CLOSED, saved.id(), actor, now, reason.name());
    }
    private Appointment saveAppointment(Appointment value, RequestEventType type, AuthenticatedActor actor, Instant now, LifecycleReason reason) {
        var saved = appointments.save(value); append(saved.requestId(), type, saved.id(), actor, now, reason.name()); return saved;
    }
    private RequestView finish(ServiceRequest request, RequestStatus status, RequestEventType type, AuthenticatedActor actor, Instant now, LifecycleReason reason) {
        request.finish(status, now);
        var saved = requests.save(request);
        append(saved.getId(), type, saved.getId(), actor, now, reason.name());
        return RequestService.toView(saved);
    }
    private void resolveChanges(UUID requestId, ChangeDecisionReason reason, AuthenticatedActor actor, Instant now,
            java.util.function.Predicate<AppointmentChangeRequest> applicable) {
        for (var change : appointments.findOpenChangesForRequest(requestId)) {
            if (!applicable.test(change)) continue;
            var current = appointments.findChangeForUpdate(change.id()).orElseThrow(AppointmentNotFoundException::new);
            var saved = appointments.saveChange(current.decide(AppointmentChangeStatus.RESOLVED, reason, now));
            append(requestId, RequestEventType.APPOINTMENT_CHANGE_RESOLVED, saved.id(), actor, now, reason.name());
        }
    }
    private void append(UUID requestId, RequestEventType type, UUID entityId, AuthenticatedActor actor, Instant now, String reason) {
        events.append(RequestEvent.create(requestId, type, entityId, actor.username(), actor.role().name(), now, reason));
    }
    private <T> T mutate(Supplier<T> operation) {
        try { return operation.get(); }
        catch (ConcurrencyFailureException | DataIntegrityViolationException ex) { throw new LifecycleConflictException("Pratica modificata contemporaneamente: aggiornare i dati", ex); }
    }
    private void requireProcessing(ServiceRequest request) {
        if (request.getStatus() != RequestStatus.IN_ELABORAZIONE) throw new LifecycleConflictException("Richiesta non in elaborazione");
    }
    private void requireReason(LifecycleReason reason, LifecycleReason... allowed) {
        if (reason == null || Arrays.stream(allowed).noneMatch(value -> value == reason)) throw new IllegalArgumentException("Motivo codificato non compatibile con l'azione");
    }
    private AuthenticatedActor requireBanco() {
        var actor = actors.currentActor();
        if (actor.role() != ActorRole.BANCO) throw new AccessDeniedException("Decisione riservata al Banco");
        return actor;
    }
    private record State(ServiceRequest request, ProviderProposal proposal, Appointment appointment) {}
}
