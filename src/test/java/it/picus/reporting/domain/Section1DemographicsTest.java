package it.picus.reporting.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Section1DemographicsTest {
    private BeneficiaryStatistics counts(Integer women, Integer men,
            Integer minors, Integer young, Integer adult, Integer senior) {
        return new BeneficiaryStatistics(10, 8, 8, 8, 8, minors,
                null, null, null, women, men, young, adult, senior);
    }

    @Test void acceptsOverlappingCategoriesAndCompleteDemographics() {
        var result = counts(6, 4, 2, 2, 4, 2);
        assertEquals(6, result.women());
        assertEquals(8, result.withDisability());
        assertEquals(8, result.homeless());
    }

    @Test void rejectsIncompleteGenderBreakdown() {
        assertThrows(IllegalArgumentException.class, () -> counts(6, null, null, null, null, null));
    }

    @Test void rejectsInconsistentGenderTotal() {
        assertThrows(IllegalArgumentException.class, () -> counts(6, 5, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> counts(3, 5, null, null, null, null));
    }

    @Test void rejectsNegativeNewCounts() {
        assertThrows(IllegalArgumentException.class, () -> counts(-1, 10, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> counts(6, 4, 2, -1, 4, 2));
    }

    @Test void rejectsIncompleteDetailedAgeBreakdown() {
        assertThrows(IllegalArgumentException.class, () -> counts(6, 4, 2, 2, null, 2));
        assertThrows(IllegalArgumentException.class, () -> counts(6, 4, null, 2, 4, 2));
    }

    @Test void rejectsDetailedAgeTotalGreaterThanBeneficiaries() {
        assertThrows(IllegalArgumentException.class, () -> counts(6, 4, 3, 3, 3, 3));
    }

    @Test void preservesUnclassifiedAgePendingDecisionOn65() {
        var result = counts(6, 4, 2, 2, 3, 2);
        assertEquals(2, result.seniorsOver65());
        assertNull(result.seniors65Plus());
    }

    @Test void legacyCountsRemainUnchangedWithoutInventingDemographics() {
        var legacy = new BeneficiaryStatistics(10, 1, 1, 1, 1, 2, 5, 3, 4);
        assertEquals(5, legacy.adults18To64());
        assertEquals(3, legacy.seniors65Plus());
        assertNull(legacy.adults18To29());
        assertNull(legacy.adults30To64());
        assertNull(legacy.seniorsOver65());
        assertNull(legacy.women());
        assertNull(legacy.men());
    }

    @Test void sumUsesLongAndCannotOverflow() {
        int max = Integer.MAX_VALUE;
        assertThrows(IllegalArgumentException.class, () -> new BeneficiaryStatistics(
                max, 0, 0, 0, 0, null, null, null, null,
                max, max, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new BeneficiaryStatistics(
                max, 0, 0, 0, 0, max, null, null, null,
                null, null, max, max, max));
    }
}
