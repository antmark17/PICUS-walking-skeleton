package it.picus.reporting.api;

import java.time.Instant;
import java.util.UUID;

public record ReportInboxItemDto(

        UUID operatorId,
        String operatorFirstName,
        String operatorLastName,
        int year,
        int quarter,
        ReceiptState receiptState,
        UUID reportId,
        ReportStatus reportStatus,
        Instant lastSubmittedAt,
        Long version

) {

    public enum ReceiptState {

        MISSING,

        NOT_SUBMITTED,

        RECEIVED
    }
}