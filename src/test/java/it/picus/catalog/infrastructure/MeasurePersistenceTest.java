package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import static org.junit.jupiter.api.Assertions.*;
import it.picus.catalog.application.CatalogClockConfiguration;

@DataJpaTest
@Import({
    JpaMeasureRepositoryAdapter.class,
    JpaMeasureActivationHistoryRepositoryAdapter.class,
    CatalogClockConfiguration.class
})
class MeasurePersistenceTest {
    @Autowired MeasureRepository repository;
    @Autowired TestEntityManager entityManager;

    @Test void databaseRejectsStaleDetachedUpdates() {
        Measure first = repository.save(Measure.create("Concorrenza", "Descrizione", false));
        entityManager.clear();
        repository.save(first.withDetails("Concorrenza", "Modifica vincente", true));
        entityManager.clear();
        assertThrows(OptimisticLockingFailureException.class, () -> repository.save(first.withActive(false)));
    }

    @Test void databaseEnforcesUniqueCanonicalNames() {
        repository.save(Measure.create(" Nome duplicato ", "Prima", false));
        entityManager.clear();
        assertThrows(DataIntegrityViolationException.class,
                () -> repository.save(Measure.create("NOME DUPLICATO", "Seconda", false)));
    }

    @Test void reloadRetainsRemoteFlagActivationAndVersion() {
        Measure saved = repository.save(Measure.create("Persistente", "Descrizione", true));
        Measure inactive = repository.save(saved.withActive(false));
        entityManager.clear();
        Measure reloaded = repository.findById(saved.id()).orElseThrow();
        assertEquals(inactive.version(), reloaded.version());
        assertTrue(reloaded.remoteAllowed());
        assertFalse(reloaded.active());
        assertTrue(repository.findActive().stream().noneMatch(m -> m.id().equals(saved.id())));
    }
}
