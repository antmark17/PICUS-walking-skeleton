
package it.picus.reporting.infrastructure.stub;

import it.picus.reporting.api.OptMeasureEligibilityLookup;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Profile("demo")
public class DemoOptMeasureEligibilityLookup
        implements OptMeasureEligibilityLookup {

    private static final UUID DEMO_OPT_A_ID =
            UUID.fromString(
                    "88000000-0000-4000-8000-00000000000a"
            );

    @Override
    public boolean isReportable(
            UUID organizationId,
            UUID measureId,
            int year,
            int quarter
    ) {

        return DEMO_OPT_A_ID.equals(organizationId)

                && DemoReportingReferenceData.DEMO_MEASURE_ID
                        .equals(measureId)

                && year == 2026

                && quarter == 4;
    }
}
