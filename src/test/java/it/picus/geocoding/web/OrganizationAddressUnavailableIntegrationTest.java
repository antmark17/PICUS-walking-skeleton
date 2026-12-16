package it.picus.geocoding.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** No ANNCSU archive and no Geoapify key: the registry must keep working, only without suggestions. */
@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-indirizzi",
        "picus.anncsu.archive-file=./target/test-no-such-archive/anncsu.mv.db",
        "picus.geocoding.geoapify.api-key="
})
@AutoConfigureMockMvc
class OrganizationAddressUnavailableIntegrationTest {
    @Autowired MockMvc mvc;

    private MockHttpSession banco() throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user("banco").password("password-sintetica-indirizzi"))
                .andReturn().getRequest().getSession(false);
    }

    @Test
    void searchesReportUnavailableInsteadOfFailing() throws Exception {
        mvc.perform(get("/banco/api/address/municipalities").param("q", "napoli").session(banco()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void verificationDegradesToUnverifiedAndNeverErrors() throws Exception {
        mvc.perform(post("/banco/api/address/verify").session(banco()).with(csrf())
                        .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("unverified"));
    }

    @Test
    void creatingAnOrganizationStillWorks() throws Exception {
        mvc.perform(post("/banco/organizations/registry/create").session(banco()).with(csrf())
                        .param("name", "OPT Senza Archivio").param("city", "Napoli").param("street", "Via Toledo").param("civic", "1")
                        .param("username", "opt_senza_archivio").param("password", "password-lunga-12345"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void registryPageRendersTheAddressFields() throws Exception {
        mvc.perform(get("/banco/organizations/registry").session(banco())).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-address-group")))
                .andExpect(content().string(containsString("picus-address-v365.js")));
    }
}
