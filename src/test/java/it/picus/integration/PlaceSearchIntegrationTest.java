package it.picus.integration;

import static org.junit.jupiter.api.Assertions.*;

import it.picus.anncsu.AnncsuFixture;
import it.picus.anncsu.infrastructure.AnncsuImporter;
import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.api.Reliability;
import it.picus.geocoding.application.OrganizationLocationService;
import it.picus.geocoding.application.OrganizationLocationStore;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Gli indirizzi come li scrive una persona, su un archivio sintetico: nessuna rete e nessuna chiave. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:place-search;DB_CLOSE_DELAY=-1")
class PlaceSearchIntegrationTest {
    static final Path ARCHIVE;

    static {
        try {
            Path dir = Files.createTempDirectory("picus-anncsu-places");
            Path src = AnncsuFixture.standard().writeInto(dir.resolve("src"));
            ARCHIVE = dir.resolve("archive/anncsu.mv.db");
            new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"),
                    src.resolve("stradarioTest20261201.zip"), src.resolve("Elenco-comuni-test.xlsx"), ARCHIVE);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void archive(DynamicPropertyRegistry r) { r.add("picus.anncsu.archive-file", ARCHIVE::toString); }

    @Autowired PlaceSearchService places;
    @Autowired OrganizationRepository organizations;
    @Autowired OrganizationLocationStore locations;

    @Test void theTownThePostcodeAndTheCivicWordDoNotPreventTheMatch() {
        for (String typed : new String[] {"Via Toledo 2", "via toledo, 2, Napoli", "Via Toledo n. 2, 80134 Napoli (NA)",
                "Via Toledo 2 Napoli"}) {
            var found = places.search("063049", "Napoli", typed, false);
            assertFalse(found.isEmpty(), typed);
            assertEquals("Via Toledo 2", found.getFirst().label(), typed);
            assertFalse(found.getFirst().approximate(), typed);
        }
        assertEquals("Via Toledo 12/A", places.search("063049", "Napoli", "via toledo 12/a", false).getFirst().label());
    }

    @Test void anUnknownCivicFallsBackToTheStreetAndSaysSo() {
        var found = places.search("063049", "Napoli", "Via Toledo 999", false);
        assertFalse(found.isEmpty());
        assertTrue(found.getFirst().approximate());
        assertTrue(found.getFirst().detail().contains("999"));
    }

    @Test void registeredSeatsAreFoundByNameOrStreetWithoutAnyGeocoding() {
        var id = UUID.randomUUID();
        organizations.create(new Organization(id, "Associazione Prova Luoghi", "VIA DEI MILLE 7", null, "Napoli", null, null, null));
        locations.save(new OrganizationLocation(id, OrganizationLocationService.fingerprint("Napoli", "VIA DEI MILLE 7"),
                LocationStatus.LOCATED, LocationSource.ANNCSU, new Coordinates(40.83, 14.24), GeocodeLevel.BUILDING,
                Reliability.HIGH, true, null, "NA", null, Instant.now(), Instant.now(), null));
        var found = places.search("063049", "Napoli", "Prova Luoghi", false);
        assertEquals("Via dei Mille 7", found.getFirst().label());
        assertTrue(found.getFirst().detail().contains("Associazione Prova Luoghi"));
        assertTrue(places.search("063064", "San Giorgio a Cremano", "Prova Luoghi", false).isEmpty());
    }

    @Test void upperCaseArchiveNamesAreShownReadably() {
        assertEquals("Via dell'Irno", PlaceSearchService.readable("VIA DELL'IRNO"));
        assertEquals("Piazza XXIV Maggio", PlaceSearchService.readable("PIAZZA XXIV MAGGIO"));
        assertEquals("Via Sant'Antonio Abate", PlaceSearchService.readable("VIA SANT'ANTONIO ABATE"));
    }
}
