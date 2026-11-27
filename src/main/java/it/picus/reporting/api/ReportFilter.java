package it.picus.reporting.api;

import java.util.UUID;

public record ReportFilter(

        int year,
        int quarter,
        UUID operatorId,
        ReportInboxItemDto.ReceiptState receiptState,
        ReportStatus status

) {

    public ReportFilter {

        if (year < 1 || year > 9999) {

            throw new IllegalArgumentException(
                    "Anno non valido"
            );
        }

        if (quarter < 1 || quarter > 4) {

            throw new IllegalArgumentException(
                    "Trimestre non valido"
            );
        }
    }
}