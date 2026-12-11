package it.picus.providers.infrastructure;

import it.picus.providers.api.*;
import it.picus.providers.domain.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaProviderOfferRepositoryAdapter.class)
class ProviderOfferPersistenceTest {
    @Autowired ProviderOfferRepository repository;
    @Autowired TestEntityManager entityManager;
    @Test void databaseRejectsDuplicateOptMeasureAndStaleVersions() {
        ProviderOffer original = repository.save(fixture(UUID.randomUUID(), UUID.randomUUID()));
        entityManager.clear();
        ProviderOffer approved = repository.save(original.decide(ProviderOfferStatus.APPROVED, "banco", null, Instant.now()));
        assertTrue(approved.version() > original.version());
        entityManager.clear();
        assertThrows(OptimisticLockingFailureException.class,
                () -> repository.save(original.decide(ProviderOfferStatus.REJECTED, "banco", OfferReviewReason.DETAILS_TO_REVIEW, Instant.now())));
    }
    @Test void uniqueOptMeasureConstraintCannotBeBypassedAtRepositoryLevel() {
        UUID opt = UUID.randomUUID(); UUID measure = UUID.randomUUID();
        repository.save(fixture(opt, measure));
        entityManager.clear();
        assertThrows(DataIntegrityViolationException.class, () -> repository.save(fixture(opt, measure)));
    }
    @Test void collectionMappingAndAppendOnlyEventsSurvivePersistenceContextClear() {
        ProviderOffer offer = repository.save(fixture(UUID.randomUUID(), UUID.randomUUID()));
        var event = new ProviderOfferEvent(UUID.randomUUID(), offer.id(), offer.version(), offer.status(), "opt", "OPT", Instant.now(), null);
        repository.appendEvent(event);
        entityManager.clear();
        ProviderOffer reloaded = repository.findById(offer.id()).orElseThrow();
        assertEquals(offer.availability(), reloaded.availability());
        assertEquals(offer.unavailability(), reloaded.unavailability());
        assertEquals(offer.modes(), reloaded.modes());
        assertEquals(event.id(), repository.history(offer.id()).getFirst().id());
        assertThrows(DataIntegrityViolationException.class, () -> repository.appendEvent(new ProviderOfferEvent(
                UUID.randomUUID(), offer.id(), offer.version(), offer.status(), "opt", "OPT", Instant.now(), null)));
    }
    @Test void approvedSnapshotSurvivesPersistenceWhileRevisionIsPending() {
        ProviderOffer pending = repository.save(fixture(UUID.randomUUID(), UUID.randomUUID()));
        entityManager.clear();
        ProviderOffer approved = repository.save(pending.decide(
                ProviderOfferStatus.APPROVED, "banco", null, Instant.now()));
        entityManager.clear();
        ProviderOffer revision = approved.resubmit(Set.of(DeliveryMode.REMOTE), "",
                List.of(new WeeklyAvailability(DayOfWeek.TUESDAY, LocalTime.of(14, 0), LocalTime.of(16, 0))),
                List.of(), Instant.now());
        ProviderOffer savedRevision = repository.save(revision);
        ProviderOfferEvent retainedRejection = new ProviderOfferEvent(UUID.randomUUID(), savedRevision.id(),
                savedRevision.version(), ProviderOfferStatus.REJECTED, "banco", "BANCO", Instant.now(),
                OfferReviewReason.DETAILS_TO_REVIEW, true);
        repository.appendEvent(retainedRejection);
        entityManager.clear();

        ProviderOffer reloaded = repository.findById(savedRevision.id()).orElseThrow();
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, reloaded.status());
        assertTrue(reloaded.hasApprovedVersion());
        ProviderOffer effective = reloaded.approvedForSelection().orElseThrow();
        assertEquals(ProviderOfferStatus.APPROVED, effective.status());
        assertEquals(approved.version(), effective.version());
        assertEquals(approved.modes(), effective.modes());
        assertEquals(approved.availability(), effective.availability());
        assertTrue(repository.history(savedRevision.id()).getFirst().approvedVersionRetained());
    }
    private ProviderOffer fixture(UUID organizationId, UUID measureId) {
        return ProviderOffer.submit(organizationId, measureId, Set.of(DeliveryMode.IN_PERSON, DeliveryMode.REMOTE), "Sede demo",
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))),
                List.of(new UnavailabilityPeriod(LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 2, 0, 0))), Instant.now());
    }
}
