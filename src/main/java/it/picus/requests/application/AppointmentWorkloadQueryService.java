package it.picus.requests.application;

import it.picus.matching.api.ProviderKey;
import it.picus.requests.api.AppointmentWorkloadLookup;
import it.picus.requests.domain.*;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AppointmentWorkloadQueryService implements AppointmentWorkloadLookup {
    private final AppointmentRepository repository;
    private final AppointmentSchedulingPolicy policy;
    public AppointmentWorkloadQueryService(AppointmentRepository repository, AppointmentSchedulingPolicy policy) { this.repository = repository; this.policy = policy; }
    @Override public Map<ProviderKey, Long> activeAssignedAppointments(Set<ProviderKey> providers, Instant asOf) {
        var counts = new HashMap<ProviderKey, Long>();
        for (ProviderKey provider : providers) {
            var count = policy.workload(repository.findActiveForProvider(provider), asOf);
            if (count.isPresent()) counts.put(provider, count.getAsLong());
        }
        return Map.copyOf(counts);
    }
}
