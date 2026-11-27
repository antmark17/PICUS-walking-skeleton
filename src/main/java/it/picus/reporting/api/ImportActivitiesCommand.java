package it.picus.reporting.api;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public record ImportActivitiesCommand(

        long expectedVersion,
        List<ImportActivityInput> activities

) {

    public ImportActivitiesCommand {

        if (expectedVersion < 0) {

            throw new IllegalArgumentException(
                    "Versione non valida"
            );
        }

        activities = List.copyOf(activities);

        if (activities.isEmpty()) {

            throw new IllegalArgumentException(
                    "Selezionare almeno un appuntamento"
            );
        }

        var appointmentIds = new HashSet<UUID>();

        for (ImportActivityInput activity : activities) {

            if (!appointmentIds.add(
                    activity.appointmentId()
            )) {

                throw new IllegalArgumentException(
                        "Appuntamento selezionato piu' volte"
                );
            }
        }
    }
}