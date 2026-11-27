
package it.picus.reporting.infrastructure.stub;

import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.reporting.api.OptMeasureEligibilityLookup;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Profile("demo")
public class DemoOptMeasureEligibilityLookup
        implements OptMeasureEligibilityLookup {

    @Override
    public boolean isReportable(

            UUID organizationId,

            UUID measureId,

            int year,

            int quarter

    ) {

        return DemoOrganizationIds.OPT_A.equals(
                        organizationId
                )

                && DemoReportingReferenceData.DEMO_MEASURE_ID
                        .equals(measureId)

                && year == 2026

                && quarter == 4;
    }
}
