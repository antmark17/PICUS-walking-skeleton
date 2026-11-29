package it.picus.integration;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;

import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;

import it.picus.organizations.domain.DemoOrganizationIds;

import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;

import it.picus.requests.api.*;
import it.picus.requests.domain.*;

import it.picus.reporting.api.*;

import java.time.*;
import java.util.*;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import org.springframework.mock.web.MockHttpSession;

import org.springframework.test.web.servlet.MockMvc;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-integration-g1-g2",
        "spring.datasource.url=jdbc:h2:mem:completed-reporting-integration;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class CompletedActivityReportingIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    OperatorRepository operators;

    @Autowired
    OperatorAccountService accounts;

    @Autowired
    AppointmentRepository appointments;

    @Autowired
    ProposalRepository proposals;

    @Autowired
    ServiceRequestRepository requests;

    @Autowired
    PlatformTransactionManager transactions;

    private static final ZoneId ROME =
            ZoneId.of("Europe/Rome");

    // =============================================
    // TEST - INTEGRAZIONE REALE G2 -> G1 -> G3
    // =============================================

    @Test
    void importsRealVerifiedAppointmentsAndPreservesSourceData()
            throws Exception {

        var operator = newOperator();

        var otherOperator = newOperator();

        var banco = login(
                "banco",
                "password-sintetica-integration-g1-g2");

        LocalDate day = LocalDate.now(ROME)
                .minusDays(2);

        int quarter =
                (day.getMonthValue() - 1) / 3 + 1;

        // Prestazione personale senza orario finale.

        Appointment incomplete = prepareAppointment(
                operator.id(),
                ProviderKind.PROGRAM_OPERATOR,
                day,
                null,
                true
        );

        // Prestazione remota completa.

        Appointment complete = prepareAppointment(
                operator.id(),
                ProviderKind.PICUS_REMOTE,
                day,
                LocalTime.of(10, 0),
                true
        );

        // Prestazione appartenente a un altro operatore.

        Appointment foreign = prepareAppointment(
                otherOperator.id(),
                ProviderKind.PROGRAM_OPERATOR,
                day,
                LocalTime.of(10, 0),
                true
        );

        // Prestazione con richiesta non conclusa.

        Appointment inconsistent = prepareAppointment(
                operator.id(),
                ProviderKind.PROGRAM_OPERATOR,
                day,
                LocalTime.of(10, 0),
                false
        );

        // =============================================
        // 1 - Creazione della scheda
        // =============================================

        String url = Objects.requireNonNull(
                mvc.perform(
                        post("/operator/reports")
                                .session(operator.session())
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

        ReportDetailDto draft =
                detail(url, operator.session());

        // =============================================
        // 2 - Recupero delle prestazioni reali G2
        // =============================================

        var result = mvc.perform(
                get(url + "/import")
                        .session(operator.session()))
                .andExpect(status().isOk())
                .andReturn();

        var model = Objects.requireNonNull(
                result.getModelAndView()).getModel();

        var items = ((List<?>) model.get("items"))
                .stream()
                .map(CompletedActivityDto.class::cast)
                .toList();

        assertEquals(2, items.size());

        var ids = items.stream()
                .map(CompletedActivityDto::appointmentId)
                .toList();

        assertTrue(ids.contains(incomplete.id()));
        assertTrue(ids.contains(complete.id()));

        assertFalse(ids.contains(foreign.id()));
        assertFalse(ids.contains(inconsistent.id()));

        var missing = items.stream()
                .filter(a -> a.appointmentId()
                        .equals(incomplete.id()))
                .findFirst()
                .orElseThrow();

        assertTrue(missing.endTime().isEmpty());

        assertTrue(missing.isImportableInDraft());

        assertFalse(missing.hasRequiredDetails());

        // =============================================
        // 3 - Importazione delle due prestazioni
        // =============================================

        mvc.perform(
                post(url + "/import")
                        .session(operator.session())
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                draft.summary().version().toString())
                        .param(
                                "selected",
                                incomplete.id().toString(),
                                complete.id().toString())
                        .param(
                                "count_" + incomplete.id(),
                                "5")
                        .param(
                                "type_" + incomplete.id(),
                                "FAMILY")
                        .param(
                                "count_" + complete.id(),
                                "3")
                        .param(
                                "type_" + complete.id(),
                                "INDIVIDUAL"))
                .andExpect(status().is3xxRedirection());

        ReportDetailDto imported =
                detail(url, operator.session());

        assertEquals(2, imported.activities().size());

        assertEquals(
                3600L,
                imported.summary().totalDurationSeconds());

        assertEquals(
                8L,
                imported.summary().totalParticipations());

        ReportActivityDto incompleteActivity =
                imported.activities().stream()
                        .filter(a -> incomplete.id()
                                .equals(a.appointmentId()))
                        .findFirst()
                        .orElseThrow();

        assertNull(incompleteActivity.endTime());

        assertEquals(
                incomplete.requestId(),
                incompleteActivity.requestId());

        assertEquals(
                incomplete.measureId(),
                incompleteActivity.measureId());

        assertEquals(
                incomplete.measureName(),
                incompleteActivity.measureDescription());

        assertEquals(
                DemoOrganizationIds.OPT_A,
                incompleteActivity.organizationId());

        // =============================================
        // 4 - Blocco dell'invio incompleto
        // =============================================

        mvc.perform(
                post(url + "/submit")
                        .session(operator.session())
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                imported.summary().version().toString())
                        .param("accuracyConfirmed", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("reportError"));

        assertEquals(
                ReportStatus.BOZZA,
                detail(url, operator.session())
                        .summary()
                        .status());

        // =============================================
        // 5 - Completamento dell'orario nel reporting
        // =============================================

        mvc.perform(
                post(url + "/save")
                        .session(operator.session())
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                imported.summary().version().toString())
                        .param(
                                "importedId",
                                incompleteActivity.id().toString())
                        .param("importedCount", "5")
                        .param("importedType", "FAMILY")
                        .param("importedEndTime", "10:30")
                        .param("totalDistinctBeneficiaries", "8")
                        .param("withDisability", "0")
                        .param("thirdCountryNationals", "0")
                        .param("foreignersAndMinorities", "0")
                        .param("homeless", "0"))
                .andExpect(status().is3xxRedirection());

        ReportDetailDto completed =
                detail(url, operator.session());

        assertEquals(
                9000L,
                completed.summary().totalDurationSeconds());

        assertEquals(2, completed.activities().size());

        assertTrue(
                completed.activities().stream()
                        .allMatch(ReportActivityDto::hasKnownDuration));

        // =============================================
        // 6 - Nessuna modifica ai dati originali G2
        // =============================================

        Appointment original = appointments
                .findById(incomplete.id())
                .orElseThrow();

        assertNull(original.details().endTime());

        assertEquals(
                incomplete.version(),
                original.version());

        assertEquals(
                AppointmentStatus.PERFORMED,
                original.status());

        assertEquals(
                RequestStatus.COMPLETATA,
                requests.findById(incomplete.requestId())
                        .orElseThrow()
                        .getStatus());

        // =============================================
        // 7 - Nessun accesso alla scheda altrui
        // =============================================

        mvc.perform(
                get(url)
                        .session(otherOperator.session()))
                .andExpect(status().isNotFound());

        // =============================================
        // 8 - Invio e consultazione Banco
        // =============================================

        mvc.perform(
                post(url + "/submit")
                        .session(operator.session())
                        .with(csrf())
                        .param(
                                "expectedVersion",
                                completed.summary().version().toString())
                        .param("accuracyConfirmed", "true"))
                .andExpect(status().is3xxRedirection());

        String bancoUrl =
                url.replace("/operator/", "/banco/");

        ReportDetailDto received =
                detail(bancoUrl, banco);

        assertEquals(
                ReportStatus.INVIATA,
                received.summary().status());

        assertEquals(
                9000L,
                received.summary().totalDurationSeconds());

        assertEquals(2, received.activities().size());

        mvc.perform(
                get(bancoUrl + "/revisions")
                        .session(banco))
                .andExpect(status().isOk());
    }

    // =============================================
    // PREPARAZIONE DATI REALI NEL DATABASE DI TEST
    // =============================================

    private Appointment prepareAppointment(
            UUID operatorId,
            ProviderKind kind,
            LocalDate day,
            LocalTime endTime,
            boolean completed
    ) {

        return Objects.requireNonNull(
                new TransactionTemplate(transactions)
                        .execute(transaction -> {

                            Instant created = day
                                    .minusDays(2)
                                    .atTime(9, 0)
                                    .atZone(ROME)
                                    .toInstant();

                            Instant verified = day
                                    .atTime(12, 0)
                                    .atZone(ROME)
                                    .toInstant();

                            var root = requests.save(
                                    new ServiceRequest(
                                            UUID.randomUUID(),
                                            DemoOrganizationIds.OPT_A,
                                            UUID.randomUUID(),
                                            "Misura storica di integrazione",
                                            RequestStatus.IN_ELABORAZIONE,
                                            created,
                                            created
                                    ));

                            var recipient =
                                    new ProposalRecipient(
                                            ProposalRecipient.Type.PROGRAM_OPERATOR,
                                            operatorId
                                    );

                            var pending = proposals.save(
                                    ProviderProposal.pending(
                                            root.getId(),
                                            1,
                                            UUID.randomUUID(),
                                            0,
                                            new ProviderKey(
                                                    kind,
                                                    operatorId),
                                            recipient,
                                            1,
                                            ProposalSelectionReason.FOLLOW_RECOMMENDATION,
                                            Set.of(),
                                            false,
                                            created
                                    ));

                            var accepted = proposals.save(
                                    pending.accept(created));

                            var details = new AppointmentDetails(
                                    day,
                                    LocalTime.of(9, 0),
                                    endTime,
                                    DeliveryMode.REMOTE,
                                    null,
                                    null,
                                    null,
                                    null,
                                    "https://video.example.test/integration"
                            );

                            var appointment = appointments.save(
                                    Appointment.create(
                                            root,
                                            accepted,
                                            details,
                                            null,
                                            0,
                                            ROME,
                                            null,
                                            created
                                    ));

                            appointment = appointments.save(
                                    appointment.confirm(created));

                            appointment = appointments.save(
                                    appointment.publish(created));

                            appointment = appointments.save(
                                    appointment.perform(
                                            verified,
                                            "banco"));

                            proposals.save(
                                    accepted.close(
                                            ProposalReason.REQUEST_COMPLETED,
                                            verified));

                            if (completed) {

                                root.finish(
                                        RequestStatus.COMPLETATA,
                                        verified);

                                requests.save(root);
                            }

                            return appointment;
                        })
        );
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private record OperatorSession(
            UUID id,
            MockHttpSession session
    ) {}

    private OperatorSession newOperator()
            throws Exception {

        UUID id = UUID.randomUUID();

        String username = "operator_"
                + id.toString().replace("-", "");

        String password =
                UUID.randomUUID().toString();

        operators.create(
                new Operator(
                        id,
                        "Operatore",
                        "Integrazione",
                        OperatorType.INTERNO_BANCO,
                        null,
                        null,
                        true,
                        null
                ));

        accounts.create(
                id,
                username,
                password);

        return new OperatorSession(
                id,
                login(username, password));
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
}