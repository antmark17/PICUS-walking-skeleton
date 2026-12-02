package it.picus.requests.application;

import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProviderActivityQueryService implements ProviderActivityUseCases, CompletedActivityLookup {
    private final AppointmentRepository appointments;
    private final AppointmentWorkloadLookup workload;
    private final CurrentActorProvider actors;
    private final CurrentProposalRecipientProvider recipients;
    private final Clock clock;
    public ProviderActivityQueryService(AppointmentRepository appointments, AppointmentWorkloadLookup workload,
            CurrentActorProvider actors, CurrentProposalRecipientProvider recipients, @Qualifier("appointmentClock") Clock clock) {
        this.appointments = appointments; this.workload = workload; this.actors = actors; this.recipients = recipients; this.clock = clock;
    }
    @Override public List<CompletedActivityView> listForOperator(UUID operatorId, LocalDate fromInclusive, LocalDate toExclusive) {
        if (actors.currentActor().role() != ActorRole.BANCO) {
            var current = recipients.currentRecipient();
            if (current.type() != ProposalRecipient.Type.PROGRAM_OPERATOR || !current.id().equals(operatorId)) throw new AccessDeniedException("Prestazioni riservate all'operatore titolare o al Banco");
        }
        Objects.requireNonNull(operatorId, "operatorId");
        return activities(new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, operatorId), new ActivityPeriod(fromInclusive, toExclusive));
    }
    @Override public List<CompletedActivityView> listForBanco(ProposalRecipient recipient, ActivityPeriod period) {
        requireBanco(); return activities(recipient, period);
    }
    @Override public List<CompletedActivityView> listMine(ActivityPeriod period) { return activities(recipients.currentRecipient(), period); }
    @Override public ProviderWorkloadView workloadForBanco(ProposalRecipient recipient) { requireBanco(); return load(recipient); }
    @Override public ProviderWorkloadView myWorkload() { return load(recipients.currentRecipient()); }
    private List<CompletedActivityView> activities(ProposalRecipient recipient, ActivityPeriod period) {
        Objects.requireNonNull(recipient, "recipient"); Objects.requireNonNull(period, "period");
        return appointments.findPerformed(kinds(recipient), recipient.id(), period.fromInclusive(), period.toExclusive()).stream().map(this::activity).toList();
    }
    private ProviderWorkloadView load(ProposalRecipient recipient) {
        Objects.requireNonNull(recipient, "recipient"); Instant now = clock.instant();
        var keys = kinds(recipient).stream().map(kind -> new ProviderKey(kind, recipient.id())).collect(Collectors.toSet());
        var counts = workload.activeAssignedAppointments(keys, now);
        long total = 0;
        for (var key : keys) {
            Long count = counts.get(key);
            if (count == null) return new ProviderWorkloadView(recipient, now, OptionalLong.empty());
            if (recipient.type() == ProposalRecipient.Type.OPT_ORGANIZATION) total = Math.addExact(total, count);
            else total = Math.max(total, count);
        }
        return new ProviderWorkloadView(recipient, now, OptionalLong.of(total));
    }
    private Set<ProviderKind> kinds(ProposalRecipient recipient) {
        return switch (recipient.type()) {
            case OPT_ORGANIZATION -> Set.of(ProviderKind.OPT);
            case PROGRAM_OPERATOR -> Set.of(ProviderKind.PROGRAM_OPERATOR, ProviderKind.PICUS_REMOTE);
        };
    }
    private CompletedActivityView activity(Appointment value) {
        var details = value.details(); boolean inPerson = details.mode() == DeliveryMode.IN_PERSON;
        return new CompletedActivityView(value.id(), value.requestId(), value.provider(), value.measureId(), value.measureName(),
                details.date(), details.startTime(), Optional.ofNullable(details.endTime()),
                value.endAt().map(end -> Duration.between(value.startAt(), end)), value.zoneId(), details.mode(),
                inPerson ? Optional.of(details.municipalityCode()) : Optional.empty(),
                inPerson ? Optional.ofNullable(value.municipalityName()) : Optional.empty(), Optional.of(value.requestingOptId()), value.closure().recordedAt());
    }
    private void requireBanco() {
        if (actors.currentActor().role() != ActorRole.BANCO) throw new AccessDeniedException("Consultazione degli altri erogatori riservata al Banco");
    }
}
