package it.picus.reporting.web;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.reporting.api.*;

import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.springframework.mock.web.MockHttpSession;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.containsString;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-incomplete-mvc",
        "spring.datasource.url=jdbc:h2:mem:incomplete-report-mvc;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class IncompleteActivityMvcTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    OperatorRepository operators;

    @Autowired
    OperatorAccountService accounts;

    @MockitoBean
    CompletedActivityLookup completedActivities;

    // =============================================
    // TEST - FLUSSO MVC DELLE PRESTAZIONI INCOMPLETE
    // =============================================

    @Test
    void importsCompletesAndSubmitsIncompleteActivity()
            throws Exception {

        var operator = newOperator();

        var banco = login(
                "banco",
                "password-sintetica-incomplete-mvc");

        LocalDate day = LocalDate.now(
                ZoneId.of("Europe/Rome"));

        int quarter =
                (day.getMonthValue() - 1) / 3 + 1;

        LocalDate periodStart = LocalDate.of(
                day.getYear(),
                (quarter - 1) * 3 + 1,
                1);

        // Creazione della scheda.

        String url = Objects.requireNonNull(
                mvc.perform(
                        post("/operator/reports")
                                .session(operator)
                                .with(csrf())
                                .param(
                                        "year",
                                        Integer.toString(day.getYear()))
                                .param(
                                        "quarter",
                                        Integer.toString(quarter)))
                        .andExpect(status().is3xxRedirection())
                        .andReturn()
                        .getResponse()
                        .getRedirectedUrl()
        );

        ReportDetailDto draft = detail(url, operator);

        UUID operatorId = draft.summary().operatorId();

        UUID appointmentId = UUID.randomUUID();

        UUID requestId = UUID.randomUUID();

        UUID measureId = UUID.randomUUID();

        // Simulazione del contratto pubblico
        // delle prestazioni completate.

        CompletedActivityDto appointment =
                new CompletedActivityDto(
                        appointmentId,
                        requestId,
                        measureId,
                        "Prestazione PICUS incompleta",
                        day,
                        LocalTime.of(9, 0),
                        Optional.empty(),
                        ActivityMode.IN_PERSON,
                        Optional.of("Comune demo centrale"),
                        Optional.empty()
                );

        when(completedActivities.listForOperator(
                operatorId,
                periodStart,
                day
        )).thenReturn(List.of(appointment));

        // =============================================
        // 1 - Prestazione selezionabile
        // =============================================

        String importHtml = mvc.perform(
                get(url + "/import")
                        .session(operator))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Importabile in bozza")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String checkbox = findTag(
                importHtml,
                "<input\\b"
                        + "(?=[^>]*name=\"selected\")"
                        + "(?=[^>]*value=\"" + appointmentId + "\")"
                        + "[^>]*>"
        );

        assertFalse(checkbox.contains("disabled"));

        // =============================================
        // 2 - Importazione
        // =============================================

        mvc.perform(
                post(url + "/import")
                        .session(operator)
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                draft.summary().version().toString())
                        .param(
                                "selected",
                                appointmentId.toString())
                        .param(
                                "count_" + appointmentId,
                                "5")
                        .param(
                                "type_" + appointmentId,
                                "FAMILY"))
                .andExpect(status().is3xxRedirection());

        ReportDetailDto imported = detail(url, operator);

        assertEquals(1, imported.activities().size());

        ReportActivityDto activity =
                imported.activities().getFirst();

        assertNull(activity.endTime());

        assertTrue(activity.requiresEndTimeCompletion());

        assertEquals(
                appointmentId,
                activity.appointmentId());

        assertEquals(
                requestId,
                activity.requestId());

        assertEquals(
                0L,
                imported.summary().totalDurationSeconds());

        // =============================================
        // 3 - Visualizzazione della scheda incompleta
        // =============================================

        String incompleteHtml = mvc.perform(
                get(url).session(operator))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Durata parziale")))
                .andExpect(content().string(
                        containsString("Ora finale da completare")))
                .andExpect(content().string(
                        containsString("Invio non disponibile")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String completionInput = findTag(
                incompleteHtml,
                "<input\\b"
                        + "(?=[^>]*type=\"time\")"
                        + "(?=[^>]*name=\"importedEndTime\")"
                        + "[^>]*>"
        );

        assertFalse(completionInput.contains("disabled"));

        assertTrue(submitButton(incompleteHtml)
                .contains("disabled"));

        // =============================================
        // 4 - Blocco dell'invio incompleto
        // =============================================

        mvc.perform(
                post(url + "/submit")
                        .session(operator)
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                imported.summary().version().toString())
                        .param(
                                "accuracyConfirmed",
                                "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute(
                        "reportError",
                        containsString("Nessun invio effettuato")));

        assertEquals(
                ReportStatus.BOZZA,
                detail(url, operator).summary().status());

        String bancoUrl =
                url.replace("/operator/", "/banco/");

        mvc.perform(
                get(bancoUrl).session(banco))
                .andExpect(status().isNotFound());

        // =============================================
        // 5 - Rifiuto di un orario non valido
        // =============================================

        mvc.perform(
                save(
                        url,
                        operator,
                        imported.summary().version(),
                        activity.id(),
                        "08:30"))
                .andExpect(status().isBadRequest());

        ReportDetailDto unchanged = detail(url, operator);

        assertNull(
                unchanged.activities().getFirst().endTime());

        assertEquals(
                imported.summary().version(),
                unchanged.summary().version());

        // =============================================
        // 6 - Completamento dell'orario finale
        // =============================================

        mvc.perform(
                save(
                        url,
                        operator,
                        unchanged.summary().version(),
                        activity.id(),
                        "10:30"))
                .andExpect(status().is3xxRedirection());

        ReportDetailDto completed = detail(url, operator);

        ReportActivityDto completedActivity =
                completed.activities().getFirst();

        assertEquals(
                LocalTime.of(10, 30),
                completedActivity.endTime());

        assertEquals(
                5400L,
                completed.summary().totalDurationSeconds());

        assertFalse(
                completedActivity.requiresEndTimeCompletion());

        assertEquals(
                appointmentId,
                completedActivity.appointmentId());

        assertEquals(
                requestId,
                completedActivity.requestId());

        assertEquals(
                measureId,
                completedActivity.measureId());

        // =============================================
        // 7 - Protezione dell'orario registrato
        // =============================================

        mvc.perform(
                save(
                        url,
                        operator,
                        completed.summary().version(),
                        activity.id(),
                        "11:30"))
                .andExpect(status().isBadRequest());

        ReportDetailDto protectedReport =
                detail(url, operator);

        assertEquals(
                LocalTime.of(10, 30),
                protectedReport.activities()
                        .getFirst()
                        .endTime());

        assertEquals(
                completed.summary().version(),
                protectedReport.summary().version());

        // =============================================
        // 8 - Pulsante di invio disponibile
        // =============================================

        String completeHtml = mvc.perform(
                get(url).session(operator))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Durata totale")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertFalse(
                submitButton(completeHtml)
                        .contains("disabled"));

        assertFalse(
                completeHtml.contains(
                        "Ora finale da completare"));

        // =============================================
        // 9 - Invio della scheda completa
        // =============================================

        mvc.perform(
                post(url + "/submit")
                        .session(operator)
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                protectedReport.summary()
                                        .version()
                                        .toString())
                        .param(
                                "accuracyConfirmed",
                                "true"))
                .andExpect(status().is3xxRedirection());

        // =============================================
        // 10 - Consultazione da parte del Banco
        // =============================================

        ReportDetailDto received =
                detail(bancoUrl, banco);

        assertEquals(
                ReportStatus.INVIATA,
                received.summary().status());

        assertEquals(
                LocalTime.of(10, 30),
                received.activities()
                        .getFirst()
                        .endTime());

        assertEquals(
                5400L,
                received.summary().totalDurationSeconds());

        mvc.perform(
                get(bancoUrl + "/revisions")
                        .session(banco))
                .andExpect(status().isOk());
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private ReportDetailDto detail(
            String url,
            MockHttpSession session
    ) throws Exception {

        return (ReportDetailDto) Objects.requireNonNull(
                mvc.perform(
                        get(url).session(session))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getModelAndView()
        ).getModel().get("report");
    }

    private MockHttpServletRequestBuilder save(
            String url,
            MockHttpSession session,
            Long version,
            UUID activityId,
            String endTime
    ) {

        return post(url + "/save")
                .session(session)
                .with(csrf())
                .param(
                        "expectedVersion",
                        version.toString())
                .param(
                        "importedId",
                        activityId.toString())
                .param("importedCount", "5")
                .param("importedType", "FAMILY")
                .param("importedEndTime", endTime)
                .param("totalDistinctBeneficiaries", "5")
                .param("withDisability", "0")
                .param("thirdCountryNationals", "0")
                .param("foreignersAndMinorities", "0")
                .param("homeless", "0");
    }

    private MockHttpSession newOperator()
            throws Exception {

        UUID id = UUID.randomUUID();

        String username =
                "operator_" + id.toString()
                        .replace("-", "");

        String password =
                UUID.randomUUID().toString();

        operators.create(
                new Operator(
                        id,
                        "Operatore",
                        "Test",
                        OperatorType.INTERNO_BANCO,
                        null,
                        null,
                        true,
                        null));

        accounts.create(
                id,
                username,
                password);

        return login(username, password);
    }

    private MockHttpSession login(
            String username,
            String password
    ) throws Exception {

        return (MockHttpSession) Objects.requireNonNull(
                mvc.perform(
                        formLogin()
                                .user(username)
                                .password(password))
                        .andExpect(status().is3xxRedirection())
                        .andReturn()
                        .getRequest()
                        .getSession(false));
    }

    private static String findTag(
            String html,
            String regex
    ) {

        var matcher = Pattern.compile(regex)
                .matcher(html);

        assertTrue(
                matcher.find(),
                "Elemento HTML non trovato: " + regex);

        return matcher.group();
    }

    private static String submitButton(String html) {

        return findTag(
                html,
                "<button\\b"
                        + "(?=[^>]*id=\"report-submit\")"
                        + "[^>]*>");
    }
}