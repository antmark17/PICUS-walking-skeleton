package it.picus.reporting.api;

import java.util.UUID;

public record ImportedActivityUpdate(

        UUID activityId,
        int beneficiariesCount,
        BeneficiaryType beneficiaryType

) {
}