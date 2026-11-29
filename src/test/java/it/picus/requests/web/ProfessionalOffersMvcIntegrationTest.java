package it.picus.requests.web;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.matching.api.MatchingResult;
import it.picus.matching.api.ProviderKind;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.providers.api.ProfessionalOfferView;
import it.picus.providers.api.ProviderOfferStatus;
import it.picus.requests.api.BancoRequestDetailView;
import it.picus.territory.application.DemoTerritorySeed;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-offerte-mvc",
        "spring.datasource.url=jdbc:h2:mem:professional-offers-mvc;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("integrated-demo")
@AutoConfigureMockMvc
class ProfessionalOffersMvcIntegrationTest {
    private static final String OWN = "/operator/professional-offers";
    private static final String BANCO = "/banco/professional-offers";
    @Autowired MockMvc mvc;

    @Test void personalAndRemoteOffersAreManagedAndReachMatchingAndRemoteAppointment() throws Exception {
        var operator = login("operator_internal");
        var other = login("operator_external");
        var banco = login("banco");
        var opt = login("opt_a");
        String measure = DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT.toString();
        mvc.perform(get("/operator/profile").session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString(OWN)));
        mvc.perform(get(OWN + "/new").session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"municipalityCode\"")));
        mvc.perform(get(BANCO + "/new").session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"operatorId\"")));
        mvc.perform(get(BANCO).session(operator)).andExpect(status().isForbidden());
        mvc.perform(get(OWN).session(opt)).andExpect(status().isForbidden());
        mvc.perform(post(OWN + "/new").session(operator)).andExpect(status().isForbidden());
        mvc.perform(post(OWN + "/new").session(operator).with(csrf())
                .param("measureId", measure).param("municipalityCode", DemoTerritorySeed.CENTRE)
                .param("inPerson", "true").param("venue", "Studio sintetico")
                .param("day", "MONDAY").param("start", "09:00").param("end", "12:00"))
                .andExpect(redirectedUrl(OWN));
        var personal = offers(OWN, operator).stream().filter(o -> o.measureId().toString().equals(measure)).findFirst().orElseThrow();
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, personal.status());
        mvc.perform(get(OWN + "/" + personal.id()).session(other)).andExpect(status().isNotFound());
        mvc.perform(post(OWN + "/" + personal.id() + "/decision").session(operator).with(csrf())
                .param("version", "" + personal.version()).param("operation", "approve").param("confirmed", "true"))
                .andExpect(status().isForbidden());
        mvc.perform(get(BANCO + "/" + personal.id()).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Approva")))
                .andExpect(content().string(containsString("g3-professional-summary")))
                .andExpect(content().string(containsString("id=\"professional-reject\"")))
                .andExpect(content().string(not(containsString("name=\"municipalityCode\""))));
        mvc.perform(post(BANCO + "/" + personal.id() + "/decision").session(banco).with(csrf())
                .param("version", "" + personal.version()).param("operation", "approve"))
                .andExpect(redirectedUrl(BANCO)).andExpect(flash().attributeExists("workflowError"));
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, offers(BANCO, banco).stream()
                .filter(o -> o.id().equals(personal.id())).findFirst().orElseThrow().status());
        approve(banco, personal);
        mvc.perform(post(BANCO + "/new").session(banco).with(csrf())
                .param("measureId", measure).param("operatorId", DemoOperatorIds.EXTERNAL.toString())
                .param("day", "MONDAY").param("start", "09:00").param("end", "12:00"))
                .andExpect(redirectedUrl(BANCO));
        var remote = offers(BANCO, banco).stream().filter(o -> o.kind() == ProviderKind.PICUS_REMOTE && o.measureId().toString().equals(measure)).findFirst().orElseThrow();
        assertTrue(remote.municipalityCode().isEmpty());
        mvc.perform(get(BANCO + "/" + remote.id()).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("g3-professional-edit")))
                .andExpect(content().string(containsString("Salva offerta")))
                .andExpect(content().string(not(containsString("name=\"municipalityCode\""))));
        approve(banco, remote);
        assertTrue(offers(BANCO, banco).stream().filter(o -> Set.of(personal.id(), remote.id()).contains(o.id())).allMatch(ProfessionalOfferView::eligible));
        assertTrue(offers(OWN, other).stream().noneMatch(o -> o.id().equals(remote.id())));

        String target = mvc.perform(post("/opt/requests").session(opt).with(csrf()).param("misuraRichiesta", "Sostegno psicologico"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        String requestId = target.substring(target.lastIndexOf('/') + 1);
        String workflow = "/banco/requests/" + requestId + "/workflow";
        mvc.perform(post("/banco/requests/" + requestId + "/start").session(banco).with(csrf())).andExpect(status().is3xxRedirection());
        var search = mvc.perform(get(workflow).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-candidate-choose=\"" + personal.id() + "\"")))
                .andExpect(content().string(containsString("data-candidate-choose=\"" + remote.id() + "\""))).andReturn();
        var matching = (MatchingResult) model(search, "matching");
        var candidate = matching.remoteFallback().stream().filter(c -> c.offerId().equals(remote.id())).findFirst().orElseThrow();
        var detail = (BancoRequestDetailView) model(search, "detail");
        mvc.perform(post(workflow + "/propose").session(banco).with(csrf())
                .param("offerId", remote.id().toString()).param("offerVersion", "" + candidate.offerVersion())
                .param("cycle", "" + detail.currentSearchCycle()).param("selectionReason", "BANCO_OPERATIONAL_CHOICE")
                .param("acknowledged", "true"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowSuccess"));
        var proposed = (BancoRequestDetailView) model(mvc.perform(get(workflow).session(banco)).andExpect(status().isOk()).andReturn(), "detail");
        var proposal = proposed.proposals().getFirst().proposal();
        mvc.perform(get("/operator/proposals").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Centro PICUS")));
        mvc.perform(post("/operator/proposals/" + proposal.id() + "/accept").session(other).with(csrf()).param("version", "" + proposal.version()))
                .andExpect(redirectedUrl("/operator/proposals")).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get(workflow).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Crea appuntamento")));
        var day = LocalDate.now(ZoneId.of("Europe/Rome")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        mvc.perform(post(workflow + "/appointment").session(banco).with(csrf()).param("assignmentId", proposal.id().toString())
                .param("date", day.toString()).param("startTime", "10:00").param("endTime", "11:00")
                .param("mode", "REMOTE").param("videoUrl", "https://example.test/colloquio"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get("/operator/appointments").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Centro PICUS")));
    }

    private void approve(MockHttpSession banco, ProfessionalOfferView o) throws Exception {
        mvc.perform(post(BANCO + "/" + o.id() + "/decision").session(banco).with(csrf())
                .param("version", "" + o.version()).param("operation", "approve").param("confirmed", "true"))
                .andExpect(redirectedUrl(BANCO)).andExpect(flash().attributeExists("workflowSuccess"));
    }
    @SuppressWarnings("unchecked")
    private List<ProfessionalOfferView> offers(String path, MockHttpSession session) throws Exception {
        return (List<ProfessionalOfferView>) model(mvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn(), "offers");
    }
    private static Object model(MvcResult result, String key) { return Objects.requireNonNull(result.getModelAndView()).getModel().get(key); }
    private MockHttpSession login(String user) throws Exception {
        return (MockHttpSession) Objects.requireNonNull(mvc.perform(formLogin().user(user).password("password-sintetica-offerte-mvc"))
                .andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession(false));
    }
}
