package it.picus.identity.web;

import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-mvc-opt"
})
@AutoConfigureMockMvc
class OptManagementMvcIntegrationTest {

    private static final String BASE =
            "/banco/organizations/registry";

    private static final String PASSWORD =
            "password-sintetica-mvc-opt";

    private static final String NEW_PASSWORD =
            "nuova-password-sintetica-mvc";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private OrganizationRepository organizations;

    @Autowired
    private OrganizationLookup lookup;

    @Autowired
    private OptAccountService accounts;

    private UUID organizationId;
    private String username;

    @BeforeEach
    void prepareOrganization() {

        organizationId = UUID.randomUUID();

        username = "opt_" + organizationId
                .toString()
                .replace("-", "");

        organizations.create(
                new Organization(
                        organizationId,
                        "OPT Test MVC"
                )
        );

        accounts.create(
                organizationId,
                username,
                PASSWORD
        );
    }

    @Test
    void bancoCanRenderRegistryAndOrganizationDetail()
            throws Exception {

        MockHttpSession session =
                login("banco", PASSWORD);

        mvc.perform(get(BASE)
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(view().name(
                        "banco/opt-registry/index"))
                .andExpect(content().string(
                        containsString("Registro OPT")))
                .andExpect(content().string(
                        containsString("OPT Test MVC")))
                .andExpect(content().string(
                        containsString("name=\"_csrf\"")));

        String hash = accounts
                .findByOrganizationId(organizationId)
                .orElseThrow()
                .passwordHash();

        mvc.perform(get(BASE + "/" + organizationId)
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(view().name(
                        "banco/opt-registry/detail"))
                .andExpect(content().string(
                        containsString(username)))
                .andExpect(content().string(
                        not(containsString(hash))));
    }

    @Test
    void bancoCanRegisterOrganizationAndAccount()
            throws Exception {

        MockHttpSession session =
                login("banco", PASSWORD);

        String newUsername = uniqueUsername();

        mvc.perform(post(BASE + "/create")
                        .session(session)
                        .with(csrf())
                        .param("name", "Nuova OPT MVC")
                        .param("city", "Napoli")
                        .param("assistedCount", "150")
                        .param("username", newUsername)
                        .param("password", PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(
                        "workflowSuccess"));

        var account = accounts
                .findByUsername(newUsername)
                .orElseThrow();

        Organization organization = organizations
                .findById(account.organizationId())
                .orElseThrow();

        assertEquals("Nuova OPT MVC", organization.name());
        assertEquals("Napoli", organization.city());
        assertEquals(150, organization.assistedCount());

        MockHttpSession newSession =
                login(newUsername, PASSWORD);

        mvc.perform(get("/opt/profile")
                        .session(newSession))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Nuova OPT MVC")));
    }

    @Test
    void duplicateUsernameDoesNotLeavePartialOrganization()
            throws Exception {

        MockHttpSession session =
                login("banco", PASSWORD);

        var before = lookup.listKnown();

        mvc.perform(post(BASE + "/create")
                        .session(session)
                        .with(csrf())
                        .param("name", "OPT Non Valida")
                        .param("username", username)
                        .param("password", PASSWORD))
                .andExpect(redirectedUrl(BASE))
                .andExpect(flash().attributeExists(
                        "workflowError"));

        assertEquals(before, lookup.listKnown());
    }

    @Test
    void bancoCanUpdateOrganizationProfile()
            throws Exception {

        MockHttpSession session =
                login("banco", PASSWORD);

        mvc.perform(post(BASE + "/" + organizationId
                        + "/update")
                        .session(session)
                        .with(csrf())
                        .param("version", Long.toString(organizations.findVersionedById(organizationId)
                                .orElseThrow().version()))
                        .param("name", "OPT Aggiornata")
                        .param("address", "Via Roma 10")
                        .param("taxCode", "12345678901")
                        .param("city", "Napoli")
                        .param("facilityCode", "OPT001")
                        .param("assistedCount", "200")
                        .param("activityType",
                                "Assistenza alimentare"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(
                        "workflowSuccess"));

        Organization updated = organizations
                .findById(organizationId)
                .orElseThrow();

        assertEquals("OPT Aggiornata", updated.name());
        assertEquals("Via Roma 10", updated.address());
        assertEquals("12345678901", updated.taxCode());
        assertEquals("Napoli", updated.city());
        assertEquals("OPT001", updated.facilityCode());
        assertEquals(200, updated.assistedCount());
        assertEquals(
                "Assistenza alimentare",
                updated.activityType()
        );
    }

    @Test
    void bancoCanResetPasswordThroughMvc()
            throws Exception {

        MockHttpSession bancoSession =
                login("banco", PASSWORD);

        MockHttpSession optSession =
                login(username, PASSWORD);

        mvc.perform(post(BASE + "/" + organizationId
                        + "/account/reset-password")
                        .session(bancoSession)
                        .with(csrf())
                        .param("newPassword", NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(
                        "workflowSuccess"));

        mvc.perform(get("/opt/profile")
                        .session(optSession))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        assertTrue(optSession.isInvalid());

        mvc.perform(formLogin()
                        .user(username)
                        .password(PASSWORD))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        login(username, NEW_PASSWORD);
    }

    @Test
    void disablingAccountRequiresExplicitConfirmation()
            throws Exception {

        MockHttpSession session =
                login("banco", PASSWORD);

        mvc.perform(post(BASE + "/" + organizationId
                        + "/account/disable")
                        .session(session)
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(
                        "workflowError"));

        assertTrue(accounts
                .findByOrganizationId(organizationId)
                .orElseThrow()
                .enabled());

        mvc.perform(post(BASE + "/" + organizationId
                        + "/account/disable")
                        .session(session)
                        .with(csrf())
                        .param("confirmed", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists(
                        "workflowSuccess"));

        assertFalse(accounts
                .findByOrganizationId(organizationId)
                .orElseThrow()
                .enabled());

        assertTrue(organizations
                .findById(organizationId)
                .isPresent());

        mvc.perform(formLogin()
                        .user(username)
                        .password(PASSWORD))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
    }

    @Test
    void unknownOrganizationReturnsNotFound()
            throws Exception {

        MockHttpSession session =
                login("banco", PASSWORD);

        mvc.perform(get(BASE + "/" + UUID.randomUUID())
                        .session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void optCanCompleteOnlyItsOwnProfile()
            throws Exception {

        MockHttpSession session =
                login(username, PASSWORD);

        Organization otherBefore = organizations
                .findById(DemoOrganizationIds.OPT_B)
                .orElseThrow();

        mvc.perform(get("/opt/profile")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("opt/profile"))
                .andExpect(content().string(
                        containsString("OPT Test MVC")));

        mvc.perform(post("/opt/profile/complete")
                        .session(session)
                        .with(csrf())
                        .param("organizationId",
                                DemoOrganizationIds.OPT_B
                                        .toString())
                        .param("name", "Nome Non Consentito")
                        .param("address", "Via Napoli 20")
                        .param("city", "Napoli")
                        .param("assistedCount", "100"))
                .andExpect(redirectedUrl("/opt/profile"))
                .andExpect(flash().attributeExists(
                        "workflowSuccess"));

        Organization completed = organizations
                .findById(organizationId)
                .orElseThrow();

        assertEquals("OPT Test MVC", completed.name());
        assertEquals("Via Napoli 20", completed.address());
        assertEquals("Napoli", completed.city());
        assertEquals(100, completed.assistedCount());

        assertEquals(
                otherBefore,
                organizations
                        .findById(DemoOrganizationIds.OPT_B)
                        .orElseThrow()
        );
    }

    @Test
    void optCannotOverwritePreviouslyCompletedFields()
            throws Exception {

        MockHttpSession session =
                login(username, PASSWORD);

        mvc.perform(post("/opt/profile/complete")
                        .session(session)
                        .with(csrf())
                        .param("city", "Napoli")
                        .param("assistedCount", "100"))
                .andExpect(redirectedUrl("/opt/profile"));

        mvc.perform(post("/opt/profile/complete")
                        .session(session)
                        .with(csrf())
                        .param("city", "Salerno")
                        .param("assistedCount", "999"))
                .andExpect(redirectedUrl("/opt/profile"));

        Organization organization = organizations
                .findById(organizationId)
                .orElseThrow();

        assertEquals("Napoli", organization.city());
        assertEquals(100, organization.assistedCount());
    }

    @Test
    void protectedEndpointsRejectUnauthorizedRoles()
            throws Exception {

        MockHttpSession optSession =
                login(username, PASSWORD);

        MockHttpSession bancoSession =
                login("banco", PASSWORD);

        mvc.perform(get(BASE)
                        .session(optSession))
                .andExpect(status().isForbidden());

        mvc.perform(post(BASE + "/" + organizationId
                        + "/account/disable")
                        .session(optSession)
                        .with(csrf())
                        .param("confirmed", "true"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/opt/profile")
                        .session(bancoSession))
                .andExpect(status().isForbidden());

        mvc.perform(get(BASE)
                        .with(user("operator_test")
                                .roles("OPERATORE")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/opt/profile")
                        .with(user("operator_test")
                                .roles("OPERATORE")))
                .andExpect(status().isForbidden());

        mvc.perform(get(BASE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        assertTrue(accounts
                .findByOrganizationId(organizationId)
                .orElseThrow()
                .enabled());
    }

    @Test
    void modificationsRequireCsrfToken()
            throws Exception {

        MockHttpSession bancoSession =
                login("banco", PASSWORD);

        MockHttpSession optSession =
                login(username, PASSWORD);

        mvc.perform(post(BASE + "/" + organizationId
                        + "/account/disable")
                        .session(bancoSession)
                        .param("confirmed", "true"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/opt/profile/complete")
                        .session(optSession)
                        .param("city", "Napoli"))
                .andExpect(status().isForbidden());

        assertTrue(accounts
                .findByOrganizationId(organizationId)
                .orElseThrow()
                .enabled());

        assertNull(organizations
                .findById(organizationId)
                .orElseThrow()
                .city());
    }

    @Test
    void staleBancoFormCannotOverwriteOptCompletion() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        MockHttpSession opt = login(username, PASSWORD);
        long version = organizations.findVersionedById(organizationId)
                .orElseThrow().version();

        mvc.perform(get(BASE + "/" + organizationId).session(banco))
                .andExpect(status().isOk())
                .andExpect(model().attribute("organizationVersion", version))
                .andExpect(content().string(containsString("name=\"version\"")));

        mvc.perform(post("/opt/profile/complete").session(opt).with(csrf())
                        .param("city", "Napoli"))
                .andExpect(flash().attributeExists("workflowSuccess"));

        mvc.perform(post(BASE + "/" + organizationId + "/update")
                        .session(banco).with(csrf())
                        .param("version", Long.toString(version))
                        .param("name", "Nome obsoleto")
                        .param("city", "Salerno"))
                .andExpect(flash().attributeExists("workflowError"));

        var current = organizations.findById(organizationId).orElseThrow();
        assertEquals("OPT Test MVC", current.name());
        assertEquals("Napoli", current.city());
    }

    @Test
    void rejectsOversizedFieldsWithoutPartialRegistration() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        var before = lookup.listKnown();
        for (String field : new String[]{"name", "address", "taxCode", "city", "facilityCode", "activityType"}) {
            String newUsername = uniqueUsername();
            var request = post(BASE + "/create").session(banco).with(csrf())
                    .param("username", newUsername).param("password", PASSWORD);
            request.param("name", field.equals("name") ? "a".repeat(256) : "OPT Test Limite");
            if (!field.equals("name")) request.param(field, "a".repeat(256));
            mvc.perform(request).andExpect(redirectedUrl(BASE))
                    .andExpect(flash().attributeExists("workflowError"));
            assertTrue(accounts.findByUsername(newUsername).isEmpty());
        }
        assertEquals(before, lookup.listKnown());
    }

    @Test
    void bancoCanAssignMissingAccountToExistingOrganization() throws Exception {
        UUID id = UUID.randomUUID();
        String newUsername = uniqueUsername();
        organizations.create(new Organization(id, "OPT senza account"));
        MockHttpSession banco = login("banco", PASSWORD);

        mvc.perform(get(BASE + "/" + id).session(banco))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nessun account associato")));

        mvc.perform(post(BASE + "/" + id + "/account/create")
                        .session(banco).with(csrf())
                        .param("username", newUsername).param("password", PASSWORD))
                .andExpect(flash().attributeExists("workflowSuccess"));
        assertEquals(id, accounts.findByUsername(newUsername).orElseThrow().organizationId());
        mvc.perform(get("/opt/profile").session(login(newUsername, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OPT senza account")));
    }

    @Test
    void detailOffersOnlyAccountActionsSupportedByTheServer() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        String path = BASE + "/" + organizationId;

        mvc.perform(get(path).session(banco))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(path + "/account/reset-password")))
                .andExpect(content().string(containsString(path + "/account/disable")))
                .andExpect(content().string(containsString("name=\"confirmed\"")))
                .andExpect(content().string(containsString("/banco/organizations#opt-" + organizationId)));

        accounts.disable(organizationId);
        mvc.perform(get(path).session(banco))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Disabilitato")))
                .andExpect(content().string(containsString(path + "/account/reset-password")))
                .andExpect(content().string(not(containsString(path + "/account/disable"))))
                .andExpect(content().string(not(containsString("/account/restore"))));
    }

    @Test
    void profileCountsMissingFieldsAndHidesActionWhenComplete() throws Exception {
        MockHttpSession opt = login(username, PASSWORD);

        mvc.perform(get("/opt/profile").session(opt))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("6 dati da completare")))
                .andExpect(content().string(containsString("Salva dati mancanti")));

        mvc.perform(post("/opt/profile/complete").session(opt).with(csrf())
                        .param("address", "Via Sintetica 1").param("taxCode", "TEST")
                        .param("city", "Napoli").param("facilityCode", "S1")
                        .param("assistedCount", "0").param("activityType", "Ascolto"))
                .andExpect(flash().attributeExists("workflowSuccess"));

        mvc.perform(get("/opt/profile").session(opt))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Anagrafica completa")))
                .andExpect(content().string(not(containsString("Salva dati mancanti"))));
    }

    private String uniqueUsername() {

        return "opt_" + UUID.randomUUID()
                .toString()
                .replace("-", "");
    }

    private MockHttpSession login(
            String username,
            String password
    ) throws Exception {

        MvcResult result = mvc.perform(
                        formLogin()
                                .user(username)
                                .password(password)
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated()
                        .withUsername(username))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession)
                        result.getRequest().getSession(false);

        assertNotNull(session);

        return session;
    }
}