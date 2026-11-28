package it.picus.requests.api;

import java.util.*;

/** Contesto erogatore: solo i propri tentativi e incarichi, senza lo stato di incarichi successivi altrui. */
public record ProviderRequestDetailView(UUID requestId, Optional<UUID> measureId, String measureName,
        List<ProposalView> proposals, List<AppointmentView> appointments, List<AppointmentChangeView> myChanges,
        List<TimelineEventView> timeline) {
    public ProviderRequestDetailView {
        proposals = List.copyOf(proposals); appointments = List.copyOf(appointments);
        myChanges = List.copyOf(myChanges); timeline = List.copyOf(timeline);
    }
}
