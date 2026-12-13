package it.picus.reporting.web;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.reporting.domain.QuarterlyDocumentRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "PICUS_DEMO_PASSWORD=password-sintetica-ren-v35")
@AutoConfigureMockMvc
class QuarterlyDocumentMvcIntegrationTest {
    private static final String OP = "/operator/reports/documents";
    private static final String BANCO = "/banco/reports/documents";
    private static final String PASSWORD = "password-sintetica-ren-v35";
    @Autowired MockMvc mvc;
    @Autowired OperatorRepository operators;
    @Autowired OperatorAccountService accounts;
    @Autowired QuarterlyDocumentRepository documents;
    UUID operatorId;
    String username;
    byte[] pdf;
    @BeforeEach void setup() throws Exception {
        operatorId = UUID.randomUUID(); username = username(operatorId);
        operators.create(new Operator(operatorId, "Operatore", "REN " + operatorId, OperatorType.INTERNO_BANCO, null, null, true, null));
        accounts.create(operatorId, username, PASSWORD);
        try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage()); doc.save(out); pdf = out.toByteArray();
        }
    }
    @Test void submitsOriginalDocumentAndRendersReceipt() throws Exception {
        var session = login(username);
        mvc.perform(get(OP).session(session)).andExpect(status().isOk()).andExpect(content().string(containsString("Trasmetti scheda")));
        UUID id = submit(session, 2025, 4);
        var receipt = documents.receipt(id).orElseThrow();
        assertEquals(operatorId, receipt.operatorId()); assertEquals(2025, receipt.year()); assertEquals(4, receipt.quarter());
        assertEquals(pdf.length, receipt.size()); assertEquals(64, receipt.sha256().length());
        mvc.perform(get(OP + "/" + id).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ricevuta documento trimestrale"))).andExpect(content().string(containsString(id.toString())));
        mvc.perform(get(OP + "/" + id + "/download").session(session)).andExpect(status().isOk()).andExpect(content().bytes(pdf))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Content-Disposition", containsString("attachment")));
    }
    @Test void bancoFiltersAndDownloadsOriginal() throws Exception {
        UUID id = submit(login(username), 2025, 3);
        var banco = login("banco");
        mvc.perform(get(BANCO).session(banco).param("year", "2025").param("quarter", "3").param("operatorId", operatorId.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("scheda.pdf")));
        mvc.perform(get(BANCO).session(banco).param("year", "2025").param("quarter", "4").param("operatorId", operatorId.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Nessun documento per i filtri selezionati")));
        mvc.perform(get(BANCO + "/" + id + "/download").session(banco)).andExpect(status().isOk()).andExpect(content().bytes(pdf));
    }
    @Test void rejectsDuplicateWithoutOverwriting() throws Exception {
        var session = login(username); UUID id = submit(session, 2025, 4);
        mvc.perform(upload(2025, 4).session(session).with(csrf()).param("confirmed", "true"))
                .andExpect(redirectedUrl(OP)).andExpect(flash().attributeExists("reportError"));
        assertEquals(1, documents.mine(operatorId).size()); assertArrayEquals(pdf, documents.content(id).orElseThrow());
    }
    @Test void rejectsMissingConfirmationAndCsrf() throws Exception {
        var session = login(username);
        mvc.perform(upload(2025, 4).session(session).with(csrf())).andExpect(redirectedUrl(OP)).andExpect(flash().attributeExists("reportError"));
        mvc.perform(upload(2025, 4).session(session).param("confirmed", "true")).andExpect(status().isForbidden());
        assertTrue(documents.mine(operatorId).isEmpty());
    }
    @Test void rejectsFuturePeriodAndInvalidFile() throws Exception {
        var session = login(username);
        mvc.perform(upload(9999, 4).session(session).with(csrf()).param("confirmed", "true"))
                .andExpect(redirectedUrl(OP)).andExpect(flash().attributeExists("reportError"));
        mvc.perform(multipart(OP).file(new MockMultipartFile("document", "scheda.pdf", "application/pdf", new byte[]{1,2,3}))
                .session(session).with(csrf()).param("year", "2025").param("quarter", "4").param("confirmed", "true"))
                .andExpect(redirectedUrl(OP)).andExpect(flash().attributeExists("reportError"));
        assertTrue(documents.mine(operatorId).isEmpty());
    }
    @Test void isolatesOtherOperatorsAndRoles() throws Exception {
        UUID id = submit(login(username), 2025, 4);
        UUID other = UUID.randomUUID(); String otherUsername = username(other);
        operators.create(new Operator(other, "Altro", "Operatore", OperatorType.ESTERNO_BANCO, null, null, true, null));
        accounts.create(other, otherUsername, PASSWORD);
        var otherSession = login(otherUsername);
        mvc.perform(get(OP + "/" + id).session(otherSession)).andExpect(status().isNotFound());
        mvc.perform(get(OP + "/" + id + "/download").session(otherSession)).andExpect(status().isNotFound());
        mvc.perform(get(BANCO).session(otherSession)).andExpect(status().isForbidden());
        mvc.perform(get(OP).with(user("opt_test").roles("OPT"))).andExpect(status().isForbidden());
        mvc.perform(get(OP).session(login("banco"))).andExpect(status().isForbidden());
    }
    @Test void revocationBlocksSessionButBancoKeepsHistoricalDocument() throws Exception {
        var session = login(username); UUID id = submit(session, 2025, 4);
        accounts.disable(operatorId);
        mvc.perform(get(OP + "/" + id + "/download").session(session)).andExpect(redirectedUrl("/login?error"));
        mvc.perform(get(BANCO + "/" + id + "/download").session(login("banco"))).andExpect(status().isOk()).andExpect(content().bytes(pdf));
    }
    @Test void differentQuartersHaveDistinctReceipts() throws Exception {
        var session = login(username); UUID first = submit(session, 2025, 3); UUID second = submit(session, 2025, 4);
        assertNotEquals(first, second); assertEquals(2, documents.mine(operatorId).size());
    }
    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(int year, int quarter) {
        var builder = multipart(OP).file(new MockMultipartFile("document", "scheda.pdf", "application/pdf", pdf));
        builder.param("year", Integer.toString(year)); builder.param("quarter", Integer.toString(quarter)); return builder;
    }
    private UUID submit(MockHttpSession session, int year, int quarter) throws Exception {
        var result = mvc.perform(upload(year, quarter).session(session).with(csrf()).param("confirmed", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("reportSuccess")).andReturn();
        return UUID.fromString(result.getResponse().getRedirectedUrl().substring((OP + "/").length()));
    }
    private MockHttpSession login(String user) throws Exception {
        var result = mvc.perform(formLogin().user(user).password(PASSWORD)).andExpect(authenticated().withUsername(user)).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false); assertNotNull(session); return session;
    }
    private static String username(UUID id) { return "operator_" + id.toString().replace("-", ""); }
}
