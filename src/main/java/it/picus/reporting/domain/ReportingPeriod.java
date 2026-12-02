
package it.picus.reporting.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;

public record ReportingPeriod(
        int year,
        int quarter
) {

    public ReportingPeriod {

        if (year < 1 || year > 9999) {
            throw new IllegalArgumentException(
                    "Anno non valido"
            );
        }

        if (quarter < 1 || quarter > 4) {
            throw new IllegalArgumentException(
                    "Il trimestre deve essere compreso tra 1 e 4"
            );
        }
    }

    public LocalDate startDate() {

        int firstMonth = (quarter - 1) * 3 + 1;

        return LocalDate.of(
                year,
                firstMonth,
                1
        );
    }

    public LocalDate endDate() {

        int lastMonth = quarter * 3;

        return YearMonth.of(
                year,
                lastMonth
        ).atEndOfMonth();
    }

    public boolean contains(LocalDate date) {

        Objects.requireNonNull(date, "date");

        return !date.isBefore(startDate())
                && !date.isAfter(endDate());
    }
}
