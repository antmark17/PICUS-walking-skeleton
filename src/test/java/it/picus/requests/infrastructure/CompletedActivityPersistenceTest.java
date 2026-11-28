package it.picus.requests.infrastructure;

import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import static org.junit.jupiter.api.Assertions.*;

/** Dati operatore sintetici limitati alla persistenza di test; nessun account o seed G1 fittizio. */
@DataJpaTest
@Import({JpaAppointmentRepositoryAdapter.class, JpaProposalRepositoryAdapter.class, JpaServiceRequestRepositoryAdapter.class, ServiceRequestMapper.class})
class CompletedActivityPersistenceTest {
    @Autowired AppointmentRepository appointments;
    @Autowired ProposalRepository proposals;
    @Autowired ServiceRequestRepository requests;
    @Autowired TestEntityManager entityManager;
    private final UUID operatorId = UUID.randomUUID();
    private final Set<ProviderKind> kinds = Set.of(ProviderKind.PROGRAM_OPERATOR, ProviderKind.PICUS_REMOTE);

    @Test void operatorQueryIncludesProgramAndRemoteWorkWithQuarterBoundariesAndExcludesOtherIdentities() {
        verified(operatorId, ProviderKind.PROGRAM_OPERATOR, LocalDate.of(2026, 3, 31), true, ProposalReason.REQUEST_COMPLETED);
        var first = verified(operatorId, ProviderKind.PROGRAM_OPERATOR, LocalDate.of(2026, 4, 1), true, ProposalReason.REQUEST_COMPLETED);
        var last = verified(operatorId, ProviderKind.PICUS_REMOTE, LocalDate.of(2026, 6, 30), true, ProposalReason.REQUEST_COMPLETED);
        verified(operatorId, ProviderKind.PICUS_REMOTE, LocalDate.of(2026, 7, 1), true, ProposalReason.REQUEST_COMPLETED);
        verified(UUID.randomUUID(), ProviderKind.PROGRAM_OPERATOR, LocalDate.of(2026, 5, 1), true, ProposalReason.REQUEST_COMPLETED);
        verified(operatorId, ProviderKind.OPT, LocalDate.of(2026, 5, 1), true, ProposalReason.REQUEST_COMPLETED);
        entityManager.flush(); entityManager.clear();
        var period = ActivityPeriod.quarter(2026, 2);
        assertEquals(LocalDate.of(2026, 4, 1), period.fromInclusive()); assertEquals(LocalDate.of(2026, 7, 1), period.toExclusive());
        var result = appointments.findPerformed(kinds, operatorId, period.fromInclusive(), period.toExclusive());
        assertEquals(List.of(first.id(), last.id()), result.stream().map(Appointment::id).toList());
        assertEquals(List.of(ProviderKind.PROGRAM_OPERATOR, ProviderKind.PICUS_REMOTE), result.stream().map(a -> a.provider().kind()).toList());
        assertEquals(result, appointments.findPerformed(kinds, operatorId, period.fromInclusive(), period.toExclusive()));
    }
    @Test void partiallyClosedOrInconsistentPracticesAreNotImportableAsVerifiedWork() {
        verified(operatorId, ProviderKind.PROGRAM_OPERATOR, LocalDate.of(2026, 4, 1), false, ProposalReason.REQUEST_COMPLETED);
        verified(operatorId, ProviderKind.PROGRAM_OPERATOR, LocalDate.of(2026, 4, 2), true, ProposalReason.REQUEST_CANCELLED);
        var valid = verified(operatorId, ProviderKind.PICUS_REMOTE, LocalDate.of(2026, 4, 3), true, ProposalReason.REQUEST_COMPLETED);
        entityManager.flush(); entityManager.clear();
        var result = appointments.findPerformed(kinds, operatorId, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 7, 1));
        assertEquals(List.of(valid.id()), result.stream().map(Appointment::id).toList());
    }
    @Test void invalidPeriodsAreRejectedIncludingOutOfRangeQuarters() {
        assertThrows(IllegalArgumentException.class, () -> ActivityPeriod.quarter(2026, 0));
        assertThrows(IllegalArgumentException.class, () -> ActivityPeriod.quarter(2026, 5));
        var date = LocalDate.of(2026, 4, 1);
        assertThrows(IllegalArgumentException.class, () -> new ActivityPeriod(date, date));
        assertThrows(IllegalArgumentException.class, () -> new ActivityPeriod(date, date.minusDays(1)));
        assertEquals(LocalDate.of(2027, 1, 1), ActivityPeriod.quarter(2026, 4).toExclusive());
    }
    private Appointment verified(UUID providerId, ProviderKind kind, LocalDate date, boolean completed, ProposalReason closedReason) {
        Instant created = Instant.parse("2026-01-01T09:00:00Z");
        var root = requests.save(new ServiceRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Misura storica di test",
                RequestStatus.IN_ELABORAZIONE, created, created));
        var recipient = new ProposalRecipient(kind == ProviderKind.OPT ? ProposalRecipient.Type.OPT_ORGANIZATION : ProposalRecipient.Type.PROGRAM_OPERATOR, providerId);
        var pending = proposals.save(ProviderProposal.pending(root.getId(), 1, UUID.randomUUID(), 0, new ProviderKey(kind, providerId),
                recipient, 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION, Set.of(), false, created));
        var accepted = proposals.save(pending.accept(created));
        var details = new AppointmentDetails(date, LocalTime.of(9, 0), LocalTime.of(10, 0), DeliveryMode.REMOTE,
                null, null, null, null, "https://video.example.test/persistence");
        var appointment = appointments.save(Appointment.create(root, accepted, details, null, 0, ZoneId.of("Europe/Rome"), null, created));
        appointment = appointments.save(appointment.confirm(created));
        appointment = appointments.save(appointment.publish(created));
        Instant verifiedAt = date.plusDays(3).atTime(12, 0).atZone(ZoneId.of("Europe/Rome")).toInstant();
        appointment = appointments.save(appointment.perform(verifiedAt, "banco"));
        proposals.save(accepted.close(closedReason, verifiedAt));
        if (completed) { root.finish(RequestStatus.COMPLETATA, verifiedAt); requests.save(root); }
        return appointment;
    }
}
