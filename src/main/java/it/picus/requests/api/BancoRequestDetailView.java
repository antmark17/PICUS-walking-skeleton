package it.picus.requests.api;

import java.util.*;

public record BancoRequestDetailView(RequestView request, long currentSearchCycle, List<ProposalDecisionView> proposals,
        List<AppointmentView> appointments, List<AppointmentChangeView> changes, List<RequestEventView> timeline) {
    public BancoRequestDetailView {
        proposals = List.copyOf(proposals); appointments = List.copyOf(appointments);
        changes = List.copyOf(changes); timeline = List.copyOf(timeline);
    }
}
