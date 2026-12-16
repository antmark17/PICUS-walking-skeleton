package it.picus.integration;

import static org.junit.jupiter.api.Assertions.*;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.matching.api.*;
import it.picus.requests.api.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/** L'ambiente accademico da database vuoto: catalogo, scenari completi e ordine dei candidati dimostrato. */
@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-scenari-v369",
        "spring.datasource.url=jdbc:h2:mem:v369-academic;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "picus.mail.directory=${java.io.tmpdir}/picus-v369-academic-mail",
        "picus.geocoding.anncsu.path=",
        "picus.territory.istat-sync=true"
})
// Nell'applicazione "academic" attiva anche "integrated-demo" (gruppo di profili): nei test vanno indicati entrambi.
@ActiveProfiles({"integrated-demo", "academic"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AcademicScenarioIntegrationTest {
    @Autowired AcademicScenario scenario;
    @Autowired RequestUseCases requests;
    @Autowired RequestReadUseCases reads;
    @Autowired AppointmentUseCases appointments;
    @Autowired MatchingUseCases matching;
    @Autowired CatalogUseCases catalog;
    @Autowired it.picus.catalog.api.MeasureLookup measures;
    @Autowired UserDetailsService users;

    @Test void anEmptyDatabaseYieldsEveryScenarioAndTheExpectedOrder() {
        // Gli scenari sono gia stati creati all'avvio: una seconda esecuzione non aggiunge nulla.
        assertFalse(scenario.prepare(), "lo scenario di avvio deve essere completo");
        as("banco");
        var inactive = catalog.listForBanco().stream().filter(m -> !m.active()).map(m -> m.id()).toList();
        assertTrue(inactive.isEmpty());
        assertEquals(7, catalog.listForBanco().size());
        for (var id : AcademicDatasetLoader.NOT_OFFERED) {
            assertTrue(measures.findById(id).isPresent());
            assertTrue(catalog.listForBanco().stream().noneMatch(m -> m.id().equals(id)));
        }
        var all = requests.listForBanco();
        var statuses = all.stream().map(r -> r.status().name()).distinct().sorted().toList();
        System.out.println("SCENARI richieste=" + all.size() + " stati=" + statuses
                + " appuntamenti=" + appointments.listForBanco().size());
        assertTrue(statuses.containsAll(List.of("DA_VALUTARE", "IN_ELABORAZIONE", "COMPLETATA", "RIFIUTATA")), statuses.toString());
        assertTrue(appointments.listForBanco().size() >= 6);
        assertTrue(appointments.listForBanco().stream().anyMatch(a -> a.details().position() != null));

        as("opt_demo_01");
        var request = requests.submitRequestForMeasure(DemoCatalogSeed.LEGAL_PROTECTION);
        as("banco");
        requests.startProcessing(request);
        var found = matching.findCandidates(request);
        var ranking = found.candidates().stream()
                .map(c -> c.provider().kind() + " " + c.area() + " " + c.activeAppointmentLoad().orElse(0)).toList();
        System.out.println("ORDINE " + ranking);
        assertEquals(List.of(
                "PROGRAM_OPERATOR SAME_MUNICIPALITY",
                "OPT SAME_MUNICIPALITY",
                "OPT SAME_MUNICIPALITY",
                "PROGRAM_OPERATOR ADJACENT_MUNICIPALITY",
                "OPT ADJACENT_MUNICIPALITY"), ranking.stream().map(x -> x.substring(0, x.lastIndexOf(' '))).toList());
        var opts = found.candidates().subList(1, 3);
        assertTrue(opts.get(0).activeAppointmentLoad().orElseThrow() < opts.get(1).activeAppointmentLoad().orElseThrow(),
                "a parita di fascia precede chi ha meno appuntamenti");
    }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    }
}
