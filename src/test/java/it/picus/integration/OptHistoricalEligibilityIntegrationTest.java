package it.picus.integration;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.reporting.api.OptMeasureEligibilityLookup;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import it.picus.reporting.api.OptStatisticsUseCases;
import it.picus.reporting.api.OptStatisticsFilter;
import it.picus.reporting.api.OptMeasureStatisticsDto;
import it.picus.reporting.api.SaveOptStatisticsCommand;
import it.picus.reporting.api.BeneficiaryStatisticsDto;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.hasKey;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional

class OptHistoricalEligibilityIntegrationTest {

    private static final UUID OPT_A = DemoOrganizationIds.OPT_A;

    private static final UUID OPT_B = DemoOrganizationIds.OPT_B;

    @Autowired
    private CatalogUseCases catalog;

    @Autowired
    private it.picus.catalog.api.MeasureLookup measures;

    @Autowired
    private ProviderOfferUseCases offers;

    @Autowired
    private ProviderOfferLookup currentOffers;

    @Autowired
    private OptMeasureEligibilityLookup eligibility;

    @Autowired
    private OptStatisticsUseCases statistics;

    @Autowired
    private MockMvc mvc;

    @TestBean(name = "reportingClock", methodName = "createReportingClock")
    private Clock reportingClock;

    static Clock createReportingClock() {

        return new MutableClock(
                new AtomicReference<>(
                        Instant.parse("2026-06-01T00:00:00Z")),
                ZoneOffset.UTC);
    }

    @MockitoBean
    private CurrentActorProvider actors;

    @TestBean(name = "catalogClock", methodName = "createCatalogClock")
    private Clock catalogClock;

    @TestBean(name = "providerOfferClock", methodName = "createOfferClock")
    private Clock offerClock;

    static Clock createCatalogClock() {

        return new MutableClock(
                new AtomicReference<>(
                        Instant.parse("2026-06-01T00:00:00Z")),
                ZoneOffset.UTC);
    }

    static Clock createOfferClock() {

        return new MutableClock(
                new AtomicReference<>(
                        Instant.parse("2026-06-01T00:00:00Z")),
                ZoneOffset.UTC);
    }

    @BeforeEach
    void setUp() {

        setTime("2026-07-01T00:00:00Z");

        banco();
    }

    // =============================================
    // TEST 1 - APPROVAZIONE E SOSPENSIONE REALE
    // =============================================

    @Test
    void preservesHistoricalEligibilityAfterSuspension() {

        MeasureView measure = createMeasure();

        setTime("2026-07-05T00:00:00Z");

        opt(OPT_A);

        ProviderOfferView pending = offers.submitOffer(
                command(measure.id()));

        assertEquals(
                ProviderOfferStatus.PENDING_APPROVAL,
                pending.status());

        assertFalse(
                reportable(OPT_A, measure.id(), 3));

        // Approvazione effettiva del Banco.

        setTime("2026-07-10T00:00:00Z");

        banco();

        ProviderOfferView approved = offers.approve(
                pending.id(),
                pending.version());

        setTime("2026-07-11T00:00:00Z");

        opt(OPT_A);

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        // Sospensione all'inizio del Q4 italiano:
        // 1 ottobre, ore 00:00 Europe/Rome.

        setTime("2026-09-30T22:00:00Z");

        ProviderOfferView suspended = offers.suspendMine(
                approved.id(),
                approved.version());

        setTime("2026-11-01T00:00:00Z");

        assertEquals(
                ProviderOfferStatus.SUSPENDED,
                suspended.status());

        assertTrue(
                currentOffers
                        .findEligibleById(suspended.id())
                        .isEmpty());

        // La sospensione corrente non cancella il Q3.

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        assertFalse(
                reportable(OPT_A, measure.id(), 4));

        assertEquals(

                List.of(
                        ProviderOfferStatus.PENDING_APPROVAL,
                        ProviderOfferStatus.APPROVED,
                        ProviderOfferStatus.SUSPENDED),

                offers.getHistory(suspended.id())
                        .stream()
                        .map(OfferEventView::status)
                        .toList());

        // Nuova presentazione e riapprovazione.

        setTime("2026-11-10T00:00:00Z");

        ProviderOfferView resubmitted = offers.updateMine(
                suspended.id(),
                suspended.version(),
                command(measure.id()));

        assertFalse(
                reportable(OPT_A, measure.id(), 4));

        setTime("2026-11-15T00:00:00Z");

        banco();

        offers.approve(
                resubmitted.id(),
                resubmitted.version());

        setTime("2026-11-20T00:00:00Z");

        opt(OPT_A);

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        assertTrue(
                reportable(OPT_A, measure.id(), 4));
    }

    // =============================================
    // TEST 2 - DISATTIVAZIONE STORICA DELLA MISURA
    // =============================================

    @Test
    void preservesHistoricalEligibilityAfterMeasureDeactivation() {

        MeasureView measure = createMeasure();

        setTime("2026-07-05T00:00:00Z");

        opt(OPT_A);

        ProviderOfferView pending = offers.submitOffer(
                command(measure.id()));

        setTime("2026-07-10T00:00:00Z");

        banco();

        ProviderOfferView approved = offers.approve(
                pending.id(),
                pending.version());

        setTime("2026-07-11T00:00:00Z");

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        // Disattivazione all'inizio esatto del Q4.

        setTime("2026-09-30T22:00:00Z");

        MeasureView inactive = catalog.setMeasureActive(
                measure.id(),
                measure.version(),
                false);

        setTime("2026-11-01T00:00:00Z");

        assertFalse(
                measures.findById(measure.id())
                        .orElseThrow()
                        .active());

        // Il matching corrente non puo usare l'offerta.

        assertTrue(
                currentOffers
                        .findEligibleById(approved.id())
                        .isEmpty());

        opt(OPT_A);

        // La rendicontazione storica resta disponibile.

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        assertFalse(
                reportable(OPT_A, measure.id(), 4));

        // Riattivazione della misura nel Q4.

        setTime("2026-11-20T00:00:00Z");

        banco();

        catalog.setMeasureActive(
                inactive.id(),
                inactive.version(),
                true);

        setTime("2026-11-25T00:00:00Z");

        opt(OPT_A);

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        assertTrue(
                reportable(OPT_A, measure.id(), 4));
    }

    // =============================================
    // TEST 3 - OWNERSHIP E AUTORIZZAZIONE REALE
    // =============================================

    @Test
    void isolatesOrganizationsAndEnforcesRoles() {

        MeasureView measure = createMeasure();

        setTime("2026-07-05T00:00:00Z");

        opt(OPT_A);

        ProviderOfferView pending = offers.submitOffer(
                command(measure.id()));

        setTime("2026-07-10T00:00:00Z");

        banco();

        offers.approve(
                pending.id(),
                pending.version());

        setTime("2026-07-15T00:00:00Z");

        opt(OPT_A);

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        opt(OPT_B);

        // OPT B non dispone di un'offerta propria.

        assertFalse(
                reportable(OPT_B, measure.id(), 3));

        // OPT B non puo interrogare l'idoneita di OPT A.

        assertThrows(
                AccessDeniedException.class,
                () -> reportable(
                        OPT_A,
                        measure.id(),
                        3));

        // Il Banco puo consultare entrambe.

        banco();

        assertTrue(
                reportable(OPT_A, measure.id(), 3));

        assertFalse(
                reportable(OPT_B, measure.id(), 3));

        // L'operatore personale non e autorizzato.

        operator();

        assertThrows(
                AccessDeniedException.class,
                () -> reportable(
                        OPT_A,
                        measure.id(),
                        3));
    }

    @Test
    void canSaveHistoricalStatisticsAfterMeasureDeactivation() {

        MeasureView measure = createMeasure();

        setTime("2026-07-05T00:00:00Z");

        opt(OPT_A);

        ProviderOfferView pending = offers.submitOffer(
                command(measure.id()));

        setTime("2026-07-10T00:00:00Z");

        banco();

        offers.approve(
                pending.id(),
                pending.version());

        // Disattivazione della misura all'inizio del Q4.

        setTime("2026-09-30T22:00:00Z");

        catalog.setMeasureActive(
                measure.id(),
                measure.version(),
                false);

        setTime("2026-11-20T00:00:00Z");

        opt(OPT_A);

        // La misura non e piu attiva.

        assertFalse(
                measures.findById(measure.id())
                        .orElseThrow()
                        .active());

        // Il Q3 resta rendicontabile.

        OptMeasureStatisticsDto saved = statistics.saveForMeasure(

                measure.id(),

                2026,

                3,

                statisticsCommand(null, 50));

        assertEquals(
                OPT_A,
                saved.organizationId());

        assertEquals(
                measure.id(),
                saved.measureId());

        assertEquals(2026, saved.year());

        assertEquals(3, saved.quarter());

        assertEquals(
                50,
                saved.statistics()
                        .totalDistinctBeneficiaries());

        assertEquals(
                List.of(saved),
                statistics.listMine());

        // Aggiornamento delle statistiche storiche.

        OptMeasureStatisticsDto updated = statistics.saveForMeasure(

                measure.id(),

                2026,

                3,

                statisticsCommand(
                        saved.version(),
                        75));

        assertEquals(
                saved.id(),
                updated.id());

        assertTrue(
                updated.version() > saved.version());

        assertEquals(
                75,
                updated.statistics()
                        .totalDistinctBeneficiaries());

        // Il Q4 non e rendicontabile.

        assertThrows(
                AccessDeniedException.class,

                () -> statistics.saveForMeasure(

                        measure.id(),

                        2026,

                        4,

                        statisticsCommand(null, 100)));

        assertEquals(
                List.of(updated),
                statistics.listMine());

        // Consultazione riservata al Banco.

        banco();

        assertEquals(
                List.of(updated),

                statistics.listForBanco(

                        new OptStatisticsFilter(
                                2026,
                                3,
                                OPT_A,
                                measure.id())));
    }

    @Test
    void statisticsRemainIsolatedBetweenOrganizations() {

        MeasureView measure = createMeasure();

        setTime("2026-07-05T00:00:00Z");

        opt(OPT_A);

        ProviderOfferView pending = offers.submitOffer(
                command(measure.id()));

        setTime("2026-07-10T00:00:00Z");

        banco();

        offers.approve(
                pending.id(),
                pending.version());

        setTime("2026-11-20T00:00:00Z");

        opt(OPT_A);

        OptMeasureStatisticsDto saved = statistics.saveForMeasure(

                measure.id(),

                2026,

                3,

                statisticsCommand(null, 40));

        // OPT B non deve vedere le statistiche di OPT A.

        opt(OPT_B);

        assertTrue(
                statistics.listMine().isEmpty());

        // OPT B non dispone di un'offerta idonea.

        assertThrows(
                AccessDeniedException.class,

                () -> statistics.saveForMeasure(

                        measure.id(),

                        2026,

                        3,

                        statisticsCommand(null, 999)));

        // OPT B non puo aggiornare le statistiche di OPT A.

        assertThrows(
                AccessDeniedException.class,

                () -> statistics.saveForMeasure(

                        measure.id(),

                        2026,

                        3,

                        statisticsCommand(
                                saved.version(),
                                999)));

        // OPT A conserva i propri dati.

        opt(OPT_A);

        assertEquals(
                List.of(saved),
                statistics.listMine());

        // Il Banco puo consultare ma non salvare.

        banco();

        assertEquals(
                List.of(saved),

                statistics.listForBanco(

                        new OptStatisticsFilter(
                                2026,
                                3,
                                OPT_A,
                                measure.id())));

        assertThrows(
                AccessDeniedException.class,

                () -> statistics.saveForMeasure(

                        measure.id(),

                        2026,

                        3,

                        statisticsCommand(null, 100)));

        // L'operatore personale non puo consultare
        // le statistiche delle OPT.

        operator();

        assertThrows(
                AccessDeniedException.class,
                statistics::listMine);

        assertThrows(
                AccessDeniedException.class,

                () -> statistics.listForBanco(

                        new OptStatisticsFilter(
                                2026,
                                3,
                                null,
                                null)));
    }

    @Test
    void mvcAllowsHistoricalStatisticsAndProtectsOwnership()
            throws Exception {

        MeasureView measure = prepareHistoricalMeasure();

        // Accesso alla Sezione 1 OPT.

        opt(OPT_A);

        mvc.perform(

                get("/opt/statistics")

                        .with(user("opt-test").roles("OPT"))

        )

                .andExpect(status().isOk())

                .andExpect(view().name("opt/statistics"))

                .andExpect(model().attribute(
                        "statisticsAvailable",
                        true))

                .andExpect(model().attribute(
                        "measureNames",
                        hasKey(measure.id())));

        // La compilazione segue l'idoneita storica, non lo stato corrente.
        mvc.perform(get("/opt/statistics").with(user("opt-test").roles("OPT"))
                        .param("year", "2026").param("quarter", "3")
                        .param("measureId", measure.id().toString()).param("compile", "true"))
                .andExpect(status().isOk()).andExpect(model().attribute("canCompile", true));
        mvc.perform(get("/opt/statistics").with(user("opt-test").roles("OPT"))
                        .param("year", "2026").param("quarter", "4")
                        .param("measureId", measure.id().toString()).param("compile", "true"))
                .andExpect(status().isOk()).andExpect(model().attribute("canCompile", false));

        // Salvataggio relativo al Q3, nonostante
        // la misura sia attualmente disattivata.

        mvc.perform(

                statisticsPost(
                        measure.id(),
                        3,
                        50)

        )

                .andExpect(status().is3xxRedirection())

                .andExpect(redirectedUrl(
                        "/opt/statistics?year=2026&quarter=3&measureId=" + measure.id()));

        OptMeasureStatisticsDto saved = statistics.listMine().getFirst();

        assertEquals(
                50,
                saved.statistics()
                        .totalDistinctBeneficiaries());

        assertEquals(3, saved.quarter());

        // Apertura della registrazione personale.

        mvc.perform(

                get(
                        "/opt/statistics/{id}",
                        saved.id())

                        .with(user("opt-test").roles("OPT"))

        )

                .andExpect(status().isOk())

                .andExpect(view().name("opt/statistics"));

        // OPT B non puo aprire la registrazione di OPT A.

        opt(OPT_B);

        mvc.perform(

                get(
                        "/opt/statistics/{id}",
                        saved.id())

                        .with(user("opt-b-test").roles("OPT"))

        )

                .andExpect(status().isNotFound());

        // Consultazione riservata al Banco.

        banco();

        mvc.perform(

                get("/banco/opt-statistics")

                        .with(user("banco-test").roles("BANCO"))

                        .param("year", "2026")

                        .param("quarter", "3")

                        .param(
                                "organizationId",
                                OPT_A.toString())

                        .param(
                                "measureId",
                                measure.id().toString())

        )

                .andExpect(status().isOk())

                .andExpect(view().name(
                        "banco/reports/opt-statistics"))

                .andExpect(model().attribute(
                        "rows",
                        List.of(saved)));
    }

    @Test
    void mvcRejectsStatisticsForIneligibleQuarter()
            throws Exception {

        MeasureView measure = prepareHistoricalMeasure();

        opt(OPT_A);

        // La misura non e mai stata attiva nel Q4.

        mvc.perform(

                statisticsPost(
                        measure.id(),
                        4,
                        100)

        )

                .andExpect(status().isForbidden());

        // Nessuna registrazione deve essere stata creata.

        assertTrue(
                statistics.listMine().isEmpty());
    }

    @Test
    void mvcEnforcesRolesAndCsrf()
            throws Exception {

        // Il Banco non puo accedere all'area OPT.

        banco();

        mvc.perform(

                get("/opt/statistics")

                        .with(user("banco-test").roles("BANCO"))

        )

                .andExpect(status().isForbidden());

        // Una OPT non puo accedere all'area Banco.

        opt(OPT_A);

        mvc.perform(

                get("/banco/opt-statistics")

                        .with(user("opt-test").roles("OPT"))

        )

                .andExpect(status().isForbidden());

        // L'operatore personale non puo accedere
        // alle statistiche OPT.

        operator();

        mvc.perform(

                get("/opt/statistics")

                        .with(
                                user("operator-test")
                                        .roles("OPERATORE"))

        )

                .andExpect(status().isForbidden());

        // Una richiesta POST priva di token CSRF
        // deve essere respinta.

        opt(OPT_A);

        mvc.perform(

                post("/opt/statistics")

                        .with(user("opt-test").roles("OPT"))

        )

                .andExpect(status().isForbidden());
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private MeasureView createMeasure() {

        banco();

        return catalog.createMeasure(

                new MeasureCommand(

                        "Misura storica " + UUID.randomUUID(),

                        "Misura per test di rendicontazione",

                        true));
    }

    private ProviderOfferCommand command(
            UUID measureId) {

        return new ProviderOfferCommand(

                measureId,

                Set.of(DeliveryMode.IN_PERSON),

                "Sede OPT di test",

                List.of(

                        new WeeklyAvailability(

                                DayOfWeek.MONDAY,

                                LocalTime.of(9, 0),

                                LocalTime.of(12, 0))),

                List.of());
    }

    private boolean reportable(

            UUID organizationId,

            UUID measureId,

            int quarter

    ) {

        return eligibility.isReportable(

                organizationId,

                measureId,

                2026,

                quarter);
    }

    private void opt(UUID organizationId) {

        when(actors.currentActor()).thenReturn(

                new AuthenticatedActor(

                        "opt-test",

                        ActorRole.OPT,

                        Optional.of(organizationId)));
    }

    private void banco() {

        when(actors.currentActor()).thenReturn(

                new AuthenticatedActor(

                        "banco-test",

                        ActorRole.BANCO,

                        Optional.empty()));
    }

    private void operator() {

        when(actors.currentActor()).thenReturn(

                new AuthenticatedActor(

                        "operator-test",

                        ActorRole.OPERATORE,

                        Optional.empty(),

                        Optional.of(UUID.randomUUID())));
    }

    private void setTime(String instant) {

        Instant time = Instant.parse(instant);

        ((MutableClock) catalogClock)
                .setInstant(time);

        ((MutableClock) offerClock)
                .setInstant(time);

        ((MutableClock) reportingClock)
                .setInstant(time);
    }

    private SaveOptStatisticsCommand statisticsCommand(

            Long version,

            int total

    ) {

        return new SaveOptStatisticsCommand(

                version,

                new BeneficiaryStatisticsDto(

                        total,

                        0,

                        0,

                        0,

                        0,

                        null,

                        null,

                        null,

                        null));
    }

    @Test
    void mvcSection1DetailedCountsRoundTripAndBancoCanReadThem() throws Exception {
        MeasureView measure = prepareHistoricalMeasure();
        opt(OPT_A);
        mvc.perform(get("/opt/statistics").with(user("opt-test").roles("OPT"))
                        .param("year", "2026").param("quarter", "3")
                        .param("measureId", measure.id().toString()).param("compile", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"women\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"seniorsOver65\"")));
        mvc.perform(section1Post(measure.id(), "6"))
                .andExpect(status().is3xxRedirection());
        var saved = statistics.listMine().getFirst();
        var counts = saved.statistics();
        assertEquals(new BeneficiaryStatisticsDto(10, 8, 8, 8, 8,
                2, null, null, 3, 6, 4, 2, 3, 2), counts);
        var result = mvc.perform(get("/opt/statistics/{id}", saved.id())
                        .with(user("opt-test").roles("OPT")))
                .andExpect(status().isOk()).andReturn();
        var form = (it.picus.requests.web.OptStatisticsController.StatisticsForm)
                result.getModelAndView().getModel().get("statsForm");
        assertEquals("6", form.women());
        assertEquals("4", form.men());
        assertEquals("2", form.adults18To29());
        assertEquals("3", form.adults30To64());
        assertEquals("2", form.seniorsOver65());
        opt(OPT_B);
        assertTrue(statistics.listMine().isEmpty());
        banco();
        mvc.perform(get("/banco/opt-statistics").with(user("banco-test").roles("BANCO"))
                        .param("year", "2026").param("quarter", "3")
                        .param("organizationId", OPT_A.toString()).param("measureId", measure.id().toString()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("rows", List.of(saved)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Donne")));
    }

    @Test
    void mvcSection1RejectsInconsistentGenderWithoutSaving() throws Exception {
        MeasureView measure = prepareHistoricalMeasure();
        opt(OPT_A);
        mvc.perform(section1Post(measure.id(), "7"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("workflowError"));
        assertTrue(statistics.listMine().isEmpty());
    }

    private MockHttpServletRequestBuilder section1Post(UUID measureId, String women) {
        return post("/opt/statistics").with(user("opt-test").roles("OPT")).with(csrf())
                .param("measureId", measureId.toString()).param("year", "2026").param("quarter", "3")
                .param("expectedVersion", "").param("totalDistinctBeneficiaries", "10")
                .param("withDisability", "8").param("thirdCountryNationals", "8")
                .param("foreignersAndMinorities", "8").param("homeless", "8")
                .param("minors", "2").param("familyUnits", "3")
                .param("women", women).param("men", "4")
                .param("adults18To29", "2").param("adults30To64", "3").param("seniorsOver65", "2");
    }

    private MeasureView prepareHistoricalMeasure() {

        MeasureView measure = createMeasure();

        setTime("2026-07-05T00:00:00Z");

        opt(OPT_A);

        ProviderOfferView pending = offers.submitOffer(
                command(measure.id()));

        setTime("2026-07-10T00:00:00Z");

        banco();

        offers.approve(
                pending.id(),
                pending.version());

        // Disattivazione all'inizio del Q4 italiano.

        setTime("2026-09-30T22:00:00Z");

        catalog.setMeasureActive(

                measure.id(),

                measure.version(),

                false);

        setTime("2026-11-20T00:00:00Z");

        return measure;
    }

    private MockHttpServletRequestBuilder statisticsPost(

            UUID measureId,

            int quarter,

            int total

    ) {

        return post("/opt/statistics")

                .with(user("opt-test").roles("OPT"))

                .with(csrf())

                .param("measureId", measureId.toString())

                .param("year", "2026")

                .param("quarter", Integer.toString(quarter))

                .param("expectedVersion", "")

                .param(
                        "totalDistinctBeneficiaries",
                        Integer.toString(total))

                .param("withDisability", "0")

                .param("thirdCountryNationals", "0")

                .param("foreignersAndMinorities", "0")

                .param("homeless", "0")

                .param("minors", "")

                .param("adults18To64", "")

                .param("seniors65Plus", "")

                .param("familyUnits", "");
    }

    private static final class MutableClock
            extends Clock {

        private final AtomicReference<Instant> current;

        private final ZoneId zone;

        private MutableClock(

                AtomicReference<Instant> current,

                ZoneId zone

        ) {

            this.current = current;

            this.zone = zone;
        }

        void setInstant(Instant instant) {

            current.set(instant);
        }

        @Override
        public Instant instant() {

            return current.get();
        }

        @Override
        public ZoneId getZone() {

            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {

            return new MutableClock(
                    current,
                    zone);
        }
    }
}