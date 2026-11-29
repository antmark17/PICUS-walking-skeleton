
package it.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BeneficiaryStatisticsTest {

    @Test
    void createsEmptyStatistics() {

        var statistics =
                BeneficiaryStatistics.empty();

        assertEquals(
                0,
                statistics.totalDistinctBeneficiaries()
        );

        assertEquals(0, statistics.withDisability());

        assertNull(statistics.minors());
        assertNull(statistics.familyUnits());
    }

    @Test
    void acceptsOptionalFields() {

        var statistics = new BeneficiaryStatistics(
                100, 10, 20, 30, 5,
                null, null, null, null
        );

        assertEquals(
                100,
                statistics.totalDistinctBeneficiaries()
        );

        assertNull(statistics.minors());
    }

    @Test
    void acceptsOverlappingCategories() {

        var statistics = new BeneficiaryStatistics(
                100, 30, 45, 60, 15,
                10, 70, 20, 15
        );

        assertEquals(
                100,
                statistics.totalDistinctBeneficiaries()
        );
    }

    @Test
    void rejectsNegativeTotal() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BeneficiaryStatistics(
                        -1, 0, 0, 0, 0,
                        null, null, null, null
                )
        );
    }

    @Test
    void rejectsNegativeCategory() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BeneficiaryStatistics(
                        100, -1, 0, 0, 0,
                        null, null, null, null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BeneficiaryStatistics(
                        100, 0, 0, 0, 0,
                        -1, null, null, null
                )
        );
    }

    @Test
    void rejectsCategoryGreaterThanTotal() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BeneficiaryStatistics(
                        10, 11, 0, 0, 0,
                        null, null, null, null
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BeneficiaryStatistics(
                        10, 0, 0, 0, 0,
                        null, null, 11, null
                )
        );
    }
}
