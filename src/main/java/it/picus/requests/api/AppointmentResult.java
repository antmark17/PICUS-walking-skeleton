package it.picus.requests.api;

import java.util.List;

/** Le sovrapposizioni sono avvisi, non impedimenti automatici. */
public record AppointmentResult(AppointmentView appointment, List<AppointmentWarning> warnings) {
    public AppointmentResult { warnings = List.copyOf(warnings); }
}
