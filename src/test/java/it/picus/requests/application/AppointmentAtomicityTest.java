package it.picus.requests.application;

import it.picus.requests.api.*;
import it.picus.requests.infrastructure.JpaRequestEventRepositoryAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:appointmentAtomicity;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AppointmentAtomicityTest extends AbstractAppointmentScenario {
    @MockitoSpyBean JpaRequestEventRepositoryAdapter events;
    @Test void auditFailureRollsBackCreation() {
        int count = proposals.getForRequest(first.requestId()).events().size();
        failAudit();
        assertThrows(DataAccessResourceFailureException.class, () -> create(first, remote(10, 11)));
        assertTrue(appointments.listForBanco().stream().noneMatch(a -> a.requestId().equals(first.requestId())));
        assertEquals(count, proposals.getForRequest(first.requestId()).events().size());
    }
    @Test void auditFailureRollsBackProviderConfirmation() {
        var pending = create(first, remote(10, 11)).appointment();
        failAudit(); optB();
        assertThrows(DataAccessResourceFailureException.class, () -> appointments.confirm(pending.id(), pending.version()));
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, appointments.getAssigned(pending.id()).status());
        assertEquals(pending.version(), appointments.getAssigned(pending.id()).version());
    }
    @Test void auditFailureRollsBackPublicationAndKeepsDetailsPrivate() {
        var pending = create(first, remote(10, 11)).appointment();
        optB(); var confirmed = appointments.confirm(pending.id(), pending.version()); banco();
        failAudit();
        assertThrows(DataAccessResourceFailureException.class, () -> appointments.publish(confirmed.id(), confirmed.version()));
        assertEquals(AppointmentStatus.CONFIRMED, appointments.getForBanco(confirmed.id()).appointment().status());
        optA(); assertThrows(AppointmentNotFoundException.class, () -> appointments.getPublished(confirmed.id()));
    }
    @Test void failureOnResolutionRollsBackReplacementAndPreservesOpenSignal() {
        var pending = create(first, remote(10, 11)).appointment();
        optB(); var confirmed = appointments.confirm(pending.id(), pending.version());
        var change = appointments.signalChange(confirmed.id(), confirmed.version(), AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE);
        banco(); int count = proposals.getForRequest(first.requestId()).events().size();
        JpaRequestEventRepositoryAdapter target = AopTestUtils.getUltimateTargetObject(events);
        doAnswer(call -> {
            it.picus.requests.domain.RequestEvent event = call.getArgument(0);
            if (event.type() == RequestEventType.APPOINTMENT_CHANGE_RESOLVED) throw new DataAccessResourceFailureException("Errore audit simulato nel test");
            return call.callRealMethod();
        }).when(target).append(any());
        assertThrows(DataAccessResourceFailureException.class, () -> appointments.reviseForChange(change.id(), change.version(), confirmed.version(), remote(12, 13)));
        assertEquals(AppointmentStatus.CONFIRMED, appointments.getForBanco(confirmed.id()).appointment().status());
        assertEquals(1, appointments.listForBanco().stream().filter(a -> a.requestId().equals(first.requestId())).count());
        assertEquals(AppointmentChangeStatus.OPEN, appointments.listChangesForBanco(confirmed.id()).getFirst().status());
        assertEquals(count, proposals.getForRequest(first.requestId()).events().size());
    }
    private void failAudit() {
        JpaRequestEventRepositoryAdapter target = AopTestUtils.getUltimateTargetObject(events);
        doThrow(new DataAccessResourceFailureException("Errore audit simulato nel test")).when(target).append(any());
    }

    @Test void failureOnDraftReschedulingPreservesOriginalAppointment() {
        var pending = create(first, remote(10, 11)).appointment();

        optB();
        var change = appointments.signalChange(
                pending.id(),
                pending.version(),
                AppointmentChangeType.RESCHEDULE,
                AppointmentChangeReason.SCHEDULE_ISSUE);

        banco();
        int count = proposals.getForRequest(first.requestId()).events().size();

        JpaRequestEventRepositoryAdapter target =
                AopTestUtils.getUltimateTargetObject(events);

        doAnswer(call -> {
            it.picus.requests.domain.RequestEvent event = call.getArgument(0);

            if (event.type() == RequestEventType.APPOINTMENT_CHANGE_RESOLVED) {
                throw new DataAccessResourceFailureException(
                        "Errore audit simulato nel test");
            }

            return call.callRealMethod();
        }).when(target).append(any());

        assertThrows(DataAccessResourceFailureException.class,
                () -> appointments.reviseForChange(
                        change.id(),
                        change.version(),
                        pending.version(),
                        remote(12, 13)));

        var original = appointments.getForBanco(pending.id()).appointment();

        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, original.status());
        assertEquals(pending.details(), original.details());
        assertEquals(pending.version(), original.version());

        assertEquals(1, appointments.listForBanco().stream()
                .filter(a -> a.requestId().equals(first.requestId()))
                .count());

        assertEquals(AppointmentChangeStatus.OPEN,
                appointments.listChangesForBanco(pending.id()).getFirst().status());

        assertEquals(count,
                proposals.getForRequest(first.requestId()).events().size());
    }
}
