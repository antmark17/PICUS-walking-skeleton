package it.picus.communications.web;

import it.picus.communications.api.CommunicationModels.*;
import it.picus.identity.api.ActorRole;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "PICUS_DEMO_PASSWORD=password-sintetica-comunicazioni")
@AutoConfigureMockMvc
class CommunicationMvcIntegrationTest {
    private static final String BASE = "/banco/communications";
    private static final String OPT = "/opt/communications";
    private static final String OP = "/operator/communications";
    private static final String PASSWORD = "password-sintetica-comunicazioni";
    @Autowired MockMvc mvc;
    @Autowired OrganizationRepository organizations;
    @Autowired OperatorRepository operators;
    @Autowired OptAccountService optAccounts;
    @Autowired OperatorAccountService operatorAccounts;
    private UUID a, b, operatorId;
    private String aUser, bUser, operatorUser;
    private MockHttpSession banco;

    @BeforeEach void setUp() throws Exception {
        a = org("OPT A test comunicazioni"); b = org("OPT B test comunicazioni");
        aUser = optUsername(a); bUser = optUsername(b);
        optAccounts.create(a, aUser, PASSWORD); optAccounts.create(b, bUser, PASSWORD);
        operatorId = UUID.randomUUID(); operatorUser = "operator_" + compact(operatorId);
        operators.create(new Operator(operatorId, "Operatore", "Comunicazioni", OperatorType.INTERNO_BANCO,
                null, null, true, null));
        operatorAccounts.create(operatorId, operatorUser, PASSWORD);
        banco = login("banco");
    }
    @Test void bancoCanRenderPagesAndPreviewAllOptAccounts() throws Exception {
        UUID withoutAccount = org("OPT senza account");
        UUID disabled = org("OPT revocata"); optAccounts.create(disabled, optUsername(disabled), PASSWORD); optAccounts.disable(disabled);
        mvc.perform(get(BASE).session(banco)).andExpect(status().isOk()).andExpect(content().string(containsString("Anteprima destinatari")));
        mvc.perform(get(BASE + "/groups").session(banco)).andExpect(status().isOk());
        mvc.perform(get(BASE + "/groups/new").session(banco).param("role", "OPT")).andExpect(status().isOk())
                .andExpect(content().string(containsString(aUser)));
        Preview p = preview(ActorRole.OPT, null);
        var ids = p.recipients().stream().map(r -> r.id()).toList();
        assertTrue(ids.containsAll(List.of(a,b))); assertFalse(ids.contains(withoutAccount));
        assertFalse(ids.contains(disabled)); assertFalse(ids.contains(operatorId));
        UUID message = send(p, "Avviso generale", "Scadenza trimestrale");
        mvc.perform(get(OPT).session(login(aUser))).andExpect(status().isOk()).andExpect(content().string(containsString("Avviso generale")));
        mvc.perform(get(OPT + "/" + message).session(login(bUser))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Scadenza trimestrale")));
        mvc.perform(get(OP + "/" + message).session(login(operatorUser))).andExpect(status().isNotFound());
    }
    @Test void groupChangesDoNotAlterPastRecipients() throws Exception {
        UUID group = createGroup(ActorRole.OPT, a);
        Preview first = preview(ActorRole.OPT, group);
        UUID message = send(first, "Messaggio gruppo A", "Avviso");
        Group old = loadGroup(group);
        updateGroup(group, old.version(), b);
        Preview second = preview(ActorRole.OPT, group);
        assertEquals(List.of(b), second.recipients().stream().map(r -> r.id()).toList());
        UUID next = send(second, "Messaggio gruppo B", "Avviso successivo");
        var aSession = login(aUser); var bSession = login(bUser);
        mvc.perform(get(OPT + "/" + message).session(aSession)).andExpect(status().isOk());
        mvc.perform(get(OPT + "/" + message).session(bSession)).andExpect(status().isNotFound());
        mvc.perform(get(OPT + "/" + next).session(aSession)).andExpect(status().isNotFound());
        mvc.perform(get(OPT + "/" + next).session(bSession)).andExpect(status().isOk());
        var detail = detail(BASE, message, banco);
        assertEquals(List.of(a), detail.recipients().stream().map(r -> r.id()).toList());
        assertEquals(List.of(), detail(OPT, message, aSession).recipients());
        // La casella del destinatario deve rendersi anche quando contiene messaggi.
        mvc.perform(get(OPT).session(aSession)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-label=\"Mittente\">Banco Alimentare</td>")));
    }
    @Test void operatorGroupsAndAllOperatorsExcludeOptPersonnel() throws Exception {
        UUID ext = UUID.randomUUID();
        operators.create(new Operator(ext, "Esterno", "OPT", OperatorType.ESTERNO_OPT, null, null, true, a));
        UUID inactive = UUID.randomUUID();
        operators.create(new Operator(inactive, "Ex", "Operatore", OperatorType.ESTERNO_BANCO, null, null, true, null));
        operatorAccounts.create(inactive, "operator_" + compact(inactive), PASSWORD); operators.setActive(inactive, false);
        UUID revoked = UUID.randomUUID();
        operators.create(new Operator(revoked, "Revocato", "Operatore", OperatorType.ESTERNO_BANCO, null, null, true, null));
        operatorAccounts.create(revoked, "operator_" + compact(revoked), PASSWORD); operatorAccounts.disable(revoked);
        Preview all = preview(ActorRole.OPERATORE, null);
        var ids = all.recipients().stream().map(r -> r.id()).toList();
        assertTrue(ids.contains(operatorId)); assertFalse(ids.contains(ext)); assertFalse(ids.contains(inactive));
        assertFalse(ids.contains(revoked)); assertFalse(ids.contains(a));
        UUID allMessage = send(all, "Promemoria operatori", "Compilare la scheda trimestrale");
        UUID group = createGroup(ActorRole.OPERATORE, operatorId);
        UUID groupMessage = send(preview(ActorRole.OPERATORE, group), "Avviso mirato", "Test");
        var session = login(operatorUser);
        mvc.perform(get(OP).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Promemoria operatori")))
                .andExpect(content().string(containsString("Avviso mirato")));
        mvc.perform(get(OP + "/" + allMessage).session(session)).andExpect(status().isOk());
        mvc.perform(get(OPT + "/" + groupMessage).session(login(aUser))).andExpect(status().isNotFound());
        mvc.perform(post(BASE + "/groups/create").session(banco).with(csrf()).param("name", "Errato")
                .param("role", "OPERATORE").param("members", ext.toString()))
                .andExpect(flash().attributeExists("workflowError"));
    }
    @Test void authorizedAttachmentDownloadAndParentOwnershipAreEnforced() throws Exception {
        UUID group = createGroup(ActorRole.OPT, a);
        byte[] bytes = "%PDF-1.7\nTest sintetico".getBytes(StandardCharsets.UTF_8);
        UUID message = send(preview(ActorRole.OPT, group), "Documento", "Test", new MockMultipartFile("attachments", "avviso.pdf", "application/pdf", bytes));
        var session = login(aUser); var other = login(bUser);
        UUID attachment = detail(OPT, message, session).attachments().getFirst().id();
        String suffix = "/" + message + "/attachments/" + attachment;
        mvc.perform(get(OPT + suffix).session(session)).andExpect(status().isOk())
                .andExpect(content().bytes(bytes)).andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get(BASE + suffix).session(banco)).andExpect(status().isOk()).andExpect(content().bytes(bytes));
        mvc.perform(get(OPT + suffix).session(other)).andExpect(status().isNotFound());
        UUID different = send(preview(ActorRole.OPT, group), "Altro messaggio", "Test");
        mvc.perform(get(OPT + "/" + different + "/attachments/" + attachment).session(session)).andExpect(status().isNotFound());
    }
    @Test void changedGroupInvalidatesPreviewAndDoesNotPublish() throws Exception {
        UUID group = createGroup(ActorRole.OPT, a);
        Preview p = preview(ActorRole.OPT, group);
        updateGroup(group, loadGroup(group).version(), b);
        mvc.perform(multipart(BASE + "/send").session(banco).with(csrf()).param("token", p.token().toString())
                .param("subject", "Non inviare").param("body", "Test"))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("workflowError"));
        mvc.perform(get(BASE + "/" + p.token()).session(banco)).andExpect(status().isNotFound());
    }
    @Test void revokedAccountBetweenPreviewAndSendIsExcludedAndOldSessionRejected() throws Exception {
        UUID group = createGroup(ActorRole.OPT, a, b);
        var old = login(aUser);
        UUID first = send(preview(ActorRole.OPT, group), "Avviso iniziale", "Test");
        Preview p = preview(ActorRole.OPT, group);
        optAccounts.disable(a);
        mvc.perform(multipart(BASE + "/send").session(banco).with(csrf()).param("token", p.token().toString())
                .param("subject", "Non inviare").param("body", "Test"))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("workflowError"));
        mvc.perform(get(OPT + "/" + first).session(old)).andExpect(redirectedUrl("/login?error"));
        Preview current = preview(ActorRole.OPT, group);
        assertEquals(1, current.excludedMembers());
        assertEquals(List.of(b), current.recipients().stream().map(r -> r.id()).toList());
        mvc.perform(get(BASE + "/" + p.token()).session(banco)).andExpect(status().isNotFound());
    }
    @Test void csrfRolesAndUnknownResourcesAreProtected() throws Exception {
        var aSession = login(aUser); var opSession = login(operatorUser);
        mvc.perform(get(BASE).session(aSession)).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/groups").session(opSession)).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/groups/create").session(banco).param("name", "No csrf").param("role", "OPT")
                .param("members", a.toString())).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/preview").session(banco).param("role", "OPT")).andExpect(status().isForbidden());
        mvc.perform(get(OPT).session(banco)).andExpect(status().isForbidden());
        mvc.perform(get(OP).session(aSession)).andExpect(status().isForbidden());
        mvc.perform(get(OPT)).andExpect(status().is3xxRedirection());
        mvc.perform(get(BASE + "/" + UUID.randomUUID()).session(banco)).andExpect(status().isNotFound());
    }
    @Test void invalidAttachmentOrMissingSubjectDoesNotCreateMessage() throws Exception {
        Preview p = preview(ActorRole.OPT, createGroup(ActorRole.OPT, a));
        mvc.perform(multipart(BASE + "/send").file(new MockMultipartFile("attachments", "bad.html", "text/html", "<script>".getBytes(StandardCharsets.UTF_8)))
                .session(banco).with(csrf()).param("token", p.token().toString()).param("subject", "Test").param("body", "Test"))
                .andExpect(status().isOk()).andExpect(view().name("communications/compose")).andExpect(model().attributeExists("workflowError"));
        mvc.perform(multipart(BASE + "/send").session(banco).with(csrf()).param("token", p.token().toString())
                .param("subject", " ").param("body", "Test"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("workflowError"));
        mvc.perform(get(BASE + "/" + p.token()).session(banco)).andExpect(status().isNotFound());
    }
    @Test void previewTokenIsSessionBoundAndCannotBeReused() throws Exception {
        Preview p = preview(ActorRole.OPT, createGroup(ActorRole.OPT, a));
        var secondBanco = login("banco");
        mvc.perform(multipart(BASE + "/send").session(secondBanco).with(csrf()).param("token", p.token().toString())
                .param("subject", "Test").param("body", "Test"))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("workflowError"));
        UUID id = send(p, "Una volta", "Test");
        mvc.perform(multipart(BASE + "/send").session(banco).with(csrf()).param("token", p.token().toString())
                .param("subject", "Duplicato").param("body", "Test"))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("workflowError"));
        assertEquals("Una volta", detail(BASE, id, banco).summary().subject());
    }
    @Test void expiredPreviewDoesNotPublishAndRequiresNewSelection() throws Exception {
        Preview p = preview(ActorRole.OPT, createGroup(ActorRole.OPT, a));
        int before = ((List<?>) mvc.perform(get(BASE).session(banco)).andReturn()
                .getModelAndView().getModel().get("rows")).size();
        banco.setAttribute(BancoCommunicationController.class.getName() + ".preview",
                new Preview(p.token(), p.selection(), p.targetLabel(), p.recipients(),
                        p.excludedMembers(), p.createdAt().minusSeconds(31 * 60)));
        mvc.perform(multipart(BASE + "/send").session(banco).with(csrf())
                .param("token", p.token().toString()).param("subject", "Anteprima scaduta")
                .param("body", "Testo sintetico da recuperare nel browser"))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("workflowError"));
        assertNull(banco.getAttribute(BancoCommunicationController.class.getName() + ".preview"));
        var after = (List<?>) mvc.perform(get(BASE).session(banco)).andReturn()
                .getModelAndView().getModel().get("rows");
        assertEquals(before, after.size());
    }
    @Test void groupVersionAndCategoryAreValidated() throws Exception {
        UUID group = createGroup(ActorRole.OPT, a);
        long version = loadGroup(group).version();
        updateGroup(group, version, b);
        assertTrue(loadGroup(group).version() > version);
        mvc.perform(post(BASE + "/groups/" + group + "/update").session(banco).with(csrf())
                .param("version", Long.toString(version)).param("name", "Obsoleto").param("members", a.toString()))
                .andExpect(flash().attributeExists("workflowError"));
        assertEquals(java.util.Set.of(b), loadGroup(group).members());
        mvc.perform(post(BASE + "/preview").session(banco).with(csrf()).param("role", "OPERATORE").param("groupId", group.toString()))
                .andExpect(redirectedUrl(BASE)).andExpect(flash().attributeExists("workflowError"));
    }
    @Test void userSuppliedHtmlIsRenderedAsText() throws Exception {
        UUID message = send(preview(ActorRole.OPT, createGroup(ActorRole.OPT, a)), "Test testo", "<script>alert(999)</script>");
        mvc.perform(get(OPT + "/" + message).session(login(aUser))).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;alert(999)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(999)</script>"))));
    }
    @Test void revokedOperatorCannotReadPreviouslyDeliveredMessage() throws Exception {
        UUID group = createGroup(ActorRole.OPERATORE, operatorId);
        UUID message = send(preview(ActorRole.OPERATORE, group), "Prima revoca", "Test");
        var old = login(operatorUser);
        mvc.perform(get(OP + "/" + message).session(old)).andExpect(status().isOk());
        operatorAccounts.disable(operatorId);
        mvc.perform(get(OP + "/" + message).session(old)).andExpect(redirectedUrl("/login?error"));
        Preview empty = preview(ActorRole.OPERATORE, group);
        assertTrue(empty.recipients().isEmpty());
        mvc.perform(multipart(BASE + "/send").session(banco).with(csrf()).param("token", empty.token().toString())
                .param("subject", "Vuoto").param("body", "Test"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("workflowError"));
        mvc.perform(get(BASE + "/" + empty.token()).session(banco)).andExpect(status().isNotFound());
    }
    private UUID org(String name) {
        UUID id = UUID.randomUUID(); organizations.create(new Organization(id, name)); return id;
    }
    private static String compact(UUID id) { return id.toString().replace("-", ""); }
    private static String optUsername(UUID id) { return "opt_" + compact(id); }
    private MockHttpSession login(String user) throws Exception {
        MvcResult result = mvc.perform(formLogin().user(user).password(PASSWORD))
                .andExpect(status().is3xxRedirection()).andExpect(authenticated().withUsername(user)).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
    private UUID createGroup(ActorRole role, UUID... members) throws Exception {
        var result = mvc.perform(post(BASE + "/groups/create").session(banco).with(csrf()).param("name", "Gruppo " + UUID.randomUUID())
                .param("role", role.name()).param("members", java.util.Arrays.stream(members).map(UUID::toString).toArray(String[]::new)))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("workflowSuccess")).andReturn();
        return UUID.fromString(result.getResponse().getRedirectedUrl().substring((BASE + "/groups/").length()));
    }
    private Group loadGroup(UUID id) throws Exception {
        return (Group) mvc.perform(get(BASE + "/groups/" + id).session(banco)).andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("group");
    }
    private void updateGroup(UUID group, long version, UUID member) throws Exception {
        mvc.perform(post(BASE + "/groups/" + group + "/update").session(banco).with(csrf()).param("version", Long.toString(version))
                .param("name", "Gruppo aggiornato").param("members", member.toString()))
                .andExpect(flash().attributeExists("workflowSuccess"));
    }
    private Preview preview(ActorRole role, UUID groupId) throws Exception {
        var request = post(BASE + "/preview").session(banco).with(csrf()).param("role", role.name());
        if (groupId != null) request.param("groupId", groupId.toString());
        return (Preview) mvc.perform(request).andExpect(status().isOk()).andExpect(view().name("communications/compose"))
                .andReturn().getModelAndView().getModel().get("preview");
    }
    private UUID send(Preview p, String subject, String body, MockMultipartFile... files) throws Exception {
        var request = multipart(BASE + "/send");
        for (var f : files) request.file(f);
        mvc.perform(request.session(banco).with(csrf()).param("token", p.token().toString()).param("subject", subject).param("body", body))
                .andExpect(redirectedUrl(BASE + "/" + p.token())).andExpect(flash().attributeExists("workflowSuccess"));
        return p.token();
    }
    private Detail detail(String base, UUID id, MockHttpSession session) throws Exception {
        return (Detail) mvc.perform(get(base + "/" + id).session(session)).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("detail");
    }
}
