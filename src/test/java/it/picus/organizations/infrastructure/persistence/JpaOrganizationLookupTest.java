package it.picus.organizations.infrastructure.persistence;

import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;
import it.picus.organizations.api.DemoOrganizationIds;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(JpaOrganizationLookup.class)
class JpaOrganizationLookupTest {

    @Autowired
    private SpringDataOrganizationRepository repository;

    @Autowired
    private OrganizationLookup lookup;

    @Autowired
    private EntityManager entityManager;

    @Test
    void savesAndRetrievesOrganization() {

        UUID id = UUID.randomUUID();

        saveOrganization(id, "OPT Test");

        entityManager.flush();
        entityManager.clear();

        OrganizationSummary organization = lookup
                .lookup(id)
                .orElseThrow();

        assertEquals(id, organization.id());
        assertEquals("OPT Test", organization.name());
        assertTrue(lookup.existsById(id));
    }

    @Test
    void returnsEmptyForUnknownOrganization() {

        UUID unknownId = UUID.randomUUID();

        assertFalse(lookup.existsById(unknownId));
        assertTrue(lookup.lookup(unknownId).isEmpty());
    }

    @Test
    void handlesNullOrganizationId() {

        assertFalse(lookup.existsById(null));
        assertTrue(lookup.lookup(null).isEmpty());
    }

    @Test
    void listsOrganizationsOrderedByName() {

        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        saveOrganization(secondId, "OPT Z");
        saveOrganization(firstId, "OPT A");

        entityManager.flush();
        entityManager.clear();

        List<OrganizationSummary> organizations =
                lookup.listKnown();

        assertEquals(
                List.of(
                        new OrganizationSummary(firstId, "OPT A"),
                        new OrganizationSummary(secondId, "OPT Z")
                ),
                organizations
        );
    }

    @Test
    void seedPreservesDemoOrganizationIds() {

        DemoOrganizationSeed seed =
                new DemoOrganizationSeed(repository);

        seed.run(null);

        entityManager.flush();
        entityManager.clear();

        assertEquals(
                "OPT A",
                lookup.lookup(DemoOrganizationIds.OPT_A)
                        .orElseThrow().name()
        );

        assertEquals(
                "OPT B",
                lookup.lookup(DemoOrganizationIds.OPT_B)
                        .orElseThrow().name()
        );

        assertEquals(2, repository.count());
    }

    @Test
    void seedDoesNotDuplicateOrOverwriteOrganizations() {

        DemoOrganizationSeed seed =
                new DemoOrganizationSeed(repository);

        seed.run(null);

        OrganizationEntity entity = repository
                .findById(DemoOrganizationIds.OPT_A)
                .orElseThrow();

        entity.name = "OPT A Aggiornata";

        repository.saveAndFlush(entity);

        seed.run(null);

        entityManager.flush();
        entityManager.clear();

        assertEquals(2, repository.count());

        assertEquals(
                "OPT A Aggiornata",
                lookup.lookup(DemoOrganizationIds.OPT_A)
                        .orElseThrow().name()
        );
    }

    private void saveOrganization(UUID id, String name) {

        OrganizationEntity entity = new OrganizationEntity();

        entity.id = id;
        entity.name = name;

        repository.saveAndFlush(entity);
    }
}