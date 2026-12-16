package it.picus.integration;

import it.picus.matching.api.*;
import it.picus.requests.api.RequestUseCases;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.organizations.official.OfficialOptDataset;
import it.picus.organizations.official.OfficialOptImporter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.providers.api.ProviderOfferStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/** Opt-in dataset on an isolated database: scenarios, approval workflow, idempotence and the dedicated-database guard. */
@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-dataset-v366",
        "spring.datasource.url=jdbc:h2:mem:v366-synthetic;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "picus.territory.istat-sync=true",
        "picus.demo.synthetic=true"
})
@ActiveProfiles("integrated-demo")
class SyntheticDemoDatasetIntegrationTest {
    @Autowired SyntheticDemoDataset dataset;

    @Test void onlyADedicatedDatabaseIsAccepted() {
        assertFalse(SyntheticDemoDataset.dedicated("jdbc:h2:file:./.local-data/v36/picus-demo;DB_CLOSE_ON_EXIT=FALSE"));
        assertTrue(SyntheticDemoDataset.dedicated("jdbc:h2:file:./.local-data/video/picus-video"));
    }

    @Autowired OfficialOptImporter importer;
    @Autowired OperationalMunicipalityInitializer initializer;
    @Autowired ProviderOfferUseCases offers;
    @Autowired UserDetailsService users;
    @Autowired RequestUseCases requests;
    @Autowired MatchingUseCases matching;
    @Autowired it.picus.identity.application.OptAccountManagementService accounts;

    @Test void populatesAcrossFiveProvincesThroughTheApprovalWorkflowOnlyOnce() throws Exception {
        try (var in = new ClassPathResource("data/official-opt/opt-campania-2026-12-15.json").getInputStream()) {
            importer.importOrganizations(OfficialOptDataset.read(in), false);
        }
        initializer.initializeAll();
        int added = dataset.populate();
        assertEquals(0, dataset.populate());
        var user = users.loadUserByUsername("banco");
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        var all = offers.listForBanco();
        SecurityContextHolder.clearContext();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        var synthetic = all.stream().filter(o -> accounts.findAccount(o.organizationId())
                .map(a -> a.username().startsWith("opt_demo_")).orElse(false)).toList();
        SecurityContextHolder.clearContext();
        assertEquals(added, synthetic.size());
        assertTrue(synthetic.stream().allMatch(o -> o.status() == ProviderOfferStatus.APPROVED));
        long organizations = synthetic.stream().map(o -> o.organizationId()).distinct().count();
        assertTrue(organizations >= 35 && organizations <= 40, "OPT: " + organizations);
        assertTrue(dataset.rankingScenario());
        assertFalse(dataset.rankingScenario());
        assertSameTownOperatorBeatsBusierNeighbouringOpt();
        System.out.println("SIMULATO opt=" + organizations + " offerte=" + added
                + " misure=" + synthetic.stream().map(o -> o.measureId()).distinct().count());
    }

    /** The committee's case: a same-town programme operator with 1 appointment comes before a neighbouring OPT with 5. */
    private void assertSameTownOperatorBeatsBusierNeighbouringOpt() {
        as("opt_demo_01");
        var request = requests.submitRequestForMeasure(DemoCatalogSeed.FOOD_EDUCATION);
        as("banco");
        requests.startProcessing(request);
        var candidates = matching.findCandidates(request).candidates();
        SecurityContextHolder.clearContext();
        var first = candidates.getFirst();
        assertEquals(ProviderKind.PROGRAM_OPERATOR, first.provider().kind());
        assertEquals(GeographicArea.SAME_MUNICIPALITY, first.area());
        var busy = candidates.stream().filter(c -> c.activeAppointmentLoad().orElse(0) >= SyntheticDemoDataset.NEIGHBOR_LOAD
                && c.provider().kind() == ProviderKind.OPT && c.area() == GeographicArea.ADJACENT_MUNICIPALITY).findFirst().orElseThrow();
        assertTrue(first.activeAppointmentLoad().orElseThrow() < busy.activeAppointmentLoad().orElseThrow());
        for (int i = 1; i < candidates.size(); i++) {
            assertTrue(candidates.get(i - 1).area().ordinal() <= candidates.get(i).area().ordinal(), "territorio prima di tutto");
        }
    }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    }
}
