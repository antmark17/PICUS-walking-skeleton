package it.picus.identity.web;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.territory.application.DemoTerritorySeed;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "PICUS_DEMO_PASSWORD=password-sintetica-operator-mvc")
@AutoConfigureMockMvc
class OperatorManagementMvcIntegrationTest {
    private static final String BASE = "/banco/operators/registry";
    private static final String PASSWORD = "password-sintetica-operator-mvc";
    private static final String NEW_PASSWORD = "nuova-password-sintetica-mvc";
    @Autowired private MockMvc mvc;
    @Autowired private OperatorRepository operators;
    @Autowired private OperatorAccountService accounts;

    @Test
    void bancoRendersPagesAndRegistersPaidOperator() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        mvc.perform(get(BASE).session(banco)).andExpect(status().isOk())
                .andExpect(view().name("banco/operator-registry/index"))
                .andExpect(content().string(containsString("Registro operatori")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        String username = username();
        mvc.perform(post(BASE + "/create").session(banco).with(csrf())
                .param("firstName", "Nuovo").param("lastName", "Professionista")
                .param("type", "INTERNO_BANCO").param("email", "test@example.test").param("phone", "+39 000 000 0000")
                .param("municipalityCode", DemoTerritorySeed.CENTRE)
                .param("measureIds", DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT.toString(), DemoCatalogSeed.SCHOOL_SUPPORT.toString())
                .param("organizationId", "").param("username", username).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("workflowSuccess"));
        var account = accounts.findByUsername(username).orElseThrow();
        Operator operator = operators.findById(account.operatorId()).orElseThrow();
        assertEquals(2, operator.measureIds().size());
        assertEquals(DemoTerritorySeed.CENTRE, operator.municipalityCode());
        mvc.perform(get(BASE + "/" + operator.id()).session(banco)).andExpect(status().isOk())
                .andExpect(view().name("banco/operator-registry/detail"))
                .andExpect(content().string(containsString(username)))
                .andExpect(content().string(not(containsString(account.passwordHash()))));
        login(username, PASSWORD);
    }

    @Test
    void downgradeAndExplicitRestoreInvalidateOldSessionEvenBeforeNextRequest() throws Exception {
        Operator op = createPaid();
        String username = username();
        accounts.create(op.id(), username, PASSWORD);
        MockHttpSession banco = login("banco", PASSWORD);
        MockHttpSession oldSession = login(username, PASSWORD);
        long version = operators.findVersioned(op.id()).orElseThrow().version();
        mvc.perform(post(BASE + "/" + op.id() + "/update").session(banco).with(csrf())
                .param("version", Long.toString(version)).param("active", "true")
                .param("firstName", "Operatore").param("lastName", "Test")
                .param("type", "ESTERNO_OPT").param("organizationId", DemoOrganizationIds.OPT_A.toString())
                .param("email", "test@example.test").param("phone", "+39 000 000 0000")
                .param("municipalityCode", DemoTerritorySeed.CENTRE).param("measureIds", DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT.toString()))
                .andExpect(flash().attributeExists("workflowSuccess"));
        assertFalse(accounts.findByOperatorId(op.id()).orElseThrow().enabled());
        mvc.perform(formLogin().user(username).password(PASSWORD)).andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        long newVersion = operators.findVersioned(op.id()).orElseThrow().version();
        mvc.perform(post(BASE + "/" + op.id() + "/update").session(banco).with(csrf())
                .param("version", Long.toString(newVersion)).param("active", "true")
                .param("firstName", "Operatore").param("lastName", "Test").param("type", "ESTERNO_BANCO")
                .param("email", "test@example.test").param("phone", "+39 000 000 0000")
                .param("municipalityCode", DemoTerritorySeed.CENTRE).param("measureIds", DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT.toString()))
                .andExpect(flash().attributeExists("workflowSuccess"));
        assertFalse(accounts.findByOperatorId(op.id()).orElseThrow().enabled());
        mvc.perform(post(BASE + "/" + op.id() + "/account/restore").session(banco).with(csrf())
                .param("newPassword", NEW_PASSWORD)).andExpect(flash().attributeExists("workflowError"));
        assertFalse(accounts.findByOperatorId(op.id()).orElseThrow().enabled());
        mvc.perform(post(BASE + "/" + op.id() + "/account/restore").session(banco).with(csrf())
                .param("newPassword", NEW_PASSWORD).param("confirmed", "true"))
                .andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get("/health").session(oldSession)).andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        assertTrue(oldSession.isInvalid());
        mvc.perform(formLogin().user(username).password(PASSWORD)).andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        mvc.perform(get("/health").session(login(username, NEW_PASSWORD))).andExpect(status().isOk());
    }

    @Test
    void accountActionsRequireBancoAndCsrfAndExplicitRevocation() throws Exception {
        Operator op = createPaid();
        String username = username();
        accounts.create(op.id(), username, PASSWORD);
        MockHttpSession banco = login("banco", PASSWORD);
        MockHttpSession operator = login(username, PASSWORD);
        MockHttpSession reportsSession = login(username, PASSWORD);
        MockHttpSession opt = login("opt_a", PASSWORD);
        String path = BASE + "/" + op.id() + "/account/disable";
        mvc.perform(get(BASE).session(operator)).andExpect(status().isForbidden());
        mvc.perform(get(BASE).session(opt)).andExpect(status().isForbidden());
        mvc.perform(post(path).session(operator).with(csrf()).param("confirmed", "true")).andExpect(status().isForbidden());
        mvc.perform(post(path).session(banco).param("confirmed", "true")).andExpect(status().isForbidden());
        mvc.perform(post(path).session(banco).with(csrf())).andExpect(flash().attributeExists("workflowError"));
        assertTrue(accounts.findByOperatorId(op.id()).orElseThrow().enabled());
        mvc.perform(post(path).session(banco).with(csrf()).param("confirmed", "true")).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(post("/operator/proposals/" + UUID.randomUUID() + "/accept").session(operator).with(csrf()))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        mvc.perform(post("/operator/reports/" + UUID.randomUUID() + "/submit").session(reportsSession).with(csrf()))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        assertTrue(operator.isInvalid());
        assertTrue(reportsSession.isInvalid());
        assertTrue(operators.findById(op.id()).orElseThrow().active());
    }

    @Test
    void pagesUseReadableLabelsAndOfferOnlyAvailableAccountActions() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        mvc.perform(get(BASE).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"" + BASE + "/create\"")))
                .andExpect(content().string(containsString(">Operatore esterno OPT</option>")))
                .andExpect(content().string(not(containsString(">ESTERNO_OPT<"))))
                .andExpect(content().string(containsString("/css/picus-registry-v361.css")))
                .andExpect(content().string(containsString("/js/picus-registry-v361.js")));
        mvc.perform(get("/banco/organizations").session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + BASE + "\"")))
                .andExpect(content().string(containsString("href=\"/banco/organizations/registry\"")))
                .andExpect(content().string(containsString("id=\"opt-" + DemoOrganizationIds.OPT_A + "\"")));
        mvc.perform(get("/banco/catalog").session(banco)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("picus-registry-v361"))));

        Operator op = createPaid();
        String path = BASE + "/" + op.id();
        mvc.perform(get(path).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"version\"")))
                .andExpect(content().string(containsString("data-account-fields")))
                .andExpect(content().string(containsString(path + "/account/create")));

        accounts.create(op.id(), username(), PASSWORD);
        mvc.perform(get(path).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString(path + "/account/reset-password")))
                .andExpect(content().string(containsString(path + "/account/disable")))
                .andExpect(content().string(not(containsString(path + "/account/restore"))))
                .andExpect(content().string(not(containsString("data-account-fields"))));

        accounts.disable(op.id());
        mvc.perform(get(path).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString(path + "/account/restore")))
                .andExpect(content().string(not(containsString(path + "/account/disable"))));

        Operator external = operators.create(new Operator(UUID.randomUUID(), "Esterno", "Test",
                OperatorType.ESTERNO_OPT, null, null, true, DemoOrganizationIds.OPT_A));
        mvc.perform(get(BASE + "/" + external.id()).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("non hanno un account personale")))
                .andExpect(content().string(not(containsString("/account/"))));
    }

    private Operator createPaid() {
        return operators.create(new Operator(UUID.randomUUID(), "Operatore", "Test", OperatorType.INTERNO_BANCO, null, null, true, null));
    }
    private String username() { return "operator_" + UUID.randomUUID().toString().replace("-", ""); }
    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(formLogin().user(username).password(password))
                .andExpect(authenticated().withUsername(username)).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }
}
