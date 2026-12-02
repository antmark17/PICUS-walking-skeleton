package it.picus.reporting.infrastructure.stub;

import it.picus.reporting.api.MeasureLookup;
import it.picus.reporting.api.MeasureSummaryDto;
import it.picus.reporting.application.MunicipalityLookup;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
@Profile("demo")
public class DemoReportingReferenceData
        implements MeasureLookup, MunicipalityLookup {

    public static final UUID DEMO_MEASURE_ID =
            UUID.fromString(
                    "77000000-0000-4000-8000-000000000001"
            );

    private static final Map<String, String> MUNICIPALITIES =
            Map.of(
                    "napoli", "Napoli",
                    "portici", "Portici",
                    "ercolano", "Ercolano",
                    "torre del greco", "Torre del Greco",
                    "vico equense", "Vico Equense"
            );

    @Override
    public Optional<MeasureSummaryDto> findById(
            UUID measureId
    ) {

        if (!DEMO_MEASURE_ID.equals(measureId)) {
            return Optional.empty();
        }

        return Optional.of(
                new MeasureSummaryDto(
                        DEMO_MEASURE_ID,
                        "Misura dimostrativa",
                        true
                )
        );
    }

    @Override
    public Optional<String> findCanonicalName(
            String municipality
    ) {

        if (municipality == null) {
            return Optional.empty();
        }

        String normalized = municipality
                .strip()
                .toLowerCase(Locale.ROOT);

        return Optional.ofNullable(
                MUNICIPALITIES.get(normalized)
        );
    }
}