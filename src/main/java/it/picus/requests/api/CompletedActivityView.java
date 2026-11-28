package it.picus.requests.api;

import it.picus.matching.api.ProviderKey;
import it.picus.providers.api.DeliveryMode;
import java.time.*;
import java.util.*;

/** Dati PICUS verificati importabili dal reporting; non contiene contatti, link video o dati beneficiari. */
public record CompletedActivityView(UUID appointmentId, UUID requestId, ProviderKey provider, UUID measureId,
        String measureName, LocalDate date, LocalTime startTime, Optional<LocalTime> endTime,
        Optional<Duration> duration, String zoneId, DeliveryMode mode, Optional<String> municipalityCode,
        Optional<String> municipalityName, Optional<UUID> requestingOptId, Instant verifiedAt) {}
