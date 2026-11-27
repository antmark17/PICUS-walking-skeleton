
package it.picus.reporting.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ReportingPeriodTest {

    @Test
    void calculatesFirstQuarter() {

        ReportingPeriod period =
                new ReportingPeriod(2026, 1);

        assertEquals(
                LocalDate.of(2026, 1, 1),
                period.startDate()
        );

        assertEquals(
                LocalDate.of(2026, 3, 31),
                period.endDate()
        );
    }

    @Test
    void calculatesSecondQuarter() {

        ReportingPeriod period =
                new ReportingPeriod(2026, 2);

        assertEquals(
                LocalDate.of(2026, 4, 1),
                period.startDate()
        );

        assertEquals(
                LocalDate.of(2026, 6, 30),
                period.endDate()
        );
    }

    @Test
    void calculatesFourthQuarter() {

        ReportingPeriod period =
                new ReportingPeriod(2026, 4);

        assertEquals(
                LocalDate.of(2026, 10, 1),
                period.startDate()
        );

        assertEquals(
                LocalDate.of(2026, 12, 31),
                period.endDate()
        );
    }

    @Test
    void checksWhetherDateBelongsToQuarter() {

        ReportingPeriod period =
                new ReportingPeriod(2026, 3);

        assertTrue(period.contains(
                LocalDate.of(2026, 7, 1)
        ));

        assertTrue(period.contains(
                LocalDate.of(2026, 8, 15)
        ));

        assertTrue(period.contains(
                LocalDate.of(2026, 9, 30)
        ));

        assertFalse(period.contains(
                LocalDate.of(2026, 6, 30)
        ));

        assertFalse(period.contains(
                LocalDate.of(2026, 10, 1)
        ));
    }

    @Test
    void rejectsInvalidQuarter() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportingPeriod(2026, 0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportingPeriod(2026, 5)
        );
    }

    @Test
    void rejectsInvalidYear() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportingPeriod(0, 1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportingPeriod(-1, 1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new ReportingPeriod(10000, 1)
        );
    }
}
