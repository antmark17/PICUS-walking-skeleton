package it.picus.reporting.infrastructure.stub;

import it.picus.operators.api.DemoOperatorIds;
import it.picus.reporting.api.*;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@Profile("demo")
public class DemoCompletedActivityLookup
        implements CompletedActivityLookup {

    public static final UUID FIRST_APPOINTMENT_ID =
            UUID.fromString(
                    "66000000-0000-4000-8000-000000000001"
            );

    public static final UUID SECOND_APPOINTMENT_ID =
            UUID.fromString(
                    "66000000-0000-4000-8000-000000000002"
            );

    public static final UUID EXTERNAL_APPOINTMENT_ID =
            UUID.fromString(
                    "66000000-0000-4000-8000-000000000003"
            );

    @Override
    public List<CompletedActivityDto> listForOperator(
            UUID operatorId,
            LocalDate from,
            LocalDate to
    ) {

        List<CompletedActivityDto> activities;

        if (DemoOperatorIds.INTERNAL.equals(operatorId)) {

            activities = List.of(

                    activity(
                            FIRST_APPOINTMENT_ID,
                            "65000000-0000-4000-8000-000000000001",
                            LocalDate.of(2026, 11, 10),
                            LocalTime.of(9, 0),
                            LocalTime.of(10, 0),
                            ActivityMode.IN_PERSON,
                            "Napoli"
                    ),

                    activity(
                            SECOND_APPOINTMENT_ID,
                            "65000000-0000-4000-8000-000000000002",
                            LocalDate.of(2026, 11, 12),
                            LocalTime.of(14, 0),
                            LocalTime.of(15, 30),
                            ActivityMode.REMOTE,
                            null
                    )
            );

        } else if (
                DemoOperatorIds.EXTERNAL.equals(operatorId)
        ) {

            activities = List.of(

                    activity(
                            EXTERNAL_APPOINTMENT_ID,
                            "65000000-0000-4000-8000-000000000003",
                            LocalDate.of(2026, 11, 13),
                            LocalTime.of(10, 0),
                            LocalTime.of(11, 0),
                            ActivityMode.IN_PERSON,
                            "Portici"
                    )
            );

        } else {

            activities = List.of();
        }

        return activities.stream()

                .filter(activity ->
                        !activity.date().isBefore(from)
                                && !activity.date().isAfter(to)
                )

                .toList();
    }

    private CompletedActivityDto activity(
            UUID appointmentId,
            String requestId,
            LocalDate date,
            LocalTime start,
            LocalTime end,
            ActivityMode mode,
            String municipality
    ) {

        return new CompletedActivityDto(

                appointmentId,

                UUID.fromString(requestId),

                DemoReportingReferenceData.DEMO_MEASURE_ID,

                "Misura dimostrativa",

                date,

                start,

                Optional.of(end),

                mode,

                Optional.ofNullable(municipality),

                Optional.empty()
        );
    }
}