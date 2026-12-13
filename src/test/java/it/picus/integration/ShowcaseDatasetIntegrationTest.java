package it.picus.integration;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.providers.api.ProfessionalOfferUseCases;
import it.picus.requests.api.AppointmentUseCases;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.api.AppointmentStatus;
import it.picus.requests.domain.RequestStatus;
import it.picus.reporting.api.QuarterlyReportUseCases;
import it.picus.reporting.api.OptStatisticsUseCases;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import it.picus.requests.api.RequestView;
import java.util.Map;
import java.util.List;
import java.util.regex.Pattern;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-showcase",
        "spring.datasource.url=jdbc:h2:mem:picus-showcase-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles({"integrated-demo", "showcase"})
@AutoConfigureMockMvc
class ShowcaseDatasetIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ShowcaseDataset dataset;
    @Autowired UserDetailsService users;
    @Autowired RequestUseCases requests;
    @Autowired AppointmentUseCases appointments;
    @Autowired CatalogUseCases catalog;
    @Autowired TerritoryUseCases territory;
    @Autowired ProviderOfferUseCases offers;
    @Autowired ProfessionalOfferUseCases professionals;
    @Autowired QuarterlyReportUseCases reports;
    @Autowired OptStatisticsUseCases statistics;

    @Test void seedUsesRealFlowsAndDoesNotDuplicateOnRestart() {
        try {
            as("banco");
            assertEquals(25, requests.listForBanco().size());
            assertEquals(Set.of(RequestStatus.DA_VALUTARE, RequestStatus.IN_ELABORAZIONE,
                    RequestStatus.COMPLETATA, RequestStatus.RIFIUTATA, RequestStatus.ANNULLATA),
                    requests.listForBanco().stream().map(r -> r.status()).collect(Collectors.toSet()));
            assertEquals(12, appointments.listForBanco().size());
            assertEquals(Set.of(AppointmentStatus.PENDING_CONFIRMATION, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PUBLISHED, AppointmentStatus.PERFORMED, AppointmentStatus.CANCELLED),
                    appointments.listForBanco().stream().map(a -> a.status()).collect(Collectors.toSet()));
            assertEquals(19, catalog.listForBanco().size());
            assertEquals(6, territory.listMunicipalities().size());
            assertEquals(8, offers.listForBanco().size());
            assertEquals(9, professionals.listForBanco().size());
            var ids = requests.listForBanco().stream().map(r -> r.id()).collect(Collectors.toSet());
            var measureIds = catalog.listForBanco().stream().map(m -> m.id()).collect(Collectors.toSet());
            dataset.run(new DefaultApplicationArguments(new String[0]));
            assertEquals(measureIds, catalog.listForBanco().stream().map(m -> m.id()).collect(Collectors.toSet()));
            assertEquals(ids, requests.listForBanco().stream().map(r -> r.id()).collect(Collectors.toSet()));
            as("opt_a"); assertEquals(3, statistics.listMine().size());
            as("opt_b"); assertEquals(3, statistics.listMine().size());
            as("operator_internal"); assertEquals(2, reports.listMine().size());
            as("operator_external"); assertEquals(2, reports.listMine().size());
        } finally { SecurityContextHolder.clearContext(); }
    }
    /** V34.9.2: render the real Thymeleaf views for all seeded states, not just HTTP status. */
    @Test void bancoRendersEveryRequestAndItsWorkflow() throws Exception {
        var login = mvc.perform(formLogin().user("banco").password("password-sintetica-showcase"))
                .andExpect(status().is3xxRedirection()).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(session);
        List<RequestView> rows;
        try {
            as("banco");
            rows = List.copyOf(requests.listForBanco());
        } finally { SecurityContextHolder.clearContext(); }
        assertEquals(25, rows.size());
        var result = mvc.perform(get("/banco/requests").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"bancoNextPage\"")))
                .andReturn();
        String html = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(25L, Pattern.compile("class=\"request-row\"").matcher(html).results().count());
        var model = result.getModelAndView();
        assertNotNull(model);
        var labels = (Map<?, ?>) model.getModel().get("nextActionLabels");
        var actors = (Map<?, ?>) model.getModel().get("nextActionActors");
        assertNotNull(labels);
        assertNotNull(actors);
        assertEquals(rows.size(), labels.size());
        assertEquals(rows.size(), actors.size());
        for (var row : rows) {
            assertTrue(html.contains("/banco/requests/" + row.id() + "/workflow"));
            var detail = mvc.perform(get("/banco/requests/{id}/workflow", row.id()).session(session))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("id=\"g3-workflow-content\"")))
                    .andExpect(content().string(containsString("g3-operational-status")))
                    .andReturn();
            var detailModel = detail.getModelAndView();
            assertNotNull(detailModel);
            assertEquals(labels.get(row.id()), detailModel.getModel().get("nextActionLabel"), row.id().toString());
            assertEquals(actors.get(row.id()), detailModel.getModel().get("nextActionActor"), row.id().toString());
            assertTrue(detail.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)
                    .contains((String) labels.get(row.id())), row.id().toString());
        }
        mvc.perform(get("/banco/appointments").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"g3-appointment-list\"")));
    }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
}
