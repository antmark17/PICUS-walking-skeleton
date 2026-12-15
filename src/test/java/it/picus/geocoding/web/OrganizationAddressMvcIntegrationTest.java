package it.picus.geocoding.web;

import static it.picus.geocoding.GeoapifyJson.hit;
import static it.picus.geocoding.GeoapifyJson.response;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import it.picus.anncsu.AnncsuFixture;
import it.picus.anncsu.infrastructure.AnncsuImporter;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.application.OrganizationLocationStore;
import it.picus.geocoding.infrastructure.GeoapifyTransport;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Real application (security, CSRF, JPA on an isolated in-memory H2) with a synthetic ANNCSU archive and a
 * simulated Geoapify: no operational database, no network, no credits.
 */
@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-indirizzi",
        "picus.geocoding.geoapify.api-key=chiave-di-test",
        "picus.geocoding.rate-limit.verify-per-minute=1000"
})
@AutoConfigureMockMvc
@Import(OrganizationAddressMvcIntegrationTest.FakeGeoapify.class)
class OrganizationAddressMvcIntegrationTest {

    static final String PASSWORD = "password-sintetica-indirizzi";
    static final String BASE = "/banco/organizations/registry";
    static final AtomicInteger GEOAPIFY_CALLS = new AtomicInteger();
    static volatile Supplier<GeoapifyTransport.Response> geoapify;
    static final Path ARCHIVE;

    static {
        try {
            Path dir = Files.createTempDirectory("picus-anncsu-mvc");
            Path src = AnncsuFixture.standard().writeInto(dir.resolve("src"));
            ARCHIVE = dir.resolve("archive/anncsu.mv.db");
            new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"),
                    src.resolve("stradarioTest20261201.zip"), src.resolve("Elenco-comuni-test.xlsx"), ARCHIVE);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void archive(DynamicPropertyRegistry r) { r.add("picus.anncsu.archive-file", ARCHIVE::toString); }

    @TestConfiguration
    static class FakeGeoapify {
        @Bean @Primary
        GeoapifyTransport fakeTransport() {
            return (Map<String, String> p) -> {
                GEOAPIFY_CALLS.incrementAndGet();
                return geoapify.get();
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired OrganizationRepository organizations;
    @Autowired OptAccountService accounts;
    @Autowired OrganizationLocationStore locations;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        GEOAPIFY_CALLS.set(0);
        jdbc.update("delete from geocode_cache");
        geoapify = () -> new GeoapifyTransport.Response(200, "{\"results\":[]}");
    }

    private MockHttpSession login(String user, String password) throws Exception {
        MvcResult r = mvc.perform(formLogin().user(user).password(password)).andReturn();
        return (MockHttpSession) r.getRequest().getSession(false);
    }

    private UUID create(MockHttpSession banco, String name, String street, String civic) throws Exception {
        String username = "opt_" + UUID.randomUUID().toString().replace("-", "");
        MvcResult r = mvc.perform(post(BASE + "/create").session(banco).with(csrf())
                        .param("name", name).param("city", "Napoli").param("cityProvince", "NA")
                        .param("street", street).param("civic", civic)
                        .param("latitude", "1.0").param("longitude", "2.0") // browser-supplied: must be ignored
                        .param("username", username).param("password", "password-lunga-12345"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String location = r.getResponse().getRedirectedUrl();
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }

    // ---- autocomplete ---------------------------------------------------------------------------------------------

    @Test
    void bancoGetsMunicipalityStreetAndCivicSuggestionsWithoutCoordinates() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        mvc.perform(get("/banco/api/address/municipalities").param("q", "S. Giorgio a crem").session(banco))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.items[0].name").value("San Giorgio a Cremano"))
                .andExpect(jsonPath("$.items[0].istat").value("063064"))
                .andExpect(jsonPath("$.items[0].province").value("NA"));
        mvc.perform(get("/banco/api/address/streets").param("istat", "063049").param("q", "piazza michele daste").session(banco))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("PIAZZA MICHELE D'ASTE"));
        MvcResult civics = mvc.perform(get("/banco/api/address/civics").param("istat", "063049").param("street", "1")
                        .param("q", "12").session(banco))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].label").value("12/A"))
                .andExpect(content().string(not(containsString("lat")))).andReturn();
        assertThat(civics.getResponse().getContentAsString()).doesNotContain("longitude", "latitude");
        mvc.perform(get("/banco/api/address/streets").param("istat", "abc").session(banco)).andExpect(status().isBadRequest());
    }

    @Test
    void verifyReportsRecognitionAndPositionPrecisionSeparatelyAndNeverLeaksCoordinates() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        MvcResult ok = mvc.perform(post("/banco/api/address/verify").session(banco).with(csrf())
                        .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("recognized"))
                .andExpect(jsonPath("$.recognition").value("RECOGNIZED"))
                .andExpect(jsonPath("$.position").value("EXACT")).andReturn();
        assertThat(ok.getResponse().getContentAsString()).doesNotContain("40.83", "14.24", "confidence", "latitude", "lat\"");
        mvc.perform(post("/banco/api/address/verify").session(banco).with(csrf())
                        .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "14 bis"))
                .andExpect(jsonPath("$.state").value("approximate")).andExpect(jsonPath("$.position").value("APPROXIMATE"));
        mvc.perform(post("/banco/api/address/verify").session(banco).with(csrf())
                        .param("municipality", "Napoli").param("street", "Via Roma").param("civic", "10"))
                .andExpect(jsonPath("$.state").value("ambiguous"))
                .andExpect(jsonPath("$.suggestions[0].kind").value("street"))
                .andExpect(jsonPath("$.suggestions[0].detail").exists());
        mvc.perform(post("/banco/api/address/verify").session(banco).with(csrf())
                        .param("municipality", "Atlantide").param("street", "Via Roma").param("civic", "10"))
                .andExpect(jsonPath("$.state").value("unverified"));
        assertThat(GEOAPIFY_CALLS.get()).isLessThanOrEqualTo(2); // only the ambiguous street asked the provider (structured + text), nothing else
    }

    @Test
    void fallbackIsCalledOnceAndRepeatedVerificationsUseTheCache() throws Exception {
        geoapify = () -> new GeoapifyTransport.Response(200, response().add(hit().street("Via Toledo").housenumber("7")).build());
        MockHttpSession banco = login("banco", PASSWORD);
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/banco/api/address/verify").session(banco).with(csrf())
                            .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "7"))
                    .andExpect(jsonPath("$.state").value("recognized")).andExpect(jsonPath("$.position").value("EXACT"));
        }
        assertThat(GEOAPIFY_CALLS).hasValue(1);
    }

    @Test
    void providerFailureOnlyDegradesTheVerification() throws Exception {
        geoapify = () -> new GeoapifyTransport.Response(503, "");
        MockHttpSession banco = login("banco", PASSWORD);
        mvc.perform(post("/banco/api/address/verify").session(banco).with(csrf())
                        .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("recognized"))   // ANNCSU recognises the address
                .andExpect(jsonPath("$.position").value("NONE"));
    }

    // ---- security -------------------------------------------------------------------------------------------------

    @Test
    void onlyBancoMayCallTheAddressEndpoints() throws Exception {
        mvc.perform(get("/banco/api/address/municipalities").param("q", "na")).andExpect(status().is3xxRedirection());
        UUID id = UUID.randomUUID();
        String optUser = "opt_" + id.toString().replace("-", "");
        organizations.create(new Organization(id, "OPT Sicurezza Indirizzi"));
        accounts.create(id, optUser, PASSWORD);
        MockHttpSession opt = login(optUser, PASSWORD);
        mvc.perform(get("/banco/api/address/municipalities").param("q", "na").session(opt)).andExpect(status().isForbidden());
        mvc.perform(post("/banco/api/address/verify").session(opt).with(csrf())
                        .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "1"))
                .andExpect(status().isForbidden());
        MockHttpSession banco = login("banco", PASSWORD);
        mvc.perform(post("/banco/api/address/verify").session(banco)
                        .param("municipality", "Napoli").param("street", "Via Toledo").param("civic", "1"))
                .andExpect(status().isForbidden()); // no CSRF token
    }

    // ---- persistence of the position -------------------------------------------------------------------------------

    @Test
    void creationVerifiesServerSideStoresSourceAndIgnoresBrowserCoordinates() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        UUID id = create(banco, "OPT Toledo", "Via Toledo", "1");
        assertThat(organizations.findById(id).orElseThrow().address()).isEqualTo("Via Toledo, 1");
        OrganizationLocation l = locations.find(id).orElseThrow();
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED);
        assertThat(l.source()).isEqualTo(LocationSource.ANNCSU);
        assertThat(l.coordinates().latitude()).isEqualTo(40.8387);
        assertThat(l.exact()).isTrue();
        assertThat(l.geocodedAt()).isNotNull();
        assertThat(l.provinceCode()).isEqualTo("NA");
    }

    @Test
    void editingOtherFieldsKeepsThePositionAndChangingTheAddressRecomputesIt() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        UUID id = create(banco, "OPT Variazioni", "Via Toledo", "1");
        OrganizationLocation first = locations.find(id).orElseThrow();
        long version = versionOf(id);

        // only the name changes
        mvc.perform(post(BASE + "/" + id + "/update").session(banco).with(csrf()).param("version", String.valueOf(version))
                        .param("name", "OPT Variazioni Rinominata").param("city", "Napoli").param("cityProvince", "NA")
                        .param("street", "Via Toledo").param("civic", "1")).andExpect(status().is3xxRedirection());
        assertThat(locations.find(id).orElseThrow().updatedAt()).isEqualTo(first.updatedAt());
        assertThat(GEOAPIFY_CALLS).hasValue(0);

        // the address changes to one only Geoapify can place
        geoapify = () -> new GeoapifyTransport.Response(200, response().add(hit().street("Via Toledo").housenumber("7")).build());
        mvc.perform(post(BASE + "/" + id + "/update").session(banco).with(csrf()).param("version", String.valueOf(versionOf(id)))
                        .param("name", "OPT Variazioni Rinominata").param("city", "Napoli").param("cityProvince", "NA")
                        .param("street", "Via Toledo").param("civic", "7")).andExpect(status().is3xxRedirection());
        OrganizationLocation second = locations.find(id).orElseThrow();
        assertThat(second.source()).isEqualTo(LocationSource.GEOAPIFY);
        assertThat(second.coordinates()).isNotEqualTo(first.coordinates());
        assertThat(GEOAPIFY_CALLS).hasValue(1);

        // the address changes to one nobody knows: the previous coordinates must not survive
        geoapify = () -> new GeoapifyTransport.Response(200, "{\"results\":[]}");
        mvc.perform(post(BASE + "/" + id + "/update").session(banco).with(csrf()).param("version", String.valueOf(versionOf(id)))
                        .param("name", "OPT Variazioni Rinominata").param("city", "Napoli").param("cityProvince", "NA")
                        .param("street", "Via Inesistente").param("civic", "3")).andExpect(status().is3xxRedirection());
        OrganizationLocation third = locations.find(id).orElseThrow();
        assertThat(third.status()).isEqualTo(LocationStatus.NOT_LOCATED);
        assertThat(third.coordinates()).isNull();
        assertThat(organizations.findById(id).orElseThrow().address()).isEqualTo("Via Inesistente, 3");
    }

    @Test
    void savingIsNeverBlockedByAnUnlocatableOrAmbiguousAddress() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        UUID unknown = create(banco, "OPT Sconosciuta", "Via Che Non Esiste", "99");
        assertThat(locations.find(unknown).orElseThrow().status()).isEqualTo(LocationStatus.NOT_LOCATED);
        UUID ambiguous = create(banco, "OPT Ambigua", "Via Roma", "10");
        assertThat(locations.find(ambiguous).orElseThrow().status()).isEqualTo(LocationStatus.NEEDS_CONFIRMATION);
        assertThat(locations.find(ambiguous).orElseThrow().coordinates()).isNull();
        assertThat(organizations.findById(ambiguous)).isPresent();
    }

    @Test
    void existingOrganizationsWithFreeTextAddressStayCompatible() throws Exception {
        MockHttpSession banco = login("banco", PASSWORD);
        UUID id = UUID.randomUUID();
        organizations.create(new Organization(id, "OPT Legacy", "Via Toledo 2", null, "Napoli", null, null, null));
        mvc.perform(get(BASE + "/" + id).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Via Toledo\"")))   // street prefilled from the free text
                .andExpect(content().string(containsString("value=\"2\"")));            // civic prefilled
    }

    private long versionOf(UUID id) {
        return organizations.findVersionedById(id).orElseThrow().version();
    }
}
