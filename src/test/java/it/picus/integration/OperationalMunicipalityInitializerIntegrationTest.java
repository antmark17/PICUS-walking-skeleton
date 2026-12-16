package it.picus.integration;

import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import it.picus.territory.domain.OptTerritory;
import it.picus.territory.domain.TerritoryRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-comune-operativo",
        "spring.datasource.url=jdbc:h2:mem:v366-municipality;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("integrated-demo")
class OperationalMunicipalityInitializerIntegrationTest {
    @Autowired OperationalMunicipalityInitializer initializer;
    @Autowired OrganizationRepository organizations;
    @Autowired TerritoryRepository territories;

    private UUID organization(String city) {
        UUID id = UUID.randomUUID();
        organizations.create(new Organization(id, "Sintetica " + id, "Via Roma", null, city, null, null, null));
        return id;
    }

    @Test void assignsTheIstatMunicipalityOfTheRegisteredCity() {
        UUID id = organization("EBOLI");
        initializer.initializeAll();
        var assigned = territories.findOptTerritory(id).orElseThrow();
        assertEquals("065050", assigned.municipalityCode());
        assertEquals("Eboli", territories.findMunicipality("065050").orElseThrow().name());
    }

    @Test void isIdempotentAndNeverOverwritesAManualChoice() {
        UUID automatic = organization("Eboli");
        UUID manual = organization("Eboli");
        territories.saveOptTerritory(new OptTerritory(manual, "DEMO-CENTRE", null));
        initializer.initializeAll();
        Long version = territories.findOptTerritory(automatic).orElseThrow().version();
        assertEquals(0, initializer.initializeAll());
        assertEquals(version, territories.findOptTerritory(automatic).orElseThrow().version());
        assertEquals("DEMO-CENTRE", territories.findOptTerritory(manual).orElseThrow().municipalityCode());
    }

    @Test void leavesUnverifiableCitiesForTheBanco() {
        UUID unknown = organization("Comune Inesistente");
        UUID outside = organization("Lagonegro");
        UUID blank = organization(null);
        initializer.initializeAll();
        for (UUID id : new UUID[]{unknown, outside, blank}) assertTrue(territories.findOptTerritory(id).isEmpty());
    }

    @Test void doesNotTouchBorders() {
        organization("Eboli");
        initializer.initializeAll();
        assertTrue(territories.adjacentCodes("065050").isEmpty());
    }
}
