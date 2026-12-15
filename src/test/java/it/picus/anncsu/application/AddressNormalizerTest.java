package it.picus.anncsu.application;

import static org.assertj.core.api.Assertions.assertThat;

import it.picus.anncsu.application.AddressNormalizer.ParsedCivic;
import org.junit.jupiter.api.Test;

class AddressNormalizerTest {

    @Test
    void stripsAccentsApostrophesAndPunctuation() {
        assertThat(AddressNormalizer.normalize("Via della Libertà")).isEqualTo("VIA DELLA LIBERTA");
        assertThat(AddressNormalizer.normalize("Piazza Michele D'Aste")).isEqualTo("PIAZZA MICHELE D ASTE");
        assertThat(AddressNormalizer.normalize("Piazza Michele D’Aste")).isEqualTo("PIAZZA MICHELE D ASTE");
        assertThat(AddressNormalizer.normalize("LOCALITA' ATRANO")).isEqualTo("LOCALITA ATRANO");
        assertThat(AddressNormalizer.normalize("  via   s. giovanni  ")).isEqualTo("VIA S GIOVANNI");
        assertThat(AddressNormalizer.normalize(null)).isEmpty();
    }

    @Test
    void expandsStreetTypeAbbreviations() {
        assertThat(AddressNormalizer.normalize("V. Roma")).isEqualTo("VIA ROMA");
        assertThat(AddressNormalizer.normalize("C.so Umberto I")).isEqualTo("CORSO UMBERTO I");
        assertThat(AddressNormalizer.normalize("P.zza Garibaldi")).isEqualTo("PIAZZA GARIBALDI");
        assertThat(AddressNormalizer.normalize("p.za Garibaldi")).isEqualTo("PIAZZA GARIBALDI");
        assertThat(AddressNormalizer.normalize("V.le Kennedy")).isEqualTo("VIALE KENNEDY");
        assertThat(AddressNormalizer.normalize("L.go Europa")).isEqualTo("LARGO EUROPA");
        assertThat(AddressNormalizer.normalize("Str. Provinciale 5")).isEqualTo("STRADA PROVINCIALE 5");
        assertThat(AddressNormalizer.normalize("Loc. Atrano")).isEqualTo("LOCALITA ATRANO");
    }

    @Test
    void parsesCivicNumbers() {
        assertThat(AddressNormalizer.parseCivic("12")).isEqualTo(new ParsedCivic(12, ""));
        assertThat(AddressNormalizer.parseCivic("12a")).isEqualTo(new ParsedCivic(12, "A"));
        assertThat(AddressNormalizer.parseCivic("12/A")).isEqualTo(new ParsedCivic(12, "A"));
        assertThat(AddressNormalizer.parseCivic("12 - b")).isEqualTo(new ParsedCivic(12, "B"));
        assertThat(AddressNormalizer.parseCivic("14 bis")).isEqualTo(new ParsedCivic(14, "BIS"));
        assertThat(AddressNormalizer.parseCivic("14/Bis")).isEqualTo(new ParsedCivic(14, "BIS"));
        assertThat(AddressNormalizer.parseCivic("12/2")).isEqualTo(new ParsedCivic(12, "2"));
        assertThat(AddressNormalizer.parseCivic("snc")).isEqualTo(new ParsedCivic(0, "SNC"));
        assertThat(AddressNormalizer.parseCivic("S.N.C.")).isEqualTo(new ParsedCivic(0, "SNC"));
        assertThat(AddressNormalizer.parseCivic("senza numero")).isEqualTo(new ParsedCivic(0, "SNC"));
        assertThat(AddressNormalizer.parseCivic("abc")).isNull();
        assertThat(AddressNormalizer.parseCivic("")).isNull();
        assertThat(AddressNormalizer.parseCivic(null)).isNull();
        assertThat(AddressNormalizer.parseCivic("12/A").label()).isEqualTo("12/A");
    }
}
