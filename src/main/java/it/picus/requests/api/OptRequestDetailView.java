package it.picus.requests.api;

import java.util.*;

/** Contesto richiedente, anche quando la stessa OPT e anche erogatrice. */
public record OptRequestDetailView(RequestView request, List<PublishedAppointmentView> appointments,
        List<AppointmentChangeView> myChanges, List<TimelineEventView> timeline) {
    public OptRequestDetailView {
        appointments = List.copyOf(appointments); myChanges = List.copyOf(myChanges); timeline = List.copyOf(timeline);
    }
}
