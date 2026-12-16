package it.picus.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Le pagine aggiunte si renderizzano e restano riservate ai ruoli previsti. */
@SpringBootTest(properties = "PICUS_DEMO_PASSWORD=password-sintetica-pagine")
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class NewPagesMvcIntegrationTest {
    @Autowired MockMvc mvc;

    private MockHttpSession banco() throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user("banco").password("password-sintetica-pagine"))
                .andExpect(authenticated()).andReturn().getRequest().getSession(false);
    }

    @Test void theSummaryAndItsExportAreForTheBancoOnly() throws Exception {
        var session = banco();
        mvc.perform(get("/banco/summary").session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Richieste registrate")))
                .andExpect(content().string(containsString("Esporta CSV")));
        mvc.perform(get("/banco/summary").param("status", "COMPLETATA").param("from", "2026-01-01")
                        .session(session))
                .andExpect(status().isOk());
        mvc.perform(get("/banco/summary/export.csv").session(session))
                .andExpect(status().isOk()).andExpect(header().string("Content-Disposition", containsString("picus-riepilogo.csv")));
        mvc.perform(get("/banco/summary").with(user("opt").roles("OPT"))).andExpect(status().isForbidden());
        mvc.perform(get("/banco/summary/export.csv").with(user("op").roles("OPERATORE"))).andExpect(status().isForbidden());
    }

    @Test void theVerificationPageIsPublicAndNeverConfirmsOnAPlainVisit() throws Exception {
        mvc.perform(get("/notifications/verify").param("token", "abc"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Conferma indirizzo")));
        mvc.perform(post("/notifications/verify").param("token", "abc")).andExpect(status().isForbidden());
        mvc.perform(post("/notifications/verify").param("token", "abc").with(csrf()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("non è valido")));
    }
}
