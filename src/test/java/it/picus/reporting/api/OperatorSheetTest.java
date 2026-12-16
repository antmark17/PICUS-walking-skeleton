package it.picus.reporting.api;

import static org.junit.jupiter.api.Assertions.*;

import it.picus.reporting.domain.BeneficiaryStatistics;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Campi della «Scheda operatore» Excel oltre ai conteggi: facoltativi, ma coerenti se presenti. */
class OperatorSheetTest {
    private static OperatorSheet sheet(String fiscalCode, LocalDate birth, String cost, String hours, Integer publicUnits) {
        return new OperatorSheet("Salerno", birth, fiscalCode, OperatorSheet.Profession.PSICOLOGO,
                OperatorSheet.Contract.COCOCO, OperatorSheet.Level.D2, cost == null ? null : new BigDecimal(cost),
                hours == null ? null : new BigDecimal(hours), publicUnits, null);
    }

    @Test void valuesAreNormalisedAndAnEmptySheetIsNoSheet() {
        assertEquals("RSSMRA80A01H703X", sheet(" rssmra80a01h703x ", null, null, null, null).fiscalCode());
        assertNull(OperatorSheet.of(" ", null, "", null, null, null, null, null, null, null));
        assertEquals("Nome campo", "Nome campo");
    }

    @Test void implausibleValuesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> sheet("ABC", null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> sheet(null, LocalDate.now().plusDays(1), null, null, null));
        assertThrows(IllegalArgumentException.class, () -> sheet(null, null, "-1", null, null));
        assertThrows(IllegalArgumentException.class, () -> sheet(null, null, null, "3000", null));
        assertThrows(IllegalArgumentException.class, () -> sheet(null, null, null, null, -1));
    }

    @Test void accompaniedHouseholdsCannotExceedTheHouseholdsMet() {
        var accompanied = sheet(null, null, null, null, 4);
        assertThrows(IllegalArgumentException.class, () -> new BeneficiaryStatistics(5, 0, 0, 0, 0, null, null, null,
                3, null, null, null, null, null, accompanied));
        assertDoesNotThrow(() -> new BeneficiaryStatistics(5, 0, 0, 0, 0, null, null, null,
                4, null, null, null, null, null, accompanied));
    }
}
