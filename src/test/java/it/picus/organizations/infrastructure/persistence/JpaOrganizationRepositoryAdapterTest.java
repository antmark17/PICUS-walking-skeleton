package it.picus.organizations.infrastructure.persistence;

import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaOrganizationRepositoryAdapter.class)
class JpaOrganizationRepositoryAdapterTest {

    @Autowired
    private OrganizationRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void createsAndRetrievesOrganization() {

        Organization organization = new Organization(
                UUID.randomUUID(),
                "Nuova OPT");

        Organization saved = repository.create(organization);

        entityManager.flush();
        entityManager.clear();

        assertEquals(organization, saved);

        assertEquals(
                organization,
                repository.findById(organization.id())
                        .orElseThrow());
    }

    @Test
    void rejectsDuplicateOrganizationId() {

        UUID id = UUID.randomUUID();

        repository.create(
                new Organization(id, "OPT Originale"));

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.create(
                        new Organization(id, "OPT Duplicata")));
    }

    @Test
    void renamesOrganizationPreservingIdentity() {

        UUID id = UUID.randomUUID();

        repository.create(
                new Organization(id, "Vecchio Nome"));

        entityManager.flush();
        entityManager.clear();

        Organization renamed = repository
                .rename(id, "Nuovo Nome")
                .orElseThrow();

        entityManager.flush();
        entityManager.clear();

        Organization loaded = repository
                .findById(id)
                .orElseThrow();

        assertEquals(id, renamed.id());
        assertEquals(id, loaded.id());
        assertEquals("Nuovo Nome", loaded.name());
    }

    @Test
    void returnsEmptyForUnknownOrganization() {

        assertTrue(
                repository.findById(UUID.randomUUID())
                        .isEmpty());
    }

    @Test
    void cannotRenameUnknownOrganization() {

        assertTrue(
                repository.rename(
                        UUID.randomUUID(),
                        "Nuovo Nome").isEmpty());
    }

    @Test
    void rejectsBlankOrganizationName() {

        UUID id = UUID.randomUUID();

        repository.create(
                new Organization(id, "OPT Valida"));

        assertThrows(
                IllegalArgumentException.class,
                () -> repository.rename(id, " "));

        assertEquals(
                "OPT Valida",
                repository.findById(id)
                        .orElseThrow().name());
    }

    @Test
    void persistsCompleteOrganizationProfile() {

        Organization organization = new Organization(
                UUID.randomUUID(),
                "OPT Napoli",
                "Via Roma 10",
                "12345678901",
                "Napoli",
                "OPT001",
                150,
                "Assistenza alimentare");

        repository.create(organization);

        entityManager.flush();
        entityManager.clear();

        assertEquals(
                organization,
                repository.findById(organization.id())
                        .orElseThrow());
    }

    @Test
    void updatesCompleteOrganizationProfile() {

        UUID id = UUID.randomUUID();

        repository.create(
                new Organization(id, "OPT Iniziale"));

        Organization updated = new Organization(
                id,
                "OPT Aggiornata",
                "Via Roma 20",
                "12345678901",
                "Napoli",
                "OPT002",
                200,
                "Sostegno sociale");

        assertEquals(
                updated,
                repository.update(updated).orElseThrow());

        entityManager.flush();
        entityManager.clear();

        assertEquals(
                updated,
                repository.findById(id).orElseThrow());
    }

    @Test
    void cannotUpdateUnknownOrganization() {

        Organization organization = new Organization(
                UUID.randomUUID(),
                "OPT Inesistente");

        assertTrue(
                repository.update(organization).isEmpty());

        assertTrue(
                repository.findById(organization.id())
                        .isEmpty());
    }

    @Test
    void rejectsNegativeAssistedCount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Organization(
                        UUID.randomUUID(),
                        "OPT Test",
                        null,
                        null,
                        null,
                        null,
                        -1,
                        null));
    }

    @Test
    void renamePreservesOtherProfileFields() {

        UUID id = UUID.randomUUID();

        repository.create(
                new Organization(
                        id,
                        "OPT Originale",
                        "Via Roma 10",
                        "12345678901",
                        "Napoli",
                        "OPT001",
                        150,
                        "Assistenza alimentare"));

        repository.rename(id, "OPT Rinominata")
                .orElseThrow();

        entityManager.flush();
        entityManager.clear();

        assertEquals(
                new Organization(
                        id,
                        "OPT Rinominata",
                        "Via Roma 10",
                        "12345678901",
                        "Napoli",
                        "OPT001",
                        150,
                        "Assistenza alimentare"),
                repository.findById(id).orElseThrow());
    }
}