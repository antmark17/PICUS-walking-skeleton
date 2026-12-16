package it.picus.integration;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.matching.api.GeographicArea;
import it.picus.matching.api.MatchingUseCases;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.requests.api.RequestUseCases;
import it.picus.territory.api.TerritoryLookup;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.territory.application.IstatMunicipalities;
import it.picus.territory.domain.TerritoryRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-territorio-v366",
        "spring.datasource.url=jdbc:h2:mem:v366-territory;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "picus.territory.istat-sync=true"
})
@ActiveProfiles("integrated-demo")
class TerritorialDemoIntegrationTest {
    @Autowired IstatMunicipalities istat;
    @Autowired IstatTerritorySync sync;
    @Autowired TerritoryRepository repository;
    @Autowired TerritoryLookup lookup;
    @Autowired TerritoryUseCases territory;
    @Autowired OrganizationRepository organizations;
    @Autowired OperationalMunicipalityInitializer initializer;
    @Autowired UserDetailsService users;
    @Autowired ProviderOfferUseCases offers;
    @Autowired RequestUseCases requests;
    @Autowired MatchingUseCases matching;

    private String code(String name) { return istat.resolve(name, null).orElseThrow().code(); }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }

    @Test void registersAll550MunicipalitiesIdempotently() {
        assertEquals(550, istat.all().size());
        assertEquals(550, repository.listMunicipalities().stream().filter(m -> istat.byCode(m.code()).isPresent()).count());
        assertEquals(new IstatTerritorySync.Outcome(0, 0, 0), sync.synchronize());
    }

    @Test void bordersAreRealSymmetricAndUnique() {
        int directed = 0;
        for (var e : istat.all()) {
            var near = repository.adjacentCodes(e.code());
            assertEquals(istat.neighbors(e.code()), near);
            for (String other : near) assertTrue(repository.adjacentCodes(other).contains(e.code()));
            directed += near.size();
        }
        assertEquals(1508 * 2, directed);
        assertTrue(lookup.isLocal(code("Eboli"), code("Battipaglia")));
        assertFalse(lookup.isLocal(code("Napoli"), code("Salerno")));
    }

    @Test void islandsOnlyBorderTheirOwnIsland() {
        assertTrue(repository.adjacentCodes(code("Procida")).isEmpty());
        assertEquals(java.util.Set.of(code("Anacapri")), repository.adjacentCodes(code("Capri")));
    }

    @Test void removesAWrongBorderBetweenOfficialMunicipalitiesAndRefusesManualOnes() {
        repository.setBorder(code("Napoli"), code("Salerno"), true);
        assertEquals(1, sync.synchronize().bordersRemoved());
        as("banco");
        assertThrows(IllegalStateException.class, () -> territory.setBorder(code("Napoli"), code("Salerno"), true));
        SecurityContextHolder.clearContext();
    }

    @Test void demoCodesAreTheSamePlaceAsTheirOfficialMunicipality() {
        assertEquals(code("Vico Equense"), lookup.canonicalCode("DEMO-CENTRE"));
        assertTrue(lookup.isLocal("DEMO-CENTRE", code("Vico Equense")));
        for (var pair : new String[][]{{"DEMO-CENTRE", "DEMO-NEIGHBOR"}, {"DEMO-NEIGHBOR", "DEMO-OUTSIDE"}}) {
            assertTrue(lookup.isLocal(pair[0], pair[1]), pair[0] + " " + pair[1]);
        }
    }

    @Test void matchingFindsTheSameAndTheAdjacentMunicipality() {
        UUID requester = opt("Eboli", "opt_t_richiedente"), same = opt("Eboli", "opt_t_stesso"),
                near = opt("Battipaglia", "opt_t_vicino"), far = opt("Napoli", "opt_t_lontano");
        for (String user : new String[]{"opt_t_stesso", "opt_t_vicino", "opt_t_lontano"}) {
            as(user);
            var offer = offers.submitOffer(TestOffers.schoolSupport());
            as("banco");
            offers.approve(offer.id(), offer.version());
        }
        as("opt_t_richiedente");
        UUID request = requests.submitRequestForMeasure(DemoCatalogSeed.SCHOOL_SUPPORT);
        as("banco");
        requests.startProcessing(request);
        var found = matching.findCandidates(request).candidates().stream()
                .filter(c -> java.util.Set.of(same, near, far, requester).contains(c.provider().id())).toList();
        SecurityContextHolder.clearContext();
        // Napoli non confina con Eboli: l'OPT lontana non e un candidato, per quanto libera.
        assertEquals(java.util.List.of(same, near), found.stream().map(c -> c.provider().id()).toList());
        assertEquals(java.util.List.of(GeographicArea.SAME_MUNICIPALITY, GeographicArea.ADJACENT_MUNICIPALITY),
                found.stream().map(c -> c.area()).toList());
    }

    @Autowired it.picus.identity.application.OptAccountManagementService accounts;

    private UUID opt(String city, String username) {
        UUID id = UUID.randomUUID();
        organizations.create(new Organization(id, "Sintetica " + username, "Via Roma 1", null, city, null, null, null));
        initializer.initialize(id);
        as("banco");
        accounts.createAccount(id, username, "password-sintetica-territorio-v366");
        SecurityContextHolder.clearContext();
        return id;
    }
}
