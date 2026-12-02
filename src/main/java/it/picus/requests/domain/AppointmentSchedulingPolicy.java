package it.picus.requests.domain;

import it.picus.requests.api.AppointmentWarning;
import java.time.Instant;
import java.util.*;

/** Finestre reali: una fine assente non equivale a una durata convenzionale. */
public final class AppointmentSchedulingPolicy {
    public List<AppointmentWarning> warnings(Appointment candidate, List<Appointment> others) {
        if (!candidate.active()) return List.of();
        var warnings = new ArrayList<AppointmentWarning>();
        if (candidate.endAt().isEmpty()) warnings.add(new AppointmentWarning(AppointmentWarning.Code.END_TIME_UNSPECIFIED, Optional.empty()));
        for (Appointment other : others) {
            if (!other.active() || other.id().equals(candidate.id()) || !other.provider().equals(candidate.provider())) continue;
            var aEnd = candidate.endAt(); var bEnd = other.endAt();
            if (aEnd.isPresent() && !aEnd.get().isAfter(other.startAt())) continue;
            if (bEnd.isPresent() && !bEnd.get().isAfter(candidate.startAt())) continue;
            var code = aEnd.isPresent() && bEnd.isPresent() ? AppointmentWarning.Code.PROVIDER_OVERLAP : AppointmentWarning.Code.POSSIBLE_OVERLAP_END_UNKNOWN;
            warnings.add(new AppointmentWarning(code, Optional.of(other.id())));
        }
        return List.copyOf(warnings);
    }
    public OptionalLong workload(List<Appointment> appointments, Instant asOf) {
        Objects.requireNonNull(asOf, "asOf");
        long count = 0;
        for (Appointment appointment : appointments) {
            if (!appointment.active()) continue;
            if (!appointment.startAt().isBefore(asOf)) { count++; continue; }
            if (appointment.endAt().isEmpty()) return OptionalLong.empty();
            if (appointment.endAt().orElseThrow().isAfter(asOf)) count++;
        }
        return OptionalLong.of(count);
    }
}
