package it.picus.requests.web;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.matching.api.MatchingResult;
import it.picus.matching.api.ProviderKind;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.providers.api.ProfessionalOfferView;
import it.picus.providers.api.ProviderOfferStatus;
import it.picus.providers.api.ProviderOfferView;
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
        mvc.perform(get(BANCO).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"professional-" + personal.id() + "-approve\"")))
                .andExpect(content().string(containsString("id=\"professional-" + personal.id() + "-reject\"")))
                .andExpect(content().string(not(containsString("id=\"professional-" + personal.id() + "-suspend\""))))
                .andExpect(content().string(containsString("Disponibilità settimanale")));

        mvc.perform(get(OWN + "/" + personal.id()).session(other)).andExpect(status().isNotFound());
        mvc.perform(post(OWN + "/" + personal.id() + "/decision").session(operator).with(csrf())
                .param("version", "" + personal.version()).param("operation", "approve").param("confirmed", "true"))
                .andExpect(status().isForbidden());
        mvc.perform(get(BANCO + "/" + personal.id()).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Approva")))
                .andExpect(content().string(containsString("g3-professional-summary")))
                .andExpect(content().string(containsString("Vico Equense")))
                .andExpect(content().string(containsString("In attesa di approvazione")))
                .andExpect(content().string(containsString("Lunedì")))
                .andExpect(content().string(not(containsString("Candidabile nel matching"))))
                .andExpect(content().string(containsString("id=\"professional-reject\"")))
                .andExpect(content().string(not(containsString("id=\"professional-suspend\""))))
                .andExpect(content().string(not(containsString("name=\"municipalityCode\""))));
        mvc.perform(post(BANCO + "/" + personal.id() + "/decision").session(banco).with(csrf())
                .param("version", "" + personal.version()).param("operation", "approve"))
                .andExpect(redirectedUrl(BANCO)).andExpect(flash().attributeExists("workflowError"));
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, offers(BANCO, banco).stream()
                .filter(o -> o.id().equals(personal.id())).findFirst().orElseThrow().status());
        mvc.perform(get(OWN + "/" + personal.id()).session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ritira offerta")));
        approve(banco, personal);
        mvc.perform(get(BANCO + "/" + personal.id()).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"professional-suspend\"")))
                .andExpect(content().string(not(containsString("id=\"professional-reject\""))));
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
                .andExpect(content().string(not(containsString("data-candidate-choose=\"" + remote.id() + "\"")))).andReturn();
        var territorial = ((MatchingResult) model(search, "matching")).candidates().stream()
                .filter(c -> c.offerId().equals(personal.id())).findFirst().orElseThrow();
        var detail = (BancoRequestDetailView) model(search, "detail");
        long remoteVersion = offers(BANCO, banco).stream().filter(o -> o.id().equals(remote.id())).findFirst().orElseThrow().version();
        // Con un erogatore sul territorio il Centro PICUS non e proponibile, neppure con una richiesta HTTP diretta.
        mvc.perform(post(workflow + "/propose").session(banco).with(csrf())
                .param("offerId", remote.id().toString()).param("offerVersion", "" + remoteVersion)
                .param("cycle", "" + detail.currentSearchCycle()).param("selectionReason", "BANCO_OPERATIONAL_CHOICE")
                .param("acknowledged", "true"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowError"));
        mvc.perform(post(workflow + "/propose").session(banco).with(csrf())
                .param("offerId", personal.id().toString()).param("offerVersion", "" + territorial.offerVersion())
                .param("cycle", "" + detail.currentSearchCycle()).param("selectionReason", "FOLLOW_RECOMMENDATION")
                .param("acknowledged", "true"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowSuccess"));
        var first = ((BancoRequestDetailView) model(mvc.perform(get(workflow).session(banco)).andExpect(status().isOk()).andReturn(), "detail"))
                .proposals().getFirst().proposal();
        mvc.perform(post("/operator/proposals/" + first.id() + "/decline").session(operator).with(csrf())
                .param("version", "" + first.version()).param("reason", "SCHEDULE_NOT_COMPATIBLE"))
                .andExpect(redirectedUrl("/operator/proposals")).andExpect(flash().attributeExists("workflowSuccess"));
        // Rifiutata l'unica alternativa territoriale, compare il ripiego da remoto.
        var fallback = mvc.perform(get(workflow).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-candidate-choose=\"" + remote.id() + "\""))).andReturn();
        var candidate = ((MatchingResult) model(fallback, "matching")).remoteFallback().stream()
                .filter(c -> c.offerId().equals(remote.id())).findFirst().orElseThrow();
        mvc.perform(post(workflow + "/propose").session(banco).with(csrf())
                .param("offerId", remote.id().toString()).param("offerVersion", "" + candidate.offerVersion())
                .param("cycle", "" + ((BancoRequestDetailView) model(fallback, "detail")).currentSearchCycle())
                .param("selectionReason", "FOLLOW_RECOMMENDATION").param("acknowledged", "true"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowSuccess"));
        var proposed = (BancoRequestDetailView) model(mvc.perform(get(workflow).session(banco)).andExpect(status().isOk()).andReturn(), "detail");
        var proposal = proposed.proposals().stream().map(p -> p.proposal())
                .filter(p -> p.offerId().equals(remote.id())).findFirst().orElseThrow();
        mvc.perform(get("/operator/proposals").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Centro PICUS")));
        mvc.perform(post("/operator/proposals/" + proposal.id() + "/accept").session(other).with(csrf()).param("version", "" + proposal.version()))
                .andExpect(redirectedUrl("/operator/proposals")).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get("/operator/proposals").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa di programmazione")))
                .andExpect(content().string(not(containsString("appointmentId="))));
        mvc.perform(get(workflow).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Crea appuntamento")))
                .andExpect(content().string(containsString("Disponibilità dichiarata")))
                .andExpect(content().string(containsString("09:00–12:00")));
        var day = LocalDate.now(ZoneId.of("Europe/Rome")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        // A malformed URL must not mask unrelated errors in the declared calendar.
        var multiple = mvc.perform(post(workflow + "/appointment").session(banco).with(csrf())
                .param("assignmentId", proposal.id().toString()).param("date", day.plusDays(1).toString())
                .param("startTime", "22:20").param("endTime", "23:00")
                .param("mode", "REMOTE").param("videoUrl", "http://example.test/invalid"))
                .andExpect(redirectedUrl(workflow)).andReturn();
        var errors = (Map<?,?>) multiple.getFlashMap().get("appointmentFieldErrors");
        assertNotNull(errors);
        assertTrue(errors.keySet().containsAll(Set.of("date", "startTime", "endTime", "videoUrl")));
        mvc.perform(get(workflow).session(banco).flashAttrs(multiple.getFlashMap())).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"22:20\"")))
                .andExpect(content().string(containsString("value=\"http://example.test/invalid\"")))
                .andExpect(content().string(containsString("aria-describedby=\"create-" + proposal.id() + "-date-error\"")));
        var invalid = mvc.perform(post(workflow + "/appointment").session(banco).with(csrf()).param("assignmentId", proposal.id().toString())
                .param("date", day.toString()).param("startTime", "10:00").param("endTime", "09:00")
                .param("mode", "REMOTE").param("videoUrl", "https://example.test/colloquio"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("appointmentFieldErrors")).andReturn();
        mvc.perform(get(workflow).session(banco).flashAttrs(invalid.getFlashMap())).andExpect(status().isOk())
                .andExpect(content().string(containsString("L’ora finale deve essere successiva all’inizio.")))
                .andExpect(content().string(containsString("value=\"10:00\"")))
                .andExpect(content().string(containsString("value=\"https://example.test/colloquio\"")));
        mvc.perform(post(workflow + "/appointment").session(banco).with(csrf()).param("assignmentId", proposal.id().toString())
                .param("date", day.toString()).param("startTime", "10:00").param("endTime", "11:00")
                .param("mode", "REMOTE").param("videoUrl", "https://example.test/colloquio"))
                .andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get("/operator/appointments").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Centro PICUS")));
        var booked = (BancoRequestDetailView) model(mvc.perform(get(workflow).session(banco)).andExpect(status().isOk()).andReturn(), "detail");
        var appointment = booked.appointments().getFirst();
        mvc.perform(get("/operator/proposals").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Da confermare")))
                .andExpect(content().string(containsString("/operator/appointments?appointmentId=" + appointment.id())));
        mvc.perform(get("/operator/appointments").param("appointmentId", appointment.id().toString()).session(other))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model().attribute("appointmentFocus", true))
                .andExpect(content().string(containsString("id=\"appointment-" + appointment.id() + "\"")))
                .andExpect(content().string(containsString("Conferma dettagli")));
        mvc.perform(get("/operator/appointments").param("appointmentId", appointment.id().toString()).session(operator))
                .andExpect(status().isNotFound());
        mvc.perform(get("/opt/appointments").param("appointmentId", appointment.id().toString()).session(opt))
                .andExpect(status().isNotFound());
        mvc.perform(post("/operator/appointments/" + appointment.id() + "/confirm").session(other).with(csrf())
                .param("version", "" + appointment.version())).andExpect(redirectedUrl("/operator/appointments"))
                .andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get("/operator/proposals").session(other)).andExpect(status().isOk())
                .andExpect(content().string(containsString("In attesa di pubblicazione")));
        var confirmed = ((BancoRequestDetailView) model(mvc.perform(get(workflow).session(banco)).andExpect(status().isOk()).andReturn(), "detail")).appointments().getFirst();
        mvc.perform(post(workflow + "/publish").session(banco).with(csrf()).param("appointmentId", confirmed.id().toString())
                .param("version", "" + confirmed.version())).andExpect(redirectedUrl(workflow)).andExpect(flash().attributeExists("workflowSuccess"));
        String html = mvc.perform(get(target).session(opt)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String changeAction = "action=\"/opt/appointments/" + confirmed.id() + "/change-requests\"";
        assertEquals(1, html.split(java.util.regex.Pattern.quote(changeAction), -1).length - 1,
                "Expected exactly one change-request form for the published appointment");
        assertTrue(html.contains("<summary>Segnala modifica</summary>"));
        mvc.perform(get("/opt/dashboard").session(opt)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Prossimi appuntamenti")))
                .andExpect(content().string(containsString("data-opt-appointments-source href=\"/opt/appointments\"")));
        mvc.perform(get("/opt/appointments").session(opt)).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-appointment-id=\"" + confirmed.id() + "\"")))
                .andExpect(content().string(containsString("data-opt-appointment=\"PUBLISHED\"")))
                .andExpect(content().string(containsString("data-v352-time=\"10:00\"")))
                .andExpect(content().string(containsString("data-end=\"11:00\"")));
        mvc.perform(get("/banco/dashboard").session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Prossimi appuntamenti")));
    }

    @Test void withdrawnOffersShowTheirReasonInHistoryForOperatorAndOpt() throws Exception {
        String measure = DemoCatalogSeed.SERVICE_GUIDANCE.toString();
        var operator = login("operator_internal");
        mvc.perform(post(OWN + "/new").session(operator).with(csrf())
                .param("measureId", measure).param("municipalityCode", DemoTerritorySeed.CENTRE)
                .param("inPerson", "true").param("venue", "Studio sintetico")
                .param("day", "MONDAY").param("start", "09:00").param("end", "12:00"))
                .andExpect(redirectedUrl(OWN));
        var personal = offers(OWN, operator).stream().filter(o -> o.measureId().toString().equals(measure)).findFirst().orElseThrow();
        mvc.perform(post(OWN + "/" + personal.id() + "/decision").session(operator).with(csrf())
                .param("version", "" + personal.version()).param("operation", "suspend").param("confirmed", "true"))
                .andExpect(redirectedUrl(OWN)).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get(OWN + "/" + personal.id()).session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ritiro dell’offerta")));

        var opt = login("opt_a");
        String optOffers = "/opt/measures?tab=offers";
        mvc.perform(post("/opt/measures/new").session(opt).with(csrf())
                .param("measureId", measure).param("inPerson", "true").param("venue", "Sede sintetica")
                .param("day", "MONDAY").param("start", "09:00").param("end", "12:00"))
                .andExpect(redirectedUrl(optOffers));
        var own = ((List<?>) model(mvc.perform(get(optOffers).session(opt)).andExpect(status().isOk()).andReturn(), "offers"))
                .stream().map(ProviderOfferView.class::cast)
                .filter(o -> o.measureId().toString().equals(measure)).findFirst().orElseThrow();
        mvc.perform(post("/opt/measures/" + own.id() + "/suspend").session(opt).with(csrf())
                .param("version", "" + own.version()).param("confirmed", "true"))
                .andExpect(redirectedUrl(optOffers)).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get("/opt/measures/" + own.id()).session(opt)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ritiro dell’offerta")));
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
