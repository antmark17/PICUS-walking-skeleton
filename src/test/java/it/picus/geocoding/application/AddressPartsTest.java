package it.picus.geocoding.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AddressPartsTest {
    @Test
    void splitsStreetAndCivicInTheCommonFormats() {
        assertThat(AddressParts.split("Via Toledo, 12")).isEqualTo(new AddressParts.Parts("Via Toledo", "12"));
        assertThat(AddressParts.split("Via Toledo 12")).isEqualTo(new AddressParts.Parts("Via Toledo", "12"));
        assertThat(AddressParts.split("Via Roma 12 bis")).isEqualTo(new AddressParts.Parts("Via Roma", "12 bis"));
        assertThat(AddressParts.split("Via Toledo, 14/A").civic()).isEqualTo("14/A");
        assertThat(AddressParts.split("Via Toledo snc").civic()).isEqualToIgnoringCase("snc");
    }

    @Test
    void keepsNumbersThatBelongToTheStreetName() {
        AddressParts.Parts p = AddressParts.split("Via IV Novembre");
        assertThat(p.street()).isEqualTo("Via IV Novembre");
        assertThat(p.civic()).isEmpty();
    }

    @Test
    void tolleratesMissingInput() {
        assertThat(AddressParts.split(null).street()).isEmpty();
        assertThat(AddressParts.split("  ").civic()).isEmpty();
        assertThat(AddressParts.compose("Via Toledo", "")).isEqualTo("Via Toledo");
    }

    @Test
    void composeAndSplitAreInverse() {
        String composed = AddressParts.compose("Via Toledo", "12 bis");
        assertThat(composed).isEqualTo("Via Toledo, 12 bis");
        assertThat(AddressParts.split(composed)).isEqualTo(new AddressParts.Parts("Via Toledo", "12 bis"));
    }
}
