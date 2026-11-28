package it.picus.matching.infrastructure;

import it.picus.matching.api.ProviderKey;
import it.picus.matching.application.ProviderWorkloadLookup;
import it.picus.requests.api.AppointmentWorkloadLookup;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class AppointmentProviderWorkloadAdapter implements ProviderWorkloadLookup {
    private final AppointmentWorkloadLookup appointments;
    public AppointmentProviderWorkloadAdapter(AppointmentWorkloadLookup appointments) { this.appointments = appointments; }
    @Override public Map<ProviderKey, Long> activeAssignedAppointments(Set<ProviderKey> providers, Instant asOf) {
        return appointments.activeAssignedAppointments(providers, asOf);
    }
}
