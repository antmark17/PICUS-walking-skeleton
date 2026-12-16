package it.picus.reporting.web;

import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import static org.junit.jupiter.api.Assertions.*;

class ReportFormV35CountsTest {
    @Test void readsNewDemographicFieldsFromForm() {
        var params = new LinkedMultiValueMap<String, String>();
        params.add("totalDistinctBeneficiaries", "10"); params.add("withDisability", "4");
        params.add("thirdCountryNationals", "5"); params.add("foreignersAndMinorities", "6"); params.add("homeless", "2");
        params.add("women", "6"); params.add("men", "4"); params.add("minors", "2"); params.add("adults18To29", "3");
        params.add("adults30To64", "4"); params.add("seniorsOver65", "1");
        var counts = ReportForm.parse(params).counts().command();
        assertEquals(6, counts.women()); assertEquals(4, counts.men()); assertEquals(3, counts.adults18To29());
        assertEquals(4, counts.adults30To64()); assertEquals(1, counts.seniorsOver65()); assertNull(counts.seniors65Plus());
        var restored = ReportForm.Counts.from(counts);
        assertEquals(counts, restored.command());
    }
}
