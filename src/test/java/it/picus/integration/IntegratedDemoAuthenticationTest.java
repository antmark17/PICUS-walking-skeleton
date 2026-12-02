package it.picus.integration;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.api.MeasureView;
import it.picus.catalog.application.DemoCatalogSeed;

import it.picus.identity.application.DemoOperatorAccountSeed;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;

import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.application.DemoOperatorSeed;
import it.picus.operators.domain.OperatorRepository;

import it.picus.territory.api.TerritoryUseCases;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import org.springframework.mock.web.MockHttpSession;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-auth-integrata",
        "spring.datasource.url=jdbc:h2:mem:integrated-demo-auth;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("integrated-demo")
@AutoConfigureMockMvc
class IntegratedDemoAuthenticationTest {

    private static final String PASSWORD =
            "password-sintetica-auth-integrata";

    @Autowired
    MockMvc mvc;

    @Autowired
    CatalogUseCases catalog;

    @Autowired
    TerritoryUseCases territory;

    @Autowired
    OperatorDirectory directory;

    @Autowired
    OperatorRepository operators;

    @Autowired
    OperatorAccountService accounts;

    @Autowired
    DemoOperatorSeed operatorSeed;

    @Autowired
    DemoOperatorAccountSeed accountSeed;

    // =============================================
    // TEST 1 - LOGIN DEI CINQUE ACCOUNT
    // =============================================

    @Test
    void allFiveDemoAccountsCanAuthenticate()
            throws Exception {

        login("banco", "/banco/dashboard");

        login("opt_a", "/opt/dashboard");

        login("opt_b", "/opt/dashboard");

        login("operator_internal", "/operator/dashboard");

        login("operator_external", "/operator/dashboard");
    }

    // =============================================
    // TEST 2 - SEPARAZIONE DEI RUOLI
    // =============================================

    @Test
    void usersCannotAccessReservedAreas()
            throws Exception {

        var banco = login(
                "banco",
                "/banco/dashboard");

        var opt = login(
                "opt_a",
                "/opt/dashboard");

        var operator = login(
                "operator_internal",
                "/operator/dashboard");

        mvc.perform(
                get("/operator/reports")
                        .session(banco))
                .andExpect(status().isForbidden());

        mvc.perform(
                get("/operator/reports")
                        .session(opt))
                .andExpect(status().isForbidden());

        mvc.perform(
                get("/banco/requests")
                        .session(operator))
                .andExpect(status().isForbidden());

        mvc.perform(
                get("/opt/requests")
                        .session(operator))
                .andExpect(status().isForbidden());

        mvc.perform(
                get("/banco/requests")
                        .session(opt))
                .andExpect(status().isForbidden());
    }

    // =============================================
    // TEST 3 - CATALOGO E COMUNI NELLA VISTA MVC
    // =============================================

    @Test
    void operatorCanAccessIntegratedCatalogAndMunicipalities()
            throws Exception {

        var operator = login(
                "operator_external",
                "/operator/dashboard");

        LocalDate today = LocalDate.now(
                ZoneId.of("Europe/Rome"));

        int quarter =
                (today.getMonthValue() - 1) / 3 + 1;

        String url = Objects.requireNonNull(
                mvc.perform(
                        post("/operator/reports")
                                .session(operator)
                                .with(csrf())
                                .param(
                                        "year",
                                        Integer.toString(today.getYear()))
                                .param(
                                        "quarter",
                                        Integer.toString(quarter)))
                        .andExpect(status().is3xxRedirection())
                        .andReturn()
                        .getResponse()
                        .getRedirectedUrl()
        );

        var result = mvc.perform(
                get(url).session(operator))
                .andExpect(status().isOk())
                .andExpect(model().attribute(
                        "catalogAvailable", true))
                .andExpect(model().attribute(
                        "importAvailable", true))
                .andReturn();

        var model = Objects.requireNonNull(
                result.getModelAndView()).getModel();

        var measures = ((List<?>) model.get("measures"))
                .stream()
                .map(MeasureView.class::cast)
                .toList();

        assertFalse(measures.isEmpty());

        assertTrue(
                measures.stream()
                        .allMatch(MeasureView::active));

        assertTrue(
                measures.stream()
                        .anyMatch(measure ->
                                measure.id().equals(
                                        DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT)));

        var municipalities =
                (List<?>) model.get("municipalities");

        assertFalse(municipalities.isEmpty());
    }

    // =============================================
    // TEST 4 - PROTEZIONE DELLE OPERAZIONI BANCO
    // =============================================

    @Test
    void operatorCannotModifyCatalogOrTerritory()
            throws Exception {

        var session = login(
                "operator_internal",
                "/operator/dashboard");

        SecurityContext authenticatedContext =
                (SecurityContext) session.getAttribute(
                        HttpSessionSecurityContextRepository
                                .SPRING_SECURITY_CONTEXT_KEY);

        assertNotNull(authenticatedContext);

        SecurityContext previous =
                SecurityContextHolder.getContext();

        try {

            SecurityContextHolder.setContext(
                    authenticatedContext);

            assertFalse(
                    catalog.listActiveMeasures().isEmpty());

            assertFalse(
                    territory.listMunicipalities().isEmpty());

            assertThrows(
                    AccessDeniedException.class,
                    () -> catalog.listForBanco());

            assertThrows(
                    AccessDeniedException.class,
                    () -> catalog.createMeasure(null));

            assertThrows(
                    AccessDeniedException.class,
                    () -> catalog.updateMeasure(
                            DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT,
                            0,
                            null));

            assertThrows(
                    AccessDeniedException.class,
                    () -> catalog.setMeasureActive(
                            DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT,
                            0,
                            false));

            assertThrows(
                    AccessDeniedException.class,
                    () -> territory.registerMunicipality(
                            "TEST-FORBIDDEN",
                            "Comune non autorizzato"));

        } finally {

            SecurityContextHolder.setContext(previous);
        }
    }

    // =============================================
    // TEST 5 - INIZIALIZZAZIONE NON DISTRUTTIVA
    // =============================================

    @Test
    void repeatedInitializationPreservesAccountsAndOperatorState() {

        String originalHash = accounts.findByOperatorId(
                DemoOperatorIds.INTERNAL
        ).orElseThrow().passwordHash();

        operators.setActive(
                DemoOperatorIds.INTERNAL,
                false
        ).orElseThrow();

        try {

            var args = new DefaultApplicationArguments(
                    new String[0]);

            operatorSeed.run(args);

            accountSeed.run(args);

            assertFalse(
                    directory.findById(
                            DemoOperatorIds.INTERNAL
                    ).orElseThrow().active());

            assertEquals(
                    originalHash,
                    accounts.findByOperatorId(
                            DemoOperatorIds.INTERNAL
                    ).orElseThrow().passwordHash());

            assertTrue(
                    accounts.findByOperatorId(
                            DemoOperatorIds.EXTERNAL
                    ).isPresent());

            assertTrue(
                    accounts.findByOperatorId(
                            DemoOperatorIds.EXTERNAL_OPT
                    ).isEmpty());

        } finally {

            operators.setActive(
                    DemoOperatorIds.INTERNAL,
                    true
            ).orElseThrow();
        }
    }

    // =============================================
    // METODO DI SUPPORTO
    // =============================================

    private MockHttpSession login(
            String username,
            String destination
    ) throws Exception {

        return (MockHttpSession) Objects.requireNonNull(
                mvc.perform(
                        formLogin()
                                .user(username)
                                .password(PASSWORD))
                        .andExpect(status().is3xxRedirection())
                        .andExpect(redirectedUrl(destination))
                        .andReturn()
                        .getRequest()
                        .getSession(false));
    }
}