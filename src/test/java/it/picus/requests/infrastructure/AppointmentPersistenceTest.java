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
import org.springframework.dao.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaAppointmentRepositoryAdapter.class)
class AppointmentPersistenceTest {
    @Autowired AppointmentRepository repository;
    @Autowired TestEntityManager entityManager;
    @Autowired JdbcTemplate jdbc;
    @Test void databaseAllowsOnlyOneActiveAppointmentPerRequest() {
        var root = ServiceRequest.createForMeasure(UUID.randomUUID(), UUID.randomUUID(), "Misura test");
        repository.save(pending(root)); entityManager.clear();
        assertThrows(DataIntegrityViolationException.class, () -> repository.save(pending(root)));
    }
    @Test void activeSlotCannotBeBypassedByDirectNullWrite() {
        var saved = repository.save(pending(ServiceRequest.createForMeasure(UUID.randomUUID(), UUID.randomUUID(), "Misura test")));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update appointments set active_request_id=null where id=?", saved.id()));
    }
    @Test void supersededVersionReleasesSlotButStaleConfirmationCannotOverwriteHistory() {
        var root = ServiceRequest.createForMeasure(UUID.randomUUID(), UUID.randomUUID(), "Misura test");
        var original = repository.save(pending(root)); entityManager.clear();
        repository.save(original.supersede()); entityManager.clear();
        var next = repository.save(pending(root)); entityManager.clear();
        assertEquals(next.id(), repository.findActive(root.getId()).orElseThrow().id());
        assertEquals(AppointmentStatus.SUPERSEDED, repository.findById(original.id()).orElseThrow().status());
        assertThrows(OptimisticLockingFailureException.class, () -> repository.save(original.confirm(Instant.now())));
    }
    private Appointment pending(ServiceRequest root) {
        UUID opt = UUID.randomUUID();
        var assignment = ProviderProposal.pending(root.getId(), 1, UUID.randomUUID(), 0, new ProviderKey(ProviderKind.OPT, opt),
                new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, opt), 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION,
                Set.of(), false, Instant.EPOCH).accept(Instant.EPOCH);
        var details = new AppointmentDetails(LocalDate.of(2026, 11, 30), LocalTime.of(9, 0), null,
                DeliveryMode.REMOTE, null, null, null, null, "https://video.example.test");
        return Appointment.create(root, assignment, details, null, 0, ZoneId.of("Europe/Rome"), null, Instant.EPOCH);
    }
}
