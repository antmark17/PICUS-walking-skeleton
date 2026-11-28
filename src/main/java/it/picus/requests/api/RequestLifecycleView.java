package it.picus.requests.api;

import java.util.*;

public record RequestLifecycleView(RequestView request, LifecycleExpectation expectation, List<AppointmentChangeView> openChanges) {
    public RequestLifecycleView { openChanges = List.copyOf(openChanges); }
}
