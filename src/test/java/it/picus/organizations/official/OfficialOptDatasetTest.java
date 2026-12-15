package it.picus.organizations.official;

import static org.assertj.core.api.Assertions.assertThat;

import it.picus.geocoding.application.AddressParts;
import java.io.InputStream;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

/** The data file shipped with PICUS: what it really contains, not what we hope it contains. */
class OfficialOptDatasetTest {

    private OfficialOptDataset load() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/data/official-opt/opt-campania-2026-12-15.json")) {
            return OfficialOptDataset.read(in);
        }
    }

    @Test
    void shippedListHas344DistinctOrganizationsWithStableIds() throws Exception {
        OfficialOptDataset d = load();
        assertThat(d.records()).hasSize(344);
        assertThat(d.declaredTotal()).isEqualTo(344);
        var keys = new HashSet<String>();
        var ids = new HashSet<java.util.UUID>();
        d.records().forEach(r -> { keys.add(OfficialOptKeys.key(r.name(), r.city())); ids.add(OfficialOptKeys.id(r)); });
        assertThat(keys).hasSize(344);
        assertThat(ids).hasSize(344);
        assertThat(d.records()).allSatisfy(r -> assertThat(r.name()).doesNotContain("`").isNotBlank());
        assertThat(d.sha256()).isEqualTo("34f44466702c2404a11beceece9b47753e9d81042e6dd19a79b31c39fa3864ca");
    }

    @Test
    void idsDoNotDependOnCaseSpacingOrAddress() {
        assertThat(OfficialOptKeys.id(OfficialOptKeys.key("Caritas  Napoli", "NAPOLI")))
                .isEqualTo(OfficialOptKeys.id(OfficialOptKeys.key("CARITAS NAPOLI", "Napoli")));
        assertThat(OfficialOptKeys.id(OfficialOptKeys.key("A", "Napoli"))).isNotEqualTo(OfficialOptKeys.id(OfficialOptKeys.key("A", "Salerno")));
        assertThat(OfficialOptKeys.provinceCode("Salerno")).isEqualTo("SA");
        assertThat(OfficialOptKeys.provinceCode("Mordor")).isNull();
    }

    @Test
    void locationParsingHandlesTheRealWorldAddresses() {
        assertThat(AddressParts.splitForLocation("VIA A. DE GASPERI,16 c/o CENTRO SOCIALE DI PAGANI")).isEqualTo(new AddressParts.Parts("VIA A. DE GASPERI", "16"));
        assertThat(AddressParts.splitForLocation("Via Dei Due Principati 36 - fraz. Piano di Montoro")).isEqualTo(new AddressParts.Parts("Via Dei Due Principati", "36"));
        assertThat(AddressParts.splitForLocation("VIA TRAVERSA TAURANO 23/27")).isEqualTo(new AddressParts.Parts("VIA TRAVERSA TAURANO", "23"));
        assertThat(AddressParts.splitForLocation("VIA SOMMA 91/B").civic()).isEqualTo("91/B");
        assertThat(AddressParts.splitForLocation("via Torrione, Fraz. S.Angelo, N\uFFFD16").street()).isEqualTo("via Torrione");
        assertThat(AddressParts.splitForLocation("Via Fontananuova (ex sede Alto Calore)")).isEqualTo(new AddressParts.Parts("Via Fontananuova", ""));
        assertThat(AddressParts.splitForLocation("LOCALITA' PONTECITRA").street()).isEqualTo("LOCALITA' PONTECITRA");
        assertThat(AddressParts.splitForLocation("VIA PIANTITO, LOC. QUADRIVIO")).isEqualTo(new AddressParts.Parts("VIA PIANTITO", ""));
    }
}
